package com.suprastudios.geostamp.location

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.view.Surface
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

class OfflineLocationController(
    private val context: Context,
    private val onLocationUpdate: (Location) -> Unit,
    private val onBearingUpdate: (Float) -> Unit,
    private val onRollUpdate: (Float) -> Unit,
    private val onProviderStateChange: (Boolean) -> Unit = {}
) {
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gravitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var smoothedRoll = 0f

    private var listeningLocation = false
    private var listeningCompass = false
    private var currentSignal: CancellationSignal? = null
    private val rotMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var lastBearingSent = -999f
    private var lastRollSent = -999f
    @Volatile
    var displayRotation: Int = Surface.ROTATION_0

    fun isLocationEnabled(): Boolean {
        val lm = locationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            runCatching {
                lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onLocationUpdate(location)
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) {
            onProviderStateChange(isLocationEnabled())
        }
        override fun onProviderDisabled(provider: String) {
            onProviderStateChange(isLocationEnabled())
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                val (axisX, axisY) = when (displayRotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remappedMatrix)
                SensorManager.getOrientation(remappedMatrix, orientation)

                val deg = ((Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f)
                if (abs(deg - lastBearingSent) >= 2f) {
                    lastBearingSent = deg
                    onBearingUpdate(deg)
                }
            } else if (event.sensor.type == Sensor.TYPE_GRAVITY || event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                val gx = event.values[0]
                val gy = event.values[1]
                val gz = event.values[2]
                // Only compute camera horizon roll when phone is held upright (not lying flat face-up/down)
                val inPlane = sqrt((gx * gx + gy * gy).toDouble()).toFloat()
                if (inPlane > 2.5f && abs(gz) < 9.2f) {
                    val rawRoll = when (displayRotation) {
                        Surface.ROTATION_90 -> Math.toDegrees(atan2((-gy).toDouble(), gx.toDouble())).toFloat()
                        Surface.ROTATION_270 -> Math.toDegrees(atan2(gy.toDouble(), (-gx).toDouble())).toFloat()
                        Surface.ROTATION_180 -> Math.toDegrees(atan2((-gx).toDouble(), (-gy).toDouble())).toFloat()
                        else -> Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                    }.coerceIn(-45f, 45f)
                    smoothedRoll = smoothedRoll * 0.72f + rawRoll * 0.28f
                    if (abs(smoothedRoll - lastRollSent) >= 0.3f) {
                        lastRollSent = smoothedRoll
                        onRollUpdate(smoothedRoll)
                    }
                }
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    @SuppressLint("MissingPermission")
    fun requestImmediateFix(hasLocationPermission: Boolean) {
        val lm = locationManager ?: return
        onProviderStateChange(isLocationEnabled())
        if (!hasLocationPermission) return

        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        val bestLast = candidateProviders
            .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }
        if (bestLast != null) onLocationUpdate(bestLast)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { currentSignal?.cancel() }
            val fastProvider = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                lm.allProviders.contains(LocationManager.FUSED_PROVIDER)
            ) {
                LocationManager.FUSED_PROVIDER
            } else if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                LocationManager.NETWORK_PROVIDER
            } else {
                LocationManager.GPS_PROVIDER
            }
            val sig = CancellationSignal()
            currentSignal = sig
            runCatching {
                lm.getCurrentLocation(fastProvider, sig, ContextCompat.getMainExecutor(context)) { loc ->
                    if (loc != null) onLocationUpdate(loc)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(hasLocationPermission: Boolean) {
        val lm = locationManager
        onProviderStateChange(isLocationEnabled())
        if (hasLocationPermission && !listeningLocation && lm != null) {
            try {
                requestImmediateFix(true)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    lm.allProviders.contains(LocationManager.FUSED_PROVIDER)
                ) {
                    runCatching {
                        lm.requestLocationUpdates(
                            LocationManager.FUSED_PROVIDER,
                            1000L,
                            0.5f,
                            locationListener,
                            Looper.getMainLooper()
                        )
                    }
                }
                if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    runCatching {
                        lm.requestLocationUpdates(
                            LocationManager.GPS_PROVIDER,
                            1000L,
                            0.5f,
                            locationListener,
                            Looper.getMainLooper()
                        )
                    }
                }
                if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    runCatching {
                        lm.requestLocationUpdates(
                            LocationManager.NETWORK_PROVIDER,
                            1500L,
                            1f,
                            locationListener,
                            Looper.getMainLooper()
                        )
                    }
                }
                listeningLocation = true
            } catch (_: SecurityException) {
                listeningLocation = false
            } catch (_: Throwable) {
                listeningLocation = false
            }
        }

        val sm = sensorManager
        if (!listeningCompass && sm != null) {
            rotationSensor?.let { sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI) }
            gravitySensor?.let { sm.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI) }
            listeningCompass = true
        }
    }

    fun stop() {
        runCatching { currentSignal?.cancel() }
        currentSignal = null
        val lm = locationManager
        if (listeningLocation && lm != null) {
            runCatching { lm.removeUpdates(locationListener) }
            listeningLocation = false
        }
        val sm = sensorManager
        if (listeningCompass && sm != null) {
            runCatching { sm.unregisterListener(sensorListener) }
            listeningCompass = false
        }
    }
}
