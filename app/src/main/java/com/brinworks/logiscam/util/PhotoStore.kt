package com.brinworks.logiscam.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID

object PhotoStore {
    private const val ALBUM = "LogiScam"

    /** Independent originals and derivatives; never compress into or overwrite the original. */
    suspend fun saveDatePair(context: Context, original: ByteArray, stamped: Bitmap): Boolean =
        withContext(Dispatchers.IO) {
            val stem = "LOGISCAM_${UUID.randomUUID()}"
            val originalWriter: (OutputStream) -> Boolean = { out -> out.write(original); true }
            val stampedWriter: (OutputStream) -> Boolean = { stamped.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveMediaPair(context, stem, originalWriter, stampedWriter)
            } else {
                saveLegacyPair(context, stem, originalWriter, stampedWriter)
            }
        }

    private fun saveMediaPair(context: Context, stem: String, original: (OutputStream) -> Boolean,
                              stamped: (OutputStream) -> Boolean): Boolean {
        val resolver = context.contentResolver
        val uris = mutableListOf<Uri>()
        var complete = false
        try {
            for ((suffix, write) in listOf("original" to original, "stamp" to stamped)) {
                val item = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "${stem}_${suffix}.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, item) ?: return false
                uris += uri
                if (resolver.openOutputStream(uri)?.use(write) != true) return false
            }
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            complete = uris.all { resolver.update(it, ready, null, null) == 1 }
            return complete
        } catch (_: IOException) {
            return false
        } catch (_: RuntimeException) {
            return false
        } finally {
            if (!complete) uris.forEach { runCatching { resolver.delete(it, null, null) } }
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyPair(context: Context, stem: String, original: (OutputStream) -> Boolean,
                                stamped: (OutputStream) -> Boolean): Boolean {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
        val files = mutableListOf<File>()
        var complete = false
        try {
            if (!dir.exists() && !dir.mkdirs()) return false
            for ((suffix, write) in listOf("original" to original, "stamp" to stamped)) {
                val file = File(dir, "${stem}_${suffix}.jpg")
                if (!file.createNewFile()) return false
                files += file
                if (!file.outputStream().use(write)) return false
            }
            MediaScannerConnection.scanFile(context, files.map { it.absolutePath }.toTypedArray(),
                arrayOf("image/jpeg", "image/jpeg"), null)
            complete = true
            return true
        } catch (_: IOException) {
            return false
        } catch (_: RuntimeException) {
            return false
        } finally {
            if (!complete) files.forEach { runCatching { it.delete() } }
        }
    }

    /** Unique source JPEG for each measurement. It stays in app cache, not in the gallery. */
    suspend fun writeCaptureCache(context: Context, original: ByteArray): File? = withContext(Dispatchers.IO) {
        var file: File? = null
        try {
            file = File.createTempFile("measure_capture_", ".jpg", context.cacheDir)
            file.writeBytes(original)
            file
        } catch (_: IOException) {
            file?.delete()
            null
        }
    }
}
