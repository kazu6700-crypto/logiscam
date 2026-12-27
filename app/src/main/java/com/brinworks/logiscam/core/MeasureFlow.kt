package com.brinworks.logiscam.core

import kotlin.math.hypot

/**
 * 사진 측정 3단계 상태머신(v0.4.2)입니다.
 *
 * 1) [MeasureStep.REFERENCE]  기준물 선택 — 사진에 함께 찍은 기준물(운송장/A4/카드)을 고르고 안내를 봅니다.
 * 2) [MeasureStep.CORNERS]    기준물 네 모서리 찍기 — 자동 감지 또는 ① 왼쪽 위 → ② 오른쪽 위 → ③ 오른쪽 아래 → ④ 왼쪽 아래.
 * 3) [MeasureStep.MEASURE]    재고 싶은 물체 끝~끝 찍기 — 가로·세로·높이를 두 점씩(높이는 건너뛰기 가능).
 *
 * v0.4.1 까지는 자동 감지 뒤 `측정 시작` 버튼이 없어지거나(수동 지정), 네 모서리를 찍는 즉시 말없이
 * 측정 단계로 넘어가 값이 `—`로 남는 막힘이 있었습니다. 이 상태머신은 단계·모서리 개수·유효성·
 * 측정 점·값을 한 곳에서 관리해 화면이 항상 다음 행동을 큰 버튼 하나로 보여 줄 수 있게 합니다.
 * Android 의존성이 없는 순수 Kotlin이라 단위 테스트로 검증합니다.
 */
enum class MeasureStep(val number: Int) { REFERENCE(1), CORNERS(2), MEASURE(3) }

/** 기준물 네 모서리를 찍는 순서입니다. */
enum class CornerSlot(val number: Int, val ko: String, val en: String) {
    TOP_LEFT(1, "왼쪽 위", "top-left"),
    TOP_RIGHT(2, "오른쪽 위", "top-right"),
    BOTTOM_RIGHT(3, "오른쪽 아래", "bottom-right"),
    BOTTOM_LEFT(4, "왼쪽 아래", "bottom-left");

    fun label(language: AppLanguage): String = if (language == AppLanguage.KOREAN) ko else en

    /** 순서를 나타내는 원숫자입니다. ①②③④ */
    fun marker(): String = CIRCLED[number - 1]

    companion object {
        private val CIRCLED = listOf("①", "②", "③", "④")
        fun at(index: Int): CornerSlot? = entries.getOrNull(index)
    }
}

/** 측정할 세 변입니다. pairIndex 는 [MeasureFlowState.values] 의 칸 번호와 같습니다. */
enum class MeasureSide(val pairIndex: Int, val ko: String, val en: String) {
    WIDTH(0, "가로", "Width"),
    DEPTH(1, "세로", "Depth"),
    HEIGHT(2, "높이", "Height");

    fun label(language: AppLanguage): String = if (language == AppLanguage.KOREAN) ko else en
}

/** 화면에 쉬운 말로 보여 줄 오류입니다. */
enum class MeasureFlowError { CORNERS_INVALID }

