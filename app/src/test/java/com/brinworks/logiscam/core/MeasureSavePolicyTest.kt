package com.brinworks.logiscam.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 측정 결과 저장 최소 조건 테스트(v0.3.2 QA: 한 값만 있어도 저장되던 문제). */
class MeasureSavePolicyTest {

    @Test
    fun requiresBothWidthAndDepth() {
        assertTrue(MeasureSavePolicy.canSave(47.0, 59.0))
        assertFalse(MeasureSavePolicy.canSave(47.0, null))
        assertFalse(MeasureSavePolicy.canSave(null, 59.0))
        assertFalse(MeasureSavePolicy.canSave(null, null))
    }

    @Test
    fun heightIsOptional_soWidthAndDepthAloneCanSave() {
        assertTrue(MeasureSavePolicy.canSave(470.0, 314.0))
    }

    @Test
    fun rejectsInvalidNumbers() {
        assertFalse(MeasureSavePolicy.canSave(Double.NaN, 59.0))
        assertFalse(MeasureSavePolicy.canSave(47.0, Double.POSITIVE_INFINITY))
        assertFalse(MeasureSavePolicy.canSave(-1.0, 59.0))
        assertFalse(MeasureSavePolicy.isValid(null))
        assertTrue(MeasureSavePolicy.isValid(0.0))
    }

    @Test
    fun skipHeightFollowsTheSameMinimumCondition() {
        assertTrue(MeasureSavePolicy.canSkipHeight(47.0, 59.0))
        assertFalse(MeasureSavePolicy.canSkipHeight(47.0, null))
        assertFalse(MeasureSavePolicy.canSkipHeight(null, null))
    }
}
