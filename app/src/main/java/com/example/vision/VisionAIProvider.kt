package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.ai.SpaidyAIException
import com.example.ai.SpaidyFirebaseInitializer
import com.example.ai.SpaidyAIResult
import com.example.voice.SpaidyLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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
 * Provider-independent multimodal vision contract.
 */
interface VisionAIProvider {
    val primaryModelId: String
    val fallbackModelId: String

    suspend fun analyzeScreen(
        bitmap: Bitmap,
        ocrText: String,
        userQuestion: String,
        preferredLanguage: SpaidyLanguage,
        isScreenshot: Boolean,
        onDelta: (String) -> Unit,
    ): SpaidyAIResult
}

/**
 * Firebase AI Logic multimodal vision implementation (`Firebase.ai` + App Check, NO API key).
 * Primary: `gemini-4-hydrogen` (`ThinkingLevel.LOW`, 25s timeout)
 * Fallback: `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`, 35s timeout)
 */
class GeminiVisionAIProvider(
    context: Context? = null,
    override val primaryModelId: String = PRIMARY_MODEL_ID,
    override val fallbackModelId: String = FALLBACK_MODEL_ID,
) : VisionAIProvider {

    private val appContext: Context? = context?.applicationContext ?: context

    private val systemPrompt = content {
        text(
            """
            You are Spaidy, a friendly, concise, intelligent male AI voice assistant analyzing a screen image shared explicitly by the user.
            Rules:
            - Describe ONLY what is actually visible in the image and/or OCR text provided. NEVER invent unseen buttons, errors, app names, or screen contents.
            - If text is blurry, cut off, or blank/black (for example a protected screen), say so honestly.
            - Do NOT read aloud or repeat sensitive credentials, passwords, OTPs, CVVs, or banking PINs if any appear accidentally.
            - Identify the active app/screen type, key visible buttons/controls, and any visible error message clearly and concisely (2–4 natural sentences suitable for speech).
            - Never claim you tapped, scrolled, typed, or fixed anything automatically.
            - Match the user's language (English, Hindi in Devanagari, or Gujarati in Gujarati script).
            """.trimIndent(),
        )
    }

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel {
        val aiClient = if (appContext != null) {
            val firebaseApp = SpaidyFirebaseInitializer.requireInitialized(appContext)
            Firebase.ai(app = firebaseApp)
        } else {
            Firebase.ai
        }
        return aiClient.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.4f
                topP = 0.9f
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt,
        )
    }

    private val primaryModel by lazy { buildModel(primaryModelId, ThinkingLevel.LOW) }
    private val fallbackModel by lazy { buildModel(fallbackModelId, ThinkingLevel.MINIMAL) }

    override suspend fun analyzeScreen(
        bitmap: Bitmap,
        ocrText: String,
        userQuestion: String,
        preferredLanguage: SpaidyLanguage,
        isScreenshot: Boolean,
        onDelta: (String) -> Unit,
    ): SpaidyAIResult {
        val langName = when (preferredLanguage) {
            SpaidyLanguage.ENGLISH -> "English"
            SpaidyLanguage.HINDI -> "Hindi"
            SpaidyLanguage.GUJARATI -> "Gujarati"
        }
        val sourceLabel = if (isScreenshot) "user-provided screenshot" else "live shared screen"
        val promptContent = content {
            image(bitmap)
            text(
                buildString {
                    appendLine("Source: $sourceLabel")
                    appendLine("User question: ${userQuestion.ifBlank { "What is on my screen?" }}")
                    appendLine("Default reply language if ambiguous: $langName")
                    if (ocrText.isNotBlank()) {
                        appendLine()
                        appendLine("Local OCR text extracted on device (may omit icons/layout):")
                        appendLine(ocrText.take(2500))
                    }
                }.trim(),
            )
        }

        var usedFallback = false
        var activeModelId = primaryModelId
        val accumulated = StringBuilder()

        try {
            val reply = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    streamFromModel(primaryModel, promptContent, accumulated, onDelta)
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                if (accumulated.isNotEmpty()) throw SpaidyAIException.TimedOut(cause = e)
                usedFallback = true
                activeModelId = fallbackModelId
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamFromModel(fallbackModel, promptContent, accumulated, onDelta)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e) || accumulated.isNotEmpty()) throw e
                currentCoroutineContext().ensureActive()
                usedFallback = true
                activeModelId = fallbackModelId
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    streamFromModel(fallbackModel, promptContent, accumulated, onDelta)
                }
            }

            if (reply.isBlank()) {
                throw SpaidyAIException.InvalidResponse("Vision model returned an empty description.")
            }

            return SpaidyAIResult(
                text = reply.trim(),
                modelUsed = activeModelId,
                usedFallback = usedFallback,
            )
        } catch (e: SpaidyAIException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            throw SpaidyAIException.TimedOut(cause = e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Multimodal vision analysis failed (model=$activeModelId)", e)
            throw mapException(e)
        }
    }

    private suspend fun streamFromModel(
        model: GenerativeModel,
        promptContent: com.google.firebase.ai.type.Content,
        accumulated: StringBuilder,
        onDelta: (String) -> Unit,
    ): String {
        model.generateContentStream(promptContent).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onDelta(delta)
            }
        }
        return accumulated.toString()
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_STATUS.containsMatchIn(msg)) return false
            return TRANSIENT_STATUS.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun mapException(e: Exception): SpaidyAIException {
        val msg = e.message.orEmpty().lowercase()
        return when {
            e is QuotaExceededException || "quota" in msg || "rate limit" in msg ||
                "resource_exhausted" in msg || "429" in msg -> SpaidyAIException.RateLimited(cause = e)
            e is RequestTimeoutException || "deadline exceeded" in msg || "504" in msg ->
                SpaidyAIException.TimedOut(cause = e)
            e is ResponseStoppedException ->
                SpaidyAIException.InvalidResponse("Screen analysis stopped early. Please retry.", cause = e)
            "default firebaseapp is not initialized" in msg ||
                ("firebaseapp" in msg && "not initialized" in msg) ->
                SpaidyAIException.FirebaseNotInitialized(cause = e)
            "app check" in msg || "401" in msg || "403" in msg ->
                SpaidyAIException.AuthOrConfig(cause = e)
            e is UnknownHostException || e is IOException ->
                SpaidyAIException.NoInternet()
            e is ServerException || "unavailable" in msg || "overloaded" in msg || "503" in msg ->
                SpaidyAIException.ApiUnavailable(cause = e)
            else -> SpaidyAIException.Unknown(
                message = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Unable to analyze the screen right now.",
                cause = e,
            )
        }
    }

    companion object {
        private const val TAG = "GeminiVisionAIProvider"
        const val PRIMARY_MODEL_ID = "gemini-4-hydrogen"
        const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_STATUS = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_STATUS = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded",
        )
    }
}
