package com.example.vision

import android.graphics.Bitmap
import com.example.ai.AIResponseHandler
import com.example.ai.ConversationManager
import com.example.ai.SpaidyAIException
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import com.example.voice.SpaidyVoiceEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Result snapshot emitted to the UI by [SpaidyVisionEngine].
 */
data class SpaidyVisionUiState(
    val isAnalyzing: Boolean = false,
    val activeQuestion: String = "",
    val streamingAnalysis: String = "",
    val lastAnalysis: String = "",
    val lastSourceTag: String = "",
    val lastModelUsed: String = "",
    val usedLocalOcrOnly: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Orchestrates Phase 6 Screen Vision & Understanding:
 * 1. Captures live frame (from active `MediaProjection`) or decodes user-picked screenshot.
 * 2. Runs downscale, `FLAG_SECURE`/blank detection, sensitive credential guard, and local ML Kit OCR.
 * 3. Uses local OCR directly for simple text-read queries to save cloud quota.
 * 4. Calls multimodal [VisionAIProvider] (`gemini-4-hydrogen` -> `gemini-3.5-flash-lite`) otherwise.
 * 5. Recycles temporary bitmaps immediately (never saves screenshots to disk).
 * 6. Saves text-only analysis turns into Room conversation history and speaks via Phase 3 TTS.
 */
class SpaidyVisionEngine(
    private val scope: CoroutineScope,
    private val visionProvider: VisionAIProvider,
    private val conversationManager: ConversationManager,
    private val responseHandler: AIResponseHandler,
    private val voiceEngine: SpaidyVoiceEngine,
    private val characterController: SpaidyCharacterController,
    private val isNetworkAvailable: () -> Boolean,
    private val frameCapturer: () -> Bitmap? = { ScreenCaptureManager.captureCurrentFrame() },
    private val isSharingActive: () -> Boolean = { ScreenCaptureManager.state.value.isSharing },
    private val imagePrep: suspend (Bitmap) -> ScreenAnalysisPrep = { ScreenImageProcessor.prepareForAnalysis(it) },
    private val onStateSynced: (ocrPreview: String, summary: String, protectedDetected: Boolean, error: String?) -> Unit =
        { ocr, sum, prot, err -> ScreenCaptureManager.recordAnalysisOutcome(ocr, sum, prot, err) },
    private val onAnalyzingChanged: (Boolean) -> Unit = { ScreenCaptureManager.setAnalyzing(it) },
) {
    private val _uiState = MutableStateFlow(SpaidyVisionUiState())
    val uiState: StateFlow<SpaidyVisionUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    fun analyzeCurrentScreen(
        userQuestion: String = DEFAULT_SCREEN_QUESTION,
        speakResponse: Boolean = true,
    ) {
        if (!isSharingActive()) {
            val msg = "Screen sharing is off. Tap Share Screen first so I can see what's actually on your screen."
            reportError(msg, userQuestion)
            return
        }
        val frame = frameCapturer()
        if (frame == null) {
            val msg = "No screen frame is ready yet. Try again in a moment while screen sharing is active."
            reportError(msg, userQuestion)
            return
        }
        runAnalysis(
            rawBitmap = frame,
            userQuestion = userQuestion.ifBlank { DEFAULT_SCREEN_QUESTION },
            isScreenshot = false,
            speakResponse = speakResponse,
        )
    }

    fun analyzeBitmap(
        bitmap: Bitmap,
        userQuestion: String = DEFAULT_SCREENSHOT_QUESTION,
        isScreenshot: Boolean = true,
        speakResponse: Boolean = true,
    ) {
        runAnalysis(
            rawBitmap = bitmap,
            userQuestion = userQuestion.ifBlank { DEFAULT_SCREENSHOT_QUESTION },
            isScreenshot = isScreenshot,
            speakResponse = speakResponse,
        )
    }

    private fun runAnalysis(
        rawBitmap: Bitmap,
        userQuestion: String,
        isScreenshot: Boolean,
        speakResponse: Boolean,
    ) {
        activeJob?.cancel()
        activeJob = null

        val sourceTag = if (isScreenshot) "[Screenshot]" else "[Screen Vision]"
        val preferredLanguage = voiceEngine.snapshot.value.settings.language
        val inputLanguage = responseHandler.detectLanguage(userQuestion, preferredLanguage)

        _uiState.update {
            it.copy(
                isAnalyzing = true,
                activeQuestion = userQuestion,
                streamingAnalysis = "",
                lastSourceTag = sourceTag,
                errorMessage = null,
            )
        }
        onAnalyzingChanged(true)
        characterController.updateAudioLevel(0f)
        characterController.transitionTo(SpaidyVisualState.THINKING)

        activeJob = scope.launch {
            var prepBitmap: Bitmap? = null
            try {
                val prep = imagePrep(rawBitmap)
                prepBitmap = prep.bitmap

                // 1. Honest blank / FLAG_SECURE protection guard
                if (prep.isLikelyProtectedOrBlank) {
                    val protectedMsg = "This screen appears blank or protected (such as a banking, password, or secure video screen), so I cannot read its contents."
                    onStateSynced("", protectedMsg, true, protectedMsg)
                    completeWithMessage(
                        text = protectedMsg,
                        userQuestion = userQuestion,
                        sourceTag = sourceTag,
                        modelUsed = "on-device-guard",
                        localOnly = true,
                        speakResponse = speakResponse,
                        language = inputLanguage,
                    )
                    return@launch
                }

                // 2. Privacy guard: never upload obvious password/OTP/card/PIN screens
                if (prep.hasSensitiveCredentialHint) {
                    val reason = prep.sensitiveReason ?: "Sensitive login or payment screen detected"
                    val privacyMsg = "$reason. For your privacy, I skipped sending this screen to cloud AI."
                    onStateSynced("", privacyMsg, true, privacyMsg)
                    completeWithMessage(
                        text = privacyMsg,
                        userQuestion = userQuestion,
                        sourceTag = sourceTag,
                        modelUsed = "privacy-guard",
                        localOnly = true,
                        speakResponse = speakResponse,
                        language = inputLanguage,
                    )
                    return@launch
                }

                // 3. Save cloud quota on simple text-only read requests when local OCR succeeded
                if (ScreenImageProcessor.isSimpleTextReadQuery(userQuestion) && prep.ocrText.length >= 8) {
                    val localAnswer = "Here is the text I read on your screen: ${prep.ocrText.take(600)}"
                    onStateSynced(prep.ocrText, localAnswer, false, null)
                    completeWithMessage(
                        text = localAnswer,
                        userQuestion = userQuestion,
                        sourceTag = sourceTag,
                        modelUsed = "mlkit-ocr-local",
                        localOnly = true,
                        speakResponse = speakResponse,
                        language = inputLanguage,
                    )
                    return@launch
                }

                // 4. Multimodal AI visual reasoning (requires real network)
                if (!isNetworkAvailable()) {
                    val offlineMsg = if (prep.ocrText.isNotBlank()) {
                        "No internet for visual AI, but locally I read this text: ${prep.ocrText.take(400)}"
                    } else {
                        SpaidyAIException.NoInternet().userMessage
                    }
                    if (prep.ocrText.isNotBlank()) {
                        onStateSynced(prep.ocrText, offlineMsg, false, null)
                        completeWithMessage(
                            text = offlineMsg,
                            userQuestion = userQuestion,
                            sourceTag = sourceTag,
                            modelUsed = "mlkit-ocr-offline",
                            localOnly = true,
                            speakResponse = speakResponse,
                            language = inputLanguage,
                        )
                    } else {
                        reportError(offlineMsg, userQuestion)
                    }
                    return@launch
                }

                val streamed = StringBuilder()
                val result = visionProvider.analyzeScreen(
                    bitmap = prep.bitmap,
                    ocrText = prep.ocrText,
                    userQuestion = userQuestion,
                    preferredLanguage = inputLanguage,
                    isScreenshot = isScreenshot,
                    onDelta = { delta ->
                        streamed.append(delta)
                        _uiState.update { state ->
                            state.copy(streamingAnalysis = streamed.toString())
                        }
                    },
                )

                onStateSynced(prep.ocrText, result.text, false, null)
                completeWithMessage(
                    text = result.text,
                    userQuestion = userQuestion,
                    sourceTag = sourceTag,
                    modelUsed = result.modelUsed,
                    localOnly = false,
                    speakResponse = speakResponse,
                    language = inputLanguage,
                )
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isAnalyzing = false, streamingAnalysis = "") }
                onAnalyzingChanged(false)
                voiceEngine.finishProcessing()
                if (characterController.uiState.value.currentState == SpaidyVisualState.THINKING) {
                    characterController.transitionTo(SpaidyVisualState.IDLE)
                }
            } catch (e: SpaidyAIException) {
                reportError(e.userMessage, userQuestion)
            } catch (e: Exception) {
                reportError(
                    e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Screen analysis failed. Please try again.",
                    userQuestion,
                )
            } finally {
                // Immediately release temporary bitmap memory; never store raw images
                if (prepBitmap != null && prepBitmap !== rawBitmap && !prepBitmap.isRecycled) {
                    prepBitmap.recycle()
                }
                if (!rawBitmap.isRecycled) {
                    rawBitmap.recycle()
                }
                activeJob = null
            }
        }
    }

    private suspend fun completeWithMessage(
        text: String,
        userQuestion: String,
        sourceTag: String,
        modelUsed: String,
        localOnly: Boolean,
        speakResponse: Boolean,
        language: com.example.voice.SpaidyLanguage,
    ) {
        val processed = responseHandler.process(text, language)
        // Store TEXT ONLY in Room history (never raw screen images)
        conversationManager.saveExchange(
            userMessage = "$sourceTag $userQuestion",
            assistantReply = processed.displayText,
            replyLanguageTag = processed.detectedLanguage.bcp47Tag,
            modelUsed = modelUsed,
            saveHistoryEnabled = true,
        )

        _uiState.update {
            it.copy(
                isAnalyzing = false,
                streamingAnalysis = "",
                lastAnalysis = processed.displayText,
                lastSourceTag = sourceTag,
                lastModelUsed = modelUsed,
                usedLocalOcrOnly = localOnly,
                errorMessage = null,
            )
        }

        if (speakResponse) {
            responseHandler.speak(processed)
        } else {
            voiceEngine.finishProcessing()
            characterController.transitionTo(SpaidyVisualState.IDLE)
        }
    }

    fun cancelAnalysis() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(isAnalyzing = false, streamingAnalysis = "") }
        onAnalyzingChanged(false)
        voiceEngine.finishProcessing()
        if (characterController.uiState.value.currentState == SpaidyVisualState.THINKING) {
            characterController.transitionTo(SpaidyVisualState.IDLE)
        }
    }

    private fun reportError(message: String, userQuestion: String) {
        _uiState.update {
            it.copy(
                isAnalyzing = false,
                activeQuestion = userQuestion,
                streamingAnalysis = "",
                errorMessage = message,
            )
        }
        onStateSynced("", "", false, message)
        voiceEngine.finishProcessing()
        characterController.triggerError()
    }

    companion object {
        const val DEFAULT_SCREEN_QUESTION = "What is on my screen?"
        const val DEFAULT_SCREENSHOT_QUESTION = "Describe what is in this screenshot and explain any errors."
    }
}