data class MeasureFlowState(
    val step: MeasureStep = MeasureStep.REFERENCE,
    val refType: ReferenceType = ReferenceType.SHIPPING_LABEL,
    val longHorizontal: Boolean = true,
    val orientationUserSet: Boolean = false,
    /** 기준물 모서리 점(0~4개). 수동으로 찍는 중이면 누른 순서 그대로, 4개가 유효하면 시계 방향으로 정렬됩니다. */
    val corners: List<Vec2> = emptyList(),
    /** 자동 감지로 모서리를 채웠는지입니다. true면 사용자는 확인만 하고 다음 단계로 갑니다. */
    val cornersAuto: Boolean = false,
    val cornersValid: Boolean = false,
    val cornersDetecting: Boolean = false,
    /** 물체 측정 점(0~6개, 두 개가 한 변). */
    val measurePoints: List<Vec2> = emptyList(),
    /** 가로·세로·높이(mm). 아직 계산하지 않은 칸은 null 입니다. */
    val values: List<Double?> = listOf(null, null, null),
    val heightSkipped: Boolean = false,
    val error: MeasureFlowError? = null
) {
    /** 네 모서리로 만든 평면 축척입니다. 모서리가 유효하지 않으면 null. */
    val calibration: PlaneCalibration?
        get() = if (cornersValid && corners.size == 4) calibratePlane(refType, corners, longHorizontal) else null

    val cornersCount: Int get() = corners.size

    /** 지금 눌러야 할 모서리입니다. 자동 감지·유효 완료 상태면 null. */
    val nextCorner: CornerSlot?
        get() = if (step == MeasureStep.CORNERS && !cornersAuto && !cornersValid) CornerSlot.at(corners.size) else null

    /** 지금 재고 있는 변입니다. 세 변을 다 쟀거나 높이를 건너뛰었으면 null. */
    val activeSide: MeasureSide?
        get() {
            if (step != MeasureStep.MEASURE) return null
            val count = measurePoints.size
            if (count >= 6 || (heightSkipped && count >= 4)) return null
            return MeasureSide.entries[count / 2]
        }

    /** 지금 변의 첫 점을 기다리는 중인지(짝수 번째 점)입니다. */
    val waitingForFirstPoint: Boolean get() = measurePoints.size % 2 == 0

    /** 저장할 수 있는지(가로·세로 두 값이 모두 계산됨)입니다. */
    val canSave: Boolean get() = MeasureSavePolicy.canSave(values.getOrNull(0), values.getOrNull(1))

    /** 방금 끝낸 변(중앙 결과 칩에 띄움)입니다. 다음 변의 첫 점을 찍은 중이면 직전에 끝낸 변입니다. */
    val latestCompletedSide: MeasureSide?
        get() {
            if (step != MeasureStep.MEASURE || measurePoints.size < 2) return null
            val pairIndex = measurePoints.size / 2 - 1
            return MeasureSide.entries.getOrNull(pairIndex)?.takeIf { values.getOrNull(pairIndex) != null }
        }

    /** 높이 건너뛰기를 할 수 있는지(가로·세로가 계산됐고 아직 높이를 끝내지 않음)입니다. */
    val canSkipHeight: Boolean
        get() = step == MeasureStep.MEASURE && !heightSkipped &&
            MeasureSavePolicy.canSkipHeight(values.getOrNull(0), values.getOrNull(1)) &&
            measurePoints.size < 6
}

object MeasureFlow {

    /** 네 모서리 사각형의 최소 넓이(제곱 픽셀)입니다. 너무 작으면 축척이 불안정해 거절합니다. */
    const val MIN_QUAD_AREA_PX2 = 400.0

    /** 사각형의 최소 변 길이(픽셀)입니다. */
    const val MIN_EDGE_PX = 8.0

    fun start(
        refType: ReferenceType = ReferenceType.SHIPPING_LABEL,
        longHorizontal: Boolean = true,
        orientationUserSet: Boolean = false
    ): MeasureFlowState = MeasureFlowState(
        step = MeasureStep.REFERENCE,
        refType = refType,
        longHorizontal = longHorizontal,
        orientationUserSet = orientationUserSet
    )

    /** 1단계에서 기준물 칩을 고릅니다. 어느 단계에서 눌러도 1단계로 돌아가 처음부터 다시 잡습니다. */
    fun selectReference(state: MeasureFlowState, type: ReferenceType): MeasureFlowState =
        state.copy(
            step = MeasureStep.REFERENCE,
            refType = type,
            corners = emptyList(),
            cornersAuto = false,
            cornersValid = false,
            cornersDetecting = false,
            measurePoints = emptyList(),
            values = listOf(null, null, null),
            heightSkipped = false,
            error = null
        )

    /** 1단계 → 2단계. 모서리 자동 감지를 시작할 준비가 된 상태입니다. */
    fun confirmReference(state: MeasureFlowState): MeasureFlowState =
        if (state.step != MeasureStep.REFERENCE) state
        else state.copy(
            step = MeasureStep.CORNERS,
            corners = emptyList(),
            cornersAuto = false,
            cornersValid = false,
            cornersDetecting = false,
            measurePoints = emptyList(),
            values = listOf(null, null, null),
            heightSkipped = false,
            error = null
        )

    /** 2단계에서 자동 감지를 시작합니다. */
    fun setDetecting(state: MeasureFlowState): MeasureFlowState =
        if (state.step != MeasureStep.CORNERS) state
        else state.copy(
            corners = emptyList(),
            cornersAuto = false,
            cornersValid = false,
            cornersDetecting = true,
            error = null
        )

