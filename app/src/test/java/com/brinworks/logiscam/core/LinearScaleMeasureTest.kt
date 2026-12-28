package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.3 내 손(검지 / 한 뼘) 빠른 측정 계산기 단위 테스트. */
class LinearScaleMeasureTest {

    // --- cm 입력 검증 ---

    @Test
    fun parse_acceptsNumbersCommaAndCmSuffix() {
        assertEquals(7.8, HandLengthInput.parse("7.8").cm!!, 1e-9)
        assertEquals(7.8, HandLengthInput.parse("7,8").cm!!, 1e-9)
        assertEquals(7.8, HandLengthInput.parse(" 7.8 cm ").cm!!, 1e-9)
        assertEquals(7.8, HandLengthInput.parse("7.8CM").cm!!, 1e-9)
        assertEquals(10.0, HandLengthInput.parse("10").cm!!, 1e-9)
        assertEquals(7.85, HandLengthInput.parse("7.85").cm!!, 1e-9)
        assertTrue(HandLengthInput.parse("7.8").ok)
        assertNull(HandLengthInput.parse("7.8").error)
    }

    @Test
    fun parse_acceptsRangeBoundaries() {
        assertEquals(3.0, HandLengthInput.parse("3").cm!!, 1e-9)
        assertEquals(30.0, HandLengthInput.parse("30.0").cm!!, 1e-9)
        assertTrue(HandLengthInput.isValidCm(3.0))
        assertTrue(HandLengthInput.isValidCm(30.0))
    }

    @Test
    fun parse_rejectsEmptyInput() {
        for (raw in listOf(null, "", "   ", "cm")) {
            val result = HandLengthInput.parse(raw)
            assertNull(result.cm)
            assertEquals(HandLengthError.EMPTY, result.error)
            assertFalse(result.ok)
        }
    }

    @Test
    fun parse_rejectsLettersAndMalformedNumbers() {
        for (raw in listOf("abc", "7..8", "7.8.1", "1e1", "7 8", "약 7.8", "7.8mm")) {
            val result = HandLengthInput.parse(raw)
            assertNull("$raw should be rejected", result.cm)
            assertEquals("$raw", HandLengthError.NOT_A_NUMBER, result.error)
        }
    }

    @Test
    fun parse_rejectsOutOfRangeValues() {
        for (raw in listOf("0", "2.9", "-5", "30.1", "100", "7.8cmx")) {
            val result = HandLengthInput.parse(raw)
            assertNull(result.cm)
            // "7.8cmx"는 숫자가 아니라 문자 오류, 나머지는 범위 오류입니다.
            val expected = if (raw == "7.8cmx") HandLengthError.NOT_A_NUMBER else HandLengthError.OUT_OF_RANGE
            assertEquals(raw, expected, result.error)
        }
        assertFalse(HandLengthInput.isValidCm(2.99))
        assertFalse(HandLengthInput.isValidCm(30.01))
        assertFalse(HandLengthInput.isValidCm(Double.NaN))
        assertFalse(HandLengthInput.isValidCm(null))
    }

    @Test
    fun format_roundsToOneDecimalAndAddsUnit() {
        assertEquals("7.8", HandLengthInput.formatNumber(7.84))
        assertEquals("7.8 cm", HandLengthInput.formatWithCm(7.8))
        assertEquals(7.9, HandLengthInput.roundToOneDecimal(7.86), 1e-9)
    }

    // --- 비례 계산과 방어 ---

    @Test
    fun estimateCm_isProportionalToPixelDistance() {
        // 손가락 7.8cm가 200px → 물체가 600px면 3배 = 23.4cm
        assertEquals(23.4, LinearScaleMeasure.estimateCm(7.8, 200.0, 600.0)!!, 1e-9)
        assertEquals(7.8, LinearScaleMeasure.estimateCm(7.8, 200.0, 200.0)!!, 1e-9)
        assertEquals(234.0, LinearScaleMeasure.estimateMm(7.8, 200.0, 600.0)!!, 1e-9)
        // 한 뼘 20.5cm, 150px → 300px
        assertEquals(41.0, LinearScaleMeasure.estimateCm(20.5, 150.0, 300.0)!!, 1e-9)
    }

    @Test
    fun estimateCm_rejectsZeroNegativeNaNAndTooShortPixels() {
        assertNull(LinearScaleMeasure.estimateCm(7.8, 0.0, 600.0))
        assertNull(LinearScaleMeasure.estimateCm(7.8, -200.0, 600.0))
        assertNull(LinearScaleMeasure.estimateCm(7.8, 200.0, 0.0))
        assertNull(LinearScaleMeasure.estimateCm(7.8, 200.0, -50.0))
        assertNull(LinearScaleMeasure.estimateCm(7.8, Double.NaN, 600.0))
        assertNull(LinearScaleMeasure.estimateCm(7.8, 200.0, Double.POSITIVE_INFINITY))
        // 손가락 기준이 24px 미만이면 잘못 찍은 것으로 봅니다.
        assertNull(LinearScaleMeasure.estimateCm(7.8, 23.9, 600.0))
        // 물체가 8px 미만이면 너무 짧습니다.
        assertNull(LinearScaleMeasure.estimateCm(7.8, 200.0, 7.9))
        assertTrue(LinearScaleMeasure.isReferencePxValid(24.0))
        assertTrue(LinearScaleMeasure.isObjectPxValid(8.0))
    }

