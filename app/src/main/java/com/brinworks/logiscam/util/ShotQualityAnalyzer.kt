package com.brinworks.logiscam.util

import android.graphics.Bitmap
import androidx.camera.core.ImageProxy
import com.brinworks.logiscam.core.ShotMetrics
import com.brinworks.logiscam.core.ShotQuality
import kotlin.math.roundToInt

/**
 * 카메라 프레임을 [ShotQuality]가 쓰는 회색조 배열로 바꿔 주는 다리입니다.
 * 해상도에 따른 선명도 기준 차이를 없애기 위해 폭 [TARGET_WIDTH]px로 줄여서 넘깁니다.
 */
object ShotQualityAnalyzer {

    const val TARGET_WIDTH = 256

    class Sampled(val luma: IntArray, val width: Int, val height: Int)

    /** 프레임마다 하나씩 만들어 직전 프레임과의 차이(흔들림)를 계산합니다. */
    class State {
        private var previous: IntArray? = null
        private var previousWidth = 0
        private var previousHeight = 0

        fun analyze(luma: IntArray, width: Int, height: Int): ShotMetrics {
            val sampled = downsample(luma, width, height)
            val prev = previous
            val comparable = if (prev != null && previousWidth == sampled.width && previousHeight == sampled.height) {
                prev
            } else {
                null
            }
            val metrics = ShotQuality.analyzeLuma(sampled.luma, sampled.width, sampled.height, comparable)
            previous = sampled.luma
            previousWidth = sampled.width
            previousHeight = sampled.height
            return metrics
        }

        /** 모드 전환이나 화면 복귀 때 직전 프레임을 버립니다. */
        fun reset() {
            previous = null
        }
    }

    /** 폭이 [targetWidth]보다 크면 영역 평균으로 줄입니다. 아니면 그대로 복사합니다. */
    fun downsample(source: IntArray, width: Int, height: Int, targetWidth: Int = TARGET_WIDTH): Sampled {
        require(width > 0 && height > 0) { "width and height must be positive" }
        require(source.size >= width * height) { "source is smaller than width * height" }
        if (width <= targetWidth) {
            return Sampled(source.copyOf(width * height), width, height)
        }
        val scale = width.toDouble() / targetWidth
        val outWidth = targetWidth
        val outHeight = maxOf(1, (height / scale).roundToInt())
        val out = IntArray(outWidth * outHeight)
        for (oy in 0 until outHeight) {
            val y0 = (oy * scale).toInt().coerceIn(0, height - 1)
            val y1 = minOf(height, ((oy + 1) * scale).toInt().coerceAtLeast(y0 + 1))
            for (ox in 0 until outWidth) {
                val x0 = (ox * scale).toInt().coerceIn(0, width - 1)
                val x1 = minOf(width, ((ox + 1) * scale).toInt().coerceAtLeast(x0 + 1))
                var sum = 0
                var count = 0
                for (y in y0 until y1) {
                    val row = y * width
                    for (x in x0 until x1) {
                        sum += source[row + x]
                        count++
                    }
                }
                out[oy * outWidth + ox] = if (count > 0) sum / count else 0
            }
        }
        return Sampled(out, outWidth, outHeight)
    }

    /** ImageAnalysis 프레임의 Y 평면(밝기)을 꺼냅니다. YUV_420_888 기준입니다. */
    fun lumaFromImageProxy(image: ImageProxy): IntArray? {
        val plane = image.planes.firstOrNull() ?: return null
        val width = image.width
        val height = image.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        if (width <= 0 || height <= 0 || pixelStride <= 0 || rowStride <= 0) return null
        val buffer = plane.buffer
        val limit = buffer.limit()
        val out = IntArray(width * height)
        for (y in 0 until height) {
            val rowStart = y * rowStride
            val rowOut = y * width
            for (x in 0 until width) {
                val index = rowStart + x * pixelStride
                if (index < limit) {
                    out[rowOut + x] = buffer.get(index).toInt() and 0xFF
                }
            }
        }
        return out
    }

    /** Bitmap을 회색조 밝기 배열로 바꿉니다. 촬영 직후 한 장 검사에 씁니다. */
    fun lumaFromBitmap(bitmap: Bitmap): IntArray {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val pixel = pixels[i]
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            out[i] = (0.299 * red + 0.587 * green + 0.114 * blue).roundToInt().coerceIn(0, 255)
        }
        return out
    }
}
