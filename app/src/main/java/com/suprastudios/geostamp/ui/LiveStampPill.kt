package com.suprastudios.geostamp.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.MapTileMode
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.model.StampStyle

@Composable
fun LiveStampPill(
    meta: StampMetadata,
    mapBitmap: Bitmap?,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (meta.style) {
        StampStyle.STANDARD_PILL -> SplitDualLiveCard(meta, mapBitmap, onEditClick, modifier)
        StampStyle.EDITORIAL_STRIP -> EditorialLiveStrip(meta, onEditClick, modifier)
        StampStyle.COMPACT_CORNER -> CompactLiveCorner(meta, onEditClick, modifier)
    }
}

@Composable
private fun SplitDualLiveCard(
    meta: StampMetadata,
    mapBitmap: Bitmap?,
    onEditClick: () -> Unit,
    modifier: Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(onClick = onEditClick),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Standalone Real Satellite / Street Map Card (100% parity with StampRenderer)
        LiveMapTileCard(
            meta = meta,
            mapBitmap = mapBitmap,
            modifier = Modifier
                .width(78.dp)
                .fillMaxHeight()
        )

        // Right Smoky Translucent Glass Telemetry Card
        val shape = RoundedCornerShape(10.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(shape)
                .background(Color(0xB80C0F14))
                .border(1.dp, Color(0x34FFFFFF), shape)
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = meta.displayPlace(),
                    color = Color.White,
                    fontSize = 12.8.sp,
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

            val addr = meta.displayAddressText()
            if (addr.isNotEmpty()) {
                Text(
                    text = addr,
                    color = Color(0xFFE6EBF2),
                    fontSize = 9.8.sp,
                    lineHeight = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = meta.formattedCoordLine(),
                color = Color(0xFFF1F4F8),
                fontSize = 10.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val badge = if (meta.showManualBadge && (meta.sourceMode == CoordSourceMode.MANUAL || meta.useCustomTime)) " [MANUAL]" else ""
            Text(
                text = "${meta.formattedDateTime()}$badge",
                color = Color(0xFFD8DFE9),
                fontSize = 9.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val note = if (meta.projectNote.isNotBlank()) "Note : ${meta.projectNote.trim()}" else "Note : Captured by GeoStamp"
            Text(
                text = note,
                color = Color(0xFFD8DFE9),
                fontSize = 9.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
            val addr = meta.displayAddressText()
            if (addr.isNotEmpty()) {
                Text(addr, color = Color(0xFFE0E5EE), fontSize = 9.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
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
private fun LiveMapTileCard(
    meta: StampMetadata,
    mapBitmap: Bitmap?,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    val hasRealTile = mapBitmap != null && !mapBitmap.isRecycled

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF131C26))
            .border(1.dp, Color(0x55FFFFFF), shape)
    ) {
        if (hasRealTile && mapBitmap != null) {
            Image(
                bitmap = mapBitmap.asImageBitmap(),
                contentDescription = "Map Tile",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color(0x45000000))
            )
        }

        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.50f
            val cy = h * 0.50f

            if (!hasRealTile) {
                val gridColor = Color(0x2682AFDC)
                val step = w / 4f
                for (i in 1..3) {
                    drawLine(gridColor, Offset(step * i, 0f), Offset(step * i, h), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1.dp.toPx())
                }
                drawCircle(Color(0x3858A6FF), radius = w * 0.22f, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                drawCircle(Color(0x3858A6FF), radius = w * 0.40f, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
            }

            // Live Blue Compass FOV Cone
            val coneR = w * 0.36f
            val heading = (meta.bearingDegrees ?: 145f) - 90f
            drawArc(
                color = Color(0x7A2A85FF),
                startAngle = heading - 26f,
                sweepAngle = 52f,
                useCenter = true,
                topLeft = Offset(cx - coneR, cy - coneR),
                size = Size(coneR * 2f, coneR * 2f)
            )

            // Sculpted Red Teardrop Pin
            val r = w * 0.115f
            val pinCy = cy - r * 1.25f
            drawCircle(Color(0x66000000), radius = r * 0.65f, center = Offset(cx, cy))
            val tail = Path().apply {
                moveTo(cx - r * 0.86f, pinCy + r * 0.36f)
                lineTo(cx, cy)
                lineTo(cx + r * 0.86f, pinCy + r * 0.36f)
                close()
            }
            drawPath(tail, color = Color(0xFFEA3A2D))
            drawCircle(Color(0xFFEA3A2D), radius = r, center = Offset(cx, pinCy))
            drawCircle(Color(0xFF6B120C), radius = r * 0.36f, center = Offset(cx, pinCy))
        }

        val tagText = when {
            hasRealTile && meta.mapTileMode == MapTileMode.SATELLITE -> "GeoStamp"
            hasRealTile && meta.mapTileMode == MapTileMode.STREET -> "OSM Map"
            else -> "GPS Radar"
        }
        Text(
            text = tagText,
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 6.dp, bottom = 4.dp)
        )
    }
}
