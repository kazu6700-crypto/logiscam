package com.brinworks.logiscam.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * v0.10.0 `AI 자동 분석` — 온디바이스 AI(손 21관절 + 사물 감지)가 준 결과를 해석하는 **순수 Kotlin 로직**입니다.
 *
 * AI 모델(MediaPipe)은 "손 관절 21개 좌표"와 "사물 박스 목록"만 줍니다. 무엇을 기준선으로 삼고, 어떤 사물을 고르고,
 * 어떻게 cm로 바꿀지는 이 파일이 정합니다. 그래서 기기 없이 JVM 단위 테스트로 규칙을 그대로 검증할 수 있습니다.
 *
 *  - `내 손(검지)`: 검지 MCP(5) → TIP(8) 픽셀 길이
 *  - `내 손(한 뼘)`: 엄지 TIP(4) → 새끼 TIP(20) 픽셀 길이
 *  - 사물 선택: 손(또는 기준물) 영역과 IoU 임계값 넘게 겹치는 박스는 버리고, 가운데에 가깝고 면적이 적당한 1개를 고릅니다.
 *  - 자동 치수: `(기준 길이 cm ÷ 기준 픽셀 길이) × 사물 박스 픽셀` → 가로·세로(mm). 0·음수·NaN·과소 기준선은 실패로 돌려줍니다.
 */

/** AI 자동 분석에 쓰는 축 정렬 사물 박스입니다. 좌표는 사진 픽셀 기준입니다. */
data class AiBox(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
    val label: String = "",
    val score: Double = 0.0
) {
    val widthPx: Double get() = right - left
    val heightPx: Double get() = bottom - top
    val areaPx: Double get() = if (widthPx > 0.0 && heightPx > 0.0) widthPx * heightPx else 0.0
    val center: Vec2 get() = Vec2((left + right) / 2.0, (top + bottom) / 2.0)

    val isValid: Boolean
        get() = left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite() &&
            right > left && bottom > top

    /** 좌표를 가로 [sx]배, 세로 [sy]배 합니다(분석용 축소 사진 ↔ 원본 사진 좌표 변환). */
    fun scaled(sx: Double, sy: Double): AiBox = copy(
        left = left * sx,
        top = top * sy,
        right = right * sx,
        bottom = bottom * sy
    )
}

/** AI 분석에 넘기는 손 입력입니다. [landmarksPx] 는 손 21관절의 사진 픽셀 좌표, [confidence] 는 손 판별 점수(0~1)입니다. */
data class AiHandInput(val landmarksPx: List<Vec2>, val confidence: Double?)

/** 자동 치수입니다. 화면·저장 기록과 같은 mm 단위를 씁니다. */
data class AiDimensions(val widthMm: Double, val depthMm: Double)

/** AI 자동 분석이 실패한 까닭입니다. 화면은 이 값에 맞는 정직한 안내 문구를 보여 주고 수동 흐름을 유지합니다. */
enum class AiMeasureFailure {
    /** 사진에서 손을 찾지 못했습니다. */
    NO_HAND,
    /** 손은 찾았지만 확실하지 않습니다(신뢰도 미달). */
    LOW_CONFIDENCE,
    /** 내 손 길이(cm)가 저장되어 있지 않습니다. */
    HAND_LENGTH_MISSING,
    /** 손가락(기준선)이 픽셀 기준으로 너무 짧습니다. */
    REFERENCE_TOO_SHORT,
    /** 견줄 사물 박스가 없습니다(모두 손·기준물과 겹치거나 너무 작음). */
    NO_OBJECT,
    /** 치수를 계산할 수 없습니다(0·음수·NaN·과대 추정). */
    INVALID_SIZE,
    /** 카드·A4·운송장의 네 모서리를 찾지 못했습니다. */
    REFERENCE_NOT_FOUND,
    /** 온디바이스 AI 모델을 불러오거나 실행하지 못했습니다. */
    ENGINE_UNAVAILABLE
}

