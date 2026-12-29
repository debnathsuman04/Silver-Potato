package com.suprastudios.geostamp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.model.StampStyle

@Composable
fun LiveStampPill(
    meta: StampMetadata,
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = when (meta.style) {
        StampStyle.STANDARD_PILL -> RoundedCornerShape(14.dp)
        StampStyle.EDITORIAL_STRIP -> RoundedCornerShape(4.dp)
        StampStyle.COMPACT_CORNER -> RoundedCornerShape(10.dp)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xD00E1014))
            .border(1.dp, Color(0x38FFFFFF), shape)
            .clickable(onClick = onEditClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (meta.style == StampStyle.STANDARD_PILL) {
            OfflineMiniMapBadge(modifier = Modifier.size(56.dp))
            Spacer(modifier = Modifier.width(10.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = meta.displayPlace(),
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Edit Stamp",
                    tint = Color(0xFFE84A27),
                    modifier = Modifier.size(13.dp)
                )
            }

            Text(
                text = meta.formattedCoordLine(),
                color = Color(0xFFE6EAF0),
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            val metrics = buildList {
                if (meta.showAltitudeAccuracy) {
                    meta.altitudeMeters?.let { add("Alt ${"%.1f".format(java.util.Locale.US, it)}m") }
                    meta.accuracyMeters?.let { add("±${it.toInt()}m") }
                }
                if (meta.showCompass) {
                    meta.compassCardinal()?.let { add(it) }
                }
            }.joinToString(" · ")

            if (metrics.isNotEmpty() && meta.style != StampStyle.COMPACT_CORNER) {
                Text(
                    text = metrics,
                    color = Color(0xFFB6BECB),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (meta.projectNote.isNotBlank() && meta.style == StampStyle.STANDARD_PILL) {
                Text(
                    text = meta.projectNote.trim(),
                    color = Color(0xFFFDE68A),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val badge = if (meta.showManualBadge && (meta.sourceMode == CoordSourceMode.MANUAL || meta.useCustomTime)) {
                    " [MANUAL]"
                } else {
                    ""
                }
                Text(
                    text = "${meta.formattedDateTime()}$badge",
                    color = Color(0xFFB6BECB),
                    fontSize = 9.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "GeoStamp",
                    color = Color(0xFFE84A27),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun OfflineMiniMapBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF1B222C))
            .border(1.dp, Color(0x45FFFFFF), RoundedCornerShape(9.dp))
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val step = size.width / 4f
            val grid = Color(0xFF2A3544)
            for (i in 1..3) {
                drawLine(grid, Offset(step * i, 0f), Offset(step * i, size.height), strokeWidth = 1.2f)
                drawLine(grid, Offset(0f, step * i), Offset(size.width, step * i), strokeWidth = 1.2f)
            }
            drawLine(
                color = Color(0xFF3A4B60),
                start = Offset(0f, size.height - step * 0.8f),
                end = Offset(size.width, step * 1.1f),
                strokeWidth = 3f
            )
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(Color(0x44E84A27), radius = size.width * 0.24f, center = center)
            drawCircle(Color(0xFFE84A27), radius = size.width * 0.13f, center = center)
            drawCircle(Color.White, radius = size.width * 0.048f, center = center)
        }
    }
}
