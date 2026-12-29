package com.suprastudios.geostamp.watermark

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.suprastudios.geostamp.location.OnlineGeoHelper
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.MapTileMode
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.model.StampStyle
import java.util.Locale

object StampRenderer {

    private var cachedQrText: String = ""
    private var cachedQrMatrix: com.google.zxing.common.BitMatrix? = null

    fun drawStamp(
        canvas: Canvas,
        width: Int,
        height: Int,
        meta: StampMetadata,
        mapBitmap: Bitmap? = null
    ) {
        if (width <= 0 || height <= 0) return
        val resolvedMap = mapBitmap
            ?: if (meta.enableOnlineMaps && meta.mapTileMode != MapTileMode.OFFLINE) {
                OnlineGeoHelper.getCachedMapTile(meta.latitude, meta.longitude, meta.mapTileMode)
            } else {
                null
            }
        when (meta.style) {
            StampStyle.STANDARD_PILL -> drawSplitGpsCard(canvas, width, height, meta, resolvedMap)
            StampStyle.EDITORIAL_STRIP -> drawEditorialStrip(canvas, width, height, meta)
            StampStyle.COMPACT_CORNER -> drawCompactCorner(canvas, width, height, meta)
        }
    }

    /**
     * Authentic Split Dual-Card GPS Overlay (100% parity across Live Preview, Photos, Video & Imports):
     * Left: Standalone rounded real satellite/street map tile (or crisp dark cartographic radar offline)
     *       with live blue directional compass FOV cone & sculpted red teardrop pin.
     * Right: Smoky translucent glass card with bold City/State/Country + Flag, 2-line full address,
     *        Lat/Long (or DMS/UTM), full weekday timestamp, and Note line.
     */
    private fun drawSplitGpsCard(
        canvas: Canvas,
        w: Int,
        h: Int,
        meta: StampMetadata,
        mapBitmap: Bitmap?
    ) {
        val unit = minOf(w, h).toFloat()
        val margin = unit * 0.024f
        val gap = unit * 0.014f
        val isLandscape = w > h
        val totalW = if (isLandscape) minOf(w - margin * 2f, unit * 1.48f) else (w - margin * 2f)
        val radius = unit * 0.024f
        val padX = unit * 0.024f
        val padY = unit * 0.018f

        val titleSize = unit * 0.036f
        val addrSize = unit * 0.0225f
        val bodySize = unit * 0.0235f
        val subSize = unit * 0.0215f
        val lineGap = unit * 0.0075f

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(2f, 0f, 1f, Color.argb(140, 0, 0, 0))
        }
        val addrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E6EBF2")
            textSize = addrSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F4F8")
            textSize = bodySize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D8DFE9")
            textSize = subSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val qrSize = if (meta.showQrCode) unit * 0.14f else 0f
        val approxMapW = unit * 0.245f
        val rightCardW = (totalW - approxMapW - gap).coerceAtLeast(unit * 0.48f)
        val maxTextW = (rightCardW - padX * 2f - if (meta.showQrCode) qrSize + padX * 0.6f else 0f)
            .coerceAtLeast(unit * 0.30f)

        val placeLine = ellipsize(meta.displayPlace(), titlePaint, maxTextW)
        val addrRaw = meta.displayAddressText()
        val addrLines = if (addrRaw.isNotEmpty()) wrapText(addrRaw, addrPaint, maxTextW, maxLines = 2) else emptyList()
        val coordLine = meta.formattedCoordLine()
        val badge = if (meta.showManualBadge && (meta.sourceMode == CoordSourceMode.MANUAL || meta.useCustomTime)) " [MANUAL]" else ""
        val dateLine = "${meta.formattedDateTime()}$badge"
        val noteLine = if (meta.projectNote.isNotBlank()) {
            "Note : ${meta.projectNote.trim()}"
        } else {
            "Note : Captured by GeoStamp"
        }

        val textH = titleSize +
            (if (addrLines.isNotEmpty()) addrLines.size * (addrSize + lineGap) else 0f) +
            (bodySize + lineGap) +
            (subSize + lineGap) +
            (subSize + lineGap) +
            (lineGap * 0.4f)

        val cardH = maxOf(unit * 0.235f, qrSize + padY * 2f, textH + padY * 2f)
        val mapW = cardH.coerceAtMost(totalW * 0.27f)

        val left = if (isLandscape) margin else (w - totalW) / 2f
        val top = h - margin - cardH
        val bottom = top + cardH

        // 1. Left Standalone Rounded Map Tile (Real Satellite/Street or Crisp Offline Radar)
        val mapRect = RectF(left, top, left + mapW, bottom)
        drawMapTileCard(canvas, mapRect, radius, unit, meta, mapBitmap)

