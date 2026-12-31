package com.example

import com.example.ai.AIResponseHandler
import com.example.control.AccessibleElementInfo
import com.example.control.AccessibleScreenSnapshot
import com.example.control.ActionExecutionStatus
import com.example.control.ActionPolicyDecision
import com.example.control.ConfirmationCategory
import com.example.control.PhoneControlBridge
import com.example.control.ScrollDirection
import com.example.control.SpaidyActionEngine
import com.example.control.SpaidyActionExecutor
import com.example.control.SpaidyActionHistory
import com.example.control.SpaidyActionPlanner
import com.example.control.SpaidyActionPolicy
import com.example.control.SpaidyActionStep
import com.example.control.StepExecutionResult
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyVoiceEngine
import com.example.voice.SpaidyVoiceSettings
import com.example.voice.SpaidyVoiceSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpaidyActionTest {

    private class FakeVoiceEngine : SpaidyVoiceEngine {
        private val _snapshot = MutableStateFlow(SpaidyVoiceSnapshot())
        override val snapshot: StateFlow<SpaidyVoiceSnapshot> = _snapshot.asStateFlow()
        val spoken = mutableListOf<String>()

        override fun startListening() {}
        override fun stopListening() {}
        override fun speakText(text: String) {
            spoken.add(text)
            _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.SPEAKING) }
        }
        override fun stopAll() {
            _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.STOPPED) }
        }
        override fun clearTranscript() {}
        override fun updateSettings(settings: SpaidyVoiceSettings) {
            _snapshot.update { it.copy(settings = settings) }
        }
        override fun finishProcessing() {
            if (_snapshot.value.sessionState == SpaidyAudioSessionState.PROCESSING) {
                _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE) }
            }
        }
        override fun onHostPaused() {}
        override fun release() {}
    }

    private class FakeBridge : PhoneControlBridge {
        var connected = true
        var currentScreen: AccessibleScreenSnapshot? = AccessibleScreenSnapshot(
            packageName = "com.google.android.youtube",
            visibleText = "Home | Subscriptions | Search | Settings",
            elements = listOf(
                AccessibleElementInfo("Search", "ImageButton", isClickable = true, isEditable = false, isScrollable = false, isPassword = false),
                AccessibleElementInfo("Home", "Tab", isClickable = true, isEditable = false, isScrollable = false, isPassword = false),
                AccessibleElementInfo("Search YouTube", "EditText", isClickable = true, isEditable = true, isScrollable = false, isPassword = false),
            ),
            hasPasswordField = false,
        )
        var installedApps = mutableSetOf("youtube", "settings")
        var backResult = true
        var scrollResult: StepExecutionResult = StepExecutionResult.Success("Scrolled down.")
        var tapResult: StepExecutionResult = StepExecutionResult.Success("Tapped element.")
        var enterTextResult: StepExecutionResult = StepExecutionResult.Success("Entered text.")
        var scrollGate: CompletableDeferred<Unit>? = null

        val calls = mutableListOf<String>()

        override fun isAccessibilityConnected(): Boolean = connected
        override fun getScreenSnapshot(): AccessibleScreenSnapshot? = currentScreen

        override fun openInstalledApp(appQuery: String): StepExecutionResult {
            calls.add("open:$appQuery")
            return if (installedApps.contains(appQuery.lowercase())) {
                StepExecutionResult.Success("Opened $appQuery.")
            } else {
                StepExecutionResult.Failure("\"$appQuery\" is not installed.")
            }
        }

        override fun performBack(): Boolean {
            calls.add("back")
            return backResult
        }

        override suspend fun performScroll(direction: ScrollDirection): StepExecutionResult {
            calls.add("scroll:${direction.displayName}")
            scrollGate?.await()
            return scrollResult
        }

        override fun tapElement(label: String): StepExecutionResult {
            calls.add("tap:$label")
            return tapResult
        }

        override fun enterText(targetHint: String, text: String): StepExecutionResult {
            calls.add("enter:$targetHint=$text")
            return enterTextResult
        }
    }

    private fun createEngine(
        scope: kotlinx.coroutines.CoroutineScope,
        bridge: FakeBridge,
        voice: FakeVoiceEngine = FakeVoiceEngine(),
        history: SpaidyActionHistory = SpaidyActionHistory(),
    ): Triple<SpaidyActionEngine, SpaidyCharacterController, FakeVoiceEngine> {
        val character = SpaidyCharacterController(scope = scope)
        val engine = SpaidyActionEngine(
            scope = scope,
            executor = SpaidyActionExecutor(bridge = bridge, stepTimeoutMs = 2_000L, multiStepDelayMs = 0L),
            history = history,
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isAccessibilityConnected = { bridge.connected },
        )
        return Triple(engine, character, voice)
    }

    @Test
    fun planner_routesPhoneCommandsSeparatelyFromScreenVision() {
        assertTrue(SpaidyActionPlanner.isActionCommand("Spaidy, open YouTube."))
        assertTrue(SpaidyActionPlanner.isActionCommand("Go back."))
        assertTrue(SpaidyActionPlanner.isActionCommand("Scroll down."))
        assertTrue(SpaidyActionPlanner.isActionCommand("Open Settings."))
        assertTrue(SpaidyActionPlanner.isActionCommand("Find the search box and enter Kotlin Compose."))

        // Phase 6 vision explanation stays out of action planner
        assertFalse(SpaidyActionPlanner.isActionCommand("Explain what's on my screen."))
        assertFalse(SpaidyActionPlanner.isActionCommand("What is on my screen?"))
        assertFalse(SpaidyActionPlanner.isActionCommand("Tell me a joke about spiders"))
    }

    @Test
    fun openApp_handlesInstalledAndMissingAppsHonestly_evenWithoutAccessibility() = runTest {
        val bridge = FakeBridge().apply { connected = false }
        val (engine, character, voice) = createEngine(backgroundScope, bridge)

        engine.handleCommand("Spaidy, open YouTube.")
        runCurrent()
        assertEquals(ActionExecutionStatus.COMPLETED, engine.uiState.value.status)
        assertEquals(listOf("open:YouTube"), bridge.calls)
        assertTrue(engine.uiState.value.statusMessage.contains("Opened YouTube"))

        engine.handleCommand("Open NonExistentApp999")
        runCurrent()
        assertEquals(ActionExecutionStatus.FAILED, engine.uiState.value.status)
        assertEquals(SpaidyVisualState.ERROR, character.uiState.value.currentState)
        assertTrue(engine.uiState.value.errorMessage.orEmpty().contains("not installed", ignoreCase = true))
        assertTrue(voice.spoken.isNotEmpty())
    }

    @Test
    fun backAndScroll_executeVerifiedActions_andReportDisabledAccessibilityOrFailure() = runTest {
        val bridge = FakeBridge()
        val (engine, _, _) = createEngine(backgroundScope, bridge)

        engine.handleCommand("Go back.")
        runCurrent()
        assertEquals(ActionExecutionStatus.COMPLETED, engine.uiState.value.status)
        assertEquals("Navigated back.", engine.uiState.value.statusMessage)

        engine.handleCommand("Scroll down.")
        runCurrent()
        assertEquals(ActionExecutionStatus.COMPLETED, engine.uiState.value.status)
        assertTrue(bridge.calls.contains("scroll:down"))

        // Back failure must NOT report success
        bridge.backResult = false
        engine.handleCommand("Go back.")
        runCurrent()
        assertEquals(ActionExecutionStatus.FAILED, engine.uiState.value.status)

        // Disabled accessibility service stops scroll cleanly
        bridge.connected = false
        engine.handleCommand("Scroll up.")
        runCurrent()
        assertEquals(ActionExecutionStatus.FAILED, engine.uiState.value.status)
        assertTrue(engine.uiState.value.errorMessage.orEmpty().contains("Accessibility control is turned off", ignoreCase = true))
    }

    @Test
    fun identifyButtons_listsAccessibleElements_andMasksPasswordFields() = runTest {
        val bridge = FakeBridge().apply {
            currentScreen = AccessibleScreenSnapshot(
                packageName = "com.example.demo",
                visibleText = "Profile | [Protected field] | Save",
                elements = listOf(
                    AccessibleElementInfo("Save", "Button", isClickable = true, isEditable = false, isScrollable = false, isPassword = false),
                    AccessibleElementInfo("[Protected field]", "EditText", isClickable = false, isEditable = false, isScrollable = false, isPassword = true),
                ),
                hasPasswordField = true,
            )
        }
        val (engine, _, _) = createEngine(backgroundScope, bridge)

        engine.handleCommand("Identify buttons")
        runCurrent()
        assertEquals(ActionExecutionStatus.COMPLETED, engine.uiState.value.status)
        assertTrue(engine.uiState.value.statusMessage.contains("Save"))
        assertTrue(engine.uiState.value.statusMessage.contains("masked", ignoreCase = true))

        // Unsupported screen with null snapshot returns honest failure
        bridge.currentScreen = null
        engine.handleCommand("Identify buttons")
        runCurrent()
        assertEquals(ActionExecutionStatus.FAILED, engine.uiState.value.status)
        assertTrue(engine.uiState.value.errorMessage.orEmpty().contains("Unsupported screen", ignoreCase = true))
    }

    @Test
    fun multiStepSearchEntry_tapsSearchThenEntersOrdinaryText() = runTest {
        val bridge = FakeBridge()
        val (engine, _, _) = createEngine(backgroundScope, bridge)

        engine.handleCommand("Find the search box and enter Jetpack Compose")
        runCurrent()

        assertEquals(ActionExecutionStatus.COMPLETED, engine.uiState.value.status)
        assertEquals(2, engine.uiState.value.completedSteps.size)
        assertEquals(listOf("tap:Search", "enter:search=Jetpack Compose"), bridge.calls)
    }

    @Test
    fun policy_blocksPasswordsOtpsBanking_andRequiresConfirmationForConsequentialActions() = runTest {
        val bridge = FakeBridge()
        val (engine, _, _) = createEngine(backgroundScope, bridge)

        // Hard-blocked commands
        val blockedCommands = listOf(
            "Enter password secret in field",
            "Open GPay",
            "Enter 123456 in OTP field",
            "Tap net banking",
        )
        for (cmd in blockedCommands) {
            val decision = SpaidyActionPolicy.evaluatePlan(SpaidyActionPlanner.plan(cmd))
            assertTrue("Expected block for: $cmd", decision is ActionPolicyDecision.Block)
        }

        // Consequential confirmation categories
        val confirmationCases = listOf(
            "Send a message to Raj" to ConfirmationCategory.SEND_MESSAGE,
            "Publish this photo" to ConfirmationCategory.PUBLISH_CONTENT,
            "Delete old notes" to ConfirmationCategory.DELETE_INFO,
            "Buy these headphones" to ConfirmationCategory.MAKE_PURCHASE,
            "Submit this form" to ConfirmationCategory.SUBMIT_FORM,
            "Share my phone number" to ConfirmationCategory.SHARE_PERSONAL_INFO,
            "Change account settings" to ConfirmationCategory.CHANGE_ACCOUNT_SETTINGS,
        )
        for ((cmd, expectedCategory) in confirmationCases) {
            val decision = SpaidyActionPolicy.evaluatePlan(SpaidyActionPlanner.plan(cmd))
            assertTrue("Expected confirmation for: $cmd", decision is ActionPolicyDecision.RequireConfirmation)
            assertEquals(expectedCategory, (decision as ActionPolicyDecision.RequireConfirmation).category)
        }

        // Live screen switch to password/banking screen mid-execution blocks immediately
        bridge.currentScreen = AccessibleScreenSnapshot(
            packageName = "com.phonepe.app",
            visibleText = "Enter UPI PIN",
            elements = emptyList(),
            hasPasswordField = true,
        )
        engine.handleCommand("Find the search box and enter coffee")
        runCurrent()
        assertEquals(ActionExecutionStatus.BLOCKED, engine.uiState.value.status)
        assertTrue(bridge.calls.isEmpty())
    }

    @Test
    fun confirmationAndCancellation_gateExecutionAndCancelImmediately() = runTest {
        val bridge = FakeBridge()
        val history = SpaidyActionHistory()
        val (engine, character, _) = createEngine(backgroundScope, bridge, history = history)

        // Confirmation required before delete
        engine.handleCommand("Delete this draft")
        runCurrent()
        assertEquals(ActionExecutionStatus.AWAITING_CONFIRMATION, engine.uiState.value.status)
        assertNotNull(engine.uiState.value.pendingConfirmation)
        assertTrue(bridge.calls.isEmpty())

        // Cancel pending confirmation -> never executes
        engine.cancelPendingAction()
        runCurrent()
        assertEquals(ActionExecutionStatus.CANCELLED, engine.uiState.value.status)
        assertNull(engine.uiState.value.pendingConfirmation)
        assertTrue(bridge.calls.isEmpty())

        // Approve pending confirmation -> executes
        engine.handleCommand("Send a message to Sam")
        runCurrent()
        assertEquals(ActionExecutionStatus.AWAITING_CONFIRMATION, engine.uiState.value.status)
        engine.approvePendingAction()
        runCurrent()
        assertEquals(ActionExecutionStatus.COMPLETED, engine.uiState.value.status)
        assertEquals(listOf("tap:Send"), bridge.calls)

        // Cancel mid-execution
        val gate = CompletableDeferred<Unit>()
        bridge.scrollGate = gate
        engine.handleCommand("Scroll down")
        runCurrent()
        assertTrue(engine.uiState.value.isRunning)

        engine.cancelActiveAction()
        runCurrent()
        assertEquals(ActionExecutionStatus.CANCELLED, engine.uiState.value.status)
        assertEquals(SpaidyVisualState.IDLE, character.uiState.value.currentState)
        assertTrue(history.entries.value.any { it.status == ActionExecutionStatus.CANCELLED })
    }

    @Test
    fun executor_handlesStepFailureAndMissingNodeWithoutFalseSuccess() = runTest {
        val bridge = FakeBridge().apply {
            tapResult = StepExecutionResult.Failure("Couldn't find an accessible element matching \"Missing\".")
        }
        val (engine, _, _) = createEngine(backgroundScope, bridge)

        engine.handleCommand("Tap Missing")
        runCurrent()

        assertEquals(ActionExecutionStatus.FAILED, engine.uiState.value.status)
        assertTrue(engine.uiState.value.completedSteps.isEmpty())
        assertTrue(engine.uiState.value.errorMessage.orEmpty().contains("Missing"))
    }
}
