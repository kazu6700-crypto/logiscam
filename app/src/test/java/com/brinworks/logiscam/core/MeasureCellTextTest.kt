package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.1 회귀 테스트: 측정값 칸에서 `mm` 단위가 줄바꿈으로 잘리지 않게 숫자·단위를 나눕니다. */
class MeasureCellTextTest {

    @Test
    fun millimetreValueBelowTenCentimetresSplitsNumberAndUnit() {
        val cell = splitMeasureValue(39.4)
        assertEquals("39", cell.number)
        assertEquals("mm", cell.unit)
        assertTrue(cell.hasValue)
    }

    @Test
    fun centimetreValueSplitsNumberAndUnit() {
        val cell = splitMeasureValue(421.0)
        assertEquals("42.1", cell.number)
        assertEquals("cm", cell.unit)
        assertTrue(cell.hasValue)
    }

    @Test
    fun boundaryAtOneHundredMillimetresUsesCentimetres() {
        val below = splitMeasureValue(99.0)
        assertEquals("99", below.number)
        assertEquals("mm", below.unit)

        val atBoundary = splitMeasureValue(100.0)
        assertEquals("10.0", atBoundary.number)
        assertEquals("cm", atBoundary.unit)
    }

    @Test
    fun largeValueKeepsUnitSeparateSoItNeverWraps() {
        val cell = splitMeasureValue(9999.0)
        assertEquals("999.9", cell.number)
        assertEquals("cm", cell.unit)
    }

    @Test
    fun emptyValuesHaveNoNumberOrUnit() {
        for (value in listOf(null, Double.NaN, -1.0, Double.POSITIVE_INFINITY)) {
            val cell = splitMeasureValue(value)
            assertEquals("", cell.number)
            assertEquals("", cell.unit)
            assertFalse(cell.hasValue)
        }
    }
}
