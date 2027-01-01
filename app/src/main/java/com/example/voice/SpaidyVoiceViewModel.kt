package com.example.voice

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AIResponseHandler
import com.example.ai.ConversationManager
import com.example.ai.FirebaseInitStatus
import com.example.ai.GeminiAIProvider
import com.example.ai.SpaidyBrain
import com.example.ai.SpaidyBrainUiState
import com.example.ai.SpaidyFirebaseInitializer
import com.example.control.AndroidPhoneControlBridge
import com.example.control.SpaidyAccessibilityService
import com.example.control.SpaidyActionEngine
import com.example.control.SpaidyActionExecutor
import com.example.control.SpaidyActionHistory
import com.example.control.SpaidyActionHistoryEntry
import com.example.control.SpaidyActionPlanner
import com.example.control.SpaidyActionUiState
import com.example.memory.SpaidyDatabase
import com.example.memory.SpaidyMemoryRepository
import com.example.overlay.SpaidyOverlayService
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.animation.SpaidyCharacterUiState
import com.example.ui.model.SpaidyVisualState
import com.example.vision.GeminiVisionAIProvider
import com.example.vision.ScreenCaptureManager
import com.example.vision.ScreenCaptureService
import com.example.vision.ScreenCaptureState
import com.example.vision.ScreenImageProcessor
import com.example.vision.SpaidyVisionEngine
import com.example.vision.SpaidyVisionUiState
import com.example.wakeword.SpaidyWakeWordEngine
import com.example.wakeword.TapToTalkFallbackWakeWordEngine
import com.example.wakeword.WakeWordSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lifecycle-safe AndroidViewModel hosting Phase 2 character animations,
 * Phase 3 voice I/O infrastructure, and the Phase 4 AI intelligence brain.
 * Releases all audio/TTS/STT/coroutine resources cleanly in [onCleared].
 */
