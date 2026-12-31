package com.example.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared observable status exposed by [SpaidyOverlayService] so [com.example.MainActivity]
 * and the Settings sheet always reflect real service/permission state.
 */
data class SpaidyOverlayStatus(
    val isRunning: Boolean = false,
    val isExpanded: Boolean = false,
    val isMicActive: Boolean = false,
    val lastError: String? = null,
    val lastBubbleX: Int = 0,
    val lastBubbleY: Int = 0,
)

object SpaidyOverlayStateHolder {
    private val _status = MutableStateFlow(SpaidyOverlayStatus())
    val status: StateFlow<SpaidyOverlayStatus> = _status.asStateFlow()

    fun setRunning(running: Boolean) {
        _status.update {
            if (running) {
                it.copy(isRunning = true, lastError = null)
            } else {
                it.copy(isRunning = false, isExpanded = false, isMicActive = false)
            }
        }
    }

    fun setExpanded(expanded: Boolean) {
        _status.update { it.copy(isExpanded = expanded) }
    }

    fun setMicActive(active: Boolean) {
        _status.update { it.copy(isMicActive = active) }
    }

    fun setBubblePosition(x: Int, y: Int) {
        _status.update { it.copy(lastBubbleX = x, lastBubbleY = y) }
    }

    fun setError(message: String?) {
        _status.update { it.copy(lastError = message) }
    }
}
