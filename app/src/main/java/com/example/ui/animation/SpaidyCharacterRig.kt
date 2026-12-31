package com.example.ui.animation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.example.ui.model.SpaidyVisualState
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyObsidian
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedBright
import com.example.ui.theme.SpaidyWhite
import kotlin.math.abs
import kotlin.math.sin

/**
 * Hardware-accelerated articulated overlay rig rendered directly over the approved Phase 1
 * character portrait. Drives realistic shutter eyelid blinking, per-state optic illumination,
 * cyan neural scan sweeps, listening temple acoustic waves, speaking chin equalizer slits,
 * and brief crimson error flashes without altering the mask identity.
 */
@Composable
fun SpaidyCharacterRigOverlay(
    state: SpaidyVisualState,
    blinkProgress: Float,
    ambientPhase: Float,
    fastPhase: Float,
    audioLevel: Float,
    errorFlashStrength: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val leftEye = SpaidyMaskGeometry.buildLeftEyePath(size)
        val rightEye = SpaidyMaskGeometry.buildRightEyePath(size)
        val leftCenter = Offset(
            SpaidyMaskGeometry.LeftEyeCenter.x * size.width,
            SpaidyMaskGeometry.LeftEyeCenter.y * size.height,
        )
        val rightCenter = Offset(
            SpaidyMaskGeometry.RightEyeCenter.x * size.width,
            SpaidyMaskGeometry.RightEyeCenter.y * size.height,
        )

        // 1. State-specific eye illumination & optic shader layers
        when (state) {
            SpaidyVisualState.IDLE -> {
                val breathGlow = 0.08f + 0.14f * ((sin(ambientPhase) + 1f) * 0.5f)
                drawEyeGlow(leftEye, rightEye, leftCenter, rightCenter, SpaidyWhite, breathGlow)
            }
            SpaidyVisualState.LISTENING -> {
                val boost = (0.18f + audioLevel * 0.42f).coerceIn(0.18f, 0.62f)
                drawEyeGlow(leftEye, rightEye, leftCenter, rightCenter, SpaidyCyan, boost * 0.7f)
                drawListeningOpticRings(leftEye, leftCenter, audioLevel, fastPhase)
                drawListeningOpticRings(rightEye, rightCenter, audioLevel, fastPhase)
                drawListeningTempleWaves(audioLevel, fastPhase)
            }
            SpaidyVisualState.THINKING -> {
                val pulse = 0.18f + 0.22f * ((sin(fastPhase * 1.4f) + 1f) * 0.5f)
                drawEyeGlow(leftEye, rightEye, leftCenter, rightCenter, SpaidyCyan, pulse)
                drawThinkingScanBeam(leftEye, fastPhase)
                drawThinkingScanBeam(rightEye, fastPhase + 0.9f)
                drawThinkingBrowNodes(fastPhase)
            }
            SpaidyVisualState.SPEAKING -> {
                val speechGlow = (0.20f + audioLevel * 0.48f).coerceIn(0.20f, 0.68f)
                drawEyeGlow(leftEye, rightEye, leftCenter, rightCenter, SpaidyCyan, speechGlow * 0.65f)
                drawSpeakingChinVisualizer(audioLevel, fastPhase)
            }
            SpaidyVisualState.SLEEPING -> {
                val calmGlow = 0.06f + 0.08f * ((sin(ambientPhase * 0.65f) + 1f) * 0.5f)
                drawEyeGlow(leftEye, rightEye, leftCenter, rightCenter, SpaidyObsidian, 0.46f - calmGlow)
            }
            SpaidyVisualState.ERROR -> {
                val redFlash = (0.28f + 0.56f * errorFlashStrength).coerceIn(0f, 0.88f)
                drawEyeGlow(leftEye, rightEye, leftCenter, rightCenter, SpaidyRedBright, redFlash)
                drawErrorVisorLine(redFlash)
            }
        }

        // 2. Sculpted armored shutter eyelids clipped precisely inside each eye lens
        val effectiveClosure = when (state) {
            SpaidyVisualState.SLEEPING -> 0.74f + 0.06f * ((sin(ambientPhase * 0.65f) + 1f) * 0.5f)
            SpaidyVisualState.THINKING -> blinkProgress.coerceAtLeast(0.18f)
            else -> blinkProgress
        }.coerceIn(0f, 1f)

        if (effectiveClosure > 0.01f) {
            drawArmoredEyelid(leftEye, effectiveClosure)
            drawArmoredEyelid(rightEye, effectiveClosure)
        }
    }
}

