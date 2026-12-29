package com.suprastudios.geostamp.model

import android.content.Context

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("geostamp_prefs", Context.MODE_PRIVATE)

    fun loadInitialMetadata(): StampMetadata {
        val styleName = prefs.getString("stamp_style", StampStyle.STANDARD_PILL.name)
        val style = StampStyle.entries.firstOrNull { it.name == styleName } ?: StampStyle.STANDARD_PILL
        val fmtName = prefs.getString("coord_format", CoordFormat.DECIMAL.name)
        val fmt = CoordFormat.entries.firstOrNull { it.name == fmtName } ?: CoordFormat.DECIMAL
        val mapName = prefs.getString("map_tile_mode", MapTileMode.SATELLITE.name)
        val mapMode = MapTileMode.entries.firstOrNull { it.name == mapName } ?: MapTileMode.SATELLITE
        val savedPlace = prefs.getString("last_place", "") ?: ""
        val savedAddr = prefs.getString("last_address", "") ?: ""
        val savedNote = prefs.getString("project_note", "") ?: ""
        val hasCachedFix = prefs.getBoolean("has_cached_fix", false)
        val cachedLat = java.lang.Double.longBitsToDouble(prefs.getLong("cached_lat", 0L))
        val cachedLon = java.lang.Double.longBitsToDouble(prefs.getLong("cached_lon", 0L))
        return StampMetadata(
            latitude = if (hasCachedFix) cachedLat else 0.0,
            longitude = if (hasCachedFix) cachedLon else 0.0,
            hasFix = hasCachedFix,
            placeName = savedPlace,
            fullAddress = savedAddr,
            projectNote = savedNote,
            coordFormat = fmt,
            style = style,
            mapTileMode = mapMode,
            enableOnlineMaps = prefs.getBoolean("enable_online_maps", true),
            aiEnhanceEnabled = prefs.getBoolean("ai_enhance_enabled", true),
            showAltitudeAccuracy = prefs.getBoolean("show_alt_acc", true),
            showCompass = prefs.getBoolean("show_compass", true),
            showQrCode = prefs.getBoolean("show_qr", false),
            showManualBadge = prefs.getBoolean("show_manual_badge", false),
            saveCleanCopy = prefs.getBoolean("save_clean_copy", false),
            losslessPng = prefs.getBoolean("lossless_png", false),
            showGrid = prefs.getBoolean("show_grid", false),
            showHorizonLevel = prefs.getBoolean("show_horizon", true),
            antibanding50Hz = prefs.getBoolean("antibanding_50hz", true),
            targetSizeKb = prefs.getInt("target_size_kb", 0).takeIf { it >= 50 }
        )
    }

    fun savePreferences(meta: StampMetadata) {
        prefs.edit()
            .putString("stamp_style", meta.style.name)
            .putString("coord_format", meta.coordFormat.name)
            .putString("map_tile_mode", meta.mapTileMode.name)
            .putBoolean("enable_online_maps", meta.enableOnlineMaps)
            .putBoolean("ai_enhance_enabled", meta.aiEnhanceEnabled)
            .putString("last_place", meta.placeName)
            .putString("last_address", meta.fullAddress)
            .putString("project_note", meta.projectNote)
            .putBoolean("show_alt_acc", meta.showAltitudeAccuracy)
            .putBoolean("show_compass", meta.showCompass)
            .putBoolean("show_qr", meta.showQrCode)
            .putBoolean("show_manual_badge", meta.showManualBadge)
            .putBoolean("save_clean_copy", meta.saveCleanCopy)
            .putBoolean("lossless_png", meta.losslessPng)
            .putBoolean("show_grid", meta.showGrid)
            .putBoolean("show_horizon", meta.showHorizonLevel)
            .putBoolean("antibanding_50hz", meta.antibanding50Hz)
            .putInt("target_size_kb", meta.targetSizeKb ?: 0)
            .apply()
    }

    fun saveLastFix(lat: Double, lon: Double) {
        if (!lat.isFinite() || !lon.isFinite()) return
        prefs.edit()
            .putBoolean("has_cached_fix", true)
            .putLong("cached_lat", java.lang.Double.doubleToRawLongBits(lat))
            .putLong("cached_lon", java.lang.Double.doubleToRawLongBits(lon))
            .apply()
    }

    fun getRecentPlaces(): List<String> {
        val raw = prefs.getString("recent_places", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("||").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
    }

    fun pushRecentPlace(place: String) {
        val clean = StampMetadata.sanitizePlaceName(place)
        if (clean.isEmpty()) return
        val updated = (listOf(clean) + getRecentPlaces()).distinct().take(6)
        prefs.edit().putString("recent_places", updated.joinToString("||")).apply()
    }
}