/** AI 자동 분석의 결과입니다. 성공이면 기준선·사물 박스·가로·세로 추정치를 함께 돌려줍니다. */
sealed class AiMeasureOutcome {
    data class Success(
        /** 손 모드면 손가락 두 끝점(2개), 카드·A4·운송장 모드면 기준물 네 모서리(4개). 사진 픽셀 좌표. */
        val referencePoints: List<Vec2>,
        val objectBox: AiBox,
        val widthMm: Double,
        val depthMm: Double,
        val objectLabel: String = "",
        /** true면 `손과 사물을 같은 거리에 두면 오차가 줄어듭니다` 원근감 안내를 함께 보여 줍니다. */
        val perspectiveHint: Boolean = false
    ) : AiMeasureOutcome() {
        /** 사물 박스를 기존 측정점 4개(가로 중심선 2점 + 세로 중심선 2점)로 바꿉니다. */
        fun measurePoints(): List<Vec2> = AiMeasureAnalyzer.boxToMeasurePoints(objectBox)
    }

    data class Failure(val reason: AiMeasureFailure) : AiMeasureOutcome()
}

object AiMeasureAnalyzer {

    /** Hand Landmarker 21관절 번호입니다. */
    const val WRIST = 0
    const val THUMB_TIP = 4
    const val INDEX_MCP = 5
    const val INDEX_TIP = 8
    const val PINKY_TIP = 20
    const val HAND_LANDMARK_COUNT = 21

    /** 손 판별 점수가 이 값보다 낮으면 "신뢰도 미달"로 보고 수동 2탭으로 돌립니다. */
    const val MIN_HAND_CONFIDENCE = 0.5

    /** 손(또는 기준물) 영역과 이보다 많이 겹치는(교집합÷합집합) 사물 박스는 버립니다. */
    const val MAX_HAND_IOU = 0.30

    /** 사진 전체 면적에서 사물 박스가 차지해야 하는 최소·최대 비율입니다. */
    const val MIN_OBJECT_AREA_FRACTION = 0.008
    const val MAX_OBJECT_AREA_FRACTION = 0.80

    /** 가운데에서 멀어질수록 순위를 깎는 정도와, 면적 보너스가 최대가 되는 면적 비율입니다. */
    const val CENTER_WEIGHT = 0.35
    const val AREA_FIT_FRACTION = 0.12

    /** 정규화(0~1) 손 관절 좌표를 사진 픽셀 좌표로 바꿉니다. */
    fun landmarksToPixels(normalized: List<Pair<Double, Double>>, width: Int, height: Int): List<Vec2> {
        if (width <= 0 || height <= 0) return emptyList()
        return normalized.map { (nx, ny) -> Vec2(nx * width, ny * height) }
    }

    /** 손 판별 점수가 표시를 허용할 만큼 확실한지입니다. null·NaN·임계값 미만은 거절합니다. */
    fun acceptHandConfidence(confidence: Double?, threshold: Double = MIN_HAND_CONFIDENCE): Boolean =
        confidence != null && confidence.isFinite() && confidence >= threshold

    /**
     * 21관절 중 기준으로 삼을 두 끝점을 고릅니다.
     *  - [HandReference.INDEX_FINGER]: 검지 MCP(5) → 검지 TIP(8)
     *  - [HandReference.HAND_SPAN]: 엄지 TIP(4) → 새끼 TIP(20)
     */
    fun referenceEndpoints(landmarksPx: List<Vec2>, hand: HandReference): Pair<Vec2, Vec2>? {
        if (landmarksPx.size < HAND_LANDMARK_COUNT) return null
        val startIndex: Int
        val endIndex: Int
        when (hand) {
            HandReference.INDEX_FINGER -> { startIndex = INDEX_MCP; endIndex = INDEX_TIP }
            HandReference.HAND_SPAN -> { startIndex = THUMB_TIP; endIndex = PINKY_TIP }
        }
        val start = landmarksPx[startIndex]
        val end = landmarksPx[endIndex]
        if (!start.isFinite() || !end.isFinite()) return null
        return start to end
    }

    /** 점들을 모두 감싸는 축 정렬 박스입니다. 점이 없거나 NaN 이면 null 입니다. */
    fun boxOf(points: List<Vec2>): AiBox? {
        if (points.isEmpty()) return null
        if (points.any { !it.isFinite() }) return null
        val box = AiBox(
            left = points.minOf { it.x },
            top = points.minOf { it.y },
            right = points.maxOf { it.x },
            bottom = points.maxOf { it.y }
        )
        return if (box.isValid) box else null
    }

