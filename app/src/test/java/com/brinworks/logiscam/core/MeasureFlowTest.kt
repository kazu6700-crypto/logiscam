package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.2 사진 측정 3단계 상태머신·4모서리 자동 정렬 테스트. */
class MeasureFlowTest {

    private fun cardFlow(): MeasureFlowState =
        MeasureFlow.confirmReference(MeasureFlow.start(ReferenceType.CARD, longHorizontal = true))

    // 카드 85.6 × 53.98 mm 를 픽셀로 10배(856 × 540 px) 크게 찍었다고 가정한 사각형입니다.
    private val cardCorners = listOf(
        Vec2(100.0, 100.0),   // 왼쪽 위
        Vec2(956.0, 100.0),   // 오른쪽 위
        Vec2(956.0, 640.0),   // 오른쪽 아래
        Vec2(100.0, 640.0)    // 왼쪽 아래
    )

    @Test
    fun start_beginsAtReferenceStepAndConfirmMovesToCorners() {
        val start = MeasureFlow.start(ReferenceType.A4, longHorizontal = false, orientationUserSet = true)
        assertEquals(MeasureStep.REFERENCE, start.step)
        assertEquals(ReferenceType.A4, start.refType)
        assertFalse(start.longHorizontal)
        assertTrue(start.orientationUserSet)
        assertTrue(start.corners.isEmpty())
        assertNull(start.nextCorner)

        val corners = MeasureFlow.confirmReference(start)
        assertEquals(MeasureStep.CORNERS, corners.step)
        assertEquals(CornerSlot.TOP_LEFT, corners.nextCorner)
        assertEquals(1, corners.nextCorner!!.number)
        assertEquals("①", corners.nextCorner!!.marker())
        assertEquals("왼쪽 위", corners.nextCorner!!.label(AppLanguage.KOREAN))
        // 1단계가 아닐 때 confirmReference 는 무시합니다.
        assertEquals(corners, MeasureFlow.confirmReference(corners))
    }

    @Test
    fun autoDetect_validCornersSkipManualTaps_otherwiseManualStartsAtZero() {
        val detecting = MeasureFlow.setDetecting(cardFlow())
        assertTrue(detecting.cornersDetecting)
        assertEquals(0, detecting.cornersCount)

        // 감지 실패 → 수동 0/4, 첫 모서리는 ① 왼쪽 위.
        val failed = MeasureFlow.onAutoDetected(detecting, null)
        assertFalse(failed.cornersDetecting)
        assertFalse(failed.cornersValid)
        assertEquals(0, failed.cornersCount)
        assertEquals(CornerSlot.TOP_LEFT, failed.nextCorner)

        // 감지 성공 → 4/4, 자동 상태.
        val found = MeasureFlow.onAutoDetected(detecting, cardCorners)
        assertTrue(found.cornersAuto)
        assertTrue(found.cornersValid)
        assertEquals(4, found.cornersCount)
        assertNull(found.nextCorner)
        assertNotNull(found.calibration)
        assertTrue(found.longHorizontal)
        // 자동 감지 후 바로 3단계로.
        assertEquals(MeasureStep.MEASURE, MeasureFlow.confirmCorners(found).step)
    }

    @Test
    fun autoDetect_rejectsTinyOrDegenerateQuad() {
        val detecting = MeasureFlow.setDetecting(cardFlow())
        val tiny = listOf(Vec2(10.0, 10.0), Vec2(12.0, 10.0), Vec2(12.0, 12.0), Vec2(10.0, 12.0))
        val result = MeasureFlow.onAutoDetected(detecting, tiny)
        assertFalse(result.cornersValid)
        assertFalse(result.cornersAuto)
        assertEquals(0, result.cornersCount)
    }

