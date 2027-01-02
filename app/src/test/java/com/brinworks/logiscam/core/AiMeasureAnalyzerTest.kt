package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.10.0 AI 자동 분석 — 순수 Kotlin 로직(JVM 단위 테스트, Robolectric·기기 불필요).
 *
 * ① 손 21관절 → 기준선(검지 MCP5→TIP8 / 한 뼘 TIP4→TIP20)과 신뢰도 문턱
 * ② 사물 박스 선택 — 손·기준물과 겹치는 박스(IoU) 제외, 가운데·적정 면적 우선, 작은/큰/NaN 박스 방어
 * ③ 자동 치수 `(기준 cm ÷ 기준 px) × 사물 박스 px` 와 0·음수·NaN·과소 기준선 방어
 * ④ 카드·A4·운송장 평면 축척(호모그래피) 자동 치수
 * ⑤ Planner 성공/실패 사유, MeasureFlow 반영(적용·드래그 보정)까지
 */
class AiMeasureAnalyzerTest {

    // ---------------------------------------------------------------- 도우미

    /** 21관절 더미 손입니다. 필요한 관절만 바꿔 끼웁니다. */
    private fun handLandmarks(
        thumbTip: Vec2 = Vec2(100.0, 400.0),
        indexMcp: Vec2 = Vec2(100.0, 200.0),
        indexTip: Vec2 = Vec2(100.0, 350.0),
        pinkyTip: Vec2 = Vec2(300.0, 400.0)
    ): List<Vec2> {
        val points = MutableList(21) { i -> Vec2(150.0 + i * 3.0, 250.0 + i * 2.0) }
        points[4] = thumbTip
        points[5] = indexMcp
        points[8] = indexTip
        points[20] = pinkyTip
        return points
    }

    private fun handInput(
        landmarks: List<Vec2> = handLandmarks(),
        confidence: Double? = 0.9
    ): AiHandInput = AiHandInput(landmarks, confidence)

    /** 2px/mm 축척의 신용카드(85.6 × 53.98 mm) 사각형입니다. */
    private fun cardQuad(originX: Double = 400.0, originY: Double = 400.0): List<Vec2> {
        val w = 85.6 * 2.0
        val h = 53.98 * 2.0
        return listOf(
            Vec2(originX, originY),
            Vec2(originX + w, originY),
            Vec2(originX + w, originY + h),
            Vec2(originX, originY + h)
        )
    }

    // ---------------------------------------------------------------- ① 손 21관절 → 기준선

    @Test
    fun landmarksToPixels_multipliesNormalizedCoordinatesByImageSize() {
        val pixels = AiMeasureAnalyzer.landmarksToPixels(listOf(0.1 to 0.2, 0.5 to 0.75), 1000, 800)
        assertEquals(2, pixels.size)
        assertEquals(100.0, pixels[0].x, 1e-9)
        assertEquals(160.0, pixels[0].y, 1e-9)
        assertEquals(500.0, pixels[1].x, 1e-9)
        assertEquals(600.0, pixels[1].y, 1e-9)
        // 0 이하 크기·빈 입력 방어
        assertTrue(AiMeasureAnalyzer.landmarksToPixels(listOf(0.1 to 0.2), 0, 800).isEmpty())
        assertTrue(AiMeasureAnalyzer.landmarksToPixels(listOf(0.1 to 0.2), 1000, -1).isEmpty())
    }

    @Test
    fun indexFinger_usesMcp5ToTip8_notThumbOrPinky() {
        val landmarks = handLandmarks(
            thumbTip = Vec2(10.0, 10.0),
            indexMcp = Vec2(100.0, 200.0),
            indexTip = Vec2(100.0, 350.0),
            pinkyTip = Vec2(900.0, 900.0)
        )
        val pair = AiMeasureAnalyzer.referenceEndpoints(landmarks, HandReference.INDEX_FINGER)
        assertNotNull(pair)
        assertEquals(Vec2(100.0, 200.0), pair!!.first)
        assertEquals(Vec2(100.0, 350.0), pair.second)
        assertEquals(150.0, pair.first.distanceTo(pair.second), 1e-9)
    }

