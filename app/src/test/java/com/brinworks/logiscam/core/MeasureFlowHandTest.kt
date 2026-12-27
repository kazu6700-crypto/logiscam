package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.3 내 손(검지 / 한 뼘) 빠른 측정 상태머신 — 2탭 + 2탭 흐름과 방어 로직 테스트. */
class MeasureFlowHandTest {

    private val fingerCm = 7.8

    private fun handReferenceStep(type: ReferenceType = ReferenceType.MY_INDEX_FINGER, cm: Double? = fingerCm): MeasureFlowState =
        MeasureFlow.confirmReference(MeasureFlow.start(type, handLengthCm = cm))

    /** 손가락 7.8cm = 200px, 물체 600px = 23.4cm 가 되도록 좌표를 잡습니다. */
    private fun measureStep(): MeasureFlowState {
        var state = handReferenceStep()
        state = MeasureFlow.addHandRefPoint(state, Vec2(100.0, 100.0))
        state = MeasureFlow.addHandRefPoint(state, Vec2(300.0, 100.0)) // 200px
        return state
    }

    @Test
    fun start_withHandType_staysAtReferenceThenMovesToHandRef() {
        val start = MeasureFlow.start(ReferenceType.MY_INDEX_FINGER, handLengthCm = fingerCm)
        assertEquals(MeasureStep.REFERENCE, start.step)
        assertTrue(start.isHandMode)
        assertEquals(HandReference.INDEX_FINGER, start.hand)
        assertEquals(fingerCm, start.handLengthCm!!, 1e-9)

        val next = MeasureFlow.confirmReference(start)
        assertEquals(MeasureStep.HAND_REF, next.step)
        assertEquals(2, next.step.number) // 진행 배너 2번째 칸
        assertTrue(next.handRefPoints.isEmpty())
    }

    @Test
    fun confirmReference_withoutHandLength_staysAtReference() {
        val missing = MeasureFlow.start(ReferenceType.MY_HAND_SPAN, handLengthCm = null)
        assertNull(missing.handLengthCm)
        assertEquals(MeasureStep.REFERENCE, MeasureFlow.confirmReference(missing).step)
        // 범위 밖 길이는 저장하지 않습니다.
        assertEquals(MeasureStep.REFERENCE, MeasureFlow.confirmReference(MeasureFlow.start(ReferenceType.MY_HAND_SPAN, handLengthCm = 2.0)).step)
        assertEquals(MeasureStep.REFERENCE, MeasureFlow.confirmReference(MeasureFlow.start(ReferenceType.MY_HAND_SPAN, handLengthCm = 31.0)).step)
    }

    @Test
    fun setHandLength_validatesRangeAndRecomputesInMeasureStep() {
        val start = MeasureFlow.start(ReferenceType.MY_INDEX_FINGER)
        assertNull(MeasureFlow.setHandLength(start, 2.5).handLengthCm)
        assertNull(MeasureFlow.setHandLength(start, 30.5).handLengthCm)
        assertEquals(7.8, MeasureFlow.setHandLength(start, 7.8).handLengthCm!!, 1e-9)
        // 카드 기준에는 내 손 길이를 넣지 않습니다.
        val card = MeasureFlow.start(ReferenceType.CARD)
        assertNull(MeasureFlow.setHandLength(card, 7.8).handLengthCm)

        val inMeasure = measureStep()
        val firstPoint = MeasureFlow.addMeasurePoint(inMeasure, Vec2(0.0, 0.0))
        val withWidth = MeasureFlow.addMeasurePoint(firstPoint, Vec2(600.0, 0.0))
        assertEquals(234.0, withWidth.values[0]!!, 1e-6)
        // 길이를 10.0cm로 바꾸면 값도 다시 계산됩니다.
        val changed = MeasureFlow.setHandLength(withWidth, 10.0)
        assertEquals(300.0, changed.values[0]!!, 1e-6)
    }

    @Test
    fun addHandRefPoint_firstTapStaysInHandRef_secondValidTapAutoAdvancesToMeasure() {
        var state = handReferenceStep()
        state = MeasureFlow.addHandRefPoint(state, Vec2(100.0, 100.0))
        assertEquals(MeasureStep.HAND_REF, state.step)
        assertEquals(1, state.handRefPoints.size)
        assertEquals(1, state.referencePoints.size)

        state = MeasureFlow.addHandRefPoint(state, Vec2(300.0, 100.0))
        assertEquals(MeasureStep.MEASURE, state.step)
        assertEquals(2, state.handRefPoints.size)
        assertEquals(200.0, state.handReferencePx!!, 1e-9)
        assertTrue(state.handReferenceValid)
        assertTrue(state.measurePoints.isEmpty())
        assertTrue(state.values.all { it == null })
    }

