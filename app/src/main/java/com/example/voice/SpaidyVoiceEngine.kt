package com.example.voice

import kotlinx.coroutines.flow.StateFlow

/**
 * High-level voice infrastructure state machine owned by [SpaidyAudioSession].
 */
enum class SpaidyAudioSessionState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    STOPPED,
    ERROR,
}

/**
 * Complete observable state exposed by [SpaidyVoiceEngine] to the UI and future Phase 4 AI layer.
 */
data class SpaidyVoiceSnapshot(
    val sessionState: SpaidyAudioSessionState = SpaidyAudioSessionState.IDLE,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val rmsLevel: Float = 0f,
    val isRecognizerAvailable: Boolean = true,
    val isTtsReady: Boolean = false,
    val isLanguageAvailable: Boolean = true,
    val availableVoices: List<SpaidyVoiceOption> = emptyList(),
    val activeVoiceId: String? = null,
    val activeVoiceIsLikelyMale: Boolean = false,
    val errorMessage: String? = null,
    val settings: SpaidyVoiceSettings = SpaidyVoiceSettings(),
) {
    val hasActiveTranscript: Boolean
        get() = partialTranscript.isNotBlank() || finalTranscript.isNotBlank()

    val isAudioActive: Boolean
        get() = sessionState == SpaidyAudioSessionState.LISTENING ||
            sessionState == SpaidyAudioSessionState.PROCESSING ||
            sessionState == SpaidyAudioSessionState.SPEAKING
}

/**
 * Provider-independent speech input contract (backed by Android SpeechRecognizer in Phase 3).
 */
interface SpaidySpeechInput {
    val isAvailable: Boolean
    fun setListener(listener: Listener?)
    fun startListening(language: SpaidyLanguage)
    fun stopListening()
    fun cancel()
    fun release()

    interface Listener {
        fun onReadyForSpeech()
        fun onRmsLevelChanged(normalizedLevel: Float)
        fun onPartialResult(text: String)
        fun onFinalResult(text: String)
        fun onEndOfSpeech()
        fun onError(message: String, recoverable: Boolean)
    }
}

/**
 * Provider-independent speech output contract (backed by Android TextToSpeech in Phase 3,
 * replaceable with cloud/neural voice providers in future phases).
 */
interface SpaidySpeechOutputPort {
    fun setListener(listener: Listener?)
    fun applySettings(settings: SpaidyVoiceSettings)
    fun speak(text: String, settings: SpaidyVoiceSettings)
    fun stop()
    fun release()

    interface Listener {
        fun onEngineReady(available: Boolean)
        fun onVoicesUpdated(
            voices: List<SpaidyVoiceOption>,
            activeVoiceId: String?,
            activeIsLikelyMale: Boolean,
            languageSupported: Boolean,
        )
        fun onSpeechStart(utteranceId: String)
        fun onSpeechDone(utteranceId: String)
        fun onSpeechStopped(utteranceId: String)
        fun onSpeechError(message: String)
    }
}

/**
 * Reusable voice engine interface kept completely decoupled from AI reasoning.
 * Phase 4 can invoke [speakText] directly to voice AI responses through the active output engine.
 */
interface SpaidyVoiceEngine {
    val snapshot: StateFlow<SpaidyVoiceSnapshot>

    fun startListening()
    fun stopListening()
    fun speakText(text: String)
    fun stopAll()
    fun clearTranscript()
    fun updateSettings(settings: SpaidyVoiceSettings)
    fun finishProcessing() {}
    fun onHostPaused()
    fun release()
}
