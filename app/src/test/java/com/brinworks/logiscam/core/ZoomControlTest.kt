package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.2 카메라 줌(광각·기본·망원) 배율 필터링 테스트. */
class ZoomControlTest {

    @Test
    fun supportedRatios_onlyShowsPresetsInsideDeviceRange() {
        // 일반 후면 카메라(1x~8x): 초광각 0.6x 는 숨기고 1x·2x·3x 만.
        assertEquals(listOf(1f, 2f, 3f), ZoomControl.supportedRatios(1f, 8f))
        // 초광각을 지원하는 기기(0.5x~4x): 0.6x·1x·2x·3x 모두.
        assertEquals(listOf(0.6f, 1f, 2f, 3f), ZoomControl.supportedRatios(0.5f, 4f))
        // 망원이 약한 기기(1x~1.5x): 1x 만.
        assertEquals(listOf(1f), ZoomControl.supportedRatios(1f, 1.5f))
        // 0.6x~1.2x: 0.6x·1x 만.
        assertEquals(listOf(0.6f, 1f), ZoomControl.supportedRatios(0.6f, 1.2f))
        // 1.5x~3x: 2x·3x 만 (1x 는 범위 밖이라 숨김).
        assertEquals(listOf(2f, 3f), ZoomControl.supportedRatios(1.5f, 3f))
        // 후보 배율이 하나도 없으면 빈 목록.
        assertEquals(emptyList<Float>(), ZoomControl.supportedRatios(1.2f, 1.9f))
    }

    @Test
    fun supportedRatios_rejectsInvalidRanges() {
        assertEquals(emptyList<Float>(), ZoomControl.supportedRatios(2f, 1f))
        assertEquals(emptyList<Float>(), ZoomControl.supportedRatios(0f, 3f))
        assertEquals(emptyList<Float>(), ZoomControl.supportedRatios(Float.NaN, 3f))
        assertFalse(ZoomControl.isValidRange(-1f, 2f))
        assertTrue(ZoomControl.isValidRange(0.6f, 6f))
    }

    @Test
    fun clamp_keepsRatioInsideDeviceRange() {
        assertEquals(1f, ZoomControl.clamp(1f, 1f, 5f), 0f)
        assertEquals(5f, ZoomControl.clamp(9f, 1f, 5f), 0f)
        assertEquals(0.6f, ZoomControl.clamp(0.3f, 0.6f, 4f), 0f)
        assertEquals(2.5f, ZoomControl.clamp(2.5f, 1f, 4f), 0f)
        // 범위가 잘못되면 기본 1x.
        assertEquals(1f, ZoomControl.clamp(2f, 5f, 1f), 0f)
        assertEquals(1f, ZoomControl.clamp(Float.NaN, 1f, 4f), 0f)
    }

    @Test
    fun format_writesWholePresetsWithoutDecimal() {
        assertEquals("0.6x", ZoomControl.format(0.6f))
        assertEquals("1x", ZoomControl.format(1f))
        assertEquals("2x", ZoomControl.format(2f))
        assertEquals("3x", ZoomControl.format(3f))
        assertEquals("1.4x", ZoomControl.format(1.44f))
        assertEquals("2.7x", ZoomControl.format(2.73f))
        assertEquals("--", ZoomControl.format(0f))
        assertEquals("--", ZoomControl.format(Float.NaN))
    }

    @Test
    fun matchingPreset_findsSelectedButtonOrNullForPinch() {
        val supported = listOf(0.6f, 1f, 2f, 3f)
        assertEquals(1f, ZoomControl.matchingPreset(1.02f, supported))
        assertEquals(2f, ZoomControl.matchingPreset(1.98f, supported))
        assertNull(ZoomControl.matchingPreset(1.4f, supported))
        assertNull(ZoomControl.matchingPreset(1f, listOf(2f, 3f)))
    }
}
