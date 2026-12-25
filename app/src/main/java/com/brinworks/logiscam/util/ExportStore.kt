package com.brinworks.logiscam.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.OutputStream

/**
 * 보고서(ZIP·PDF)를 다운로드 폴더에 저장합니다. Android 10 이상에서는 MediaStore를 써서
 * 추가 권한이 필요 없고, 돌려준 Uri는 카카오톡·다른 앱 공유에 바로 쓸 수 있습니다.
 * Android 9 이하에서는 공유용 FileProvider가 아직 없어 null을 돌려줍니다(INTEGRATION.md 참고).
 */
object ExportStore {

    private const val FOLDER = "LogiScam"

    fun writeReport(
        context: Context,
        name: String,
        mimeType: String,
        write: (OutputStream) -> Unit
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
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
}
