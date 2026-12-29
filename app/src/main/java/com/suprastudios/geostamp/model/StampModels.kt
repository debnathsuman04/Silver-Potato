package com.suprastudios.geostamp.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class CaptureMode { PHOTO, VIDEO }

enum class CoordSourceMode { LIVE, LOCKED, MANUAL }

enum class CoordFormat { DECIMAL, DMS }

enum class StampStyle(val label: String) {
    STANDARD_PILL("Standard GPS Pill"),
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
    val useCustomTime: Boolean = false,
    val customTimestampMs: Long = System.currentTimeMillis(),
    val coordFormat: CoordFormat = CoordFormat.DECIMAL,
    val style: StampStyle = StampStyle.STANDARD_PILL,
    val showAltitudeAccuracy: Boolean = true,
    val showCompass: Boolean = true,
    val showManualBadge: Boolean = false,
    val saveCleanCopy: Boolean = false
) {
    fun effectiveTimestampMs(): Long =
        if (useCustomTime) customTimestampMs else System.currentTimeMillis()

    fun formattedLat(): String = formatCoordinate(latitude, isLat = true, format = coordFormat)
    fun formattedLon(): String = formatCoordinate(longitude, isLat = false, format = coordFormat)

    fun formattedDateTime(): String {
        val tz = TimeZone.getDefault()
        val sdf = SimpleDateFormat("EEE, dd MMM yyyy hh:mm:ss a", Locale.US)
        sdf.timeZone = tz
        val offsetMs = tz.getOffset(effectiveTimestampMs())
        val sign = if (offsetMs >= 0) "+" else "-"
        val totalMin = abs(offsetMs) / 60000
        val hrs = totalMin / 60
        val mins = totalMin % 60
        return "${sdf.format(Date(effectiveTimestampMs()))} GMT$sign${"%02d:%02d".format(Locale.US, hrs, mins)}"
    }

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

    fun compassCardinal(): String? {
        val b = bearingDegrees ?: return null
        val normalized = ((b % 360f) + 360f) % 360f
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val idx = (((normalized + 22.5f) / 45f).toInt()) % 8
        return "${dirs[idx]} ${normalized.toInt()}°"
    }

    companion object {
        fun sanitizePlaceName(raw: String): String {
            return raw.replace(Regex("[\p{Cntrl}]"), " ")
                .replace(Regex("\s+"), " ")
                .trim()
                .take(80)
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
            if (format == CoordFormat.DECIMAL) {
                return String.format(Locale.US, "%.6f° %s", abs(safe), hemi)
            }
            val absVal = abs(safe)
            val deg = absVal.toInt()
            val minFull = (absVal - deg) * 60.0
            val min = minFull.toInt()
            val sec = (minFull - min) * 60.0
            return String.format(Locale.US, "%d°%02d'%04.1f"%s", deg, min, sec, hemi)
        }
    }
}