    @Test
    fun handSpan_usesThumbTip4ToPinkyTip20() {
        val landmarks = handLandmarks(
            thumbTip = Vec2(100.0, 400.0),
            indexMcp = Vec2(1.0, 1.0),
            indexTip = Vec2(2.0, 2.0),
            pinkyTip = Vec2(300.0, 400.0)
        )
        val pair = AiMeasureAnalyzer.referenceEndpoints(landmarks, HandReference.HAND_SPAN)
        assertNotNull(pair)
        assertEquals(Vec2(100.0, 400.0), pair!!.first)
        assertEquals(Vec2(300.0, 400.0), pair.second)
        assertEquals(200.0, pair.first.distanceTo(pair.second), 1e-9)
    }

    @Test
    fun referenceEndpoints_rejectsMissingLandmarksAndNaNs() {
        assertNull(AiMeasureAnalyzer.referenceEndpoints(handLandmarks().dropLast(1), HandReference.INDEX_FINGER))
        assertNull(AiMeasureAnalyzer.referenceEndpoints(emptyList(), HandReference.HAND_SPAN))
        val nan = handLandmarks().toMutableList()
        nan[5] = Vec2(Double.NaN, 200.0)
        assertNull(AiMeasureAnalyzer.referenceEndpoints(nan, HandReference.INDEX_FINGER))
        val nanSpan = handLandmarks().toMutableList()
        nanSpan[20] = Vec2(300.0, Double.POSITIVE_INFINITY)
        assertNull(AiMeasureAnalyzer.referenceEndpoints(nanSpan, HandReference.HAND_SPAN))
    }

    @Test
    fun handConfidence_thresholdAcceptsOnlyFiniteScoresAtOrAboveHalf() {
        assertTrue(AiMeasureAnalyzer.acceptHandConfidence(0.5))
        assertTrue(AiMeasureAnalyzer.acceptHandConfidence(0.91))
        assertTrue(AiMeasureAnalyzer.acceptHandConfidence(1.0))
        assertFalse(AiMeasureAnalyzer.acceptHandConfidence(0.499))
        assertFalse(AiMeasureAnalyzer.acceptHandConfidence(0.0))
        assertFalse(AiMeasureAnalyzer.acceptHandConfidence(-0.2))
        assertFalse(AiMeasureAnalyzer.acceptHandConfidence(Double.NaN))
        assertFalse(AiMeasureAnalyzer.acceptHandConfidence(null))
        // 임계값을 직접 지정할 수도 있습니다.
        assertTrue(AiMeasureAnalyzer.acceptHandConfidence(0.3, threshold = 0.25))
    }

    // ---------------------------------------------------------------- ② 사물 박스 선택

    @Test
    fun iou_matchesIntersectionOverUnion() {
        val a = AiBox(0.0, 0.0, 100.0, 100.0)
        assertEquals(1.0, AiMeasureAnalyzer.iou(a, a), 1e-9)
        assertEquals(0.0, AiMeasureAnalyzer.iou(a, AiBox(200.0, 200.0, 300.0, 300.0)), 1e-9)
        // 절반 겹침: 교집합 50×100=5000, 합집합 15000 → 1/3
        assertEquals(1.0 / 3.0, AiMeasureAnalyzer.iou(a, AiBox(50.0, 0.0, 150.0, 100.0)), 1e-9)
        // 잘못된 박스는 0
        assertEquals(0.0, AiMeasureAnalyzer.iou(a, AiBox(10.0, 10.0, 5.0, 5.0)), 1e-9)
    }

