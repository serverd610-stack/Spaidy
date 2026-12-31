package com.example.vision

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer

/**
 * Shared live status of Phase 6 screen sharing (`MediaProjection`).
 * Keeps zero image bytes stored on disk or persisted across stops.
 */
data class ScreenCaptureState(
    val isSharing: Boolean = false,
    val isAnalyzing: Boolean = false,
    val isRevoked: Boolean = false,
    val isProtectedFrameDetected: Boolean = false,
    val lastOcrPreview: String = "",
    val lastVisionSummary: String = "",
    val statusError: String? = null,
    val capturedWidth: Int = 0,
    val capturedHeight: Int = 0,
)

/**
 * Manages the Android [MediaProjection], [VirtualDisplay], and [ImageReader] lifecycle.
 * Strictly obeys Android 14+ rules:
 * - Only called AFTER `ScreenCaptureService.startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)`
 * - Registers [MediaProjection.Callback] BEFORE creating [VirtualDisplay]
 * - Uses single-use consent tokens (never cached or reused after stop/revocation)
 * - Releases all hardware/surface/bitmap resources immediately on stop or revocation
 */
object ScreenCaptureManager {
    private const val TAG = "ScreenCaptureManager"
    private const val VIRTUAL_DISPLAY_NAME = "SpaidyScreenVision"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(ScreenCaptureState())
    val state: StateFlow<ScreenCaptureState> = _state.asStateFlow()

    @Volatile
    private var mediaProjection: MediaProjection? = null

    @Volatile
    private var virtualDisplay: VirtualDisplay? = null

    @Volatile
    private var imageReader: ImageReader? = null

    @Volatile
    private var projectionCallback: MediaProjection.Callback? = null

    @Volatile
    private var onRevokedListener: (() -> Unit)? = null

    fun startCapture(
        context: Context,
        resultCode: Int,
        resultData: Intent,
        onRevoked: () -> Unit,
    ): Boolean {
        stopCapture(markRevoked = false)
        onRevokedListener = onRevoked

        return try {
            val manager = context.getSystemService(MediaProjectionManager::class.java)
                ?: return failStart("Screen capture service is unavailable on this device.")
            val projection = manager.getMediaProjection(resultCode, resultData)
                ?: return failStart("Screen-sharing permission was not granted.")

            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    Log.i(TAG, "MediaProjection stopped/revoked by user or system.")
                    val callbackHook = onRevokedListener
                    stopCapture(markRevoked = true)
                    callbackHook?.invoke()
                }
            }

            // Android 14+ requires registering the callback BEFORE createVirtualDisplay()
            projection.registerCallback(callback, mainHandler)

            val (captureWidth, captureHeight, densityDpi) = resolveCaptureMetrics(context)
            val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
            val display = projection.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                captureWidth,
                captureHeight,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler,
            )

            mediaProjection = projection
            projectionCallback = callback
            imageReader = reader
            virtualDisplay = display

            _state.value = ScreenCaptureState(
                isSharing = true,
                isRevoked = false,
                capturedWidth = captureWidth,
                capturedHeight = captureHeight,
            )
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException starting MediaProjection", e)
            failStart("Android blocked screen capture. Please grant screen-sharing permission again.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaProjection", e)
            failStart("Unable to start screen sharing right now.")
        }
    }

    /**
     * Grabs the latest rendered frame in memory as an immutable ARGB_8888 [Bitmap].
     * Caller owns the returned bitmap and should recycle it once analysis completes.
     */
    fun captureCurrentFrame(): Bitmap? {
        val reader = imageReader ?: return null
        val image = try {
            reader.acquireLatestImage()
        } catch (e: Exception) {
            Log.w(TAG, "acquireLatestImage failed", e)
            null
        } ?: return null

        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer: ByteBuffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val width = image.width
            val height = image.height
            if (width <= 0 || height <= 0 || pixelStride <= 0) return null

            val rowPadding = rowStride - pixelStride * width
            val paddedWidth = width + (rowPadding / pixelStride)
            val paddedBitmap = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            paddedBitmap.copyPixelsFromBuffer(buffer)

            if (rowPadding == 0) {
                paddedBitmap
            } else {
                val cropped = Bitmap.createBitmap(paddedBitmap, 0, 0, width, height)
                paddedBitmap.recycle()
                cropped
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to convert ImageReader frame to Bitmap", e)
            null
        } finally {
            runCatching { image.close() }
        }
    }

    fun setAnalyzing(analyzing: Boolean) {
        _state.update { it.copy(isAnalyzing = analyzing, statusError = if (analyzing) null else it.statusError) }
    }

    fun recordAnalysisOutcome(
        ocrPreview: String,
        summary: String,
        protectedDetected: Boolean,
        error: String? = null,
    ) {
        _state.update {
            it.copy(
                isAnalyzing = false,
                isProtectedFrameDetected = protectedDetected,
                lastOcrPreview = ocrPreview.take(280),
                lastVisionSummary = summary,
                statusError = error,
            )
        }
    }

    fun setError(message: String?) {
        _state.update { it.copy(isAnalyzing = false, statusError = message) }
    }

    fun stopCapture(markRevoked: Boolean = false) {
        onRevokedListener = null
        val display = virtualDisplay
        val reader = imageReader
        val projection = mediaProjection
        val callback = projectionCallback

        virtualDisplay = null
        imageReader = null
        mediaProjection = null
        projectionCallback = null

        runCatching { display?.release() }
        runCatching { reader?.close() }
        if (projection != null && callback != null) {
            runCatching { projection.unregisterCallback(callback) }
        }
        runCatching { projection?.stop() }

        _state.update {
            it.copy(
                isSharing = false,
                isAnalyzing = false,
                isRevoked = markRevoked,
                capturedWidth = 0,
                capturedHeight = 0,
                statusError = if (markRevoked) {
                    "Screen sharing was stopped or revoked. Tap Share Screen to restart."
                } else {
                    it.statusError
                },
            )
        }
    }

    private fun failStart(message: String): Boolean {
        stopCapture(markRevoked = false)
        _state.update { it.copy(isSharing = false, statusError = message) }
        return false
    }

    private fun resolveCaptureMetrics(context: Context): Triple<Int, Int, Int> {
        val wm = context.getSystemService(WindowManager::class.java)
        val densityDpi = context.resources.displayMetrics.densityDpi
        val rawWidth: Int
        val rawHeight: Int
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            rawWidth = bounds.width()
            rawHeight = bounds.height()
        } else {
            val dm: DisplayMetrics = context.resources.displayMetrics
            rawWidth = dm.widthPixels
            rawHeight = dm.heightPixels
        }

        // Keep capture resolution efficient (max 1080p-ish) to minimize memory & battery
        val maxEdge = 1280f
        val longest = maxOf(rawWidth, rawHeight).coerceAtLeast(1)
        val scale = if (longest > maxEdge) maxEdge / longest else 1f
        val width = (rawWidth * scale).toInt().coerceAtLeast(320)
        val height = (rawHeight * scale).toInt().coerceAtLeast(320)
        return Triple(width, height, densityDpi)
    }
}
