package com.brinworks.logiscam.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 사진 저장만 담당합니다. 측정값·계정·서버는 없습니다. */
object PhotoStore {

    private const val ALBUM = "LogiScam"

    suspend fun saveJpeg(context: Context, bitmap: Bitmap): Uri? = withContext(Dispatchers.IO) {
        val name = "LOGISCAM_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())}.jpg"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(context, bitmap, name)
        } else {
            saveLegacy(context, bitmap, name)
        }
    }

    private fun saveWithMediaStore(context: Context, bitmap: Bitmap, name: String): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val written = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            } ?: false
            if (!written) {
                resolver.delete(uri, null, null)
                return null
            }
            val finish = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, finish, null, null)
            uri
        } catch (_: Throwable) {
            try { resolver.delete(uri, null, null) } catch (_: Throwable) { }
            null
        }
    }

    private fun saveLegacy(context: Context, bitmap: Bitmap, name: String): Uri? {
        val granted = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        return try {
            @Suppress("DEPRECATION")
            val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val dir = File(pictures, ALBUM)
            if (!dir.exists() && !dir.mkdirs()) return null
            val file = File(dir, name)
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) return null
            }
            MediaScannerConnection.scanFile(
                context, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null
            )
            Uri.fromFile(file)
        } catch (_: Throwable) {
            null
        }
    }

    /** 사이즈 모드에서 측정 화면으로 넘기는 임시 사진입니다. 앱 캐시 폴더에만 둡니다. */
    suspend fun writeCaptureCache(context: Context, bitmap: Bitmap): File? = withContext(Dispatchers.IO) {
        try {
            val file = File(context.cacheDir, "measure_capture.jpg")
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) return@withContext null
            }
            file
        } catch (_: Throwable) {
            null
        }
    }
}