    @Test
    fun selectObject_excludesBoxesOverlappingHandTooMuch() {
        val handBox = AiBox(100.0, 100.0, 300.0, 300.0)
        val overlapping = AiBox(110.0, 110.0, 290.0, 290.0) // 손과 거의 겹침 → 제외
        val realObject = AiBox(500.0, 400.0, 800.0, 700.0)
        val picked = AiMeasureAnalyzer.selectObject(
            listOf(overlapping.copy(score = 0.99), realObject.copy(score = 0.6)),
            excludeBoxes = listOf(handBox),
            imageWidth = 1000,
            imageHeight = 1000
        )
        assertEquals(realObject.copy(score = 0.6), picked)
        // 손 영역과 겹치는 박스만 있으면 null
        assertNull(
            AiMeasureAnalyzer.selectObject(
                listOf(overlapping.copy(score = 0.99)),
                excludeBoxes = listOf(handBox),
                imageWidth = 1000,
                imageHeight = 1000
            )
        )
    }

    @Test
    fun selectObject_prefersCentralObjectWhenScoresAreEqual() {
        val corner = AiBox(0.0, 0.0, 200.0, 200.0, score = 0.8) // 왼쪽 위 구석
        val center = AiBox(300.0, 300.0, 600.0, 600.0, score = 0.8) // 가운데
        val picked = AiMeasureAnalyzer.selectObject(listOf(corner, center), imageWidth = 1000, imageHeight = 1000)
        assertEquals(center, picked)
    }

    @Test
    fun selectObject_prefersHigherScoreOverSlightlyBetterPosition() {
        val cornerHigh = AiBox(50.0, 50.0, 350.0, 350.0, score = 0.95)
        val centerLow = AiBox(300.0, 300.0, 600.0, 600.0, score = 0.40)
        val picked = AiMeasureAnalyzer.selectObject(listOf(cornerHigh, centerLow), imageWidth = 1000, imageHeight = 1000)
        assertEquals(cornerHigh, picked)
    }

    @Test
    fun selectObject_dropsTinyHugeInvalidAndZeroScoreBoxes() {
        val tiny = AiBox(100.0, 100.0, 120.0, 120.0, score = 0.99) // 0.04% → 너무 작음
        val huge = AiBox(0.0, 0.0, 960.0, 960.0, score = 0.99) // 92% → 화면을 덮음
        val zeroScore = AiBox(300.0, 300.0, 600.0, 600.0, score = 0.0)
        val nanBox = AiBox(Double.NaN, 100.0, 500.0, 500.0, score = 0.99)
        val inverted = AiBox(500.0, 500.0, 400.0, 400.0, score = 0.99)
        val good = AiBox(250.0, 250.0, 550.0, 550.0, score = 0.7)
        val picked = AiMeasureAnalyzer.selectObject(
            listOf(tiny, huge, zeroScore, nanBox, inverted, good),
            imageWidth = 1000,
            imageHeight = 1000
        )
        assertEquals(good, picked)
        assertNull(
            AiMeasureAnalyzer.selectObject(listOf(tiny, nanBox, zeroScore), imageWidth = 1000, imageHeight = 1000)
        )
        // 이미지 크기가 0 이면 null
        assertNull(AiMeasureAnalyzer.selectObject(listOf(good), imageWidth = 0, imageHeight = 1000))
    }

    @Test
    fun selectObject_excludesReferenceQuadBox_inCardMode() {
        val quadBox = AiMeasureAnalyzer.boxOf(cardQuad())!!
        val cardLikeBox = AiBox(quadBox.left + 2, quadBox.top + 2, quadBox.right - 2, quadBox.bottom - 2, score = 0.98)
        val objectBox = AiBox(700.0, 300.0, 871.2, 407.96, score = 0.7)
        val picked = AiMeasureAnalyzer.selectObject(
            listOf(cardLikeBox, objectBox),
            excludeBoxes = listOf(quadBox),
            imageWidth = 1000,
            imageHeight = 1000
        )
        assertEquals(objectBox, picked)
    }

    // ---------------------------------------------------------------- ③ 자동 치수와 방어

