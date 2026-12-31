package com.example.control

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Platform bridge isolating Android AccessibilityService and PackageManager calls
 * so [SpaidyActionExecutor] can be thoroughly unit-tested on JVM.
 */
interface PhoneControlBridge {
    fun isAccessibilityConnected(): Boolean
    fun getScreenSnapshot(): AccessibleScreenSnapshot?
    fun openInstalledApp(appQuery: String): StepExecutionResult
    fun performBack(): Boolean
    suspend fun performScroll(direction: ScrollDirection): StepExecutionResult
    fun tapElement(label: String): StepExecutionResult
    fun enterText(targetHint: String, text: String): StepExecutionResult
}

/**
 * Real Android implementation backed by [SpaidyAccessibilityService] and `<queries>`-scoped
 * `PackageManager` launcher resolution (zero `QUERY_ALL_PACKAGES` usage).
 */
class AndroidPhoneControlBridge(
    private val context: Context,
) : PhoneControlBridge {

    override fun isAccessibilityConnected(): Boolean =
        SpaidyAccessibilityService.currentInstance() != null

    override fun getScreenSnapshot(): AccessibleScreenSnapshot? =
        SpaidyAccessibilityService.currentInstance()?.captureScreenSnapshot()

    override fun openInstalledApp(appQuery: String): StepExecutionResult {
        val clean = appQuery.trim()
        if (clean.isEmpty()) {
            return StepExecutionResult.Failure("No app name was provided.")
        }

        // Handle Settings directly via standard Android system intent
        if (clean.equals("settings", ignoreCase = true) || clean.equals("setting", ignoreCase = true)) {
            return runCatching {
                val intent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                StepExecutionResult.Success("Opened Settings.")
            }.getOrElse {
                StepExecutionResult.Failure("Unable to open Settings on this device.")
            }
        }

        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val candidates = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
        } catch (_: Exception) {
            emptyList()
        }

        val queryLower = clean.lowercase()
        val exact = candidates.firstOrNull { info ->
            val label = info.loadLabel(pm).toString()
            label.equals(queryLower, ignoreCase = true)
        }
        val partial = exact ?: candidates.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label.contains(queryLower) || pkg.contains(queryLower)
        }

        if (partial == null) {
            return StepExecutionResult.Failure("\"$clean\" does not appear to be installed or visible on this device.")
        }

        val packageName = partial.activityInfo.packageName
        val label = partial.loadLabel(pm).toString()
        val launchIntent = pm.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return StepExecutionResult.Failure("Unable to launch \"$label\".")

        return runCatching {
            context.startActivity(launchIntent)
            StepExecutionResult.Success("Opened $label.")
        }.getOrElse {
            StepExecutionResult.Failure("Android blocked launching \"$label\".")
        }
    }

    override fun performBack(): Boolean =
        SpaidyAccessibilityService.currentInstance()?.performBack() ?: false

    override suspend fun performScroll(direction: ScrollDirection): StepExecutionResult {
        val service = SpaidyAccessibilityService.currentInstance()
            ?: return StepExecutionResult.Failure("Accessibility control is disabled.")
        return service.performScroll(direction)
    }

    override fun tapElement(label: String): StepExecutionResult {
        val service = SpaidyAccessibilityService.currentInstance()
            ?: return StepExecutionResult.Failure("Accessibility control is disabled.")
        return service.tapElementByLabel(label)
    }

    override fun enterText(targetHint: String, text: String): StepExecutionResult {
        val service = SpaidyAccessibilityService.currentInstance()
            ?: return StepExecutionResult.Failure("Accessibility control is disabled.")
        return service.enterTextInSafeField(targetHint, text)
    }
}

/**
 * Executes structured [SpaidyActionStep] instances with:
 * - Live AccessibilityService availability verification
 * - Per-step timeout protection
 * - Double-layer live screen [SpaidyActionPolicy] check before every tap/text step
 * - Honest reporting (never claims success unless the underlying API returns true)
 */
