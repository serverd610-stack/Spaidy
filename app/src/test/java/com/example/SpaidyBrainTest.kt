package com.example

import com.example.ai.AIResponseHandler
import com.example.ai.ConversationManager
import com.example.ai.SpaidyAIException
import com.example.ai.SpaidyAIProvider
import com.example.ai.SpaidyAIResult
import com.example.ai.SpaidyBrain
import com.example.ai.SpaidyBrainStatus
import com.example.ai.SpaidyChatTurn
import com.example.memory.ApprovedMemoryEntity
import com.example.memory.ConversationMessageEntity
import com.example.memory.SpaidyMemoryStore
import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpaidyBrainTest {

    private class FakeMemoryStore : SpaidyMemoryStore {
        private var nextMsgId = 1L
        private var nextMemId = 1L
        private val historyList = mutableListOf<ConversationMessageEntity>()
        private val memoryList = mutableListOf<ApprovedMemoryEntity>()

        private val _history = MutableStateFlow<List<ConversationMessageEntity>>(emptyList())
        private val _memories = MutableStateFlow<List<ApprovedMemoryEntity>>(emptyList())

        override val conversationHistory: Flow<List<ConversationMessageEntity>> = _history.asStateFlow()
        override val approvedMemories: Flow<List<ApprovedMemoryEntity>> = _memories.asStateFlow()

        override suspend fun getRecentHistory(limit: Int): List<ConversationMessageEntity> =
            historyList.takeLast(limit)

        override suspend fun getApprovedMemoryList(): List<ApprovedMemoryEntity> = memoryList.toList()

        override suspend fun appendMessage(role: String, content: String, languageTag: String, modelUsed: String) {
            historyList.add(
                ConversationMessageEntity(
                    id = nextMsgId++,
                    role = role,
                    content = content.trim(),
                    languageTag = languageTag,
                    modelUsed = modelUsed,
                ),
            )
            _history.value = historyList.toList()
        }

        override suspend fun clearConversationHistory() {
            historyList.clear()
            _history.value = emptyList()
        }

        override suspend fun saveApprovedMemory(label: String, value: String) {
            memoryList.add(ApprovedMemoryEntity(id = nextMemId++, label = label.trim(), value = value.trim()))
            _memories.value = memoryList.toList()
        }

        override suspend fun deleteApprovedMemory(id: Long) {
            memoryList.removeAll { it.id == id }
            _memories.value = memoryList.toList()
        }

        override suspend fun clearAllApprovedMemories() {
            memoryList.clear()
            _memories.value = emptyList()
        }
    }

    private class FakeVoiceEngine : SpaidyVoiceEngine {
        private val _snapshot = MutableStateFlow(SpaidyVoiceSnapshot())
        override val snapshot: StateFlow<SpaidyVoiceSnapshot> = _snapshot.asStateFlow()

        val spokenTexts = mutableListOf<String>()
        var finishProcessingCount = 0

        override fun startListening() {}
        override fun stopListening() {}
        override fun speakText(text: String) {
            spokenTexts.add(text)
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
            finishProcessingCount++
            if (_snapshot.value.sessionState == SpaidyAudioSessionState.PROCESSING) {
                _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE) }
            }
        }
        override fun onHostPaused() {}
        override fun release() {}

        fun simulateSpeechComplete() {
            _snapshot.update { it.copy(sessionState = SpaidyAudioSessionState.IDLE) }
        }
    }

    private class FakeAIProvider(
        private val handler: suspend (
            prompt: String,
            history: List<SpaidyChatTurn>,
            systemInstruction: String,
            onDelta: (String) -> Unit,
        ) -> SpaidyAIResult,
    ) : SpaidyAIProvider {
        override val primaryModelId: String = "gemini-4-hydrogen"
        override val fallbackModelId: String = "gemini-3.5-flash-lite"

        var lastHistory: List<SpaidyChatTurn> = emptyList()
        var lastSystemInstruction: String = ""

        override suspend fun generateReplyStream(
            prompt: String,
            history: List<SpaidyChatTurn>,
            systemInstruction: String,
            onDelta: (String) -> Unit,
        ): SpaidyAIResult {
            lastHistory = history
            lastSystemInstruction = systemInstruction
            return handler(prompt, history, systemInstruction, onDelta)
        }
    }

    @Test
    fun streamingReply_savesHistory_speaksSanitizedText_andSyncsIdleAfterTtsEnds() = runTest {
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val provider = FakeAIProvider { _, _, _, onDelta ->
            onDelta("Sure! ")
            onDelta("**SPAIDY AI** is ready.")
            SpaidyAIResult(
                text = "Sure! **SPAIDY AI** is ready.",
                modelUsed = "gemini-4-hydrogen",
                usedFallback = false,
            )
        }
        val brain = SpaidyBrain(
            scope = backgroundScope,
            aiProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
        )

        runCurrent()
        brain.processInput("Remember our app project?", speakResponse = true)
        runCurrent()

        assertEquals(SpaidyBrainStatus.SPEAKING, brain.uiState.value.status)
        assertEquals("Sure! **SPAIDY AI** is ready.", brain.uiState.value.finalReply)
        assertEquals("gemini-4-hydrogen", brain.uiState.value.lastModelUsed)
        assertEquals(listOf("Sure! SPAIDY AI is ready."), voice.spokenTexts)
        // Conversation saved to history ONLY — NEVER auto-saved as approved memory
        assertEquals(2, brain.uiState.value.history.size)
        assertTrue(brain.uiState.value.approvedMemories.isEmpty())

        voice.simulateSpeechComplete()
        runCurrent()
        assertEquals(SpaidyBrainStatus.IDLE, brain.uiState.value.status)
    }

    @Test
    fun multiTurnContext_andExplicitMemoryToggle_respectedWithoutAutoPromotion() = runTest {
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val provider = FakeAIProvider { prompt, _, _, _ ->
            SpaidyAIResult(text = "Got it: $prompt", modelUsed = "gemini-4-hydrogen", usedFallback = false)
        }
        val brain = SpaidyBrain(
            scope = backgroundScope,
            aiProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
        )

        brain.saveApprovedMemory("User preference", "Keep answers brief")
        runCurrent()

        brain.processInput("First message", speakResponse = false)
        runCurrent()
        assertTrue(provider.lastSystemInstruction.contains("User preference: Keep answers brief"))
        assertTrue(provider.lastSystemInstruction.contains("SPAIDY AI"))

        brain.setUseApprovedMemories(false)
        brain.processInput("Follow up message", speakResponse = false)
        runCurrent()
        assertEquals(2, provider.lastHistory.size)
        assertFalse(provider.lastSystemInstruction.contains("Keep answers brief"))

        // Clear history must leave approved memories untouched
        brain.clearConversationHistory()
        runCurrent()
        assertTrue(brain.uiState.value.history.isEmpty())
        assertEquals(1, brain.uiState.value.approvedMemories.size)
    }

    @Test
    fun languageDetection_handlesEnglishHindiAndGujaratiScripts() {
        val handler = AIResponseHandler(FakeVoiceEngine())

        assertEquals(SpaidyLanguage.ENGLISH, handler.detectLanguage("Hello Spaidy, how are you?"))
        assertEquals(SpaidyLanguage.HINDI, handler.detectLanguage("नमस्ते स्पाइडी, आज क्या प्लान है?"))
        assertEquals(SpaidyLanguage.GUJARATI, handler.detectLanguage("નમસ્તે સ્પાઇડી, આજે શું કરવાનું છે?"))

        val sanitized = handler.sanitizeForSpeech("## Heading\n- Point **one** `code` ```val x = 1```")
        assertEquals("Heading Point one code", sanitized)
    }

    @Test
    fun offlineAndApiErrors_surfaceHonestlyWithoutMockReplyOrSpeech() = runTest {
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        var online = false
        var errorToThrow: Exception = SpaidyAIException.RateLimited()

        val provider = FakeAIProvider { _, _, _, _ -> throw errorToThrow }
        val brain = SpaidyBrain(
            scope = backgroundScope,
            aiProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { online },
        )

        // Offline check
        brain.processInput("Hello?", speakResponse = true)
        runCurrent()
        assertEquals(SpaidyBrainStatus.ERROR, brain.uiState.value.status)
        assertTrue(brain.uiState.value.finalReply.isBlank())
        assertTrue(brain.uiState.value.errorMessage.orEmpty().contains("internet", ignoreCase = true))
        assertTrue(voice.spokenTexts.isEmpty())

        // Rate limit, timeout, unavailable, invalid response
        online = true
        val expectedErrors = listOf(
            SpaidyAIException.RateLimited(),
            SpaidyAIException.TimedOut(),
            SpaidyAIException.ApiUnavailable(),
            SpaidyAIException.InvalidResponse(),
        )
        for (err in expectedErrors) {
            errorToThrow = err
            brain.processInput("Test error handling", speakResponse = true)
            runCurrent()
            assertEquals(SpaidyBrainStatus.ERROR, brain.uiState.value.status)
            assertNotNull(brain.uiState.value.errorMessage)
            assertTrue(brain.uiState.value.finalReply.isBlank())
            assertTrue(voice.spokenTexts.isEmpty())
            assertEquals(SpaidyVisualState.ERROR, character.uiState.value.currentState)
        }
    }

    @Test
    fun cancelActiveRequest_stopsInFlightGenerationAndResetsCharacter() = runTest {
        val gate = CompletableDeferred<Unit>()
        val memory = FakeMemoryStore()
        val voice = FakeVoiceEngine()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val provider = FakeAIProvider { _, _, _, onDelta ->
            onDelta("Partial...")
            gate.await()
            SpaidyAIResult("Partial... done", "gemini-4-hydrogen", false)
        }
        val brain = SpaidyBrain(
            scope = backgroundScope,
            aiProvider = provider,
            conversationManager = ConversationManager(memory),
            responseHandler = AIResponseHandler(voice),
            voiceEngine = voice,
            characterController = character,
            isNetworkAvailable = { true },
        )

        brain.processInput("Tell me a story", speakResponse = true)
        runCurrent()
        assertEquals(SpaidyBrainStatus.STREAMING, brain.uiState.value.status)

        brain.cancelActiveRequest()
        runCurrent()

        assertEquals(SpaidyBrainStatus.CANCELLED, brain.uiState.value.status)
        assertTrue(brain.uiState.value.streamingReply.isBlank())
        assertTrue(voice.spokenTexts.isEmpty())
        assertEquals(SpaidyVisualState.IDLE, character.uiState.value.currentState)
    }
}
