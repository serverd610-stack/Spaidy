package com.example

import com.example.overlay.BubbleBounds
import com.example.overlay.BubblePosition
import com.example.overlay.SpaidyBubbleMath
import com.example.overlay.SpaidyOverlayStateHolder
import com.example.wakeword.TapToTalkFallbackWakeWordEngine
import com.example.wakeword.WakeWordConfig
import com.example.wakeword.WakeWordStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaidyOverlayTest {

    private val defaultBounds = BubbleBounds(
        screenWidth = 1080,
        screenHeight = 2400,
        bubbleSizePx = 160,
        horizontalMarginPx = 32,
        topInsetPx = 120,
        bottomInsetPx = 140,
    )

    @Test
    fun bubbleClamp_keepsBubbleInsideSafeInsets() {
        val clampedTopLeft = SpaidyBubbleMath.clamp(-200, -50, defaultBounds)
        assertEquals(BubblePosition(32, 120), clampedTopLeft)

        val clampedBottomRight = SpaidyBubbleMath.clamp(2000, 3000, defaultBounds)
        assertEquals(BubblePosition(1080 - 160 - 32, 2400 - 160 - 140), clampedBottomRight)
    }

    @Test
    fun bubbleSnap_snapsToNearestLeftOrRightEdge() {
        val leftSide = SpaidyBubbleMath.snapToNearestEdge(240, 600, defaultBounds)
        assertEquals(32, leftSide.x)
        assertEquals(600, leftSide.y)

        val rightSide = SpaidyBubbleMath.snapToNearestEdge(700, 900, defaultBounds)
        assertEquals(1080 - 160 - 32, rightSide.x)
        assertEquals(900, rightSide.y)
    }

    @Test
    fun gestureDetection_distinguishesTapFromDrag() {
        assertTrue(SpaidyBubbleMath.isClickGesture(4f, 6f, touchSlopPx = 20f))
        assertFalse(SpaidyBubbleMath.isClickGesture(32f, 5f, touchSlopPx = 20f))
        assertFalse(SpaidyBubbleMath.isClickGesture(2f, -25f, touchSlopPx = 20f))
    }

    @Test
    fun panelPosition_staysWithinScreenBoundsNearTopAndBottomEdges() {
        val topRightBubble = BubblePosition(x = 888, y = 120)
        val panelTop = SpaidyBubbleMath.computePanelPosition(
            bubblePosition = topRightBubble,
            panelWidthPx = 800,
            panelHeightPx = 1100,
            bounds = defaultBounds,
        )
        assertTrue(panelTop.x >= defaultBounds.horizontalMarginPx)
        assertTrue(panelTop.x + 800 <= defaultBounds.screenWidth - defaultBounds.horizontalMarginPx)
        assertTrue(panelTop.y >= defaultBounds.topInsetPx)

        val bottomLeftBubble = BubblePosition(x = 32, y = 2100)
        val panelBottom = SpaidyBubbleMath.computePanelPosition(
            bubblePosition = bottomLeftBubble,
            panelWidthPx = 800,
            panelHeightPx = 1100,
            bounds = defaultBounds,
        )
        assertEquals(defaultBounds.horizontalMarginPx, panelBottom.x)
        assertTrue(panelBottom.y + 1100 <= defaultBounds.screenHeight - defaultBounds.bottomInsetPx)
    }

    @Test
    fun overlayStateHolder_tracksLifecycleAndClearsOnStop() {
        SpaidyOverlayStateHolder.setRunning(true)
        SpaidyOverlayStateHolder.setExpanded(true)
        SpaidyOverlayStateHolder.setMicActive(true)
        SpaidyOverlayStateHolder.setBubblePosition(32, 400)

        val active = SpaidyOverlayStateHolder.status.value
        assertTrue(active.isRunning)
        assertTrue(active.isExpanded)
        assertTrue(active.isMicActive)
        assertEquals(32, active.lastBubbleX)
        assertEquals(400, active.lastBubbleY)
        assertNull(active.lastError)

        SpaidyOverlayStateHolder.setRunning(false)
        val stopped = SpaidyOverlayStateHolder.status.value
        assertFalse(stopped.isRunning)
        assertFalse(stopped.isExpanded)
        assertFalse(stopped.isMicActive)
    }

    @Test
    fun wakeWordFallback_neverFalselyReportsActiveListening() {
        val engine = TapToTalkFallbackWakeWordEngine()
        assertEquals(WakeWordStatus.DISABLED, engine.snapshot.value.status)
        assertFalse(engine.snapshot.value.isSupportedOnBuild)

        engine.updateConfig(WakeWordConfig(phrase = "Hey Spaidy", enabled = true))
        assertEquals(WakeWordStatus.UNAVAILABLE_ON_DEVICE, engine.snapshot.value.status)
        assertFalse(engine.snapshot.value.isSupportedOnBuild)
        assertTrue(engine.snapshot.value.statusDetail.contains("tap-to-talk", ignoreCase = true))

        var triggered = false
        engine.start { triggered = true }
        assertFalse(triggered)
        assertEquals(WakeWordStatus.UNAVAILABLE_ON_DEVICE, engine.snapshot.value.status)

        engine.stop()
        assertEquals(WakeWordStatus.STOPPED, engine.snapshot.value.status)
    }
}
