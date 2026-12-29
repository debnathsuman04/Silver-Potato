package com.suprastudios.geostamp.model

import android.content.Context

class PrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("geostamp_prefs", Context.MODE_PRIVATE)

    fun loadInitialMetadata(): StampMetadata {
        val styleName = prefs.getString("stamp_style", StampStyle.STANDARD_PILL.name)
        val style = StampStyle.entries.firstOrNull { it.name == styleName } ?: StampStyle.STANDARD_PILL
        val fmtName = prefs.getString("coord_format", CoordFormat.DECIMAL.name)
        val fmt = CoordFormat.entries.firstOrNull { it.name == fmtName } ?: CoordFormat.DECIMAL
        val savedPlace = prefs.getString("last_place", "") ?: ""
        val savedNote = prefs.getString("project_note", "") ?: ""
        return StampMetadata(
            placeName = savedPlace,
            projectNote = savedNote,
            coordFormat = fmt,
            style = style,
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
            .putString("last_place", meta.placeName)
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
