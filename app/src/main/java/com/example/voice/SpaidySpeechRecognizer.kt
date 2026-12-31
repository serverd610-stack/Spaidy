package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.R

/**
 * Android SpeechRecognizer implementation of [SpaidySpeechInput].
 * Strictly uses live microphone input with no hardcoded transcripts or stored audio.
 * Ensures all SpeechRecognizer interactions occur on the main thread and resets cleanly
 * when interrupted or encountering recognizer-busy errors.
 */
class SpaidySpeechRecognizer(
    context: Context,
) : SpaidySpeechInput {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var listener: SpaidySpeechInput.Listener? = null
    private var recognizer: SpeechRecognizer? = null
    private var isListeningActive = false

    override val isAvailable: Boolean
        get() = runCatching {
            SpeechRecognizer.isRecognitionAvailable(appContext)
        }.getOrDefault(false)

    override fun setListener(listener: SpaidySpeechInput.Listener?) {
        this.listener = listener
    }

    override fun startListening(language: SpaidyLanguage) {
        postMain {
            if (!isAvailable) {
                listener?.onError(
                    message = appContext.getString(R.string.error_stt_unavailable),
                    recoverable = false,
                )
                return@postMain
            }

            // Guard against overlapping microphone sessions
            if (isListeningActive) {
                return@postMain
            }

            val instance = ensureRecognizer()
            if (instance == null) {
                listener?.onError(
                    message = appContext.getString(R.string.error_stt_unavailable),
                    recoverable = false,
                )
                return@postMain
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47Tag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.bcp47Tag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1300L)
            }

            try {
                isListeningActive = true
                instance.startListening(intent)
            } catch (_: SecurityException) {
                isListeningActive = false
                listener?.onError(
                    message = appContext.getString(R.string.error_stt_permission),
                    recoverable = true,
                )
            } catch (_: Throwable) {
                isListeningActive = false
                resetRecognizerInstance()
                listener?.onError(
                    message = appContext.getString(R.string.error_stt_generic),
                    recoverable = true,
                )
            }
        }
    }

    override fun stopListening() {
        postMain {
            if (!isListeningActive) return@postMain
            isListeningActive = false
            runCatching { recognizer?.stopListening() }
        }
    }

    override fun cancel() {
        postMain {
            isListeningActive = false
            runCatching { recognizer?.cancel() }
        }
    }

    override fun release() {
        postMain {
            isListeningActive = false
            listener = null
            resetRecognizerInstance()
        }
    }

    private fun ensureRecognizer(): SpeechRecognizer? {
        recognizer?.let { return it }
        return try {
            SpeechRecognizer.createSpeechRecognizer(appContext).also { instance ->
                instance.setRecognitionListener(createRecognitionListener())
                recognizer = instance
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun resetRecognizerInstance() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun createRecognitionListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            listener?.onReadyForSpeech()
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            // Android RMS typically ranges from -2 dB (silence) to ~10 dB (loud speech)
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            listener?.onRmsLevelChanged(normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            isListeningActive = false
            listener?.onEndOfSpeech()
        }

        override fun onError(error: Int) {
            isListeningActive = false
            val (messageRes, shouldReset) = when (error) {
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    R.string.error_stt_permission to false
                SpeechRecognizer.ERROR_NO_MATCH ->
                    R.string.error_stt_no_match to false
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                    R.string.error_stt_timeout to false
                SpeechRecognizer.ERROR_AUDIO ->
                    R.string.error_stt_audio to true
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                -> R.string.error_stt_network to false
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                    R.string.error_stt_busy to true
                else -> R.string.error_stt_generic to true
            }
            if (shouldReset) {
                resetRecognizerInstance()
            }
            listener?.onError(appContext.getString(messageRes), recoverable = true)
        }

        override fun onResults(results: Bundle?) {
            isListeningActive = false
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                listener?.onFinalResult(text)
            } else {
                listener?.onError(appContext.getString(R.string.error_stt_no_match), recoverable = true)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                listener?.onPartialResult(text)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun postMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
