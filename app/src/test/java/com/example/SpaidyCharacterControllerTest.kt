package com.example

import com.example.ui.animation.SpaidyCharacterController
import com.example.ui.model.SpaidyVisualState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpaidyCharacterControllerTest {

    @Test
    fun `initial state is idle with zero audio signal`() = runTest {
        val controller = SpaidyCharacterController(scope = backgroundScope)
        val state = controller.uiState.value

        assertEquals(SpaidyVisualState.IDLE, state.currentState)
        assertEquals(0f, state.audioLevel, 0.001f)
        assertFalse(state.isPaused)
    }

    @Test
    fun `transitions across all six character states record previous state`() = runTest {
        val controller = SpaidyCharacterController(scope = backgroundScope, errorRecoveryDelayMs = 1000L)
        val sequence = listOf(
            SpaidyVisualState.SLEEPING,
            SpaidyVisualState.IDLE,
            SpaidyVisualState.LISTENING,
            SpaidyVisualState.THINKING,
            SpaidyVisualState.SPEAKING,
            SpaidyVisualState.ERROR,
        )

        var expectedPrev = SpaidyVisualState.IDLE
        sequence.forEach { target ->
            controller.transitionTo(target, autoRecoverIfError = false)
            val snapshot = controller.uiState.value
            assertEquals(target, snapshot.currentState)
            assertEquals(expectedPrev, snapshot.previousState)
            expectedPrev = target
        }
    }

    @Test
    fun `error state auto recovers back to idle after configured duration`() = runTest {
        val controller = SpaidyCharacterController(
            scope = backgroundScope,
            errorRecoveryDelayMs = 2000L,
        )

        controller.triggerError()
        assertEquals(SpaidyVisualState.ERROR, controller.uiState.value.currentState)

        advanceTimeBy(1999L)
        runCurrent()
        assertEquals(SpaidyVisualState.ERROR, controller.uiState.value.currentState)

        advanceTimeBy(2L)
        runCurrent()
        assertEquals(SpaidyVisualState.IDLE, controller.uiState.value.currentState)
    }

    @Test
    fun `manual transition cancels pending error auto recovery`() = runTest {
        val controller = SpaidyCharacterController(
            scope = backgroundScope,
            errorRecoveryDelayMs = 2000L,
        )

        controller.triggerError()
        advanceTimeBy(500L)
        controller.transitionTo(SpaidyVisualState.THINKING)

        advanceTimeBy(2500L)
        runCurrent()
        assertEquals(SpaidyVisualState.THINKING, controller.uiState.value.currentState)
    }

    @Test
    fun `listening and speaking drive simulated audio signal while idle stops it`() = runTest {
        val controller = SpaidyCharacterController(
            scope = backgroundScope,
            signalTickMs = 50L,
        )

        controller.transitionTo(SpaidyVisualState.LISTENING)
        advanceTimeBy(250L)
        runCurrent()
        assertTrue(controller.uiState.value.isSimulatedSignalActive)
        assertTrue(controller.uiState.value.audioLevel > 0.05f)

        controller.transitionTo(SpaidyVisualState.SPEAKING)
        advanceTimeBy(250L)
        runCurrent()
        assertTrue(controller.uiState.value.isSimulatedSignalActive)
        assertTrue(controller.uiState.value.audioLevel > 0.05f)

        controller.transitionTo(SpaidyVisualState.IDLE)
        runCurrent()
        assertFalse(controller.uiState.value.isSimulatedSignalActive)
        assertEquals(0f, controller.uiState.value.audioLevel, 0.001f)
    }

    @Test
    fun `external audio level updates clamp range and disable simulated signal`() = runTest {
        val controller = SpaidyCharacterController(scope = backgroundScope)
        controller.transitionTo(SpaidyVisualState.LISTENING)

        controller.updateAudioLevel(1.8f)
        assertEquals(1f, controller.uiState.value.audioLevel, 0.001f)
        assertFalse(controller.uiState.value.isSimulatedSignalActive)

        controller.updateAudioLevel(-0.5f)
        assertEquals(0f, controller.uiState.value.audioLevel, 0.001f)
    }

    @Test
    fun `pausing halts simulated signal updates and resumes cleanly`() = runTest {
        val controller = SpaidyCharacterController(
            scope = backgroundScope,
            signalTickMs = 50L,
        )

        controller.transitionTo(SpaidyVisualState.SPEAKING)
        advanceTimeBy(150L)
        runCurrent()
        val pausedLevel = controller.uiState.value.audioLevel

        controller.setPaused(true)
        assertTrue(controller.uiState.value.isPaused)
        advanceTimeBy(500L)
        runCurrent()
        assertEquals(pausedLevel, controller.uiState.value.audioLevel, 0.0001f)

        controller.setPaused(false)
        assertFalse(controller.uiState.value.isPaused)
        advanceTimeBy(250L)
        runCurrent()
        assertTrue(controller.uiState.value.audioLevel in 0.1f..1f)
    }
}
