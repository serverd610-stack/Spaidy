package com.example.wakeword

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Honest runtime status for optional wake-word listening preparation.
 * Always reports [UNAVAILABLE_ON_DEVICE] until a real, verified on-device
 * hotword engine is integrated and permitted by Android background rules.
 */
enum class WakeWordStatus {
    DISABLED,
    UNAVAILABLE_ON_DEVICE,
    STOPPED,
    ARMED,
    DETECTED,
    ERROR,
}

data class WakeWordConfig(
    val phrase: String = DEFAULT_PHRASE,
    val enabled: Boolean = false,
    val sensitivity: Float = 0.6f,
) {
    companion object {
        const val DEFAULT_PHRASE = "Hey Spaidy"
    }
}

data class WakeWordSnapshot(
    val status: WakeWordStatus = WakeWordStatus.DISABLED,
    val config: WakeWordConfig = WakeWordConfig(),
    val statusDetail: String = "Always-on wake-word is not active. Tap-to-talk is the reliable fallback.",
    val isSupportedOnBuild: Boolean = false,
)

/**
 * Provider-independent wake-word engine interface prepared for future integration
 * with an approved on-device acoustic detector (e.g., VoiceInteractionService / HotwordDetectionService).
 * Does NOT run hidden background microphone capture.
 */
interface SpaidyWakeWordEngine {
    val snapshot: StateFlow<WakeWordSnapshot>
    fun updateConfig(config: WakeWordConfig)
    fun start(onWakeWordDetected: () -> Unit)
    fun stop()
    fun release()
}

/**
 * Honest fallback implementation for Phase 5.
 * Never simulates wake-word detection and never opens the microphone in the background.
 */
class TapToTalkFallbackWakeWordEngine : SpaidyWakeWordEngine {
    private val _snapshot = MutableStateFlow(WakeWordSnapshot())
    override val snapshot: StateFlow<WakeWordSnapshot> = _snapshot.asStateFlow()

    override fun updateConfig(config: WakeWordConfig) {
        val clamped = config.copy(sensitivity = config.sensitivity.coerceIn(0.1f, 1.0f))
        _snapshot.value = if (clamped.enabled) {
            WakeWordSnapshot(
                status = WakeWordStatus.UNAVAILABLE_ON_DEVICE,
                config = clamped,
                statusDetail = "Always-on \"${clamped.phrase}\" is not included in this build due to Android background microphone restrictions. Use tap-to-talk instead.",
                isSupportedOnBuild = false,
            )
        } else {
            WakeWordSnapshot(
                status = WakeWordStatus.DISABLED,
                config = clamped,
                statusDetail = "Wake-word disabled. Tap-to-talk is active and ready.",
                isSupportedOnBuild = false,
            )
        }
    }

    override fun start(onWakeWordDetected: () -> Unit) {
        _snapshot.value = _snapshot.value.copy(
            status = WakeWordStatus.UNAVAILABLE_ON_DEVICE,
            statusDetail = "Always-on wake-word listening is unavailable without an integrated on-device hotword engine. Use tap-to-talk.",
            isSupportedOnBuild = false,
        )
    }

    override fun stop() {
        _snapshot.value = _snapshot.value.copy(
            status = WakeWordStatus.STOPPED,
            statusDetail = "Wake-word standby stopped. Tap-to-talk remains available.",
        )
    }

    override fun release() {
        _snapshot.value = _snapshot.value.copy(
            status = WakeWordStatus.DISABLED,
        )
    }
}
