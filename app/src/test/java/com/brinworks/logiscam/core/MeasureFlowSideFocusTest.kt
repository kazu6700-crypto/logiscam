package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.5.1 `가로/세로/높이` 칸 탭 = 활성 축 전환·다시 재기 상태머신 테스트입니다.
 * 내 손 기준: 손가락 7.8cm = 200px → 1px = 0.039cm.
 */
class MeasureFlowSideFocusTest {

    private fun measureStepWithHandRef(): MeasureFlowState {
        var state = MeasureFlow.confirmReference(MeasureFlow.start(ReferenceType.MY_INDEX_FINGER, handLengthCm = 7.8))
        state = MeasureFlow.addHandRefPoint(state, Vec2(100.0, 100.0))
        return MeasureFlow.addHandRefPoint(state, Vec2(300.0, 100.0)) // 200px
    }

    private fun withWidth(s: MeasureFlowState): MeasureFlowState {
        var state = MeasureFlow.addMeasurePoint(s, Vec2(0.0, 0.0))
        return MeasureFlow.addMeasurePoint(state, Vec2(400.0, 0.0)) // 15.6cm
    }

    private fun withDepth(s: MeasureFlowState): MeasureFlowState {
        var state = MeasureFlow.addMeasurePoint(s, Vec2(0.0, 50.0))
        return MeasureFlow.addMeasurePoint(state, Vec2(0.0, 250.0)) // 7.8cm
    }

    private fun withHeight(s: MeasureFlowState): MeasureFlowState {
        var state = MeasureFlow.addMeasurePoint(s, Vec2(50.0, 50.0))
        return MeasureFlow.addMeasurePoint(state, Vec2(50.0, 250.0))
    }

    private fun allThree(): MeasureFlowState = withHeight(withDepth(withWidth(measureStepWithHandRef())))

    @Test
    fun selectedSide_followsFlowWithoutTap() {
        // 3단계 시작: 가로 차례
        assertEquals(MeasureSide.WIDTH, measureStepWithHandRef().selectedSide)
        // 가로 완료 → 세로 차례
        val widthDone = withWidth(measureStepWithHandRef())
        assertEquals(MeasureSide.DEPTH, widthDone.selectedSide)
        // 세 변 완료 → 방금 끝낸 높이
        assertEquals(MeasureSide.HEIGHT, allThree().selectedSide)
        // 3단계 밖에서는 null
        assertNull(MeasureFlow.start(ReferenceType.MY_INDEX_FINGER, handLengthCm = 7.8).selectedSide)
    }

    @Test
    fun selectSide_onMeasuredSide_highlightsItWithoutTouchingValues() {
        val done = allThree()
        val focused = MeasureFlow.selectSide(done, MeasureSide.WIDTH)
        assertEquals(MeasureSide.WIDTH, focused.focusedSide)
        assertEquals(MeasureSide.WIDTH, focused.selectedSide)
        assertEquals(done.values, focused.values)
        assertEquals(6, focused.measurePoints.size)

        // 높이는 방금 끝낸 변 = 이미 선택된 것과 같으므로 여기서도 강조만 됩니다.
        val focusedHeight = MeasureFlow.selectSide(done, MeasureSide.HEIGHT)
        assertEquals(MeasureSide.HEIGHT, focusedHeight.selectedSide)
        assertEquals(done.values, focusedHeight.values)
    }

    @Test
    fun selectSide_onSideBeingMeasured_keepsFocusOnIt() {
        val widthDone = withWidth(measureStepWithHandRef()) // 세로 차례
        val focused = MeasureFlow.selectSide(widthDone, MeasureSide.DEPTH)
        assertEquals(MeasureSide.DEPTH, focused.focusedSide)
        assertEquals(2, focused.measurePoints.size)
    }

    @Test
    fun selectSide_onFutureSide_isIgnored() {
        val widthDone = withWidth(measureStepWithHandRef()) // 높이는 아직 차례가 아님
        val same = MeasureFlow.selectSide(widthDone, MeasureSide.HEIGHT)
        assertNull(same.focusedSide)
        assertEquals(widthDone.measurePoints, same.measurePoints)
        assertEquals(widthDone.values, same.values)
        assertEquals(MeasureSide.DEPTH, same.selectedSide)
    }

