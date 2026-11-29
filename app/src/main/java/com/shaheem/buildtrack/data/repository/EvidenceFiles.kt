package com.shaheem.buildtrack.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.shaheem.buildtrack.domain.EvidenceLimits
import java.io.File
import java.util.UUID

object EvidenceFiles {
    /** Decode and re-encode in IO: bounded dimensions, real JPEG bytes, no persisted gallery URI dependency. */
    suspend fun import(context: Context, uid: String, uri: Uri): String = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size().toLong() + count <= EvidenceLimits.MAX_BYTES) { "Choose an image up to 5 MB." }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        } ?: error("This photo could not be opened.")
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        require(options.outWidth > 0 && options.outHeight > 0) { "Choose a valid image." }
        val decode = android.graphics.BitmapFactory.Options().apply {
            inSampleSize = 1
            while (options.outWidth / inSampleSize > 2048 || options.outHeight / inSampleSize > 2048) inSampleSize *= 2
        }
        val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decode) ?: error("Image format unsupported.")
        try { saveCompressed(context, uid, bitmap) }
        finally { bitmap.recycle() }
    }

    /** Camera sources may exceed the upload limit; normalize only newly captured files. */
    suspend fun normalizeCapture(context: Context, uid: String, source: File): String = withContext(Dispatchers.IO) {
        require(source.isFile && source.canonicalPath.startsWith(File(context.filesDir, "photos/$uid").canonicalPath + File.separator))
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(source.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "The captured photograph could not be decoded." }
        val options = android.graphics.BitmapFactory.Options().apply {
            inSampleSize = 1
            while (bounds.outWidth / inSampleSize > 2048 || bounds.outHeight / inSampleSize > 2048) inSampleSize *= 2
        }
        val decoded = android.graphics.BitmapFactory.decodeFile(source.absolutePath, options) ?: error("Image format unsupported.")
        var bitmap = decoded
        try {
            val exif = androidx.exifinterface.media.ExifInterface(source.absolutePath)
            val matrix = android.graphics.Matrix()
            when (exif.getAttributeInt(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1)) {
                2 -> matrix.setScale(-1f, 1f)
                3 -> matrix.setRotate(180f)
                4 -> matrix.setScale(1f, -1f)
                5 -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
                6 -> matrix.setRotate(90f)
                7 -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
                8 -> matrix.setRotate(-90f)
            }
            if (!matrix.isIdentity) bitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            saveCompressed(context, uid, bitmap)
        } finally {
            if (bitmap !== decoded) bitmap.recycle()
            decoded.recycle()
        }
    }

    private fun saveCompressed(context: Context, uid: String, bitmap: Bitmap): String {
        val file = File(context.filesDir, "photos/$uid/${UUID.randomUUID()}.jpg")
        try {
            file.parentFile?.mkdirs()
            for (quality in listOf(90, 80, 70, 60, 50)) {
                file.outputStream().use { require(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)) }
                if (file.length() in 1..EvidenceLimits.MAX_BYTES) return file.absolutePath
            }
            error("Photograph could not be compressed below 5 MB. Choose a smaller image.")
        } catch (error: Throwable) {
            file.delete() // Only this new output; source photographs are never replaced here.
            throw error
        }
    }
}
