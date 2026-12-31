package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedBright
import com.example.ui.theme.SpaidyRedDeep
import com.example.ui.theme.SpaidyWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Articulated holographic orbital rings inspired by futuristic arachnid telemetry.
 * Supports smooth continuous rotation, audio-reactive halo pulses, calm sleeping mode,
 * and brief crimson error warning shockwaves driven by external animation phase inputs.
 */
@Composable
fun SpaidyOrbitalRings(
    modifier: Modifier = Modifier,
    angleOffsetDegrees: Float = 0f,
    rotationDegrees: Float = 0f,
    pulseScale: Float = 0f,
    audioLevel: Float = 0f,
    cyanDominance: Boolean = false,
    isSleeping: Boolean = false,
    isError: Boolean = false,
    errorFlashStrength: Float = 0f,
    showAmbientGlow: Boolean = true,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = min(size.width, size.height) * 0.44f
        if (baseRadius <= 0f) return@Canvas

        val intensity = when {
            isSleeping -> 0.34f
            isError -> 0.92f
            else -> 1f
        }

        if (showAmbientGlow) {
            drawAmbientBackdrop(
                center = center,
                baseRadius = baseRadius,
                cyanDominance = cyanDominance,
                pulseScale = pulseScale,
                audioLevel = audioLevel,
                isSleeping = isSleeping,
                isError = isError,
                errorFlashStrength = errorFlashStrength,
            )
        }

        val combinedAngle = angleOffsetDegrees + rotationDegrees
        val outerRadius = baseRadius * (1.07f + audioLevel * 0.035f + pulseScale * 0.015f)
        val midRadius = baseRadius * 0.96f
        val innerRadius = baseRadius * 0.85f

        val primaryColor = when {
            isError -> SpaidyRedBright
            cyanDominance -> SpaidyCyan
            else -> SpaidyRed
        }
        val secondaryColor = when {
            isError -> SpaidyRed
            cyanDominance -> SpaidyRed
            else -> SpaidyCyan
        }

        // Faint geometric arachnid radial struts (subtle 8-axis symmetry)
        if (!isSleeping) {
            drawRadialGuides(
                center = center,
                innerRadius = innerRadius * 0.72f,
                outerRadius = outerRadius * 1.06f,
                angleOffsetDegrees = combinedAngle * 0.25f,
            )
        }

        // Subtle continuous hairline perimeter ring
        drawCircle(
            color = SpaidyWhite.copy(alpha = 0.08f * intensity),
            radius = midRadius,
            center = center,
            style = Stroke(width = 1.dp.toPx()),
        )

        // Dynamic expanding acoustic pulse ring for Listening / Speaking
        if (audioLevel > 0.05f && !isSleeping && !isError) {
            val haloRadius = outerRadius * (1.02f + audioLevel * 0.11f)
            drawCircle(
                color = primaryColor.copy(alpha = (audioLevel * 0.32f).coerceAtMost(0.42f)),
                radius = haloRadius,
                center = center,
                style = Stroke(width = (1.5f + audioLevel * 1.5f).dp.toPx()),
            )
        }

        // Brief crimson warning shockwave ring during ERROR
        if (isError) {
            val warnRadius = outerRadius * (0.98f + errorFlashStrength * 0.16f)
            drawCircle(
                color = SpaidyRedBright.copy(alpha = (0.25f + 0.55f * errorFlashStrength).coerceAtMost(0.85f)),
                radius = warnRadius,
                center = center,
                style = Stroke(width = (2f + 2f * errorFlashStrength).dp.toPx()),
            )
        }

        // Outer segmented arc band
        drawArcBand(
            center = center,
            radius = outerRadius,
            startAngle = -58f + combinedAngle,
            sweepAngle = if (isSleeping) 48f else 82f,
            color = primaryColor.copy(alpha = (0.62f * intensity).coerceAtMost(0.9f)),
            strokeWidth = (if (isSleeping) 1.25f else 2f).dp.toPx(),
        )
        drawArcBand(
            center = center,
            radius = outerRadius,
            startAngle = 122f + combinedAngle,
            sweepAngle = if (isSleeping) 42f else 68f,
            color = secondaryColor.copy(alpha = (0.48f * intensity).coerceAtMost(0.8f)),
            strokeWidth = (if (isSleeping) 1.1f else 1.75f).dp.toPx(),
        )
        drawArcBand(
            center = center,
            radius = outerRadius * 1.02f,
            startAngle = 46f - combinedAngle * 0.65f,
            sweepAngle = 24f,
            color = if (isError) SpaidyRedBright.copy(alpha = 0.55f) else SpaidyCyan.copy(alpha = 0.35f * intensity),
            strokeWidth = 1.dp.toPx(),
        )

        // Inner counter-rotating precision caliper arcs
        drawArcBand(
            center = center,
            radius = innerRadius,
            startAngle = 198f - combinedAngle * 0.75f,
            sweepAngle = 56f,
            color = primaryColor.copy(alpha = 0.40f * intensity),
            strokeWidth = 1.5.dp.toPx(),
        )
        drawArcBand(
            center = center,
            radius = innerRadius,
            startAngle = 18f - combinedAngle * 0.75f,
            sweepAngle = 42f,
            color = secondaryColor.copy(alpha = 0.36f * intensity),
            strokeWidth = 1.5.dp.toPx(),
        )

        // Outer calibrated degree tick marks
        if (!isSleeping) {
            drawDegreeTicks(
                center = center,
                radius = outerRadius + 6.dp.toPx(),
                tickCount = 48,
                accentColor = secondaryColor,
                angleOffsetDegrees = combinedAngle * 0.2f,
            )
        }

        // Orbital anchor nodes
        drawNodeDot(center, outerRadius, -58f + combinedAngle, primaryColor.copy(alpha = intensity))
        drawNodeDot(center, outerRadius, 122f + combinedAngle, secondaryColor.copy(alpha = intensity))
        if (!isSleeping) {
            drawNodeDot(center, midRadius, 210f - combinedAngle * 0.45f, SpaidyWhite.copy(alpha = 0.6f), 2.2f)
        }
    }
}