    /**
     * 자동 감지 결과를 반영합니다. [ordered]가 없거나 너무 작으면 수동 네 모서리(0/4)로 전환합니다.
     */
    fun onAutoDetected(state: MeasureFlowState, ordered: List<Vec2>?): MeasureFlowState {
        if (state.step != MeasureStep.CORNERS) return state
        if (ordered != null && ordered.size == 4 && isQuadBigEnough(ordered)) {
            val inferred = if (state.orientationUserSet) state.longHorizontal else inferLongHorizontal(ordered)
            val calibration = calibratePlane(state.refType, ordered, inferred)
            if (calibration != null) {
                return state.copy(
                    corners = ordered,
                    cornersAuto = true,
                    cornersValid = true,
                    cornersDetecting = false,
                    longHorizontal = inferred,
                    error = null
                )
            }
        }
        return state.copy(
            corners = emptyList(),
            cornersAuto = false,
            cornersValid = false,
            cornersDetecting = false,
            error = null
        )
    }

    /**
     * 수동으로 모서리 한 점을 찍습니다. 네 번째 점이면 자동 정렬(orderQuad)과 축척(calibratePlane)을 검사합니다.
     * 사각형이 아니거나 너무 가깝거나 겹치면 [MeasureFlowError.CORNERS_INVALID]로 모서리를 비웁니다.
     */
    fun addManualCorner(
        state: MeasureFlowState,
        point: Vec2,
        minAreaPx2: Double = MIN_QUAD_AREA_PX2
    ): MeasureFlowState {
        if (state.step != MeasureStep.CORNERS || state.cornersAuto || state.cornersValid) return state
        if (state.corners.size >= 4) return state
        val next = state.corners + point
        if (next.size < 4) return state.copy(corners = next, error = null)
        val ordered = orderQuad(next)
        if (ordered == null || !isQuadBigEnough(ordered, minAreaPx2)) {
            return state.copy(corners = emptyList(), cornersValid = false, error = MeasureFlowError.CORNERS_INVALID)
        }
        val inferred = if (state.orientationUserSet) state.longHorizontal else inferLongHorizontal(ordered)
        val calibration = calibratePlane(state.refType, ordered, inferred)
            ?: return state.copy(corners = emptyList(), cornersValid = false, error = MeasureFlowError.CORNERS_INVALID)
        // calibratePlane 은 orderQuad 결과에 대해 다시 정렬하므로 ordered 와 같은 순서입니다.
        return state.copy(
            corners = calibration.orderedCorners,
            cornersAuto = false,
            cornersValid = true,
            longHorizontal = inferred,
            error = null
        )
    }

    /**
     * 모서리 점을 손가락으로 끌어 옮겼을 때 다시 검사합니다. 유효하면 축척이 갱신되고,
     * 너무 가깝거나 겹치면 [MeasureFlowError.CORNERS_INVALID]로 표시하되 점은 그대로 둡니다(더 끌어 고칠 수 있게).
     */
    fun updateCorners(
        state: MeasureFlowState,
        points: List<Vec2>,
        minAreaPx2: Double = MIN_QUAD_AREA_PX2
    ): MeasureFlowState {
        if (state.step != MeasureStep.CORNERS) return state
        if (points.size != 4) return state.copy(corners = points.take(4), cornersValid = false, error = null)
        val ordered = orderQuad(points)
        if (ordered == null || !isQuadBigEnough(ordered, minAreaPx2)) {
            return state.copy(corners = points, cornersValid = false, error = MeasureFlowError.CORNERS_INVALID)
        }
        val inferred = if (state.orientationUserSet) state.longHorizontal else inferLongHorizontal(ordered)
        calibratePlane(state.refType, ordered, inferred)
            ?: return state.copy(corners = points, cornersValid = false, error = MeasureFlowError.CORNERS_INVALID)
        return state.copy(
            corners = points,
            cornersValid = true,
            longHorizontal = inferred,
            cornersAuto = state.cornersAuto,
            error = null
        )
    }

    /** 모서리 되돌리기. 자동 감지 상태에서 누르면 직접 찍기(0/4)로 돌아갑니다. */
    fun undoCorner(state: MeasureFlowState): MeasureFlowState {
        if (state.step != MeasureStep.CORNERS) return state
        if (state.cornersAuto) {
            return state.copy(corners = emptyList(), cornersAuto = false, cornersValid = false, cornersDetecting = false, error = null)
        }
        if (state.corners.isEmpty()) return state.copy(error = null)
        return state.copy(corners = state.corners.dropLast(1), cornersValid = false, error = null)
    }