    @Test
    fun estimateDimensionsCm_scalesByReferenceLength() {
        // 손 7.5cm = 150px → 1px = 0.05cm. 사물 320×270px → 16.0cm × 13.5cm
        val dims = AiMeasureAnalyzer.estimateDimensionsCm(7.5, 150.0, 320.0, 270.0)
        assertNotNull(dims)
        assertEquals(160.0, dims!!.widthMm, 1e-9)
        assertEquals(135.0, dims.depthMm, 1e-9)
        // 배율만 중요하므로 기준 픽셀·사물 픽셀을 함께 2배 해도 같은 값입니다.
        val doubled = AiMeasureAnalyzer.estimateDimensionsCm(7.5, 300.0, 640.0, 540.0)!!
        assertEquals(160.0, doubled.widthMm, 1e-9)
        assertEquals(135.0, doubled.depthMm, 1e-9)
    }

    @Test
    fun estimateDimensionsCm_guardsZeroNegativeNaNAndTooShortReference() {
        // 손 길이(cm) 방어 — 없음·0·음수·범위 밖·NaN
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(null, 150.0, 320.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(0.0, 150.0, 320.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(-7.5, 150.0, 320.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(Double.NaN, 150.0, 320.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(2.9, 150.0, 320.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(30.1, 150.0, 320.0, 270.0))
        // 기준 픽셀 방어 — 0·음수·NaN·과소(<24px)
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 0.0, 320.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, -150.0, 320.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, Double.NaN, 320.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 23.99, 320.0, 270.0))
        assertNotNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 24.0, 320.0, 270.0))
        // 사물 픽셀 방어 — 0·음수·NaN·과소(<8px)
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 150.0, 0.0, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 150.0, 320.0, -1.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 150.0, Double.NaN, 270.0))
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 150.0, 7.9, 270.0))
        assertNotNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 150.0, 8.0, 8.0))
        // 과대 추정(60m 초과) 방어
        assertNull(AiMeasureAnalyzer.estimateDimensionsCm(7.5, 24.0, 30000.0, 270.0))
    }

    @Test
    fun boxToMeasurePoints_roundTripsAndDragUpdatesBox() {
        val box = AiBox(100.0, 200.0, 420.0, 470.0)
        val points = AiMeasureAnalyzer.boxToMeasurePoints(box)
        assertEquals(4, points.size)
        // 가로 중심선 2점, 세로 중심선 2점
        assertEquals(Vec2(100.0, 335.0), points[0])
        assertEquals(Vec2(420.0, 335.0), points[1])
        assertEquals(Vec2(260.0, 200.0), points[2])
        assertEquals(Vec2(260.0, 470.0), points[3])
        assertEquals(box, AiMeasureAnalyzer.boxFromMeasurePoints(points))

        // 오른쪽 가운데 점을 80px 오른쪽으로 끌면 박스 오른변이 따라 옵니다.
        val dragged = points.toMutableList()
        dragged[1] = Vec2(500.0, 335.0)
        val updated = AiMeasureAnalyzer.boxFromMeasurePoints(dragged)!!
        assertEquals(100.0, updated.left, 1e-9)
        assertEquals(500.0, updated.right, 1e-9)
        assertEquals(400.0, updated.widthPx, 1e-9)
        assertEquals(270.0, updated.heightPx, 1e-9)
        // 점이 모자라면 null
        assertNull(AiMeasureAnalyzer.boxFromMeasurePoints(points.take(3)))
    }

    // ---------------------------------------------------------------- ④ 카드·A4·운송장 평면 축척

    @Test
    fun estimateDimensionsByPlane_usesCardHomography() {
        val quad = cardQuad()
        val calibration = calibratePlane(ReferenceType.CARD, quad, longHorizontal = true)
        assertNotNull(calibration)
        // 2px/mm 이므로 171.2×107.96 px 사물은 카드와 같은 85.6×53.98 mm
        val box = AiBox(700.0, 300.0, 871.2, 407.96)
        val dims = AiMeasureAnalyzer.estimateDimensionsByPlane(calibration, box)
        assertNotNull(dims)
        assertEquals(85.6, dims!!.widthMm, 0.5)
        assertEquals(53.98, dims.depthMm, 0.5)
        // 사물이 2배면 치수도 2배
        val big = AiBox(700.0, 300.0, 1042.4, 515.92)
        val bigDims = AiMeasureAnalyzer.estimateDimensionsByPlane(calibration, big)!!
        assertEquals(171.2, bigDims.widthMm, 1.0)
        assertEquals(107.96, bigDims.depthMm, 1.0)
    }

    @Test
    fun estimateDimensionsByPlane_guardsNullCalibrationAndInvalidBox() {
        val calibration = calibratePlane(ReferenceType.CARD, cardQuad(), longHorizontal = true)
        assertNull(AiMeasureAnalyzer.estimateDimensionsByPlane(null, AiBox(700.0, 300.0, 871.2, 407.96)))
        assertNull(AiMeasureAnalyzer.estimateDimensionsByPlane(calibration, AiBox(700.0, 300.0, 700.0, 407.96)))
        assertNull(AiMeasureAnalyzer.estimateDimensionsByPlane(calibration, AiBox(Double.NaN, 300.0, 800.0, 400.0)))
    }

    // ---------------------------------------------------------------- ⑤ Planner 성공·실패

    @Test
    fun planHand_success_returnsFingerLineBoxDimensionsAndPerspectiveHint() {
        val objects = listOf(
            AiBox(120.0, 260.0, 280.0, 340.0, label = "hand-ish", score = 0.95), // 손과 겹침 → 제외
            AiBox(400.0, 300.0, 720.0, 570.0, label = "bottle", score = 0.82)
        )
        val outcome = AiMeasurePlanner.planHand(
            hand = handInput(),
            objects = objects,
            handRef = HandReference.INDEX_FINGER,
            handLengthCm = 7.5,
            imageWidth = 1000,
            imageHeight = 1000
        )
        assertTrue("성공이어야 합니다: $outcome", outcome is AiMeasureOutcome.Success)
        val success = outcome as AiMeasureOutcome.Success
        assertEquals(2, success.referencePoints.size)
        assertEquals(Vec2(100.0, 200.0), success.referencePoints[0])
        assertEquals(Vec2(100.0, 350.0), success.referencePoints[1])
        assertEquals(AiBox(400.0, 300.0, 720.0, 570.0, label = "bottle", score = 0.82), success.objectBox)
        assertEquals(160.0, success.widthMm, 1e-9)
        assertEquals(135.0, success.depthMm, 1e-9)
        assertEquals("bottle", success.objectLabel)
        assertTrue("손 모드는 원근감 안내 플래그가 켜져야 합니다", success.perspectiveHint)
        // 측정점 4개로 바로 옮길 수 있습니다.
        assertEquals(4, success.measurePoints().size)
        assertEquals(320.0, success.objectBox.widthPx, 1e-9)
        assertEquals(270.0, success.objectBox.heightPx, 1e-9)
    }

    @Test
    fun planHand_handSpan_usesThumbToPinkyLine() {
        val landmarks = handLandmarks(thumbTip = Vec2(100.0, 500.0), pinkyTip = Vec2(300.0, 500.0)) // 200px
        val outcome = AiMeasurePlanner.planHand(
            hand = AiHandInput(landmarks, 0.8),
            objects = listOf(AiBox(400.0, 300.0, 560.0, 570.0, score = 0.8)), // 160×270 px
            handRef = HandReference.HAND_SPAN,
            handLengthCm = 20.0, // 20cm ÷ 200px = 0.1cm/px → 16.0cm × 27.0cm
            imageWidth = 1000,
            imageHeight = 1000
        )
        val success = outcome as AiMeasureOutcome.Success
        assertEquals(Vec2(100.0, 500.0), success.referencePoints[0])
        assertEquals(Vec2(300.0, 500.0), success.referencePoints[1])
        assertEquals(160.0, success.widthMm, 1e-6)
        assertEquals(270.0, success.depthMm, 1e-6)
    }

    @Test
    fun planHand_refineLambdaCanAdjustSelectedBox() {
        val picked = AiBox(400.0, 300.0, 720.0, 570.0, score = 0.8)
        val refined = picked.copy(left = 410.0, right = 730.0) // 폭 320 유지, 위치만 이동
        var called = false
        val outcome = AiMeasurePlanner.planHand(
            hand = handInput(),
            objects = listOf(picked),
            handRef = HandReference.INDEX_FINGER,
            handLengthCm = 7.5,
            imageWidth = 1000,
            imageHeight = 1000,
            refine = { called = true; refined }
        )
        assertTrue(called)
        val success = outcome as AiMeasureOutcome.Success
        assertEquals(refined, success.objectBox)
        assertEquals(160.0, success.widthMm, 1e-9)
    }

    @Test
    fun planHand_failures_reportHonestReasons() {
        fun plan(
            hand: AiHandInput? = handInput(),
            objects: List<AiBox> = listOf(AiBox(400.0, 300.0, 720.0, 570.0, score = 0.8)),
            cm: Double? = 7.5,
            w: Int = 1000,
            h: Int = 1000
        ) = AiMeasurePlanner.planHand(hand, objects, HandReference.INDEX_FINGER, cm, w, h)

        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.HAND_LENGTH_MISSING), plan(cm = null))
        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.HAND_LENGTH_MISSING), plan(cm = 0.0))
        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.NO_HAND), plan(hand = null))
        assertEquals(
            AiMeasureOutcome.Failure(AiMeasureFailure.NO_HAND),
            plan(hand = AiHandInput(handLandmarks().dropLast(1), 0.9))
        )
        assertEquals(
            AiMeasureOutcome.Failure(AiMeasureFailure.LOW_CONFIDENCE),
            plan(hand = AiHandInput(handLandmarks(), 0.3))
        )
        assertEquals(
            AiMeasureOutcome.Failure(AiMeasureFailure.LOW_CONFIDENCE),
            plan(hand = AiHandInput(handLandmarks(), null))
        )
        // 검지 길이 10px < 24px
        assertEquals(
            AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_TOO_SHORT),
            plan(hand = AiHandInput(handLandmarks(indexMcp = Vec2(100.0, 200.0), indexTip = Vec2(110.0, 200.0)), 0.9))
        )
        // 손과 겹치는 박스만 존재 → 고를 사물이 없음
        assertEquals(
            AiMeasureOutcome.Failure(AiMeasureFailure.NO_OBJECT),
            plan(objects = listOf(AiBox(120.0, 220.0, 280.0, 330.0, score = 0.95)))
        )
        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.NO_OBJECT), plan(objects = emptyList()))
        // 높이 5px < 8px 인데 면적 비율은 1% 로 통과 → 치수 계산 불가
        val shortBox = AiBox(0.0, 0.0, 500.0, 5.0, score = 0.8)
        val thin = AiMeasurePlanner.planHand(
            hand = handInput(),
            objects = listOf(shortBox),
            handRef = HandReference.INDEX_FINGER,
            handLengthCm = 7.5,
            imageWidth = 500,
            imageHeight = 500
        )
        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.INVALID_SIZE), thin)
    }

    @Test
    fun planCard_success_returnsQuadAndPlaneDimensions() {
        val quad = cardQuad()
        val objects = listOf(
            AiBox(402.0, 402.0, 568.0, 505.0, score = 0.97), // 기준물과 겹침 → 제외
            AiBox(700.0, 300.0, 871.2, 407.96, label = "cup", score = 0.75)
        )
        val outcome = AiMeasurePlanner.planCard(
            corners = quad,
            referenceType = ReferenceType.CARD,
            longHorizontal = true,
            orientationUserSet = true,
            objects = objects,
            imageWidth = 1000,
            imageHeight = 1000
        )
        assertTrue("성공이어야 합니다: $outcome", outcome is AiMeasureOutcome.Success)
        val success = outcome as AiMeasureOutcome.Success
        assertEquals(4, success.referencePoints.size)
        assertEquals(quad, success.referencePoints)
        assertEquals(85.6, success.widthMm, 0.5)
        assertEquals(53.98, success.depthMm, 0.5)
        assertFalse("카드 모드는 손 원근감 안내를 켜지 않습니다", success.perspectiveHint)
        assertEquals(4, success.measurePoints().size)
    }

    @Test
    fun planCard_infersLongHorizontalWhenUserDidNotChooseOrientation() {
        // 카드가 세로로 서 있는 사각형: 긴 변이 세로 → longHorizontal=false 로 추론되어야 합니다.
        val w = 85.6 * 2.0
        val h = 53.98 * 2.0
        val tallQuad = listOf(
            Vec2(400.0, 300.0),
            Vec2(400.0 + h, 300.0),
            Vec2(400.0 + h, 300.0 + w),
            Vec2(400.0, 300.0 + w)
        )
        val outcome = AiMeasurePlanner.planCard(
            corners = tallQuad,
            referenceType = ReferenceType.CARD,
            longHorizontal = true,
            orientationUserSet = false,
            objects = listOf(AiBox(800.0, 300.0, 800.0 + h, 300.0 + w, score = 0.8)),
            imageWidth = 1000,
            imageHeight = 1000
        )
        val success = outcome as AiMeasureOutcome.Success
        // 사물 박스가 카드와 같은 크기이므로 방향과 무관하게 긴 변 85.6 / 짧은 변 53.98 이 나와야 합니다.
        val longSide = maxOf(success.widthMm, success.depthMm)
        val shortSide = minOf(success.widthMm, success.depthMm)
        assertEquals(85.6, longSide, 1.0)
        assertEquals(53.98, shortSide, 1.0)
    }

    @Test
    fun planCard_failures_reportHonestReasons() {
        val quad = cardQuad()
        val defaultObjects = listOf(AiBox(700.0, 300.0, 871.2, 407.96, score = 0.8))
        fun plan(
            corners: List<Vec2>? = quad,
            type: ReferenceType = ReferenceType.CARD,
            objects: List<AiBox> = defaultObjects
        ) = AiMeasurePlanner.planCard(corners, type, true, true, objects, 1000, 1000)

        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND), plan(corners = null))
        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND), plan(corners = quad.take(3)))
        // 너무 작은 사각형
        val tiny = listOf(Vec2(10.0, 10.0), Vec2(12.0, 10.0), Vec2(12.0, 12.0), Vec2(10.0, 12.0))
        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND), plan(corners = tiny))
        // 사물이 기준물과만 겹침
        assertEquals(
            AiMeasureOutcome.Failure(AiMeasureFailure.NO_OBJECT),
            plan(objects = listOf(AiBox(402.0, 402.0, 568.0, 505.0, score = 0.97)))
        )
        // 내 손 기준물로 카드 계획을 부르면 실패
        assertEquals(AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND), plan(type = ReferenceType.MY_INDEX_FINGER))
    }

    // ---------------------------------------------------------------- ⑥ MeasureFlow 반영·드래그 보정

    @Test
    fun applyAiHand_fillsMeasureStateAndDragRecalculates() {
        val box = AiBox(400.0, 300.0, 720.0, 570.0)
        val start = MeasureFlow.start(ReferenceType.MY_INDEX_FINGER, handLengthCm = 7.5)
        val applied = MeasureFlow.applyAiHand(
            start,
            Vec2(100.0, 200.0),
            Vec2(100.0, 350.0),
            AiMeasureAnalyzer.boxToMeasurePoints(box)
        )
        assertEquals(MeasureStep.MEASURE, applied.step)
        assertEquals(2, applied.handRefPoints.size)
        assertEquals(4, applied.measurePoints.size)
        assertTrue(applied.canSave)
        assertTrue(applied.canSkipHeight)
        assertEquals(160.0, applied.values[0]!!, 1e-9)
        assertEquals(135.0, applied.values[1]!!, 1e-9)
        assertNull(applied.values[2])
        // 오른쪽 가운데 점을 80px 더 오른쪽으로 끌면 폭 320→400px, 가로 값이 200mm 로 다시 계산됩니다.
        val draggedPoints = applied.measurePoints.toMutableList()
        draggedPoints[1] = Vec2(800.0, 435.0)
        val dragged = MeasureFlow.updateMeasurePoints(applied, draggedPoints)
        assertEquals(200.0, dragged.values[0]!!, 1e-9)
        assertEquals(135.0, dragged.values[1]!!, 1e-9)
        val draggedBox = AiMeasureAnalyzer.boxFromMeasurePoints(dragged.measurePoints)!!
        assertEquals(400.0, draggedBox.widthPx, 1e-9)
        assertEquals(270.0, draggedBox.heightPx, 1e-9)
    }

    @Test
    fun applyAiHand_rejectsBadInputWithoutChangingState() {
        val base = MeasureFlow.start(ReferenceType.MY_INDEX_FINGER, handLengthCm = 7.5)
        val boxPoints = AiMeasureAnalyzer.boxToMeasurePoints(AiBox(400.0, 300.0, 720.0, 570.0))
        // 손 길이 없음
        val noLength = MeasureFlow.start(ReferenceType.MY_INDEX_FINGER, handLengthCm = null)
        assertEquals(noLength, MeasureFlow.applyAiHand(noLength, Vec2(100.0, 200.0), Vec2(100.0, 350.0), boxPoints))
        // 기준선이 너무 짧음(10px)
        assertEquals(base, MeasureFlow.applyAiHand(base, Vec2(100.0, 200.0), Vec2(110.0, 200.0), boxPoints))
        // 점이 모자람
        assertEquals(base, MeasureFlow.applyAiHand(base, Vec2(100.0, 200.0), Vec2(100.0, 350.0), boxPoints.take(3)))
        // NaN 점
        assertEquals(base, MeasureFlow.applyAiHand(base, Vec2(100.0, 200.0), Vec2(Double.NaN, 350.0), boxPoints))
        // 카드 기준에 손 결과를 넣으면 그대로
        val cardBase = MeasureFlow.start(ReferenceType.CARD)
        assertEquals(cardBase, MeasureFlow.applyAiHand(cardBase, Vec2(100.0, 200.0), Vec2(100.0, 350.0), boxPoints))
    }

    @Test
    fun applyAiCard_fillsCornersAndValuesFromPlane() {
        val quad = cardQuad()
        val box = AiBox(700.0, 300.0, 871.2, 407.96)
        val start = MeasureFlow.start(ReferenceType.CARD, longHorizontal = true, orientationUserSet = true)
        val applied = MeasureFlow.applyAiCard(start, quad, AiMeasureAnalyzer.boxToMeasurePoints(box))
        assertEquals(MeasureStep.MEASURE, applied.step)
        assertTrue(applied.cornersValid)
        assertTrue(applied.cornersAuto)
        assertEquals(4, applied.corners.size)
        assertEquals(4, applied.measurePoints.size)
        assertTrue(applied.canSave)
        assertEquals(85.6, applied.values[0]!!, 0.5)
        assertEquals(53.98, applied.values[1]!!, 0.5)
        assertNull(applied.values[2])
        // 되돌리기 → 점이 3개가 되고 값이 비워집니다(기존 수동 흐름과 동일).
        val undone = MeasureFlow.undoMeasure(applied)
        assertEquals(3, undone.measurePoints.size)
        assertNull(undone.values[1])
    }

    @Test
    fun applyAiCard_rejectsBadCornersWithoutChangingState() {
        val start = MeasureFlow.start(ReferenceType.CARD)
        val boxPoints = AiMeasureAnalyzer.boxToMeasurePoints(AiBox(700.0, 300.0, 871.2, 407.96))
        assertEquals(start, MeasureFlow.applyAiCard(start, emptyList(), boxPoints))
        assertEquals(start, MeasureFlow.applyAiCard(start, cardQuad().take(3), boxPoints))
        assertEquals(start, MeasureFlow.applyAiCard(start, cardQuad(), boxPoints.take(2)))
        val handStart = MeasureFlow.start(ReferenceType.MY_INDEX_FINGER, handLengthCm = 7.5)
        assertEquals(handStart, MeasureFlow.applyAiCard(handStart, cardQuad(), boxPoints))
    }
}
