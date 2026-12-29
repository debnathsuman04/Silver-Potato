package com.suprastudios.geostamp.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.watermark.StampRenderer
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SmartCompressResult(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val quality: Int,
    val sceneLabel: String = "Standard"
)

/**
 * LiteRT 1.4.1 Neural Scene AI + Native C++17 Perceptual Smart-Size Compressor
 * (Lanczos-3 + 8x8 Local Contrast CLAHE + Bilateral-Gated Edge Clarity & Denoise).
 */
object SmartImageCompressor {

    fun compressWithStamp(
        context: Context,
        sourceUpright: Bitmap,
        meta: StampMetadata,
        targetKb: Int,
        mapBitmap: Bitmap? = null
    ): SmartCompressResult {
        val safeTargetKb = targetKb.coerceIn(50, 20480)
        val totalBudgetBytes = safeTargetKb * 1024
        val exifReserve = min(10_240, totalBudgetBytes / 6)
        val jpegBudget = max(20_480, totalBudgetBytes - exifReserve)

        val aiProfile = if (meta.aiEnhanceEnabled) {
            AiQualityEngine.analyzeScene(context, sourceUpright, safeTargetKb)
        } else {
            AiSceneProfile("Standard", 0.22f, 0.0f, 0.08f, usedLiteRt = false)
        }

        val origW = sourceUpright.width
        val origH = sourceUpright.height
        val origMaxEdge = max(origW, origH)

        val initialMaxEdge = when {
            safeTargetKb >= 1500 -> min(origMaxEdge, 3600)
            safeTargetKb >= 900 -> min(origMaxEdge, 2800)
            safeTargetKb >= 450 -> min(origMaxEdge, 2100)
            safeTargetKb >= 180 -> min(origMaxEdge, 1600)
            safeTargetKb >= 90 -> min(origMaxEdge, 1200)
            else -> min(origMaxEdge, 900)
        }

        val scaleSteps = floatArrayOf(1.0f, 0.84f, 0.70f, 0.56f, 0.44f)
        var bestResult: SmartCompressResult? = null

        for (stepIdx in scaleSteps.indices) {
            val maxEdge = max(480, (initialMaxEdge * scaleSteps[stepIdx]).roundToInt())
            val working = createAiNativeEnhanced(sourceUpright, maxEdge, aiProfile)
            try {
                // Draw crisp vector GPS stamp + real map tile AFTER resizing so text & map stay 100% tack-sharp
                val canvas = Canvas(working)
                StampRenderer.drawStamp(canvas, working.width, working.height, meta, mapBitmap)

                val minQuality = if (stepIdx < scaleSteps.lastIndex) 78 else 54
                val maxQuality = 95

                val atFloor = encodeJpeg(working, minQuality)
                if (atFloor.size <= jpegBudget) {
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
                    return SmartCompressResult(bestBytes, working.width, working.height, bestQ, aiProfile.sceneLabel)
                } else {
                    bestResult = SmartCompressResult(atFloor, working.width, working.height, minQuality, aiProfile.sceneLabel)
                }
            } finally {
                working.recycle()
            }
        }

        return bestResult ?: SmartCompressResult(
            encodeJpeg(sourceUpright, 75),
            sourceUpright.width,
            sourceUpright.height,
            75,
            aiProfile.sceneLabel
        )
    }

    private fun encodeJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        return baos.toByteArray()
    }

    private fun createAiNativeEnhanced(
        src: Bitmap,
        targetMaxEdge: Int,
        profile: AiSceneProfile
    ): Bitmap {
        val origMax = max(src.width, src.height)
        val ratio = if (origMax > targetMaxEdge) targetMaxEdge.toFloat() / origMax.toFloat() else 1.0f
        val dstW = max(1, (src.width * ratio).roundToInt())
        val dstH = max(1, (src.height * ratio).roundToInt())

        val srcArgb = if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
        val dst = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        val ok = VisionBridge.processAiEnhance(
            src = srcArgb,
            dst = dst,
            clarityStrength = profile.clarityStrength,
            claheStrength = profile.claheStrength,
            denoiseStrength = profile.denoiseStrength
        )
        if (srcArgb !== src) srcArgb.recycle()
        if (ok >= 0f) return dst

        dst.recycle()
        val scaled = Bitmap.createScaledBitmap(src, dstW, dstH, true)
        return if (scaled.isMutable && scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            val copy = scaled.copy(Bitmap.Config.ARGB_8888, true)
            scaled.recycle()
            copy
        }
    }
}
