package com.example.voice

import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

/**
 * Central voice session controller orchestrating real microphone recognition,
 * speech output playback, and Phase 2 character animation state synchronization.
 *
 * Guarantees:
 * - No duplicate microphone sessions
 * - No overlapping speech playback
 * - Actual TTS callbacks drive the SPEAKING -> IDLE transitions
 * - Clean extension hook [onFinalTranscript] for Phase 4 AI reasoning
 */
class SpaidyAudioSession(
    private val scope: CoroutineScope,
    private val speechInput: SpaidySpeechInput,
    private val speechOutput: SpaidySpeechOutputPort,
    private val characterController: SpaidyCharacterController,
    private val onFinalTranscript: ((String) -> Unit)? = null,
    private val processingSettleMs: Long = DEFAULT_PROCESSING_SETTLE_MS,
) : SpaidyVoiceEngine {

    private val _snapshot = MutableStateFlow(
        SpaidyVoiceSnapshot(isRecognizerAvailable = speechInput.isAvailable),
    )
    override val snapshot: StateFlow<SpaidyVoiceSnapshot> = _snapshot.asStateFlow()

    private var processingJob: Job? = null
    private var speakingMeterJob: Job? = null
    private var speakEnvelopePhase = 0f

    init {
        attachListeners()
    }

    override fun startListening() {
        val current = _snapshot.value
        if (current.sessionState == SpaidyAudioSessionState.LISTENING) {
            return // Prevent duplicate microphone sessions
        }

        // Interrupt ongoing speech cleanly before activating microphone
        if (current.sessionState == SpaidyAudioSessionState.SPEAKING) {
            speechOutput.stop()
            stopSpeakingMeter()
        }
        processingJob?.cancel()
        processingJob = null

        _snapshot.update { state ->
            state.copy(
                sessionState = SpaidyAudioSessionState.LISTENING,
                partialTranscript = "",
                errorMessage = null,
                rmsLevel = 0f,
                isRecognizerAvailable = speechInput.isAvailable,
            )
        }

        characterController.transitionTo(SpaidyVisualState.LISTENING)
        characterController.updateAudioLevel(0.08f)
        speechInput.startListening(current.settings.language)
    }

    override fun stopListening() {
        if (_snapshot.value.sessionState != SpaidyAudioSessionState.LISTENING) return
        speechInput.stopListening()
        transitionToStopped()
    }

    override fun speakText(text: String) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        // Stop any active microphone session to prevent feedback / overlap
        if (_snapshot.value.sessionState == SpaidyAudioSessionState.LISTENING) {
            speechInput.cancel()
        }
        processingJob?.cancel()
        processingJob = null

        // Stop any previous playback; SpeechOutput also uses QUEUE_FLUSH + utterance ID guard
        if (_snapshot.value.sessionState == SpaidyAudioSessionState.SPEAKING) {
            stopSpeakingMeter()
            speechOutput.stop()
        }

        _snapshot.update { it.copy(errorMessage = null) }
        // Actual SPEAKING state transition fires inside onSpeechStart from TTS callback
        speechOutput.speak(cleanText, _snapshot.value.settings)
    }

    override fun stopAll() {
        processingJob?.cancel()
        processingJob = null
        stopSpeakingMeter()

        val wasListening = _snapshot.value.sessionState == SpaidyAudioSessionState.LISTENING
        val wasSpeaking = _snapshot.value.sessionState == SpaidyAudioSessionState.SPEAKING

        if (wasListening) speechInput.cancel()
        if (wasSpeaking) speechOutput.stop()

        transitionToStopped()
    }

    override fun clearTranscript() {
        _snapshot.update { it.copy(partialTranscript = "", finalTranscript = "", errorMessage = null) }
    }

    override fun updateSettings(settings: SpaidyVoiceSettings) {
        val normalized = settings.normalized()
        _snapshot.update { it.copy(settings = normalized) }
        speechOutput.applySettings(normalized)
    }

    override fun finishProcessing() {
        processingJob?.cancel()
        processingJob = null
        if (_snapshot.value.sessionState == SpaidyAudioSessionState.PROCESSING) {
            _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE, rmsLevel = 0f) }
            characterController.updateAudioLevel(0f)
        }
    }

    override fun onHostPaused() {
        if (_snapshot.value.isAudioActive) {
            stopAll()
        }
    }

    override fun release() {
        processingJob?.cancel()
        processingJob = null
        stopSpeakingMeter()
        speechInput.setListener(null)
        speechOutput.setListener(null)
        speechInput.release()
        speechOutput.release()
    }

    private fun attachListeners() {
        speechInput.setListener(object : SpaidySpeechInput.Listener {
            override fun onReadyForSpeech() {
                if (_snapshot.value.sessionState == SpaidyAudioSessionState.LISTENING) {
                    characterController.transitionTo(SpaidyVisualState.LISTENING)
                }
            }

            override fun onRmsLevelChanged(normalizedLevel: Float) {
                if (_snapshot.value.sessionState != SpaidyAudioSessionState.LISTENING) return
                val clamped = normalizedLevel.coerceIn(0f, 1f)
                _snapshot.update { it.copy(rmsLevel = clamped) }
                // Feed REAL microphone RMS amplitude directly to the Phase 2 character rig
                characterController.updateAudioLevel(clamped)
            }

            override fun onPartialResult(text: String) {
                if (_snapshot.value.sessionState != SpaidyAudioSessionState.LISTENING) return
                _snapshot.update { it.copy(partialTranscript = text, errorMessage = null) }
            }

            override fun onEndOfSpeech() {
                if (_snapshot.value.sessionState == SpaidyAudioSessionState.LISTENING) {
                    _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.PROCESSING, rmsLevel = 0f) }
                    characterController.updateAudioLevel(0f)
                    characterController.transitionTo(SpaidyVisualState.THINKING)
                }
            }

            override fun onFinalResult(text: String) {
                processingJob?.cancel()
                _snapshot.update { state ->
                    state.copy(
                        sessionState = SpaidyAudioSessionState.PROCESSING,
                        partialTranscript = "",
                        finalTranscript = text,
                        rmsLevel = 0f,
                        errorMessage = null,
                    )
                }
                characterController.updateAudioLevel(0f)
                characterController.transitionTo(SpaidyVisualState.THINKING)

                // Phase 4 integration hook receives final recognized text here
                val hook = onFinalTranscript
                if (hook != null) {
                    hook.invoke(text)
                } else {
                    // In Phase 3 (no AI brain), settle gracefully back to IDLE after brief thinking beat
                    processingJob = scope.launch {
                        delay(processingSettleMs)
                        if (_snapshot.value.sessionState == SpaidyAudioSessionState.PROCESSING) {
                            _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE) }
                            characterController.transitionTo(SpaidyVisualState.IDLE)
                        }
                    }
                }
            }

            override fun onError(message: String, recoverable: Boolean) {
                processingJob?.cancel()
                _snapshot.update { state ->
                    state.copy(
                        sessionState = SpaidyAudioSessionState.ERROR,
                        partialTranscript = "",
                        rmsLevel = 0f,
                        errorMessage = message,
                    )
                }
                characterController.updateAudioLevel(0f)
                characterController.triggerError()
            }
        })

        speechOutput.setListener(object : SpaidySpeechOutputPort.Listener {
            override fun onEngineReady(available: Boolean) {
                _snapshot.update { state ->
                    state.copy(
                        isTtsReady = available,
                        errorMessage = if (!available && state.errorMessage == null) null else state.errorMessage,
                    )
                }
            }

            override fun onVoicesUpdated(
                voices: List<SpaidyVoiceOption>,
                activeVoiceId: String?,
                activeIsLikelyMale: Boolean,
                languageSupported: Boolean,
            ) {
                _snapshot.update { state ->
                    state.copy(
                        availableVoices = voices,
                        activeVoiceId = activeVoiceId,
                        activeVoiceIsLikelyMale = activeIsLikelyMale,
                        isLanguageAvailable = languageSupported,
                    )
                }
            }

            override fun onSpeechStart(utteranceId: String) {
                processingJob?.cancel()
                _snapshot.update { state ->
                    state.copy(
                        sessionState = SpaidyAudioSessionState.SPEAKING,
                        errorMessage = null,
                    )
                }
                characterController.transitionTo(SpaidyVisualState.SPEAKING)
                startSpeakingMeter()
            }

            override fun onSpeechDone(utteranceId: String) {
                stopSpeakingMeter()
                if (_snapshot.value.sessionState == SpaidyAudioSessionState.SPEAKING) {
                    _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE, rmsLevel = 0f) }
                    characterController.updateAudioLevel(0f)
                    characterController.transitionTo(SpaidyVisualState.IDLE)
                }
            }

            override fun onSpeechStopped(utteranceId: String) {
                stopSpeakingMeter()
                if (_snapshot.value.sessionState == SpaidyAudioSessionState.SPEAKING) {
                    transitionToStopped()
                }
            }

            override fun onSpeechError(message: String) {
                stopSpeakingMeter()
                _snapshot.update { state ->
                    state.copy(
                        sessionState = SpaidyAudioSessionState.ERROR,
                        rmsLevel = 0f,
                        errorMessage = message,
                    )
                }
                characterController.updateAudioLevel(0f)
                characterController.triggerError()
            }
        })
    }

    private fun transitionToStopped() {
        _snapshot.update { state ->
            state.copy(
                sessionState = SpaidyAudioSessionState.STOPPED,
                partialTranscript = "",
                rmsLevel = 0f,
            )
        }
        characterController.updateAudioLevel(0f)
        characterController.transitionTo(SpaidyVisualState.IDLE)
    }

    private fun startSpeakingMeter() {
        speakingMeterJob?.cancel()
        speakEnvelopePhase = 0f
        speakingMeterJob = scope.launch {
            while (isActive && _snapshot.value.sessionState == SpaidyAudioSessionState.SPEAKING) {
                speakEnvelopePhase += 0.34f
                val pulse = 0.25f + 0.50f * abs(sin(speakEnvelopePhase)) +
                    0.20f * abs(sin(speakEnvelopePhase * 2.3f + 0.6f))
                val level = pulse.coerceIn(0.18f, 0.95f)
                _snapshot.update { it.copy(rmsLevel = level) }
                characterController.updateAudioLevel(level)
                delay(60L)
            }
        }
    }

    private fun stopSpeakingMeter() {
        speakingMeterJob?.cancel()
        speakingMeterJob = null
    }

    companion object {
        const val DEFAULT_PROCESSING_SETTLE_MS = 650L
    }
}