private fun DrawScope.drawEyeGlow(
    leftEye: Path,
    rightEye: Path,
    leftCenter: Offset,
    rightCenter: Offset,
    color: Color,
    alpha: Float,
) {
    val radius = size.width * 0.105f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha * 0.55f), Color.Transparent),
            center = leftCenter,
            radius = radius,
        ),
        radius = radius,
        center = leftCenter,
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha * 0.55f), Color.Transparent),
            center = rightCenter,
            radius = radius,
        ),
        radius = radius,
        center = rightCenter,
    )
    clipPath(leftEye) {
        drawRect(color = color.copy(alpha = alpha * 0.45f))
    }
    clipPath(rightEye) {
        drawRect(color = color.copy(alpha = alpha * 0.45f))
    }
}

private fun DrawScope.drawArmoredEyelid(
    eyePath: Path,
    closure: Float,
) {
    val topY = SpaidyMaskGeometry.EYE_TOP_Y * size.height
    val bottomY = SpaidyMaskGeometry.EYE_BOTTOM_Y * size.height
    val eyeHeight = bottomY - topY

    // Upper shutter drops farther (realistic blink), lower shutter meets slightly upward
    val upperLidBottom = topY + eyeHeight * (closure * 0.72f)
    val lowerLidTop = bottomY - eyeHeight * (closure * 0.34f)

    clipPath(eyePath) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    SpaidyObsidian,
                    Color(0xFF0A0D12),
                ),
                startY = topY,
                endY = upperLidBottom,
            ),
            topLeft = Offset(0f, topY - 4f),
            size = Size(size.width, (upperLidBottom - topY) + 4f),
        )
        drawRect(
            color = SpaidyObsidian,
            topLeft = Offset(0f, lowerLidTop),
            size = Size(size.width, (bottomY - lowerLidTop) + 4f),
        )

        // Subtle rim specular glint along the closing upper eyelid edge
        if (closure < 0.92f) {
            drawLine(
                color = SpaidyCyan.copy(alpha = 0.22f * (1f - closure * 0.6f)),
                start = Offset(0f, upperLidBottom),
                end = Offset(size.width, upperLidBottom),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }
}

private fun DrawScope.drawListeningOpticRings(
    eyePath: Path,
    center: Offset,
    audioLevel: Float,
    fastPhase: Float,
) {
    val base = size.width * 0.036f
    val pulseRadius = base + size.width * (0.010f * audioLevel + 0.004f * sin(fastPhase * 2.2f))
    clipPath(eyePath) {
        drawCircle(
            color = SpaidyCyan.copy(alpha = (0.35f + audioLevel * 0.5f).coerceAtMost(0.9f)),
            radius = pulseRadius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
}

private fun DrawScope.drawListeningTempleWaves(
    audioLevel: Float,
    fastPhase: Float,
) {
    val leftAnchor = Offset(
        SpaidyMaskGeometry.LeftTempleAnchor.x * size.width,
        SpaidyMaskGeometry.LeftTempleAnchor.y * size.height,
    )
    val rightAnchor = Offset(
        SpaidyMaskGeometry.RightTempleAnchor.x * size.width,
        SpaidyMaskGeometry.RightTempleAnchor.y * size.height,
    )

    val rings = 3
    for (i in 0 until rings) {
        val progress = ((fastPhase * 0.35f + i / rings.toFloat()) % 1f)
        val radius = size.width * (0.045f + progress * (0.11f + audioLevel * 0.045f))
        val alpha = (1f - progress) * (0.28f + audioLevel * 0.52f)
        val stroke = Stroke(width = (1.8f - progress * 0.8f).dp.toPx(), cap = StrokeCap.Round)

        drawArc(
            color = SpaidyCyan.copy(alpha = alpha),
            startAngle = 148f,
            sweepAngle = 64f,
            useCenter = false,
            topLeft = Offset(leftAnchor.x - radius, leftAnchor.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = stroke,
        )
        drawArc(
            color = SpaidyCyan.copy(alpha = alpha),
            startAngle = -32f,
            sweepAngle = 64f,
            useCenter = false,
            topLeft = Offset(rightAnchor.x - radius, rightAnchor.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = stroke,
        )
    }
}

private fun DrawScope.drawThinkingScanBeam(
    eyePath: Path,
    fastPhase: Float,
) {
    val topY = SpaidyMaskGeometry.EYE_TOP_Y * size.height
    val bottomY = SpaidyMaskGeometry.EYE_BOTTOM_Y * size.height
    val scanT = (sin(fastPhase * 2.1f) + 1f) * 0.5f
    val beamY = topY + (bottomY - topY) * scanT
    val bandHalf = 6.dp.toPx()

    clipPath(eyePath) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    SpaidyCyan.copy(alpha = 0.72f),
                    SpaidyWhite.copy(alpha = 0.55f),
                    Color.Transparent,
                ),
                startY = beamY - bandHalf,
                endY = beamY + bandHalf,
            ),
            topLeft = Offset(0f, beamY - bandHalf),
            size = Size(size.width, bandHalf * 2f),
        )
    }
}