    @Test
    fun addHandRefPoint_tooShortClearsPointsAndReportsError() {
        var state = handReferenceStep()
        state = MeasureFlow.addHandRefPoint(state, Vec2(100.0, 100.0))
        state = MeasureFlow.addHandRefPoint(state, Vec2(110.0, 100.0)) // 10px < 24px
        assertEquals(MeasureStep.HAND_REF, state.step)
        assertEquals(MeasureFlowError.HAND_REF_TOO_SHORT, state.error)
        assertTrue(state.handRefPoints.isEmpty())

        // 다시 찍으면 오류가 지워지고 진행됩니다.
        state = MeasureFlow.addHandRefPoint(state, Vec2(100.0, 100.0))
        assertNull(state.error)
        assertEquals(1, state.handRefPoints.size)
    }

    @Test
    fun handRefPoint_zeroOrNegativeDistanceIsRejected() {
        var state = handReferenceStep()
        state = MeasureFlow.addHandRefPoint(state, Vec2(50.0, 50.0))
        state = MeasureFlow.addHandRefPoint(state, Vec2(50.0, 50.0)) // 같은 점
        assertEquals(MeasureFlowError.HAND_REF_TOO_SHORT, state.error)
        assertEquals(MeasureStep.HAND_REF, state.step)
    }

    @Test
    fun undoHandRefPoint_dropsLastPoint() {
        var state = handReferenceStep()
        state = MeasureFlow.addHandRefPoint(state, Vec2(100.0, 100.0))
        state = MeasureFlow.undoHandRefPoint(state)
        assertTrue(state.handRefPoints.isEmpty())
        assertEquals(MeasureStep.HAND_REF, state.step)
    }

