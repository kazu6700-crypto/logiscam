package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.Canvas
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTextureLayout

/**
 * 동영상 프레임에 구워 넣을 워터마크 텍스처 비트맵을 만듭니다. (v0.5.0)
 *
 * - 텍스처는 프레임 폭 W · 높이 [WatermarkTextureLayout.textureHeight]의 투명 비트맵이고,
 *   프레임 **맨 아래**에 붙습니다.
 * - 캔버스를 [WatermarkTextureLayout.canvasTranslateY]만큼 위로 옮긴 뒤
 *   [WatermarkRenderer.draw]를 프레임 전체 크기(W×H) 기준으로 호출하므로,
 *   사진에 구워지는 스탬프와 같은 위치·비율·색(WYSIWYG)입니다.
 * - 메모·현장명·글자 크기는 녹화 시작 시점의 [WatermarkData]로 고정하고,
 *   시각이 바뀔 때(분이 넘어갈 때)만 다시 그려 GL 텍스처를 갱신합니다.
 */
object VideoWatermarkTexture {

    fun render(
        frameWidth: Int,
        frameHeight: Int,
        data: WatermarkData,
        language: AppLanguage
    ): Bitmap? {
        val size = WatermarkTextureLayout.textureSize(frameWidth, frameHeight)
        if (size.width <= 0 || size.height <= 0) return null
        return try {
            val bitmap = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(0f, WatermarkTextureLayout.canvasTranslateY(frameHeight, size.height))
            WatermarkRenderer.draw(canvas, frameWidth.toFloat(), frameHeight.toFloat(), data, language)
            bitmap
        } catch (_: Throwable) {
            null
        }
    }
}