    @Test
    fun manualCorners_inAnyOrderAreSortedClockwiseAndCalibrated() {
        // ③ → ① → ④ → ② 순서로 흐트러져 눌러도 시계 방향으로 정렬됩니다.
        var state = cardFlow()
        state = MeasureFlow.addManualCorner(state, cardCorners[2])
        assertEquals(1, state.cornersCount)
        assertEquals(CornerSlot.TOP_RIGHT, state.nextCorner)
        state = MeasureFlow.addManualCorner(state, cardCorners[0])
        assertEquals(2, state.cornersCount)
        assertEquals(CornerSlot.BOTTOM_RIGHT, state.nextCorner)
        state = MeasureFlow.addManualCorner(state, cardCorners[3])
        assertEquals(3, state.cornersCount)
        assertEquals(CornerSlot.BOTTOM_LEFT, state.nextCorner)
        assertFalse(state.cornersValid)
        state = MeasureFlow.addManualCorner(state, cardCorners[1])

        assertTrue(state.cornersValid)
        assertFalse(state.cornersAuto)
        assertEquals(4, state.cornersCount)
        assertNull(state.nextCorner)
        // 왼쪽 위 → 오른쪽 위 → 오른쪽 아래 → 왼쪽 아래 순으로 정렬.
        assertEquals(cardCorners, state.corners)
        // 카드 긴 변이 가로이므로 가로 85.6 mm × 세로 53.98 mm.
        val cal = state.calibration!!
        assertEquals(85.6, cal.distanceMm(state.corners[0], state.corners[1])!!, 0.3)
        assertEquals(53.98, cal.distanceMm(state.corners[1], state.corners[2])!!, 0.3)
        // 4개를 다 찍어도 자동으로 3단계로 넘어가지 않고 사용자가 `다음: 물체 가로 재기`를 누릅니다.
        assertEquals(MeasureStep.CORNERS, state.step)
        assertEquals(MeasureStep.MEASURE, MeasureFlow.confirmCorners(state).step)
    }

    @Test
    fun manualCorners_closeOrOverlappingQuadResetsWithInvalidError() {
        var state = cardFlow()
        // 네 모서리가 1px 간격으로 뭉쳐 있음.
        state = MeasureFlow.addManualCorner(state, Vec2(50.0, 50.0))
        state = MeasureFlow.addManualCorner(state, Vec2(51.0, 50.0))
        state = MeasureFlow.addManualCorner(state, Vec2(51.0, 51.0))
        state = MeasureFlow.addManualCorner(state, Vec2(50.0, 51.0))
        assertEquals(MeasureFlowError.CORNERS_INVALID, state.error)
        assertFalse(state.cornersValid)
        assertEquals(0, state.cornersCount)
        assertEquals(MeasureStep.CORNERS, state.step)
        assertEquals(CornerSlot.TOP_LEFT, state.nextCorner)
        // 유효하지 않으면 3단계로 못 넘어갑니다.
        assertEquals(MeasureStep.CORNERS, MeasureFlow.confirmCorners(state).step)
        // 다음 탭으로 다시 시작하면 오류가 지워집니다.
        val retry = MeasureFlow.addManualCorner(state, cardCorners[0])
        assertNull(retry.error)
        assertEquals(1, retry.cornersCount)
    }

    @Test
    fun manualCorners_selfIntersectingOrDuplicatePointsAreRejected() {
        var state = cardFlow()
        state = MeasureFlow.addManualCorner(state, Vec2(10.0, 10.0))
        state = MeasureFlow.addManualCorner(state, Vec2(400.0, 10.0))
        state = MeasureFlow.addManualCorner(state, Vec2(10.0, 10.0)) // 같은 점 중복
        state = MeasureFlow.addManualCorner(state, Vec2(400.0, 300.0))
        assertEquals(MeasureFlowError.CORNERS_INVALID, state.error)
        assertEquals(0, state.cornersCount)
    }

    @Test
    fun undoCorner_stepsBackOneAndAutoResetsToManual() {
        var state = cardFlow()
        cardCorners.forEach { state = MeasureFlow.addManualCorner(state, it) }
        assertTrue(state.cornersValid)
        state = MeasureFlow.undoCorner(state)
        assertEquals(3, state.cornersCount)
        assertFalse(state.cornersValid)
        assertEquals(CornerSlot.BOTTOM_LEFT, state.nextCorner)

        val auto = MeasureFlow.onAutoDetected(MeasureFlow.setDetecting(cardFlow()), cardCorners)
        val manualAgain = MeasureFlow.undoCorner(auto)
        assertFalse(manualAgain.cornersAuto)
        assertFalse(manualAgain.cornersValid)
        assertEquals(0, manualAgain.cornersCount)
    }

