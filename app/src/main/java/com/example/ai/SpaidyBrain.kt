package com.example.ai

import com.example.memory.ApprovedMemoryEntity
import com.example.memory.ConversationMessageEntity
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyLanguage
import com.example.voice.SpaidyVoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Lifecycle states of the Phase 4 AI intelligence pipeline.
 */
enum class SpaidyBrainStatus {
    IDLE,
    THINKING,
    STREAMING,
    SPEAKING,
    CANCELLED,
    ERROR,
}

/**
 * Observable UI state combining active AI generation, conversation history,
 * explicitly approved memories, and honest error messages.
 */
data class SpaidyBrainUiState(
    val status: SpaidyBrainStatus = SpaidyBrainStatus.IDLE,
    val activeUserPrompt: String = "",
    val streamingReply: String = "",
    val finalReply: String = "",
    val detectedLanguage: SpaidyLanguage = SpaidyLanguage.ENGLISH,
    val lastModelUsed: String = "",
    val usedFallbackModel: Boolean = false,
    val errorMessage: String? = null,
    val history: List<ConversationMessageEntity> = emptyList(),
    val approvedMemories: List<ApprovedMemoryEntity> = emptyList(),
    val saveHistoryEnabled: Boolean = true,
    val useApprovedMemories: Boolean = true,
) {
    val isBusy: Boolean
        get() = status == SpaidyBrainStatus.THINKING || status == SpaidyBrainStatus.STREAMING

    val hasReply: Boolean
        get() = streamingReply.isNotBlank() || finalReply.isNotBlank()
}

/**
 * Orchestrates the complete Phase 4 intelligence pipeline:
 * User speech/text -> [ConversationManager] context -> [SpaidyAIProvider] streaming
 * -> [AIResponseHandler] -> [SpaidyVoiceEngine] TTS -> Phase 2 character animations.
 *
 * Guarantees:
 * - Immediate interruption & cancellation support
 * - Never substitutes fake/mock answers on error
 * - Transparently reports model used & error details
 * - Never saves conversation turns into permanent approved memory automatically
 */
