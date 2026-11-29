package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.model.MediaType
import com.example.data.model.ProcessedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object MediaProcessor {
    private const val MAX_DIMENSION_PX = 520
    private const val MAX_PAYLOAD_BYTES = 95_000 // ~127k Base64 chars, well inside Firestore 1MB doc cap
    private const val IMAGE_UPLOAD_MAX_DIMENSION_PX = 1440
    private const val IMAGE_UPLOAD_MAX_BYTES = 450_000
    private const val MAX_DOCUMENT_BYTES = 15L * 1024L * 1024L

    private const val MIME_PDF = "application/pdf"
    private const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private const val MIME_DOC = "application/msword"

    suspend fun processPickedMedia(context: Context, uri: Uri): Result<ProcessedMedia> =
        withContext(Dispatchers.IO) {
            try {
                val mimeType = context.contentResolver.getType(uri).orEmpty()
                if (mimeType.startsWith("video/")) {
                    processVideo(context, uri)
                } else {
                    processImage(context, uri)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun processPickedImage(context: Context, uri: Uri): Result<ProcessedMedia> =
        withContext(Dispatchers.IO) {
            try {
                processImage(context, uri)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun processPickedDocument(context: Context, uri: Uri): Result<ProcessedMedia> =
        withContext(Dispatchers.IO) {
            try {
                val rawName = queryDisplayName(context, uri)
                val resolverMime = context.contentResolver.getType(uri).orEmpty().lowercase()
                val lowerName = rawName.lowercase()

                val (resolvedMime, ext, badge) = when {
                    resolverMime == MIME_PDF || lowerName.endsWith(".pdf") ->
                        Triple(MIME_PDF, "pdf", "PDF")
                    resolverMime == MIME_DOCX || lowerName.endsWith(".docx") ->
                        Triple(MIME_DOCX, "docx", "DOCX")
                    resolverMime == MIME_DOC || lowerName.endsWith(".doc") ->
                        Triple(MIME_DOC, "doc", "DOC")
                    else -> return@withContext Result.failure(
                        IllegalArgumentException("يرجى اختيار ملف PDF أو Word (.docx / .doc) فقط.")
                    )
                }

                val safeDisplayName = rawName
                    .ifBlank { "document.$ext" }
                    .let { name ->
                        if (name.contains('.')) name else "$name.$ext"
                    }
                    .take(140)

                val cacheDir = File(context.cacheDir, "rawj_docs").apply { mkdirs() }
                val cachedFile = File(cacheDir, "doc_${System.currentTimeMillis()}.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(cachedFile).use { output ->
                        val buffer = ByteArray(8192)
                        var totalRead = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalRead += read
                            if (totalRead > MAX_DOCUMENT_BYTES) {
                                cachedFile.delete()
                                return@withContext Result.failure(
                                    IllegalArgumentException("حجم المستند يتجاوز الحد الأقصى المسموح (15 ميجابايت).")
                                )
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: return@withContext Result.failure(IllegalStateException("تعذر قراءة ملف المستند المختار"))

                val sizeBytes = cachedFile.length()
                if (sizeBytes <= 0L) {
                    cachedFile.delete()
                    return@withContext Result.failure(IllegalArgumentException("الملف المختار فارغ ولا يمكن إرساله."))
                }

                val sizeLabel = if (sizeBytes >= 1_048_576L) {
                    String.format(java.util.Locale("ar"), "$badge • %.1f ميجابايت", sizeBytes / 1_048_576.0)
                } else {
                    "$badge • ${max(1L, sizeBytes / 1024L)} كيلوبايت"
                }

                Result.success(
                    ProcessedMedia(
                        mediaType = MediaType.DOCUMENT,
                        payloadBase64 = "",
                        width = 0,
                        height = 0,
                        durationMs = 0L,
                        sizeLabel = sizeLabel.take(80),
                        localMediaUri = Uri.fromFile(cachedFile).toString(),
                        fileName = safeDisplayName,
                        mimeType = resolvedMime
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx).orEmpty().trim()
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
    }

    private fun processImage(context: Context, uri: Uri): Result<ProcessedMedia> {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth.coerceAtLeast(1)
        val origH = boundsOpts.outHeight.coerceAtLeast(1)
        var sampleSize = 1
        while (origW / sampleSize > IMAGE_UPLOAD_MAX_DIMENSION_PX * 2 ||
            origH / sampleSize > IMAGE_UPLOAD_MAX_DIMENSION_PX * 2
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return Result.failure(IllegalStateException("تعذر قراءة الصورة المختارة"))

        val scaled = scaleDownBitmap(decoded, IMAGE_UPLOAD_MAX_DIMENSION_PX)
        if (scaled !== decoded) decoded.recycle()

        val jpegBytes = compressBitmapToLimit(scaled, IMAGE_UPLOAD_MAX_BYTES, initialQuality = 86)
        val cacheDir = File(context.cacheDir, "rawj_images").apply { mkdirs() }
        val cachedFile = File(cacheDir, "img_${System.currentTimeMillis()}.jpg")
        FileOutputStream(cachedFile).use { output ->
            output.write(jpegBytes)
        }
        val kb = max(1, (jpegBytes.size / 1024.0).roundToInt())

        val result = ProcessedMedia(
            mediaType = MediaType.IMAGE,
            payloadBase64 = "",
            width = scaled.width,
            height = scaled.height,
            durationMs = 0L,
            sizeLabel = "صورة • $kb كيلوبايت",
            localMediaUri = Uri.fromFile(cachedFile).toString()
        )
        scaled.recycle()
        return Result.success(result)
    }

    private fun processVideo(context: Context, uri: Uri): Result<ProcessedMedia> {
        val cacheDir = File(context.filesDir, "rawj_videos").apply { mkdirs() }
        val cachedFile = File(cacheDir, "vid_${System.currentTimeMillis()}.mp4")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(cachedFile).use { output ->
                input.copyTo(output)
            }
        } ?: return Result.failure(IllegalStateException("تعذر نسخ ملف الفيديو"))

        val fileSizeBytes = cachedFile.length().takeIf { it > 0L } ?: queryDisplaySize(context, uri)
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var frameBitmap: Bitmap? = null
        try {
            retriever.setDataSource(cachedFile.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            frameBitmap = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
        } finally {
            retriever.release()
        }

        val thumb = frameBitmap?.let { bmp ->
            val scaled = scaleDownBitmap(bmp, MAX_DIMENSION_PX)
            if (scaled !== bmp) bmp.recycle()
            scaled
        }

        val base64Thumb = if (thumb != null) {
            val bytes = compressBitmapToLimit(thumb, MAX_PAYLOAD_BYTES)
            val w = thumb.width
            val h = thumb.height
            thumb.recycle()
            Triple(Base64.encodeToString(bytes, Base64.NO_WRAP), w, h)
        } else {
            Triple("", 480, 270)
        }

        val mbLabel = if (fileSizeBytes >= 1_048_576L) {
            String.format(java.util.Locale("ar"), "%.1f ميجابايت", fileSizeBytes / 1_048_576.0)
        } else {
            "${max(1L, fileSizeBytes / 1024L)} كيلوبايت"
        }
        val durationLabel = formatDuration(durationMs)

        return Result.success(
            ProcessedMedia(
                mediaType = MediaType.VIDEO,
                payloadBase64 = base64Thumb.first,
                width = base64Thumb.second,
                height = base64Thumb.third,
                durationMs = durationMs,
                sizeLabel = "فيديو • $durationLabel • $mbLabel",
                localMediaUri = Uri.fromFile(cachedFile).toString()
            )
        )
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetW = max(1, (bitmap.width * ratio).roundToInt())
        val targetH = max(1, (bitmap.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun compressBitmapToLimit(
        bitmap: Bitmap,
        maxBytes: Int,
        initialQuality: Int = 78
    ): ByteArray {
        var quality = initialQuality
        var bytes: ByteArray
        do {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            bytes = stream.toByteArray()
            quality -= 10
        } while (bytes.size > maxBytes && quality >= 24)
        return bytes
    }

    private fun queryDisplaySize(context: Context, uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0) return c.getLong(idx)
            }
        }
        return 0L
    }

    fun decodeBase64Bitmap(payload: String): Bitmap? {
        if (payload.isBlank()) return null
        return try {
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format("%d:%02d", minutes, seconds)
    }
}
