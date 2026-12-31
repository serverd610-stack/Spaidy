package com.example

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AIResponseHandler
import com.example.ai.ConversationManager
import com.example.ai.SpaidyAIProvider
import com.example.ai.SpaidyAIResult
import com.example.ai.SpaidyBrain
import com.example.ai.SpaidyBrainStatus
import com.example.ai.SpaidyChatTurn
import com.example.control.AccessibleScreenSnapshot
import com.example.control.ActionExecutionStatus
import com.example.control.PhoneControlBridge
import com.example.control.ScrollDirection
import com.example.control.SpaidyActionEngine
import com.example.control.SpaidyActionExecutor
import com.example.control.SpaidyActionHistory
import com.example.control.SpaidyActionPlanner
import com.example.control.StepExecutionResult
import com.example.memory.ApprovedMemoryEntity
import com.example.memory.ConversationMessageEntity
import com.example.memory.SpaidyMemoryStore
import com.example.overlay.SpaidyOverlayStateHolder
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import com.example.vision.ScreenAnalysisPrep
import com.example.vision.ScreenCaptureManager
import com.example.vision.ScreenImageProcessor
import com.example.vision.SpaidyVisionEngine
import com.example.vision.VisionAIProvider
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyLanguage
import com.example.voice.SpaidyVoiceEngine
import com.example.voice.SpaidyVoiceSettings
import com.example.voice.SpaidyVoiceSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpaidyIntegrationTest {

    private class MemoryStoreStub : SpaidyMemoryStore {
        private var nextId = 1L
        private val items = mutableListOf<ConversationMessageEntity>()
        private val _history = MutableStateFlow<List<ConversationMessageEntity>>(emptyList())
        private val _memories = MutableStateFlow<List<ApprovedMemoryEntity>>(emptyList())
        override val conversationHistory: Flow<List<ConversationMessageEntity>> = _history.asStateFlow()
        override val approvedMemories: Flow<List<ApprovedMemoryEntity>> = _memories.asStateFlow()
        override suspend fun getRecentHistory(limit: Int): List<ConversationMessageEntity> = items.takeLast(limit)
        override suspend fun getApprovedMemoryList(): List<ApprovedMemoryEntity> = emptyList()
        override suspend fun appendMessage(role: String, content: String, languageTag: String, modelUsed: String) {
            items.add(ConversationMessageEntity(nextId++, role, content, languageTag, modelUsed))
            _history.value = items.toList()
        }
        override suspend fun clearConversationHistory() {
            items.clear()
            _history.value = emptyList()
        }
        override suspend fun saveApprovedMemory(label: String, value: String) {}
        override suspend fun deleteApprovedMemory(id: Long) {}
        override suspend fun clearAllApprovedMemories() {}
    }

    private class VoiceEngineStub : SpaidyVoiceEngine {
        private val _snapshot = MutableStateFlow(SpaidyVoiceSnapshot())
        override val snapshot: StateFlow<SpaidyVoiceSnapshot> = _snapshot.asStateFlow()
        var stopAllCount = 0
        override fun startListening() { _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.LISTENING) } }
        override fun stopListening() { _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE) } }
        override fun speakText(text: String) { _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.SPEAKING) } }
        override fun stopAll() {
            stopAllCount++
            _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.STOPPED) }
        }
        override fun clearTranscript() {}
        override fun updateSettings(settings: SpaidyVoiceSettings) { _snapshot.update { it.copy(settings = settings) } }
        override fun finishProcessing() {
            if (_snapshot.value.sessionState == SpaidyAudioSessionState.PROCESSING) {
                _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE) }
            }
        }
        override fun onHostPaused() {}
        override fun release() {}
    }

    @Test
    fun appIdentityAndPermissions_matchFinalReleaseSpec() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("SPAIDY", context.getString(R.string.app_name))
        assertEquals("V1.0 FINAL", context.getString(R.string.spaidy_phase_badge))

        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse(requested.contains("android.permission.QUERY_ALL_PACKAGES"))
        assertFalse(requested.contains("android.permission.READ_EXTERNAL_STORAGE"))
        assertFalse(requested.contains("android.permission.READ_MEDIA_IMAGES"))
        assertFalse(requested.contains("android.permission.READ_MEDIA_VIDEO"))
    }

    @Test
    fun threeWayRouting_cleanlySeparatesVisionPhoneControlAndChat() {
        val visionQueries = listOf(
            "Explain what's on my screen.",
            "What is on my screen?",
            "Explain this error",
        )
        for (q in visionQueries) {
            assertTrue("Expected vision intent for: $q", ScreenImageProcessor.classifyScreenIntent(q))
            assertFalse("Vision query must not trigger phone control: $q", SpaidyActionPlanner.isActionCommand(q))
        }

        val controlQueries = listOf(
            "Spaidy, open YouTube.",
            "Go back.",
            "Scroll down.",
            "Open Settings.",
            "Find the search box and enter Lo-fi music",
        )
        for (q in controlQueries) {
            assertFalse("Control command must not trigger vision: $q", ScreenImageProcessor.classifyScreenIntent(q))
            assertTrue("Expected control intent for: $q", SpaidyActionPlanner.isActionCommand(q))
        }

        val chatQueries = listOf(
            "Tell me a quick joke.",
            "How do Kotlin coroutines work?",
        )
        for (q in chatQueries) {
            assertFalse("Chat should not trigger vision: $q", ScreenImageProcessor.classifyScreenIntent(q))
            assertFalse("Chat should not trigger control: $q", SpaidyActionPlanner.isActionCommand(q))
        }
    }

    @Test
    fun sharedActionHistory_isBoundedAndSynchronizedAcrossModules() {
        SpaidyActionHistory.shared.clear()
        repeat(SpaidyActionHistory.DEFAULT_MAX_ENTRIES + 10) { idx ->
            SpaidyActionHistory.shared.record(
                command = "cmd-$idx",
                plannedSummary = "step-$idx",
                status = ActionExecutionStatus.COMPLETED,
                detailMessage = "ok-$idx",
            )
        }
        assertEquals(SpaidyActionHistory.DEFAULT_MAX_ENTRIES, SpaidyActionHistory.shared.entries.value.size)
        assertTrue(SpaidyActionHistory.shared.entries.value.first().command.endsWith("34"))
        SpaidyActionHistory.shared.clear()
    }

    @Test
    fun overlayAndScreenCaptureState_resetCleanlyOnStop() {
        SpaidyOverlayStateHolder.setRunning(true)
        SpaidyOverlayStateHolder.setExpanded(true)
        SpaidyOverlayStateHolder.setMicActive(true)
        SpaidyOverlayStateHolder.setRunning(false)

        val overlay = SpaidyOverlayStateHolder.status.value
        assertFalse(overlay.isRunning)
        assertFalse(overlay.isExpanded)
        assertFalse(overlay.isMicActive)

        ScreenCaptureManager.stopCapture(markRevoked = false)
        assertFalse(ScreenCaptureManager.state.value.isSharing)
        assertFalse(ScreenCaptureManager.state.value.isAnalyzing)
    }

    @Test
    fun integratedModules_coordinateCharacterStateAndStopCleanly() = runTest {
        val memory = MemoryStoreStub()
        val voice = VoiceEngineStub()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val responseHandler = AIResponseHandler(voice)
        val history = SpaidyActionHistory()

        val brain = SpaidyBrain(
            scope = backgroundScope,
            aiProvider = object : SpaidyAIProvider {
                override val primaryModelId = "gemini-4-hydrogen"
                override val fallbackModelId = "gemini-3.5-flash-lite"
                override suspend fun generateReplyStream(
                    prompt: String,
                    history: List<SpaidyChatTurn>,
                    systemInstruction: String,
                    onDelta: (String) -> Unit,
                ) = SpaidyAIResult("Ready!", "gemini-4-hydrogen", false)
            },
            conversationManager = ConversationManager(memory),
            responseHandler = responseHandler,
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
        )

        val vision = SpaidyVisionEngine(
            scope = backgroundScope,
            visionProvider = object : VisionAIProvider {
                override val primaryModelId = "gemini-4-hydrogen"
                override val fallbackModelId = "gemini-3.5-flash-lite"
                override suspend fun analyzeScreen(
                    bitmap: Bitmap,
                    ocrText: String,
                    userQuestion: String,
                    preferredLanguage: SpaidyLanguage,
                    isScreenshot: Boolean,
                    onDelta: (String) -> Unit,
                ) = SpaidyAIResult("Clear screen", "gemini-4-hydrogen", false)
            },
            conversationManager = ConversationManager(memory),
            responseHandler = responseHandler,
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
            imagePrep = { ScreenAnalysisPrep(it, "", false, false) },
            onStateSynced = { _, _, _, _ -> },
            onAnalyzingChanged = {},
        )

        val actions = SpaidyActionEngine(
            scope = backgroundScope,
            executor = SpaidyActionExecutor(
                bridge = object : PhoneControlBridge {
                    override fun isAccessibilityConnected() = true
                    override fun getScreenSnapshot(): AccessibleScreenSnapshot? = null
                    override fun openInstalledApp(appQuery: String) = StepExecutionResult.Success("Opened $appQuery")
                    override fun performBack() = true
                    override suspend fun performScroll(direction: ScrollDirection) = StepExecutionResult.Success("Scrolled")
                    override fun tapElement(label: String) = StepExecutionResult.Success("Tapped")
                    override fun enterText(targetHint: String, text: String) = StepExecutionResult.Success("Typed")
                },
                multiStepDelayMs = 0L,
            ),
            history = history,
            responseHandler = responseHandler,
            voiceEngine = voice,
            characterController = character,
            isAccessibilityConnected = { true },
        )

        // Chat completes cleanly
        brain.processInput("Hello Spaidy", speakResponse = false)
        runCurrent()
        assertEquals(SpaidyBrainStatus.IDLE, brain.uiState.value.status)
        assertEquals(SpaidyVisualState.IDLE, character.uiState.value.currentState)

        // Vision honesty when sharing off
        vision.analyzeCurrentScreen("What is on my screen?", speakResponse = false)
        runCurrent()
        assertEquals(SpaidyVisualState.ERROR, character.uiState.value.currentState)

        // Safe phone action completes cleanly and logs into history
        actions.handleCommand("Open Settings", speakResponse = false)
        runCurrent()
        assertEquals(ActionExecutionStatus.COMPLETED, actions.uiState.value.status)
        assertEquals(SpaidyVisualState.IDLE, character.uiState.value.currentState)
        assertEquals(1, history.entries.value.size)

        // Pause halts character background loops cleanly
        character.setPaused(true)
        assertTrue(character.uiState.value.isPaused)
    }
}