    @Test
    fun addMeasurePoint_clearsFocus_soHighlightFollowsTheFlow() {
        val widthDone = withWidth(measureStepWithHandRef())
        val focused = MeasureFlow.selectSide(widthDone, MeasureSide.WIDTH)
        assertEquals(MeasureSide.WIDTH, focused.focusedSide)
        val next = MeasureFlow.addMeasurePoint(focused, Vec2(0.0, 50.0))
        assertNull(next.focusedSide)
        assertEquals(MeasureSide.DEPTH, next.selectedSide)
    }

    @Test
    fun updateMeasurePoints_dragKeepsFocus() {
        val done = allThree()
        val focused = MeasureFlow.selectSide(done, MeasureSide.WIDTH)
        val moved = done.measurePoints.toMutableList()
        moved[1] = Vec2(300.0, 0.0) // 가로를 400 → 300px로 끌어 옮김
        val dragged = MeasureFlow.updateMeasurePoints(focused, moved)
        assertEquals(MeasureSide.WIDTH, dragged.focusedSide)
        assertEquals(117.0, dragged.values[0]!!, 0.01) // mm 단위: 7.8cm × 300px ÷ 200px = 11.7cm = 117mm
        // 나머지 변 값은 그대로입니다.
        assertEquals(focused.values[1]!!, dragged.values[1]!!, 1e-6)
        assertEquals(focused.values[2]!!, dragged.values[2]!!, 1e-6)
    }

    @Test
    fun focusSide_onlyWorksInMeasureStep() {
        val reference = MeasureFlow.start(ReferenceType.CARD)
        assertNull(MeasureFlow.focusSide(reference, MeasureSide.DEPTH).focusedSide)
        assertEquals(MeasureSide.DEPTH, MeasureFlow.focusSide(allThree(), MeasureSide.DEPTH).focusedSide)
        assertNull(MeasureFlow.focusSide(allThree(), null).focusedSide)
    }

    @Test
    fun remeasureSide_height_clearsOnlyHeight() {
        val done = allThree()
        val again = MeasureFlow.remeasureSide(done, MeasureSide.HEIGHT)
        assertEquals(4, again.measurePoints.size)
        assertNull(again.values[2])
        assertTrue(again.values[0] != null && again.values[1] != null)
        assertEquals(MeasureSide.HEIGHT, again.activeSide)
        assertEquals(MeasureSide.HEIGHT, again.selectedSide)
        // 다시 두 점을 찍으면 높이 값이 새로 계산됩니다.
        val redo = withHeight(again)
        assertEquals(done.values[2]!!, redo.values[2]!!, 1e-6)
    }

    @Test
    fun remeasureSide_width_clearsFromThatSideOnward() {
        val done = allThree()
        val again = MeasureFlow.remeasureSide(done, MeasureSide.WIDTH)
        assertTrue(again.measurePoints.isEmpty())
        assertTrue(again.values.all { it == null })
        assertEquals(MeasureSide.WIDTH, again.activeSide)
        assertEquals(MeasureSide.WIDTH, again.selectedSide)
    }

    @Test
    fun remeasureSide_depth_keepsWidthClearsDepthAndHeight() {
        val done = allThree()
        val again = MeasureFlow.remeasureSide(done, MeasureSide.DEPTH)
        assertEquals(2, again.measurePoints.size)
        assertTrue(again.values[0] != null)
        assertNull(again.values[1])
        assertNull(again.values[2])
        assertEquals(MeasureSide.DEPTH, again.activeSide)
    }

    @Test
    fun remeasureSide_heightSkipped_unskipsAndWaitsForHeight() {
        val skipped = MeasureFlow.skipHeight(withDepth(withWidth(measureStepWithHandRef())))
        assertTrue(skipped.heightSkipped)
        assertNull(skipped.values[2])
        assertNull(skipped.selectedSide?.takeIf { it == MeasureSide.HEIGHT })

        val again = MeasureFlow.remeasureSide(skipped, MeasureSide.HEIGHT)
        assertEquals(false, again.heightSkipped)
        assertEquals(MeasureSide.HEIGHT, again.activeSide)
        assertEquals(MeasureSide.HEIGHT, again.selectedSide)
        assertEquals(4, again.measurePoints.size)
    }

    @Test
    fun remeasureSide_onSideNotMeasuredYet_isNoOp() {
        val widthDone = withWidth(measureStepWithHandRef()) // 세로 차례, 높이는 아직
        val same = MeasureFlow.remeasureSide(widthDone, MeasureSide.HEIGHT)
        assertEquals(widthDone.measurePoints, same.measurePoints)
        assertEquals(widthDone.values, same.values)
    }
}
