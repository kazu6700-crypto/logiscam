package com.brinworks.logiscam.core

import kotlin.math.hypot

/**
 * 사진 측정 3단계 상태머신(v0.4.2)입니다.
 *
 * 1) [MeasureStep.REFERENCE]  기준물 선택 — 사진에 함께 찍은 기준물(운송장/A4/카드) 또는 내 손(검지/한 뼘)을 고르고 안내를 봅니다.
 * 2) [MeasureStep.CORNERS]    기준물 네 모서리 찍기 — 자동 감지 또는 ① 왼쪽 위 → ② 오른쪽 위 → ③ 오른쪽 아래 → ④ 왼쪽 아래.
 *    [MeasureStep.HAND_REF]    내 손 빠른 측정(v0.4.3) — 사진 속 손가락(또는 한 뼘) 시작점 → 끝점 두 번 탭. 픽셀 거리만 씁니다.
 * 3) [MeasureStep.MEASURE]    재고 싶은 물체 끝~끝 찍기 — 가로·세로·높이를 두 점씩(높이는 건너뛰기 가능).
 *
 * 카드/A4/운송장은 네 모서리 호모그래피로 mm를 계산하고, 내 손 기준은 [LinearScaleMeasure]의
 * 단순 비례(`손가락 cm × 물체 픽셀 ÷ 손가락 픽셀`)로 추정합니다. 기존 카드/A4 흐름은 그대로 보존합니다.
 */
enum class MeasureStep(val number: Int) { REFERENCE(1), CORNERS(2), HAND_REF(2), MEASURE(3) }

/** 기준물 네 모서리를 찍는 순서입니다. (v0.6.7: 몽골어 mn 추가) */
enum class CornerSlot(val number: Int, val ko: String, val en: String, val zh: String, val mn: String) {
    TOP_LEFT(1, "왼쪽 위", "top-left", "左上", "Зүүн дээд"),
    TOP_RIGHT(2, "오른쪽 위", "top-right", "右上", "Баруун дээд"),
    BOTTOM_RIGHT(3, "오른쪽 아래", "bottom-right", "右下", "Баруун доод"),
    BOTTOM_LEFT(4, "왼쪽 아래", "bottom-left", "左下", "Зүүн доод");

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> ko
        AppLanguage.ENGLISH -> en
        AppLanguage.CHINESE -> zh
        AppLanguage.MONGOLIAN -> mn
    }

    /** 순서를 나타내는 원숫자입니다. ①②③④ */
    fun marker(): String = CIRCLED[number - 1]

    companion object {
        private val CIRCLED = listOf("①", "②", "③", "④")
        fun at(index: Int): CornerSlot? = entries.getOrNull(index)
    }
}

/** 측정할 세 변입니다. pairIndex 는 [MeasureFlowState.values] 의 칸 번호와 같습니다. (v0.6.7: 몽골어 mn 추가) */
enum class MeasureSide(val pairIndex: Int, val ko: String, val en: String, val zh: String, val mn: String) {
    WIDTH(0, "가로", "Width", "宽度", "Өргөн"),
    DEPTH(1, "세로", "Depth", "深度", "Гүн"),
    HEIGHT(2, "높이", "Height", "高度", "Өндөр");

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> ko
        AppLanguage.ENGLISH -> en
        AppLanguage.CHINESE -> zh
        AppLanguage.MONGOLIAN -> mn
    }
}

/** 화면에 쉬운 말로 보여 줄 오류입니다. */
enum class MeasureFlowError {
    /** 네 모서리가 너무 가깝거나 겹쳐 사각형이 만들어지지 않았습니다. */
    CORNERS_INVALID,
    /** 내 손 기준: 손가락 시작점·끝점이 너무 가까워 픽셀 기준 길이를 만들 수 없습니다. */
    HAND_REF_TOO_SHORT,
    /** 물체의 시작점·끝점이 너무 가까워 구간으로 인정하지 않습니다(내 손 모드). */
    MEASURE_TOO_SHORT
}

