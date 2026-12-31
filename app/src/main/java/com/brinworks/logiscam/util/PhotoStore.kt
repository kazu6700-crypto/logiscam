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

/** Pictures/LogiScam에 저장한 워터마크 사진의 주소입니다. Android 9 이하에서는 주소가 없어 null입니다. */
data class SavedPhotoPair(val originalUri: Uri?, val stampUri: Uri?)

object PhotoStore {
    private const val ALBUM = "LogiScam"
    private const val STAMP_SUFFIX = "stamp"

    /**
     * v0.6.2: 날짜(워터마크) 촬영 사진은 Pictures/LogiScam에 워터마크를 구운 사진 1장(`LOGISCAM_…_stamp.jpg`)만 저장합니다.
     * 원본 파일은 만들지 않습니다(원본 미리보기는 앱 메모리에만 보관).
     * 저장에 성공하면 originalUri는 항상 null입니다.
     *
     * v0.6.5: [subFolder]는 PRO 자동 폴더 정리에서 넘기는 하위 폴더 이름 하나입니다(예: `20261231_도립리_창고`).
     * null이면 기존처럼 `Pictures/LogiScam` 평면 저장입니다. 경로 구분자나 `..`가 섞인 값은 무시합니다.
     */
    suspend fun saveDateStamp(
        context: Context,
        stamped: Bitmap,
        jpegQuality: Int = 95,
        subFolder: String? = null
    ): SavedPhotoPair? =
        withContext(Dispatchers.IO) {
            val stem = "LOGISCAM_${UUID.randomUUID()}"
            val quality = jpegQuality.coerceIn(40, 100)
            val safeFolder = safeSubFolder(subFolder)
            val stampedWriter: (OutputStream) -> Boolean = { out ->
                stamped.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveMediaStamp(context, stem, stampedWriter, safeFolder)
            } else {
                saveLegacyStamp(context, stem, stampedWriter, safeFolder)
            }
        }

    /** v0.6.5: 하위 폴더 이름은 한 토막만 허용합니다. 경로 구분자·`..`·제어 문자가 있으면 null(평면 저장)입니다. */
    private fun safeSubFolder(subFolder: String?): String? {
        val trimmed = subFolder?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed == "." || trimmed == "..") return null
        if (trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains("..")) return null
        if (trimmed.any { it.isISOControl() }) return null
        return trimmed
    }

    private fun saveMediaStamp(
        context: Context,
        stem: String,
        write: (OutputStream) -> Boolean,
        subFolder: String?
    ): SavedPhotoPair? {
        val resolver = context.contentResolver
        val relativePath = if (subFolder == null) {
            "${Environment.DIRECTORY_PICTURES}/$ALBUM"
        } else {
            "${Environment.DIRECTORY_PICTURES}/$ALBUM/$subFolder"
        }
        val item = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${stem}_${STAMP_SUFFIX}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = try {
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, item)
        } catch (_: RuntimeException) {
            null
        } ?: return null
        var complete = false
        try {
            if (resolver.openOutputStream(uri)?.use(write) != true) return null
            val ready = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            complete = resolver.update(uri, ready, null, null) == 1
            return if (complete) SavedPhotoPair(originalUri = null, stampUri = uri) else null
        } catch (_: IOException) {
            return null
        } catch (_: RuntimeException) {
            return null
        } finally {
            if (!complete) runCatching { resolver.delete(uri, null, null) }
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyStamp(
        context: Context,
        stem: String,
        write: (OutputStream) -> Boolean,
        subFolder: String?
    ): SavedPhotoPair? {
        val base = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
        val dir = if (subFolder == null) base else File(base, subFolder)
        val file = File(dir, "${stem}_${STAMP_SUFFIX}.jpg")
        var complete = false
        try {
            if (!dir.exists() && !dir.mkdirs()) return null
            if (!file.createNewFile()) return null
            if (!file.outputStream().use(write)) return null
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null)
            complete = true
            return SavedPhotoPair(originalUri = null, stampUri = null)
        } catch (_: IOException) {
            return null
        } catch (_: RuntimeException) {
            return null
        } finally {
            if (!complete) runCatching { file.delete() }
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
