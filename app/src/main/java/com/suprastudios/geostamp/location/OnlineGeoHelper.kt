package com.suprastudios.geostamp.location

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.location.Geocoder
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.LruCache
import com.suprastudios.geostamp.model.MapTileMode
import com.suprastudios.geostamp.model.StampMetadata
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

data class GeocodedPlace(
    val title: String,
    val fullAddress: String
)

/**
 * Optional, privacy-first online satellite/street map tile fetcher & reverse geocoder.
 * - Strictly opt-in via StampMetadata.enableOnlineMaps
 * - Zero API keys, zero tracking, HTTPS-only
 * - Memory LRU + disk tile cache so live camera, video, and gallery import share identical tiles
 */
object OnlineGeoHelper {

    private const val TILE_ZOOM = 16
    private const val TILE_SIZE = 256
    private const val USER_AGENT = "GeoStamp/2.0 (SuPraStudios)"

    private val tileCache = object : LruCache<String, Bitmap>(20) {}

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun cacheKey(lat: Double, lon: Double, mode: MapTileMode): String {
        val rLat = (lat * 4000.0).roundToInt()
        val rLon = (lon * 4000.0).roundToInt()
        return "${mode.name}_${rLat}_${rLon}"
    }

    /**
     * Non-blocking synchronous lookup for live camera & video overlay frames.
     */
    fun getCachedMapTile(lat: Double, lon: Double, mode: MapTileMode): Bitmap? {
        if (mode == MapTileMode.OFFLINE || (lat == 0.0 && lon == 0.0)) return null
        val bmp = tileCache.get(cacheKey(lat, lon, mode))
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    /**
     * Fetches a crisp 256x256 satellite or street map tile centered on exact (lat, lon).
     * Must be called from Dispatchers.IO / background thread.
     */
    fun fetchMapTile(
        context: Context,
        lat: Double,
        lon: Double,
        mode: MapTileMode,
        onlineAllowed: Boolean
    ): Bitmap? {
        if (!onlineAllowed || mode == MapTileMode.OFFLINE) return null
        if (!lat.isFinite() || !lon.isFinite() || (lat == 0.0 && lon == 0.0)) return null

        val key = cacheKey(lat, lon, mode)
        tileCache.get(key)?.let { if (!it.isRecycled) return it }

        val cacheDir = File(context.cacheDir, "geostamp_tiles").apply { mkdirs() }
        val diskFile = File(cacheDir, "$key.jpg")
        if (diskFile.exists() && diskFile.length() > 512) {
            val fromDisk = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
            if (fromDisk != null) {
                tileCache.put(key, fromDisk)
                return fromDisk
            }
        }

        if (!isNetworkAvailable(context)) return null

        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val n = 2.0.pow(TILE_ZOOM)
        val exactX = ((lon + 180.0) / 360.0) * n
        val latRad = Math.toRadians(clampedLat)
        val exactY = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n

        val tileX = floor(exactX).toInt()
        val tileY = floor(exactY).toInt()
        val fracX = ((exactX - tileX) * TILE_SIZE).toInt()
        val fracY = ((exactY - tileY) * TILE_SIZE).toInt()

        // Determine the 2x2 tile grid needed to center (lat, lon) accurately in a 256x256 viewport
        val startX = if (fracX < TILE_SIZE / 2) tileX - 1 else tileX
        val startY = if (fracY < TILE_SIZE / 2) tileY - 1 else tileY

        val stitched = Bitmap.createBitmap(TILE_SIZE * 2, TILE_SIZE * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(stitched)
        var anyLoaded = false

        for (dy in 0..1) {
            for (dx in 0..1) {
                val tx = ((startX + dx) % n.toInt() + n.toInt()) % n.toInt()
                val ty = (startY + dy).coerceIn(0, n.toInt() - 1)
                val tileBmp = downloadSingleTile(mode, TILE_ZOOM, tx, ty)
                if (tileBmp != null) {
                    canvas.drawBitmap(tileBmp, (dx * TILE_SIZE).toFloat(), (dy * TILE_SIZE).toFloat(), null)
                    tileBmp.recycle()
                    anyLoaded = true
                }
            }
        }

        if (!anyLoaded) {
            stitched.recycle()
            return null
        }

        val centerPxX = ((exactX - startX) * TILE_SIZE).roundToInt()
        val centerPxY = ((exactY - startY) * TILE_SIZE).roundToInt()
        val cropLeft = (centerPxX - TILE_SIZE / 2).coerceIn(0, TILE_SIZE)
        val cropTop = (centerPxY - TILE_SIZE / 2).coerceIn(0, TILE_SIZE)

        val cropped = Bitmap.createBitmap(stitched, cropLeft, cropTop, TILE_SIZE, TILE_SIZE)
        stitched.recycle()

        runCatching {
            FileOutputStream(diskFile).use { fos ->
                cropped.compress(Bitmap.CompressFormat.JPEG, 90, fos)
            }
        }
        tileCache.put(key, cropped)
        return cropped
    }

    private fun downloadSingleTile(mode: MapTileMode, z: Int, x: Int, y: Int): Bitmap? {
        val urlStr = when (mode) {
            MapTileMode.SATELLITE ->
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
            MapTileMode.STREET ->
                "https://tile.openstreetmap.org/$z/$x/$y.png"
            MapTileMode.OFFLINE -> return null
        }
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 4500
                setRequestProperty("User-Agent", USER_AGENT)
                doInput = true
            }
            try {
                if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                    conn.inputStream.use { stream -> BitmapFactory.decodeStream(stream) }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /**
     * Reverse-geocodes (lat, lon) into structured Title ("City, State, Country 🇮🇳") + Full Address.
     * Must be called on Dispatchers.IO.
     */
    @Suppress("DEPRECATION")
    fun reverseGeocode(
        context: Context,
        lat: Double,
        lon: Double,
        onlineAllowed: Boolean
    ): GeocodedPlace? {
        if (!onlineAllowed || !isNetworkAvailable(context)) return null
        if (!lat.isFinite() || !lon.isFinite() || (lat == 0.0 && lon == 0.0)) return null

        // 1. Try Android's built-in Geocoder first (fast, zero rate-limit)
        if (Geocoder.isPresent()) {
            val fromAndroid = runCatching {
                val geocoder = Geocoder(context, Locale.ENGLISH)
                val list = geocoder.getFromLocation(lat, lon, 1)
                val addr = list?.firstOrNull() ?: return@runCatching null
                val locality = addr.locality ?: addr.subAdminArea ?: addr.subLocality ?: ""
                val state = addr.adminArea ?: ""
                val country = addr.countryName ?: ""
                val flag = countryCodeToFlagEmoji(addr.countryCode ?: "")
                val titleCore = listOf(locality, state, country)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(", ")
                val title = if (flag.isNotEmpty() && titleCore.isNotEmpty()) "$titleCore $flag" else titleCore
                val line = addr.getAddressLine(0)?.trim() ?: ""
                if (title.isNotEmpty() || line.isNotEmpty()) {
                    GeocodedPlace(
                        title = StampMetadata.sanitizePlaceName(title.ifEmpty { line }),
                        fullAddress = StampMetadata.sanitizeAddress(line)
                    )
                } else {
                    null
                }
            }.getOrNull()
            if (fromAndroid != null) return fromAndroid
        }

        // 2. Fallback to OpenStreetMap Nominatim reverse geocoding
        return runCatching {
            val urlStr = String.format(
                Locale.US,
                "https://nominatim.openstreetmap.org/reverse?format=json&lat=%.6f&lon=%.6f&zoom=18&addressdetails=1",
                lat,
                lon
            )
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 4500
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept-Language", "en")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                val addrObj = json.optJSONObject("address")
                val city = addrObj?.optString("village")?.ifBlank { null }
                    ?: addrObj?.optString("town")?.ifBlank { null }
                    ?: addrObj?.optString("city")?.ifBlank { null }
                    ?: addrObj?.optString("suburb")?.ifBlank { null }
                    ?: addrObj?.optString("county")?.ifBlank { null }
                    ?: ""
                val state = addrObj?.optString("state") ?: ""
                val country = addrObj?.optString("country") ?: ""
                val cc = addrObj?.optString("country_code") ?: ""
                val flag = countryCodeToFlagEmoji(cc)
                val titleCore = listOf(city, state, country)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(", ")
                val title = if (flag.isNotEmpty() && titleCore.isNotEmpty()) "$titleCore $flag" else titleCore
                val displayName = json.optString("display_name", "").trim()
                if (title.isNotEmpty() || displayName.isNotEmpty()) {
                    GeocodedPlace(
                        title = StampMetadata.sanitizePlaceName(title.ifEmpty { displayName }),
                        fullAddress = StampMetadata.sanitizeAddress(displayName)
                    )
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun countryCodeToFlagEmoji(iso2: String): String {
        val code = iso2.trim().uppercase(Locale.US)
        if (code.length != 2 || !code[0].isLetter() || !code[1].isLetter()) return ""
        val first = Character.codePointAt(code, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(code, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}
