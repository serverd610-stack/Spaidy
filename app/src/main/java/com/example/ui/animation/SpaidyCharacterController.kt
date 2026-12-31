package com.example.ui.animation

import com.example.ui.model.SpaidyVisualState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

/**
 * Immutable snapshot consumed by the animated character rig, orbital rings, and waveform.
 */
data class SpaidyCharacterUiState(
    val currentState: SpaidyVisualState = SpaidyVisualState.IDLE,
    val previousState: SpaidyVisualState = SpaidyVisualState.IDLE,
    val audioLevel: Float = 0f,
    val isPaused: Boolean = false,
    val isSimulatedSignalActive: Boolean = false,
    val errorPulseToken: Long = 0L,
    val transitionCount: Long = 0L,
)

/**
 * Central reusable character state controller designed for Phase 2 animation testing
 * and ready for future voice/AI integration in Phase 3 without changing UI contracts.
 *
 * Manages:
 * - Transitions across SLEEPING, IDLE, LISTENING, THINKING, SPEAKING, and ERROR
 * - Automatic recovery from ERROR back to IDLE after [errorRecoveryDelayMs]
 * - Temporary development-only simulated audio signal for LISTENING and SPEAKING
 * - Lifecycle pause/resume to eliminate background CPU usage
 */
class SpaidyCharacterController(
    private val scope: CoroutineScope,
    private val errorRecoveryDelayMs: Long = DEFAULT_ERROR_RECOVERY_MS,
    private val signalTickMs: Long = DEFAULT_SIGNAL_TICK_MS,
) {
    private val _uiState = MutableStateFlow(SpaidyCharacterUiState())
    val uiState: StateFlow<SpaidyCharacterUiState> = _uiState.asStateFlow()

    private var errorRecoveryJob: Job? = null
    private var simulatedSignalJob: Job? = null
    private var useExternalAudioSignal = false
    private var signalPhase = 0f

    fun transitionTo(target: SpaidyVisualState, autoRecoverIfError: Boolean = true) {
        val snapshot = _uiState.value
        val previous = snapshot.currentState

        // Cancel pending auto-recovery whenever a new transition starts
        errorRecoveryJob?.cancel()
        errorRecoveryJob = null

        val nextErrorToken = if (target == SpaidyVisualState.ERROR) {
            snapshot.errorPulseToken + 1L
        } else {
            snapshot.errorPulseToken
        }

        _uiState.update { state ->
            state.copy(
                currentState = target,
                previousState = previous,
                errorPulseToken = nextErrorToken,
                transitionCount = state.transitionCount + 1L,
                audioLevel = if (target == SpaidyVisualState.LISTENING || target == SpaidyVisualState.SPEAKING) {
                    state.audioLevel.coerceAtLeast(0.18f)
                } else {
                    0f
                },
                isSimulatedSignalActive = !useExternalAudioSignal &&
                    (target == SpaidyVisualState.LISTENING || target == SpaidyVisualState.SPEAKING),
            )
        }

        syncBackgroundJobs(scheduleError = autoRecoverIfError)
    }

    /**
     * Convenience entry point for future error handlers. Flashes the brief red warning pulse
     * and returns cleanly to IDLE once the configured recovery window finishes.
     */
    fun triggerError(recoveryDelayMs: Long = errorRecoveryDelayMs) {
        transitionTo(SpaidyVisualState.ERROR, autoRecoverIfError = false)
        if (!_uiState.value.isPaused) {
            scheduleErrorRecovery(recoveryDelayMs)
        }
    }

    /**
     * Future voice/AI integration hook. Clamps incoming amplitude into [0f, 1f] and disables
     * the Phase 2 simulated signal loop automatically.
     */
    fun updateAudioLevel(level: Float) {
        useExternalAudioSignal = true
        stopSimulatedSignal()
        _uiState.update { state ->
            state.copy(
                audioLevel = level.coerceIn(0f, 1f),
                isSimulatedSignalActive = false,
            )
        }
    }

    /**
     * Restores the Phase 2 development-only simulated audio waveform generator.
     */
    fun enableSimulatedAudioSignal() {
        useExternalAudioSignal = false
        syncBackgroundJobs()
    }

    /**
     * Suspends simulated signal updates and pauses error recovery timers when the app
     * leaves the foreground so no unnecessary CPU work runs while hidden.
     */
    fun setPaused(paused: Boolean) {
        if (_uiState.value.isPaused == paused) return
        _uiState.update { it.copy(isPaused = paused) }
        if (paused) {
            stopSimulatedSignal()
            errorRecoveryJob?.cancel()
            errorRecoveryJob = null
        } else {
            syncBackgroundJobs()
        }
    }

    private fun syncBackgroundJobs(scheduleError: Boolean = true) {
        val state = _uiState.value
        if (state.isPaused) {
            stopSimulatedSignal()
            return
        }

        when (state.currentState) {
            SpaidyVisualState.ERROR -> {
                stopSimulatedSignal()
                if (scheduleError) {
                    scheduleErrorRecovery(errorRecoveryDelayMs)
                }
            }
            SpaidyVisualState.LISTENING,
            SpaidyVisualState.SPEAKING,
            -> {
                if (!useExternalAudioSignal) {
                    startSimulatedSignal(state.currentState)
                }
            }
            SpaidyVisualState.SLEEPING,
            SpaidyVisualState.IDLE,
            SpaidyVisualState.THINKING,
            -> {
                stopSimulatedSignal()
            }
        }
    }

    private fun scheduleErrorRecovery(delayMs: Long) {
        errorRecoveryJob?.cancel()
        val token = _uiState.value.errorPulseToken
        errorRecoveryJob = scope.launch {
            delay(delayMs.coerceAtLeast(0L))
            val latest = _uiState.value
            if (latest.currentState == SpaidyVisualState.ERROR && latest.errorPulseToken == token && !latest.isPaused) {
                transitionTo(SpaidyVisualState.IDLE)
            }
        }
    }

    private fun startSimulatedSignal(activeState: SpaidyVisualState) {
        simulatedSignalJob?.cancel()
        simulatedSignalJob = scope.launch {
            while (isActive) {
                val snapshot = _uiState.value
                if (snapshot.isPaused || snapshot.currentState != activeState || useExternalAudioSignal) {
                    break
                }

                // Multi-harmonic synthetic envelope simulating organic mic/voice cadence
                val speed = if (activeState == SpaidyVisualState.SPEAKING) 0.28f else 0.16f
                signalPhase += speed
                val waveA = abs(sin(signalPhase))
                val waveB = abs(sin(signalPhase * 2.13f + 0.7f))
                val waveC = abs(sin(signalPhase * 0.47f + 1.4f))
                val simulatedLevel = if (activeState == SpaidyVisualState.SPEAKING) {
                    (0.18f + waveA * 0.42f + waveB * 0.28f + waveC * 0.12f).coerceIn(0.12f, 1f)
                } else {
                    (0.12f + waveA * 0.34f + waveB * 0.22f + waveC * 0.10f).coerceIn(0.08f, 0.85f)
                }

                _uiState.update { it.copy(audioLevel = simulatedLevel, isSimulatedSignalActive = true) }
                delay(signalTickMs)
            }
        }
    }

    private fun stopSimulatedSignal() {
        simulatedSignalJob?.cancel()
        simulatedSignalJob = null
    }

    companion object {
        const val DEFAULT_ERROR_RECOVERY_MS = 2400L
        const val DEFAULT_SIGNAL_TICK_MS = 60L
    }
}
