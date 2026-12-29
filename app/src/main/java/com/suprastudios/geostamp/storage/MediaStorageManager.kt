package com.suprastudios.geostamp.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.suprastudios.geostamp.location.OnlineGeoHelper
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.watermark.StampRenderer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ImportedExifInfo(
    val latitude: Double?,
    val longitude: Double?,
    val altitude: Double?,
    val timestampMs: Long?,
    val placeName: String?
)

data class SavedPhotoResult(
    val uri: Uri,
    val sizeKb: Int,
    val sceneLabel: String? = null
)

object MediaStorageManager {

    private const val ALBUM_SUBDIR = "GeoStamp"

    fun buildMediaFilename(prefix: String, ext: String, timestampMs: Long, batchIndex: Int? = null): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        val suffix = batchIndex?.let { String.format(Locale.US, "_%02d", it) } ?: ""
        return "${prefix}_${sdf.format(Date(timestampMs))}$suffix.$ext"
    }

    fun buildLocationForMetadata(meta: StampMetadata): Location? {
        if (!meta.hasFix && meta.sourceMode != CoordSourceMode.MANUAL) return null
        return Location("geostamp").apply {
            latitude = meta.latitude
            longitude = meta.longitude
            meta.altitudeMeters?.let { altitude = it }
            time = meta.effectiveTimestampMs()
        }
    }

    fun loadGalleryThumbnail(context: Context, uri: Uri, maxEdge: Int = 160): Bitmap? {
        return decodePreviewBitmap(context, uri, maxEdge = maxEdge)
    }

    fun readExifFromUri(context: Context, uri: Uri): ImportedExifInfo {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val latLong = exif.latLong
                val alt = exif.getAltitude(Double.NaN).takeIf { it.isFinite() }
                val dtRaw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                val ts = dtRaw?.let { raw ->
                    runCatching {
                        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(raw)?.time
                    }.getOrNull()
                }
                val place = exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION)
                    ?.takeIf { it.isNotBlank() }
                    ?: exif.getAttribute(ExifInterface.TAG_USER_COMMENT)?.takeIf { it.isNotBlank() }

                ImportedExifInfo(
                    latitude = latLong?.getOrNull(0),
                    longitude = latLong?.getOrNull(1),
                    altitude = alt,
                    timestampMs = ts,
                    placeName = place?.let { StampMetadata.sanitizePlaceName(it) }
                )
            }
        }.getOrNull() ?: ImportedExifInfo(null, null, null, null, null)
    }

    fun decodePreviewBitmap(context: Context, uri: Uri, maxEdge: Int = 1440): Bitmap? {
        return runCatching {
            val orientation = context.contentResolver.openInputStream(uri)?.use { s ->
                ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { s ->
                BitmapFactory.decodeStream(s, null, bounds)
            }
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest > 0 && longest / sample > maxEdge) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use { s ->
                BitmapFactory.decodeStream(s, null, opts)
            } ?: return null

            val upright = applyExifOrientation(decoded, orientation)
            if (upright !== decoded) decoded.recycle()
            upright
        }.getOrNull()
    }

    fun saveStampedImportedPhoto(
        context: Context,
        sourceUri: Uri,
        meta: StampMetadata,
        batchIndex: Int? = null
    ): SavedPhotoResult? {
        val orientation = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { s ->
                ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { s ->
                BitmapFactory.decodeStream(s, null, bounds)
            }
        }
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest > 0 && longest / sample > 6000) {
            sample *= 2
        }

        val decoded = runCatching {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            context.contentResolver.openInputStream(sourceUri)?.use { s ->
                BitmapFactory.decodeStream(s, null, opts)
            }
        }.getOrNull() ?: return null

        val upright = applyExifOrientation(decoded, orientation)
        if (upright !== decoded) decoded.recycle()

        return try {
            encodeAndSaveUpright(context, upright, "GEO_IMP", meta, batchIndex)
        } finally {
            if (!upright.isRecycled) upright.recycle()
        }
    }

    fun saveStampedPhoto(
        context: Context,
        rawJpegBytes: ByteArray,
        meta: StampMetadata
    ): SavedPhotoResult? {
        val ts = meta.effectiveTimestampMs()

        if (meta.saveCleanCopy) {
            saveImageBytesWithExif(
                context = context,
                imageBytes = rawJpegBytes,
                displayName = buildMediaFilename("GEO_CLEAN", "jpg", ts),
                mimeType = "image/jpeg",
                meta = meta
            )
        }

        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(rawJpegBytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val decoded = BitmapFactory.decodeByteArray(rawJpegBytes, 0, rawJpegBytes.size) ?: return null
        val upright = applyExifOrientation(decoded, orientation)
        if (upright !== decoded) decoded.recycle()

        return try {
            encodeAndSaveUpright(context, upright, "GEO", meta, null)
        } finally {
            if (!upright.isRecycled) upright.recycle()
        }
    }

    private fun encodeAndSaveUpright(
        context: Context,
        upright: Bitmap,
        prefix: String,
        meta: StampMetadata,
        batchIndex: Int?
    ): SavedPhotoResult? {
        val ts = meta.effectiveTimestampMs()
        // Ensure real satellite/street map tile is fetched/cached before drawing stamp (100% parity!)
        val mapTile = OnlineGeoHelper.fetchMapTile(
            context = context,
            lat = meta.latitude,
            lon = meta.longitude,
            mode = meta.mapTileMode,
            onlineAllowed = meta.enableOnlineMaps
        )

        val targetKb = meta.targetSizeKb
        if (targetKb != null && targetKb >= 50) {
            val compressed = SmartImageCompressor.compressWithStamp(context, upright, meta, targetKb, mapTile)
            val uri = saveImageBytesWithExif(
                context = context,
                imageBytes = compressed.bytes,
                displayName = buildMediaFilename(prefix, "jpg", ts, batchIndex),
                mimeType = "image/jpeg",
                meta = meta
            ) ?: return null
            return SavedPhotoResult(uri, maxOf(1, compressed.bytes.size / 1024), compressed.sceneLabel)
        }

        val mutable = if (upright.isMutable && upright.config == Bitmap.Config.ARGB_8888) {
            upright
        } else {
            upright.copy(Bitmap.Config.ARGB_8888, true)
        }
        try {
            var aiLabel: String? = null
            if (meta.aiEnhanceEnabled && maxOf(mutable.width, mutable.height) <= 4608) {
                val profile = AiQualityEngine.analyzeScene(context, mutable, null)
                val enhanced = Bitmap.createBitmap(mutable.width, mutable.height, Bitmap.Config.ARGB_8888)
                val ok = VisionBridge.processAiEnhance(
                    src = mutable,
                    dst = enhanced,
                    clarityStrength = profile.clarityStrength * 0.75f,
                    claheStrength = profile.claheStrength * 0.85f,
                    denoiseStrength = profile.denoiseStrength * 0.65f
                )
                if (ok >= 0f) {
                    Canvas(mutable).drawBitmap(enhanced, 0f, 0f, null)
                    aiLabel = profile.sceneLabel
                }
                enhanced.recycle()
            }

            val canvas = Canvas(mutable)
            StampRenderer.drawStamp(canvas, mutable.width, mutable.height, meta, mapTile)
            val outStream = ByteArrayOutputStream()
            val isPng = meta.losslessPng
            if (isPng) {
                mutable.compress(Bitmap.CompressFormat.PNG, 100, outStream)
            } else {
                mutable.compress(Bitmap.CompressFormat.JPEG, 98, outStream)
            }
            val bytes = outStream.toByteArray()
            val uri = saveImageBytesWithExif(
                context = context,
                imageBytes = bytes,
                displayName = buildMediaFilename(prefix, if (isPng) "png" else "jpg", ts, batchIndex),
                mimeType = if (isPng) "image/png" else "image/jpeg",
                meta = meta
            ) ?: return null
            return SavedPhotoResult(uri, maxOf(1, bytes.size / 1024), aiLabel)
        } finally {
            if (mutable !== upright && !mutable.isRecycled) mutable.recycle()
        }
    }

    private fun saveImageBytesWithExif(
        context: Context,
        imageBytes: ByteArray,
        displayName: String,
        mimeType: String,
        meta: StampMetadata
    ): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$ALBUM_SUBDIR")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { os ->
                os.write(imageBytes)
                os.flush()
            }

            if (mimeType == "image/jpeg") {
                resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    val exif = ExifInterface(pfd.fileDescriptor)
                    exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                    val dt = meta.formattedExifDateTime()
                    val offset = meta.formattedExifOffset()
                    exif.setAttribute(ExifInterface.TAG_DATETIME, dt)
                    exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, dt)
                    exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, dt)
                    exif.setAttribute(ExifInterface.TAG_OFFSET_TIME, offset)
                    exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offset)
                    exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_DIGITIZED, offset)
                    val place = meta.displayPlace()
                    val note = meta.projectNote.trim()
                    if (place.isNotEmpty()) {
                        exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, place)
                        val comment = if (note.isNotEmpty()) "$place | $note" else place
                        exif.setAttribute(ExifInterface.TAG_USER_COMMENT, comment)
                    }
                    buildLocationForMetadata(meta)?.let { loc ->
                        exif.setGpsInfo(loc)
                    }
                    exif.saveAttributes()
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, publish, null, null)
            }
            uri
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            null
        }
    }

    fun exportOfflinePdfReport(
        context: Context,
        photoUris: List<Uri>,
        meta: StampMetadata
    ): Uri? {
        if (photoUris.isEmpty()) return null
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        val margin = 36f

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111214")
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4B5563")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val accentPaint = Paint().apply { color = Color.parseColor("#E84A27") }

        val chunks = photoUris.chunked(2)
        chunks.forEachIndexed { pageIdx, pair ->
            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageIdx + 1).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            canvas.drawText("GeoStamp Field Report — ${meta.displayPlace()}", margin, 42f, headerPaint)
            canvas.drawText(
                "Generated ${meta.formattedDateTime()}  ·  Page ${pageIdx + 1}/${chunks.size}",
                margin, 58f, subPaint
            )
            canvas.drawRect(margin, 66f, pageW - margin, 68f, accentPaint)

            val slotH = 345f
            pair.forEachIndexed { slotIdx, uri ->
                val top = 84f + slotIdx * (slotH + 20f)
                val bmp = decodePreviewBitmap(context, uri, maxEdge = 1000)
                if (bmp != null) {
                    val maxW = pageW - margin * 2f
                    val maxImgH = slotH - 36f
                    val scale = minOf(maxW / bmp.width.toFloat(), maxImgH / bmp.height.toFloat())
                    val dw = bmp.width * scale
                    val dh = bmp.height * scale
                    val left = margin + (maxW - dw) / 2f
                    canvas.drawBitmap(bmp, null, RectF(left, top, left + dw, top + dh), null)
                    bmp.recycle()

                    val exif = readExifFromUri(context, uri)
                    val coordStr = if (exif.latitude != null && exif.longitude != null) {
                        String.format(Locale.US, "GPS: %.6f, %.6f", exif.latitude, exif.longitude)
                    } else {
                        "GPS: ${meta.formattedCoordLine()}"
                    }
                    val caption = "${exif.placeName ?: meta.displayPlace()}  ·  $coordStr"
                    canvas.drawText(caption.take(86), margin, top + dh + 18f, subPaint)
                }
            }
            doc.finishPage(page)
        }

        val fileName = buildMediaFilename("GeoStamp_Report", "pdf", System.currentTimeMillis())
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$ALBUM_SUBDIR")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
                resolver.openOutputStream(uri)?.use { os -> doc.writeTo(os) }
                resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
                uri
            } else {
                val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
                Uri.fromFile(outFile)
            }
        } catch (_: Throwable) {
            null
        } finally {
            doc.close()
        }
    }

    fun buildVideoContentValues(timestampMs: Long): ContentValues {
        return ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, buildMediaFilename("GEOVID", "mp4", timestampMs))
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$ALBUM_SUBDIR")
            }
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
