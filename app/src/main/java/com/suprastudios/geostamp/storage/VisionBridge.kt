package com.suprastudios.geostamp.storage

import android.graphics.Bitmap

object VisionBridge {
    private val loaded: Boolean = try {
        System.loadLibrary("geostamp_vision")
        true
    } catch (_: Throwable) {
        false
    }

    private external fun nativeProcessLanczosEnhance(srcBitmap: Bitmap, dstBitmap: Bitmap): Float

    /**
     * Runs compiled C++17 Lanczos-3 resampling + Sobel complexity analysis +
     * adaptive edge-preserving clarity & flat-area micro-denoise.
     * Returns complexity score [0..1] or -1f if native call unavailable.
     */
    fun processLanczosEnhance(src: Bitmap, dst: Bitmap): Float {
        if (!loaded) return -1f
        return try {
            nativeProcessLanczosEnhance(src, dst)
        } catch (_: Throwable) {
            -1f
        }
    }
}
