package com.brinworks.logiscam.util

import android.graphics.Bitmap
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 사진과 목록 CSV를 ZIP 하나로 묶습니다. java.util.zip만 씁니다. */
object ZipReportWriter {

    fun write(out: OutputStream, entries: List<Pair<String, ByteArray>>) {
        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    /** Bitmap을 JPEG 바이트로 바꿉니다. */
    fun jpegBytes(bitmap: Bitmap, quality: Int = 90): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 100), stream)
        return stream.toByteArray()
    }
}
