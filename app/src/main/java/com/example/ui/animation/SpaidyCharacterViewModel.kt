package com.example.ui.animation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ui.model.SpaidyVisualState
import kotlinx.coroutines.flow.StateFlow

/**
 * Lifecycle-safe ViewModel hosting the central [SpaidyCharacterController] so character
 * state persists across configuration changes without leaking coroutine scopes.
 */
class SpaidyCharacterViewModel : ViewModel() {
    val controller: SpaidyCharacterController = SpaidyCharacterController(
        scope = viewModelScope,
    )

    val uiState: StateFlow<SpaidyCharacterUiState> = controller.uiState

    fun selectState(state: SpaidyVisualState) {
        if (state == SpaidyVisualState.ERROR) {
            controller.triggerError()
        } else {
            controller.transitionTo(state)
        }
    }

    fun setAnimationPaused(paused: Boolean) {
        controller.setPaused(paused)
    }
}