class SpaidyVoiceViewModel(
    application: Application,
) : AndroidViewModel(application) {

    val characterController = SpaidyCharacterController(scope = viewModelScope)

    private val speechRecognizer = SpaidySpeechRecognizer(application)
    private val speechOutput = SpaidySpeechOutput(application)

    private val memoryRepository = SpaidyMemoryRepository(
        dao = SpaidyDatabase.getInstance(application).memoryDao(),
    )
    private val conversationManager = ConversationManager(memoryStore = memoryRepository)
    private val aiProvider = GeminiAIProvider(context = application)
    private val visionProvider = GeminiVisionAIProvider(context = application)

    val voiceEngine: SpaidyVoiceEngine = SpaidyAudioSession(
        scope = viewModelScope,
        speechInput = speechRecognizer,
        speechOutput = speechOutput,
        characterController = characterController,
        onFinalTranscript = { transcript ->
            handleIncomingPrompt(transcript, speakResponse = true)
        },
    )

    private val responseHandler = AIResponseHandler(voiceEngine = voiceEngine)
    private val wakeWordEngine: SpaidyWakeWordEngine = TapToTalkFallbackWakeWordEngine()

    val brain = SpaidyBrain(
        scope = viewModelScope,
        aiProvider = aiProvider,
        conversationManager = conversationManager,
        responseHandler = responseHandler,
        voiceEngine = voiceEngine,
        characterController = characterController,
        isNetworkAvailable = { checkNetworkConnected(application) },
    )

    val visionEngine = SpaidyVisionEngine(
        scope = viewModelScope,
        visionProvider = visionProvider,
        conversationManager = conversationManager,
        responseHandler = responseHandler,
        voiceEngine = voiceEngine,
        characterController = characterController,
        isNetworkAvailable = { checkNetworkConnected(application) },
    )

    val actionHistory = SpaidyActionHistory.shared
    val actionEngine = SpaidyActionEngine(
        scope = viewModelScope,
        executor = SpaidyActionExecutor(AndroidPhoneControlBridge(application)),
        history = actionHistory,
        responseHandler = responseHandler,
        voiceEngine = voiceEngine,
        characterController = characterController,
    )

    val characterUiState: StateFlow<SpaidyCharacterUiState> = characterController.uiState
    val voiceSnapshot: StateFlow<SpaidyVoiceSnapshot> = voiceEngine.snapshot
    val brainUiState: StateFlow<SpaidyBrainUiState> = brain.uiState
    val visionUiState: StateFlow<SpaidyVisionUiState> = visionEngine.uiState
    val screenCaptureState: StateFlow<ScreenCaptureState> = ScreenCaptureManager.state
    val actionUiState: StateFlow<SpaidyActionUiState> = actionEngine.uiState
    val actionHistoryEntries: StateFlow<List<SpaidyActionHistoryEntry>> = actionHistory.entries
    val accessibilityConnected: StateFlow<Boolean> = SpaidyAccessibilityService.isConnected
    val wakeWordSnapshot: StateFlow<WakeWordSnapshot> = wakeWordEngine.snapshot

    init {
        val persisted = SpaidyVoiceSettingsStore.load(application)
        voiceEngine.updateSettings(persisted)
        viewModelScope.launch {
            SpaidyFirebaseInitializer.status.collect { initStatus ->
                if (initStatus is FirebaseInitStatus.Failed) {
                    brain.reportInitializationError(initStatus.reason)
                }
            }
        }
        viewModelScope.launch {
            SpaidyAccessibilityService.isConnected.collect { connected ->
                actionEngine.refreshAccessibilityStatus(
                    connected || SpaidyAccessibilityService.isEnabledInSettings(application),
                )
            }
        }
    }

    private fun handleIncomingPrompt(text: String, speakResponse: Boolean) {
        when {
            ScreenImageProcessor.classifyScreenIntent(text) -> {
                brain.cancelActiveRequest()
                actionEngine.cancelActiveAction(silent = true)
                visionEngine.analyzeCurrentScreen(userQuestion = text, speakResponse = speakResponse)
            }
            SpaidyActionPlanner.isActionCommand(text) -> {
                brain.cancelActiveRequest()
                visionEngine.cancelAnalysis()
                actionEngine.handleCommand(text, speakResponse = speakResponse)
            }
            else -> {
                visionEngine.cancelAnalysis()
                actionEngine.cancelActiveAction(silent = true)
                brain.processInput(text, speakResponse = speakResponse)
            }
        }
    }

    fun executeActionCommand(command: String, speakResponse: Boolean = true) {
        SpaidyOverlayService.pauseAudio(getApplication())
        brain.cancelActiveRequest()
        visionEngine.cancelAnalysis()
        if (voiceSnapshot.value.isAudioActive) {
            voiceEngine.stopAll()
        }
        actionEngine.handleCommand(command, speakResponse = speakResponse)
    }

    fun approvePendingAction() {
        actionEngine.approvePendingAction(speakResponse = true)
    }

    fun cancelPendingAction() {
        actionEngine.cancelPendingAction(speakResponse = false)
    }

    fun cancelActiveAction() {
        actionEngine.cancelActiveAction()
    }

    fun clearActionStatus() {
        actionEngine.clearStatus()
    }

    fun toggleListening() {
        SpaidyOverlayService.pauseAudio(getApplication())
        brain.cancelActiveRequest()
        visionEngine.cancelAnalysis()
        actionEngine.cancelActiveAction(silent = true)
        if (voiceSnapshot.value.sessionState == SpaidyAudioSessionState.LISTENING) {
            voiceEngine.stopListening()
        } else {
            voiceEngine.startListening()
        }
    }

    fun stopAudio() {
        brain.cancelActiveRequest()
        visionEngine.cancelAnalysis()
        actionEngine.cancelActiveAction()
        voiceEngine.stopAll()
    }

    fun cancelAiRequest() {
        brain.cancelActiveRequest()
        visionEngine.cancelAnalysis()
        actionEngine.cancelActiveAction()
    }

    fun sendTextMessage(text: String, speakResponse: Boolean = true) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (voiceSnapshot.value.isAudioActive) {
            voiceEngine.stopAll()
        }
        handleIncomingPrompt(clean, speakResponse = speakResponse)
    }

    fun analyzeCurrentScreen(
        question: String = SpaidyVisionEngine.DEFAULT_SCREEN_QUESTION,
        speakResponse: Boolean = true,
    ) {
        brain.cancelActiveRequest()
        if (voiceSnapshot.value.isAudioActive) {
            voiceEngine.stopAll()
        }
        visionEngine.analyzeCurrentScreen(question, speakResponse = speakResponse)
    }

    fun analyzeScreenshotUri(
        uri: Uri,
        question: String = SpaidyVisionEngine.DEFAULT_SCREENSHOT_QUESTION,
        speakResponse: Boolean = true,
    ) {
        brain.cancelActiveRequest()
        if (voiceSnapshot.value.isAudioActive) {
            voiceEngine.stopAll()
        }
        val app = getApplication<Application>()
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                ScreenImageProcessor.decodeScaledBitmapFromUri(app, uri)
            }
            if (bitmap == null) {
                ScreenCaptureManager.setError("Could not load that image. Please try another screenshot.")
                return@launch
            }
            visionEngine.analyzeBitmap(
                bitmap = bitmap,
                userQuestion = question,
                isScreenshot = true,
                speakResponse = speakResponse,
            )
        }
    }

    fun stopScreenSharing() {
        visionEngine.cancelAnalysis()
        ScreenCaptureService.stop(getApplication())
    }

    fun speakText(text: String) {
        voiceEngine.speakText(text)
    }

    fun speakLastReply() {
        brain.speakLastReply()
    }

    fun clearTranscript() {
        brain.clearDisplay()
        voiceEngine.clearTranscript()
    }

    fun updateSettings(settings: SpaidyVoiceSettings) {
        SpaidyVoiceSettingsStore.save(getApplication(), settings)
        voiceEngine.updateSettings(settings)
    }

    fun updateWakeWordEnabled(enabled: Boolean) {
        val current = wakeWordSnapshot.value.config
        wakeWordEngine.updateConfig(current.copy(enabled = enabled))
    }

    fun setSaveHistoryEnabled(enabled: Boolean) {
        brain.setSaveHistoryEnabled(enabled)
    }

    fun setUseApprovedMemories(enabled: Boolean) {
        brain.setUseApprovedMemories(enabled)
    }

    fun saveApprovedMemory(label: String, value: String) {
        brain.saveApprovedMemory(label, value)
    }

    fun deleteApprovedMemory(id: Long) {
        brain.deleteApprovedMemory(id)
    }

    fun clearConversationHistory() {
        brain.clearConversationHistory()
    }

    fun clearAllApprovedMemories() {
        brain.clearAllApprovedMemories()
    }

    fun selectAnimationState(state: SpaidyVisualState) {
        if (voiceSnapshot.value.sessionState == SpaidyAudioSessionState.IDLE ||
            voiceSnapshot.value.sessionState == SpaidyAudioSessionState.STOPPED
        ) {
            characterController.enableSimulatedAudioSignal()
        }
        if (state == SpaidyVisualState.ERROR) {
            characterController.triggerError()
        } else {
            characterController.transitionTo(state)
        }
    }

    fun onHostPaused() {
        brain.cancelActiveRequest()
        voiceEngine.onHostPaused()
        characterController.setPaused(true)
    }

    fun onHostResumed() {
        SpaidyOverlayService.pauseAudio(getApplication())
        characterController.setPaused(false)
        actionEngine.refreshAccessibilityStatus(
            SpaidyAccessibilityService.isEnabledInSettings(getApplication()),
        )
    }

    override fun onCleared() {
        brain.cancelActiveRequest()
        visionEngine.cancelAnalysis()
        actionEngine.cancelActiveAction(silent = true)
        wakeWordEngine.release()
        voiceEngine.release()
        super.onCleared()
    }

    private fun checkNetworkConnected(application: Application): Boolean {
        return try {
            val manager = application.getSystemService(ConnectivityManager::class.java) ?: return true
            val network = manager.activeNetwork ?: return false
            val capabilities = manager.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: SecurityException) {
            true
        }
    }
}
