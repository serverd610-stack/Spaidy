package com.example.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Safety & OCR summary produced before sending any image to a cloud vision model.
 */
data class ScreenAnalysisPrep(
    val bitmap: Bitmap,
    val ocrText: String,
    val isLikelyProtectedOrBlank: Boolean,
    val hasSensitiveCredentialHint: Boolean,
    val sensitiveReason: String? = null,
)

/**
 * Pure image processing, safety filtering, local on-device ML Kit OCR,
 * and screen-intent classification helper.
 *
 * Guarantees:
 * - Never writes captured screenshots to disk
 * - Detects blank / FLAG_SECURE protected frames honestly
 * - Checks for obvious password / OTP / card / payment fields before cloud upload
 * - Uses local ML Kit OCR to reduce unnecessary cloud vision calls
 */
object ScreenImageProcessor {
    private const val TAG = "ScreenImageProcessor"
    const val MAX_DIMENSION_PX = 1280

    private val SCREEN_INTENT_PHRASES = listOf(
        "on my screen",
        "what's on my screen",
        "what is on my screen",
        "read my screen",
        "read the screen",
        "see my screen",
        "look at my screen",
        "explain this screen",
        "explain this error",
        "what error",
        "fix this error",
        "what does this button",
        "what button",
        "this screen",
        "this error",
        "screen par kya",
        "स्क्रीन पर",
        "यह एरर",
        "સ્ક્રીન પર",
        "આ એરર",
    )

    private val TEXT_ONLY_READ_PHRASES = listOf(
        "read the text",
        "read text on",
        "what text is on",
        "just read my screen",
        "only read the text",
        "copy text from",
    )

    private val SENSITIVE_FIELD_PATTERNS = listOf(
        Regex("\\b(?:enter|type|confirm|current|new)\\s+password\\b", RegexOption.IGNORE_CASE) to "Password entry screen detected",
        Regex("\\bone[-\\s]?time\\s+(?:password|passcode|code)\\b", RegexOption.IGNORE_CASE) to "One-time passcode (OTP) screen detected",
        Regex("\\bcvv\\b|\\bcard\\s+number\\b|\\bexpiry\\s+date\\b|\\bdebit\\s+card\\b|\\bcredit\\s+card\\b", RegexOption.IGNORE_CASE) to "Payment or card entry screen detected",
        Regex("\\bupi\\s+pin\\b|\\benter\\s+pin\\b|\\bnet\\s*banking\\b", RegexOption.IGNORE_CASE) to "Banking or PIN screen detected",
    )

    fun downscale(bitmap: Bitmap, maxDimensionPx: Int = MAX_DIMENSION_PX): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val longest = max(width, height)
        if (longest <= maxDimensionPx || width <= 0 || height <= 0) {
            return bitmap
        }
        val scale = maxDimensionPx.toFloat() / longest.toFloat()
        val targetW = (width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    /**
     * Loads a user-selected screenshot from Android Photo Picker (`PickVisualMedia`)
     * without requiring broad storage permissions.
     */
    fun decodeScaledBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimensionPx: Int = MAX_DIMENSION_PX,
    ): Bitmap? {
        return try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while ((longest / sampleSize) > maxDimensionPx * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val scaled = downscale(decoded, maxDimensionPx)
            if (scaled !== decoded) {
                decoded.recycle()
            }
            scaled
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode screenshot URI", e)
            null
        }
    }

    /**
     * Samples a grid of pixels to detect nearly blank or `FLAG_SECURE`-protected black frames.
     */
    fun isLikelyBlankOrProtected(bitmap: Bitmap): Boolean {
        if (bitmap.width <= 0 || bitmap.height <= 0) return true
        val cols = 12
        val rows = 12
        var sumLum = 0.0
        var sumLumSq = 0.0
        var count = 0

        for (r in 0 until rows) {
            val y = ((r + 0.5f) / rows * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
            for (c in 0 until cols) {
                val x = ((c + 0.5f) / cols * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                val pixel = bitmap.getPixel(x, y)
                val red = (pixel shr 16) and 0xFF
                val green = (pixel shr 8) and 0xFF
                val blue = pixel and 0xFF
                val lum = 0.299 * red + 0.587 * green + 0.114 * blue
                sumLum += lum
                sumLumSq += lum * lum
                count++
            }
        }
        if (count == 0) return true
        val mean = sumLum / count
        val variance = (sumLumSq / count) - (mean * mean)
        // Completely dark (`FLAG_SECURE`) or completely flat solid frame
        return mean < 6.0 || variance < 2.5
    }

    fun detectSensitiveCredentialText(ocrText: String): String? {
        if (ocrText.isBlank()) return null
        return SENSITIVE_FIELD_PATTERNS.firstOrNull { (regex, _) ->
            regex.containsMatchIn(ocrText)
        }?.second
    }

    fun classifyScreenIntent(query: String): Boolean {
        val lower = query.trim().lowercase()
        if (lower.isEmpty()) return false
        return SCREEN_INTENT_PHRASES.any { phrase -> lower.contains(phrase) }
    }

    fun isSimpleTextReadQuery(query: String): Boolean {
        val lower = query.trim().lowercase()
        return TEXT_ONLY_READ_PHRASES.any { phrase -> lower.contains(phrase) }
    }

    suspend fun extractLocalOcrText(bitmap: Bitmap): String =
        suspendCancellableCoroutine { continuation ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val inputImage = try {
                InputImage.fromBitmap(bitmap, 0)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to build InputImage for ML Kit OCR", e)
                recognizer.close()
                continuation.resume("")
                return@suspendCancellableCoroutine
            }

            recognizer.process(inputImage)
                .addOnSuccessListener { result ->
                    recognizer.close()
                    if (continuation.isActive) {
                        continuation.resume(result.text.trim())
                    }
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "Local ML Kit OCR returned error", e)
                    recognizer.close()
                    if (continuation.isActive) {
                        continuation.resume("")
                    }
                }

            continuation.invokeOnCancellation {
                runCatching { recognizer.close() }
            }
        }

    suspend fun prepareForAnalysis(rawBitmap: Bitmap): ScreenAnalysisPrep {
        val scaled = downscale(rawBitmap)
        val blankOrProtected = isLikelyBlankOrProtected(scaled)
        val ocrText = if (blankOrProtected) "" else extractLocalOcrText(scaled)
        val sensitiveReason = detectSensitiveCredentialText(ocrText)
        return ScreenAnalysisPrep(
            bitmap = scaled,
            ocrText = ocrText,
            isLikelyProtectedOrBlank = blankOrProtected,
            hasSensitiveCredentialHint = sensitiveReason != null,
            sensitiveReason = sensitiveReason,
        )
    }
}
