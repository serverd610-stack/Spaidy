package com.example.overlay

import kotlin.math.abs

/**
 * Pure screen-geometry helper for the draggable floating SPAIDY bubble.
 * Clamps positions safely away from system bars and snaps cleanly to left/right
 * edges so the bubble never blocks central buttons or critical screen controls.
 */
data class BubblePosition(
    val x: Int,
    val y: Int,
)

data class BubbleBounds(
    val screenWidth: Int,
    val screenHeight: Int,
    val bubbleSizePx: Int,
    val horizontalMarginPx: Int,
    val topInsetPx: Int,
    val bottomInsetPx: Int,
) {
    val minX: Int get() = horizontalMarginPx
    val maxX: Int get() = (screenWidth - bubbleSizePx - horizontalMarginPx).coerceAtLeast(minX)
    val minY: Int get() = topInsetPx
    val maxY: Int get() = (screenHeight - bubbleSizePx - bottomInsetPx).coerceAtLeast(minY)
}

object SpaidyBubbleMath {
    fun clamp(x: Int, y: Int, bounds: BubbleBounds): BubblePosition = BubblePosition(
        x = x.coerceIn(bounds.minX, bounds.maxX),
        y = y.coerceIn(bounds.minY, bounds.maxY),
    )

    fun snapToNearestEdge(x: Int, y: Int, bounds: BubbleBounds): BubblePosition {
        val clamped = clamp(x, y, bounds)
        val centerBubbleX = clamped.x + (bounds.bubbleSizePx / 2)
        val screenCenterX = bounds.screenWidth / 2
        val targetX = if (centerBubbleX < screenCenterX) bounds.minX else bounds.maxX
        return BubblePosition(x = targetX, y = clamped.y)
    }

    fun defaultPosition(bounds: BubbleBounds): BubblePosition = clamp(
        x = bounds.maxX,
        y = bounds.minY + ((bounds.maxY - bounds.minY) / 3),
        bounds = bounds,
    )

    fun isClickGesture(dx: Float, dy: Float, touchSlopPx: Float): Boolean =
        abs(dx) <= touchSlopPx && abs(dy) <= touchSlopPx

    fun computePanelPosition(
        bubblePosition: BubblePosition,
        panelWidthPx: Int,
        panelHeightPx: Int,
        bounds: BubbleBounds,
    ): BubblePosition {
        val maxPanelX = (bounds.screenWidth - panelWidthPx - bounds.horizontalMarginPx)
            .coerceAtLeast(bounds.horizontalMarginPx)
        val maxPanelY = (bounds.screenHeight - panelHeightPx - bounds.bottomInsetPx)
            .coerceAtLeast(bounds.topInsetPx)

        val preferredX = if (bubblePosition.x + (bounds.bubbleSizePx / 2) < bounds.screenWidth / 2) {
            bounds.horizontalMarginPx
        } else {
            maxPanelX
        }
        val preferredY = (bubblePosition.y - panelHeightPx / 4).coerceIn(bounds.topInsetPx, maxPanelY)
        return BubblePosition(
            x = preferredX.coerceIn(bounds.horizontalMarginPx, maxPanelX),
            y = preferredY,
        )
    }
}