    /** 손 21관절을 감싸는 영역입니다(사물 박스가 손과 겹치는지 볼 때 씁니다). */
    fun handBox(landmarksPx: List<Vec2>): AiBox? = boxOf(landmarksPx)

    /** 두 박스의 IoU(교집합 ÷ 합집합)입니다. 0~1, 잘못된 박스면 0입니다. */
    fun iou(a: AiBox, b: AiBox): Double {
        if (!a.isValid || !b.isValid) return 0.0
        val ix1 = maxOf(a.left, b.left)
        val iy1 = maxOf(a.top, b.top)
        val ix2 = minOf(a.right, b.right)
        val iy2 = minOf(a.bottom, b.bottom)
        val iw = ix2 - ix1
        val ih = iy2 - iy1
        if (iw <= 0.0 || ih <= 0.0) return 0.0
        val inter = iw * ih
        val union = a.areaPx + b.areaPx - inter
        if (union <= 0.0 || !union.isFinite()) return 0.0
        return (inter / union).coerceIn(0.0, 1.0)
    }

    /**
     * 사물 감지 박스 목록에서 잴 사물 **1개**를 고릅니다.
     *  1) 사진 밖으로 벗어난 부분을 자르고, 0·음수·NaN 박스는 버립니다.
     *  2) 면적이 사진의 [minAreaFraction] ~ [maxAreaFraction] 밖이면 버립니다(너무 작거나 화면을 덮는 것).
     *  3) [excludeBoxes](손 영역·기준물 영역)와 IoU 가 [iouThreshold] 를 넘는 박스는 버립니다.
     *  4) 점수 × 가운데 근접도 × 면적 적합도가 가장 높은 1개를 고릅니다.
     */
    fun selectObject(
        candidates: List<AiBox>,
        excludeBoxes: List<AiBox> = emptyList(),
        imageWidth: Int,
        imageHeight: Int,
        iouThreshold: Double = MAX_HAND_IOU,
        minAreaFraction: Double = MIN_OBJECT_AREA_FRACTION,
        maxAreaFraction: Double = MAX_OBJECT_AREA_FRACTION
    ): AiBox? {
        if (imageWidth <= 0 || imageHeight <= 0) return null
        val w = imageWidth.toDouble()
        val h = imageHeight.toDouble()
        val imageArea = w * h
        val maxDist = hypot(w / 2.0, h / 2.0)
        var best: AiBox? = null
        var bestRank = Double.NEGATIVE_INFINITY
        var bestRawScore = Double.NEGATIVE_INFINITY
        for (raw in candidates) {
            if (!raw.isValid) continue
            val box = raw.copy(
                left = raw.left.coerceIn(0.0, w),
                top = raw.top.coerceIn(0.0, h),
                right = raw.right.coerceIn(0.0, w),
                bottom = raw.bottom.coerceIn(0.0, h)
            )
            if (!box.isValid) continue
            val areaFraction = box.areaPx / imageArea
            if (areaFraction < minAreaFraction || areaFraction > maxAreaFraction) continue
            if (excludeBoxes.any { it.isValid && iou(box, it) > iouThreshold }) continue
            val score = if (raw.score.isFinite()) raw.score.coerceIn(0.0, 1.0) else 0.0
            if (score <= 0.0) continue

            val center = box.center
            val centerDist = if (maxDist > 0.0) {
                (hypot(center.x - w / 2.0, center.y - h / 2.0) / maxDist).coerceIn(0.0, 1.0)
            } else 0.0
            val centrality = (1.0 - CENTER_WEIGHT * centerDist).coerceIn(0.0, 1.0)
            val areaFit = 0.6 + 0.4 * min(1.0, areaFraction / AREA_FIT_FRACTION)
            val rank = score * centrality * areaFit
            if (rank > bestRank + 1e-12 || (abs(rank - bestRank) <= 1e-12 && score > bestRawScore)) {
                bestRank = rank
                bestRawScore = score
                best = box
            }
        }
        return best
    }

