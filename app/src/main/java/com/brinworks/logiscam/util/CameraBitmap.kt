package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import androidx.camera.core.ImageProxy

/** Keep the exact JPEG delivered by CameraX; decoding/rotation never rewrite it. */
internal data class CapturedJpeg(val bytes: ByteArray, val rotationDegrees: Int) {
    fun decode(): Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        ?.let { rotateCapture(it, rotationDegrees) }
}

internal fun imageProxyToJpeg(image: ImageProxy): CapturedJpeg? {
    if (image.format != ImageFormat.JPEG || image.planes.size != 1) return null
    val buffer = image.planes[0].buffer.asReadOnlyBuffer().apply { rewind() }
    if (buffer.remaining() <= 0) return null
    return CapturedJpeg(ByteArray(buffer.remaining()).also { buffer.get(it) }, image.imageInfo.rotationDegrees)
}

internal fun rotateCapture(raw: Bitmap, degrees: Int): Bitmap {
    if (degrees !in setOf(90, 180, 270)) return raw
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
        if (it !== raw) raw.recycle()
    }
}
