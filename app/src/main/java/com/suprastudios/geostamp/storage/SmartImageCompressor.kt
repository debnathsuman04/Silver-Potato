package com.suprastudios.geostamp.storage

import android.graphics.Bitmap
import android.graphics.Canvas
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.watermark.StampRenderer
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SmartCompressResult(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val quality: Int
)

/**
 * Offline Perceptual Smart-Size Compressor (0 KB external model bloat).
 *
 * Instead of crushing JPEG quality into blocky artifacts at 12MP, this engine:
 * 1. Computes an optimal perceptual resolution budget for the target KB.
 * 2. Downscales progressively (halving steps) to avoid aliasing/jaggies.
 * 3. Applies a fast 3x3 noise-gated luminance micro-sharpening pass so fine edges
 *    stay crisp while flat areas (sky/walls) remain smooth and highly compressible.
 * 4. Renders the vector GPS stamp AFTER resizing so text, map pin, and QR code stay
 *    100% pixel-sharp at any file size.
 * 5. Binary-searches JPEG quality (preferring >= 78) while reserving EXIF headroom
 *    so the final file on disk stays cleanly under the user's chosen KB target.
 */
object SmartImageCompressor {

    fun compressWithStamp(
        sourceUpright: Bitmap,
        meta: StampMetadata,
        targetKb: Int
    ): SmartCompressResult {
        val safeTargetKb = targetKb.coerceIn(50, 20480)
        val totalBudgetBytes = safeTargetKb * 1024
        val exifReserve = min(10_240, totalBudgetBytes / 6)
        val jpegBudget = max(20_480, totalBudgetBytes - exifReserve)

        val origW = sourceUpright.width
        val origH = sourceUpright.height
        val origMaxEdge = max(origW, origH)

        val initialMaxEdge = when {
            safeTargetKb >= 1500 -> min(origMaxEdge, 3600)
            safeTargetKb >= 900 -> min(origMaxEdge, 2800)
            safeTargetKb >= 450 -> min(origMaxEdge, 2100)
            safeTargetKb >= 180 -> min(origMaxEdge, 1560)
            safeTargetKb >= 90 -> min(origMaxEdge, 1180)
            else -> min(origMaxEdge, 880)
        }

        val scaleSteps = floatArrayOf(1.0f, 0.84f, 0.70f, 0.56f, 0.44f)
        var bestResult: SmartCompressResult? = null

        for (stepIdx in scaleSteps.indices) {
            val maxEdge = max(480, (initialMaxEdge * scaleSteps[stepIdx]).roundToInt())
            val working = createProgressiveScaledMutable(sourceUpright, maxEdge)
            try {
                // Perceptual edge-preserving micro-clarity boost when downscaled
                if (working.width < origW || working.height < origH) {
                    applyEdgePreservingClarity(working, strength = 0.26f, noiseThreshold = 7)
                }

                // Draw crisp vector GPS stamp at final export resolution
                val canvas = Canvas(working)
                StampRenderer.drawStamp(canvas, working.width, working.height, meta)

                val minQuality = if (stepIdx < scaleSteps.lastIndex) 78 else 54
                val maxQuality = 95

                val atFloor = encodeJpeg(working, minQuality)
                if (atFloor.size <= jpegBudget) {
                    // Binary search upward for the highest visual quality within budget
                    var lo = minQuality
                    var hi = maxQuality
                    var bestBytes = atFloor
                    var bestQ = minQuality
                    while (lo <= hi) {
                        val mid = (lo + hi) / 2
                        val candidate = encodeJpeg(working, mid)
                        if (candidate.size <= jpegBudget) {
                            bestBytes = candidate
                            bestQ = mid
                            lo = mid + 1
                        } else {
                            hi = mid - 1
                        }
                    }
                    return SmartCompressResult(bestBytes, working.width, working.height, bestQ)
                } else {
                    bestResult = SmartCompressResult(atFloor, working.width, working.height, minQuality)
                }
            } finally {
                working.recycle()
            }
        }

        return bestResult ?: SmartCompressResult(
            encodeJpeg(sourceUpright, 75),
            sourceUpright.width,
            sourceUpright.height,
            75
        )
    }

    private fun encodeJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        return baos.toByteArray()
    }

    private fun createProgressiveScaledMutable(src: Bitmap, targetMaxEdge: Int): Bitmap {
        val origMax = max(src.width, src.height)
        if (origMax <= targetMaxEdge) {
            return src.copy(Bitmap.Config.ARGB_8888, true)
        }
        val ratio = targetMaxEdge.toFloat() / origMax.toFloat()
        val finalW = max(1, (src.width * ratio).roundToInt())
        val finalH = max(1, (src.height * ratio).roundToInt())

        var current: Bitmap = src
        var ownsCurrent = false
        while (current.width > finalW * 2 && current.height > finalH * 2) {
            val next = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
            if (ownsCurrent) current.recycle()
            current = next
            ownsCurrent = true
        }
        val scaled = Bitmap.createScaledBitmap(current, finalW, finalH, true)
        if (ownsCurrent) current.recycle()
        return if (scaled.isMutable && scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            val copy = scaled.copy(Bitmap.Config.ARGB_8888, true)
            scaled.recycle()
            copy
        }
    }

    /**
     * Fast 3x3 noise-gated luminance unsharp mask:
     * Boosts real structural edges without amplifying flat-area sensor noise.
     */
    private fun applyEdgePreservingClarity(bitmap: Bitmap, strength: Float, noiseThreshold: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16 || w * h > 6_500_000) return

        val src = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()

        for (y in 1 until h - 1) {
            val row = y * w
            val prevRow = row - w
            val nextRow = row + w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val luma = (r * 77 + g * 150 + b * 29) shr 8

                val lTop = lumaOf(src[prevRow + x])
                val lBot = lumaOf(src[nextRow + x])
                val lLeft = lumaOf(src[row + x - 1])
                val lRight = lumaOf(src[row + x + 1])
                val blur = (luma * 4 + lTop + lBot + lLeft + lRight) shr 3
                val diff = luma - blur

                if (abs(diff) >= noiseThreshold) {
                    val delta = (diff * strength).roundToInt().coerceIn(-24, 24)
                    val nr = (r + delta).coerceIn(0, 255)
                    val ng = (g + delta).coerceIn(0, 255)
                    val nb = (b + delta).coerceIn(0, 255)
                    dst[idx] = (c and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
        bitmap.setPixels(dst, 0, w, 0, 0, w, h)
    }

    private fun lumaOf(px: Int): Int {
        val r = (px shr 16) and 0xFF
        val g = (px shr 8) and 0xFF
        val b = px and 0xFF
        return (r * 77 + g * 150 + b * 29) shr 8
    }
}
