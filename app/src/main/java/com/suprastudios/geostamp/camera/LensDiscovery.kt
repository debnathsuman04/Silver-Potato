package com.suprastudios.geostamp.camera

import android.hardware.camera2.CameraCharacteristics
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import com.suprastudios.geostamp.model.LensOption
import kotlin.math.abs

object LensDiscovery {

    @OptIn(ExperimentalCamera2Interop::class)
    fun discoverLenses(provider: ProcessCameraProvider): List<LensOption> {
        val result = mutableListOf<LensOption>()
        val infos = provider.availableCameraInfos

        // 1. Primary rear camera logical zoom stops (safest across Realme/ColorOS, Samsung, Xiaomi, Pixel)
        val defaultBackInfo = infos.firstOrNull { info ->
            runCatching {
                val c2 = Camera2CameraInfo.from(info)
                c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }.getOrDefault(false)
        }

        if (defaultBackInfo != null) {
            val zoomState = defaultBackInfo.zoomState.value
            val minZ = zoomState?.minZoomRatio ?: 1.0f
            val maxZ = zoomState?.maxZoomRatio ?: 1.0f

            if (minZ <= 0.75f) {
                val uwLabel = if (minZ <= 0.55f) "0.5×" else "0.6×"
                result.add(LensOption(id = "back_uw", label = uwLabel, isFront = false, zoomRatio = minZ))
            }
            result.add(LensOption(id = "back_1x", label = "1×", isFront = false, zoomRatio = 1.0f))
            if (maxZ >= 2.0f) {
                result.add(LensOption(id = "back_2x", label = "2×", isFront = false, zoomRatio = 2.0f))
            }
            if (maxZ >= 3.0f) {
                val teleStop = if (maxZ >= 5.0f) 3.0f else minOf(3.0f, maxZ)
                result.add(LensOption(id = "back_3x", label = "${teleStop.toInt()}×", isFront = false, zoomRatio = teleStop))
            }
            if (maxZ >= 5.0f) {
                result.add(LensOption(id = "back_5x", label = "5×", isFront = false, zoomRatio = 5.0f))
            }
        } else {
            result.add(LensOption(id = "back_1x", label = "1×", isFront = false, zoomRatio = 1.0f))
        }

        // 2. Append distinct backward-compatible standalone rear lenses (e.g., dedicated Macro / aux Tele)
        val seenFocalBuckets = mutableSetOf<Int>()
        val defaultBackId = defaultBackInfo?.let { runCatching { Camera2CameraInfo.from(it).cameraId }.getOrNull() }
        defaultBackInfo?.let { info ->
            val fl = runCatching {
                Camera2CameraInfo.from(info).getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            }.getOrNull()
            if (fl != null) seenFocalBuckets.add((fl * 10f).toInt())
        }

        var auxIndex = 1
        for (info in infos) {
            val c2 = runCatching { Camera2CameraInfo.from(info) }.getOrNull() ?: continue
            val camId = c2.cameraId
            if (camId == defaultBackId) continue
            val facing = c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING) ?: continue
            if (facing != CameraCharacteristics.LENS_FACING_BACK) continue

            val caps = c2.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: continue
            if (!caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE)) continue

            val focal = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
            val minFocusDist = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            val bucket = ((focal ?: 0f) * 10f).toInt()
            if (bucket > 0 && seenFocalBuckets.any { abs(it - bucket) <= 3 }) continue
            if (bucket > 0) seenFocalBuckets.add(bucket)

            val label = when {
                minFocusDist >= 10f -> "Macro"
                focal != null && focal < 2.8f -> "UW"
                focal != null && focal > 6.5f -> "Tele"
                else -> "Aux$auxIndex"
            }
            auxIndex++
            result.add(
                LensOption(
                    id = "phys_$camId",
                    label = label,
                    isFront = false,
                    zoomRatio = 1.0f,
                    physicalCameraId = camId
                )
            )
        }

        return result
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun buildSelector(option: LensOption): CameraSelector {
        if (option.isFront) return CameraSelector.DEFAULT_FRONT_CAMERA
        val physId = option.physicalCameraId ?: return CameraSelector.DEFAULT_BACK_CAMERA
        return CameraSelector.Builder()
            .addCameraFilter { cameraInfos ->
                val matched = cameraInfos.filter { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId == physId }.getOrDefault(false)
                }
                matched.ifEmpty {
                    cameraInfos.filter { info ->
                        runCatching {
                            Camera2CameraInfo.from(info)
                                .getCameraCharacteristic(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                        }.getOrDefault(false)
                    }
                }
            }
            .build()
    }

    fun hasFrontCamera(provider: ProcessCameraProvider): Boolean {
        return runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
    }
}
