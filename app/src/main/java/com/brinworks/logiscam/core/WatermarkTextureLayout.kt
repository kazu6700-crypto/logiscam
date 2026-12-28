package com.brinworks.logiscam.core

import kotlin.math.roundToInt

/** 프레임 좌표(왼쪽 위 원점)에서 텍스처가 차지하는 사각형입니다. */
data class TextureRegion(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * 동영상 프레임에 구워 넣는 워터마크 텍스처의 크기·위치 계산입니다. (v0.5.0)
 *
 * - 텍스처 폭은 프레임 폭 W 그대로, 높이는 `min(H, round(W × 0.62))`입니다.
 *   (스탬프는 맨 아래 기준으로 그려지고, 5단계 '아주 크게'에서도 충분한 높이입니다.)
 * - 텍스처 비트맵은 프레임 **맨 아래**에 붙어 있습니다. 비트맵 캔버스를
 *   `canvasTranslateY`만큼 위로 옮긴 뒤 `WatermarkRenderer.draw(canvas, W, H, ...)`를 호출하면
 *   사진과 똑같은 위치·비율(하단 여백 3.5% H, 시계 11.5% W 등)이 그대로 유지됩니다.
 * - OpenGL NDC(세로 -1 아래 ~ +1 위)에서 텍스처는 `-1`(바닥)부터 `ndcTop()`까지 펼칩니다.
 */
object WatermarkTextureLayout {

    /** 프레임 폭에 대한 텍스처 높이 비율 */
    const val HEIGHT_RATIO = 0.62f

    fun textureHeight(frameWidth: Int, frameHeight: Int): Int {
        if (frameWidth <= 0 || frameHeight <= 0) return 0
        return minOf(frameHeight, (frameWidth * HEIGHT_RATIO).roundToInt())
    }

    fun textureSize(frameWidth: Int, frameHeight: Int): VideoSize {
        if (frameWidth <= 0 || frameHeight <= 0) return VideoSize(0, 0)
        return VideoSize(frameWidth, textureHeight(frameWidth, frameHeight))
    }

    /** 프레임 좌표(왼쪽 위 원점)에서 텍스처 영역: 프레임 맨 아래 전체 폭 */
    fun region(frameWidth: Int, frameHeight: Int): TextureRegion {
        val h = textureHeight(frameWidth, frameHeight)
        return TextureRegion(0f, (frameHeight - h).toFloat(), frameWidth.toFloat(), frameHeight.toFloat())
    }

    /** 비트맵 캔버스에 워터마크를 그릴 때 위로 올리는 이동량(px, 0 이하). */
    fun canvasTranslateY(frameHeight: Int, textureHeight: Int): Float =
        -(frameHeight - textureHeight).toFloat()

    /** OpenGL NDC 세로 좌표: 텍스처 위쪽 끝 (바닥 -1 기준으로 2×h/H 만큼 올라감) */
    fun ndcTop(frameHeight: Int, textureHeight: Int): Float =
        if (frameHeight <= 0) 1f else -1f + 2f * textureHeight.toFloat() / frameHeight.toFloat()

    /** OpenGL NDC 세로 좌표: 텍스처 아래쪽 끝(프레임 바닥) */
    fun ndcBottom(): Float = -1f
}
