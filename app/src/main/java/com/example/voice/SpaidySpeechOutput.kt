package com.example.voice

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.R
import java.util.Locale
import java.util.UUID

/**
 * Android TextToSpeech implementation of [SpaidySpeechOutputPort].
 * Inspects actual installed voices on the device and never falsely claims a specific
 * male voice is available unless reported by the active TTS engine.
 */
class SpaidySpeechOutput(
    context: Context,
) : SpaidySpeechOutputPort, TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var listener: SpaidySpeechOutputPort.Listener? = null
    private var textToSpeech: TextToSpeech? = null
    private var isInitialized = false
    private var currentSettings = SpaidyVoiceSettings()
    private var activeUtteranceId: String? = null
    private var isReleased = false

    init {
        textToSpeech = try {
            TextToSpeech(appContext, this)
        } catch (_: Throwable) {
            null
        }
    }

    override fun setListener(listener: SpaidySpeechOutputPort.Listener?) {
        this.listener = listener
        if (isInitialized) {
            postMain {
                listener?.onEngineReady(available = true)
                refreshVoices(currentSettings)
            }
        }
    }

    override fun onInit(status: Int) {
        if (isReleased) return
        val tts = textToSpeech
        if (status != TextToSpeech.SUCCESS || tts == null) {
            isInitialized = false
            postMain { listener?.onEngineReady(available = false) }
            return
        }

        isInitialized = true
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId == null || utteranceId != activeUtteranceId) return
                postMain { listener?.onSpeechStart(utteranceId) }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == null || utteranceId != activeUtteranceId) return
                activeUtteranceId = null
                postMain { listener?.onSpeechDone(utteranceId) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == null || utteranceId != activeUtteranceId) return
                activeUtteranceId = null
                postMain { listener?.onSpeechError(appContext.getString(R.string.error_tts_failed)) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId == null || utteranceId != activeUtteranceId) return
                activeUtteranceId = null
                postMain { listener?.onSpeechError(appContext.getString(R.string.error_tts_failed)) }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId == null || utteranceId != activeUtteranceId) return
                activeUtteranceId = null
                postMain { listener?.onSpeechStopped(utteranceId) }
            }
        })

        postMain {
            listener?.onEngineReady(available = true)
            applySettings(currentSettings)
        }
    }

    override fun applySettings(settings: SpaidyVoiceSettings) {
        currentSettings = settings.normalized()
        if (!isInitialized) return
        refreshVoices(currentSettings)
    }

    override fun speak(text: String, settings: SpaidyVoiceSettings) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        currentSettings = settings.normalized()
        val tts = textToSpeech
        if (!isInitialized || tts == null) {
            postMain { listener?.onSpeechError(appContext.getString(R.string.error_tts_unavailable)) }
            return
        }

        val languageSupported = configureLanguageAndVoice(tts, currentSettings)
        if (!languageSupported) {
            postMain { listener?.onSpeechError(appContext.getString(R.string.error_tts_language_missing)) }
            return
        }

        // Interrupt any active utterance cleanly and invalidate stale callbacks
        val previousId = activeUtteranceId
        if (previousId != null) {
            activeUtteranceId = null
            tts.stop()
        }

        val nextId = "spaidy_utt_${UUID.randomUUID()}"
        activeUtteranceId = nextId

        tts.setSpeechRate(currentSettings.speechRate)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, currentSettings.volume)
        }

        val result = tts.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, nextId)
        if (result == TextToSpeech.ERROR) {
            activeUtteranceId = null
            postMain { listener?.onSpeechError(appContext.getString(R.string.error_tts_failed)) }
        }
    }

    override fun stop() {
        val cancelledId = activeUtteranceId
        activeUtteranceId = null
        try {
            textToSpeech?.stop()
        } catch (_: Throwable) {
            // Ignore shutdown races
        }
        if (cancelledId != null) {
            postMain { listener?.onSpeechStopped(cancelledId) }
        }
    }

    override fun release() {
        isReleased = true
        activeUtteranceId = null
        listener = null
        try {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        } catch (_: Throwable) {
            // Ignore platform teardown errors
        }
        textToSpeech = null
        isInitialized = false
    }

    private fun refreshVoices(settings: SpaidyVoiceSettings) {
        val tts = textToSpeech ?: return
        val langResult = tts.isLanguageAvailable(settings.language.locale)
        val langSupported = langResult != TextToSpeech.LANG_MISSING_DATA &&
            langResult != TextToSpeech.LANG_NOT_SUPPORTED

        val matchingVoices = queryInstalledVoices(tts, settings.language.locale)
        val chosenVoice = pickBestVoice(matchingVoices, settings)

        if (langSupported) {
            tts.language = settings.language.locale
            if (chosenVoice != null) {
                runCatching { tts.voice = chosenVoice }
            }
        }

        val options = matchingVoices.map { voice ->
            SpaidyVoiceOption(
                id = voice.name,
                displayName = formatVoiceLabel(voice),
                localeTag = voice.locale.toLanguageTag(),
                isLikelyMale = isLikelyMaleVoice(voice),
                requiresNetwork = voice.isNetworkConnectionRequired,
            )
        }

        val activeVoice = chosenVoice ?: runCatching { tts.voice }.getOrNull()
        val activeId = activeVoice?.name
        val activeIsMale = activeVoice?.let(::isLikelyMaleVoice) ?: false

        postMain {
            listener?.onVoicesUpdated(
                voices = options,
                activeVoiceId = activeId,
                activeIsLikelyMale = activeIsMale,
                languageSupported = langSupported,
            )
        }
    }

    private fun configureLanguageAndVoice(tts: TextToSpeech, settings: SpaidyVoiceSettings): Boolean {
        val langResult = tts.isLanguageAvailable(settings.language.locale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            refreshVoices(settings)
            return false
        }

        tts.language = settings.language.locale
        val candidates = queryInstalledVoices(tts, settings.language.locale)
        val chosen = pickBestVoice(candidates, settings)
        if (chosen != null) {
            runCatching { tts.voice = chosen }
        }
        return true
    }

    private fun queryInstalledVoices(tts: TextToSpeech, locale: Locale): List<Voice> {
        val allVoices = runCatching { tts.voices }.getOrNull() ?: return emptyList()
        val targetLang = locale.language.lowercase(Locale.ROOT)
        return allVoices
            .filter { voice -> voice.locale.language.lowercase(Locale.ROOT) == targetLang }
            .sortedWith(
                compareByDescending<Voice> { !it.isNetworkConnectionRequired }
                    .thenByDescending { isLikelyMaleVoice(it) }
                    .thenByDescending { it.quality }
                    .thenBy { it.name },
            )
    }

    private fun pickBestVoice(candidates: List<Voice>, settings: SpaidyVoiceSettings): Voice? {
        if (candidates.isEmpty()) return null
        // Honour explicit user choice first if still available on device
        settings.selectedVoiceId?.let { chosenId ->
            candidates.firstOrNull { it.name == chosenId }?.let { return it }
        }
        // Prefer local, high-quality voices marked likely male only when requested & present
        if (settings.preferMaleVoice) {
            candidates.firstOrNull { !it.isNetworkConnectionRequired && isLikelyMaleVoice(it) }?.let { return it }
            candidates.firstOrNull { isLikelyMaleVoice(it) }?.let { return it }
        }
        return candidates.firstOrNull { !it.isNetworkConnectionRequired } ?: candidates.first()
    }

    private fun isLikelyMaleVoice(voice: Voice): Boolean {
        val lowerName = voice.name.lowercase(Locale.ROOT)
        val featureText = voice.features?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
        val explicitMaleTokens = listOf("male", "-man", "masculine", "guy", "daniel", "arthur", "rishi", "prabhat")
        val explicitFemaleTokens = listOf("female", "woman", "feminine", "girl", "samantha", "lekha", "aditi")
        if (explicitFemaleTokens.any { lowerName.contains(it) || featureText.contains(it) }) return false
        return explicitMaleTokens.any { lowerName.contains(it) || featureText.contains(it) }
    }

    private fun formatVoiceLabel(voice: Voice): String {
        val localeTag = voice.locale.toLanguageTag()
        val quality = when {
            voice.quality >= Voice.QUALITY_HIGH -> "HD"
            voice.quality >= Voice.QUALITY_NORMAL -> "Std"
            else -> "Low"
        }
        val mode = if (voice.isNetworkConnectionRequired) "Net" else "Local"
        val shortName = voice.name
            .substringAfterLast('-')
            .uppercase(Locale.ROOT)
            .take(8)
        return "$shortName · $localeTag ($quality · $mode)"
    }

    private fun postMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
