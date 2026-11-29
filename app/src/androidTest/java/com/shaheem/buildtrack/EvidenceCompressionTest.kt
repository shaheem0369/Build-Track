package com.shaheem.buildtrack

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.shaheem.buildtrack.data.repository.EvidenceFiles
import com.shaheem.buildtrack.domain.EvidenceLimits
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class EvidenceCompressionTest {
    @Test fun cameraNormalizationBoundsBytesAndPreservesSourceAndOrientation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val uid = "compression-test-${UUID.randomUUID()}"
        val source = File(context.filesDir, "photos/$uid/source.jpg").also { it.parentFile!!.mkdirs() }
        var normalized: File? = null
        try {
            val bitmap = Bitmap.createBitmap(3000, 2000, Bitmap.Config.ARGB_8888)
            val random = java.util.Random(42)
            val row = IntArray(3000)
            for (y in 0 until 2000) {
                for (x in row.indices) row[x] = random.nextInt() or (0xff shl 24)
                bitmap.setPixels(row, 0, 3000, 0, y, 3000, 1)
            }
            source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it)) }
            bitmap.recycle()
            androidx.exifinterface.media.ExifInterface(source.absolutePath).apply {
                setAttribute(androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, "6"); saveAttributes()
            }
            val before = java.security.MessageDigest.getInstance("SHA-256").digest(source.readBytes())
            normalized = File(EvidenceFiles.normalizeCapture(context, uid, source))
            assertTrue(normalized.length() in 1..EvidenceLimits.MAX_BYTES)
            assertNotEquals(source.absolutePath, normalized.absolutePath)
            assertArrayEquals(before, java.security.MessageDigest.getInstance("SHA-256").digest(source.readBytes()))
            val result = android.graphics.BitmapFactory.decodeFile(normalized.absolutePath)!!
            assertTrue(result.height > result.width)
            assertTrue(result.width <= 2048 && result.height <= 2048)
            result.recycle()
        } finally {
            normalized?.delete(); source.delete(); source.parentFile?.delete()
        }
    }
}
