package com.brinworks.logiscam.core

import kotlin.math.max

/**
 * 사진 워터마크 v0.4.4(타임마크 벤치마크 개편)의 비율 토큰입니다. 순수 Kotlin이라 단위 테스트로 검증합니다.
 * 모든 크기는 사진(또는 미리보기) 폭 W와 높이 H에 대한 비율이고, [StampSize]의 scale(0.72~1.32)을 곱합니다.
 *
 * 모양(왼쪽 아래, 배경 박스 없음):
 * ```
 * 입구 검수                         ← 메모(머리글) 6.0% W Bold #8CB8FF
 * 10:30  ▐  2026.12.28            ← 큰 시계 11.5% W Bold 흰색 · 파란 세로바 0.5% W · 날짜 4.8% W
 *        ▐  월요일                  ← 요일(같은 크기, 요일이 또렷하게)
 * 현장 이천 보세창고 A동             ← 현장명 3.0% W Regular
 * 경기도 이천시 백사면 도립리          ← 주소 줄 3.0% W Medium, 흰빛(의미색 없음) — v0.5.2
 * ```
 */
object WatermarkLayout {

    /** 메모(머리글) 6.0% W Bold — 1080px 사진에서 65px */
    const val MEMO_RATIO = 0.060f

    /** 큰 시계(시:분) 11.5% W Bold — 1080px 사진에서 124px(400dpi 기기에서 약 50sp) */
    const val TIME_RATIO = 0.115f

    /** 날짜·요일 두 줄 4.8% W Medium — 1080px 사진에서 52px */
    const val DATE_RATIO = 0.048f

    /** 현장명 3.0% W Regular */
    const val BODY_RATIO = 0.030f

    /** 주소 줄 3.0% W Medium — v0.5.2: 예전 시간 신뢰 줄(2.6% W, 초록색) 자리를 대신합니다. */
    const val ADDRESS_RATIO = 0.030f

    /** v0.7.0: 로고(브랜드 표식) 글자 4.2% W Bold — 1080px 사진에서 약 45px. 켰을 때만 그립니다. */
    const val LOGO_RATIO = 0.042f

    /** 시계와 날짜 사이 파란 세로바 0.5% W — 1080px 사진에서 5px */
    const val BAR_RATIO = 0.005f

    /** 세로바 양쪽 간격 1.4% W */
    const val GAP_RATIO = 0.014f

    /** 좌측 여백 3.5% W */
    const val MARGIN_X_RATIO = 0.035f

    /** 하단 여백 3.5% H */
    const val MARGIN_Y_RATIO = 0.035f

    /** 글자 블록 최대 폭 90% W (좌측 여백을 뺀 가용 폭) — 큰 스탬프도 사진 밖으로 넘치지 않게 */
    const val MAX_WIDTH_RATIO = 0.90f

    /** 줄 높이 배수 1.30 — v0.4.4 여유 있게 */
    const val LINE_FACTOR = 1.30f

    /** 날짜·요일 두 줄 사이 배수 */
    const val DATE_LINE_FACTOR = 1.18f

    /** 메모와 시계 블록 사이 여백 1.2% W */
    const val MEMO_GAP_RATIO = 0.012f

    fun memoSize(width: Float, scale: Float = 1f): Float = width * MEMO_RATIO * scale
    fun timeSize(width: Float, scale: Float = 1f): Float = width * TIME_RATIO * scale
    fun dateSize(width: Float, scale: Float = 1f): Float = width * DATE_RATIO * scale
    fun bodySize(width: Float, scale: Float = 1f): Float = width * BODY_RATIO * scale
    fun addressSize(width: Float, scale: Float = 1f): Float = width * ADDRESS_RATIO * scale
    fun logoSize(width: Float, scale: Float = 1f): Float = width * LOGO_RATIO * scale

    /** 세로바 폭: 최소 2px, 1080px 폭 사진에서 약 5px. */
    fun barWidth(width: Float, scale: Float = 1f): Float = max(2f, width * BAR_RATIO * scale)

    /** 세로바 양쪽 간격. */
    fun gap(width: Float, scale: Float = 1f): Float = width * GAP_RATIO * scale

    /** 글자 블록 최대 폭(좌측 여백 제외). */
    fun maxTextWidth(width: Float, scale: Float = 1f): Float =
        max(1f, width * MAX_WIDTH_RATIO - marginX(width))

    fun marginX(width: Float): Float = width * MARGIN_X_RATIO
    fun marginY(height: Float): Float = height * MARGIN_Y_RATIO
}
