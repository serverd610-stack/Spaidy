package com.example.voice

import androidx.annotation.StringRes
import com.example.R
import java.util.Locale

enum class SpaidyLanguage(
    val bcp47Tag: String,
    val locale: Locale,
    @StringRes val labelRes: Int,
    @StringRes val sampleTextRes: Int,
    val nativeName: String,
) {
    ENGLISH(
        bcp47Tag = "en-US",
        locale = Locale.US,
        labelRes = R.string.lang_english,
        sampleTextRes = R.string.settings_sample_en,
        nativeName = "EN",
    ),
    HINDI(
        bcp47Tag = "hi-IN",
        locale = Locale.forLanguageTag("hi-IN"),
        labelRes = R.string.lang_hindi,
        sampleTextRes = R.string.settings_sample_hi,
        nativeName = "हि",
    ),
    GUJARATI(
        bcp47Tag = "gu-IN",
        locale = Locale.forLanguageTag("gu-IN"),
        labelRes = R.string.lang_gujarati,
        sampleTextRes = R.string.settings_sample_gu,
        nativeName = "ગુ",
    ),
}

/**
 * Metadata describing an actual voice reported by the device's TextToSpeech engine.
 * [isLikelyMale] is strictly best-effort heuristic metadata from the voice label/name;
 * it does not guarantee vocal timbre on third-party engines.
 */
data class SpaidyVoiceOption(
    val id: String,
    val displayName: String,
    val localeTag: String,
    val isLikelyMale: Boolean,
    val requiresNetwork: Boolean,
)

data class SpaidyVoiceSettings(
    val language: SpaidyLanguage = SpaidyLanguage.ENGLISH,
    val speechRate: Float = 1.0f,
    val volume: Float = 1.0f,
    val preferMaleVoice: Boolean = true,
    val selectedVoiceId: String? = null,
) {
    fun normalized(): SpaidyVoiceSettings = copy(
        speechRate = speechRate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE),
        volume = volume.coerceIn(0f, 1f),
    )

    companion object {
        const val MIN_SPEECH_RATE = 0.5f
        const val MAX_SPEECH_RATE = 1.75f
    }
}
