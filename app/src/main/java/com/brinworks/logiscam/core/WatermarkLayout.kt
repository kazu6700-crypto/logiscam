package com.brinworks.logiscam.core

import kotlin.math.max

/**
 * 사진 워터마크 v1(ui_benchmark_v1.md §5.9)의 비율 토큰입니다. 순수 Kotlin이라 단위 테스트로 검증합니다.
 * 모든 크기는 사진(또는 미리보기) 폭 W와 높이 H에 대한 비율입니다.
 */
object WatermarkLayout {

    /** 템플릿 라벨(입고검수 …) 2.4% W Bold */
    const val TITLE_RATIO = 0.024f

    /** 시각 5.2% W Bold — 1080px 사진에서 56px */
    const val TIME_RATIO = 0.052f

    /** 날짜 2.6% W Medium, 시각과 같은 줄 오른쪽 */
    const val DATE_RATIO = 0.026f

    /** 현장·메모 2.5% W Regular */
    const val BODY_RATIO = 0.025f

    /** 시간 신뢰 줄 2.2% W Medium */
    const val TRUST_RATIO = 0.022f

    /** 왼쪽 세로바 폭 0.37% W — 1080px 사진에서 4px */
    const val BAR_RATIO = 0.0037f

    /** 세로바와 글자 사이 0.9% W */
    const val GAP_RATIO = 0.009f

    /** 좌측 여백 3.5% W */
    const val MARGIN_X_RATIO = 0.035f

    /** 하단 여백 3.5% H */
    const val MARGIN_Y_RATIO = 0.035f

    /** 글자 블록 최대 폭 62% W */
    const val MAX_WIDTH_RATIO = 0.62f

    /** 글자 줄 높이 배수 */
    const val LINE_FACTOR = 1.22f

    /** 시각과 날짜 사이 간격 1.5% W */
    const val DATE_GAP_RATIO = 0.015f

    fun titleSize(width: Float, scale: Float = 1f): Float = width * TITLE_RATIO * scale
    fun timeSize(width: Float, scale: Float = 1f): Float = width * TIME_RATIO * scale
    fun dateSize(width: Float, scale: Float = 1f): Float = width * DATE_RATIO * scale
    fun bodySize(width: Float, scale: Float = 1f): Float = width * BODY_RATIO * scale
    fun trustSize(width: Float, scale: Float = 1f): Float = width * TRUST_RATIO * scale

    /** 세로바 폭: 최소 2px, 1080px 폭 사진에서 4px. */
    fun barWidth(width: Float, scale: Float = 1f): Float = max(2f, width * BAR_RATIO * scale)

    /** 글자 블록 최대 폭(세로바·간격은 제외). */
    fun maxTextWidth(width: Float, scale: Float = 1f): Float =
        width * MAX_WIDTH_RATIO - barWidth(width, scale) - width * GAP_RATIO * scale

    fun marginX(width: Float): Float = width * MARGIN_X_RATIO
    fun marginY(height: Float): Float = height * MARGIN_Y_RATIO
}
