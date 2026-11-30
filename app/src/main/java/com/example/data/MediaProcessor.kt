package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.model.MediaType
import com.example.model.PendingMediaDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

object MediaProcessor {

    private const val MAX_PHOTO_DIM = 640
    private const val MAX_BASE64_LENGTH = 150_000

    suspend fun processPhotoUri(context: Context, uri: Uri): Result<PendingMediaDraft> =
        withContext(Dispatchers.IO) {
            try {
                val fileName = resolveFileName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
                val bitmap = decodeScaledBitmap(context, uri, MAX_PHOTO_DIM)
                    ?: return@withContext Result.failure(IllegalArgumentException("Unable to decode photo"))
                val base64 = compressToBoundedBase64(bitmap)
                bitmap.recycle()
                Result.success(
                    PendingMediaDraft(
                        id = "media_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                        mediaType = MediaType.PHOTO,
                        fileName = fileName.take(140),
                        mimeType = "image/jpeg",
                        dataBase64 = base64
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun processMedicalCardThumbnail(
        context: Context,
        uri: Uri,
        mimeType: String
    ): Result<PendingMediaDraft> = withContext(Dispatchers.IO) {
        try {
            val fileName = resolveFileName(context, uri)
                ?: if (mimeType.contains("pdf")) "medical_card.pdf" else "medical_card.jpg"
            val previewBmp = if (mimeType.contains("pdf", ignoreCase = true)) {
                renderFirstPdfPage(context, uri)
            } else {
                decodeScaledBitmap(context, uri, MAX_PHOTO_DIM)
            }
            val base64 = previewBmp?.let {
                val encoded = compressToBoundedBase64(it)
                it.recycle()
                encoded
            }
            Result.success(
                PendingMediaDraft(
                    id = "med_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                    mediaType = MediaType.MEDICAL_CARD,
                    fileName = fileName.take(140),
                    mimeType = mimeType.take(90),
                    dataBase64 = base64
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun processVideoUri(context: Context, uri: Uri): Result<PendingMediaDraft> =
        withContext(Dispatchers.IO) {
            try {
                val fileName = resolveFileName(context, uri) ?: "video_${System.currentTimeMillis()}.mp4"
                val videosDir = File(context.filesDir, "videos").apply { mkdirs() }
                val destFile = File(videosDir, "${UUID.randomUUID().toString().take(12)}_${fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                var thumbBase64: String? = null
                var durationSec = 0L
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(destFile.absolutePath)
                    val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    durationSec = (durMs / 1000L).coerceIn(0L, 3600L)
                    val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.frameAtTime
                    if (frame != null) {
                        val scaled = scaleBitmapIfNeeded(frame, 480)
                        thumbBase64 = compressToBoundedBase64(scaled)
                        if (scaled !== frame) scaled.recycle()
                        frame.recycle()
                    }
                } catch (_: Exception) {
                    // Metadata extraction best-effort
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                    }
                }

                Result.success(
                    PendingMediaDraft(
                        id = "vid_${UUID.randomUUID().toString().replace("-", "").take(16)}",
                        mediaType = MediaType.VIDEO,
                        fileName = fileName.take(140),
                        mimeType = context.contentResolver.getType(uri)?.take(90) ?: "video/mp4",
                        dataBase64 = thumbBase64,
                        localUri = destFile.absolutePath,
                        durationSec = durationSec
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun resolveFileName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64Bitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Deletes a locally copied video file only if its canonical path stays strictly
     * inside this app's managed `filesDir/videos/` directory.
     */
    fun deleteLocalVideoIfManaged(context: Context, localPath: String?) {
        if (localPath.isNullOrBlank()) return
        try {
            val videosDir = File(context.filesDir, "videos").canonicalFile
            val target = File(localPath).canonicalFile
            val boundary = videosDir.path + File.separator
            if (target.path.startsWith(boundary) && target.exists() && target.isFile) {
                target.delete()
            }
        } catch (_: Exception) {
            // Best-effort local file cleanup
        }
    }

    private fun renderFirstPdfPage(context: Context, uri: Uri): Bitmap? {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount <= 0) return null
                    renderer.openPage(0).use { page ->
                        val scale = minOf(
                            MAX_PHOTO_DIM.toFloat() / maxOf(page.width, 1),
                            MAX_PHOTO_DIM.toFloat() / maxOf(page.height, 1),
                            1.5f
                        )
                        val w = maxOf((page.width * scale).toInt(), 240)
                        val h = maxOf((page.height * scale).toInt(), 240)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bmp
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return null
        val scaled = scaleBitmapIfNeeded(decoded, maxDim)
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun scaleBitmapIfNeeded(src: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(src.width, src.height)
        if (largest <= maxDim) return src
        val ratio = maxDim.toFloat() / largest.toFloat()
        val w = maxOf((src.width * ratio).toInt(), 1)
        val h = maxOf((src.height * ratio).toInt(), 1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun compressToBoundedBase64(bitmap: Bitmap): String {
        var working = bitmap
        var ownsWorking = false
        try {
            for (scaleAttempt in 0 until 4) {
                var quality = 72
                while (quality >= 28) {
                    val out = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    if (encoded.length <= MAX_BASE64_LENGTH) {
                        return encoded
                    }
                    quality -= 14
                }
                val nextW = maxOf((working.width * 0.72f).toInt(), 96)
                val nextH = maxOf((working.height * 0.72f).toInt(), 96)
                val shrunk = Bitmap.createScaledBitmap(working, nextW, nextH, true)
                if (ownsWorking && !working.isRecycled) working.recycle()
                working = shrunk
                ownsWorking = true
            }
            val finalOut = ByteArrayOutputStream()
            working.compress(Bitmap.CompressFormat.JPEG, 24, finalOut)
            return Base64.encodeToString(finalOut.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (ownsWorking && !working.isRecycled) working.recycle()
        }
    }
}
