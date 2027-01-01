package com.example.ai

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.UnknownHostException

/**
 * Firebase AI Logic implementation of [SpaidyAIProvider].
 *
 * Security & Quota notes:
 * - Uses Firebase AI Logic (`Firebase.ai`) backed by App Check — NO client-side API key needed.
 * - Primary model: `gemini-4-hydrogen` with `ThinkingLevel.LOW` (never `MINIMAL`, which throws HTTP 400).
 * - Fallback model: `gemini-3.5-flash-lite` with `ThinkingLevel.MINIMAL`.
 * - Neither model requires Cloud Billing; standard free-tier quotas apply.
 * - Automatically fails over ONLY on transient failures (timeout, HTTP 429/503/504, overload).
 * - Never fails over on HTTP 400/401/403, App Check errors, or coroutine cancellation.
 * - Never returns mock or hardcoded fallback text.
 */
class GeminiAIProvider(
    context: Context? = null,
    override val primaryModelId: String = PRIMARY_MODEL_ID,
    override val fallbackModelId: String = FALLBACK_MODEL_ID,
) : SpaidyAIProvider {

    private val appContext: Context? = context?.applicationContext ?: context

    private data class ModelPair(
        val systemInstruction: String,
        val primary: GenerativeModel,
        val fallback: GenerativeModel,
    )

    @Volatile
    private var cachedModels: ModelPair? = null

    private fun getOrCreateModels(systemInstruction: String): ModelPair {
        val current = cachedModels
        if (current != null && current.systemInstruction == systemInstruction) {
            return current
        }
        synchronized(this) {
            val recheck = cachedModels
            if (recheck != null && recheck.systemInstruction == systemInstruction) {
                return recheck
            }
            val created = ModelPair(
                systemInstruction = systemInstruction,
                primary = buildModel(
                    modelName = primaryModelId,
                    level = ThinkingLevel.LOW,
                    systemInstruction = systemInstruction,
                ),
                fallback = buildModel(
                    modelName = fallbackModelId,
                    level = ThinkingLevel.MINIMAL,
                    systemInstruction = systemInstruction,
                ),
            )
            cachedModels = created
            return created
        }
    }

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String,
    ): GenerativeModel {
        val instructionContent = content { text(systemInstruction) }
        val aiClient = if (appContext != null) {
            val firebaseApp = SpaidyFirebaseInitializer.requireInitialized(appContext)
            Firebase.ai(app = firebaseApp)
        } else {
            Firebase.ai
        }
        return aiClient.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.7f
                topP = 0.92f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = instructionContent,
        )
    }

    override suspend fun generateReplyStream(
        prompt: String,
        history: List<SpaidyChatTurn>,
        systemInstruction: String,
        onDelta: (String) -> Unit,
    ): SpaidyAIResult {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            throw SpaidyAIException.InvalidResponse("Please say or type something first.")
        }

        val models = try {
            getOrCreateModels(systemInstruction)
        } catch (e: SpaidyAIException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize Firebase AI models", e)
            throw mapException(e)
        }

        val firebaseHistory: List<Content> = history
            .filter { it.text.isNotBlank() }
            .map { turn ->
                content(role = turn.role.wireValue) { text(turn.text) }
            }

        var usedFallback = false
        var activeModelId = primaryModelId
        val accumulated = StringBuilder()

        try {
            val text = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    streamFromModel(
                        model = models.primary,
                        history = firebaseHistory,
                        prompt = cleanPrompt,
                        accumulated = accumulated,
                        onDelta = onDelta,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model $primaryModelId timed out after ${PRIMARY_TIMEOUT_MS}ms; trying fallback", e)
                if (accumulated.isNotEmpty()) {
                    throw SpaidyAIException.TimedOut(cause = e)
                }
                usedFallback = true
                activeModelId = fallbackModelId
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamFromModel(
                        model = models.fallback,
                        history = firebaseHistory,
                        prompt = cleanPrompt,
                        accumulated = accumulated,
                        onDelta = onDelta,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e) || accumulated.isNotEmpty()) {
                    throw e
                }
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model $primaryModelId hit transient failure; trying fallback $fallbackModelId", e)
                usedFallback = true
                activeModelId = fallbackModelId
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamFromModel(
                        model = models.fallback,
                        history = firebaseHistory,
                        prompt = cleanPrompt,
                        accumulated = accumulated,
                        onDelta = onDelta,
                    )
                }
            }

            if (text.isBlank()) {
                throw SpaidyAIException.InvalidResponse()
            }

            return SpaidyAIResult(
                text = text.trim(),
                modelUsed = activeModelId,
                usedFallback = usedFallback,
            )
        } catch (e: SpaidyAIException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI streaming timed out (fallback=$usedFallback)", e)
            throw SpaidyAIException.TimedOut(cause = e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI call failed (model=$activeModelId)", e)
            throw mapException(e)
        }
    }

    private suspend fun streamFromModel(
        model: GenerativeModel,
        history: List<Content>,
        prompt: String,
        accumulated: StringBuilder,
        onDelta: (String) -> Unit,
    ): String {
        val chat = model.startChat(history = history)
        chat.sendMessageStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onDelta(delta)
            }
        }
        return accumulated.toString()
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun mapException(e: Exception): SpaidyAIException {
        val message = e.message.orEmpty().lowercase()
        return when {
            e is QuotaExceededException ||
                "quota" in message ||
                "rate limit" in message ||
                "resource_exhausted" in message ||
                "resource exhausted" in message ||
                "too many requests" in message ||
                HTTP_429_REGEX.containsMatchIn(message) -> SpaidyAIException.RateLimited(cause = e)

            e is RequestTimeoutException ||
                "deadline exceeded" in message ||
                HTTP_504_REGEX.containsMatchIn(message) -> SpaidyAIException.TimedOut(cause = e)

            e is ResponseStoppedException -> SpaidyAIException.InvalidResponse(
                message = "The reply was stopped before finishing. Try a shorter question.",
                cause = e,
            )

            "default firebaseapp is not initialized" in message ||
                ("firebaseapp" in message && "not initialized" in message) ->
                SpaidyAIException.FirebaseNotInitialized(cause = e)

            "app check" in message ||
                HTTP_401_403_REGEX.containsMatchIn(message) -> SpaidyAIException.AuthOrConfig(cause = e)

            e is UnknownHostException ||
                (e is IOException && ("unable to resolve" in message || "network" in message || "failed to connect" in message)) ->
                SpaidyAIException.NoInternet()

            e is ServerException ||
                "unavailable" in message ||
                "overloaded" in message ||
                "high demand" in message ||
                HTTP_503_REGEX.containsMatchIn(message) -> SpaidyAIException.ApiUnavailable(cause = e)

            else -> SpaidyAIException.Unknown(
                message = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Unable to reach Spaidy's AI service right now.",
                cause = e,
            )
        }
    }

    companion object {
        private const val TAG = "GeminiAIProvider"
        const val PRIMARY_MODEL_ID = "gemini-4-hydrogen"
        const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val HTTP_429_REGEX = Regex("\\b429\\b")
        private val HTTP_503_REGEX = Regex("\\b503\\b")
        private val HTTP_504_REGEX = Regex("\\b504\\b")
        private val HTTP_401_403_REGEX = Regex("\\b(?:401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
    }
}
