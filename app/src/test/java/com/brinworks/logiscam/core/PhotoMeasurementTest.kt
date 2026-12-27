package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** core/PhotoMeasurement.kt 단위 테스트(8케이스). */
class PhotoMeasurementTest {

    private val measurement = PhotoMeasurement(
        widthMm = 47.0,
        depthMm = 59.0,
        heightMm = 74.0,
        reference = ReferenceType.SHIPPING_LABEL,
        longHorizontal = true
    )

    @Test
    fun hasAnyValue_andSummaryText_followFilledValues() {
        assertTrue(measurement.hasAnyValue)
        assertEquals("가로 47 mm · 세로 59 mm · 높이 74 mm", measurement.summaryText(AppLanguage.KOREAN))
        assertEquals("W 47 mm · D 59 mm · H 74 mm", measurement.summaryText(AppLanguage.ENGLISH))
        assertFalse(PhotoMeasurement().hasAnyValue)
        assertNull(PhotoMeasurement().summaryText(AppLanguage.KOREAN))
        assertNull(PhotoMeasurement(widthMm = Double.NaN, depthMm = -1.0).summaryText(AppLanguage.KOREAN))
    }

    @Test
    fun summaryText_omitsMissingSidesAndUsesCmAboveTenCentimetres() {
        val partial = PhotoMeasurement(widthMm = 421.0, depthMm = null, heightMm = 86.0)
        assertEquals("가로 42.1 cm · 높이 86 mm", partial.summaryText(AppLanguage.KOREAN))
        assertEquals("W 42.1 cm · H 86 mm", partial.summaryText(AppLanguage.ENGLISH))
    }

    @Test
    fun referenceAndToleranceText_followLanguage() {
        assertEquals("운송장 100 × 150 mm", measurement.referenceText(AppLanguage.KOREAN))
        assertEquals("Waybill 100 × 150 mm", measurement.referenceText(AppLanguage.ENGLISH))
        assertEquals("±1~2cm", measurement.toleranceText(AppLanguage.KOREAN))
        assertEquals("±1–2 cm", measurement.toleranceText(AppLanguage.ENGLISH))
        assertEquals(
            "기준물 1개로 추정한 값입니다. 오차 ±1~2cm 정도입니다. 세 변은 모두 기준물과 같은 평면에 있을 때 정확합니다.",
            measurement.noticeText(AppLanguage.KOREAN)
        )
    }

    @Test
    fun captionLines_writeMeasureAndReferenceLines() {
        assertEquals(
            listOf(
                "측정 가로 47 mm · 세로 59 mm · 높이 74 mm",
                "측정 기준물 운송장 100 × 150 mm · 오차 ±1~2cm"
            ),
            measurement.captionLines(AppLanguage.KOREAN)
        )
        assertEquals(
            listOf(
                "Measure W 47 mm · D 59 mm · H 74 mm",
                "Reference Waybill 100 × 150 mm · tolerance ±1–2 cm"
            ),
            measurement.captionLines(AppLanguage.ENGLISH)
        )
        assertTrue(PhotoMeasurement().captionLines(AppLanguage.KOREAN).isEmpty())
    }

    @Test
    fun sheetLine_includesSummaryReferenceAndTolerance() {
        assertEquals(
            "가로 47 mm · 세로 59 mm · 높이 74 mm · 기준물 운송장 100 × 150 mm · 오차 ±1~2cm",
            measurement.sheetLine(AppLanguage.KOREAN)
        )
        assertEquals(
            "W 47 mm · D 59 mm · H 74 mm · Reference Waybill 100 × 150 mm · Tolerance ±1–2 cm",
            measurement.sheetLine(AppLanguage.ENGLISH)
        )
        assertNull(PhotoMeasurement().sheetLine(AppLanguage.KOREAN))
    }

    @Test
    fun csvCells_writeWholeMillimetresOrBlank() {
        assertEquals(
            listOf("47", "59", "74", "운송장 100 × 150 mm", "±1~2cm"),
            measurement.csvCells(AppLanguage.KOREAN)
        )
        assertEquals(
            listOf("47", "", "74", "Waybill 100 × 150 mm", "±1–2 cm"),
            PhotoMeasurement(widthMm = 47.4, heightMm = 74.2).csvCells(AppLanguage.ENGLISH)
        )
        assertEquals(listOf("", "", "", "운송장 100 × 150 mm", "±1~2cm"), PhotoMeasurement().csvCells(AppLanguage.KOREAN))
    }

    @Test
    fun measureTitle_followsLanguageAndKindIdIsStable() {
        assertEquals("사진 측정", PhotoMeasurement.measureTitle(AppLanguage.KOREAN))
        assertEquals("Photo measure", PhotoMeasurement.measureTitle(AppLanguage.ENGLISH))
        assertEquals("photo_measure", PhotoMeasurement.KIND_ID)
    }

    @Test
    fun toleranceRangeCanDifferFromDefault() {
        val custom = PhotoMeasurement(widthMm = 10.0, toleranceMinMm = 5.0, toleranceMaxMm = 15.0)
        assertEquals("±0.5~1.5cm", custom.toleranceText(AppLanguage.KOREAN))
        assertEquals("±0.5–1.5 cm", custom.toleranceText(AppLanguage.ENGLISH))
    }
}