    @Test
    fun measureStep_twoTapsGiveApproxValueUsingHandScale() {
        var state = measureStep()
        state = MeasureFlow.addMeasurePoint(state, Vec2(0.0, 0.0))
        assertNull(state.values[0])
        state = MeasureFlow.addMeasurePoint(state, Vec2(600.0, 0.0))
        // 7.8cm × 600px ÷ 200px = 23.4cm = 234mm
        assertEquals(234.0, state.values[0]!!, 1e-6)
        assertEquals("약 23.4 cm", LinearScaleMeasure.formatApproxCmFromMm(state.values[0]))
        assertEquals(MeasureSide.WIDTH, state.latestCompletedSide)
        assertEquals(MeasureSide.DEPTH, state.activeSide)

        // 세로 두 점
        state = MeasureFlow.addMeasurePoint(state, Vec2(0.0, 0.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(0.0, 400.0)) // 400/200 × 7.8 = 15.6cm
        assertEquals(156.0, state.values[1]!!, 1e-6)
        assertTrue(state.canSave)
        assertTrue(state.canSkipHeight)

        // 높이 건너뛰기
        state = MeasureFlow.skipHeight(state)
        assertTrue(state.heightSkipped)
        assertNull(state.values[2])
        assertNull(state.activeSide)
    }

    @Test
    fun addMeasurePoint_secondPointTooCloseIsIgnoredAndKeepsFirstPoint() {
        var state = measureStep()
        state = MeasureFlow.addMeasurePoint(state, Vec2(10.0, 10.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(12.0, 10.0)) // 2px < 8px
        assertEquals(MeasureFlowError.MEASURE_TOO_SHORT, state.error)
        assertEquals(1, state.measurePoints.size) // 첫 점은 유지
        assertNull(state.values[0])

        // 다음 탭이 충분히 멀면 정상 계산되고 오류가 지워집니다.
        state = MeasureFlow.addMeasurePoint(state, Vec2(610.0, 10.0)) // 600px
        assertNull(state.error)
        assertEquals(234.0, state.values[0]!!, 1e-6)
    }

    @Test
    fun undoMeasure_withNoObjectPointsReturnsToHandRef() {
        var state = measureStep()
        state = MeasureFlow.addMeasurePoint(state, Vec2(0.0, 0.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(600.0, 0.0))
        assertEquals(234.0, state.values[0]!!, 1e-6)

        state = MeasureFlow.undoMeasure(state) // 600px 점 제거 → 가로 값 사라짐
        assertNull(state.values[0])
        assertEquals(1, state.measurePoints.size)

        state = MeasureFlow.undoMeasure(state) // 마지막 점 제거 → 물체 점 0개 → 손가락 2탭으로 복귀
        assertEquals(MeasureStep.MEASURE, state.step)
        assertEquals(0, state.measurePoints.size)
        state = MeasureFlow.undoMeasure(state)
        assertEquals(MeasureStep.HAND_REF, state.step)
        assertTrue(state.handRefPoints.isEmpty())
    }

    @Test
    fun draggingPointsRecomputesValues() {
        var state = measureStep()
        state = MeasureFlow.addMeasurePoint(state, Vec2(0.0, 0.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(400.0, 0.0))
        assertEquals(156.0, state.values[0]!!, 1e-6)

        // 물체 끝점을 끌어 800px로 늘리면 31.2cm
        state = MeasureFlow.updateMeasurePoints(state, listOf(Vec2(0.0, 0.0), Vec2(800.0, 0.0)))
        assertEquals(312.0, state.values[0]!!, 1e-6)

        // 손가락 기준 점을 늘려 400px로 만들면 값이 절반이 됩니다. (7.8 × 800 ÷ 400 = 15.6 cm)
        state = MeasureFlow.updateHandRefPoints(state, listOf(Vec2(100.0, 100.0), Vec2(500.0, 100.0)))
        assertEquals(156.0, state.values[0]!!, 1e-6)
    }

    @Test
    fun draggingRefPointsTooCloseClearsValues() {
        var state = measureStep()
        state = MeasureFlow.addMeasurePoint(state, Vec2(0.0, 0.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(600.0, 0.0))
        state = MeasureFlow.updateHandRefPoints(state, listOf(Vec2(100.0, 100.0), Vec2(105.0, 100.0)))
        assertEquals(MeasureFlowError.HAND_REF_TOO_SHORT, state.error)
        assertNull(state.values[0])
    }

    @Test
    fun cardReferenceFlowIsPreserved() {
        // 카드/A4 4모서리 흐름은 HAND_REF로 가지 않고 기존 CORNERS 그대로입니다.
        val card = MeasureFlow.start(ReferenceType.CARD, longHorizontal = true)
        val cornersStep = MeasureFlow.confirmReference(card)
        assertEquals(MeasureStep.CORNERS, cornersStep.step)
        assertFalse(cornersStep.isHandMode)
        val corners = listOf(Vec2(100.0, 100.0), Vec2(956.0, 100.0), Vec2(956.0, 640.0), Vec2(100.0, 640.0))
        var state = corners.fold(cornersStep) { acc, p -> MeasureFlow.addManualCorner(acc, p) }
        assertTrue(state.cornersValid)
        state = MeasureFlow.confirmCorners(state)
        assertEquals(MeasureStep.MEASURE, state.step)
        state = MeasureFlow.addMeasurePoint(state, Vec2(100.0, 100.0))
        state = MeasureFlow.addMeasurePoint(state, Vec2(956.0, 100.0))
        // 카드 긴 변 85.6mm 전체 길이와 같아야 합니다.
        assertEquals(85.6, state.values[0]!!, 0.5)
        // 내 손 계산기와 섞이지 않습니다(내 손 모드가 아니므로 "약" 표기가 없습니다).
        assertEquals("86 mm", formatDistance(state.values[0]))
    }

    @Test
    fun selectReference_resetsHandState() {
        val state = measureStep()
        val reset = MeasureFlow.selectReference(state, ReferenceType.A4)
        assertEquals(MeasureStep.REFERENCE, reset.step)
        assertEquals(ReferenceType.A4, reset.refType)
        assertNull(reset.handLengthCm)
        assertTrue(reset.handRefPoints.isEmpty())
        assertNull(reset.calibration)
        // 내 손 기준에서 calibratePlane(네 모서리)은 동작하지 않습니다.
        assertNull(calibratePlane(ReferenceType.MY_INDEX_FINGER, listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0), Vec2(10.0, 10.0), Vec2(0.0, 10.0)), true))
        assertNotNull(reset.refType)
    }
}
