package com.suprastudios.geostamp.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class CaptureMode { PHOTO, VIDEO }

enum class CoordSourceMode { LIVE, LOCKED, MANUAL }

enum class CoordFormat { DECIMAL, DMS, UTM }

enum class MapTileMode(val label: String) {
    SATELLITE("Satellite"),
    STREET("Street"),
    OFFLINE("Offline")
}

enum class StampStyle(val label: String) {
    STANDARD_PILL("GPS Map Card"),
    EDITORIAL_STRIP("Editorial Strip"),
    COMPACT_CORNER("Compact Corner")
}

data class LensOption(
    val id: String,
    val label: String,
    val isFront: Boolean,
    val zoomRatio: Float = 1.0f,
    val physicalCameraId: String? = null
)

data class StampMetadata(
    val sourceMode: CoordSourceMode = CoordSourceMode.LIVE,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val hasFix: Boolean = false,
    val altitudeMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val bearingDegrees: Float? = null,
    val placeName: String = "",
    val fullAddress: String = "",
    val userEditedPlace: Boolean = false,
    val projectNote: String = "",
    val useCustomTime: Boolean = false,
    val customTimestampMs: Long = System.currentTimeMillis(),
    val coordFormat: CoordFormat = CoordFormat.DECIMAL,
    val style: StampStyle = StampStyle.STANDARD_PILL,
    val mapTileMode: MapTileMode = MapTileMode.SATELLITE,
    val enableOnlineMaps: Boolean = true,
    val aiEnhanceEnabled: Boolean = true,
    val showAltitudeAccuracy: Boolean = true,
    val showCompass: Boolean = true,
    val showQrCode: Boolean = false,
    val showManualBadge: Boolean = false,
    val saveCleanCopy: Boolean = false,
    val losslessPng: Boolean = false,
    val showGrid: Boolean = false,
    val showHorizonLevel: Boolean = true,
    val antibanding50Hz: Boolean = true,
    val targetSizeKb: Int? = null
) {
    fun targetSizeLabel(): String {
        val kb = targetSizeKb ?: return "Full Res"
        return if (kb >= 1024 && kb % 1024 == 0) "≤${kb / 1024} MB" else "≤$kb KB"
    }

    fun effectiveTimestampMs(): Long =
        if (useCustomTime) customTimestampMs else System.currentTimeMillis()

    fun formattedLat(): String = formatCoordinate(latitude, isLat = true, format = coordFormat)
    fun formattedLon(): String = formatCoordinate(longitude, isLat = false, format = coordFormat)

    fun formattedCoordLine(): String {
        return when (coordFormat) {
            CoordFormat.UTM -> formatUtm(latitude, longitude)
            CoordFormat.DECIMAL -> String.format(Locale.US, "Lat %.6f° Long %.6f°", latitude, longitude)
            CoordFormat.DMS -> "Lat ${formattedLat()} Long ${formattedLon()}"
        }
    }

    fun geoUri(): String {
        val lat = if (latitude.isFinite()) latitude else 0.0
        val lon = if (longitude.isFinite()) longitude else 0.0
        return String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f", lat, lon, lat, lon)
    }

    fun formattedDateTime(): String {
        val tz = TimeZone.getDefault()
        val sdf = SimpleDateFormat("EEEE, dd/MM/yyyy hh:mm a", Locale.US)
        sdf.timeZone = tz
        val offsetMs = tz.getOffset(effectiveTimestampMs())
        val sign = if (offsetMs >= 0) "+" else "-"
        val totalMin = abs(offsetMs) / 60000
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return "${sdf.format(Date(effectiveTimestampMs()))} GMT $sign${"%02d:%02d".format(Locale.US, hrs, mins)}"
    }

    fun plusCode(): String = encodePlusCode(latitude, longitude)

    fun formattedExifDateTime(): String {
        val sdf = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
        sdf.timeZone = TimeZone.getDefault()
        return sdf.format(Date(effectiveTimestampMs()))
    }

    fun formattedExifOffset(): String {
        val offsetMs = TimeZone.getDefault().getOffset(effectiveTimestampMs())
        val sign = if (offsetMs >= 0) "+" else "-"
        val totalMin = abs(offsetMs) / 60000
        return "$sign${"%02d:%02d".format(Locale.US, totalMin / 60, totalMin % 60)}"
    }

    fun displayPlace(): String =
        placeName.trim().ifEmpty {
            if (hasFix || sourceMode == CoordSourceMode.MANUAL) "Custom Location" else "Acquiring GPS Signal..."
        }

    fun displayAddressText(): String {
        val addr = fullAddress.trim()
        val plus = plusCode()
        if (addr.isNotEmpty()) {
            val hasLeadingPlusCode = PLUS_CODE_PREFIX_REGEX.containsMatchIn(addr)
            return if (plus.isNotEmpty() && !hasLeadingPlusCode && !addr.startsWith(plus, ignoreCase = true)) {
                "$plus $addr"
            } else {
                addr
            }
        }
        return buildList {
            if (plus.isNotEmpty()) add("Plus Code $plus")
            if (showAltitudeAccuracy) {
                altitudeMeters?.let { add("Alt ${"%.1f".format(Locale.US, it)}m") }
                accuracyMeters?.let { add("±${it.toInt()}m") }
            }
            if (showCompass) {
                compassCardinal()?.let { add(it) }
            }
        }.joinToString(" · ")
    }

    fun compassCardinal(): String? {
        val b = bearingDegrees ?: return null
        val normalized = ((b % 360f) + 360f) % 360f
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val idx = (((normalized + 22.5f) / 45f).toInt()) % 8
        return "${dirs[idx]} ${normalized.toInt()}°"
    }

    companion object {
        private val PLUS_CODE_PREFIX_REGEX = Regex("^[23456789CFGHJMPQRVWX]{4,8}\\+[23456789CFGHJMPQRVWX]{2,3}\\b", RegexOption.IGNORE_CASE)

        fun sanitizePlaceName(raw: String): String {
            return raw.replace(Regex("[\\p{Cntrl}]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(80)
        }

        fun sanitizeAddress(raw: String): String {
            return raw.replace(Regex("[\\p{Cntrl}]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(180)
        }

        fun parseSafeDouble(raw: String, min: Double, max: Double): Double? {
            val v = raw.trim().replace(',', '.').toDoubleOrNull() ?: return null
            if (!v.isFinite() || v < min || v > max) return null
            return v
        }

        fun formatCoordinate(value: Double, isLat: Boolean, format: CoordFormat): String {
            val safe = if (value.isFinite()) value else 0.0
            val hemi = if (isLat) {
                if (safe >= 0.0) "N" else "S"
            } else {
                if (safe >= 0.0) "E" else "W"
            }
            if (format == CoordFormat.DECIMAL || format == CoordFormat.UTM) {
                return String.format(Locale.US, "%.6f° %s", abs(safe), hemi)
            }
            val absVal = abs(safe)
            val deg = absVal.toInt()
            val minFull = (absVal - deg) * 60.0
            val min = minFull.toInt()
            val sec = (minFull - min) * 60.0
            return String.format(Locale.US, "%d°%02d'%04.1f\"%s", deg, min, sec, hemi)
        }

        fun encodePlusCode(latIn: Double, lonIn: Double): String {
            if (!latIn.isFinite() || !lonIn.isFinite() || (latIn == 0.0 && lonIn == 0.0)) return ""
            val alphabet = "23456789CFGHJMPQRVWX"
            var lat = (latIn.coerceIn(-90.0, 89.999999) + 90.0)
            var lon = ((lonIn + 180.0) % 360.0 + 360.0) % 360.0
            val sb = StringBuilder(11)
            val resolutions = doubleArrayOf(20.0, 1.0, 0.05, 0.0025, 0.000125)
            for (i in resolutions.indices) {
                val res = resolutions[i]
                val latDigit = floor(lat / res).toInt().coerceIn(0, 19)
                val lonDigit = floor(lon / res).toInt().coerceIn(0, 19)
                lat -= latDigit * res
                lon -= lonDigit * res
                sb.append(alphabet[latDigit])
                sb.append(alphabet[lonDigit])
                if (i == 3) sb.append('+')
            }
            return sb.toString()
        }

        fun formatUtm(latIn: Double, lonIn: Double): String {
            val lat = latIn.coerceIn(-80.0, 84.0)
            val lon = lonIn.coerceIn(-180.0, 180.0)
            val zone = (floor((lon + 180.0) / 6.0).toInt() + 1).coerceIn(1, 60)
            val bands = "CDEFGHJKLMNPQRSTUVWX"
            val bandIdx = floor((lat + 80.0) / 8.0).toInt().coerceIn(0, bands.length - 1)
            val band = bands[bandIdx]

            val a = 6378137.0
            val e2 = 0.00669438
            val ePrime2 = e2 / (1.0 - e2)
            val k0 = 0.9996

            val latRad = Math.toRadians(lat)
            val lonRad = Math.toRadians(lon)
            val lonOriginRad = Math.toRadians(((zone - 1) * 6 - 180 + 3).toDouble())

            val sinLat = sin(latRad)
            val cosLat = cos(latRad)
            val tanLat = tan(latRad)
            val n = a / sqrt(1.0 - e2 * sinLat * sinLat)
            val t = tanLat * tanLat
            val c = ePrime2 * cosLat * cosLat
            val aVal = cosLat * (lonRad - lonOriginRad)

            val m = a * (
                (1.0 - e2 / 4.0 - 3.0 * e2 * e2 / 64.0) * latRad -
                    (3.0 * e2 / 8.0 + 3.0 * e2 * e2 / 32.0) * sin(2.0 * latRad) +
                    (15.0 * e2 * e2 / 256.0) * sin(4.0 * latRad)
                )

            val easting = k0 * n * (
                aVal + (1.0 - t + c) * aVal * aVal * aVal / 6.0 +
                    (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * ePrime2) * aVal * aVal * aVal * aVal * aVal / 120.0
                ) + 500000.0

            var northing = k0 * (
                m + n * tanLat * (
                    aVal * aVal / 2.0 +
                        (5.0 - t + 9.0 * c + 4.0 * c * c) * aVal * aVal * aVal * aVal / 24.0
                    )
                )
            if (lat < 0.0) northing += 10000000.0

            return String.format(Locale.US, "UTM %d%c  E %.0f  N %.0f", zone, band, easting, northing)
        }
    }
}
