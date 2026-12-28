package com.brinworks.logiscam.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.brinworks.logiscam.core.VideoExportPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** 저장에 성공한 동영상입니다. Android 10+는 MediaStore 주소, 9 이하는 파일 경로/공유 주소를 씁니다. */
data class SavedVideo(
    val uri: Uri?,
    val filePath: String?,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long
)

/**
 * 녹화가 끝난 임시 mp4를 `Movies/LogiScam/LINCAM_yyyyMMdd_HHmmss.mp4`로 옮깁니다. (v0.5.0)
 *
 * - Android 10(Q)+: MediaStore.Video.Media에 IS_PENDING=1로 넣고 복사한 뒤 0으로 공개합니다.
 * - Android 9 이하: Movies/LogiScam 폴더에 복사하고 미디어 스캔을 돌립니다(WRITE_EXTERNAL_STORAGE 필요).
 * - 성공·실패와 관계없이 임시 파일은 지웁니다.
 */
object VideoStore {

    suspend fun publish(
        context: Context,
        tempFile: File,
        startEpochMs: Long,
        durationMs: Long
    ): SavedVideo? = withContext(Dispatchers.IO) {
        try {
            if (!tempFile.exists() || tempFile.length() <= 0L) return@withContext null
            val baseName = VideoExportPlan.fileName(startEpochMs)
            val size = tempFile.length()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                publishToMediaStore(context, tempFile, baseName, size, durationMs)
            } else {
                publishToLegacyFolder(context, tempFile, baseName, size, durationMs)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private fun publishToMediaStore(
        context: Context,
        source: File,
        baseName: String,
        size: Long,
        durationMs: Long
    ): SavedVideo? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, baseName)
            put(MediaStore.Video.Media.MIME_TYPE, VideoExportPlan.MIME_TYPE)
            put(MediaStore.Video.Media.RELATIVE_PATH, VideoExportPlan.RELATIVE_PATH)
            put(MediaStore.Video.Media.IS_PENDING, 1)
            put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
            put(MediaStore.Video.Media.DURATION, durationMs)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: return null
        var complete = false
        try {
            val output = resolver.openOutputStream(uri) ?: return null
            output.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            }
            val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            complete = resolver.update(uri, ready, null, null) == 1
            return if (complete) {
                SavedVideo(uri, null, baseName, size, durationMs)
            } else null
        } catch (_: IOException) {
            return null
        } catch (_: RuntimeException) {
            return null
        } finally {
            if (!complete) runCatching { resolver.delete(uri, null, null) }
        }
    }

    @Suppress("DEPRECATION")
    private fun publishToLegacyFolder(
        context: Context,
        source: File,
        baseName: String,
        size: Long,
        durationMs: Long
    ): SavedVideo? {
        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            VideoExportPlan.ALBUM
        )
        if (!dir.exists() && !dir.mkdirs()) return null
        val unique = VideoExportPlan.uniqueName(baseName) { File(dir, it).exists() }
        val target = File(dir, unique)
        return try {
            source.inputStream().use { input ->
                target.outputStream().use { out -> input.copyTo(out) }
            }
            MediaScannerConnection.scanFile(
                context, arrayOf(target.absolutePath), arrayOf(VideoExportPlan.MIME_TYPE), null
            )
            SavedVideo(shareUri(context, target), target.absolutePath, unique, size, durationMs)
        } catch (_: Throwable) {
            runCatching { target.delete() }
            null
        }
    }

    /** Android 9 이하에서 저장한 파일을 공유할 때 쓰는 FileProvider 주소입니다. */
    fun shareUri(context: Context, file: File): Uri? = try {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Throwable) {
        null
    }
}