    @Test
    fun estimateCm_rejectsInvalidHandLengthAndAbsurdResults() {
        assertNull(LinearScaleMeasure.estimateCm(null, 200.0, 600.0))
        assertNull(LinearScaleMeasure.estimateCm(2.0, 200.0, 600.0))
        assertNull(LinearScaleMeasure.estimateCm(31.0, 200.0, 600.0))
        // 7.8cm가 24px인데 물체가 600px이면 195cm → 범위 안. 30cm 기준 6000cm 초과는 거절.
        assertEquals(195.0, LinearScaleMeasure.estimateCm(7.8, 24.0, 600.0)!!, 1e-9)
        assertNull(LinearScaleMeasure.estimateCm(30.0, 24.0, 6000.0))
    }

    @Test
    fun formatApproxCm_usesOneDecimalAndDashForInvalid() {
        assertEquals("약 24.3 cm", LinearScaleMeasure.formatApproxCm(24.3))
        assertEquals("약 7.8 cm", LinearScaleMeasure.formatApproxCm(7.8))
        assertEquals("--", LinearScaleMeasure.formatApproxCm(null))
        assertEquals("--", LinearScaleMeasure.formatApproxCm(Double.NaN))
        assertEquals("--", LinearScaleMeasure.formatApproxCm(0.0))
        assertEquals("--", LinearScaleMeasure.formatApproxCm(-3.0))
        assertEquals("약 24.3 cm", LinearScaleMeasure.formatApproxCmFromMm(243.0))
        assertEquals("--", LinearScaleMeasure.formatApproxCmFromMm(null))
    }

    @Test
    fun formatApprox_followsLanguage() {
        assertEquals("약 24.3 cm", LinearScaleMeasure.formatApprox(24.3, AppLanguage.KOREAN))
        assertEquals("about 24.3 cm", LinearScaleMeasure.formatApprox(24.3, AppLanguage.ENGLISH))
        assertEquals("about 24.3 cm", LinearScaleMeasure.formatApproxFromMm(243.0, AppLanguage.ENGLISH))
        assertEquals("--", LinearScaleMeasure.formatApprox(-1.0, AppLanguage.KOREAN))
    }

    @Test
    fun splitApproxCell_alwaysUsesCmWithApproxPrefix() {
        val big = LinearScaleMeasure.splitApproxCell(243.0)
        assertEquals("약 24.3", big.number)
        assertEquals("cm", big.unit)
        assertTrue(big.hasValue)
        // 10cm 미만도 mm가 아니라 약 X.X cm로 표시합니다.
        val small = LinearScaleMeasure.splitApproxCell(84.0)
        assertEquals("약 8.4", small.number)
        assertEquals("cm", small.unit)
        val empty = LinearScaleMeasure.splitApproxCell(null)
        assertFalse(empty.hasValue)
        assertEquals("", empty.number)
        assertEquals("", empty.unit)
        assertFalse(LinearScaleMeasure.splitApproxCell(0.0).hasValue)
        assertFalse(LinearScaleMeasure.splitApproxCell(Double.NaN).hasValue)
    }

    @Test
    fun handReference_labelsFollowLanguage() {
        assertEquals("내 손 (검지)", HandReference.INDEX_FINGER.displayName(AppLanguage.KOREAN))
        assertEquals("내 손 (한 뼘)", HandReference.HAND_SPAN.displayName(AppLanguage.KOREAN))
        assertEquals("My hand (index finger)", HandReference.INDEX_FINGER.displayName(AppLanguage.ENGLISH))
        assertEquals("검지", HandReference.INDEX_FINGER.shortName(AppLanguage.KOREAN))
        assertEquals("한 뼘", HandReference.HAND_SPAN.shortName(AppLanguage.KOREAN))
        assertEquals("내 검지 기준 (추정)", HandReference.INDEX_FINGER.basisLabel(AppLanguage.KOREAN))
        assertEquals("내 한 뼘 기준 (추정)", HandReference.HAND_SPAN.basisLabel(AppLanguage.KOREAN))
        assertEquals("My index finger reference (estimate)", HandReference.INDEX_FINGER.basisLabel(AppLanguage.ENGLISH))
        assertEquals(HandReference.INDEX_FINGER, HandReference.fromKey("index_finger"))
        assertNull(HandReference.fromKey("card"))
    }

    @Test
    fun pixelDistance_matchesPythagorean() {
        assertEquals(50.0, LinearScaleMeasure.pixelDistance(Vec2(0.0, 0.0), Vec2(30.0, 40.0)), 1e-9)
        assertEquals(0.0, LinearScaleMeasure.pixelDistance(Vec2(5.0, 5.0), Vec2(5.0, 5.0)), 1e-9)
    }

    // ---------------------------------------------------------------- v0.5.1

    @Test
    fun splitApproxNumber_keepsDigitsOnly_forTheValueCell() {
        val big = LinearScaleMeasure.splitApproxNumber(243.0)
        assertEquals("24.3", big.number)
        assertEquals("cm", big.unit)
        assertTrue(big.hasValue)
        assertEquals("약", LinearScaleMeasure.splitApproxCell(243.0).number.take(1))
    }

    @Test
    fun splitApproxNumber_handlesThreeDigitCmAndRejectsInvalid() {
        val long = LinearScaleMeasure.splitApproxNumber(1234.0)
        assertEquals("123.4", long.number)
        assertEquals("cm", long.unit)
        // 10cm 미만도 cm로 통일합니다.
        assertEquals("8.4", LinearScaleMeasure.splitApproxNumber(84.0).number)
        assertFalse(LinearScaleMeasure.splitApproxNumber(null).hasValue)
        assertFalse(LinearScaleMeasure.splitApproxNumber(0.0).hasValue)
        assertFalse(LinearScaleMeasure.splitApproxNumber(Double.NaN).hasValue)
        assertFalse(LinearScaleMeasure.splitApproxNumber(LinearScaleMeasure.MAX_ESTIMATE_CM * 10.0 + 1.0).hasValue)
    }
}
