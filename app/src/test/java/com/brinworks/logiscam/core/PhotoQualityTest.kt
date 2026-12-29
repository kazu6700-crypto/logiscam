package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.3 사진 화질 3단계(고화질·표준·절약) 테스트. */
class PhotoQualityTest {

    @Test
    fun threeLevels_haveExpectedLabelsQualityAndCaps() {
        assertEquals(3, PhotoQuality.entries.size)
        assertEquals(listOf("고화질", "표준", "절약"), PhotoQuality.entries.map { it.label(AppLanguage.KOREAN) })
        assertEquals(listOf("High", "Standard", "Saver"), PhotoQuality.entries.map { it.label(AppLanguage.ENGLISH) })

        // 고화질: 해상도 상한 없음(원본) · JPEG 95
        assertNull(PhotoQuality.HIGH.maxLongSidePx)
        assertEquals(95, PhotoQuality.HIGH.jpegQuality)
        // 표준(기본): 장축 최대 2560px · JPEG 85
        assertSame(PhotoQuality.STANDARD, PhotoQuality.DEFAULT)
        assertEquals(2560, PhotoQuality.STANDARD.maxLongSidePx)
        assertEquals(85, PhotoQuality.STANDARD.jpegQuality)
        // 절약: 장축 최대 1920px · JPEG 72
        assertEquals(1920, PhotoQuality.ECONOMY.maxLongSidePx)
        assertEquals(72, PhotoQuality.ECONOMY.jpegQuality)
        assertTrue(PhotoQuality.HIGH.jpegQuality > PhotoQuality.STANDARD.jpegQuality)
        assertTrue(PhotoQuality.STANDARD.jpegQuality > PhotoQuality.ECONOMY.jpegQuality)
    }

    @Test
    fun fromName_restoresSavedValueOrFallsBackToStandard() {
        assertEquals(PhotoQuality.HIGH, PhotoQuality.fromName("HIGH"))
        assertEquals(PhotoQuality.STANDARD, PhotoQuality.fromName("STANDARD"))
        assertEquals(PhotoQuality.ECONOMY, PhotoQuality.fromName("ECONOMY"))
        assertEquals(PhotoQuality.STANDARD, PhotoQuality.fromName(null))
        assertEquals(PhotoQuality.STANDARD, PhotoQuality.fromName(""))
        assertEquals(PhotoQuality.STANDARD, PhotoQuality.fromName("ULTRA"))
        assertEquals("photo_quality", PhotoQuality.PREFS_KEY)
    }

    @Test
    fun next_cyclesHighStandardEconomy() {
        assertEquals(PhotoQuality.STANDARD, PhotoQuality.next(PhotoQuality.HIGH))
        assertEquals(PhotoQuality.ECONOMY, PhotoQuality.next(PhotoQuality.STANDARD))
        assertEquals(PhotoQuality.HIGH, PhotoQuality.next(PhotoQuality.ECONOMY))
    }

    @Test
    fun scaledSize_appliesLongSideCapKeepingAspect() {
        // 고화질은 언제나 원본 크기 그대로
        assertEquals(PhotoSize(4000, 3000), PhotoQuality.HIGH.scaledSize(4000, 3000))
        assertEquals(PhotoSize(3000, 4000), PhotoQuality.HIGH.scaledSize(3000, 4000))

        // 표준: 장축 2560px 상한 — 4000×3000 → 2560×1920, 3000×4000 → 1920×2560
        assertEquals(PhotoSize(2560, 1920), PhotoQuality.STANDARD.scaledSize(4000, 3000))
        assertEquals(PhotoSize(1920, 2560), PhotoQuality.STANDARD.scaledSize(3000, 4000))
        // 이미 상한 이하이면 그대로
        assertEquals(PhotoSize(1920, 2560), PhotoQuality.STANDARD.scaledSize(1920, 2560))
        assertEquals(PhotoSize(1368, 1824), PhotoQuality.STANDARD.scaledSize(1368, 1824))

        // 절약: 장축 1920px 상한 — 4000×3000 → 1920×1440, 3000×4000 → 1440×1920
        assertEquals(PhotoSize(1920, 1440), PhotoQuality.ECONOMY.scaledSize(4000, 3000))
        assertEquals(PhotoSize(1440, 1920), PhotoQuality.ECONOMY.scaledSize(3000, 4000))
        // 이미 작으면 그대로
        assertEquals(PhotoSize(1368, 1824), PhotoQuality.ECONOMY.scaledSize(1368, 1824))
        // 비율 유지 확인 (세로 사진 3024×4032 → 1440×1920)
        val scaled = PhotoQuality.ECONOMY.scaledSize(3024, 4032)
        assertEquals(1920, scaled.longSide)
        assertEquals(0.75, scaled.width.toDouble() / scaled.height, 0.005)
    }

    @Test
    fun captureTargets_are4to3AndOrderedByQuality() {
        for (q in PhotoQuality.entries) {
            assertEquals("capture target must be 4:3", 4f / 3f, q.captureTargetWidth.toFloat() / q.captureTargetHeight, 0.001f)
        }
        assertTrue(PhotoQuality.HIGH.captureTargetWidth > PhotoQuality.STANDARD.captureTargetWidth)
        assertTrue(PhotoQuality.STANDARD.captureTargetWidth > PhotoQuality.ECONOMY.captureTargetWidth)
    }
}
