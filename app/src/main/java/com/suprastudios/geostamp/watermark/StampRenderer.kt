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

object StampRenderer {

    private var cachedQrText: String = ""
    private var cachedQrMatrix: com.google.zxing.common.BitMatrix? = null

    fun drawStamp(canvas: Canvas, width: Int, height: Int, meta: StampMetadata) {
        if (width <= 0 || height <= 0) return
        when (meta.style) {
            StampStyle.STANDARD_PILL -> drawStandardGpsPill(canvas, width, height, meta)
            StampStyle.EDITORIAL_STRIP -> drawEditorialStrip(canvas, width, height, meta)
            StampStyle.COMPACT_CORNER -> drawCompactCorner(canvas, width, height, meta)
        }
    }

    private fun drawStandardGpsPill(canvas: Canvas, w: Int, h: Int, meta: StampMetadata) {
        val unit = minOf(w, h).toFloat()
        val margin = unit * 0.034f
        val isLandscape = w > h
        val maxCardW = if (isLandscape) minOf(w - margin * 2f, unit * 1.22f) else (w - margin * 2f)
        val pad = unit * 0.024f
        val mapSize = unit * 0.172f
        val qrSize = if (meta.showQrCode) unit * 0.135f else 0f
        val radius = unit * 0.030f

        val titleSize = unit * 0.032f
        val coordSize = unit * 0.023f
        val subSize = unit * 0.0205f
        val lineGap = unit * 0.0095f

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = titleSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val coordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#ECEFF4")
            textSize = coordSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B8C1CF")
            textSize = subSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FDE68A")
            textSize = subSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E84A27")
            textSize = subSize * 0.88f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        val left = if (isLandscape) margin else (w - maxCardW) / 2f
        val right = left + maxCardW
        val textX = left + pad + mapSize + (pad * 0.85f)
        val rightTextBound = if (meta.showQrCode) (right - pad - qrSize - pad * 0.6f) else (right - pad)
        val maxTextWidth = (rightTextBound - textX).coerceAtLeast(unit * 0.25f)

        val placeLines = wrapText(meta.displayPlace(), titlePaint, maxTextWidth, maxLines = 2)
        val extraMetrics = buildExtraMetricsLine(meta)
        val noteLine = meta.projectNote.trim()

        val placeHeight = placeLines.size * titleSize + (placeLines.size - 1) * (lineGap * 0.65f)
        val textBlockHeight = placeHeight +
            lineGap + coordSize +
            (if (extraMetrics.isNotEmpty()) lineGap + subSize else 0f) +
            (if (noteLine.isNotEmpty()) lineGap + subSize else 0f) +
            lineGap + subSize + (lineGap * 0.4f)

        val cardHeight = maxOf(mapSize, qrSize, textBlockHeight) + (pad * 2f)
        val top = h - margin - cardHeight
        val bottom = top + cardHeight
        val cardRect = RectF(left, top, right, bottom)

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 0, 0, 0)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(
            RectF(left, top + unit * 0.006f, right, bottom + unit * 0.006f),
            radius, radius, shadowPaint
        )

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(214, 13, 16, 21)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.5f, unit * 0.0022f)
        }
        canvas.drawRoundRect(cardRect, radius, radius, bgPaint)
        canvas.drawRoundRect(cardRect, radius, radius, borderPaint)

        // Left offline vector map tile
        val mapLeft = left + pad
        val mapTop = top + (cardHeight - mapSize) / 2f
        drawOfflineMapTile(canvas, RectF(mapLeft, mapTop, mapLeft + mapSize, mapTop + mapSize), radius * 0.58f, unit)

        // Optional right scannable offline Location QR Code
        if (meta.showQrCode) {
            val qrLeft = right - pad - qrSize
            val qrTop = top + (cardHeight - qrSize) / 2f
            drawOfflineQrCode(canvas, RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize), meta.geoUri(), radius * 0.35f)
        }

        // Center text column
        var curY = top + pad + titleSize * 0.90f
        placeLines.forEachIndexed { idx, line ->
            if (idx > 0) curY += titleSize + (lineGap * 0.65f)
            canvas.drawText(line, textX, curY, titlePaint)
        }

        curY += coordSize + lineGap
        canvas.drawText(ellipsize(meta.formattedCoordLine(), coordPaint, maxTextWidth), textX, curY, coordPaint)

        if (extraMetrics.isNotEmpty()) {
            curY += subSize + lineGap
            canvas.drawText(ellipsize(extraMetrics, subPaint, maxTextWidth), textX, curY, subPaint)
        }

        if (noteLine.isNotEmpty()) {
            curY += subSize + lineGap
            canvas.drawText(ellipsize(noteLine, notePaint, maxTextWidth), textX, curY, notePaint)
        }

        curY += subSize + lineGap
        val badge = if (meta.showManualBadge && (meta.sourceMode == CoordSourceMode.MANUAL || meta.useCustomTime)) {
            "  [MANUAL]"
        } else {
            ""
        }
        val dateLine = "${meta.formattedDateTime()}$badge"
        val brandText = "GeoStamp"
        val brandW = brandPaint.measureText(brandText)
        val dateMaxW = (maxTextWidth - brandW - pad * 0.45f).coerceAtLeast(maxTextWidth * 0.60f)
        canvas.drawText(ellipsize(dateLine, subPaint, dateMaxW), textX, curY, subPaint)
        canvas.drawText(brandText, rightTextBound - brandW, curY, brandPaint)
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

    private fun drawOfflineMapTile(canvas: Canvas, rect: RectF, radius: Float, unit: Float) {
        val tileBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D2631")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, radius, radius, tileBg)

        canvas.save()
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        val parkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#213831")
            style = Paint.Style.FILL
        }
        canvas.drawRect(
            rect.left + rect.width() * 0.08f,
            rect.top + rect.height() * 0.12f,
            rect.left + rect.width() * 0.44f,
            rect.top + rect.height() * 0.48f,
            parkPaint
        )

        val waterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E3A52")
            style = Paint.Style.STROKE
            strokeWidth = rect.width() * 0.085f
            strokeCap = Paint.Cap.ROUND
        }
        val river = Path().apply {
            moveTo(rect.left - rect.width() * 0.05f, rect.bottom * 0.85f)
            quadTo(rect.centerX(), rect.bottom - rect.height() * 0.12f, rect.right + rect.width() * 0.05f, rect.top + rect.height() * 0.42f)
        }
        canvas.drawPath(river, waterPaint)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2E3B4C")
            strokeWidth = maxOf(1.2f, unit * 0.002f)
        }
        val step = rect.width() / 4f
        for (i in 1..3) {
            canvas.drawLine(rect.left + step * i, rect.top, rect.left + step * i, rect.bottom, gridPaint)
            canvas.drawLine(rect.left, rect.top + step * i, rect.right, rect.top + step * i, gridPaint)
        }

        val roadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5B70")
            strokeWidth = maxOf(2.4f, unit * 0.0046f)
        }
        canvas.drawLine(rect.left, rect.bottom - step * 1.05f, rect.right, rect.top + step * 1.05f, roadPaint)

        val cx = rect.centerX()
        val cy = rect.centerY() - rect.height() * 0.05f
        val pinR = rect.width() * 0.135f

        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 232, 74, 39)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy + pinR * 0.9f, pinR * 1.45f, haloPaint)

        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E84A27")
            style = Paint.Style.FILL
        }
        val pinTail = Path().apply {
            moveTo(cx - pinR * 0.82f, cy + pinR * 0.42f)
            lineTo(cx, cy + pinR * 1.95f)
            lineTo(cx + pinR * 0.82f, cy + pinR * 0.42f)
            close()
        }
        canvas.drawPath(pinTail, pinPaint)
        canvas.drawCircle(cx, cy, pinR, pinPaint)

        val innerDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(cx, cy, pinR * 0.38f, innerDot)

        val nPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#C2CCD9")
            textSize = rect.width() * 0.145f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("N", rect.right - rect.width() * 0.21f, rect.top + rect.height() * 0.21f, nPaint)

        val tagBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(175, 11, 14, 18) }
        val tagH = rect.height() * 0.19f
        canvas.drawRect(rect.left, rect.bottom - tagH, rect.right, rect.bottom, tagBg)
        val gpsText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE3EE")
            textSize = rect.width() * 0.115f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("OFFLINE GPS", rect.centerX(), rect.bottom - tagH * 0.26f, gpsText)
        canvas.restore()

        val tileStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(85, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = maxOf(1.2f, unit * 0.0018f)
        }
        canvas.drawRoundRect(rect, radius, radius, tileStroke)
    }

    private fun drawEditorialStrip(canvas: Canvas, w: Int, h: Int, meta: StampMetadata) {
        val unit = minOf(w, h).toFloat()
        val padX = unit * 0.04f
        val padY = unit * 0.025f
        val titleSize = unit * 0.032f
        val monoSize = unit * 0.0225f
        val stripHeight = titleSize + monoSize * 2f + padY * 2.8f

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(232, 12, 13, 15) }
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
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        val maxW = w - padX * 2f
        var y = top + padY + titleSize * 0.9f
        canvas.drawText(ellipsize(meta.displayPlace(), titlePaint, maxW), padX, y, titlePaint)
        y += monoSize + unit * 0.01f
        val coord = meta.formattedCoordLine() +
            buildExtraMetricsLine(meta).let { if (it.isNotEmpty()) "   $it" else "" }
        canvas.drawText(ellipsize(coord, monoPaint, maxW), padX, y, monoPaint)
        y += monoSize + unit * 0.01f
        val suffix = if (meta.showManualBadge && (meta.sourceMode == CoordSourceMode.MANUAL || meta.useCustomTime)) "  [MANUAL]" else ""
        canvas.drawText(ellipsize("${meta.formattedDateTime()}$suffix", monoPaint, maxW), padX, y, monoPaint)
    }

    private fun drawCompactCorner(canvas: Canvas, w: Int, h: Int, meta: StampMetadata) {
        val unit = minOf(w, h).toFloat()
        val margin = unit * 0.036f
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
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        val maxTextW = (w * 0.72f)
        val l1 = ellipsize(meta.displayPlace(), titlePaint, maxTextW)
        val l2 = ellipsize(meta.formattedCoordLine(), subPaint, maxTextW)
        val l3 = ellipsize(meta.formattedDateTime(), subPaint, maxTextW)

        val boxW = maxOf(titlePaint.measureText(l1), subPaint.measureText(l2), subPaint.measureText(l3)) + pad * 2f
        val gap = unit * 0.008f
        val boxH = titleSize + subSize * 2f + gap * 2f + pad * 2f

        val rect = RectF(margin, h - margin - boxH, margin + boxW, h - margin)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(195, 12, 14, 18) }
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
        return parts.joinToString("  ·  ")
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
