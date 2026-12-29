package com.suprastudios.geostamp.storage

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.StampMetadata
import com.suprastudios.geostamp.watermark.StampRenderer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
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

object MediaStorageManager {

    private const val ALBUM_SUBDIR = "GeoStamp"

    fun buildMediaFilename(prefix: String, ext: String, timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        return "${prefix}_${sdf.format(Date(timestampMs))}.$ext"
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
        meta: StampMetadata
    ): Uri? {
        val orientation = runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { s ->
                ExifInterface(s).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        // Guard against OOM on 50MP+ imports while keeping crisp full-res up to 4096px
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            context.contentResolver.openInputStream(sourceUri)?.use { s ->
                BitmapFactory.decodeStream(s, null, bounds)
            }
        }
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest > 0 && longest / sample > 4096) {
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

        val mutable = if (upright.isMutable) {
            upright
        } else {
            val copy = upright.copy(Bitmap.Config.ARGB_8888, true)
            upright.recycle()
            copy
        }

        val canvas = Canvas(mutable)
        StampRenderer.drawStamp(canvas, mutable.width, mutable.height, meta)

        val outStream = ByteArrayOutputStream()
        mutable.compress(Bitmap.CompressFormat.JPEG, 94, outStream)
        mutable.recycle()

        return saveJpegBytesWithExif(
            context = context,
            jpegBytes = outStream.toByteArray(),
            displayName = buildMediaFilename("GEO_IMP", "jpg", meta.effectiveTimestampMs()),
            meta = meta
        )
    }

    fun saveStampedPhoto(
        context: Context,
        rawJpegBytes: ByteArray,
        meta: StampMetadata
    ): Uri? {
        val ts = meta.effectiveTimestampMs()

        // Optional clean unstamped original
        if (meta.saveCleanCopy) {
            saveJpegBytesWithExif(
                context = context,
                jpegBytes = rawJpegBytes,
                displayName = buildMediaFilename("GEO_CLEAN", "jpg", ts),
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

        val mutable = if (upright.isMutable) {
            upright
        } else {
            val copy = upright.copy(Bitmap.Config.ARGB_8888, true)
            upright.recycle()
            copy
        }

        val canvas = Canvas(mutable)
        StampRenderer.drawStamp(canvas, mutable.width, mutable.height, meta)

        val outStream = ByteArrayOutputStream()
        mutable.compress(Bitmap.CompressFormat.JPEG, 94, outStream)
        mutable.recycle()

        return saveJpegBytesWithExif(
            context = context,
            jpegBytes = outStream.toByteArray(),
            displayName = buildMediaFilename("GEO", "jpg", ts),
            meta = meta
        )
    }

    private fun saveJpegBytesWithExif(
        context: Context,
        jpegBytes: ByteArray,
        displayName: String,
        meta: StampMetadata
    ): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_DCIM}/$ALBUM_SUBDIR")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(uri)?.use { os ->
                os.write(jpegBytes)
                os.flush()
            }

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
                if (place.isNotEmpty()) {
                    exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, place)
                    exif.setAttribute(ExifInterface.TAG_USER_COMMENT, place)
                }
                buildLocationForMetadata(meta)?.let { loc ->
                    exif.setGpsInfo(loc)
                }
                exif.saveAttributes()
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