class SpaidyActionExecutor(
    private val bridge: PhoneControlBridge,
    private val stepTimeoutMs: Long = DEFAULT_STEP_TIMEOUT_MS,
    private val multiStepDelayMs: Long = DEFAULT_STEP_DELAY_MS,
) {
    suspend fun executeStep(step: SpaidyActionStep, isFollowUpStep: Boolean = false): StepExecutionResult {
        if (isFollowUpStep && multiStepDelayMs > 0L) {
            delay(multiStepDelayMs)
        }

        return try {
            val result = withTimeoutOrNull(stepTimeoutMs) {
                runSingleStep(step)
            }
            result ?: StepExecutionResult.Failure("Action timed out before completing: ${step.summary}.")
        } catch (_: CancellationException) {
            StepExecutionResult.Cancelled
        } catch (e: Exception) {
            StepExecutionResult.Failure(
                e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Action failed unexpectedly: ${step.summary}.",
            )
        }
    }

    private suspend fun runSingleStep(step: SpaidyActionStep): StepExecutionResult {
        if (step is SpaidyActionStep.OpenApp) {
            return bridge.openInstalledApp(step.appQuery)
        }

        if (!bridge.isAccessibilityConnected()) {
            return StepExecutionResult.Failure(
                "Accessibility control is turned off. Enable Spaidy in Android Accessibility Settings to run this action.",
            )
        }

        // Re-check live screen right before mutating actions (stops mid-plan password/bank redirects)
        val liveScreen = bridge.getScreenSnapshot()
        when (val liveDecision = SpaidyActionPolicy.evaluateLiveScreenForStep(liveScreen, step)) {
            is ActionPolicyDecision.Block -> return StepExecutionResult.Blocked(liveDecision.message)
            is ActionPolicyDecision.RequireConfirmation -> Unit
            ActionPolicyDecision.Allow -> Unit
        }

        return when (step) {
            is SpaidyActionStep.OpenApp -> bridge.openInstalledApp(step.appQuery)
            SpaidyActionStep.NavigateBack -> {
                if (bridge.performBack()) {
                    StepExecutionResult.Success("Navigated back.")
                } else {
                    StepExecutionResult.Failure("Back navigation was unavailable on this screen.")
                }
            }
            is SpaidyActionStep.Scroll -> bridge.performScroll(step.direction)
            SpaidyActionStep.IdentifyElements -> summarizeElements(liveScreen)
            SpaidyActionStep.ReadScreenAccessibility -> summarizeScreenInfo(liveScreen)
            is SpaidyActionStep.TapElement -> bridge.tapElement(step.label)
            is SpaidyActionStep.EnterText -> bridge.enterText(step.targetHint, step.text)
        }
    }

    private fun summarizeElements(screen: AccessibleScreenSnapshot?): StepExecutionResult {
        if (screen == null) {
            return StepExecutionResult.Failure("Unsupported screen: no accessibility elements are exposed.")
        }
        val clickable = screen.elements.filter { it.isClickable && !it.isPassword }.map { it.label }.distinct().take(8)
        val editable = screen.elements.filter { it.isEditable && !it.isPassword }.map { it.label }.distinct().take(4)
        if (clickable.isEmpty() && editable.isEmpty() && !screen.hasPasswordField) {
            return StepExecutionResult.Failure("No labeled buttons or menus were exposed on this screen.")
        }
        val parts = mutableListOf<String>()
        if (clickable.isNotEmpty()) parts.add("Buttons/menus: ${clickable.joinToString(", ")}")
        if (editable.isNotEmpty()) parts.add("Editable fields: ${editable.joinToString(", ")}")
        if (screen.hasPasswordField) parts.add("Protected password fields are masked.")
        return StepExecutionResult.Success(parts.joinToString(". "))
    }

    private fun summarizeScreenInfo(screen: AccessibleScreenSnapshot?): StepExecutionResult {
        if (screen == null) {
            return StepExecutionResult.Failure("Unsupported screen: no accessibility info is available.")
        }
        if (screen.visibleText.isBlank()) {
            return StepExecutionResult.Failure("This screen did not expose readable accessibility text.")
        }
        val prefix = if (screen.packageName.isNotBlank()) "App: ${screen.packageName.substringAfterLast('.')}. " else ""
        val protectedNote = if (screen.hasPasswordField) " (Password fields skipped.)" else ""
        return StepExecutionResult.Success("$prefix${screen.visibleText.take(360)}$protectedNote")
    }

    companion object {
        const val DEFAULT_STEP_TIMEOUT_MS = 6_000L
        const val DEFAULT_STEP_DELAY_MS = 450L
    }
}
