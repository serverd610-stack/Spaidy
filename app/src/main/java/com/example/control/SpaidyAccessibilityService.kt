package com.example.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * User-enabled Android [AccessibilityService] backing Phase 7 phone control.
 *
 * Strict guarantees:
 * - Never auto-enabled; user enables it manually in Android Accessibility Settings.
 * - Never reads or automates password fields (`isPassword` is always masked & skipped).
 * - Prefers verified accessibility node actions (`ACTION_CLICK`, `ACTION_SET_TEXT`,
 *   `ACTION_SCROLL_FORWARD/BACKWARD`, `GLOBAL_ACTION_BACK`).
 * - Uses vertical gesture dispatch ONLY as a last-resort scroll fallback when no
 *   scrollable accessibility node handles scrolling.
 */
class SpaidyAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.i(TAG, "SpaidyAccessibilityService connected by user.")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank()) {
            _activePackage.value = pkg
        }
    }

    override fun onInterrupt() {
        Log.w(TAG, "SpaidyAccessibilityService interrupted.")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        super.onDestroy()
    }

    fun captureScreenSnapshot(): AccessibleScreenSnapshot? {
        val root = rootInActiveWindow ?: return null
        val packageName = root.packageName?.toString().orEmpty()
        val elements = mutableListOf<AccessibleElementInfo>()
        val textParts = mutableListOf<String>()
        var hasPasswordField = false

        traverseNodes(root, maxNodes = MAX_TRAVERSAL_NODES) { node ->
            val isPassword = node.isPassword
            if (isPassword) {
                hasPasswordField = true
            }
            val rawLabel = when {
                isPassword -> "[Protected field]"
                !node.contentDescription.isNullOrBlank() -> node.contentDescription.toString().trim()
                !node.text.isNullOrBlank() -> node.text.toString().trim()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !node.hintText.isNullOrBlank() ->
                    node.hintText.toString().trim()
                else -> ""
            }
            if (rawLabel.isNotBlank()) {
                if (!isPassword && textParts.size < MAX_TEXT_PARTS) {
                    textParts.add(rawLabel.take(80))
                }
                if (elements.size < MAX_ELEMENTS && (node.isClickable || node.isEditable || node.isScrollable || isPassword)) {
                    elements.add(
                        AccessibleElementInfo(
                            label = rawLabel.take(64),
                            className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
                            isClickable = node.isClickable,
                            isEditable = node.isEditable && !isPassword,
                            isScrollable = node.isScrollable,
                            isPassword = isPassword,
                        ),
                    )
                }
            }
        }

        return AccessibleScreenSnapshot(
            packageName = packageName,
            visibleText = textParts.joinToString(" | "),
            elements = elements,
            hasPasswordField = hasPasswordField,
        )
    }

    fun performBack(): Boolean =
        runCatching { performGlobalAction(GLOBAL_ACTION_BACK) }.getOrDefault(false)

    suspend fun performScroll(direction: ScrollDirection): StepExecutionResult {
        val root = rootInActiveWindow
            ?: return StepExecutionResult.Failure("No accessible screen window is currently available.")

        val action = if (direction == ScrollDirection.DOWN) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }

        var scrollableNode: AccessibilityNodeInfo? = null
        traverseNodes(root, maxNodes = MAX_TRAVERSAL_NODES) { node ->
            if (scrollableNode == null && node.isScrollable && node.actionList.any { it.id == action }) {
                scrollableNode = node
            }
        }

        scrollableNode?.let { target ->
            val ok = runCatching { target.performAction(action) }.getOrDefault(false)
            if (ok) {
                return StepExecutionResult.Success("Scrolled ${direction.displayName} using accessibility controls.")
            }
        }

        // Last-resort vertical scroll gesture only when scrollable nodes did not respond
        val gestureOk = dispatchVerticalScrollGesture(direction)
        return if (gestureOk) {
            StepExecutionResult.Success("Scrolled ${direction.displayName}.")
        } else {
            StepExecutionResult.Failure("This screen did not accept a scroll ${direction.displayName} action.")
        }
    }

    fun tapElementByLabel(label: String): StepExecutionResult {
        val root = rootInActiveWindow
            ?: return StepExecutionResult.Failure("No accessible screen window is currently available.")
        val targetLower = label.trim().lowercase()
        if (targetLower.isEmpty()) {
            return StepExecutionResult.Failure("No button or element name was specified.")
        }

        var exactMatch: AccessibilityNodeInfo? = null
        var partialMatch: AccessibilityNodeInfo? = null

        traverseNodes(root, maxNodes = MAX_TRAVERSAL_NODES) { node ->
            if (node.isPassword) return@traverseNodes
            val candidates = listOfNotNull(
                node.text?.toString()?.trim(),
                node.contentDescription?.toString()?.trim(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.trim() else null,
                node.viewIdResourceName?.substringAfterLast('/')?.replace('_', ' ')?.trim(),
            ).filter { it.isNotBlank() }

            if (candidates.any { it.equals(targetLower, ignoreCase = true) }) {
                if (exactMatch == null) exactMatch = node
            } else if (candidates.any { it.lowercase().contains(targetLower) }) {
                if (partialMatch == null) partialMatch = node
            }
        }

        val chosen = exactMatch ?: partialMatch
            ?: return StepExecutionResult.Failure("Couldn't find an accessible element matching \"$label\" on this screen.")

        val clickable = findClickableSelfOrAncestor(chosen)
            ?: return StepExecutionResult.Failure("Found \"$label\", but this screen does not expose it as tappable.")

        val clicked = runCatching { clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
        return if (clicked) {
            StepExecutionResult.Success("Tapped \"$label\".")
        } else {
            StepExecutionResult.Failure("Tap on \"$label\" was rejected by this screen.")
        }
    }

    fun enterTextInSafeField(targetHint: String, text: String): StepExecutionResult {
        val root = rootInActiveWindow
            ?: return StepExecutionResult.Failure("No accessible screen window is currently available.")
        val hintLower = targetHint.trim().lowercase()

        var matchedEditable: AccessibilityNodeInfo? = null
        var focusedEditable: AccessibilityNodeInfo? = null
        var firstSafeEditable: AccessibilityNodeInfo? = null

        traverseNodes(root, maxNodes = MAX_TRAVERSAL_NODES) { node ->
            if (!node.isEditable) return@traverseNodes
            if (node.isPassword) return@traverseNodes

            val desc = buildString {
                node.text?.let { append(it).append(' ') }
                node.contentDescription?.let { append(it).append(' ') }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    node.hintText?.let { append(it).append(' ') }
                }
                node.viewIdResourceName?.let { append(it) }
            }.lowercase()

            if (matchedEditable == null && hintLower.isNotBlank() && desc.contains(hintLower)) {
                matchedEditable = node
            }
            if (focusedEditable == null && node.isFocused) {
                focusedEditable = node
            }
            if (firstSafeEditable == null) {
                firstSafeEditable = node
            }
        }

        val target = matchedEditable ?: focusedEditable ?: firstSafeEditable
            ?: return StepExecutionResult.Failure("No ordinary editable field matching \"$targetHint\" was found on this screen.")

        if (target.isPassword) {
            return StepExecutionResult.Blocked(BlockedCategory.PASSWORD_INPUT.reason)
        }

        runCatching { target.performAction(AccessibilityNodeInfo.ACTION_FOCUS) }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val setOk = runCatching {
            target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }.getOrDefault(false)

        return if (setOk) {
            StepExecutionResult.Success("Entered \"$text\" into $targetHint.")
        } else {
            StepExecutionResult.Failure("This field did not accept automated text entry.")
        }
    }

    private fun findClickableSelfOrAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isPassword) return null
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            depth++
        }
        return null
    }

    private suspend fun dispatchVerticalScrollGesture(direction: ScrollDirection): Boolean =
        suspendCancellableCoroutine { continuation ->
            val dm = resources.displayMetrics
            val x = dm.widthPixels * 0.5f
            val startY = if (direction == ScrollDirection.DOWN) dm.heightPixels * 0.72f else dm.heightPixels * 0.28f
            val endY = if (direction == ScrollDirection.DOWN) dm.heightPixels * 0.28f else dm.heightPixels * 0.72f

            val path = Path().apply {
                moveTo(x, startY)
                lineTo(x, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 320L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()

            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) continuation.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                },
                null,
            )
            if (!dispatched && continuation.isActive) {
                continuation.resume(false)
            }
        }

    private fun traverseNodes(
        root: AccessibilityNodeInfo,
        maxNodes: Int,
        visitor: (AccessibilityNodeInfo) -> Unit,
    ) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            visitor(node)
            val childCount = node.childCount
            for (i in 0 until childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
    }

    companion object {
        private const val TAG = "SpaidyAccessibilitySvc"
        private const val MAX_TRAVERSAL_NODES = 180
        private const val MAX_ELEMENTS = 40
        private const val MAX_TEXT_PARTS = 50

        @Volatile
        private var instance: SpaidyAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()

        fun currentInstance(): SpaidyAccessibilityService? = instance

        fun isEnabledInSettings(context: Context): Boolean {
            return try {
                val enabled = Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                ).orEmpty()
                val expected = ComponentName(context, SpaidyAccessibilityService::class.java)
                enabled.contains(expected.flattenToString(), ignoreCase = true) ||
                    enabled.contains(expected.flattenToShortString(), ignoreCase = true)
            } catch (_: Exception) {
                false
            }
        }

        fun createAccessibilitySettingsIntent(): Intent =
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
    }
}
