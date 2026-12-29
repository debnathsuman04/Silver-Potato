package com.suprastudios.geostamp.storage

import android.graphics.Bitmap

object VisionBridge {
    private val loaded: Boolean = try {
        System.loadLibrary("geostamp_vision")
        true
    } catch (_: Throwable) {
        false
    }

    private external fun nativeExtractSceneFeatures(srcBitmap: Bitmap, targetKbHint: Float): FloatArray?

    private external fun nativeProcessAiEnhance(
        srcBitmap: Bitmap,
        dstBitmap: Bitmap,
        clarityStrength: Float,
        claheStrength: Float,
        denoiseStrength: Float
    ): Float

    fun extractSceneFeatures(src: Bitmap, targetKbHint: Float): FloatArray? {
        if (!loaded) return null
        return try {
            nativeExtractSceneFeatures(src, targetKbHint)
        } catch (_: Throwable) {
            null
        }
    }

    fun processAiEnhance(
        src: Bitmap,
        dst: Bitmap,
        clarityStrength: Float,
        claheStrength: Float,
        denoiseStrength: Float
    ): Float {
        if (!loaded) return -1f
        return try {
            nativeProcessAiEnhance(src, dst, clarityStrength, claheStrength, denoiseStrength)
        } catch (_: Throwable) {
            -1f
        }
    }
}
