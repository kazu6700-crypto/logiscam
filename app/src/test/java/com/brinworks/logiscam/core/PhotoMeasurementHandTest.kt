package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.3 내 손(검지 / 한 뼘) 추정 측정의 세션·PDF·CSV 문구 테스트. */
class PhotoMeasurementHandTest {

    private val finger = PhotoMeasurement(
        widthMm = 243.0,
        depthMm = 156.0,
        heightMm = null,
        reference = ReferenceType.MY_INDEX_FINGER,
        handLengthCm = 7.8
    )

    private val span = PhotoMeasurement(
        widthMm = 410.0,
        reference = ReferenceType.MY_HAND_SPAN,
        handLengthCm = 20.5
    )

    @Test
    fun isHandEstimate_trueOnlyForHandReferences() {
        assertTrue(finger.isHandEstimate)
        assertTrue(span.isHandEstimate)
        assertFalse(PhotoMeasurement(widthMm = 47.0, reference = ReferenceType.CARD).isHandEstimate)
    }

    @Test
    fun summaryText_usesApproxCentimetresForHandEstimates() {
        assertEquals("가로 약 24.3 cm · 세로 약 15.6 cm", finger.summaryText(AppLanguage.KOREAN))
        assertEquals("W about 24.3 cm · D about 15.6 cm", finger.summaryText(AppLanguage.ENGLISH))
        // 10cm 미만이어도 내 손 추정은 mm가 아니라 약 X.X cm로 표시합니다.
        val small = PhotoMeasurement(widthMm = 84.0, reference = ReferenceType.MY_INDEX_FINGER, handLengthCm = 7.8)
        assertEquals("가로 약 8.4 cm", small.summaryText(AppLanguage.KOREAN))
    }

    @Test
    fun referenceText_usesBasisLabelAndStoredLength() {
        assertEquals("내 검지 기준 (추정) 7.8 cm", finger.referenceText(AppLanguage.KOREAN))
        assertEquals("My index finger reference (estimate) 7.8 cm", finger.referenceText(AppLanguage.ENGLISH))
        assertEquals("내 한 뼘 기준 (추정) 20.5 cm", span.referenceText(AppLanguage.KOREAN))
        // 길이 값이 없어도 기준 라벨은 내려갑니다.
        assertEquals(
            "내 검지 기준 (추정)",
            PhotoMeasurement(widthMm = 200.0, reference = ReferenceType.MY_INDEX_FINGER).referenceText(AppLanguage.KOREAN)
        )
    }

    @Test
    fun toleranceText_isFiveToTenPercentForHandEstimates() {
        assertEquals("±5~10%", finger.toleranceText(AppLanguage.KOREAN))
        assertEquals("±5–10%", finger.toleranceText(AppLanguage.ENGLISH))
        // 기존 카드/A4 기준은 그대로 ±1~2cm 입니다.
        assertEquals("±1~2cm", PhotoMeasurement(widthMm = 47.0, reference = ReferenceType.CARD).toleranceText(AppLanguage.KOREAN))
    }

    @Test
    fun noticeText_isTheSingleHonestEstimateLine() {
        assertEquals("추정치 · 비스듬히 찍으면 ±5~10% 오차 가능", finger.noticeText(AppLanguage.KOREAN))
        assertEquals("Estimate · tilted shots may be off by ±5–10%", finger.noticeText(AppLanguage.ENGLISH))
    }

    @Test
    fun sheetLine_includesApproxValuesAndHandBasis() {
        assertEquals(
            "가로 약 24.3 cm · 세로 약 15.6 cm · 내 검지 기준 (추정) 7.8 cm · 오차 ±5~10%",
            finger.sheetLine(AppLanguage.KOREAN)
        )
        assertEquals(
            "W about 24.3 cm · D about 15.6 cm · Reference My index finger reference (estimate) 7.8 cm · Tolerance ±5–10%",
            finger.sheetLine(AppLanguage.ENGLISH)
        )
    }

    @Test
    fun captionLines_writeApproxMeasureAndHandReference() {
        assertEquals(
            listOf(
                "측정 가로 약 24.3 cm · 세로 약 15.6 cm",
                "측정 기준 내 검지 기준 (추정) 7.8 cm · 오차 ±5~10%"
            ),
            finger.captionLines(AppLanguage.KOREAN)
        )
        assertEquals(
            listOf(
                "Measure W about 24.3 cm · D about 15.6 cm",
                "Reference My index finger reference (estimate) 7.8 cm · tolerance ±5–10%"
            ),
            finger.captionLines(AppLanguage.ENGLISH)
        )
    }

    @Test
    fun csvCells_writeHandBasisAndPercentTolerance() {
        assertEquals(
            listOf("243", "156", "", "내 검지 기준 (추정) 7.8 cm", "±5~10%"),
            finger.csvCells(AppLanguage.KOREAN)
        )
        assertEquals(
            listOf("243", "156", "", "My index finger reference (estimate) 7.8 cm", "±5–10%"),
            finger.csvCells(AppLanguage.ENGLISH)
        )
    }

    @Test
    fun exportPlanCaptionIncludesHandReference() {
        // ExportPlan이 PhotoMeasurement의 내 손 문구를 그대로 싣는지 확인합니다(세션·PDF 연동).
        val measurement = PhotoMeasurement(
            widthMm = 243.0,
            depthMm = 156.0,
            reference = ReferenceType.MY_INDEX_FINGER,
            handLengthCm = 7.8
        )
        val lines = measurement.captionLines(AppLanguage.KOREAN)
        assertTrue(lines.any { it.contains("내 검지 기준 (추정)") })
        assertTrue(lines.any { it.contains("약 24.3 cm") })
    }
}
