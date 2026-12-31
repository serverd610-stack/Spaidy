package com.example.ui.animation

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path

/**
 * Pixel-calibrated normalized coordinates measured from the approved Phase 1 portrait
 * (`img_spaidy_idle_1798732150509.jpg`, 896x1200) inside its `Alignment.TopCenter` 1:1
 * square crop (0..896 x 0..896). Keeping these anchors centralized ensures layered eye blinks,
 * neural scan beams, temple arcs, and mouth visualizers stay locked across all screen sizes.
 */
object SpaidyMaskGeometry {
    // Eye centers (normalized 0f..1f inside top square crop)
    val LeftEyeCenter = Offset(0.360f, 0.534f)
    val RightEyeCenter = Offset(0.640f, 0.534f)

    // Eye bounding box spans
    const val EYE_TOP_Y = 0.468f
    const val EYE_BOTTOM_Y = 0.588f
    const val EYE_HALF_WIDTH = 0.068f

    // Temple receiver anchors (listening acoustic waves)
    val LeftTempleAnchor = Offset(0.242f, 0.486f)
    val RightTempleAnchor = Offset(0.758f, 0.486f)

    // Lower jaw / chin faceplate grill center (speaking equalizer visualizer)
    val SpeechGrillCenter = Offset(0.500f, 0.728f)
    const val SPEECH_GRILL_HALF_WIDTH = 0.095f

    /**
     * Exact angular arachnid left eye lens silhouette path mapped onto [size].
     */
    fun buildLeftEyePath(size: Size): Path {
        val w = size.width
        val h = size.height
        return Path().apply {
            moveTo(0.303f * w, 0.468f * h) // Outer top tip
            quadraticTo(0.366f * w, 0.492f * h, 0.439f * w, 0.562f * h) // Upper brow slope
            quadraticTo(0.398f * w, 0.592f * h, 0.366f * w, 0.588f * h) // Lower inner curve
            quadraticTo(0.312f * w, 0.580f * h, 0.300f * w, 0.506f * h) // Outer cheek arc
            close()
        }
    }

    /**
     * Symmetrical mirrored right eye lens silhouette path mapped onto [size].
     */
    fun buildRightEyePath(size: Size): Path {
        val w = size.width
        val h = size.height
        return Path().apply {
            moveTo(0.697f * w, 0.468f * h) // Outer top tip
            quadraticTo(0.634f * w, 0.492f * h, 0.561f * w, 0.562f * h) // Upper brow slope
            quadraticTo(0.602f * w, 0.592f * h, 0.634f * w, 0.588f * h) // Lower inner curve
            quadraticTo(0.688f * w, 0.580f * h, 0.700f * w, 0.506f * h) // Outer cheek arc
            close()
        }
    }
}
