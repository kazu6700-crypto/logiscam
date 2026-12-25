package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.view.Surface
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * AR 줄자 측정 사진(스냅샷)을 만드는 순수 Android 그래픽 도우미입니다.
 * ARCore CPU 카메라 이미지(YUV_420_888)를 회전해 화면 비율에 맞게 가운데를 자르고,
 * 같은 view-projection 행렬로 측정선을 다시 그려 넣습니다.
 */
object ArSnapshot {

    /** YUV_420_888 이미지의 픽셀을 NV21(Y + VU) 배열로 복사합니다. Image는 닫지 않습니다. */
    fun yuv420ToNv21(image: Image): ByteArray? {
        if (image.format != ImageFormat.YUV_420_888) return null
        val width = image.width
        val height = image.height
        if (width <= 0 || height <= 0) return null
        val ySize = width * height
        val out = ByteArray(ySize + ySize / 2)
        val planes = image.planes
        val yPlane = planes[0]
        val uPlane = planes[1]
        val vPlane = planes[2]
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        if (yBuffer.remaining() < ySize) return null
        // Y 평면: rowStride/pixelStride를 따라 한 줄씩 복사합니다.
        for (row in 0 until height) {
            val rowStart = row * yPlane.rowStride
            val outStart = row * width
            for (col in 0 until width) {
                out[outStart + col] = yBuffer.get(rowStart + col * yPlane.pixelStride)
            }
        }
        // UV 평면: NV21은 V, U 순서로 번갈아 놓습니다.
        val uvWidth = width / 2
        val uvHeight = height / 2
        var index = ySize
        for (row in 0 until uvHeight) {
            val uRow = row * uPlane.rowStride
            val vRow = row * vPlane.rowStride
            for (col in 0 until uvWidth) {
                out[index++] = vBuffer.get(vRow + col * vPlane.pixelStride)
                out[index++] = uBuffer.get(uRow + col * uPlane.pixelStride)
            }
        }
        return out
    }

    /** NV21 카메라 이미지를 ARGB 비트맵으로 바꿉니다. (안드로이드 YuvImage → JPEG 경로) */
    fun nv21ToBitmap(nv21: ByteArray, width: Int, height: Int, quality: Int = 92): Bitmap? {
        if (width <= 0 || height <= 0 || nv21.size < width * height * 3 / 2) return null
        return try {
            val yuv = YuvImage(nv21, ImageFormat.NV21, width, height, null)
            val stream = ByteArrayOutputStream()
            if (!yuv.compressToJpeg(Rect(0, 0, width, height), quality.coerceIn(40, 100), stream)) return null
            val bytes = stream.toByteArray()
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * 화면 회전에 맞춰 카메라 이미지를 시계 방향으로 돌릴 각도입니다.
     * 세로 고정 화면(ROTATION_0)에서는 카메라 센서가 가로로 누워 있으므로 90° 돌립니다.
     */
    fun rotateDegrees(displayRotation: Int): Int = when (displayRotation) {
        Surface.ROTATION_0 -> 90
        Surface.ROTATION_90 -> 0
        Surface.ROTATION_180 -> 270
        else -> 180
    }

    fun rotate(source: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return source
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true).also {
            if (it !== source) source.recycle()
        }
    }

    /**
     * 회전한 카메라 이미지를 대상 캔버스 비율에 맞춰 가운데 기준으로 잘라 꽉 채웁니다.
     * ARCore 배경 렌더링(transformCoordinates2d)이 가운데를 자르는 방식과 같습니다.
     */
    fun drawCenterCropped(canvas: Canvas, source: Bitmap) {
        val destWidth = canvas.width
        val destHeight = canvas.height
        if (destWidth <= 0 || destHeight <= 0 || source.width <= 0 || source.height <= 0) return
        val targetAspect = destWidth.toFloat() / destHeight
        val sourceAspect = source.width.toFloat() / source.height
        val srcRect = Rect()
        if (sourceAspect > targetAspect) {
            val cropWidth = (source.height * targetAspect).roundToInt().coerceIn(1, source.width)
            val left = (source.width - cropWidth) / 2
            srcRect.set(left, 0, left + cropWidth, source.height)
        } else {
            val cropHeight = (source.width / targetAspect).roundToInt().coerceIn(1, source.height)
            val top = (source.height - cropHeight) / 2
            srcRect.set(0, top, source.width, top + cropHeight)
        }
        val destRect = Rect(0, 0, destWidth, destHeight)
        canvas.drawBitmap(source, srcRect, destRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
}
