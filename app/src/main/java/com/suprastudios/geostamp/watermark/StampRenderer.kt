package com.suprastudios.geostamp.watermark

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.model.StampStyle
import java.util.Locale
import kotlin.math.abs

object StampRenderer {

    private var cachedQrText: String = ""
    private var cachedQrMatrix: com.google.zxing.common.BitMatrix? = null

    fun drawStamp(canvas: Canvas, width: Int, height: Int, meta: StampMetadata) {
        if (width <= 0 || height <= 0) return
        when (meta.style) {
            StampStyle.STANDARD_PILL -> drawSplitGpsCard(canvas, width, height, meta)
            StampStyle.EDITORIAL_STRIP -> drawEditorialStrip(canvas, width, height, meta)
            StampStyle.COMPACT_CORNER -> drawCompactCorner(canvas, width, height, meta)
        }
    }

    /**
     * Original GeoStamp Split Dual-Card GPS Overlay:
     * Left: Standalone rounded topo-satellite map card with compass FOV cone & red pin.
     * Right: Smoky translucent dark-glass telemetry card with clean, high-contrast typography.
     */
    private fun drawSplitGpsCard(canvas: Canvas, w: Int, h: Int, meta: StampMetadata) {
        val unit = minOf(w, h).toFloat()
        val margin = unit * 0.026f
        val gap = unit * 0.016f
        val isLandscape = w > h
        val totalW = if (isLandscape) minOf(w - margin * 2f, unit * 1.38f) else (w - margin * 2f)
        val radius = unit * 0.024f
        val padX = unit * 0.024f
        val padY = unit * 0.020f

        val titleSize = unit * 0.036f
        val bodySize = unit * 0.0235f
        val subSize = unit * 0.0215f
        val lineGap = unit * 0.009f

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#ECEFF4")
            textSize = bodySize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D5DCE6")
            textSize = subSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E84A27")
            textSize = subSize * 0.92f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        // Measure dynamic card height from text lines first so map tile matches card height cleanly
        val qrSize = if (meta.showQrCode) unit * 0.135f else 0f
        val approxMapW = unit * 0.225f
        val rightCardW = (totalW - approxMapW - gap).coerceAtLeast(unit * 0.45f)
        val maxTextW = (rightCardW - padX * 2f - if (meta.showQrCode) qrSize + padX * 0.6f else 0f)
            .coerceAtLeast(unit * 0.30f)

        val placeLines = wrapText(meta.displayPlace(), titlePaint, maxTextW, maxLines = 1)
        val plus = meta.plusCode()
        val extraMetrics = buildExtraMetricsLine(meta)
        val subLocText = buildList {
            if (plus.isNotEmpty()) add(plus)
            if (extraMetrics.isNotEmpty()) add(extraMetrics)
        }.joinToString("  ·  ")

        val coordLine = meta.formattedCoordLine()
        val badge = if (meta.showManualBadge && (meta.sourceMode == CoordSourceMode.MANUAL || meta.useCustomTime)) " [MANUAL]" else ""
        val dateLine = "${meta.formattedDateTime()}$badge"
        val noteLine = if (meta.projectNote.isNotBlank()) {
            "Note : ${meta.projectNote.trim()}"
        } else {
            "Note : Captured by GeoStamp"
        }

        val textH = titleSize +
            (if (subLocText.isNotEmpty()) lineGap + subSize else 0f) +
            lineGap + bodySize +
            lineGap + subSize +
            lineGap + subSize +
            (lineGap * 0.5f)

        val cardH = maxOf(unit * 0.215f, qrSize + padY * 2f, textH + padY * 2f)
        val mapW = cardH.coerceAtMost(totalW * 0.27f)

        val left = if (isLandscape) margin else (w - totalW) / 2f
        val top = h - margin - cardH
        val bottom = top + cardH

        // 1. Left Standalone Topo-Satellite Map Card
        val mapRect = RectF(left, top, left + mapW, bottom)
        drawTopoSatelliteTile(canvas, mapRect, radius, unit, meta.latitude, meta.longitude, meta.bearingDegrees)

        // 2. Right Smoky Translucent Glass Telemetry Card
        val rightLeft = mapRect.right + gap
        val rightRight = left + totalW
        val infoRect = RectF(rightLeft, top, rightRight, bottom)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(188, 12, 15, 20)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(56, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.2f, unit * 0.0018f)
        }
        canvas.drawRoundRect(infoRect, radius, radius, bgPaint)
        canvas.drawRoundRect(infoRect, radius, radius, borderPaint)

