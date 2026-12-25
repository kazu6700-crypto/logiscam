package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShotQualityTest {

    private fun fill(size: Int, value: Int): IntArray = IntArray(size) { value }

    @Test
    fun analyzeLuma_constantFrame_hasNoSharpenessOrMotion() {
        val luma = fill(16 * 16, 100)
        val metrics = ShotQuality.analyzeLuma(luma, 16, 16)
        assertEquals(100.0, metrics.meanLuma, 1e-9)
        assertEquals(0.0, metrics.darkRatio, 1e-9)
        assertEquals(0.0, metrics.brightRatio, 1e-9)
        assertEquals(0.0, metrics.sharpness, 1e-9)
        assertEquals(0.0, metrics.motion, 1e-9)
    }

    @Test
    fun analyzeLuma_checkerboard_hasHighLaplacianVariance() {
        val width = 16
        val height = 16
        val luma = IntArray(width * height) { index ->
            val x = index % width
            val y = index / width
            if ((x + y) % 2 == 0) 0 else 255
        }
        assertEquals(1040400.0, ShotQuality.laplacianVariance(luma, width, height), 1.0)
    }

    @Test
    fun laplacianVariance_tooSmallFrame_returnsNaN() {
        assertTrue(ShotQuality.laplacianVariance(IntArray(4) { 10 }, 2, 2).isNaN())
        assertTrue(ShotQuality.laplacianVariance(IntArray(9) { 10 }, 3, 3).isFinite())
    }

    @Test
    fun analyzeLuma_darkFrame_reportsLowLightAndBlur() {
        val luma = fill(16 * 16, 20)
        val metrics = ShotQuality.analyzeLuma(luma, 16, 16)
        assertEquals(20.0, metrics.meanLuma, 1e-9)
        assertEquals(1.0, metrics.darkRatio, 1e-9)

        val advice = ShotQuality.advice(metrics)
        val lowLight = advice.issues.firstOrNull { it.kind == ShotIssueKind.LOW_LIGHT }
        assertTrue(lowLight != null)
        assertEquals(ShotSeverity.WARN, lowLight!!.severity)
        assertFalse(advice.ok)
        assertEquals(ShotSeverity.WARN, advice.level)
    }

    @Test
    fun analyzeLuma_motionIsMeanAbsoluteDifferenceFromPreviousFrame() {
        val current = fill(16 * 16, 100)
        val previous = fill(16 * 16, 130)
        val metrics = ShotQuality.analyzeLuma(current, 16, 16, previous)
        assertEquals(30.0, metrics.motion, 1e-9)
    }

    @Test
    fun analyzeLuma_previousFrameOfDifferentSize_isIgnored() {
        val current = fill(8 * 8, 100)
        val previous = fill(16 * 16, 0)
        val metrics = ShotQuality.analyzeLuma(current, 8, 8, previous)
        assertEquals(0.0, metrics.motion, 1e-9)
    }

    @Test
    fun advice_cleanMetrics_hasNoIssues() {
        val advice = ShotQuality.advice(ShotMetrics(120.0, 0.0, 0.0, 200.0, 0.0))
        assertTrue(advice.ok)
        assertEquals(null, advice.level)
        assertEquals(null, advice.primary)
    }

    @Test
    fun advice_boundariesMapToCautionAndWarn() {
        val cautionLight = ShotQuality.advice(ShotMetrics(50.0, 0.0, 0.0, 200.0, 0.0))
        assertEquals(ShotSeverity.CAUTION, cautionLight.level)

        val warnLightByRatio = ShotQuality.advice(ShotMetrics(120.0, 0.61, 0.0, 200.0, 0.0))
        assertEquals(ShotSeverity.WARN, warnLightByRatio.level)

        val cautionBright = ShotQuality.advice(ShotMetrics(120.0, 0.0, 0.40, 200.0, 0.0))
        assertEquals(ShotIssueKind.OVEREXPOSED, cautionBright.primary?.kind)
        assertEquals(ShotSeverity.CAUTION, cautionBright.primary?.severity)

        val cautionBlur = ShotQuality.advice(ShotMetrics(120.0, 0.0, 0.0, 100.0, 0.0))
        assertEquals(ShotIssueKind.BLURRY, cautionBlur.primary?.kind)
        assertEquals(ShotSeverity.CAUTION, cautionBlur.primary?.severity)

        val warnBlur = ShotQuality.advice(ShotMetrics(120.0, 0.0, 0.0, 59.9, 0.0))
        assertEquals(ShotSeverity.WARN, warnBlur.primary?.severity)

        val cautionShake = ShotQuality.advice(ShotMetrics(120.0, 0.0, 0.0, 200.0, 10.0))
        assertEquals(ShotIssueKind.SHAKY, cautionShake.primary?.kind)
        assertEquals(ShotSeverity.CAUTION, cautionShake.primary?.severity)

        val warnShake = ShotQuality.advice(ShotMetrics(120.0, 0.0, 0.0, 200.0, 20.0))
        assertEquals(ShotSeverity.WARN, warnShake.primary?.severity)
    }

    @Test
    fun advice_unknownSharpness_neverReportsBlurry() {
        val advice = ShotQuality.advice(ShotMetrics(120.0, 0.0, 0.0, Double.NaN, 0.0))
        assertTrue(advice.ok)
    }

    @Test
    fun advice_severeIssueComesFirst() {
        val advice = ShotQuality.advice(ShotMetrics(120.0, 0.0, 0.0, 100.0, 20.0))
        assertEquals(ShotIssueKind.SHAKY, advice.issues.first().kind)
        assertEquals(ShotSeverity.WARN, advice.issues.first().severity)
        assertEquals(ShotIssueKind.BLURRY, advice.issues.last().kind)
        assertEquals(ShotIssueKind.SHAKY, advice.primary?.kind)
    }
}
