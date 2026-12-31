package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SpaidyCyan
import com.example.ui.theme.SpaidyRed
import com.example.ui.theme.SpaidyRedBright
import com.example.ui.theme.SpaidyWhite
import kotlin.math.abs
import kotlin.math.sin

/**
 * Live audio-reactive waveform visualizer driven cleanly inside DrawScope without
 * triggering per-frame layout passes or recompositions.
 */
@Composable
fun SpaidyWaveform(
    amplitudes: List<Float>,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    cyanDominance: Boolean = false,
    isSleeping: Boolean = false,
    isError: Boolean = false,
    audioLevel: Float = 0f,
    animationPhase: Float = 0f,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        if (amplitudes.isEmpty()) return@Canvas

        // Delicate baseline hairline spanning the full acoustic stage
        drawLine(
            brush = Brush.horizontalGradient(
                colors = when {
                    isError -> listOf(
                        SpaidyRed.copy(alpha = 0f),
                        SpaidyRedBright.copy(alpha = 0.72f),
                        SpaidyRed.copy(alpha = 0f),
                    )
                    isSleeping -> listOf(
                        SpaidyWhite.copy(alpha = 0f),
                        SpaidyCyan.copy(alpha = 0.14f),
                        SpaidyWhite.copy(alpha = 0f),
                    )
                    else -> listOf(
                        SpaidyWhite.copy(alpha = 0f),
                        SpaidyCyan.copy(alpha = 0.30f),
                        SpaidyRed.copy(alpha = 0.30f),
                        SpaidyWhite.copy(alpha = 0f),
                    )
                },
            ),
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
        )

        val count = amplitudes.size
        val barSpacing = size.width / count
        val barWidth = (barSpacing * 0.42f).coerceIn(2.dp.toPx(), 4.dp.toPx())
        val cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val centerIndex = (count - 1) / 2f
        val maxBarHeight = size.height * 0.90f
        val minBarHeight = 3.5.dp.toPx()

        amplitudes.forEachIndexed { index, rawAmplitude ->
            val distFromCenter = abs(index - centerIndex) / centerIndex.coerceAtLeast(1f)
            val edgeAlpha = ((1f - distFromCenter * 0.52f) * if (isSleeping) 0.42f else 1f)
                .coerceIn(0.18f, 1f)

            val harmonic = if (animationPhase != 0f) {
                0.72f + 0.38f * abs(sin(animationPhase + index * 0.48f))
            } else {
                1f
            }

            val dynamicBoost = when {
                isSleeping -> 0.45f
                isError -> 0.85f + 0.30f * abs(sin(animationPhase * 2.2f + index * 1.1f))
                audioLevel > 0.01f -> 0.58f + audioLevel * 0.62f
                else -> 0.85f
            }

            val amp = (rawAmplitude * harmonic * dynamicBoost).coerceIn(0.06f, 1f)
            val barHeight = minBarHeight + (maxBarHeight - minBarHeight) * amp
            val left = index * barSpacing + (barSpacing - barWidth) / 2f
            val top = (size.height - barHeight) / 2f

            val barBrush = when {
                isError -> Brush.verticalGradient(
                    colors = listOf(
                        SpaidyRedBright.copy(alpha = edgeAlpha),
                        SpaidyWhite.copy(alpha = edgeAlpha * 0.7f),
                        SpaidyRed.copy(alpha = edgeAlpha),
                    ),
                    startY = top,
                    endY = top + barHeight,
                )
                cyanDominance -> Brush.verticalGradient(
                    colors = listOf(
                        SpaidyCyan.copy(alpha = edgeAlpha),
                        SpaidyWhite.copy(alpha = (edgeAlpha * 0.85f).coerceAtMost(0.95f)),
                        SpaidyRed.copy(alpha = edgeAlpha * 0.72f),
                    ),
                    startY = top,
                    endY = top + barHeight,
                )
                else -> Brush.verticalGradient(
                    colors = listOf(
                        SpaidyRed.copy(alpha = edgeAlpha),
                        SpaidyWhite.copy(alpha = (edgeAlpha * 0.78f).coerceAtMost(0.92f)),
                        SpaidyCyan.copy(alpha = edgeAlpha * 0.86f),
                    ),
                    startY = top,
                    endY = top + barHeight,
                )
            }

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = cornerRadius,
            )
        }
    }
}