data class MeasureFlowState(
    val step: MeasureStep = MeasureStep.REFERENCE,
    val refType: ReferenceType = ReferenceType.SHIPPING_LABEL,
    val longHorizontal: Boolean = true,
    val orientationUserSet: Boolean = false,
    /** 내 손 모드에서 저장해 둔 기준 길이(cm)입니다. 카드/A4 모드에서는 null 입니다. */
    val handLengthCm: Double? = null,
    /** 내 손 기준 두 점(시작·끝). 2점이면 픽셀 거리([handReferencePx])가 정해집니다. */
    val handRefPoints: List<Vec2> = emptyList(),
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
    val error: MeasureFlowError? = null,
    /** v0.5.1: 3단계에서 하단 `가로/세로/높이` 칸을 눌러 강조한 변입니다. null 이면 흐름에 따라 정합니다. */
    val focusedSide: MeasureSide? = null
) {
    /** 내 손 빠른 측정 모드인지 여부입니다. */
    val isHandMode: Boolean get() = refType.isHand

    val hand: HandReference? get() = refType.hand

    /** 손가락 기준 두 점 사이의 픽셀 거리입니다. 두 점이 다 찍히지 않았으면 null. */
    val handReferencePx: Double?
        get() = if (handRefPoints.size == 2) LinearScaleMeasure.pixelDistance(handRefPoints[0], handRefPoints[1]) else null

    /** 내 손 기준(두 점 + 최소 픽셀 길이 + 저장된 cm)이 유효한지입니다. */
    val handReferenceValid: Boolean
        get() = isHandMode && HandLengthInput.isValidCm(handLengthCm) &&
            (handReferencePx?.let { LinearScaleMeasure.isReferencePxValid(it) } ?: false)

    /** 오버레이에 그릴 기준 점입니다. 내 손 모드면 손가락 두 점, 아니면 네 모서리. */
    val referencePoints: List<Vec2> get() = if (isHandMode) handRefPoints else corners

    /** 네 모서리로 만든 평면 축척입니다. 모서리가 유효하지 않거나 내 손 모드면 null. */
    val calibration: PlaneCalibration?
        get() = if (!isHandMode && cornersValid && corners.size == 4) calibratePlane(refType, corners, longHorizontal) else null

    val cornersCount: Int get() = corners.size

    /** 지금 눌러야 할 모서리입니다. 자동 감지·유효 완료 상태면 null. */
    val nextCorner: CornerSlot?
        get() = if (step == MeasureStep.CORNERS && !cornersAuto && !cornersValid) CornerSlot.at(corners.size) else null

    /**
     * v0.5.1: 3단계 화면에서 하나만 또렷하게 보여 줄(강조) 변입니다.
     * 사용자가 하단 칸을 누른 변 → 지금 재고 있는 변 → 방금 끝낸 변 → 가로 순으로 고릅니다.
     */
    val selectedSide: MeasureSide?
        get() = if (step != MeasureStep.MEASURE) null else when {
            focusedSide != null -> focusedSide
            activeSide != null -> activeSide
            latestCompletedSide != null -> latestCompletedSide
            else -> MeasureSide.WIDTH
        }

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
        orientationUserSet: Boolean = false,
        handLengthCm: Double? = null
    ): MeasureFlowState = MeasureFlowState(
        step = MeasureStep.REFERENCE,
        refType = refType,
        longHorizontal = longHorizontal,
        orientationUserSet = orientationUserSet,
        handLengthCm = if (refType.isHand && HandLengthInput.isValidCm(handLengthCm)) handLengthCm else null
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
            handLengthCm = null,
            handRefPoints = emptyList(),
            measurePoints = emptyList(),
            values = listOf(null, null, null),
            heightSkipped = false,
            error = null,
            focusedSide = null
        )

    /**
     * 내 손 기준의 저장된 길이(cm)를 넣거나 바꿉니다.
     * 범위(3.0~30.0) 밖이거나 null 이면 길이 없음으로 두고, 3단계에서 바꾸면 값을 다시 계산합니다.
     */
    fun setHandLength(state: MeasureFlowState, cm: Double?): MeasureFlowState {
        if (!state.refType.isHand) return state
        val valid = if (HandLengthInput.isValidCm(cm)) cm else null
        val next = state.copy(handLengthCm = valid, error = null)
        return if (valid != null && next.step == MeasureStep.MEASURE) recomputeValues(next) else next
    }

    /** 1단계 → 2단계. 내 손 기준은 손가락 2탭(HAND_REF), 카드/A4/운송장은 네 모서리(CORNERS)입니다. */
    fun confirmReference(state: MeasureFlowState): MeasureFlowState {
        if (state.step != MeasureStep.REFERENCE) return state
        if (state.refType.isHand) {
            // 내 손 길이가 없으면 1단계에 머무릅니다(화면에서 입력 시트를 엽니다).
            if (!HandLengthInput.isValidCm(state.handLengthCm)) return state
            return state.copy(
                step = MeasureStep.HAND_REF,
                corners = emptyList(),
                cornersAuto = false,
                cornersValid = false,
                cornersDetecting = false,
                handRefPoints = emptyList(),
                measurePoints = emptyList(),
                values = listOf(null, null, null),
                heightSkipped = false,
                error = null,
                focusedSide = null
            )
        }
        return state.copy(
            step = MeasureStep.CORNERS,
            corners = emptyList(),
            cornersAuto = false,
            cornersValid = false,
            cornersDetecting = false,
            handRefPoints = emptyList(),
            measurePoints = emptyList(),
            values = listOf(null, null, null),
            heightSkipped = false,
            error = null,
            focusedSide = null
        )
    }

    /**
     * 내 손 기준(2단계)에서 손가락 시작점 또는 끝점을 한 번 누릅니다.
     * 두 번째 점까지 찍었을 때 픽셀 거리가 [LinearScaleMeasure.MIN_REFERENCE_PX] 보다 짧으면
     * 두 점을 비우고 [MeasureFlowError.HAND_REF_TOO_SHORT]로 다시 찍게 안내합니다.
     * 유효하면 곧바로 3단계(물체 2탭)로 넘어가 `2탭 + 2탭` 흐름이 됩니다.
     */
    fun addHandRefPoint(state: MeasureFlowState, point: Vec2): MeasureFlowState {
        if (!state.isHandMode || state.step != MeasureStep.HAND_REF) return state
        if (!HandLengthInput.isValidCm(state.handLengthCm)) return state
        if (state.handRefPoints.size >= 2) return state
        val next = state.handRefPoints + point
        if (next.size < 2) return state.copy(handRefPoints = next, error = null)
        val px = LinearScaleMeasure.pixelDistance(next[0], next[1])
        if (!LinearScaleMeasure.isReferencePxValid(px)) {
            return state.copy(handRefPoints = emptyList(), error = MeasureFlowError.HAND_REF_TOO_SHORT)
        }
        return state.copy(
            step = MeasureStep.MEASURE,
            handRefPoints = next,
            measurePoints = emptyList(),
            values = listOf(null, null, null),
            heightSkipped = false,
            error = null,
            focusedSide = null
        )
    }

    /** 내 손 기준(2단계) 되돌리기: 마지막으로 찍은 손가락 점을 지웁니다. */
    fun undoHandRefPoint(state: MeasureFlowState): MeasureFlowState {
        if (!state.isHandMode || state.step != MeasureStep.HAND_REF) return state
        if (state.handRefPoints.isEmpty()) return state.copy(error = null)
        return state.copy(handRefPoints = state.handRefPoints.dropLast(1), error = null)
    }

    /** 내 손 기준 두 점을 손가락으로 끌었을 때 다시 계산합니다(2단계·3단계 모두). */    fun updateHandRefPoints(state: MeasureFlowState, points: List<Vec2>): MeasureFlowState {
        if (!state.isHandMode) return state
        if (state.step != MeasureStep.HAND_REF && state.step != MeasureStep.MEASURE) return state
        val taken = points.take(2)
        val error = if (taken.size == 2 &&
            !LinearScaleMeasure.isReferencePxValid(LinearScaleMeasure.pixelDistance(taken[0], taken[1]))
        ) MeasureFlowError.HAND_REF_TOO_SHORT else null
        val next = state.copy(handRefPoints = taken, error = error)
        return if (next.step == MeasureStep.MEASURE) recomputeValues(next) else next
    }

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

    /** 기준물 긴 변 방향을 뒤집습니다. 모서리가 이미 있으면 축척·값을 다시 계산합니다. 내 손 모드에서는 쓰지 않습니다. */
    fun toggleOrientation(state: MeasureFlowState): MeasureFlowState {
        if (state.isHandMode) return state
        val next = state.copy(longHorizontal = !state.longHorizontal, orientationUserSet = true, error = null)
        return when (state.step) {
            MeasureStep.MEASURE -> recomputeValues(next)
            MeasureStep.CORNERS -> {
                if (state.cornersValid && state.corners.size == 4) {
                    val calibration = calibratePlane(next.refType, state.corners, next.longHorizontal)
                    if (calibration != null) next.copy(cornersValid = true) else next.copy(cornersValid = false)
                } else next
            }
            MeasureStep.REFERENCE, MeasureStep.HAND_REF -> next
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
                error = null,
                focusedSide = null
            )
        } else state

    /**
     * 3단계에서 물체의 끝점을 하나 찍습니다. 두 점이 차면 그 변의 값(mm)이 바로 계산됩니다.
     * 내 손 모드에서는 두 번째 점이 첫 점과 [LinearScaleMeasure.MIN_OBJECT_PX] 보다 가까우면
     * 그 탭을 무시하고 첫 점을 유지한 채 [MeasureFlowError.MEASURE_TOO_SHORT]로 안내합니다.
     */
    fun addMeasurePoint(state: MeasureFlowState, point: Vec2): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        val max = if (state.heightSkipped) 4 else 6
        if (state.measurePoints.size >= max) return state
        if (state.isHandMode && state.measurePoints.size % 2 == 1) {
            val first = state.measurePoints.last()
            val px = first.distanceTo(point)
            if (!LinearScaleMeasure.isObjectPxValid(px)) {
                return state.copy(error = MeasureFlowError.MEASURE_TOO_SHORT)
            }
        }
        // 점을 새로 찍으면 강조는 흐름(지금 재는 변)을 따라갑니다.
        return recomputeValues(state.copy(measurePoints = state.measurePoints + point, error = null, focusedSide = null))
    }

    /** 3단계에서 점을 손가락으로 옮겼을 때 점 목록·값을 다시 계산합니다. */
    fun updateMeasurePoints(state: MeasureFlowState, points: List<Vec2>): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        val max = if (state.heightSkipped) 4 else 6
        return recomputeValues(state.copy(measurePoints = points.take(max), error = null))
    }

    /**
     * 3단계 되돌리기. 높이를 건너뛴 상태에서 네 점 아래로 줄어들면 건너뛰기도 풀립니다.
     * 내 손 모드에서 물체 점이 하나도 없을 때 누르면 손가락 두 점을 다시 찍는 2단계로 돌아갑니다.
     */
    fun undoMeasure(state: MeasureFlowState): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        if (state.measurePoints.isEmpty()) {
            if (state.isHandMode) {
                return state.copy(
                    step = MeasureStep.HAND_REF,
                    handRefPoints = emptyList(),
                    values = listOf(null, null, null),
                    heightSkipped = false,
                    error = null,
                    focusedSide = null
                )
            }
            return state
        }
        val nextPoints = state.measurePoints.dropLast(1)
        val skip = state.heightSkipped && nextPoints.size >= 4
        return recomputeValues(state.copy(measurePoints = nextPoints, heightSkipped = skip, error = null, focusedSide = null))
    }

    /** 높이 건너뛰기. 가로·세로가 계산됐을 때만 높이 점(5·6번째)을 버리고 건너뜁니다. */
    fun skipHeight(state: MeasureFlowState): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        if (!MeasureSavePolicy.canSave(state.values.getOrNull(0), state.values.getOrNull(1))) return state
        val trimmed = if (state.measurePoints.size > 4) state.measurePoints.take(4) else state.measurePoints
        return recomputeValues(state.copy(measurePoints = trimmed, heightSkipped = true, error = null, focusedSide = null))
    }

    // ------------------------------------------------------------------ v0.10.0: AI 자동 분석 결과 반영

    /**
     * AI 자동 분석(내 손) 결과를 한 번에 반영합니다.
     * 손가락 기준 두 점([refStart]→[refEnd])과 사물 박스의 가로·세로 중심선 네 점을 넣으면 곧바로 3단계(MEASURE)가 되고
     * 기존 [recomputeValues] 로 가로·세로 값이 계산됩니다. 그 뒤에는 수동 흐름과 똑같이 점을 끌거나 되돌리기로 고칠 수 있습니다.
     * 손 길이(cm)가 없거나 기준선이 너무 짧거나 점이 모자라면 상태를 바꾸지 않고 그대로 돌려줍니다.
     */
    fun applyAiHand(
        state: MeasureFlowState,
        refStart: Vec2,
        refEnd: Vec2,
        boxPoints: List<Vec2>
    ): MeasureFlowState {
        if (!state.isHandMode || !HandLengthInput.isValidCm(state.handLengthCm)) return state
        if (!refStart.isFinite() || !refEnd.isFinite()) return state
        if (boxPoints.size < 4 || boxPoints.take(4).any { !it.isFinite() }) return state
        val px = refStart.distanceTo(refEnd)
        if (!LinearScaleMeasure.isReferencePxValid(px)) return state
        val next = state.copy(
            step = MeasureStep.MEASURE,
            corners = emptyList(),
            cornersAuto = false,
            cornersValid = false,
            cornersDetecting = false,
            handRefPoints = listOf(refStart, refEnd),
            measurePoints = boxPoints.take(4),
            heightSkipped = false,
            error = null,
            focusedSide = null
        )
        return recomputeValues(next)
    }

    /**
     * AI 자동 분석(카드·A4·운송장) 결과를 한 번에 반영합니다.
     * 기준물 네 모서리([corners])를 자동 감지 결과로 넣고 사물 박스의 가로·세로 중심선 네 점으로 3단계(MEASURE)를 시작합니다.
     * 모서리가 사각형이 아니거나 너무 작으면 상태를 바꾸지 않고 그대로 돌려줍니다.
     */
    fun applyAiCard(
        state: MeasureFlowState,
        corners: List<Vec2>,
        boxPoints: List<Vec2>
    ): MeasureFlowState {
        if (state.isHandMode) return state
        if (boxPoints.size < 4 || boxPoints.take(4).any { !it.isFinite() }) return state
        val ordered = orderQuad(corners) ?: return state
        if (!isQuadBigEnough(ordered)) return state
        val inferred = if (state.orientationUserSet) state.longHorizontal else inferLongHorizontal(ordered)
        calibratePlane(state.refType, ordered, inferred) ?: return state
        val next = state.copy(
            step = MeasureStep.MEASURE,
            corners = ordered,
            cornersAuto = true,
            cornersValid = true,
            cornersDetecting = false,
            longHorizontal = inferred,
            handRefPoints = emptyList(),
            measurePoints = boxPoints.take(4),
            heightSkipped = false,
            error = null,
            focusedSide = null
        )
        return recomputeValues(next)
    }

    // ------------------------------------------------------------------ v0.5.1: 활성 변 고르기

    /** 3단계에서 강조할 변만 바꿉니다(점·값은 그대로). 사진 위 점 핸들을 잡기 시작할 때도 씁니다. */
    fun focusSide(state: MeasureFlowState, side: MeasureSide?): MeasureFlowState =
        if (state.step != MeasureStep.MEASURE) state else state.copy(focusedSide = side, error = null)

    /**
     * 3단계에서 하단 `가로/세로/높이` 칸을 눌렀을 때입니다.
     * 이미 값이 있거나 지금 재는 중인 변이면 그 변을 강조(편집·드래그 대상)로 두고,
     * 아직 차례가 아닌 변이면 점을 건드리지 않습니다(측정 순서는 가로 → 세로 → 높이 그대로).
     */
    fun selectSide(state: MeasureFlowState, side: MeasureSide): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        val available = state.values.getOrNull(side.pairIndex) != null || state.activeSide == side
        return if (available) state.copy(focusedSide = side, error = null) else state
    }

    /**
     * 이미 잰(또는 건너뛴) 변을 다시 재도록 그 변의 점을 비웁니다.
     * 앞선 변은 그대로 두고, 그 변과 뒤에 이어졌던 변의 점·값은 함께 비워집니다.
     * (높이를 건너뛴 상태에서 `높이`를 다시 재면 건너뛰기만 풀립니다.)
     */
    fun remeasureSide(state: MeasureFlowState, side: MeasureSide): MeasureFlowState {
        if (state.step != MeasureStep.MEASURE) return state
        val start = side.pairIndex * 2
        if (state.measurePoints.size <= start) {
            return if (side == MeasureSide.HEIGHT && state.heightSkipped) {
                state.copy(heightSkipped = false, focusedSide = null, error = null)
            } else state
        }
        return recomputeValues(
            state.copy(
                measurePoints = state.measurePoints.take(start),
                heightSkipped = false,
                error = null,
                focusedSide = null
            )
        )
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
        val values = if (state.isHandMode) {
            val cm = state.handLengthCm
            val refPx = state.handReferencePx
            (0 until 3).map { pairIndex ->
                val first = pairIndex * 2
                val second = first + 1
                if (cm != null && refPx != null && state.measurePoints.size > second) {
                    LinearScaleMeasure.estimateMm(cm, refPx, state.measurePoints[first].distanceTo(state.measurePoints[second]))
                } else null
            }
        } else {
            val calibration = state.calibration
            (0 until 3).map { pairIndex ->
                val first = pairIndex * 2
                val second = first + 1
                if (calibration != null && state.measurePoints.size > second) {
                    calibration.distanceMm(state.measurePoints[first], state.measurePoints[second])
                } else null
            }
        }
        return state.copy(values = values)
    }
}