        // 2. Right Smoky Translucent Glass Telemetry Card
        val rightLeft = mapRect.right + gap
        val rightRight = left + totalW
        val infoRect = RectF(rightLeft, top, rightRight, bottom)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(184, 12, 15, 20)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(52, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.1f, unit * 0.0016f)
        }
        canvas.drawRoundRect(infoRect, radius, radius, bgPaint)
        canvas.drawRoundRect(infoRect, radius, radius, borderPaint)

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

        var curY = top + padY + titleSize * 0.90f
        canvas.drawText(ellipsize(placeLine, titlePaint, textW), tx, curY, titlePaint)

        addrLines.forEach { line ->
            curY += addrSize + lineGap
            canvas.drawText(ellipsize(line, addrPaint, textW), tx, curY, addrPaint)
        }

        curY += bodySize + lineGap
        canvas.drawText(ellipsize(coordLine, bodyPaint, textW), tx, curY, bodyPaint)

        curY += subSize + lineGap
        canvas.drawText(ellipsize(dateLine, subPaint, textW), tx, curY, subPaint)

        curY += subSize + lineGap
        canvas.drawText(ellipsize(noteLine, subPaint, textW), tx, curY, subPaint)
    }

    private fun drawMapTileCard(
        canvas: Canvas,
        rect: RectF,
        radius: Float,
        unit: Float,
        meta: StampMetadata,
        mapBitmap: Bitmap?
    ) {
        canvas.save()
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        val hasRealTile = mapBitmap != null && !mapBitmap.isRecycled
        if (hasRealTile && mapBitmap != null) {
            val srcRect = Rect(0, 0, mapBitmap.width, mapBitmap.height)
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(mapBitmap, srcRect, rect, bmpPaint)
            // Subtle bottom vignette for crisp badge legibility
            val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(65, 0, 0, 0) }
            canvas.drawRect(rect.left, rect.bottom - rect.height() * 0.24f, rect.right, rect.bottom, vig)
        } else {
            // Crisp dark cartographic radar grid (clean, honest offline fallback)
            canvas.drawRect(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#131C26") })
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(38, 130, 175, 220)
                strokeWidth = maxOf(1f, unit * 0.0014f)
            }
            val step = rect.width() / 4f
            for (i in 1..3) {
                canvas.drawLine(rect.left + step * i, rect.top, rect.left + step * i, rect.bottom, gridPaint)
                canvas.drawLine(rect.left, rect.top + step * i, rect.right, rect.top + step * i, gridPaint)
            }
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(56, 88, 166, 255)
                style = Paint.Style.STROKE
                strokeWidth = maxOf(1.1f, unit * 0.0016f)
            }
            val cx = rect.centerX()
            val cy = rect.centerY()
            canvas.drawCircle(cx, cy, rect.width() * 0.22f, ringPaint)
            canvas.drawCircle(cx, cy, rect.width() * 0.40f, ringPaint)
        }

        // Live Compass Directional FOV Cone (blue translucent beam)
        val cx = rect.centerX()
        val cy = rect.centerY()
        val coneR = rect.width() * 0.36f
        val heading = (meta.bearingDegrees ?: 145f) - 90f
        val conePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(122, 42, 133, 255)
            style = Paint.Style.FILL
        }
        canvas.drawArc(
            RectF(cx - coneR, cy - coneR, cx + coneR, cy + coneR),
            heading - 26f,
            52f,
            true,
            conePaint
        )

        // Authentic Sculpted Red Teardrop Map Pin centered directly on (cx, cy)
        val pinR = rect.width() * 0.115f
        val pinCy = cy - pinR * 1.25f
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(115, 0, 0, 0) }
        canvas.drawOval(RectF(cx - pinR * 0.72f, cy - pinR * 0.24f, cx + pinR * 0.72f, cy + pinR * 0.24f), shadow)

        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EA3A2D") }
        val tail = Path().apply {
            moveTo(cx - pinR * 0.86f, pinCy + pinR * 0.36f)
            lineTo(cx, cy)
            lineTo(cx + pinR * 0.86f, pinCy + pinR * 0.36f)
            close()
        }
        canvas.drawPath(tail, pinPaint)
        canvas.drawCircle(cx, pinCy, pinR, pinPaint)
        canvas.drawCircle(cx, pinCy, pinR * 0.36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#6B120C") })

        // Clean bottom-left source label
        val tagText = when {
            hasRealTile && meta.mapTileMode == MapTileMode.SATELLITE -> "GeoStamp"
            hasRealTile && meta.mapTileMode == MapTileMode.STREET -> "OSM Map"
            else -> "GPS Radar"
        }
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = rect.width() * 0.115f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(4f, 0f, 1.5f, Color.argb(220, 0, 0, 0))
        }
        canvas.drawText(tagText, rect.left + rect.width() * 0.08f, rect.bottom - rect.height() * 0.08f, badgePaint)
        canvas.restore()

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(85, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.1f, unit * 0.0016f)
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
        val padY = unit * 0.022f
        val titleSize = unit * 0.032f
        val monoSize = unit * 0.022f
        val addr = meta.displayAddressText()
        val extraLine = if (addr.isNotEmpty()) monoSize + unit * 0.01f else 0f
        val stripHeight = titleSize + monoSize * 2f + extraLine + padY * 2.8f

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(224, 12, 13, 15) }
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
        if (addr.isNotEmpty()) {
            y += monoSize + unit * 0.01f
            canvas.drawText(ellipsize(addr, monoPaint, maxW), padX, y, monoPaint)
        }
        y += monoSize + unit * 0.01f
        canvas.drawText(ellipsize(meta.formattedCoordLine(), monoPaint, maxW), padX, y, monoPaint)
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
