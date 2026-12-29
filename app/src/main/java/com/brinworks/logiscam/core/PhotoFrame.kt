package com.brinworks.logiscam.core

import kotlin.math.roundToInt

/**
 * 사진 뷰파인더 영역 계산입니다. (v0.5.3 — 보이는 구도 = 저장되는 구도 1:1)
 *
 * 날짜·사진 측정 모드의 저장 사진은 CameraX ImageCapture의 4:3 센서 프레임입니다(세로 화면이라 3:4).
 * 그런데 v0.5.2까지는 PreviewView가 화면 전체(9:20 꼴)를 `FILL_CENTER`로 채워 좌우가 잘린 중앙 부분만 보여 주었고,
 * 그 안에 그린 스탬프도 화면 크기(폭 1080px, 높이=화면-하단독) 기준이라 저장 사진(예: 1368×1824)과
 * 위치·비율이 서로 맞지 않았습니다.
 *
 * 그래서 뷰파인더를 **저장 사진과 같은 비율(3:4)** 의 직사각형으로 만들고, 위쪽 상단바와 아래쪽 하단 독
 * 사이의 빈 공간 안에서 가장 크게 가운데 정렬합니다. 사진 미리보기·격자·스탬프 미리보기가 모두 이 직사각형을
 * 기준으로 그려지므로 화면에서 보는 스탬프 위치·크기가 저장 사진 속 스탬프와 비율까지 같습니다.
 *
 * 순수 Kotlin(Android 클래스 없음)이라 단위 테스트로 계산을 검증합니다.
 */
object PhotoFrame {

    /** 세로 화면에서 저장 사진의 가로/세로 비율 — 4:3 촬영을 세로로 세운 3:4 = 0.75 */
    const val ASPECT_RATIO = 3f / 4f

    /** 화면 픽셀 기준 직사각형(왼쪽 위 원점). */
    data class Rect(val left: Int, val top: Int, val width: Int, val height: Int) {
        val right: Int get() = left + width
        val bottom: Int get() = top + height
        val aspectRatio: Float get() = if (height <= 0) 0f else width.toFloat() / height
        val isEmpty: Boolean get() = width <= 0 || height <= 0
    }

    /**
     * [containerWidth]×[containerHeight] 화면에서 위 [topInset], 아래 [bottomInset]을 뺀 공간 안에
     * [aspectRatio](가로/세로) 직사각형을 가장 크게 가운데 정렬한 위치를 돌려줍니다.
     *
     * - 가로는 화면 폭을 넘지 않습니다.
     * - 세로가 모자라면 세로에 맞추고 가로를 줄입니다(좁은 화면에서도 상단바·하단 독과 겹치지 않음).
     * - 화면 밖으로 넘치지 않게 모든 값을 0 이상으로 자릅니다.
     */
    fun fit(
        containerWidth: Int,
        containerHeight: Int,
        topInset: Int,
        bottomInset: Int,
        aspectRatio: Float = ASPECT_RATIO
    ): Rect {
        if (containerWidth <= 0 || containerHeight <= 0) return Rect(0, 0, 0, 0)
        val ratio = if (aspectRatio.isFinite() && aspectRatio > 0f) aspectRatio else ASPECT_RATIO
        val top = topInset.coerceIn(0, containerHeight)
        val bottom = (containerHeight - bottomInset.coerceIn(0, containerHeight)).coerceAtLeast(top)
        val availableHeight = bottom - top
        if (availableHeight <= 0) return Rect(0, top, 0, 0)

        var width = containerWidth
        var height = (width / ratio).roundToInt()
        if (height > availableHeight) {
            height = availableHeight
            width = (height * ratio).roundToInt().coerceIn(0, containerWidth)
        }
        if (width <= 0 || height <= 0) return Rect(0, top, 0, 0)
        val left = (containerWidth - width) / 2
        val y = top + (availableHeight - height) / 2
        return Rect(left, y, width, height)
    }
}