private fun DrawScope.drawAmbientBackdrop(
    center: Offset,
    baseRadius: Float,
    cyanDominance: Boolean,
    pulseScale: Float,
    audioLevel: Float,
    isSleeping: Boolean,
    isError: Boolean,
    errorFlashStrength: Float,
) {
    val redCenter = Offset(center.x - baseRadius * 0.26f, center.y - baseRadius * 0.14f)
    val cyanCenter = Offset(center.x + baseRadius * 0.28f, center.y + baseRadius * 0.12f)
    val glowScale = 1.10f + pulseScale * 0.08f + audioLevel * 0.12f

    val redAlpha = when {
        isError -> 0.38f + errorFlashStrength * 0.38f
        isSleeping -> 0.12f
        cyanDominance -> 0.24f + audioLevel * 0.12f
        else -> 0.40f + audioLevel * 0.18f
    }
    val cyanAlpha = when {
        isError -> 0.02f
        isSleeping -> 0.06f
        cyanDominance -> 0.20f + audioLevel * 0.18f
        else -> 0.10f + audioLevel * 0.10f
    }

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                (if (isError) SpaidyRed else SpaidyRedDeep).copy(alpha = redAlpha),
                SpaidyRed.copy(alpha = redAlpha * 0.32f),
                Color.Transparent,
            ),
            center = redCenter,
            radius = baseRadius * glowScale,
        ),
        radius = baseRadius * glowScale,
        center = redCenter,
    )

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                SpaidyCyan.copy(alpha = cyanAlpha),
                SpaidyCyan.copy(alpha = cyanAlpha * 0.22f),
                Color.Transparent,
            ),
            center = cyanCenter,
            radius = baseRadius * (glowScale * 0.94f),
        ),
        radius = baseRadius * (glowScale * 0.94f),
        center = cyanCenter,
    )
}

private fun DrawScope.drawRadialGuides(
    center: Offset,
    innerRadius: Float,
    outerRadius: Float,
    angleOffsetDegrees: Float,
) {
    val axes = 8
    val step = 360f / axes
    for (i in 0 until axes) {
        val rad = ((i * step + 22.5f + angleOffsetDegrees) * PI / 180.0)
        val start = Offset(
            x = center.x + (cos(rad) * innerRadius).toFloat(),
            y = center.y + (sin(rad) * innerRadius).toFloat(),
        )
        val end = Offset(
            x = center.x + (cos(rad) * outerRadius).toFloat(),
            y = center.y + (sin(rad) * outerRadius).toFloat(),
        )
        drawLine(
            color = SpaidyWhite.copy(alpha = if (i % 2 == 0) 0.06f else 0.035f),
            start = start,
            end = end,
            strokeWidth = 0.75.dp.toPx(),
        )
    }
}

private fun DrawScope.drawArcBand(
    center: Offset,
    radius: Float,
    startAngle: Float,
    sweepAngle: Float,
    color: Color,
    strokeWidth: Float,
) {
    drawArc(
        color = color,
        startAngle = startAngle,
        sweepAngle = sweepAngle,
        useCenter = false,
        topLeft = Offset(center.x - radius, center.y - radius),
        size = Size(radius * 2f, radius * 2f),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawDegreeTicks(
    center: Offset,
    radius: Float,
    tickCount: Int,
    accentColor: Color,
    angleOffsetDegrees: Float,
) {
    val step = 360f / tickCount
    for (i in 0 until tickCount) {
        val isMajor = i % 6 == 0
        val tickLength = if (isMajor) 7.dp.toPx() else 3.dp.toPx()
        val rad = ((i * step + angleOffsetDegrees) * PI / 180.0)
        val start = Offset(
            x = center.x + (cos(rad) * radius).toFloat(),
            y = center.y + (sin(rad) * radius).toFloat(),
        )
        val end = Offset(
            x = center.x + (cos(rad) * (radius + tickLength)).toFloat(),
            y = center.y + (sin(rad) * (radius + tickLength)).toFloat(),
        )
        drawLine(
            color = if (isMajor) accentColor.copy(alpha = 0.55f) else SpaidyWhite.copy(alpha = 0.14f),
            start = start,
            end = end,
            strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.9.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawNodeDot(
    center: Offset,
    radius: Float,
    angleDegrees: Float,
    color: Color,
    radiusDp: Float = 3f,
) {
    val rad = angleDegrees * PI / 180.0
    val point = Offset(
        x = center.x + (cos(rad) * radius).toFloat(),
        y = center.y + (sin(rad) * radius).toFloat(),
    )
    drawCircle(
        color = color.copy(alpha = color.alpha * 0.28f),
        radius = (radiusDp * 2.2f).dp.toPx(),
        center = point,
    )
    drawCircle(
        color = color,
        radius = radiusDp.dp.toPx(),
        center = point,
    )
}
