package com.brinworks.logiscam.util

import android.graphics.Bitmap
import com.brinworks.logiscam.core.EnhanceAnalysis
import com.brinworks.logiscam.core.EnhanceMode
import com.brinworks.logiscam.core.PhotoEnhance
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * v0.7.0: Android [Bitmap]에 온디바이스 자동 보정([PhotoEnhance])을 적용하는 다리입니다.
 *
 * - 계산은 전부 [PhotoEnhance]의 순수 Kotlin에 있고 이 파일은 픽셀을 꺼내고 다시 넣기만 합니다.
 * - **핵심 순서**: 촬영 직후 원본 사진만 먼저 보정([enhance])한 뒤, 워터마크([WatermarkRenderer])를 마지막에 얹습니다.
 *   그래야 글자 번짐·왜곡이 원천적으로 생기지 않습니다.
 * - OOM·예외가 나면 앱을 죽이지 않고 원본([source])을 그대로 돌려줍니다.
 * - 미리보기·분석은 폭 [ShotQualityAnalyzer.TARGET_WIDTH]px로 줄인 사본으로 해서 메모리를 아낍니다.
 */
object PhotoEnhancer {

    /** 사진을 분석해 평균 밝기·역광 여부·권장 강도를 구합니다. 실패하면 [EnhanceAnalysis.EMPTY]입니다. */
    fun analyze(bitmap: Bitmap): EnhanceAnalysis {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return EnhanceAnalysis.EMPTY
        var sampled: Bitmap? = null
        return try {
            val targetWidth = ShotQualityAnalyzer.TARGET_WIDTH
            val work = if (width > targetWidth) {
                val targetHeight = max(1, (height * (targetWidth.toDouble() / width)).roundToInt())
                Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true).also { sampled = it }
            } else {
                bitmap
            }
            val luma = ShotQualityAnalyzer.lumaFromBitmap(work)
            PhotoEnhance.analyze(luma, work.width, work.height)
        } catch (_: RuntimeException) {
            EnhanceAnalysis.EMPTY
        } catch (_: OutOfMemoryError) {
            EnhanceAnalysis.EMPTY
        } finally {
            val copy = sampled
            if (copy != null && copy !== bitmap && !copy.isRecycled) copy.recycle()
        }
    }

    /**
     * [source]에 [mode] 보정을 적용한 **새 비트맵**을 돌려줍니다.
     * - [EnhanceMode.OFF]이면 원본 [source] 자체를 그대로 돌려줍니다(복사 없음).
     * - 보정에 실패하면(예외·OOM) 원본 [source]를 그대로 돌려줍니다.
     * - 결과가 새 비트맵인지 확인하려면 `enhanced !== source`를 보면 됩니다.
     */
    fun enhance(
        source: Bitmap,
        mode: EnhanceMode,
        analysis: EnhanceAnalysis? = null
    ): Bitmap {
        if (mode == EnhanceMode.OFF) return source
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source
        return try {
            val pixels = IntArray(width * height)
            source.getPixels(pixels, 0, width, 0, 0, width, height)
            val resolved = analysis ?: PhotoEnhance.analyzeRgba(pixels, width, height)
            val out = PhotoEnhance.apply(pixels, width, height, mode, resolved)
            val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            result.setPixels(out, 0, width, 0, 0, width, height)
            result
        } catch (_: RuntimeException) {
            source
        } catch (_: OutOfMemoryError) {
            source
        }
    }
}
