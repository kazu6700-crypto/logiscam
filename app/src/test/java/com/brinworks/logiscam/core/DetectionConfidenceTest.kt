package com.brinworks.logiscam.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 자동 기준물 검출 신뢰도 문턱(v0.3.2 QA 오검출 대응) 테스트. */
class DetectionConfidenceTest {

    @Test
    fun acceptsOnlyScoresAtOrAboveThreshold() {
        assertTrue(DetectionConfidence.accept(DetectionConfidence.MIN_ACCEPT_SCORE))
        assertTrue(DetectionConfidence.accept(0.25))
        assertFalse(DetectionConfidence.accept(0.079))
        assertFalse(DetectionConfidence.accept(0.035)) // v0.3.2 문턱 — 빛 번짐 오검출 수준
    }

    @Test
    fun rejectsMissingOrInvalidScores() {
        assertFalse(DetectionConfidence.accept(null))
        assertFalse(DetectionConfidence.accept(Double.NaN))
        assertFalse(DetectionConfidence.accept(Double.POSITIVE_INFINITY))
        assertFalse(DetectionConfidence.accept(-0.5))
    }

    @Test
    fun thresholdIsStricterThanV032() {
        assertTrue(DetectionConfidence.MIN_ACCEPT_SCORE > 0.035)
    }
}