    @Test
    fun updateCorners_dragKeepsPointsAndRecomputesValidity() {
        var state = cardFlow()
        cardCorners.forEach { state = MeasureFlow.addManualCorner(state, it) }
        // 오른쪽 아래를 살짝 옮겨도 유효.
        val moved = listOf(cardCorners[0], cardCorners[1], Vec2(950.0, 640.0), cardCorners[3])
        val dragged = MeasureFlow.updateCorners(state, moved)
        assertTrue(dragged.cornersValid)
        assertNull(dragged.error)
        // 너무 가깝게 겹치면 유효하지 않음 표시(점은 남겨 더 끌 수 있게).
        val collapsed = listOf(
            Vec2(100.0, 100.0), Vec2(101.0, 100.0), Vec2(101.0, 101.0), Vec2(100.0, 101.0)
        )
        val broken = MeasureFlow.updateCorners(state, collapsed)
        assertFalse(broken.cornersValid)
        assertEquals(MeasureFlowError.CORNERS_INVALID, broken.error)
        assertEquals(4, broken.cornersCount)
    }

    @Test
    fun measurePoints_twoTapsPerSideProduceValuesImmediately() {
        val ready = MeasureFlow.confirmCorners(MeasureFlow.onAutoDetected(MeasureFlow.setDetecting(cardFlow()), cardCorners))
        assertEquals(MeasureStep.MEASURE, ready.step)
        assertEquals(MeasureSide.WIDTH, ready.activeSide)
        assertTrue(ready.waitingForFirstPoint)
        assertFalse(ready.canSave)

        // 가로: 시작점만 찍었을 때는 아직 값 없음.
        var state = MeasureFlow.addMeasurePoint(ready, Vec2(100.0, 370.0))
        assertEquals(MeasureSide.WIDTH, state.activeSide)
        assertFalse(state.waitingForFirstPoint)
        assertNull(state.values[0])
        assertFalse(state.canSave)

        // 끝점을 찍으면 즉시 가로 값(mm)이 나옵니다. (집게 428px → 42.8mm)
        state = MeasureFlow.addMeasurePoint(state, Vec2(528.0, 370.0))
        assertNotNull(state.values[0])
        assertEquals(42.8, state.values[0]!!, 0.3)
        assertEquals(MeasureSide.DEPTH, state.activeSide)
        assertTrue(state.waitingForFirstPoint)
        assertEquals(MeasureSide.WIDTH, state.latestCompletedSide)
        assertFalse(state.canSave)

        // 세로 두 점 → 값 + 저장 가능.
        state = MeasureFlow.addMeasurePoint(state, Vec2(300.0, 100.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(300.0, 370.0))
        assertNotNull(state.values[1])
        assertEquals(27.0, state.values[1]!!, 0.3)
        assertEquals(MeasureSide.HEIGHT, state.activeSide)
        assertTrue(state.canSave)
        assertEquals(MeasureSide.DEPTH, state.latestCompletedSide)

        // 높이 두 점 → 세 값 완료.
        state = MeasureFlow.addMeasurePoint(state, Vec2(700.0, 100.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(700.0, 370.0))
        assertNotNull(state.values[2])
        assertNull(state.activeSide)
        assertEquals(6, state.measurePoints.size)
        assertEquals(MeasureSide.HEIGHT, state.latestCompletedSide)
        // 6점 뒤에는 더 찍히지 않습니다.
        assertEquals(6, MeasureFlow.addMeasurePoint(state, Vec2(0.0, 0.0)).measurePoints.size)
    }

    @Test
    fun skipHeight_requiresWidthAndDepth_andUnskipsOnUndo() {
        val ready = MeasureFlow.confirmCorners(MeasureFlow.onAutoDetected(MeasureFlow.setDetecting(cardFlow()), cardCorners))
        var state = MeasureFlow.addMeasurePoint(ready, Vec2(100.0, 370.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(528.0, 370.0))
        // 가로만 있으면 건너뛰기 불가.
        assertFalse(state.canSkipHeight)
        assertEquals(state, MeasureFlow.skipHeight(state))

        state = MeasureFlow.addMeasurePoint(state, Vec2(300.0, 100.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(300.0, 370.0))
        assertTrue(state.canSkipHeight)
        val skipped = MeasureFlow.skipHeight(state)
        assertTrue(skipped.heightSkipped)
        assertEquals(4, skipped.measurePoints.size)
        assertNull(skipped.activeSide)
        assertTrue(skipped.canSave)
        assertEquals(MeasureStep.MEASURE, MeasureFlow.confirmCorners(skipped).step)
        // 건너뛴 뒤에는 높이 점이 찍히지 않습니다.
        assertEquals(4, MeasureFlow.addMeasurePoint(skipped, Vec2(10.0, 10.0)).measurePoints.size)
        // 되돌리기로 4점 아래가 되면 건너뛰기가 풀립니다.
        val undone = MeasureFlow.undoMeasure(skipped)
        assertEquals(3, undone.measurePoints.size)
        assertFalse(undone.heightSkipped)
        assertEquals(MeasureSide.DEPTH, undone.activeSide)
    }

    @Test
    fun undoMeasure_recomputesValuesAndResetsLatestSide() {
        val ready = MeasureFlow.confirmCorners(MeasureFlow.onAutoDetected(MeasureFlow.setDetecting(cardFlow()), cardCorners))
        var state = ready
        listOf(
            Vec2(100.0, 370.0), Vec2(528.0, 370.0),
            Vec2(300.0, 100.0), Vec2(300.0, 370.0)
        ).forEach { state = MeasureFlow.addMeasurePoint(state, it) }
        assertNotNull(state.values[1])
        state = MeasureFlow.undoMeasure(state)
        assertEquals(3, state.measurePoints.size)
        assertNotNull(state.values[0])
        assertNull(state.values[1])
        assertFalse(state.canSave)
        assertEquals(MeasureSide.DEPTH, state.activeSide)
        assertEquals(MeasureSide.WIDTH, state.latestCompletedSide)
    }

    @Test
    fun toggleOrientation_swapsWidthAndDepthScale() {
        val ready = MeasureFlow.confirmCorners(MeasureFlow.onAutoDetected(MeasureFlow.setDetecting(cardFlow()), cardCorners))
        var state = MeasureFlow.addMeasurePoint(ready, Vec2(100.0, 370.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(528.0, 370.0))
        val widthHorizontal = state.values[0]!!
        val toggled = MeasureFlow.toggleOrientation(state)
        assertFalse(toggled.longHorizontal)
        assertTrue(toggled.orientationUserSet)
        // 축척 방향이 바뀌면 같은 픽셀 거리도 다른 mm 가 됩니다.
        assertNotNull(toggled.values[0])
        assertTrue(kotlin.math.abs(toggled.values[0]!! - widthHorizontal) > 1.0)
    }

    @Test
    fun selectReference_resetsToStepOneFromAnyStep() {
        val inMeasure = MeasureFlow.confirmCorners(
            MeasureFlow.onAutoDetected(MeasureFlow.setDetecting(cardFlow()), cardCorners)
        )
        val reset = MeasureFlow.selectReference(inMeasure, ReferenceType.A4)
        assertEquals(MeasureStep.REFERENCE, reset.step)
        assertEquals(ReferenceType.A4, reset.refType)
        assertTrue(reset.corners.isEmpty())
        assertFalse(reset.cornersValid)
        assertTrue(reset.measurePoints.isEmpty())
        assertEquals(listOf(null, null, null), reset.values)
    }

    @Test
    fun sideLabels_followLanguage() {
        assertEquals("가로", MeasureSide.WIDTH.label(AppLanguage.KOREAN))
        assertEquals("Depth", MeasureSide.DEPTH.label(AppLanguage.ENGLISH))
        assertEquals("③", CornerSlot.BOTTOM_RIGHT.marker())
        assertEquals("bottom-left", CornerSlot.BOTTOM_LEFT.label(AppLanguage.ENGLISH))
    }
}
