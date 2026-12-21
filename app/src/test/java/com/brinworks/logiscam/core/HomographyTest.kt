package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomographyTest {

    private fun applyKnown(h: DoubleArray, p: Vec2): Vec2 {
        val den = h[6] * p.x + h[7] * p.y + h[8]
        return Vec2(
            (h[0] * p.x + h[1] * p.y + h[2]) / den,
            (h[3] * p.x + h[4] * p.y + h[5]) / den
        )
    }

    @Test
    fun fromPoints_recoversInverseOfPerspectiveTransform() {
        // 기준 평면(mm) → 사진(px)으로 가는 알려진 사영 변환
        val known = doubleArrayOf(
            2.0, 0.3, 100.0,
            0.1, 1.8, 80.0,
            0.0005, 0.0002, 1.0
        )
        val target = listOf(
            Vec2(0.0, 0.0), Vec2(150.0, 0.0), Vec2(150.0, 100.0), Vec2(0.0, 100.0)
        )
        val image = target.map { applyKnown(known, it) }

        val inverse = Homography.fromPoints(image, target)
        assertNotNull(inverse)

        val samples = listOf(
            Vec2(0.0, 0.0), Vec2(150.0, 0.0), Vec2(150.0, 100.0), Vec2(0.0, 100.0),
            Vec2(37.5, 22.0), Vec2(121.0, 85.0), Vec2(75.0, 50.0)
        )
        for (point in samples) {
            val mapped = inverse!!.map(applyKnown(known, point))
            assertNotNull(mapped)
            assertEquals(point.x, mapped!!.x, 1e-6)
            assertEquals(point.y, mapped.y, 1e-6)
        }
    }

    @Test
    fun fromPoints_returnsNullForCollinearSource() {
        val src = listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0), Vec2(20.0, 0.0), Vec2(30.0, 0.0))
        val dst = listOf(Vec2(0.0, 0.0), Vec2(100.0, 0.0), Vec2(100.0, 100.0), Vec2(0.0, 100.0))
        assertNull(Homography.fromPoints(src, dst))
    }

    @Test
    fun calibratePlane_axisAlignedShippingLabel_measuresWidthAndHeight() {
        // 사진에서는 가로 150px, 세로 400px인 사각형: 긴 변이 세로로 보입니다.
        val quad = listOf(
            Vec2(100.0, 100.0), Vec2(250.0, 100.0), Vec2(250.0, 500.0), Vec2(100.0, 500.0)
        )
        assertFalse(inferLongHorizontal(quad))
        val calibration = calibratePlane(ReferenceType.SHIPPING_LABEL, quad, inferLongHorizontal(quad))
        assertNotNull(calibration)
        assertEquals(100.0, calibration!!.target.widthMm, 1e-9)
        assertEquals(150.0, calibration.target.heightMm, 1e-9)

        // 가로 150px = 100mm, 세로 400px = 150mm 비율
        assertEquals(100.0, calibration.distanceMm(Vec2(100.0, 500.0), Vec2(250.0, 500.0))!!, 1e-5)
        assertEquals(150.0, calibration.distanceMm(Vec2(250.0, 100.0), Vec2(250.0, 500.0))!!, 1e-5)
        assertEquals(50.0, calibration.distanceMm(Vec2(175.0, 500.0), Vec2(250.0, 500.0))!!, 1e-5)
        assertEquals(75.0, calibration.distanceMm(Vec2(100.0, 300.0), Vec2(100.0, 500.0))!!, 1e-5)
    }

    @Test
    fun calibratePlane_acceptsScrambledCornerOrder() {
        val tl = Vec2(100.0, 100.0)
        val tr = Vec2(500.0, 100.0)
        val br = Vec2(500.0, 250.0)
        val bl = Vec2(100.0, 250.0)
        val calibration = calibratePlane(
            ReferenceType.SHIPPING_LABEL,
            listOf(br, tl, bl, tr),
            longHorizontal = true
        )
        assertNotNull(calibration)
        assertEquals(150.0, calibration!!.target.widthMm, 1e-9)
        assertEquals(100.0, calibration.target.heightMm, 1e-9)
        // 가로 400px = 150mm, 세로 150px = 100mm
        assertEquals(150.0, calibration.distanceMm(tl, tr)!!, 1e-5)
        assertEquals(100.0, calibration.distanceMm(tl, bl)!!, 1e-5)
    }

    @Test
    fun calibratePlane_a4AndCardUseTheirOwnSizes() {
        val quad = listOf(
            Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)
        )
        val a4 = calibratePlane(ReferenceType.A4, quad, longHorizontal = true)
        assertNotNull(a4)
        assertEquals(297.0, a4!!.target.widthMm, 1e-9)
        assertEquals(210.0, a4.target.heightMm, 1e-9)

        val card = calibratePlane(ReferenceType.CARD, quad, longHorizontal = true)
        assertNotNull(card)
        assertEquals(85.6, card!!.target.widthMm, 1e-9)
        assertEquals(53.98, card.target.heightMm, 1e-9)
        assertTrue(card.distanceMm(Vec2(0.0, 0.0), Vec2(400.0, 0.0))!! > 80.0)
    }

    private fun assertFalse(value: Boolean) {
        org.junit.Assert.assertFalse(value)
    }
}
