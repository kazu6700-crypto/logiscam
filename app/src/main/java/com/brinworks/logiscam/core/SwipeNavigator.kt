package com.brinworks.logiscam.core

import kotlin.math.abs

/**
 * v0.9.2: 촬영 결과 시트 미리보기 사진의 가로 스와이프 이동 규칙입니다(순수 Kotlin — 화면과 분리해 단위 테스트).
 *
 * - 세션 사진 목록([ShotSession.all])은 찍은 순서(오래된 사진이 앞, 최신 사진이 뒤)입니다.
 * - **왼쪽으로 드래그**(손가락이 오른쪽 → 왼쪽, `dx < 0`): 직전에 찍은 **이전 사진**(`index - 1`).
 * - **오른쪽으로 드래그**(손가락이 왼쪽 → 오른쪽, `dx > 0`): **다음 사진**(`index + 1`, 더 최근 사진).
 * - 첫 사진에서 더 이전 / 마지막 사진에서 더 다음으로는 가지 않고 제자리에 머뭅니다(무한 순환 없음).
 * - 세로 드래그(`|dy| >= |dx|`)와 짧은 탭·미세한 움직임(임계값 미만)은 사진을 넘기지 않습니다.
 * - 임계값 이상 움직이지 않았어도 아주 빠른 가로 플링(velocity)이면 한 장 넘깁니다.
 */
object SwipeNavigator {

    /** 이만큼(48dp) 이상 가로로 움직여야 사진을 넘깁니다. 화면 밀도를 곱해 px 로 씁니다. */
    const val THRESHOLD_DP: Float = 48f

    /** 빠른 플링으로 인정하는 가로 속도(px/초). */
    const val FLING_VELOCITY_PX_PER_SEC: Float = 1500f

    /** 빠른 플링이라도 이만큼(임계값의 1/4)은 움직여야 합니다. 아주 짧은 튕김 오작동 방지. */
    const val MIN_FLING_RATIO: Float = 0.25f

    enum class Direction { PREVIOUS, NEXT, NONE }

    /**
     * 손가락 이동(`dx` = 현재 x − 누른 x, `dy` = 현재 y − 누른 y)과 속도(`velocityX`, px/초)로
     * 넘길 방향을 정합니다.
     *
     * @param thresholdPx 사진을 넘기기 위한 최소 가로 이동 거리(px). 보통 `THRESHOLD_DP * density`.
     */
    fun direction(
        dx: Float,
        dy: Float,
        thresholdPx: Float,
        velocityX: Float = 0f,
        flingVelocityPxPerSec: Float = FLING_VELOCITY_PX_PER_SEC
    ): Direction {
        if (!dx.isFinite() || !dy.isFinite()) return Direction.NONE
        val adx = abs(dx)
        val ady = abs(dy)
        // 세로로 더 많이 움직였으면 시트 스크롤·닫기 제스처에 맡깁니다.
        if (adx <= ady) return Direction.NONE
        val distanceEnough = adx >= thresholdPx
        val sameWayVelocity = velocityX.isFinite() && (velocityX < 0f) == (dx < 0f)
        val fastFling = sameWayVelocity &&
            abs(velocityX) >= flingVelocityPxPerSec &&
            adx >= thresholdPx * MIN_FLING_RATIO
        if (!distanceEnough && !fastFling) return Direction.NONE
        return if (dx < 0f) Direction.PREVIOUS else Direction.NEXT
    }

    /**
     * 현재 `index`(0부터)에서 스와이프 뒤 보여 줄 사진 위치를 돌려줍니다.
     * 사진이 1장 이하이거나 index 가 범위 밖이면 그대로 돌려줍니다.
     */
    fun targetIndex(
        index: Int,
        count: Int,
        dx: Float,
        dy: Float,
        thresholdPx: Float,
        velocityX: Float = 0f,
        flingVelocityPxPerSec: Float = FLING_VELOCITY_PX_PER_SEC
    ): Int {
        if (count <= 1 || index !in 0 until count) return index
        return when (direction(dx, dy, thresholdPx, velocityX, flingVelocityPxPerSec)) {
            Direction.PREVIOUS -> (index - 1).coerceAtLeast(0)
            Direction.NEXT -> (index + 1).coerceAtMost(count - 1)
            Direction.NONE -> index
        }
    }

    /** 화면 위치(1부터)를 `3 / 3` 처럼 보여 줄 때 쓰는 1부터 세는 번호입니다. 범위 밖이면 0. */
    fun oneBasedPosition(index: Int, count: Int): Int = if (index in 0 until count) index + 1 else 0
}
