package com.example.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.animation.SpaidyCharacterRigOverlay
import com.example.ui.animation.SpaidyCharacterUiState
import com.example.ui.model.SpaidyVisualState
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyObsidian
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedBright
import com.example.ui.theme.SpaidyVoid
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Animated hero focal stage preserving the approved Phase 1 SPAIDY character design.
 * Layers hardware-accelerated breathing/floating transforms, smooth orbital rotation,
 * natural eyelid blinking, acoustic waves, chin speech visualizer, brief red error pulses,
 * and a live synchronized waveform sharing a single lifecycle-gated animation clock.
 */
@Composable
fun SpaidyCharacterStage(
    characterState: SpaidyCharacterUiState,
    modifier: Modifier = Modifier,
    showWaveform: Boolean = true,
    waveformHeight: Dp = 38.dp,
) {
    val visualState = characterState.currentState
    val isPaused = characterState.isPaused
    val audioLevel = characterState.audioLevel

    val stateLabel = stringResource(visualState.labelRes)
    val contentDesc = stringResource(R.string.cd_spaidy_avatar, stateLabel)

    // Lifecycle-gated frame values: stops Choreographer callbacks when paused in background
    val ambientPhase: Float
    val fastPhase: Float
    val ringRotation: Float
    val errorFlash: Float

    if (isPaused) {
        ambientPhase = 0f
        fastPhase = 0f
        ringRotation = 0f
        errorFlash = 0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "spaidy_character_clock")
        val ambient by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ambient_breath_phase",
        )
        val fast by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "fast_effect_phase",
        )
        val rotation by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (visualState) {
                        SpaidyVisualState.THINKING -> 9000
                        SpaidyVisualState.SPEAKING -> 14000
                        SpaidyVisualState.LISTENING -> 18000
                        SpaidyVisualState.SLEEPING -> 48000
                        SpaidyVisualState.ERROR -> 6000
                        SpaidyVisualState.IDLE -> 26000
                    },
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ring_rotation",
        )
        val flash by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "error_flash",
        )

        ambientPhase = ambient
        fastPhase = fast
        ringRotation = rotation
        errorFlash = flash
    }

    // Natural asymmetric eyelid blink coroutine (suspended while paused or sleeping)
    var blinkClosure by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(visualState, isPaused) {
        if (isPaused || visualState == SpaidyVisualState.SLEEPING || visualState == SpaidyVisualState.ERROR) {
            blinkClosure = 0f
            return@LaunchedEffect
        }
        val rng = Random(42)
        while (true) {
            val waitMs = when (visualState) {
                SpaidyVisualState.IDLE -> rng.nextLong(2900L, 5100L)
                SpaidyVisualState.LISTENING -> rng.nextLong(4200L, 6400L)
                SpaidyVisualState.THINKING -> rng.nextLong(3500L, 5200L)
                SpaidyVisualState.SPEAKING -> rng.nextLong(3200L, 4800L)
                else -> 4000L
            }
            delay(waitMs)

            // Swift natural blink close -> brief hold -> smooth open
            val closeSteps = listOf(0.35f, 0.78f, 1.0f)
            closeSteps.forEach {
                blinkClosure = it
                delay(28L)
            }
            delay(40L)
            val openSteps = listOf(0.76f, 0.42f, 0.14f, 0f)
            openSteps.forEach {
                blinkClosure = it
                delay(32L)
            }

            // Occasional subtle double-blink in IDLE for lifelike feel
            if (visualState == SpaidyVisualState.IDLE && rng.nextInt(4) == 0) {
                delay(150L)
                closeSteps.forEach {
                    blinkClosure = it
                    delay(26L)
                }
                delay(28L)
                openSteps.forEach {
                    blinkClosure = it
                    delay(30L)
                }
            }
        }
    }

    // Per-state subtle breathing, floating, head sway, and reactive speech scale
    val breathWave = sin(ambientPhase)
    val scaleFactor = when (visualState) {
        SpaidyVisualState.IDLE -> 1.00f + 0.016f * ((breathWave + 1f) * 0.5f)
        SpaidyVisualState.LISTENING -> 1.018f + 0.022f * audioLevel
        SpaidyVisualState.THINKING -> 1.010f + 0.010f * ((breathWave + 1f) * 0.5f)
        SpaidyVisualState.SPEAKING -> 1.014f + 0.028f * audioLevel
        SpaidyVisualState.SLEEPING -> 0.985f + 0.010f * ((sin(ambientPhase * 0.65f) + 1f) * 0.5f)
        SpaidyVisualState.ERROR -> 1.010f + 0.020f * errorFlash
    }
    val floatOffsetPx = when (visualState) {
        SpaidyVisualState.IDLE -> breathWave * 8f
        SpaidyVisualState.LISTENING -> sin(ambientPhase * 1.1f) * 5f
        SpaidyVisualState.THINKING -> sin(ambientPhase * 1.3f) * 6f
        SpaidyVisualState.SPEAKING -> -audioLevel * 7f + sin(fastPhase) * 2.5f
        SpaidyVisualState.SLEEPING -> sin(ambientPhase * 0.6f) * 3f
        SpaidyVisualState.ERROR -> 0f
    }
    val swayX = when (visualState) {
        SpaidyVisualState.THINKING -> sin(ambientPhase * 0.95f) * 6f
        SpaidyVisualState.ERROR -> sin(fastPhase * 6.5f) * (6f * errorFlash)
        else -> 0f
    }
    val headTiltDeg = when (visualState) {
        SpaidyVisualState.THINKING -> sin(ambientPhase * 0.95f) * 1.8f
        SpaidyVisualState.LISTENING -> sin(ambientPhase * 0.7f) * 0.7f
        SpaidyVisualState.ERROR -> sin(fastPhase * 6.5f) * (1.2f * errorFlash)
        else -> 0f
    }

    // State-appropriate portrait color tinting (dimmed in SLEEPING, subtle alert wash in ERROR)
    val portraitColorFilter = remember(visualState, errorFlash) {
        when (visualState) {
            SpaidyVisualState.SLEEPING -> {
                val matrix = ColorMatrix().apply {
                    setToSaturation(0.55f)
                    val dim = ColorMatrix(
                        floatArrayOf(
                            0.58f, 0f, 0f, 0f, 0f,
                            0f, 0.58f, 0f, 0f, 0f,
                            0f, 0f, 0.68f, 0f, 4f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    )
                    timesAssign(dim)
                }
                ColorFilter.colorMatrix(matrix)
            }
            SpaidyVisualState.ERROR -> {
                val boost = 0.25f * errorFlash
                val matrix = ColorMatrix(
                    floatArrayOf(
                        1.08f + boost, 0f, 0f, 0f, 24f * errorFlash,
                        0f, 0.78f, 0f, 0f, 0f,
                        0f, 0f, 0.78f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                )
                ColorFilter.colorMatrix(matrix)
            }
            else -> null
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
        // Outer cinematic holographic orbital rings & ambient red/cyan lighting
        SpaidyOrbitalRings(
            modifier = Modifier.fillMaxSize(),
            angleOffsetDegrees = visualState.primaryRingAngleOffset,
            rotationDegrees = ringRotation,
            pulseScale = (breathWave + 1f) * 0.5f,
            audioLevel = audioLevel,
            cyanDominance = visualState.usesCyanDominance,
            isSleeping = visualState.isSleepingState,
            isError = visualState.isErrorState,
            errorFlashStrength = errorFlash,
            showAmbientGlow = true,
        )

        // Articulated character bust + exact-coordinate animated rig overlay
        Box(
            modifier = Modifier
                .fillMaxSize(0.80f)
                .graphicsLayer {
                    scaleX = scaleFactor
                    scaleY = scaleFactor
                    translationX = swayX
                    translationY = floatOffsetPx
                    rotationZ = headTiltDeg
                }
                .clip(CircleShape)
                .background(SpaidyVoid),
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(
                targetState = visualState.imageRes,
                animationSpec = tween(durationMillis = 320),
                label = "spaidy_character_art_crossfade",
            ) { drawableRes ->
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(drawableRes)
                } else {
                    null
                }
                AsyncImage(
                    model = drawableRes,
                    contentDescription = contentDesc,
                    placeholder = previewPainter,
                    error = previewPainter,
                    colorFilter = portraitColorFilter,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                )
            }

            // Pixel-calibrated living mask overlay (blinks, optics, temple arcs, speech visualizer)
            SpaidyCharacterRigOverlay(
                state = visualState,
                blinkProgress = blinkClosure,
                ambientPhase = ambientPhase,
                fastPhase = fastPhase,
                audioLevel = audioLevel,
                errorFlashStrength = errorFlash,
                modifier = Modifier.fillMaxSize(),
            )

            // Soft circular vignette ensures seamless integration into surrounding black rings
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.62f to Color.Transparent,
                                0.88f to SpaidyObsidian.copy(alpha = 0.56f),
                                1.0f to SpaidyObsidian,
                            ),
                        ),
                    ),
            )
        }

        // Delicate corner optical targeting brackets framing the stage
        CornerReticles(
            modifier = Modifier.fillMaxSize(0.92f),
            accentColor = when {
                visualState.isErrorState -> SpaidyRedBright
                visualState.usesCyanDominance -> SpaidyCyan
                else -> SpaidyRed
            },
            alphaScale = if (visualState.isSleepingState) 0.35f else 1f,
        )
        }

        if (showWaveform) {
            Spacer(modifier = Modifier.height(6.dp))
            SpaidyWaveform(
                amplitudes = visualState.waveProfile,
                cyanDominance = visualState.usesCyanDominance,
                isSleeping = visualState.isSleepingState,
                isError = visualState.isErrorState,
                audioLevel = audioLevel,
                animationPhase = if (isPaused) 0f else fastPhase,
                height = waveformHeight,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 320.dp)
                    .padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun CornerReticles(
    modifier: Modifier = Modifier,
    accentColor: Color,
    alphaScale: Float = 1f,
) {
    Canvas(modifier = modifier) {
        val len = 16.dp.toPx()
        val stroke = 1.5.dp.toPx()
        val pad = 4.dp.toPx()
        val primary = accentColor.copy(alpha = 0.55f * alphaScale)
        val secondary = (if (accentColor == SpaidyCyan) SpaidyRed else SpaidyCyan)
            .copy(alpha = 0.45f * alphaScale)

        // Top-left
        drawLine(primary, Offset(pad, pad), Offset(pad + len, pad), stroke, StrokeCap.Round)
        drawLine(primary, Offset(pad, pad), Offset(pad, pad + len), stroke, StrokeCap.Round)

        // Top-right
        drawLine(secondary, Offset(size.width - pad, pad), Offset(size.width - pad - len, pad), stroke, StrokeCap.Round)
        drawLine(secondary, Offset(size.width - pad, pad), Offset(size.width - pad, pad + len), stroke, StrokeCap.Round)

        // Bottom-left
        drawLine(secondary, Offset(pad, size.height - pad), Offset(pad + len, size.height - pad), stroke, StrokeCap.Round)
        drawLine(secondary, Offset(pad, size.height - pad), Offset(pad, size.height - pad - len), stroke, StrokeCap.Round)

        // Bottom-right
        drawLine(primary, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - len, size.height - pad), stroke, StrokeCap.Round)
        drawLine(primary, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - len), stroke, StrokeCap.Round)
    }
}
