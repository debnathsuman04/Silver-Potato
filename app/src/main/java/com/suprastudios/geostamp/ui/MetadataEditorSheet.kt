package com.suprastudios.geostamp.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditorSheet(
    current: StampMetadata,
    recentPlaces: List<String>,
    onApply: (StampMetadata) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    var sourceMode by remember { mutableStateOf(current.sourceMode) }
    var latText by remember { mutableStateOf(String.format(Locale.US, "%.6f", current.latitude)) }
    var lonText by remember { mutableStateOf(String.format(Locale.US, "%.6f", current.longitude)) }
    var altText by remember {
        mutableStateOf(current.altitudeMeters?.let { String.format(Locale.US, "%.1f", it) } ?: "")
    }
    var placeText by remember { mutableStateOf(current.placeName) }
    var addressText by remember { mutableStateOf(current.fullAddress) }
    var userEditedPlace by remember { mutableStateOf(current.userEditedPlace) }
    var noteText by remember { mutableStateOf(current.projectNote) }
    var useCustomTime by remember { mutableStateOf(current.useCustomTime) }
    var customTs by remember { mutableLongStateOf(current.effectiveTimestampMs()) }
    var targetSizeKb by remember { mutableStateOf(current.targetSizeKb) }
    var customSizeText by remember { mutableStateOf(current.targetSizeKb?.toString() ?: "") }
    var isCustomSizeMode by remember {
        mutableStateOf(current.targetSizeKb != null && current.targetSizeKb !in listOf(1024, 500, 200, 100))
    }
    var isGeocoding by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isCustomSizeMode) {
        if (isCustomSizeMode) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF131519),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Edit GPS Stamp & Metadata",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFF4F4F0)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    CoordSourceMode.LIVE to "Live GPS",
                    CoordSourceMode.LOCKED to "Lock Fix",
                    CoordSourceMode.MANUAL to "Manual Edit"
                ).forEach { (mode, label) ->
                    val selected = sourceMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFFE84A27) else Color(0xFF1D2128))
                            .clickable {
                                sourceMode = mode
                                if (mode == CoordSourceMode.LIVE) userEditedPlace = false
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else Color(0xFFB8C0CE),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            OutlinedTextField(
                value = placeText,
                onValueChange = {
                    placeText = it.take(80)
                    userEditedPlace = it.isNotBlank()
                },
                label = { Text("City / Place Title") },
                placeholder = { Text("e.g., Bakshirhat, West Bengal, India 🇮🇳", color = Color(0xFF667080)) },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = addressText,
                onValueChange = {
                    addressText = it.take(180)
                    userEditedPlace = it.isNotBlank() || placeText.isNotBlank()
                },
                label = { Text("Full Street Address & PIN (optional, 2 lines)") },
                placeholder = { Text("e.g., Road Name, Locality, State 736131, India", color = Color(0xFF667080)) },
                maxLines = 2,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            if (current.enableOnlineMaps) {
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
                                userEditedPlace = false
                            } else {
                                Toast.makeText(context, "Could not fetch address (offline or unavailable)", Toast.LENGTH_SHORT).show()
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
                                .clickable {
                                    placeText = saved
                                    userEditedPlace = true
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(text = saved, color = Color(0xFFD6DCE6), fontSize = 11.5.sp)
                        }
                    }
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = latText,
                    onValueChange = {
                        latText = it
                        sourceMode = CoordSourceMode.MANUAL
                        errorMsg = null
                    },
                    label = { Text("Latitude (-90..90)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = lonText,
                    onValueChange = {
                        lonText = it
                        sourceMode = CoordSourceMode.MANUAL
                        errorMsg = null
                    },
                    label = { Text("Longitude (-180..180)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = altText,
                onValueChange = {
                    altText = it
                    sourceMode = CoordSourceMode.MANUAL
                },
                label = { Text("Altitude in meters (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1A1E24))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Custom Date & Time", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        text = if (useCustomTime) {
                            current.copy(useCustomTime = true, customTimestampMs = customTs).formattedDateTime()
                        } else {
                            "Using live device clock"
                        },
                        color = Color(0xFF9AA3B2),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Switch(
                    checked = useCustomTime,
                    onCheckedChange = { checked ->
                        useCustomTime = checked
                        if (!checked) customTs = System.currentTimeMillis()
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFFE84A27))
                )
            }

            if (useCustomTime) {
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

            errorMsg?.let { err ->
                Text(text = err, color = Color(0xFFFF6B57), fontSize = 12.sp)
            }

            Button(
                onClick = {
                    val cleanPlace = StampMetadata.sanitizePlaceName(placeText)
                    val cleanAddr = StampMetadata.sanitizeAddress(addressText)
                    val cleanNote = StampMetadata.sanitizePlaceName(noteText).take(60)
                    if (sourceMode == CoordSourceMode.MANUAL) {
                        val parsedLat = StampMetadata.parseSafeDouble(latText, -90.0, 90.0)
                        val parsedLon = StampMetadata.parseSafeDouble(lonText, -180.0, 180.0)
                        if (parsedLat == null || parsedLon == null) {
                            errorMsg = "Enter valid Latitude (-90 to 90) and Longitude (-180 to 180)."
                            return@Button
                        }
                        val parsedAlt = if (altText.isBlank()) null else StampMetadata.parseSafeDouble(altText, -500.0, 12000.0)
                        onApply(
                            current.copy(
                                sourceMode = CoordSourceMode.MANUAL,
                                latitude = parsedLat,
                                longitude = parsedLon,
                                hasFix = true,
                                altitudeMeters = parsedAlt,
                                accuracyMeters = null,
                                placeName = cleanPlace,
                                fullAddress = cleanAddr,
                                userEditedPlace = userEditedPlace,
                                projectNote = cleanNote,
                                useCustomTime = useCustomTime,
                                customTimestampMs = customTs,
                                targetSizeKb = if (isCustomSizeMode) customSizeText.toIntOrNull()?.coerceIn(50, 10240) else targetSizeKb
                            )
                        )
                    } else {
                        onApply(
                            current.copy(
                                sourceMode = sourceMode,
                                placeName = cleanPlace,
                                fullAddress = cleanAddr,
                                userEditedPlace = userEditedPlace,
                                projectNote = cleanNote,
                                useCustomTime = useCustomTime,
                                customTimestampMs = customTs,
                                targetSizeKb = if (isCustomSizeMode) customSizeText.toIntOrNull()?.coerceIn(50, 10240) else targetSizeKb
                            )
                        )
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE84A27)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Apply to Stamp", color = Color.White, fontWeight = FontWeight.SemiBold)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StampSettingsSheet(
    current: StampMetadata,
    onUpdate: (StampMetadata) -> Unit,
    onBatchImportClick: () -> Unit,
    onPdfReportClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF131519),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Studio, AI & Field Tools",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFF4F4F0)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onBatchImportClick()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Batch GPS-Tag", color = Color(0xFFE84A27), fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPdfReportClick()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("PDF Site Report", color = Color.White, fontSize = 12.sp)
                }
            }

            Text("Map Card Layer", color = Color(0xFF9AA3B2), fontSize = 12.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MapTileMode.entries.forEach { mode ->
                    val selected = current.mapTileMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFFE84A27) else Color(0xFF1D2128))
                            .clickable { onUpdate(current.copy(mapTileMode = mode)) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) Color.White else Color(0xFFB8C0CE),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Text("Stamp Layout", color = Color(0xFF9AA3B2), fontSize = 12.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StampStyle.entries.forEach { style ->
                    val selected = current.style == style
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFFE84A27) else Color(0xFF1D2128))
                            .clickable { onUpdate(current.copy(style = style)) }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (style) {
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

            Text("Coordinate Format", color = Color(0xFF9AA3B2), fontSize = 12.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    CoordFormat.DECIMAL to "Decimal",
                    CoordFormat.DMS to "DMS",
                    CoordFormat.UTM to "UTM"
                ).forEach { (fmt, label) ->
                    val selected = current.coordFormat == fmt
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Color(0xFFE84A27) else Color(0xFF1D2128))
                            .clickable { onUpdate(current.copy(coordFormat = fmt)) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else Color(0xFFB8C0CE),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            SettingToggleRow(
                title = "Online Map & Address Lookup (Optional)",
                subtitle = "Fetches real satellite/street map tiles & full street address. Turn off for 100% offline use.",
                checked = current.enableOnlineMaps,
                onCheckedChange = { onUpdate(current.copy(enableOnlineMaps = it)) }
            )

            SettingToggleRow(
                title = "LiteRT On-Device AI Quality Engine",
                subtitle = "Neural scene tuning (Document / Low-Light / Outdoor) + C++17 CLAHE & Lanczos-3 clarity",
                checked = current.aiEnhanceEnabled,
                onCheckedChange = { onUpdate(current.copy(aiEnhanceEnabled = it)) }
            )

            SettingToggleRow(
                title = "Scannable Location QR Code",
                subtitle = "Embeds offline geo: QR code inside GPS Map Card",
                checked = current.showQrCode,
                onCheckedChange = { onUpdate(current.copy(showQrCode = it)) }
            )

            SettingToggleRow(
                title = "Show Altitude & GPS Accuracy",
                subtitle = "Displays elevation (m) and signal radius (±m) when address is blank",
                checked = current.showAltitudeAccuracy,
                onCheckedChange = { onUpdate(current.copy(showAltitudeAccuracy = it)) }
            )

            SettingToggleRow(
                title = "Show Compass Bearing",
                subtitle = "Live magnetometer cone on map card & bearing",
                checked = current.showCompass,
                onCheckedChange = { onUpdate(current.copy(showCompass = it)) }
            )

            SettingToggleRow(
                title = "Live Horizon Spirit Level",
                subtitle = "High-contrast roll bar turns emerald when level (portrait & landscape)",
                checked = current.showHorizonLevel,
                onCheckedChange = { onUpdate(current.copy(showHorizonLevel = it)) }
            )

            SettingToggleRow(
                title = "Rule-of-Thirds Grid",
                subtitle = "Shows subtle 3×3 framing guide on camera preview",
                checked = current.showGrid,
                onCheckedChange = { onUpdate(current.copy(showGrid = it)) }
            )

            SettingToggleRow(
                title = "50 Hz Indoor Antibanding",
                subtitle = "Eliminates horizontal LED flicker lines indoors",
                checked = current.antibanding50Hz,
                onCheckedChange = { onUpdate(current.copy(antibanding50Hz = it)) }
            )

            SettingToggleRow(
                title = "Lossless PNG Export",
                subtitle = "Zero JPEG compression loss (larger files, no EXIF)",
                checked = current.losslessPng,
                onCheckedChange = { onUpdate(current.copy(losslessPng = it)) }
            )

            SettingToggleRow(
                title = "Save Clean Original Photo",
                subtitle = "Also saves an unstamped copy to DCIM/GeoStamp",
                checked = current.saveCleanCopy,
                onCheckedChange = { onUpdate(current.copy(saveCleanCopy = it)) }
            )

            SettingToggleRow(
                title = "Show [MANUAL] Indicator",
                subtitle = "Labels stamps when coordinates or time were edited",
                checked = current.showManualBadge,
                onCheckedChange = { onUpdate(current.copy(showManualBadge = it)) }
            )

            Text(
                text = "GeoStamp v2.0.0 · LiteRT AI + C++17 Vision · Volume = Shutter · SuPra Studios",
                color = Color(0xFF6B7382),
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1A1E24))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color(0xFF8F98A8), fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFFE84A27))
        )
    }
}

@Composable
fun SmartFileSizeSelector(
    targetSizeKb: Int?,
    isCustomMode: Boolean,
    customSizeText: String,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onSelectPreset: (Int?, Boolean) -> Unit,
    onCustomTextChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1A1E24))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Preferred Export File Size",
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "LiteRT AI + Lanczos-3",
                color = Color(0xFF34D399),
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
        }
        Text(
            text = "On-device neural scene AI + C++17 perceptual sizing keeps low-KB photos & GPS text razor-sharp.",
            color = Color(0xFF8F98A8),
            fontSize = 10.8.sp
        )

        val presets = listOf(
            Triple<String, Int?, Boolean>("Full", null, false),
            Triple<String, Int?, Boolean>("1 MB", 1024, false),
            Triple<String, Int?, Boolean>("500 KB", 500, false),
            Triple<String, Int?, Boolean>("200 KB", 200, false),
            Triple<String, Int?, Boolean>("100 KB", 100, false),
            Triple<String, Int?, Boolean>("Custom", -1, true)
        )

        presets.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { (label, kb, customFlag) ->
                    val selected = if (customFlag) isCustomMode else (!isCustomMode && targetSizeKb == kb)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) Color(0xFFE84A27) else Color(0xFF232832))
                            .border(
                                1.dp,
                                if (selected) Color(0xFFE84A27) else Color(0xFF323946),
                                RoundedCornerShape(9.dp)
                            )
                            .clickable { onSelectPreset(if (customFlag) null else kb, customFlag) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else Color(0xFFC5CCD8),
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (isCustomMode) {
            OutlinedTextField(
                value = customSizeText,
                onValueChange = onCustomTextChange,
                label = { Text("Custom Max Size in KB (50 – 10240)") },
                placeholder = { Text("e.g., 300", color = Color(0xFF667080)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
