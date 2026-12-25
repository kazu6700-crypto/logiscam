package com.brinworks.logiscam.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream

/**
 * 보고서(ZIP·PDF)를 다운로드 폴더에 저장합니다. Android 10 이상에서는 MediaStore를 써서
 * 추가 권한이 필요 없고, Android 9 이하에서는 앱 캐시의 share 폴더에 저장한 뒤 FileProvider 주소를 돌려줍니다.
 * 돌려준 Uri는 카카오톡·다른 앱 공유에 바로 쓸 수 있습니다. 실패하면 null입니다.
 */
object ExportStore {

    private const val FOLDER = "LogiScam"

    fun writeReport(
        context: Context,
        name: String,
        mimeType: String,
        write: (OutputStream) -> Unit
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return writeShareFile(context, name, write)
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            val stream = resolver.openOutputStream(uri)
            if (stream == null) {
                resolver.delete(uri, null, null)
                return null
            }
            stream.use { out -> write(out) }
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            uri
        } catch (_: Throwable) {
            try { resolver.delete(uri, null, null) } catch (_: Throwable) { }
            null
        }
    }

    /**
     * 다운로드 폴더를 거치지 않고 앱 캐시의 share 폴더에 써서 공유용 주소를 만듭니다.
     * 카카오톡으로 사진을 보낼 때 임시 파일이 다운로드 폴더에 쌓이지 않게 합니다.
     */
    fun writeShareFile(context: Context, name: String, write: (OutputStream) -> Unit): Uri? {
        return try {
            val dir = File(context.cacheDir, "share")
            if (!dir.exists() && !dir.mkdirs()) return null
            val file = File(dir, name)
            file.outputStream().use(write)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Throwable) {
            null
        }
    }
}
