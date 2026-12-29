package com.suprastudios.geostamp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.model.StampStyle
import java.util.Locale
import kotlin.math.abs

@Composable
fun LiveStampPill(
    meta: StampMetadata,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (meta.style) {
        StampStyle.STANDARD_PILL -> SplitDualLiveCard(meta, onEditClick, modifier)
        StampStyle.EDITORIAL_STRIP -> EditorialLiveStrip(meta, onEditClick, modifier)
        StampStyle.COMPACT_CORNER -> CompactLiveCorner(meta, onEditClick, modifier)
    }
}

@Composable
private fun SplitDualLiveCard(meta: StampMetadata, onEditClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(onClick = onEditClick),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Standalone Topo-Satellite Map Card with Live Compass FOV Cone
        TopoSatelliteLiveTile(
            lat = meta.latitude,
            lon = meta.longitude,
            bearingDeg = meta.bearingDegrees,
            modifier = Modifier
                .width(82.dp)
                .fillMaxHeight()
        )

        // Right Smoky Translucent Glass Telemetry Card
        val shape = RoundedCornerShape(10.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(shape)
                .background(Color(0xBC0C0F14))
                .border(1.dp, Color(0x38FFFFFF), shape)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = meta.displayPlace(),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (meta.showQrCode) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text("QR", color = Color(0xFF111214), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            val plus = meta.plusCode()
            val metrics = buildList {
                if (plus.isNotEmpty()) add(plus)
                if (meta.showAltitudeAccuracy) {
                    meta.altitudeMeters?.let { add("Alt ${"%.1f".format(Locale.US, it)}m") }
                    meta.accuracyMeters?.let { add("±${it.toInt()}m") }
                }
                if (meta.showCompass) {
                    meta.compassCardinal()?.let { add(it) }
                }
            }.joinToString(" · ")

            if (metrics.isNotEmpty()) {
                Text(
                    text = metrics,
                    color = Color(0xFFD5DCE6),
                    fontSize = 9.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = meta.formattedCoordLine(),
                color = Color(0xFFECEFF4),
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val badge = if (meta.showManualBadge && (meta.sourceMode == CoordSourceMode.MANUAL || meta.useCustomTime)) " [MANUAL]" else ""
            Text(
                text = "${meta.formattedDateTime()}$badge",
                color = Color(0xFFD5DCE6),
                fontSize = 9.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val note = if (meta.projectNote.isNotBlank()) "Note : ${meta.projectNote.trim()}" else "Note : Captured by GeoStamp"
                Text(
                    text = note,
                    color = Color(0xFFD5DCE6),
                    fontSize = 9.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (meta.projectNote.isNotBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "GeoStamp",
                        color = Color(0xFFE84A27),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorialLiveStrip(meta: StampMetadata, onEditClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xD80C0D10))
            .clickable(onClick = onEditClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(2.5.dp).background(Color(0xFFE84A27)))
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(meta.displayPlace(), color = Color(0xFFF4F4F0), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta.formattedCoordLine(), color = Color(0xFFD5DCE6), fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta.formattedDateTime(), color = Color(0xFFA8B1C0), fontSize = 9.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CompactLiveCorner(meta: StampMetadata, onEditClick: () -> Unit, modifier: Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xBC0C0F14))
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                .clickable(onClick = onEditClick)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            Text(meta.displayPlace(), color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta.formattedCoordLine(), color = Color(0xFFD8DEE9), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(meta.formattedDateTime(), color = Color(0xFFA6B0C0), fontSize = 9.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TopoSatelliteLiveTile(
    lat: Double,
    lon: Double,
    bearingDeg: Float?,
    modifier: Modifier = Modifier
) {
    val sx = ((abs(lon) * 1000.0) % 1.0).toFloat() * 0.14f
    val sy = ((abs(lat) * 1000.0) % 1.0).toFloat() * 0.14f
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF253028))
            .border(1.dp, Color(0x55FFFFFF), shape)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height

            drawRect(Color(0xFF1C2720), Offset.Zero, Size(w * (0.46f + sx * 0.4f), h * 0.54f))
            drawRect(Color(0xFF545242), Offset(w * 0.48f, h * (0.04f + sy * 0.3f)), Size(w * 0.52f, h * 0.42f))
            drawRect(Color(0xFF3B3A2C), Offset(w * 0.52f, h * 0.56f), Size(w * 0.48f, h * 0.44f))

            drawCircle(Color(0x2EE0ECE0), radius = w * 0.44f, center = Offset(w * 0.22f, h * 0.25f), style = Stroke(width = 1.2f))
            drawCircle(Color(0x2EE0ECE0), radius = w * 0.70f, center = Offset(w * 0.22f, h * 0.25f), style = Stroke(width = 1.2f))

            drawLine(Color(0x96D2D6CE), Offset(w * 0.36f, 0f), Offset(w * 0.44f, h), strokeWidth = 2f)
            drawLine(Color(0xD2ECE4CC), Offset(0f, h * 0.68f), Offset(w, h * 0.52f), strokeWidth = 3.5f)

            val cx = w * 0.50f
            val cy = h * 0.48f
            val coneR = w * 0.35f
            val heading = (bearingDeg ?: 135f) - 90f
            drawArc(
                color = Color(0x6E3898FF),
                startAngle = heading - 28f,
                sweepAngle = 56f,
                useCenter = true,
                topLeft = Offset(cx - coneR, cy - coneR),
                size = Size(coneR * 2f, coneR * 2f)
            )

            val r = w * 0.125f
            val pinCy = cy - r * 1.15f
            drawCircle(Color(0x55000000), radius = r * 0.65f, center = Offset(cx, cy))
            val tail = Path().apply {
                moveTo(cx - r * 0.84f, pinCy + r * 0.35f)
                lineTo(cx, cy)
                lineTo(cx + r * 0.84f, pinCy + r * 0.35f)
                close()
            }
            drawPath(tail, color = Color(0xFFE84A27))
            drawCircle(Color(0xFFE84A27), radius = r, center = Offset(cx, pinCy))
            drawCircle(Color(0xFF181C22), radius = r * 0.38f, center = Offset(cx, pinCy))
        }
        Text(
            text = "GeoMap",
            color = Color.White,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 6.dp, bottom = 4.dp)
        )
    }
}
