package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.camera.core.ImageProxy

/** CameraX의 JPEG ImageProxy를 회전이 바로잡힌 Bitmap으로 바꿉니다. */
fun imageProxyToBitmap(image: ImageProxy): Bitmap? {
    return try {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        buffer.rewind()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val degrees = image.imageInfo.rotationDegrees
        if (degrees == 0) {
            raw
        } else {
            val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        }
    } catch (_: Throwable) {
        null
    }
}