class SpaidyBrain(
    private val scope: CoroutineScope,
    private val aiProvider: SpaidyAIProvider,
    private val conversationManager: ConversationManager,
    private val responseHandler: AIResponseHandler,
    private val voiceEngine: SpaidyVoiceEngine,
    private val characterController: SpaidyCharacterController,
    private val isNetworkAvailable: () -> Boolean,
) {
    private val _uiState = MutableStateFlow(SpaidyBrainUiState())
    val uiState: StateFlow<SpaidyBrainUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    init {
        scope.launch {
            conversationManager.historyFlow.collect { messages ->
                _uiState.update { it.copy(history = messages) }
            }
        }
        scope.launch {
            conversationManager.approvedMemoriesFlow.collect { memories ->
                _uiState.update { it.copy(approvedMemories = memories) }
            }
        }
        scope.launch {
            voiceEngine.snapshot.collect { voiceSnap ->
                if (_uiState.value.status == SpaidyBrainStatus.SPEAKING &&
                    (voiceSnap.sessionState == SpaidyAudioSessionState.IDLE ||
                        voiceSnap.sessionState == SpaidyAudioSessionState.STOPPED ||
                        voiceSnap.sessionState == SpaidyAudioSessionState.ERROR)
                ) {
                    _uiState.update { it.copy(status = SpaidyBrainStatus.IDLE) }
                }
            }
        }
    }

    fun processInput(
        rawInput: String,
        speakResponse: Boolean = true,
    ) {
        val cleanInput = rawInput.trim()
        if (cleanInput.isEmpty()) return

        // Cancel any previous in-flight generation cleanly to avoid overlapping replies
        activeJob?.cancel()
        activeJob = null

        val preferredLanguage = voiceEngine.snapshot.value.settings.language
        val inputLanguage = responseHandler.detectLanguage(cleanInput, preferredLanguage)

        // Check real network connectivity before starting a remote request
        if (!isNetworkAvailable()) {
            val offlineError = SpaidyAIException.NoInternet().userMessage
            _uiState.update {
                it.copy(
                    status = SpaidyBrainStatus.ERROR,
                    activeUserPrompt = cleanInput,
                    streamingReply = "",
                    errorMessage = offlineError,
                )
            }
            characterController.triggerError()
            voiceEngine.finishProcessing()
            return
        }

        _uiState.update {
            it.copy(
                status = SpaidyBrainStatus.THINKING,
                activeUserPrompt = cleanInput,
                streamingReply = "",
                finalReply = "",
                detectedLanguage = inputLanguage,
                errorMessage = null,
            )
        }
        characterController.updateAudioLevel(0f)
        characterController.transitionTo(SpaidyVisualState.THINKING)

        val saveHistory = _uiState.value.saveHistoryEnabled
        val useMemories = _uiState.value.useApprovedMemories

        activeJob = scope.launch {
            try {
                val contextTurns = if (saveHistory) {
                    conversationManager.loadContextTurns()
                } else {
                    emptyList()
                }
                val systemInstruction = conversationManager.buildSystemInstruction(
                    preferredLanguage = inputLanguage,
                    includeApprovedMemories = useMemories,
                )

                val streamed = StringBuilder()
                val result = aiProvider.generateReplyStream(
                    prompt = cleanInput,
                    history = contextTurns,
                    systemInstruction = systemInstruction,
                    onDelta = { delta ->
                        streamed.append(delta)
                        _uiState.update { state ->
                            state.copy(
                                status = SpaidyBrainStatus.STREAMING,
                                streamingReply = streamed.toString(),
                            )
                        }
                    },
                )

                val processed = responseHandler.process(
                    rawText = result.text,
                    fallbackLanguage = inputLanguage,
                )

                conversationManager.saveExchange(
                    userMessage = cleanInput,
                    assistantReply = processed.displayText,
                    replyLanguageTag = processed.detectedLanguage.bcp47Tag,
                    modelUsed = result.modelUsed,
                    saveHistoryEnabled = saveHistory,
                )

                _uiState.update { state ->
                    state.copy(
                        status = if (speakResponse) SpaidyBrainStatus.SPEAKING else SpaidyBrainStatus.IDLE,
                        streamingReply = "",
                        finalReply = processed.displayText,
                        detectedLanguage = processed.detectedLanguage,
                        lastModelUsed = result.modelUsed,
                        usedFallbackModel = result.usedFallback,
                        errorMessage = null,
                    )
                }

                if (speakResponse) {
                    responseHandler.speak(processed)
                } else {
                    voiceEngine.finishProcessing()
                    characterController.transitionTo(SpaidyVisualState.IDLE)
                }
            } catch (_: CancellationException) {
                _uiState.update { state ->
                    state.copy(
                        status = SpaidyBrainStatus.CANCELLED,
                        streamingReply = "",
                    )
                }
                voiceEngine.finishProcessing()
                if (characterController.uiState.value.currentState == SpaidyVisualState.THINKING) {
                    characterController.transitionTo(SpaidyVisualState.IDLE)
                }
            } catch (e: SpaidyAIException) {
                _uiState.update { state ->
                    state.copy(
                        status = SpaidyBrainStatus.ERROR,
                        streamingReply = "",
                        errorMessage = e.userMessage,
                    )
                }
                voiceEngine.finishProcessing()
                characterController.triggerError()
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(
                        status = SpaidyBrainStatus.ERROR,
                        streamingReply = "",
                        errorMessage = e.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Unable to complete the AI request. Please try again.",
                    )
                }
                voiceEngine.finishProcessing()
                characterController.triggerError()
            } finally {
                activeJob = null
            }
        }
    }

    fun cancelActiveRequest() {
        val hadJob = activeJob != null
        activeJob?.cancel()
        activeJob = null
        if (hadJob || _uiState.value.isBusy) {
            _uiState.update { state ->
                state.copy(
                    status = SpaidyBrainStatus.CANCELLED,
                    streamingReply = "",
                )
            }
            voiceEngine.finishProcessing()
            characterController.transitionTo(SpaidyVisualState.IDLE)
        }
    }

    fun clearDisplay() {
        _uiState.update { state ->
            state.copy(
                status = SpaidyBrainStatus.IDLE,
                activeUserPrompt = "",
                streamingReply = "",
                finalReply = "",
                errorMessage = null,
            )
        }
    }

    fun reportInitializationError(message: String) {
        if (message.isBlank()) return
        _uiState.update { state ->
            if (state.status == SpaidyBrainStatus.IDLE || state.status == SpaidyBrainStatus.ERROR) {
                state.copy(
                    status = SpaidyBrainStatus.ERROR,
                    errorMessage = message,
                )
            } else {
                state
            }
        }
    }

    fun speakLastReply() {
        val text = _uiState.value.finalReply.ifBlank { _uiState.value.streamingReply }
        if (text.isBlank()) return
        val processed = responseHandler.process(text, _uiState.value.detectedLanguage)
        responseHandler.speak(processed)
    }

    fun setSaveHistoryEnabled(enabled: Boolean) {
        _uiState.update { it.copy(saveHistoryEnabled = enabled) }
    }

    fun setUseApprovedMemories(enabled: Boolean) {
        _uiState.update { it.copy(useApprovedMemories = enabled) }
    }

    fun saveApprovedMemory(label: String, value: String) {
        scope.launch {
            conversationManager.saveApprovedMemory(label, value)
        }
    }

    fun deleteApprovedMemory(id: Long) {
        scope.launch {
            conversationManager.deleteApprovedMemory(id)
        }
    }

    fun clearConversationHistory() {
        scope.launch {
            conversationManager.clearHistory()
            _uiState.update { it.copy(activeUserPrompt = "", finalReply = "", streamingReply = "") }
        }
    }

    fun clearAllApprovedMemories() {
        scope.launch {
            conversationManager.clearAllApprovedMemories()
        }
    }
}
