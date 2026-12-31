package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ai.AIResponseHandler
import com.example.ai.ConversationManager
import com.example.ai.SpaidyAIException
import com.example.ai.SpaidyAIResult
import com.example.memory.ApprovedMemoryEntity
import com.example.memory.ConversationMessageEntity
import com.example.memory.SpaidyMemoryStore
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import com.example.vision.ScreenAnalysisPrep
import com.example.vision.ScreenImageProcessor
import com.example.vision.SpaidyVisionEngine
import com.example.vision.VisionAIProvider
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyLanguage
import com.example.voice.SpaidyVoiceEngine
import com.example.voice.SpaidyVoiceSettings
import com.example.voice.SpaidyVoiceSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpaidyVisionTest {

    private class FakeMemoryStore : SpaidyMemoryStore {
        private var nextId = 1L
        val messages = mutableListOf<ConversationMessageEntity>()
        private val _history = MutableStateFlow<List<ConversationMessageEntity>>(emptyList())
        private val _memories = MutableStateFlow<List<ApprovedMemoryEntity>>(emptyList())

        override val conversationHistory: Flow<List<ConversationMessageEntity>> = _history.asStateFlow()
        override val approvedMemories: Flow<List<ApprovedMemoryEntity>> = _memories.asStateFlow()

        override suspend fun getRecentHistory(limit: Int): List<ConversationMessageEntity> = messages.takeLast(limit)
        override suspend fun getApprovedMemoryList(): List<ApprovedMemoryEntity> = emptyList()

        override suspend fun appendMessage(role: String, content: String, languageTag: String, modelUsed: String) {
            messages.add(
                ConversationMessageEntity(
                    id = nextId++,
                    role = role,
                    content = content.trim(),
                    languageTag = languageTag,
                    modelUsed = modelUsed,
                ),
            )
            _history.value = messages.toList()
        }

        override suspend fun clearConversationHistory() {
            messages.clear()
            _history.value = emptyList()
        }

        override suspend fun saveApprovedMemory(label: String, value: String) {}
        override suspend fun deleteApprovedMemory(id: Long) {}
        override suspend fun clearAllApprovedMemories() {}
    }

    private class FakeVoiceEngine : SpaidyVoiceEngine {
        private val _snapshot = MutableStateFlow(SpaidyVoiceSnapshot())
        override val snapshot: StateFlow<SpaidyVoiceSnapshot> = _snapshot.asStateFlow()
        val spoken = mutableListOf<String>()

        override fun startListening() {}
        override fun stopListening() {}
        override fun speakText(text: String) {
            spoken.add(text)
            _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.SPEAKING) }
        }
        override fun stopAll() {
            _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.STOPPED) }
        }
        override fun clearTranscript() {}
        override fun updateSettings(settings: SpaidyVoiceSettings) {
            _snapshot.update { it.copy(settings = settings) }
        }
        override fun finishProcessing() {
            if (_snapshot.value.sessionState == SpaidyAudioSessionState.PROCESSING) {
                _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE) }
            }
        }
        override fun onHostPaused() {}
        override fun release() {}
    }

    private class FakeVisionProvider(
        private val handler: suspend (
            ocrText: String,
            userQuestion: String,
            onDelta: (String) -> Unit,
        ) -> SpaidyAIResult,
    ) : VisionAIProvider {
        override val primaryModelId: String = "gemini-4-hydrogen"
        override val fallbackModelId: String = "gemini-3.5-flash-lite"
        var callCount: Int = 0

        override suspend fun analyzeScreen(
            bitmap: Bitmap,
            ocrText: String,
            userQuestion: String,
            preferredLanguage: SpaidyLanguage,
            isScreenshot: Boolean,
            onDelta: (String) -> Unit,
        ): SpaidyAIResult {
            callCount++
            return handler(ocrText, userQuestion, onDelta)
        }
    }

    private fun sampleBitmap(): Bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)

    @Test
    fun classifyScreenIntent_recognizesEnglishHindiAndGujarati() {
        assertTrue(ScreenImageProcessor.classifyScreenIntent("Spaidy, what is on my screen?"))
        assertTrue(ScreenImageProcessor.classifyScreenIntent("Explain this error"))
        assertTrue(ScreenImageProcessor.classifyScreenIntent("मेरी स्क्रीन पर क्या है?"))
        assertTrue(ScreenImageProcessor.classifyScreenIntent("આ એરર સમજાવો"))
        assertFalse(ScreenImageProcessor.classifyScreenIntent("Tell me a spider joke"))
    }

    @Test
    fun simpleTextReadQuery_andSensitiveFieldDetection_workAccurately() {
        assertTrue(ScreenImageProcessor.isSimpleTextReadQuery("Read the text on my screen"))
        assertTrue(ScreenImageProcessor.isSimpleTextReadQuery("Just read my screen"))
        assertFalse(ScreenImageProcessor.isSimpleTextReadQuery("Explain this error icon"))

        assertNotNull(ScreenImageProcessor.detectSensitiveCredentialText("Please enter password to continue"))
        assertNotNull(ScreenImageProcessor.detectSensitiveCredentialText("Your one-time passcode is 482910"))
        assertNotNull(ScreenImageProcessor.detectSensitiveCredentialText("Enter CVV and expiry date"))
        assertNotNull(ScreenImageProcessor.detectSensitiveCredentialText("Enter UPI PIN for transfer"))
        assertNull(ScreenImageProcessor.detectSensitiveCredentialText("Build failed: Unresolved reference foo"))
    }

    @Test
    fun blankOrProtectedBitmapDetection_flagsBlackAndFlatFramesOnly() {
        val black = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
        }
        assertTrue(ScreenImageProcessor.isLikelyBlankOrProtected(black))

        val solidWhite = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.WHITE)
        }
        assertTrue(ScreenImageProcessor.isLikelyBlankOrProtected(solidWhite))

        val varied = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until height) {
                for (x in 0 until width) {
                    setPixel(x, y, if (y < height / 2) Color.rgb(20, 24, 30) else Color.rgb(220, 230, 240))
                }
            }
        }
        assertFalse(ScreenImageProcessor.isLikelyBlankOrProtected(varied))

        black.recycle()
        solidWhite.recycle()
        varied.recycle()
    }

    @Test
    fun analyzeCurrentScreen_whenSharingOffOrFrameNull_reportsHonestErrorWithoutCloudCall() = runTest {
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val provider = FakeVisionProvider { _, _, _ -> SpaidyAIResult("unused", "gemini-4-hydrogen", false) }

        var sharing = false
        val engine = SpaidyVisionEngine(
            scope = backgroundScope,
            visionProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
            frameCapturer = { null },
            isSharingActive = { sharing },
            imagePrep = { ScreenAnalysisPrep(it, "", false, false) },
            onStateSynced = { _, _, _, _ -> },
            onAnalyzingChanged = {},
        )

        engine.analyzeCurrentScreen("What is on my screen?")
        runCurrent()
        assertTrue(engine.uiState.value.errorMessage.orEmpty().contains("sharing is off", ignoreCase = true))
        assertEquals(0, provider.callCount)
        assertTrue(voice.spoken.isEmpty())
        assertEquals(SpaidyVisualState.ERROR, character.uiState.value.currentState)

        sharing = true
        engine.analyzeCurrentScreen("What is on my screen?")
        runCurrent()
        assertTrue(engine.uiState.value.errorMessage.orEmpty().contains("frame", ignoreCase = true))
        assertEquals(0, provider.callCount)
        assertTrue(voice.spoken.isEmpty())
    }

    @Test
    fun blankProtectedAndPasswordScreens_skipCloudUploadAndRecycleBitmap() = runTest {
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val provider = FakeVisionProvider { _, _, _ -> SpaidyAIResult("must not run", "gemini-4-hydrogen", false) }

        var nextPrep: (Bitmap) -> ScreenAnalysisPrep = {
            ScreenAnalysisPrep(it, "", isLikelyProtectedOrBlank = true, hasSensitiveCredentialHint = false)
        }

        val engine = SpaidyVisionEngine(
            scope = backgroundScope,
            visionProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
            imagePrep = { nextPrep(it) },
            onStateSynced = { _, _, _, _ -> },
            onAnalyzingChanged = {},
        )

        val protectedBmp = sampleBitmap()
        engine.analyzeBitmap(protectedBmp, "What is on my screen?", isScreenshot = false, speakResponse = true)
        runCurrent()
        assertEquals(0, provider.callCount)
        assertEquals("on-device-guard", engine.uiState.value.lastModelUsed)
        assertTrue(engine.uiState.value.lastAnalysis.contains("protected", ignoreCase = true))
        assertTrue(protectedBmp.isRecycled)

        nextPrep = {
            ScreenAnalysisPrep(
                bitmap = it,
                ocrText = "Enter password",
                isLikelyProtectedOrBlank = false,
                hasSensitiveCredentialHint = true,
                sensitiveReason = "Password entry screen detected",
            )
        }
        val passwordBmp = sampleBitmap()
        engine.analyzeBitmap(passwordBmp, "Explain this screen", isScreenshot = false, speakResponse = true)
        runCurrent()
        assertEquals(0, provider.callCount)
        assertEquals("privacy-guard", engine.uiState.value.lastModelUsed)
        assertTrue(engine.uiState.value.lastAnalysis.contains("skipped", ignoreCase = true))
        assertTrue(passwordBmp.isRecycled)
    }

    @Test
    fun simpleTextReadQuery_usesLocalOcrOnlyToSaveCloudQuota() = runTest {
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val provider = FakeVisionProvider { _, _, _ -> SpaidyAIResult("cloud", "gemini-4-hydrogen", false) }

        val engine = SpaidyVisionEngine(
            scope = backgroundScope,
            visionProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
            imagePrep = { ScreenAnalysisPrep(it, "Download complete successfully", false, false) },
            onStateSynced = { _, _, _, _ -> },
            onAnalyzingChanged = {},
        )

        val bmp = sampleBitmap()
        engine.analyzeBitmap(bmp, "Read the text on my screen", isScreenshot = false, speakResponse = true)
        runCurrent()

        assertEquals(0, provider.callCount)
        assertTrue(engine.uiState.value.usedLocalOcrOnly)
        assertEquals("mlkit-ocr-local", engine.uiState.value.lastModelUsed)
        assertTrue(engine.uiState.value.lastAnalysis.contains("Download complete successfully"))
        assertEquals("[Screen Vision] Read the text on my screen", memory.messages.first().content)
        assertTrue(bmp.isRecycled)
    }

    @Test
    fun multimodalVision_streamsResponse_savesTextOnlyHistory_andSpeaksSanitizedReply() = runTest {
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val provider = FakeVisionProvider { _, _, onDelta ->
            onDelta("I see ")
            onDelta("**Network Error 503**.")
            SpaidyAIResult("I see **Network Error 503**.", "gemini-4-hydrogen", false)
        }

        val engine = SpaidyVisionEngine(
            scope = backgroundScope,
            visionProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
            imagePrep = { ScreenAnalysisPrep(it, "Error 503", false, false) },
            onStateSynced = { _, _, _, _ -> },
            onAnalyzingChanged = {},
        )

        val bmp = sampleBitmap()
        engine.analyzeBitmap(bmp, "Explain this error", isScreenshot = false, speakResponse = true)
        runCurrent()

        assertEquals(1, provider.callCount)
        assertFalse(engine.uiState.value.isAnalyzing)
        assertEquals("I see **Network Error 503**.", engine.uiState.value.lastAnalysis)
        assertEquals(listOf("I see Network Error 503."), voice.spoken)
        assertEquals(2, memory.messages.size)
        assertTrue(memory.messages.first().content.startsWith("[Screen Vision]"))
        assertTrue(bmp.isRecycled)
    }

    @Test
    fun offlineWithOcr_usesLocalFallback_andApiErrorOrCancel_staysHonest() = runTest {
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        var online = false
        var ocr = "Timeout connecting to server"
        val gate = CompletableDeferred<Unit>()
        var mode = "error"

        val provider = FakeVisionProvider { _, _, onDelta ->
            if (mode == "stream") {
                onDelta("Analyzing...")
                gate.await()
                SpaidyAIResult("Done", "gemini-4-hydrogen", false)
            } else {
                throw SpaidyAIException.RateLimited()
            }
        }

        val engine = SpaidyVisionEngine(
            scope = backgroundScope,
            visionProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { online },
            imagePrep = { ScreenAnalysisPrep(it, ocr, false, false) },
            onStateSynced = { _, _, _, _ -> },
            onAnalyzingChanged = {},
        )

        // Offline with OCR text -> honest local fallback
        engine.analyzeBitmap(sampleBitmap(), "Explain this error", isScreenshot = true, speakResponse = false)
        runCurrent()
        assertEquals("mlkit-ocr-offline", engine.uiState.value.lastModelUsed)
        assertTrue(engine.uiState.value.lastAnalysis.contains("Timeout connecting to server"))
        assertEquals(0, provider.callCount)

        // Offline without OCR text -> honest offline error
        ocr = ""
        engine.analyzeBitmap(sampleBitmap(), "Explain this error", isScreenshot = true, speakResponse = false)
        runCurrent()
        assertTrue(engine.uiState.value.errorMessage.orEmpty().contains("internet", ignoreCase = true))

        // API error -> honest error, no mock response
        online = true
        engine.analyzeBitmap(sampleBitmap(), "Explain this error", isScreenshot = true, speakResponse = true)
        runCurrent()
        assertNotNull(engine.uiState.value.errorMessage)
        assertTrue(voice.spoken.isEmpty())
        assertEquals(SpaidyVisualState.ERROR, character.uiState.value.currentState)

        // Cancel mid-stream -> stops cleanly and returns character to IDLE
        mode = "stream"
        engine.analyzeBitmap(sampleBitmap(), "Explain this error", isScreenshot = true, speakResponse = true)
        runCurrent()
        assertTrue(engine.uiState.value.isAnalyzing)
        assertEquals("Analyzing...", engine.uiState.value.streamingAnalysis)

        engine.cancelAnalysis()
        runCurrent()
        assertFalse(engine.uiState.value.isAnalyzing)
        assertTrue(engine.uiState.value.streamingAnalysis.isBlank())
        assertEquals(SpaidyVisualState.IDLE, character.uiState.value.currentState)
    }
}