    /** 직접 찍기로 초기화합니다(0/4). */
    fun resetCorners(state: MeasureFlowState): MeasureFlowState =
        if (state.step != MeasureStep.CORNERS) state
        else state.copy(corners = emptyList(), cornersAuto = false, cornersValid = false, cornersDetecting = false, error = null)

    /** 기준물 긴 변 방향을 뒤집습니다. 모서리가 이미 있으면 축척·값을 다시 계산합니다. */
    fun toggleOrientation(state: MeasureFlowState): MeasureFlowState {
        val next = state.copy(longHorizontal = !state.longHorizontal, orientationUserSet = true, error = null)
        return when (state.step) {
            MeasureStep.MEASURE -> recomputeValues(next)
            MeasureStep.CORNERS -> {
                if (state.cornersValid && state.corners.size == 4) {
                    val calibration = calibratePlane(next.refType, state.corners, next.longHorizontal)
                    if (calibration != null) next.copy(cornersValid = true) else next.copy(cornersValid = false)
                } else next
            }
            MeasureStep.REFERENCE -> next
        }
    }

    /** 2단계 → 3단계. 모서리가 유효할 때만 넘어갑니다. */
    fun confirmCorners(state: MeasureFlowState): MeasureFlowState =
        if (state.step == MeasureStep.CORNERS && state.cornersValid) {
            state.copy(
                step = MeasureStep.MEASURE,
                measurePoints = emptyList(),
                values = listOf(null, null, null),
                heightSkipped = false,
                error = null
            )
        } else state

    /** 3단계에서 물체의 끝점을 하나 찍습니다. 두 점이 차면 그 변의 값(mm)이 바로 계산됩니다. */
    fun addMeasurePoint(state: MeasureFlowState, point: Vec2): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        val max = if (state.heightSkipped) 4 else 6
        if (state.measurePoints.size >= max) return state
        return recomputeValues(state.copy(measurePoints = state.measurePoints + point))
    }

    /** 3단계에서 점을 손가락으로 옮겼을 때 점 목록·값을 다시 계산합니다. */
    fun updateMeasurePoints(state: MeasureFlowState, points: List<Vec2>): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        val max = if (state.heightSkipped) 4 else 6
        return recomputeValues(state.copy(measurePoints = points.take(max)))
    }

    /** 3단계 되돌리기. 높이를 건너뛴 상태에서 네 점 아래로 줄어들면 건너뛰기도 풀립니다. */
    fun undoMeasure(state: MeasureFlowState): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE || state.measurePoints.isEmpty()) return state
        val nextPoints = state.measurePoints.dropLast(1)
        val skip = state.heightSkipped && nextPoints.size >= 4
        return recomputeValues(state.copy(measurePoints = nextPoints, heightSkipped = skip))
    }

    /** 높이 건너뛰기. 가로·세로가 계산됐을 때만 높이 점(5·6번째)을 버리고 건너뜁니다. */
    fun skipHeight(state: MeasureFlowState): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        if (!MeasureSavePolicy.canSave(state.values.getOrNull(0), state.values.getOrNull(1))) return state
        val trimmed = if (state.measurePoints.size > 4) state.measurePoints.take(4) else state.measurePoints
        return recomputeValues(state.copy(measurePoints = trimmed, heightSkipped = true))
    }

    /** 사각형이 너무 작거나 한 변이 짧지 않은지 확인합니다. */
    fun isQuadBigEnough(ordered: List<Vec2>, minAreaPx2: Double = MIN_QUAD_AREA_PX2): Boolean {
        if (ordered.size != 4) return false
        if (polygonArea(ordered) < minAreaPx2) return false
        for (i in 0 until 4) {
            val a = ordered[i]
            val b = ordered[(i + 1) % 4]
            if (hypot(b.x - a.x, b.y - a.y) < MIN_EDGE_PX) return false
        }
        return true
    }

    private fun recomputeValues(state: MeasureFlowState): MeasureFlowState {
        val calibration = state.calibration
        val values = (0 until 3).map { pairIndex ->
            val first = pairIndex * 2
            val second = first + 1
            if (calibration != null && state.measurePoints.size > second) {
                calibration.distanceMm(state.measurePoints[first], state.measurePoints[second])
            } else null
        }
        return state.copy(values = values)
    }
}