    /**
     * 내 손 기준 자동 치수입니다. `(손 길이 cm ÷ 기준 픽셀) × 사물 박스 픽셀` → mm.
     * 0·음수·NaN·과소 기준선([LinearScaleMeasure.MIN_REFERENCE_PX] 미만)·과소 물체·과대 추정은 null 입니다.
     */
    fun estimateDimensionsCm(
        handLengthCm: Double?,
        referencePx: Double,
        boxWidthPx: Double,
        boxHeightPx: Double
    ): AiDimensions? {
        if (!HandLengthInput.isValidCm(handLengthCm)) return null
        if (!referencePx.isFinite() || referencePx < LinearScaleMeasure.MIN_REFERENCE_PX) return null
        if (!boxWidthPx.isFinite() || !boxHeightPx.isFinite()) return null
        if (boxWidthPx < LinearScaleMeasure.MIN_OBJECT_PX || boxHeightPx < LinearScaleMeasure.MIN_OBJECT_PX) return null
        val cm = handLengthCm!!
        val widthCm = cm * boxWidthPx / referencePx
        val depthCm = cm * boxHeightPx / referencePx
        if (!widthCm.isFinite() || !depthCm.isFinite()) return null
        if (widthCm <= 0.0 || depthCm <= 0.0) return null
        if (widthCm > LinearScaleMeasure.MAX_ESTIMATE_CM || depthCm > LinearScaleMeasure.MAX_ESTIMATE_CM) return null
        return AiDimensions(widthCm * 10.0, depthCm * 10.0)
    }

    /**
     * 카드·A4·운송장 기준 자동 치수입니다. 기준물 네 모서리로 만든 평면 축척([PlaneCalibration])으로
     * 사물 박스의 가로 중심선·세로 중심선을 mm 로 옮깁니다(원근 보정 포함).
     */
    fun estimateDimensionsByPlane(calibration: PlaneCalibration?, box: AiBox): AiDimensions? {
        if (calibration == null || !box.isValid) return null
        val midX = (box.left + box.right) / 2.0
        val midY = (box.top + box.bottom) / 2.0
        val widthMm = calibration.distanceMm(Vec2(box.left, midY), Vec2(box.right, midY)) ?: return null
        val depthMm = calibration.distanceMm(Vec2(midX, box.top), Vec2(midX, box.bottom)) ?: return null
        if (!widthMm.isFinite() || !depthMm.isFinite()) return null
        if (widthMm <= 0.0 || depthMm <= 0.0) return null
        val maxMm = LinearScaleMeasure.MAX_ESTIMATE_CM * 10.0
        if (widthMm > maxMm || depthMm > maxMm) return null
        return AiDimensions(widthMm, depthMm)
    }

    /**
     * 사물 박스 → 기존 측정점 4개(가로 중심선 2점 + 세로 중심선 2점).
     * 기존 [MeasureFlow]·[com.brinworks.logiscam.ui.MeasureView]의 점 끌기 보정과 저장 흐름을 그대로 씁니다.
     */
    fun boxToMeasurePoints(box: AiBox): List<Vec2> {
        val midX = (box.left + box.right) / 2.0
        val midY = (box.top + box.bottom) / 2.0
        return listOf(
            Vec2(box.left, midY),
            Vec2(box.right, midY),
            Vec2(midX, box.top),
            Vec2(midX, box.bottom)
        )
    }

    /** 측정점 4개(가로 중심선 2 + 세로 중심선 2)에서 사물 박스를 되돌립니다. 점을 끌어 보정할 때 씁니다. */
    fun boxFromMeasurePoints(points: List<Vec2>): AiBox? {
        if (points.size < 4) return null
        return boxOf(points.take(4))
    }
}

/**
 * AI 결과를 [MeasureFlow] 상태로 바꾸는 판단(계획)입니다.
 * 엔진이 준 손·사물·기준물 검출을 받아 성공(기준선·박스·치수) 또는 실패 사유를 돌려줍니다.
 */
object AiMeasurePlanner {

