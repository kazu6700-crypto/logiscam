package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReferenceSpecTest {

    @Test
    fun targetSize_swapsWidthAndHeightByLongEdgeDirection() {
        val landscape = targetSize(ReferenceType.SHIPPING_LABEL, true)
        assertEquals(150.0, landscape.widthMm, 0.0)
        assertEquals(100.0, landscape.heightMm, 0.0)

        val portrait = targetSize(ReferenceType.SHIPPING_LABEL, false)
        assertEquals(100.0, portrait.widthMm, 0.0)
        assertEquals(150.0, portrait.heightMm, 0.0)
    }

    @Test
    fun sizeText_matchesBriefSpecifications() {
        assertEquals("100 × 150 mm", ReferenceType.SHIPPING_LABEL.sizeText)
        assertEquals("210 × 297 mm", ReferenceType.A4.sizeText)
        assertEquals("85.6 × 53.98 mm", ReferenceType.CARD.sizeText)
    }

    @Test
    fun displayName_followsLanguage() {
        assertEquals("운송장", ReferenceType.SHIPPING_LABEL.displayName(AppLanguage.KOREAN))
        assertEquals("Waybill", ReferenceType.SHIPPING_LABEL.displayName(AppLanguage.ENGLISH))
        assertEquals("A4 sheet", ReferenceType.A4.displayName(AppLanguage.ENGLISH))
        assertEquals("Card", ReferenceType.CARD.displayName(AppLanguage.ENGLISH))
        assertEquals("신용카드", ReferenceType.CARD.displayName(AppLanguage.KOREAN))
    }

    @Test
    fun aspect_isLongDividedByShort() {
        assertEquals(1.5, ReferenceType.SHIPPING_LABEL.aspect, 1e-9)
        assertEquals(297.0 / 210.0, ReferenceType.A4.aspect, 1e-9)
        assertEquals(85.6 / 53.98, ReferenceType.CARD.aspect, 1e-9)
    }

    @Test
    fun formatDistance_usesMillimetresBelowTenCentimetres() {
        assertEquals("--", formatDistance(null))
        assertEquals("--", formatDistance(Double.NaN))
        assertEquals("84 mm", formatDistance(84.3))
        assertEquals("42.1 cm", formatDistance(421.0))
        assertEquals("28.0 cm", formatDistance(280.0))
    }

    @Test
    fun formatSummary_buildsSingleLineWhenAllThreeExist() {
        assertEquals(
            "가로 42.1 cm · 세로 31.4 cm · 높이 28.0 cm",
            formatSummary(421.0, 314.0, 280.0)
        )
        assertNull(formatSummary(421.0, null, 280.0))
        assertEquals("가로 86 mm · 세로 42.1 cm · 높이 28.0 cm", formatSummary(86.0, 421.0, 280.0))
    }
}
