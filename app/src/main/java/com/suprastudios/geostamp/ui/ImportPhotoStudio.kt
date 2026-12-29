package com.suprastudios.geostamp.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suprastudios.geostamp.location.OnlineGeoHelper
import com.suprastudios.geostamp.model.CoordFormat
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.MapTileMode
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.model.StampStyle
import com.suprastudios.geostamp.storage.ImportedExifInfo
import com.suprastudios.geostamp.storage.MediaStorageManager
import com.suprastudios.geostamp.watermark.StampRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

@Composable
fun ImportPhotoStudio(
    imageUri: Uri,
    baseMetadata: StampMetadata,
    recentPlaces: List<String>,
    onSaved: (Uri, String, String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var rawPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var stampedPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewMapTile by remember { mutableStateOf<Bitmap?>(null) }
    var photoExif by remember { mutableStateOf<ImportedExifInfo?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var isGeocoding by remember { mutableStateOf(false) }

    var placeText by remember { mutableStateOf(baseMetadata.placeName) }
    var addressText by remember { mutableStateOf(baseMetadata.fullAddress) }
    var noteText by remember { mutableStateOf(baseMetadata.projectNote) }
    var latText by remember { mutableStateOf(String.format(Locale.US, "%.6f", baseMetadata.latitude)) }
    var lonText by remember { mutableStateOf(String.format(Locale.US, "%.6f", baseMetadata.longitude)) }
    var altText by remember {
        mutableStateOf(baseMetadata.altitudeMeters?.let { String.format(Locale.US, "%.1f", it) } ?: "")
    }
    var customTs by remember { mutableLongStateOf(baseMetadata.effectiveTimestampMs()) }
    var style by remember { mutableStateOf(baseMetadata.style) }
    var mapTileMode by remember { mutableStateOf(baseMetadata.mapTileMode) }
    var coordFormat by remember { mutableStateOf(baseMetadata.coordFormat) }
    var showQr by remember { mutableStateOf(baseMetadata.showQrCode) }
    var targetSizeKb by remember { mutableStateOf(baseMetadata.targetSizeKb) }
    var customSizeText by remember { mutableStateOf(baseMetadata.targetSizeKb?.toString() ?: "") }
    var isCustomSizeMode by remember {
        mutableStateOf(baseMetadata.targetSizeKb != null && baseMetadata.targetSizeKb !in listOf(1024, 500, 200, 100))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isCustomSizeMode) {
        if (isCustomSizeMode) scrollState.animateScrollTo(scrollState.maxValue)
    }

    LaunchedEffect(imageUri) {
        withContext(Dispatchers.IO) {
            val bmp = MediaStorageManager.decodePreviewBitmap(context, imageUri, maxEdge = 1280)
            val exif = MediaStorageManager.readExifFromUri(context, imageUri)
            withContext(Dispatchers.Main) {
                rawPreviewBitmap = bmp
                photoExif = exif
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            rawPreviewBitmap?.recycle()
            stampedPreviewBitmap?.recycle()
        }
    }

    val previewMeta = remember(
        placeText, addressText, noteText, latText, lonText, altText,
        customTs, style, mapTileMode, coordFormat, showQr,
        targetSizeKb, isCustomSizeMode, customSizeText, baseMetadata
    ) {
        val lat = StampMetadata.parseSafeDouble(latText, -90.0, 90.0) ?: baseMetadata.latitude
        val lon = StampMetadata.parseSafeDouble(lonText, -180.0, 180.0) ?: baseMetadata.longitude
        val alt = if (altText.isBlank()) null else StampMetadata.parseSafeDouble(altText, -500.0, 12000.0)
        baseMetadata.copy(
            sourceMode = CoordSourceMode.MANUAL,
            latitude = lat,
            longitude = lon,
            hasFix = true,
            altitudeMeters = alt,
            accuracyMeters = null,
            placeName = StampMetadata.sanitizePlaceName(placeText),
            fullAddress = StampMetadata.sanitizeAddress(addressText),
            projectNote = StampMetadata.sanitizePlaceName(noteText).take(60),
            useCustomTime = true,
            customTimestampMs = customTs,
            style = style,
            mapTileMode = mapTileMode,
            coordFormat = coordFormat,
            showQrCode = showQr,
            targetSizeKb = if (isCustomSizeMode) customSizeText.toIntOrNull()?.coerceIn(50, 10240) else targetSizeKb
        )
    }

    // Fetch real satellite/street map tile for WYSIWYG parity with camera captures
    LaunchedEffect(previewMeta.latitude, previewMeta.longitude, previewMeta.mapTileMode, previewMeta.enableOnlineMaps) {
        val tile = withContext(Dispatchers.IO) {
            OnlineGeoHelper.fetchMapTile(
                context = context,
                lat = previewMeta.latitude,
                lon = previewMeta.longitude,
                mode = previewMeta.mapTileMode,
                onlineAllowed = previewMeta.enableOnlineMaps
            )
        }
        previewMapTile = tile
    }

    // Re-render exact WYSIWYG stamped preview whenever metadata or map tile changes
    LaunchedEffect(rawPreviewBitmap, previewMeta, previewMapTile) {
        val src = rawPreviewBitmap ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            val copy = src.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(copy)
            StampRenderer.drawStamp(canvas, copy.width, copy.height, previewMeta, previewMapTile)
            copy
        }
        val old = stampedPreviewBitmap
        stampedPreviewBitmap = rendered
        if (old != null && old !== rendered) old.recycle()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color(0xFFE84A27),
        unfocusedBorderColor = Color(0xFF2D333D),
        focusedTextColor = Color.White,
        unfocusedTextColor = Color.White,
        focusedLabelColor = Color(0xFFE84A27),
        unfocusedLabelColor = Color(0xFF9AA3B2),
        cursorColor = Color(0xFFE84A27)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D0E10))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
            }
            Text(
                text = "GPS-Tag Imported Photo",
                color = Color(0xFFF4F4F0),
                fontSize = 16.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.padding(horizontal = 20.dp))
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 380.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF15181E)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = stampedPreviewBitmap ?: rawPreviewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Stamped Photo Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = Color(0xFFE84A27))
                }
            }

            val exif = photoExif
            if (exif != null && (exif.latitude != null || exif.timestampMs != null || exif.placeName != null)) {
                OutlinedButton(
                    onClick = {
                        exif.latitude?.let { latText = String.format(Locale.US, "%.6f", it) }
                        exif.longitude?.let { lonText = String.format(Locale.US, "%.6f", it) }
                        exif.altitude?.let { altText = String.format(Locale.US, "%.1f", it) }
                        exif.timestampMs?.let { customTs = it }
                        exif.placeName?.let { if (it.isNotBlank()) placeText = it }
                        Toast.makeText(context, "Loaded photo's original EXIF", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Load Original Photo EXIF (GPS / Date)", color = Color(0xFFE84A27), fontSize = 12.5.sp)
                }
            }

            // Map Tile Mode (Satellite / Street / Offline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MapTileMode.entries.forEach { m ->
                    val selected = mapTileMode == m
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFF28303D) else Color(0xFF181C22))
                            .border(1.dp, if (selected) Color(0xFFE84A27) else Color(0xFF2B313B), RoundedCornerShape(10.dp))
                            .clickable { mapTileMode = m }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(m.label, color = Color.White, fontSize = 11.5.sp)
                    }
                }
            }

            // Stamp Style & Coordinate Format
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StampStyle.entries.forEach { s ->
                    val selected = style == s
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFFE84A27) else Color(0xFF1D2128))
                            .clickable { style = s }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (s) {
                                StampStyle.STANDARD_PILL -> "Map Card"
                                StampStyle.EDITORIAL_STRIP -> "Editorial"
                                StampStyle.COMPACT_CORNER -> "Compact"
                            },
                            color = if (selected) Color.White else Color(0xFFB8C0CE),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(CoordFormat.DECIMAL to "Decimal", CoordFormat.DMS to "DMS", CoordFormat.UTM to "UTM").forEach { (fmt, label) ->
                    val selected = coordFormat == fmt
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFF28303D) else Color(0xFF181C22))
                            .border(1.dp, if (selected) Color(0xFFE84A27) else Color(0xFF2B313B), RoundedCornerShape(10.dp))
                            .clickable { coordFormat = fmt }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = Color.White, fontSize = 11.5.sp)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF181C22))
                    .border(1.dp, if (showQr) Color(0xFFE84A27) else Color(0xFF2B313B), RoundedCornerShape(10.dp))
                    .clickable { showQr = !showQr }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Embed Scannable Location QR Code", color = Color.White, fontSize = 12.sp)
                Text(
                    text = if (showQr) "ON" else "OFF",
                    color = if (showQr) Color(0xFFE84A27) else Color(0xFF8F98A8),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedTextField(
                value = placeText,
                onValueChange = { placeText = it.take(80) },
                label = { Text("City / Place Title") },
                placeholder = { Text("e.g., Emerald Ridge, Oregon, USA", color = Color(0xFF667080)) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = addressText,
                onValueChange = { addressText = it.take(180) },
                label = { Text("Full Street Address & PIN (optional)") },
                placeholder = { Text("e.g., Road Name, Locality, PIN, India", color = Color(0xFF667080)) },
                maxLines = 2,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            if (baseMetadata.enableOnlineMaps) {
                OutlinedButton(
                    enabled = !isGeocoding,
                    onClick = {
                        val pLat = StampMetadata.parseSafeDouble(latText, -90.0, 90.0)
                        val pLon = StampMetadata.parseSafeDouble(lonText, -180.0, 180.0)
                        if (pLat == null || pLon == null || (pLat == 0.0 && pLon == 0.0)) {
                            Toast.makeText(context, "Enter valid coordinates first", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        isGeocoding = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                OnlineGeoHelper.reverseGeocode(context, pLat, pLon, onlineAllowed = true)
                            }
                            isGeocoding = false
                            if (res != null) {
                                placeText = res.title
                                addressText = res.fullAddress
                            } else {
                                Toast.makeText(context, "Could not fetch address", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isGeocoding) "Looking up address..." else "Auto-Fill Address from Coordinates",
                        color = Color(0xFF60A5FA),
                        fontSize = 12.sp
                    )
                }
            }

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it.take(60) },
                label = { Text("Note Line (optional)") },
                placeholder = { Text("e.g., Site #04 · North Boundary", color = Color(0xFF667080)) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            if (recentPlaces.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    recentPlaces.forEach { saved ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF1C2027))
                                .border(1.dp, Color(0xFF2D333D), RoundedCornerShape(18.dp))
                                .clickable { placeText = saved }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(text = saved, color = Color(0xFFD6DCE6), fontSize = 11.5.sp)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = { latText = it; errorMsg = null },
                    label = { Text("Latitude (-90..90)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = { lonText = it; errorMsg = null },
                    label = { Text("Longitude (-180..180)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = altText,
                onValueChange = { altText = it },
                label = { Text("Altitude in meters (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Stamp Time: ${previewMeta.formattedDateTime()}",
                color = Color(0xFFB6BECB),
                fontSize = 11.5.sp,
                fontFamily = FontFamily.Monospace
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = customTs }
                        DatePickerDialog(
                            context,
                            { _, y, m, d ->
                                cal.set(Calendar.YEAR, y)
                                cal.set(Calendar.MONTH, m)
                                cal.set(Calendar.DAY_OF_MONTH, d)
                                customTs = cal.timeInMillis
                            },
                            cal.get(Calendar.YEAR),
                            cal.get(Calendar.MONTH),
                            cal.get(Calendar.DAY_OF_MONTH)
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pick Date", color = Color.White)
                }
                OutlinedButton(
                    onClick = {
                        val cal = Calendar.getInstance().apply { timeInMillis = customTs }
                        TimePickerDialog(
                            context,
                            { _, h, min ->
                                cal.set(Calendar.HOUR_OF_DAY, h)
                                cal.set(Calendar.MINUTE, min)
                                cal.set(Calendar.SECOND, 0)
                                customTs = cal.timeInMillis
                            },
                            cal.get(Calendar.HOUR_OF_DAY),
                            cal.get(Calendar.MINUTE),
                            false
                        ).show()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Pick Time", color = Color.White)
                }
            }

            SmartFileSizeSelector(
                targetSizeKb = targetSizeKb,
                isCustomMode = isCustomSizeMode,
                customSizeText = customSizeText,
                fieldColors = fieldColors,
                onSelectPreset = { kb, customMode ->
                    isCustomSizeMode = customMode
                    if (!customMode) {
                        targetSizeKb = kb
                        customSizeText = kb?.toString() ?: ""
                    } else {
                        val parsed = customSizeText.toIntOrNull()?.coerceIn(50, 10240)
                        targetSizeKb = parsed ?: 300
                        if (customSizeText.isBlank()) customSizeText = "300"
                    }
                },
                onCustomTextChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(5)
                    customSizeText = digits
                    targetSizeKb = digits.toIntOrNull()?.coerceIn(50, 10240)
                }
            )

            errorMsg?.let { Text(it, color = Color(0xFFFF6B57), fontSize = 12.sp) }

            Spacer(modifier = Modifier.height(4.dp))

            val activeKb = if (isCustomSizeMode) customSizeText.toIntOrNull()?.coerceIn(50, 10240) else targetSizeKb
            val sizeLabel = when {
                activeKb == null -> "Full Res"
                activeKb >= 1024 && activeKb % 1024 == 0 -> "AI ≤${activeKb / 1024} MB"
                else -> "AI ≤$activeKb KB"
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val lat = StampMetadata.parseSafeDouble(latText, -90.0, 90.0)
                    val lon = StampMetadata.parseSafeDouble(lonText, -180.0, 180.0)
                    if (lat == null || lon == null) {
                        errorMsg = "Enter valid Latitude (-90 to 90) and Longitude (-180 to 180)."
                        return@Button
                    }
                    isSaving = true
                    val finalMeta = previewMeta.copy(latitude = lat, longitude = lon, targetSizeKb = activeKb)
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            MediaStorageManager.saveStampedImportedPhoto(context, imageUri, finalMeta)
                        }
                        isSaving = false
                        if (result != null) {
                            val aiTag = result.sceneLabel?.let { " · AI $it" } ?: ""
                            Toast.makeText(
                                context,
                                "Saved GPS photo (${result.sizeKb} KB$aiTag)",
                                Toast.LENGTH_LONG
                            ).show()
                            val outMime = if (finalMeta.losslessPng && finalMeta.targetSizeKb == null) "image/png" else "image/jpeg"
                            onSaved(result.uri, finalMeta.placeName, outMime)
                        } else {
                            errorMsg = "Could not save photo. Try another image."
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE84A27)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = if (isSaving) "AI Optimizing & Saving ($sizeLabel)..." else "Export GPS Photo · $sizeLabel",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