    /**
     * 내 손(검지/한 뼘) 자동 측정을 계획합니다.
     * [objects] 는 사진 픽셀 좌표의 사물 박스 목록이고, [refine] 는 고른 박스의 경계를 다듬는 선택 함수입니다(기본 그대로).
     */
    fun planHand(
        hand: AiHandInput?,
        objects: List<AiBox>,
        handRef: HandReference,
        handLengthCm: Double?,
        imageWidth: Int,
        imageHeight: Int,
        refine: (AiBox) -> AiBox = { it }
    ): AiMeasureOutcome {
        if (!HandLengthInput.isValidCm(handLengthCm)) {
            return AiMeasureOutcome.Failure(AiMeasureFailure.HAND_LENGTH_MISSING)
        }
        if (hand == null || hand.landmarksPx.size < AiMeasureAnalyzer.HAND_LANDMARK_COUNT) {
            return AiMeasureOutcome.Failure(AiMeasureFailure.NO_HAND)
        }
        if (!AiMeasureAnalyzer.acceptHandConfidence(hand.confidence)) {
            return AiMeasureOutcome.Failure(AiMeasureFailure.LOW_CONFIDENCE)
        }
        val endpoints = AiMeasureAnalyzer.referenceEndpoints(hand.landmarksPx, handRef)
            ?: return AiMeasureOutcome.Failure(AiMeasureFailure.NO_HAND)
        val refPx = endpoints.first.distanceTo(endpoints.second)
        if (!LinearScaleMeasure.isReferencePxValid(refPx)) {
            return AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_TOO_SHORT)
        }
        val handBox = AiMeasureAnalyzer.handBox(hand.landmarksPx)
        val picked = AiMeasureAnalyzer.selectObject(
            objects,
            excludeBoxes = listOfNotNull(handBox),
            imageWidth = imageWidth,
            imageHeight = imageHeight
        ) ?: return AiMeasureOutcome.Failure(AiMeasureFailure.NO_OBJECT)
        val box = refine(picked).takeIf { it.isValid } ?: picked
        val dims = AiMeasureAnalyzer.estimateDimensionsCm(handLengthCm, refPx, box.widthPx, box.heightPx)
            ?: return AiMeasureOutcome.Failure(AiMeasureFailure.INVALID_SIZE)
        return AiMeasureOutcome.Success(
            referencePoints = listOf(endpoints.first, endpoints.second),
            objectBox = box,
            widthMm = dims.widthMm,
            depthMm = dims.depthMm,
            objectLabel = box.label,
            perspectiveHint = true
        )
    }

    /**
     * 카드·A4·운송장 자동 측정을 계획합니다. [corners] 는 기존 OpenCV 사각형 검출([com.brinworks.logiscam.detect.ReferenceDetector])이
     * 찾은 기준물 네 모서리(사진 픽셀)입니다.
     */
    fun planCard(
        corners: List<Vec2>?,
        referenceType: ReferenceType,
        longHorizontal: Boolean,
        orientationUserSet: Boolean,
        objects: List<AiBox>,
        imageWidth: Int,
        imageHeight: Int,
        refine: (AiBox) -> AiBox = { it }
    ): AiMeasureOutcome {
        if (referenceType.isHand) return AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND)
        val quad = corners?.takeIf { it.size == 4 }?.let { orderQuad(it) }
            ?: return AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND)
        if (!MeasureFlow.isQuadBigEnough(quad)) return AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND)
        val orientation = if (orientationUserSet) longHorizontal else inferLongHorizontal(quad)
        val calibration = calibratePlane(referenceType, quad, orientation)
            ?: return AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND)
        val quadBox = AiMeasureAnalyzer.boxOf(quad)
        val picked = AiMeasureAnalyzer.selectObject(
            objects,
            excludeBoxes = listOfNotNull(quadBox),
            imageWidth = imageWidth,
            imageHeight = imageHeight
        ) ?: return AiMeasureOutcome.Failure(AiMeasureFailure.NO_OBJECT)
        val box = refine(picked).takeIf { it.isValid } ?: picked
        val dims = AiMeasureAnalyzer.estimateDimensionsByPlane(calibration, box)
            ?: return AiMeasureOutcome.Failure(AiMeasureFailure.INVALID_SIZE)
        return AiMeasureOutcome.Success(
            referencePoints = quad,
            objectBox = box,
            widthMm = dims.widthMm,
            depthMm = dims.depthMm,
            objectLabel = box.label,
            perspectiveHint = false
        )
    }
}
