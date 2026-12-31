package com.example.voice

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight shared persistence store synchronizing Phase 3 voice preferences
 * (male voice preference, language, speech rate, volume, selected voice ID)
 * between [SpaidyVoiceViewModel] and the Phase 5 floating assistant service.
 */
object SpaidyVoiceSettingsStore {
    private const val PREFS_NAME = "spaidy_voice_prefs"
    private const val KEY_LANGUAGE = "language_name"
    private const val KEY_RATE = "speech_rate"
    private const val KEY_VOLUME = "volume"
    private const val KEY_PREFER_MALE = "prefer_male_voice"
    private const val KEY_SELECTED_VOICE_ID = "selected_voice_id"

    private val _settings = MutableStateFlow(SpaidyVoiceSettings())
    val settings: StateFlow<SpaidyVoiceSettings> = _settings.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context): SpaidyVoiceSettings {
        val prefs = prefs(context)
        val langName = prefs.getString(KEY_LANGUAGE, SpaidyLanguage.ENGLISH.name)
        val language = SpaidyLanguage.entries.firstOrNull { it.name == langName } ?: SpaidyLanguage.ENGLISH
        val loadedSettings = SpaidyVoiceSettings(
            language = language,
            speechRate = prefs.getFloat(KEY_RATE, 1.0f),
            volume = prefs.getFloat(KEY_VOLUME, 1.0f),
            preferMaleVoice = prefs.getBoolean(KEY_PREFER_MALE, true),
            selectedVoiceId = prefs.getString(KEY_SELECTED_VOICE_ID, null),
        ).normalized()
        _settings.value = loadedSettings
        loaded = true
        return loadedSettings
    }

    fun ensureLoaded(context: Context): SpaidyVoiceSettings =
        if (loaded) _settings.value else load(context)

    fun save(context: Context, settings: SpaidyVoiceSettings) {
        val normalized = settings.normalized()
        _settings.value = normalized
        loaded = true
        prefs(context).edit()
            .putString(KEY_LANGUAGE, normalized.language.name)
            .putFloat(KEY_RATE, normalized.speechRate)
            .putFloat(KEY_VOLUME, normalized.volume)
            .putBoolean(KEY_PREFER_MALE, normalized.preferMaleVoice)
            .putString(KEY_SELECTED_VOICE_ID, normalized.selectedVoiceId)
            .apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
