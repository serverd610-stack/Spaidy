package com.example.ai

import com.example.voice.SpaidyLanguage
import com.example.voice.SpaidyVoiceEngine

/**
 * Processed output ready for display and natural TTS speech playback.
 */
data class ProcessedAIResponse(
    val displayText: String,
    val speechText: String,
    val detectedLanguage: SpaidyLanguage,
)

/**
 * Validates raw AI responses, detects reply script language (English / Hindi / Gujarati),
 * sanitizes markdown for natural voice readout, and dispatches to the Phase 3 voice engine.
 */
class AIResponseHandler(
    private val voiceEngine: SpaidyVoiceEngine,
) {
    fun process(rawText: String, fallbackLanguage: SpaidyLanguage = SpaidyLanguage.ENGLISH): ProcessedAIResponse {
        val cleanedDisplay = rawText.trim()
        if (cleanedDisplay.isEmpty()) {
            throw SpaidyAIException.InvalidResponse()
        }
        val speechReady = sanitizeForSpeech(cleanedDisplay)
        if (speechReady.isEmpty()) {
            throw SpaidyAIException.InvalidResponse()
        }
        val language = detectLanguage(cleanedDisplay, fallbackLanguage)
        return ProcessedAIResponse(
            displayText = cleanedDisplay,
            speechText = speechReady,
            detectedLanguage = language,
        )
    }

    fun speak(response: ProcessedAIResponse) {
        val currentSettings = voiceEngine.snapshot.value.settings
        if (currentSettings.language != response.detectedLanguage &&
            shouldAutoMatchLanguage(response.detectedLanguage)
        ) {
            voiceEngine.updateSettings(currentSettings.copy(language = response.detectedLanguage))
        }
        voiceEngine.speakText(response.speechText)
    }

    /**
     * Auto-switches TTS voice locale only when the reply clearly uses Hindi/Gujarati script
     * or when returning from a script-specific turn to English.
     */
    private fun shouldAutoMatchLanguage(detected: SpaidyLanguage): Boolean =
        detected == SpaidyLanguage.HINDI || detected == SpaidyLanguage.GUJARATI

    fun detectLanguage(text: String, fallbackLanguage: SpaidyLanguage = SpaidyLanguage.ENGLISH): SpaidyLanguage {
        var devanagariCount = 0
        var gujaratiCount = 0
        var latinCount = 0

        for (ch in text) {
            when (ch.code) {
                in 0x0900..0x097F -> devanagariCount++
                in 0x0A80..0x0AFF -> gujaratiCount++
                in 'A'.code..'Z'.code, in 'a'.code..'z'.code -> latinCount++
            }
        }

        return when {
            gujaratiCount >= 2 && gujaratiCount >= devanagariCount -> SpaidyLanguage.GUJARATI
            devanagariCount >= 2 && devanagariCount > gujaratiCount -> SpaidyLanguage.HINDI
            latinCount >= 3 -> SpaidyLanguage.ENGLISH
            else -> fallbackLanguage
        }
    }

    fun sanitizeForSpeech(text: String): String {
        return text
            .replace(CODE_FENCE_REGEX, " ")
            .replace(INLINE_CODE_REGEX, "$1")
            .replace(MARKDOWN_LINK_REGEX, "$1")
            .replace(BOLD_ITALIC_REGEX, "$1")
            .replace(HEADER_PREFIX_REGEX, "")
            .replace(BULLET_PREFIX_REGEX, "")
            .replace(MULTI_WHITESPACE_REGEX, " ")
            .trim()
    }

    companion object {
        private val CODE_FENCE_REGEX = Regex("```[\\s\\S]*?```")
        private val INLINE_CODE_REGEX = Regex("`([^`]+)`")
        private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
        private val BOLD_ITALIC_REGEX = Regex("[*_~]{1,3}([^*_~]+)[*_~]{1,3}")
        private val HEADER_PREFIX_REGEX = Regex("(?m)^#{1,6}\\s+")
        private val BULLET_PREFIX_REGEX = Regex("(?m)^\\s*[-*•]\\s+")
        private val MULTI_WHITESPACE_REGEX = Regex("\\s+")
    }
}
