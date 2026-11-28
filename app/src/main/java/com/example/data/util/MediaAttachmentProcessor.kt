package com.example.data.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.data.local.AttachmentRef
import com.example.data.local.AttachmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MediaAttachmentProcessor(private val context: Context) {

    private val attachmentsDir: File by lazy {
        File(context.filesDir, "attachments").apply { mkdirs() }
    }

    private val generatedImagesDir: File by lazy {
        File(context.filesDir, "generated_images").apply { mkdirs() }
    }

    suspend fun processPickedImage(uri: Uri): Result<AttachmentRef> = withContext(Dispatchers.IO) {
        runCatching {
            val id = UUID.randomUUID().toString()
            val name = queryDisplayName(uri) ?: "image_$id.jpg"
            val outFile = File(attachmentsDir, "${id}.jpg")

            val bitmap = decodeSampledBitmap(uri, MAX_IMAGE_DIM)
                ?: throw IllegalStateException("Gagal membaca file gambar.")
            try {
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                }
            } finally {
                bitmap.recycle()
            }

            AttachmentRef(
                id = id,
                type = AttachmentType.IMAGE,
                localPath = outFile.absolutePath,
                displayName = name,
                mimeType = "image/jpeg",
                sizeBytes = outFile.length()
            )
        }
    }

    suspend fun processPickedDocument(uri: Uri): Result<AttachmentRef> = withContext(Dispatchers.IO) {
        runCatching {
            val id = UUID.randomUUID().toString()
            val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val name = queryDisplayName(uri) ?: "document_$id"
            val isPdf = mimeType.equals("application/pdf", ignoreCase = true) ||
                name.endsWith(".pdf", ignoreCase = true)

            val ext = name.substringAfterLast('.', if (isPdf) "pdf" else "txt")
            val outFile = File(attachmentsDir, "${id}.$ext")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        total += read
                        if (total > MAX_FILE_BYTES) {
                            throw IllegalStateException("Ukuran dokumen melebihi batas 18 MB.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw IllegalStateException("Tidak dapat membuka dokumen.")

            if (isPdf) {
                val (pageCount, previews) = renderPdfPreviews(outFile, id)
                AttachmentRef(
                    id = id,
                    type = AttachmentType.PDF,
                    localPath = outFile.absolutePath,
                    displayName = name,
                    mimeType = "application/pdf",
                    sizeBytes = outFile.length(),
                    extractedText = "Dokumen PDF ($pageCount halaman, ${outFile.length() / 1024} KB)",
                    pagePreviewPaths = previews
                )
            } else {
                val rawText = outFile.readText(Charsets.UTF_8)
                val truncated = if (rawText.length > MAX_DOC_TEXT_CHARS) {
                    rawText.take(MAX_DOC_TEXT_CHARS) + "\n...[terpotong karena panjang dokumen]"
                } else {
                    rawText
                }
                AttachmentRef(
                    id = id,
                    type = AttachmentType.DOCUMENT,
                    localPath = outFile.absolutePath,
                    displayName = name,
                    mimeType = mimeType,
                    sizeBytes = outFile.length(),
                    extractedText = truncated
                )
            }
        }
    }

    suspend fun saveGeneratedBitmap(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val file = File(generatedImagesDir, "gen_${UUID.randomUUID()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        file.absolutePath
    }

    fun loadBitmapBounded(path: String, maxDim: Int = MAX_IMAGE_DIM): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    fun encodeImageBase64(path: String, maxDim: Int = 1024): String? {
        val bmp = loadBitmapBounded(path, maxDim) ?: return null
        return try {
            val stream = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, stream)
            android.util.Base64.encodeToString(stream.toByteArray(), android.util.Base64.NO_WRAP)
        } finally {
            bmp.recycle()
        }
    }

    private fun renderPdfPreviews(pdfFile: File, attachmentId: String): Pair<Int, List<String>> {
        val previewPaths = mutableListOf<String>()
        var pageCount = 0
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    pageCount = renderer.pageCount
                    val pagesToRender = minOf(pageCount, 3)
                    for (index in 0 until pagesToRender) {
                        renderer.openPage(index).use { page ->
                            val scale = minOf(1024f / page.width.coerceAtLeast(1), 2.0f)
                            val w = (page.width * scale).toInt().coerceAtLeast(1)
                            val h = (page.height * scale).toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            try {
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val previewFile = File(attachmentsDir, "${attachmentId}_p$index.jpg")
                                FileOutputStream(previewFile).use { fos ->
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 80, fos)
                                }
                                previewPaths.add(previewFile.absolutePath)
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                }
            }
        }
        return pageCount to previewPaths
    }

    private fun decodeSampledBitmap(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        if (height > maxDim || width > maxDim) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= maxDim && halfWidth / inSampleSize >= maxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    companion object {
        private const val MAX_IMAGE_DIM = 1280
        private const val MAX_FILE_BYTES = 18L * 1024L * 1024L
        private const val MAX_DOC_TEXT_CHARS = 32_000
    }
}