        // Optional right QR Code inside info card
        val textRightBound = if (meta.showQrCode) {
            val qrLeft = rightRight - padX - qrSize
            val qrTop = top + (cardH - qrSize) / 2f
            drawOfflineQrCode(canvas, RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize), meta.geoUri(), radius * 0.4f)
            qrLeft - padX * 0.6f
        } else {
            rightRight - padX
        }

        val tx = rightLeft + padX
        val textW = (textRightBound - tx).coerceAtLeast(unit * 0.25f)

        var curY = top + padY + titleSize * 0.88f
        canvas.drawText(ellipsize(placeLines.first(), titlePaint, textW), tx, curY, titlePaint)

        if (subLocText.isNotEmpty()) {
            curY += subSize + lineGap
            canvas.drawText(ellipsize(subLocText, subPaint, textW), tx, curY, subPaint)
        }

        curY += bodySize + lineGap
        canvas.drawText(ellipsize(coordLine, bodyPaint, textW), tx, curY, bodyPaint)

        curY += subSize + lineGap
        canvas.drawText(ellipsize(dateLine, subPaint, textW), tx, curY, subPaint)

        curY += subSize + lineGap
        if (meta.projectNote.isNotBlank()) {
            val brand = "GeoStamp"
            val bw = accentPaint.measureText(brand)
            canvas.drawText(ellipsize(noteLine, subPaint, (textW - bw - padX * 0.5f).coerceAtLeast(textW * 0.65f)), tx, curY, subPaint)
            canvas.drawText(brand, textRightBound - bw, curY, accentPaint)
        } else {
            canvas.drawText(ellipsize(noteLine, subPaint, textW), tx, curY, subPaint)
        }
    }

    private fun drawTopoSatelliteTile(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        unit: Float,
        lat: Double,
        lon: Double,
        bearingDeg: Float?
    ) {
        val sx = ((abs(lon) * 1000.0) % 1.0).toFloat() * 0.14f
        val sy = ((abs(lat) * 1000.0) % 1.0).toFloat() * 0.14f

        canvas.save()
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        // Rich dark-terrain / satellite-hybrid base
        canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#253028") })

        // Foliage & terrain landcover polygons
        val terrainDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1C2720") }
        val terrainWarm = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#3B3A2C") }
        val clearing = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#545242") }

        canvas.drawRect(rect.left, rect.top, rect.left + rect.width() * (0.46f + sx * 0.4f), rect.top + rect.height() * 0.54f, terrainDark)
        canvas.drawRect(rect.left + rect.width() * 0.48f, rect.top + rect.height() * (0.04f + sy * 0.3f), rect.right, rect.top + rect.height() * 0.46f, clearing)
        canvas.drawRect(rect.left + rect.width() * 0.52f, rect.top + rect.height() * 0.56f, rect.right, rect.bottom, terrainWarm)

        // Subtle topographic contour arcs
        val contour = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 220, 232, 218)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.0f, unit * 0.0016f)
        }
        canvas.drawCircle(rect.left + rect.width() * 0.22f, rect.top + rect.height() * 0.25f, rect.width() * 0.42f, contour)
        canvas.drawCircle(rect.left + rect.width() * 0.22f, rect.top + rect.height() * 0.25f, rect.width() * 0.68f, contour)

        // Secondary roads & highway crossing
        val minorRoad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 210, 214, 206)
            strokeWidth = maxOf(1.6f, unit * 0.0028f)
        }
        val mainRoad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 236, 228, 204)
            strokeWidth = maxOf(3.0f, unit * 0.0052f)
        }
        canvas.drawLine(rect.left + rect.width() * 0.36f, rect.top, rect.left + rect.width() * 0.44f, rect.bottom, minorRoad)
        canvas.drawLine(rect.left, rect.top + rect.height() * 0.68f, rect.right, rect.top + rect.height() * 0.52f, mainRoad)

        // Live Compass Directional FOV Cone (original GeoStamp feature!)
        val cx = rect.centerX()
        val cy = rect.top + rect.height() * 0.48f
        val coneR = rect.width() * 0.34f
        val heading = (bearingDeg ?: 135f) - 90f
        val conePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 56, 152, 255)
            style = Paint.Style.FILL
        }
        canvas.drawArc(
            RectF(cx - coneR, cy - coneR, cx + coneR, cy + coneR),
            heading - 28f,
            56f,
            true,
            conePaint
        )

        // Sculpted Red Map Pin with ground shadow
        val pinR = rect.width() * 0.125f
        val pinCy = cy - pinR * 1.15f
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(95, 0, 0, 0) }
        canvas.drawOval(RectF(cx - pinR * 0.75f, cy - pinR * 0.25f, cx + pinR * 0.75f, cy + pinR * 0.25f), shadow)

        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E84A27") }
        val tail = Path().apply {
            moveTo(cx - pinR * 0.84f, pinCy + pinR * 0.35f)
            lineTo(cx, cy)
            lineTo(cx + pinR * 0.84f, pinCy + pinR * 0.35f)
            close()
        }
        canvas.drawPath(tail, pinPaint)
        canvas.drawCircle(cx, pinCy, pinR, pinPaint)
        canvas.drawCircle(cx, pinCy, pinR * 0.38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#181C22") })

        // Clean bottom-left GeoStamp topo badge (never a third-party brand)
        val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = rect.width() * 0.13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(4f, 0f, 1.5f, Color.argb(200, 0, 0, 0))
        }
        canvas.drawText("GeoMap", rect.left + rect.width() * 0.08f, rect.bottom - rect.height() * 0.09f, badgeText)
        canvas.restore()

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.2f, unit * 0.0018f)
        }
        canvas.drawRoundRect(rect, radius, radius, border)
    }

    private fun drawOfflineQrCode(canvas: Canvas, rect: RectF, payload: String, radius: Float) {
        val whiteBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRoundRect(rect, radius, radius, whiteBg)

        val matrix = synchronized(this) {
            if (cachedQrText == payload && cachedQrMatrix != null) {
                cachedQrMatrix
            } else {
                val created = runCatching {
                    val hints = mapOf(EncodeHintType.MARGIN to 1)
                    QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 25, 25, hints)
                }.getOrNull()
                cachedQrText = payload
                cachedQrMatrix = created
                created
            }
        } ?: return

        val black = Paint().apply { color = Color.parseColor("#0D0E10") }
        val innerPad = rect.width() * 0.08f
        val drawW = rect.width() - innerPad * 2f
        val cellW = drawW / matrix.width.toFloat()
        val cellH = drawW / matrix.height.toFloat()
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) {
                    val l = rect.left + innerPad + x * cellW
                    val t = rect.top + innerPad + y * cellH
                    canvas.drawRect(l, t, l + cellW + 0.5f, t + cellH + 0.5f, black)
                }
            }
        }
    }

    private fun drawEditorialStrip(canvas: Canvas, w: Int, h: Int, meta: StampMetadata) {
        val unit = minOf(w, h).toFloat()
        val padX = unit * 0.04f
        val padY = unit * 0.024f
        val titleSize = unit * 0.032f
        val monoSize = unit * 0.0225f
        val stripHeight = titleSize + monoSize * 2f + padY * 2.8f

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(226, 12, 13, 15) }
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E84A27") }
        val top = h - stripHeight
        canvas.drawRect(0f, top, w.toFloat(), h.toFloat(), bg)
        canvas.drawRect(0f, top, w.toFloat(), top + maxOf(3f, unit * 0.004f), accent)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4F4F0")
            textSize = titleSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C7CDD8")
            textSize = monoSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val maxW = w - padX * 2f
        var y = top + padY + titleSize * 0.9f
        canvas.drawText(ellipsize(meta.displayPlace(), titlePaint, maxW), padX, y, titlePaint)
        y += monoSize + unit * 0.01f
        val coord = meta.formattedCoordLine() +
            buildExtraMetricsLine(meta).let { if (it.isNotEmpty()) "   ·   $it" else "" }
        canvas.drawText(ellipsize(coord, monoPaint, maxW), padX, y, monoPaint)
        y += monoSize + unit * 0.01f
        val suffix = if (meta.showManualBadge && (meta.sourceMode == CoordSourceMode.MANUAL || meta.useCustomTime)) "  [MANUAL]" else ""
        canvas.drawText(ellipsize("${meta.formattedDateTime()}$suffix", monoPaint, maxW), padX, y, monoPaint)
    }

    private fun drawCompactCorner(canvas: Canvas, w: Int, h: Int, meta: StampMetadata) {
        val unit = minOf(w, h).toFloat()
        val margin = unit * 0.032f
        val pad = unit * 0.022f
        val titleSize = unit * 0.027f
        val subSize = unit * 0.0205f

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D8DEE9")
            textSize = subSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val maxTextW = (w * 0.72f)
        val l1 = ellipsize(meta.displayPlace(), titlePaint, maxTextW)
        val l2 = ellipsize(meta.formattedCoordLine(), subPaint, maxTextW)
        val l3 = ellipsize(meta.formattedDateTime(), subPaint, maxTextW)

        val boxW = maxOf(titlePaint.measureText(l1), subPaint.measureText(l2), subPaint.measureText(l3)) + pad * 2f
        val gap = unit * 0.008f
        val boxH = titleSize + subSize * 2f + gap * 2f + pad * 2f

        val rect = RectF(margin, h - margin - boxH, margin + boxW, h - margin)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 12, 14, 18) }
        canvas.drawRoundRect(rect, unit * 0.022f, unit * 0.022f, bg)

        var y = rect.top + pad + titleSize * 0.9f
        canvas.drawText(l1, rect.left + pad, y, titlePaint)
        y += subSize + gap
        canvas.drawText(l2, rect.left + pad, y, subPaint)
        y += subSize + gap
        canvas.drawText(l3, rect.left + pad, y, subPaint)
    }

    private fun buildExtraMetricsLine(meta: StampMetadata): String {
        val parts = mutableListOf<String>()
        if (meta.showAltitudeAccuracy) {
            meta.altitudeMeters?.let { parts.add("Alt ${"%.1f".format(Locale.US, it)}m") }
            meta.accuracyMeters?.let { parts.add("±${it.toInt()}m") }
        }
        if (meta.showCompass) {
            meta.compassCardinal()?.let { parts.add(it) }
        }
        return parts.joinToString(" · ")
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        if (paint.measureText(text) <= maxWidth || maxLines <= 1) {
            return listOf(ellipsize(text, paint, maxWidth))
        }
        val words = text.split(" ")
        val lines = mutableListOf<String>()
        var current = ""
        for (i in words.indices) {
            val word = words[i]
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = candidate
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current)
                    if (lines.size == maxLines - 1) {
                        val remaining = words.subList(i, words.size).joinToString(" ")
                        lines.add(ellipsize(remaining, paint, maxWidth))
                        return lines
                    }
                }
                current = word
            }
        }
        if (current.isNotEmpty()) lines.add(ellipsize(current, paint, maxWidth))
        return lines.take(maxLines).ifEmpty { listOf("") }
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
