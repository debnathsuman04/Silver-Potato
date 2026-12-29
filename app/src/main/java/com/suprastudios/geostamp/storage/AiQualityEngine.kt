package com.suprastudios.geostamp.storage

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

data class AiSceneProfile(
    val sceneLabel: String,
    val clarityStrength: Float,
    val claheStrength: Float,
    val denoiseStrength: Float,
    val usedLiteRt: Boolean
)

/**
 * On-Device LiteRT (TensorFlow Lite 1.4.1) Scene & Perceptual Quality AI Engine.
 * Runs the bundled `geostamp_scene_ai.tflite` neural network on 16 C++-extracted
 * visual features to classify the scene (Document / Low-Light / Outdoor / Standard)
 * and compute optimal Lanczos-3 clarity, local contrast (CLAHE), and bilateral denoise parameters.
 */
object AiQualityEngine {

    private const val MODEL_ASSET = "geostamp_scene_ai.tflite"
    @Volatile
    private var interpreter: Interpreter? = null
    @Volatile
    private var initAttempted = false

    private fun getOrInitInterpreter(context: Context): Interpreter? {
        if (initAttempted) return interpreter
        synchronized(this) {
            if (initAttempted) return interpreter
            initAttempted = true
            interpreter = runCatching {
                val modelBuf = loadModelAsset(context)
                val opts = Interpreter.Options().apply {
                    setNumThreads(2)
                }
                Interpreter(modelBuf, opts)
            }.getOrNull()
        }
        return interpreter
    }

    private fun loadModelAsset(context: Context): MappedByteBuffer {
        context.assets.openFd(MODEL_ASSET).use { afd ->
            FileInputStream(afd.fileDescriptor).use { fis ->
                return fis.channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    afd.startOffset,
                    afd.declaredLength
                )
            }
        }
    }

    fun analyzeScene(context: Context, bitmap: Bitmap, targetKb: Int?): AiSceneProfile {
        val argb = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        val features = try {
            VisionBridge.extractSceneFeatures(argb, (targetKb ?: 2048).toFloat())
        } finally {
            if (argb !== bitmap && !argb.isRecycled) argb.recycle()
        }

        if (features == null || features.size != 16) {
            return AiSceneProfile(
                sceneLabel = "Standard",
                clarityStrength = 0.28f,
                claheStrength = 0.08f,
                denoiseStrength = 0.14f,
                usedLiteRt = false
            )
        }

        val interp = getOrInitInterpreter(context)
        if (interp != null) {
            val output = Array(1) { FloatArray(6) }
            val ok = runCatching {
                synchronized(this) {
                    interp.run(arrayOf(features), output)
                }
            }.isSuccess
            if (ok) {
                val y = output[0]
                return buildProfileFromScores(y, usedLiteRt = true)
            }
        }

        // Deterministic fallback with safe bounds if LiteRT unavailable
        val isLowLight = features[0] < 0.30f && features[2] > 0.35f
        val isDoc = features[5] > 0.35f && features[6] < 0.22f
        val isOutdoor = features[7] > 0.38f && features[6] > 0.30f
        return when {
            isDoc -> AiSceneProfile("Document", 0.44f, 0.04f, 0.10f, usedLiteRt = false)
            isLowLight -> AiSceneProfile("Low-Light", 0.28f, 0.28f, 0.36f, usedLiteRt = false)
            isOutdoor -> AiSceneProfile("Outdoor", 0.34f, 0.14f, 0.16f, usedLiteRt = false)
            else -> AiSceneProfile("Standard", 0.28f, 0.10f, 0.15f, usedLiteRt = false)
        }
    }

    private fun buildProfileFromScores(y: FloatArray, usedLiteRt: Boolean): AiSceneProfile {
        val clarity = y[0].coerceIn(0.16f, 0.52f)
        val clahe = y[1].coerceIn(0.0f, 0.34f)
        val denoise = y[2].coerceIn(0.0f, 0.44f)
        val docScore = y[3]
        val lowScore = y[4]
        val outScore = y[5]

        val label = when {
            docScore > 0.6f && docScore >= lowScore && docScore >= outScore -> "Document"
            lowScore > 0.6f && lowScore >= outScore -> "Low-Light"
            outScore > 0.6f -> "Outdoor"
            else -> "Standard"
        }
        return AiSceneProfile(
            sceneLabel = label,
            clarityStrength = clarity,
            claheStrength = clahe,
            denoiseStrength = denoise,
            usedLiteRt = usedLiteRt
        )
    }
}
