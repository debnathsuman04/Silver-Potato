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
import android.os.Bundle
import android.os.Looper

class OfflineLocationController(
    context: Context,
    private val onLocationUpdate: (Location) -> Unit,
    private val onBearingUpdate: (Float) -> Unit
) {
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private var listeningLocation = false
    private var listeningCompass = false
    private val rotMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var lastBearingSent = -999f

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            onLocationUpdate(location)
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                SensorManager.getOrientation(rotMatrix, orientation)
                val deg = ((Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f)
                if (kotlin.math.abs(deg - lastBearingSent) >= 2f) {
                    lastBearingSent = deg
                    onBearingUpdate(deg)
                }
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    @SuppressLint("MissingPermission")
    fun start(hasLocationPermission: Boolean) {
        if (hasLocationPermission && !listeningLocation && locationManager != null) {
            try {
                // Seed immediately with last known hardware fix if available
                val lastGps = runCatching { locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
                val lastNet = runCatching { locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
                val bestLast = when {
                    lastGps != null && lastNet != null -> if (lastGps.time >= lastNet.time) lastGps else lastNet
                    lastGps != null -> lastGps
                    else -> lastNet
                }
                if (bestLast != null) onLocationUpdate(bestLast)

                if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.GPS_PROVIDER,
                        1000L,
                        0.5f,
                        locationListener,
                        Looper.getMainLooper()
                    )
                }
                if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                    locationManager.requestLocationUpdates(
                        LocationManager.NETWORK_PROVIDER,
                        2500L,
                        2f,
                        locationListener,
                        Looper.getMainLooper()
                    )
                }
                listeningLocation = true
            } catch (_: SecurityException) {
                listeningLocation = false
            } catch (_: Throwable) {
                listeningLocation = false
            }
        }

        if (!listeningCompass && sensorManager != null && rotationSensor != null) {
            sensorManager.registerListener(sensorListener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
            listeningCompass = true
        }
    }

    fun stop() {
        if (listeningLocation && locationManager != null) {
            runCatching { locationManager.removeUpdates(locationListener) }
            listeningLocation = false
        }
        if (listeningCompass && sensorManager != null) {
            runCatching { sensorManager.unregisterListener(sensorListener) }
            listeningCompass = false
        }
    }
}
