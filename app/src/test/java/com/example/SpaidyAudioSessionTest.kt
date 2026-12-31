package com.example

import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import com.example.voice.SpaidyAudioSession
import com.example.voice.SpaidyAudioSessionState
import com.example.voice.SpaidyLanguage
import com.example.voice.SpaidySpeechInput
import com.example.voice.SpaidySpeechOutputPort
import com.example.voice.SpaidyVoiceSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpaidyAudioSessionTest {

    private class FakeSpeechInput(override val isAvailable: Boolean = true) : SpaidySpeechInput {
        var activeListener: SpaidySpeechInput.Listener? = null
        var startCount = 0
        var stopCount = 0
        var cancelCount = 0
        var released = false
        var lastLanguage: SpaidyLanguage? = null

        override fun setListener(listener: SpaidySpeechInput.Listener?) {
            this.activeListener = listener
        }

        override fun startListening(language: SpaidyLanguage) {
            startCount++
            lastLanguage = language
        }

        override fun stopListening() {
            stopCount++
        }

        override fun cancel() {
            cancelCount++
        }

        override fun release() {
            released = true
        }
    }

    private class FakeSpeechOutput : SpaidySpeechOutputPort {
        var activeListener: SpaidySpeechOutputPort.Listener? = null
        var speakCalls = mutableListOf<String>()
        var stopCount = 0
        var released = false
        var lastSettings: SpaidyVoiceSettings? = null

        override fun setListener(listener: SpaidySpeechOutputPort.Listener?) {
            this.activeListener = listener
        }

        override fun applySettings(settings: SpaidyVoiceSettings) {
            lastSettings = settings
        }

        override fun speak(text: String, settings: SpaidyVoiceSettings) {
            speakCalls += text
            lastSettings = settings
        }

        override fun stop() {
            stopCount++
        }

        override fun release() {
            released = true
        }
    }

    @Test
    fun `start listening prevents duplicate sessions and syncs character to LISTENING`() = runTest {
        val input = FakeSpeechInput()
        val output = FakeSpeechOutput()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val session = SpaidyAudioSession(
            scope = backgroundScope,
            speechInput = input,
            speechOutput = output,
            characterController = character,
        )

        session.startListening()
        session.startListening() // Duplicate attempt should be ignored

        assertEquals(1, input.startCount)
        assertEquals(SpaidyAudioSessionState.LISTENING, session.snapshot.value.sessionState)
        assertEquals(SpaidyVisualState.LISTENING, character.uiState.value.currentState)
    }

    @Test
    fun `partial and final recognition results update transcript and character transitions`() = runTest {
        val input = FakeSpeechInput()
        val output = FakeSpeechOutput()
        val character = SpaidyCharacterController(scope = backgroundScope)
        var hookText: String? = null
        val session = SpaidyAudioSession(
            scope = backgroundScope,
            speechInput = input,
            speechOutput = output,
            characterController = character,
            onFinalTranscript = { hookText = it },
            processingSettleMs = 500L,
        )

        session.startListening()
        input.activeListener?.onRmsLevelChanged(0.72f)
        assertEquals(0.72f, session.snapshot.value.rmsLevel, 0.001f)
        assertEquals(0.72f, character.uiState.value.audioLevel, 0.001f)
        assertFalse(character.uiState.value.isSimulatedSignalActive)

        input.activeListener?.onPartialResult("Hello Spai")
        assertEquals("Hello Spai", session.snapshot.value.partialTranscript)

        input.activeListener?.onFinalResult("Hello Spaidy")
        assertEquals("Hello Spaidy", session.snapshot.value.finalTranscript)
        assertEquals("Hello Spaidy", hookText)
        assertEquals("", session.snapshot.value.partialTranscript)
        assertEquals(SpaidyAudioSessionState.PROCESSING, session.snapshot.value.sessionState)
        assertEquals(SpaidyVisualState.THINKING, character.uiState.value.currentState)

        advanceTimeBy(501L)
        runCurrent()
        // When a Phase 4 AI hook is attached, SpaidyAudioSession holds PROCESSING until AI completes/cancels
        assertEquals(SpaidyAudioSessionState.PROCESSING, session.snapshot.value.sessionState)
        assertEquals(SpaidyVisualState.THINKING, character.uiState.value.currentState)

        session.finishProcessing()
        assertEquals(SpaidyAudioSessionState.IDLE, session.snapshot.value.sessionState)
    }

    @Test
    fun `actual TTS callbacks drive SPEAKING and IDLE character states`() = runTest {
        val input = FakeSpeechInput()
        val output = FakeSpeechOutput()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val session = SpaidyAudioSession(
            scope = backgroundScope,
            speechInput = input,
            speechOutput = output,
            characterController = character,
        )

        session.speakText("Voice engine online.")
        assertEquals(listOf("Voice engine online."), output.speakCalls)
        // Before actual TTS onStart callback, state should not falsely switch to SPEAKING
        assertEquals(SpaidyAudioSessionState.IDLE, session.snapshot.value.sessionState)

        output.activeListener?.onSpeechStart("utt_1")
        assertEquals(SpaidyAudioSessionState.SPEAKING, session.snapshot.value.sessionState)
        assertEquals(SpaidyVisualState.SPEAKING, character.uiState.value.currentState)

        output.activeListener?.onSpeechDone("utt_1")
        assertEquals(SpaidyAudioSessionState.IDLE, session.snapshot.value.sessionState)
        assertEquals(SpaidyVisualState.IDLE, character.uiState.value.currentState)
    }

    @Test
    fun `speech interrupts listening and stopAll halts playback immediately`() = runTest {
        val input = FakeSpeechInput()
        val output = FakeSpeechOutput()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val session = SpaidyAudioSession(
            scope = backgroundScope,
            speechInput = input,
            speechOutput = output,
            characterController = character,
        )

        session.startListening()
        session.speakText("Interrupting mic")
        assertEquals(1, input.cancelCount)

        output.activeListener?.onSpeechStart("utt_2")
        assertEquals(SpaidyAudioSessionState.SPEAKING, session.snapshot.value.sessionState)

        session.stopAll()
        assertEquals(1, output.stopCount)
        assertEquals(SpaidyAudioSessionState.STOPPED, session.snapshot.value.sessionState)
        assertEquals(SpaidyVisualState.IDLE, character.uiState.value.currentState)
    }

    @Test
    fun `errors trigger ERROR state on session and character controller`() = runTest {
        val input = FakeSpeechInput()
        val output = FakeSpeechOutput()
        val character = SpaidyCharacterController(scope = backgroundScope, errorRecoveryDelayMs = 1000L)
        val session = SpaidyAudioSession(
            scope = backgroundScope,
            speechInput = input,
            speechOutput = output,
            characterController = character,
        )

        session.startListening()
        input.activeListener?.onError("Audio error", recoverable = true)

        assertEquals(SpaidyAudioSessionState.ERROR, session.snapshot.value.sessionState)
        assertEquals("Audio error", session.snapshot.value.errorMessage)
        assertEquals(SpaidyVisualState.ERROR, character.uiState.value.currentState)

        advanceTimeBy(1001L)
        runCurrent()
        assertEquals(SpaidyVisualState.IDLE, character.uiState.value.currentState)
    }

    @Test
    fun `settings clamp values and release cleans up both audio ports`() = runTest {
        val input = FakeSpeechInput()
        val output = FakeSpeechOutput()
        val character = SpaidyCharacterController(scope = backgroundScope)
        val session = SpaidyAudioSession(
            scope = backgroundScope,
            speechInput = input,
            speechOutput = output,
            characterController = character,
        )

        session.updateSettings(
            SpaidyVoiceSettings(
                language = SpaidyLanguage.GUJARATI,
                speechRate = 5.0f,
                volume = -2.0f,
                preferMaleVoice = true,
            ),
        )
        val applied = session.snapshot.value.settings
        assertEquals(SpaidyLanguage.GUJARATI, applied.language)
        assertEquals(SpaidyVoiceSettings.MAX_SPEECH_RATE, applied.speechRate, 0.001f)
        assertEquals(0f, applied.volume, 0.001f)

        session.onHostPaused()
        session.release()
        assertTrue(input.released)
        assertTrue(output.released)
        assertNull(input.activeListener)
        assertNull(output.activeListener)
    }
}
