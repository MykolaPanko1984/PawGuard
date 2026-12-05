package com.example.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.model.MAX_MEDICAL_CARD_PAGES
import com.example.model.MediaType
import com.example.model.PendingMediaDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

object MediaProcessor {

    private const val MAX_PHOTO_DIM = 1024
    private const val MAX_PHOTO_BASE64_LENGTH = 170_000
    private const val MAX_MEDICAL_PAGE_DIM = 1200
    private const val MAX_MEDICAL_BASE64_LENGTH = 205_000
    private const val MAX_LOCAL_PDF_BYTES = 15L * 1024L * 1024L

    suspend fun processPhotoUri(context: Context, uri: Uri): Result<PendingMediaDraft> =
        withContext(Dispatchers.IO) {
            try {
                val fileName = resolveFileName(context, uri) ?: "photo_${System.currentTimeMillis()}.jpg"
                val bitmap = decodeScaledBitmap(context, uri, MAX_PHOTO_DIM)
                    ?: return@withContext Result.failure(IllegalArgumentException("Unable to decode photo"))
                val base64 = compressToBoundedBase64(bitmap, MAX_PHOTO_BASE64_LENGTH)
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

    /**
     * Renders up to [MAX_MEDICAL_CARD_PAGES] (3) high-resolution pages for a PDF medical card,
     * or a single high-resolution image for a photo medical card, so teammates on any device can
     * inspect full-size pages directly in-app. For PDFs, also stores a managed local copy under
     * `filesDir/medical_docs/` so the uploader can open the original PDF in an external viewer.
     */
    suspend fun processMedicalCardPages(
        context: Context,
        uri: Uri,
        mimeType: String
    ): Result<List<PendingMediaDraft>> = withContext(Dispatchers.IO) {
        try {
            val isPdf = mimeType.contains("pdf", ignoreCase = true)
            val baseFileName = (resolveFileName(context, uri)
                ?: if (isPdf) "medical_card.pdf" else "medical_card.jpg").take(125)
            val groupId = UUID.randomUUID().toString().replace("-", "").take(12)

            if (isPdf) {
                val localPdfPath = copyManagedLocalPdf(context, uri, baseFileName)
                val pages = renderPdfPages(context, uri, MAX_MEDICAL_CARD_PAGES, MAX_MEDICAL_PAGE_DIM)
                if (pages.isEmpty()) {
                    return@withContext Result.success(
                        listOf(
                            PendingMediaDraft(
                                id = "med_${groupId}_p1",
                                mediaType = MediaType.MEDICAL_CARD,
                                fileName = baseFileName,
                                mimeType = "application/pdf",
                                dataBase64 = null,
                                localUri = localPdfPath
                            )
                        )
                    )
                }
                val totalPages = pages.size
                val drafts = pages.mapIndexed { index, bmp ->
                    val encoded = try {
                        compressToBoundedBase64(bmp, MAX_MEDICAL_BASE64_LENGTH)
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                    val pageFileName = if (totalPages > 1) {
                        "$baseFileName (${index + 1}/$totalPages)".take(145)
                    } else {
                        baseFileName
                    }
                    PendingMediaDraft(
                        id = "med_${groupId}_p${index + 1}",
                        mediaType = MediaType.MEDICAL_CARD,
                        fileName = pageFileName,
                        mimeType = "application/pdf",
                        dataBase64 = encoded,
                        localUri = localPdfPath
                    )
                }
                Result.success(drafts)
            } else {
                val bitmap = decodeScaledBitmap(context, uri, MAX_MEDICAL_PAGE_DIM)
                val encoded = bitmap?.let {
                    try {
                        compressToBoundedBase64(it, MAX_MEDICAL_BASE64_LENGTH)
                    } finally {
                        if (!it.isRecycled) it.recycle()
                    }
                }
                Result.success(
                    listOf(
                        PendingMediaDraft(
                            id = "med_${groupId}_p1",
                            mediaType = MediaType.MEDICAL_CARD,
                            fileName = baseFileName,
                            mimeType = mimeType.take(90),
                            dataBase64 = encoded
                        )
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun processMedicalCardThumbnail(
        context: Context,
        uri: Uri,
        mimeType: String
    ): Result<PendingMediaDraft> = processMedicalCardPages(context, uri, mimeType).map { pages ->
        pages.first()
    }

    suspend fun processVideoUri(context: Context, uri: Uri): Result<PendingMediaDraft> =
        withContext(Dispatchers.IO) {
            try {
                val fileName = resolveFileName(context, uri) ?: "video_${System.currentTimeMillis()}.mp4"
                val videosDir = File(context.filesDir, "videos").apply { mkdirs() }
                val destFile = File(
                    videosDir,
                    "${UUID.randomUUID().toString().take(12)}_${fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                )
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
                        thumbBase64 = compressToBoundedBase64(scaled, MAX_PHOTO_BASE64_LENGTH)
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
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
            val orientation = readExifOrientation(bytes)
            applyExifOrientation(decoded, orientation)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Shares a base64-encoded pet photo or medical card page via Android's share sheet using
     * FileProvider (zero storage permissions required).
     */
    fun shareMediaBitmap(
        context: Context,
        base64: String?,
        fileName: String,
        chooserTitle: String
    ): Boolean {
        if (base64.isNullOrBlank()) return false
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val shareDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            // Keep cache tidy by purging stale temporary share files older than 1 hour
            val cutoff = System.currentTimeMillis() - 3_600_000L
            shareDir.listFiles()?.forEach { f ->
                if (f.lastModified() < cutoff) f.delete()
            }
            val safeBase = fileName
                .substringBeforeLast('.')
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "pawguard_image" }
                .take(60)
            val outFile = File(shareDir, "${safeBase}_${System.currentTimeMillis()}.jpg")
            outFile.writeBytes(bytes)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Opens a locally cached original PDF file in an installed PDF viewer via FileProvider.
     */
    fun openLocalPdfExternal(context: Context, localPath: String?): Boolean {
        if (localPath.isNullOrBlank()) return false
        return try {
            val docsDir = File(context.filesDir, "medical_docs").canonicalFile
            val target = File(localPath).canonicalFile
            val boundary = docsDir.path + File.separator
            if (!target.path.startsWith(boundary) || !target.exists() || !target.isFile) {
                return false
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isManagedLocalPdfAvailable(context: Context, localPath: String?): Boolean {
        if (localPath.isNullOrBlank()) return false
        return try {
            val docsDir = File(context.filesDir, "medical_docs").canonicalFile
            val target = File(localPath).canonicalFile
            val boundary = docsDir.path + File.separator
            target.path.startsWith(boundary) && target.exists() && target.isFile
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Deletes a locally copied video file only if its canonical path stays strictly
     * inside this app's managed `filesDir/videos/` directory.
     */
    fun deleteLocalVideoIfManaged(context: Context, localPath: String?) {
        deleteManagedFileInSubdir(context, "videos", localPath)
    }

    /**
     * Deletes a locally copied medical PDF file only if its canonical path stays strictly
     * inside this app's managed `filesDir/medical_docs/` directory.
     */
    fun deleteLocalMedicalDocIfManaged(context: Context, localPath: String?) {
        deleteManagedFileInSubdir(context, "medical_docs", localPath)
    }

    private fun deleteManagedFileInSubdir(context: Context, subdir: String, localPath: String?) {
        if (localPath.isNullOrBlank()) return
        try {
            val managedDir = File(context.filesDir, subdir).canonicalFile
            val target = File(localPath).canonicalFile
            val boundary = managedDir.path + File.separator
            if (target.path.startsWith(boundary) && target.exists() && target.isFile) {
                target.delete()
            }
        } catch (_: Exception) {
            // Best-effort local file cleanup
        }
    }

    private fun copyManagedLocalPdf(context: Context, uri: Uri, baseFileName: String): String? {
        return try {
            val docsDir = File(context.filesDir, "medical_docs").apply { mkdirs() }
            val safeName = baseFileName
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
                .take(80)
            val destFile = File(docsDir, "${UUID.randomUUID().toString().take(12)}_$safeName")
            var copiedBytes = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        copiedBytes += read
                        if (copiedBytes > MAX_LOCAL_PDF_BYTES) {
                            destFile.delete()
                            return null
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return null
            if (copiedBytes > 0L) destFile.absolutePath else {
                destFile.delete()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun renderPdfPages(
        context: Context,
        uri: Uri,
        maxPages: Int,
        maxDim: Int
    ): List<Bitmap> {
        val pages = mutableListOf<Bitmap>()
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = minOf(renderer.pageCount, maxPages)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val scale = minOf(
                                maxDim.toFloat() / maxOf(page.width, 1),
                                maxDim.toFloat() / maxOf(page.height, 1),
                                2.0f
                            )
                            val w = maxOf((page.width * scale).toInt(), 300)
                            val h = maxOf((page.height * scale).toInt(), 300)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pages.add(bmp)
                        }
                    }
                }
            }
            pages
        } catch (_: Exception) {
            pages.forEach { if (!it.isRecycled) it.recycle() }
            emptyList()
        }
    }

    internal fun readExifOrientation(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    internal fun readExifOrientation(bytes: ByteArray): Int {
        return try {
            ByteArrayInputStream(bytes).use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    internal fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        return try {
            val transformed = Bitmap.createBitmap(
                bitmap,
                0,
                0,
                bitmap.width,
                bitmap.height,
                matrix,
                true
            )
            if (transformed !== bitmap) {
                bitmap.recycle()
            }
            transformed
        } catch (_: OutOfMemoryError) {
            bitmap
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val orientation = readExifOrientation(context, uri)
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
        val oriented = applyExifOrientation(decoded, orientation)
        val scaled = scaleBitmapIfNeeded(oriented, maxDim)
        if (scaled !== oriented) oriented.recycle()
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

    internal fun compressToBoundedBase64(
        bitmap: Bitmap,
        maxLength: Int = MAX_PHOTO_BASE64_LENGTH
    ): String {
        var working = bitmap
        var ownsWorking = false
        try {
            for (scaleAttempt in 0 until 4) {
                var quality = 78
                while (quality >= 28) {
                    val out = ByteArrayOutputStream()
                    working.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    if (encoded.length <= maxLength) {
                        return encoded
                    }
                    quality -= 14
                }
                val nextW = maxOf((working.width * 0.75f).toInt(), 96)
                val nextH = maxOf((working.height * 0.75f).toInt(), 96)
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
