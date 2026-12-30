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

/** Pictures/LogiScam에 저장한 원본·사본의 주소입니다. Android 9 이하에서는 주소가 없어 null입니다. */
data class SavedPhotoPair(val originalUri: Uri?, val stampUri: Uri?)

object PhotoStore {
    private const val ALBUM = "LogiScam"

    /** Independent originals and derivatives; never compress into or overwrite the original. */
    suspend fun saveDatePair(context: Context, original: ByteArray, stamped: Bitmap, jpegQuality: Int = 95): SavedPhotoPair? =
        withContext(Dispatchers.IO) {
            val stem = "LOGISCAM_${UUID.randomUUID()}"
            val quality = jpegQuality.coerceIn(40, 100)
            val originalWriter: (OutputStream) -> Boolean = { out -> out.write(original); true }
            val stampedWriter: (OutputStream) -> Boolean = { out -> stamped.compress(Bitmap.CompressFormat.JPEG, quality, out) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveMediaPair(context, stem, originalWriter, stampedWriter)
            } else {
                saveLegacyPair(context, stem, originalWriter, stampedWriter)
            }
        }

    private fun saveMediaPair(context: Context, stem: String, original: (OutputStream) -> Boolean,
                              stamped: (OutputStream) -> Boolean): SavedPhotoPair? {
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
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, item) ?: return null
                uris += uri
                if (resolver.openOutputStream(uri)?.use(write) != true) return null
            }
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            complete = uris.all { resolver.update(it, ready, null, null) == 1 }
            return if (complete) SavedPhotoPair(uris.getOrNull(0), uris.getOrNull(1)) else null
        } catch (_: IOException) {
            return null
        } catch (_: RuntimeException) {
            return null
        } finally {
            if (!complete) uris.forEach { runCatching { resolver.delete(it, null, null) } }
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyPair(context: Context, stem: String, original: (OutputStream) -> Boolean,
                                stamped: (OutputStream) -> Boolean): SavedPhotoPair? {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
        val files = mutableListOf<File>()
        var complete = false
        try {
            if (!dir.exists() && !dir.mkdirs()) return null
            for ((suffix, write) in listOf("original" to original, "stamp" to stamped)) {
                val file = File(dir, "${stem}_${suffix}.jpg")
                if (!file.createNewFile()) return null
                files += file
                if (!file.outputStream().use(write)) return null
            }
            MediaScannerConnection.scanFile(context, files.map { it.absolutePath }.toTypedArray(),
                arrayOf("image/jpeg", "image/jpeg"), null)
            complete = true
            return SavedPhotoPair(null, null)
        } catch (_: IOException) {
            return null
        } catch (_: RuntimeException) {
            return null
        } finally {
            if (!complete) files.forEach { runCatching { it.delete() } }
        }
    }

    /** 사진 한 장을 Pictures/LogiScam에 저장합니다(전/후 비교 저장 등). Android 10 이상은 MediaStore, 이하는 파일 저장입니다. */
    suspend fun saveSingleImage(context: Context, bitmap: Bitmap, displayName: String): Boolean =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val item = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, item) ?: return@withContext false
                try {
                    val ok = resolver.openOutputStream(uri)?.use {
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
                    } == true
                    if (!ok) {
                        resolver.delete(uri, null, null)
                        return@withContext false
                    }
                    val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, ready, null, null) == 1
                } catch (_: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    false
                }
            } else {
                saveLegacySingle(context, displayName, bitmap)
            }
        }

    @Suppress("DEPRECATION")
    private fun saveLegacySingle(context: Context, displayName: String, bitmap: Bitmap): Boolean {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
        val file = File(dir, displayName)
        return try {
            if (!dir.exists() && !dir.mkdirs()) return false
            val ok = file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            if (!ok) {
                file.delete()
                return false
            }
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null)
            true
        } catch (_: Throwable) {
            runCatching { file.delete() }
            false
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
