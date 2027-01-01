package com.example.ai

/**
 * Role marker for multi-turn conversation history passed to any [SpaidyAIProvider].
 */
enum class SpaidyChatRole(val wireValue: String) {
    USER("user"),
    MODEL("model");

    companion object {
        fun fromWireValue(value: String): SpaidyChatRole =
            if (value.equals("model", ignoreCase = true) || value.equals("assistant", ignoreCase = true)) {
                MODEL
            } else {
                USER
            }
    }
}

/**
 * Single conversation turn kept provider-independent.
 */
data class SpaidyChatTurn(
    val role: SpaidyChatRole,
    val text: String,
)

/**
 * Completed AI generation result including which actual model answered.
 */
data class SpaidyAIResult(
    val text: String,
    val modelUsed: String,
    val usedFallback: Boolean,
)

/**
 * Explicit typed error hierarchy for transparent, honest failure handling.
 * Never replaced with fake/hardcoded assistant replies.
 */
sealed class SpaidyAIException(
    val userMessage: String,
    cause: Throwable? = null,
) : Exception(userMessage, cause) {
    class NoInternet(
        message: String = "No internet connection. Connect to the network and try again.",
    ) : SpaidyAIException(message)

    class RateLimited(
        message: String = "AI quota or rate limit reached right now. Wait a moment and retry.",
        cause: Throwable? = null,
    ) : SpaidyAIException(message, cause)

    class ApiUnavailable(
        message: String = "Spaidy's AI service is temporarily unavailable. Please try again shortly.",
        cause: Throwable? = null,
    ) : SpaidyAIException(message, cause)

    class TimedOut(
        message: String = "The AI response took too long and timed out. Please try again.",
        cause: Throwable? = null,
    ) : SpaidyAIException(message, cause)

    class InvalidResponse(
        message: String = "Received an empty or invalid response from the AI model. Please retry.",
        cause: Throwable? = null,
    ) : SpaidyAIException(message, cause)

    class AuthOrConfig(
        message: String = "AI security verification (App Check) failed. Verify app setup and try again.",
        cause: Throwable? = null,
    ) : SpaidyAIException(message, cause)

    class FirebaseNotInitialized(
        message: String = "Firebase is not initialized in this build (com.spaidy.ai). Check google-services.json and rebuild the app.",
        cause: Throwable? = null,
    ) : SpaidyAIException(message, cause)

    class Cancelled(
        message: String = "Request cancelled.",
        cause: Throwable? = null,
    ) : SpaidyAIException(message, cause)

    class Unknown(
        message: String = "Unable to generate a response right now. Please try again.",
        cause: Throwable? = null,
    ) : SpaidyAIException(message, cause)
}

/**
 * Provider-independent AI contract. Swap [GeminiAIProvider] for any future backend or
 * model without touching [SpaidyBrain], [ConversationManager], or the UI layer.
 */
interface SpaidyAIProvider {
    val primaryModelId: String
    val fallbackModelId: String

    suspend fun generateReplyStream(
        prompt: String,
        history: List<SpaidyChatTurn>,
        systemInstruction: String,
        onDelta: (String) -> Unit,
    ): SpaidyAIResult
}
