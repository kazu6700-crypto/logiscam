package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** core/LevelIndicator.kt 단위 테스트(10케이스). */
class LevelIndicatorTest {

    @Test
    fun fromGravity_portraitUpright_isLevelAtZero() {
        val reading = LevelIndicator.fromGravity(0.0, 9.81, 0.0)
        assertTrue(reading != null)
        assertEquals(0.0, reading!!.rollDeg, 1e-6)
        assertEquals(0.0, reading.pitchDeg, 1e-6)
        val guide = LevelIndicator.evaluate(reading)
        assertTrue(guide.onTarget)
        assertNull(guide.direction)
    }

    @Test
    fun fromGravity_flatFacingUp_hasPitchOfNinety() {
        val reading = LevelIndicator.fromGravity(0.0, 0.0, 9.81)
        assertTrue(reading != null)
        assertEquals(0.0, reading!!.rollDeg, 1e-6)
        assertEquals(90.0, reading.pitchDeg, 1e-6)
    }

    @Test
    fun evaluate_landscapeBothWays_countsAsLevel() {
        val right = LevelIndicator.fromGravity(9.81, 0.0, 0.0)!!
        val left = LevelIndicator.fromGravity(-9.81, 0.0, 0.0)!!
        assertEquals(90.0, right.rollDeg, 1e-6)
        assertEquals(-90.0, left.rollDeg, 1e-6)
        assertTrue(LevelIndicator.evaluate(right).onTarget)
        assertTrue(LevelIndicator.evaluate(left).onTarget)
        assertNull(LevelIndicator.evaluate(right).direction)
        assertNull(LevelIndicator.evaluate(left).direction)
    }

    @Test
    fun fromGravity_zeroOrNonFinite_returnsNull() {
        assertNull(LevelIndicator.fromGravity(0.0, 0.0, 0.0))
        assertNull(LevelIndicator.fromGravity(Double.NaN, 0.0, 9.81))
        assertNull(LevelIndicator.fromGravity(0.0, Double.POSITIVE_INFINITY, 0.0))
    }

    @Test
    fun fromGravity_isScaleInvariant() {
        val unit = LevelIndicator.fromGravity(0.0, 1.0, 0.0)!!
        val scaled = LevelIndicator.fromGravity(0.0, 9.81, 0.0)!!
        assertEquals(scaled.rollDeg, unit.rollDeg, 1e-6)
        assertEquals(scaled.pitchDeg, unit.pitchDeg, 1e-6)
    }

    @Test
    fun evaluate_tiltedRightAndLeft_reportDirection() {
        val tiltedRight = LevelIndicator.fromGravity(2.0, 9.81, 0.0)!!
        val tiltedLeft = LevelIndicator.fromGravity(-2.0, 9.81, 0.0)!!
        assertTrue(tiltedRight.rollDeg > LevelIndicator.LEVEL_TOLERANCE_DEG)
        val rightGuide = LevelIndicator.evaluate(tiltedRight)
        assertFalse(rightGuide.onTarget)
        assertEquals(TiltDirection.RIGHT, rightGuide.direction)
        val leftGuide = LevelIndicator.evaluate(tiltedLeft)
        assertFalse(leftGuide.onTarget)
        assertEquals(TiltDirection.LEFT, leftGuide.direction)
    }

    @Test
    fun evaluate_rollToleranceBoundary() {
        assertTrue(LevelIndicator.evaluate(LevelReading(3.0, 0.0)).onTarget)
        assertTrue(LevelIndicator.evaluate(LevelReading(-3.0, 0.0)).onTarget)
        val justOver = LevelIndicator.evaluate(LevelReading(3.01, 0.0))
        assertFalse(justOver.onTarget)
        assertEquals(TiltDirection.RIGHT, justOver.direction)
    }

    @Test
    fun evaluate_pitchTarget_requiresPitchOnlyWhenGiven() {
        val reading = LevelReading(0.0, 60.0)
        // pitchTargetDeg를 넘기지 않으면 롤만 봅니다.
        assertTrue(LevelIndicator.evaluate(reading).onTarget)
        // 상자 윗면을 내려다보는 촬영(90°)을 요구하면 pitch가 멀어 보류합니다.
        val off = LevelIndicator.evaluate(reading, pitchTargetDeg = 90.0)
        assertFalse(off.onTarget)
        assertNull(off.direction)
        assertTrue(LevelIndicator.evaluate(LevelReading(0.0, 88.0), pitchTargetDeg = 90.0).onTarget)
    }

    @Test
    fun smooth_lowPassMovesTowardReadingByAlpha() {
        val previous = LevelReading(10.0, 5.0)
        val reading = LevelReading(20.0, 15.0)
        val smoothed = LevelIndicator.smooth(previous, reading, alpha = 0.2)
        assertEquals(12.0, smoothed.rollDeg, 1e-9)
        assertEquals(7.0, smoothed.pitchDeg, 1e-9)
        assertEquals(reading, LevelIndicator.smooth(null, reading, alpha = 0.2))
    }

    @Test
    fun smooth_wrapsAcrossMinus180And180() {
        val smoothed = LevelIndicator.smooth(LevelReading(179.0, 0.0), LevelReading(-179.0, 0.0), alpha = 0.5)
        assertEquals(-180.0, smoothed.rollDeg, 1e-9)
    }
}