private fun DrawScope.drawThinkingBrowNodes(
    fastPhase: Float,
) {
    val centerX = size.width * 0.5f
    val browY = size.height * 0.365f
    val pulseA = (sin(fastPhase * 1.9f) + 1f) * 0.5f
    val pulseB = (sin(fastPhase * 1.9f + 2.1f) + 1f) * 0.5f

    // Subtle red and cyan dual telemetry pulses along the forehead armor seam
    val span = size.width * 0.085f
    drawLine(
        color = SpaidyRed.copy(alpha = 0.25f + 0.50f * pulseA),
        start = Offset(centerX - span, browY + size.height * 0.045f),
        end = Offset(centerX - span * 0.45f, browY),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawLine(
        color = SpaidyCyan.copy(alpha = 0.25f + 0.50f * pulseB),
        start = Offset(centerX + span * 0.45f, browY),
        end = Offset(centerX + span, browY + size.height * 0.045f),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = SpaidyCyan.copy(alpha = 0.35f + 0.55f * pulseB),
        radius = (2.5f + 1.5f * pulseB).dp.toPx(),
        center = Offset(centerX, browY - size.height * 0.03f),
    )
}

private fun DrawScope.drawSpeakingChinVisualizer(
    audioLevel: Float,
    fastPhase: Float,
) {
    val centerX = SpaidyMaskGeometry.SpeechGrillCenter.x * size.width
    val centerY = SpaidyMaskGeometry.SpeechGrillCenter.y * size.height
    val halfWidth = SpaidyMaskGeometry.SPEECH_GRILL_HALF_WIDTH * size.width

    // Ambient soft luminous halo behind the faceplate voice grill
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                SpaidyCyan.copy(alpha = 0.14f + audioLevel * 0.26f),
                SpaidyRed.copy(alpha = 0.06f + audioLevel * 0.12f),
                Color.Transparent,
            ),
            center = Offset(centerX, centerY),
            radius = halfWidth * 1.45f,
        ),
        radius = halfWidth * 1.45f,
        center = Offset(centerX, centerY),
    )

    // 7 symmetric glowing equalizer slits synced cleanly to speech amplitude
    val barCount = 7
    val totalWidth = halfWidth * 1.85f
    val slot = totalWidth / barCount
    val barWidth = (slot * 0.48f).coerceIn(2.dp.toPx(), 4.dp.toPx())
    val maxBarHeight = size.height * 0.072f
    val minBarHeight = 3.5.dp.toPx()
    val midIndex = (barCount - 1) / 2f

    for (i in 0 until barCount) {
        val dist = abs(i - midIndex) / midIndex
        val envelope = 1f - dist * 0.55f
        val shimmer = abs(sin(fastPhase * 3.1f + i * 0.9f))
        val level = ((audioLevel * 0.78f + shimmer * 0.32f) * envelope).coerceIn(0.12f, 1f)
        val barH = minBarHeight + (maxBarHeight - minBarHeight) * level
        val x = centerX - totalWidth / 2f + i * slot + (slot - barWidth) / 2f
        val y = centerY - barH / 2f

        val barBrush = Brush.verticalGradient(
            colors = listOf(
                SpaidyCyan.copy(alpha = 0.92f),
                SpaidyWhite.copy(alpha = 0.95f),
                SpaidyRed.copy(alpha = 0.85f),
            ),
            startY = y,
            endY = y + barH,
        )

        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(x, y),
            size = Size(barWidth, barH),
            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
        )
    }
}

private fun DrawScope.drawErrorVisorLine(
    flashStrength: Float,
) {
    val y = size.height * 0.532f
    drawLine(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                SpaidyRedBright.copy(alpha = flashStrength * 0.65f),
                Color.Transparent,
            ),
        ),
        start = Offset(size.width * 0.16f, y),
        end = Offset(size.width * 0.84f, y),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
}
