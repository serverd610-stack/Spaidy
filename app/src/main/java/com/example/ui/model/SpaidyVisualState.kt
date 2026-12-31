package com.example.ui.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R

/**
 * All six living character states managed by the central character state controller.
 * Preserves all approved Phase 1 character artwork assets while adding Sleeping and Error.
 */
enum class SpaidyVisualState(
    @StringRes val labelRes: Int,
    @StringRes val statusRes: Int,
    @DrawableRes val imageRes: Int,
    val waveProfile: List<Float>,
    val primaryRingAngleOffset: Float,
    val usesCyanDominance: Boolean,
    val isErrorState: Boolean = false,
    val isSleepingState: Boolean = false,
    val tag: String,
) {
    SLEEPING(
        labelRes = R.string.state_sleeping,
        statusRes = R.string.status_sleeping,
        imageRes = R.drawable.img_spaidy_idle_1798732150509,
        waveProfile = listOf(
            0.08f, 0.08f, 0.09f, 0.10f, 0.09f, 0.11f, 0.10f, 0.12f, 0.14f, 0.12f,
            0.15f, 0.18f, 0.16f, 0.18f, 0.14f, 0.12f, 0.11f, 0.10f, 0.09f, 0.10f,
            0.09f, 0.08f, 0.08f, 0.08f, 0.08f,
        ),
        primaryRingAngleOffset = -20f,
        usesCyanDominance = true,
        isSleepingState = true,
        tag = "state_sleeping",
    ),
    IDLE(
        labelRes = R.string.state_idle,
        statusRes = R.string.status_idle,
        imageRes = R.drawable.img_spaidy_idle_1798732150509,
        waveProfile = listOf(
            0.14f, 0.16f, 0.20f, 0.18f, 0.24f, 0.30f, 0.22f, 0.34f, 0.44f, 0.30f,
            0.48f, 0.38f, 0.54f, 0.40f, 0.48f, 0.30f, 0.40f, 0.32f, 0.22f, 0.26f,
            0.18f, 0.16f, 0.18f, 0.14f, 0.14f,
        ),
        primaryRingAngleOffset = 0f,
        usesCyanDominance = false,
        tag = "state_idle",
    ),
    LISTENING(
        labelRes = R.string.state_listening,
        statusRes = R.string.status_listening,
        imageRes = R.drawable.img_spaidy_listening_1798732164584,
        waveProfile = listOf(
            0.22f, 0.34f, 0.28f, 0.48f, 0.62f, 0.44f, 0.76f, 0.58f, 0.88f, 0.68f,
            0.94f, 0.78f, 0.86f, 0.72f, 0.96f, 0.64f, 0.82f, 0.54f, 0.70f, 0.42f,
            0.56f, 0.36f, 0.40f, 0.26f, 0.20f,
        ),
        primaryRingAngleOffset = 32f,
        usesCyanDominance = true,
        tag = "state_listening",
    ),
    THINKING(
        labelRes = R.string.state_thinking,
        statusRes = R.string.status_thinking,
        imageRes = R.drawable.img_spaidy_thinking_1798732164752,
        waveProfile = listOf(
            0.18f, 0.26f, 0.52f, 0.30f, 0.22f, 0.64f, 0.46f, 0.28f, 0.72f, 0.58f,
            0.34f, 0.84f, 0.92f, 0.80f, 0.36f, 0.62f, 0.70f, 0.30f, 0.48f, 0.60f,
            0.24f, 0.32f, 0.46f, 0.22f, 0.18f,
        ),
        primaryRingAngleOffset = 68f,
        usesCyanDominance = true,
        tag = "state_thinking",
    ),
    SPEAKING(
        labelRes = R.string.state_speaking,
        statusRes = R.string.status_speaking,
        imageRes = R.drawable.img_spaidy_speaking_1798732165477,
        waveProfile = listOf(
            0.26f, 0.44f, 0.68f, 0.48f, 0.82f, 0.64f, 0.92f, 0.74f, 0.58f, 0.88f,
            1.00f, 0.84f, 0.96f, 0.78f, 0.98f, 0.86f, 0.62f, 0.80f, 0.90f, 0.60f,
            0.72f, 0.46f, 0.58f, 0.34f, 0.24f,
        ),
        primaryRingAngleOffset = 18f,
        usesCyanDominance = false,
        tag = "state_speaking",
    ),
    ERROR(
        labelRes = R.string.state_error,
        statusRes = R.string.status_error,
        imageRes = R.drawable.img_spaidy_idle_1798732150509,
        waveProfile = listOf(
            0.24f, 0.62f, 0.18f, 0.78f, 0.32f, 0.92f, 0.24f, 0.68f, 0.84f, 0.28f,
            0.96f, 0.42f, 1.00f, 0.38f, 0.92f, 0.28f, 0.74f, 0.60f, 0.22f, 0.86f,
            0.34f, 0.64f, 0.20f, 0.48f, 0.22f,
        ),
        primaryRingAngleOffset = -36f,
        usesCyanDominance = false,
        isErrorState = true,
        tag = "state_error",
    ),
}
