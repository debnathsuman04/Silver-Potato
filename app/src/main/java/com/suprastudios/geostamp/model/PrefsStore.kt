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
        return StampMetadata(
            placeName = savedPlace,
            coordFormat = fmt,
            style = style,
            showAltitudeAccuracy = prefs.getBoolean("show_alt_acc", true),
            showCompass = prefs.getBoolean("show_compass", true),
            showManualBadge = prefs.getBoolean("show_manual_badge", false),
            saveCleanCopy = prefs.getBoolean("save_clean_copy", false)
        )
    }

    fun savePreferences(meta: StampMetadata) {
        prefs.edit()
            .putString("stamp_style", meta.style.name)
            .putString("coord_format", meta.coordFormat.name)
            .putString("last_place", meta.placeName)
            .putBoolean("show_alt_acc", meta.showAltitudeAccuracy)
            .putBoolean("show_compass", meta.showCompass)
            .putBoolean("show_manual_badge", meta.showManualBadge)
            .putBoolean("save_clean_copy", meta.saveCleanCopy)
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
