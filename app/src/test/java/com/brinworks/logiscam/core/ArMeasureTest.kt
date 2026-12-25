package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** core/ArMeasure.kt 단위 테스트(13케이스). */
class ArMeasureTest {

    /** 평행이동(0.5, -0.25, 0)과 원근 나눗셈을 흉내 낸 view-projection 행렬입니다(열 우선). */
    private fun translationMatrix(tx: Float = 0.5f, ty: Float = -0.25f): FloatArray =
        floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            tx, ty, 0f, 1f
        )

    @Test
    fun distanceMeters_matchesThreeFourFiveTriangle() {
        val a = Vec3(0f, 0f, 0f)
        val b = Vec3(0.3f, 0.4f, 0f)
        assertEquals(0.5f, ArMeasure.distanceMeters(a, b), 1e-6f)
        assertEquals(0f, ArMeasure.distanceMeters(a, a), 1e-9f)
    }

    @Test
    fun distanceMm_convertsMetersToMillimeters() {
        assertEquals(500.0, ArMeasure.distanceMm(Vec3(0f, 0f, 0f), Vec3(0.3f, 0.4f, 0f)), 1e-3)
        val diagonal = ArMeasure.distanceMm(Vec3(0f, 0f, 0f), Vec3(1f, 2f, 2f))
        assertEquals(3000.0, diagonal, 1e-2)
    }

    @Test
    fun isValidSegment_acceptsRangeAndRejectsTooCloseOrTooFar() {
        assertFalse(ArMeasure.isValidSegment(0.0))
        assertFalse(ArMeasure.isValidSegment(4.99))
        assertTrue(ArMeasure.isValidSegment(5.0))
        assertTrue(ArMeasure.isValidSegment(1_234.5))
        assertTrue(ArMeasure.isValidSegment(10_000.0))
        assertFalse(ArMeasure.isValidSegment(10_000.01))
        assertFalse(ArMeasure.isValidSegment(Double.NaN))
    }

    @Test
    fun formatLength_usesMillimetersBelowTenCentimetersAndCentimetersAbove() {
        assertEquals("--", ArMeasure.formatLength(null))
        assertEquals("--", ArMeasure.formatLength(-1.0))
        assertEquals("8 mm", ArMeasure.formatLength(8.0))
        assertEquals("99 mm", ArMeasure.formatLength(99.4))
        assertEquals("10.0 cm", ArMeasure.formatLength(100.0))
        assertEquals("42.1 cm", ArMeasure.formatLength(421.3))
    }

    @Test
    fun formatTotalLength_switchesToMetersAtOneMeter() {
        assertEquals("99.9 cm", ArMeasure.formatTotalLength(999.0))
        assertEquals("1.00 m", ArMeasure.formatTotalLength(1000.0))
        assertEquals("1.23 m", ArMeasure.formatTotalLength(1234.5))
        assertEquals("--", ArMeasure.formatTotalLength(null))
        assertEquals("--", ArMeasure.formatTotalLength(Double.NaN))
    }

    @Test
    fun totalMm_sumsOnlyFiniteNonNegativeSegments() {
        assertEquals(500.0, ArMeasure.totalMm(listOf(200.0, 300.0)), 1e-9)
        assertEquals(300.0, ArMeasure.totalMm(listOf(-5.0, 300.0, Double.NaN, Double.POSITIVE_INFINITY)), 1e-9)
        assertEquals(0.0, ArMeasure.totalMm(emptyList()), 1e-9)
    }

    @Test
    fun midpoint_isTheAverageOfBothEnds() {
        assertEquals(Vec3(1f, 2f, 3f), ArMeasure.midpoint(Vec3(0f, 0f, 0f), Vec3(2f, 4f, 6f)))
        assertEquals(Vec3(-1f, -2f, -3f), ArMeasure.midpoint(Vec3(-3f, -4f, -6f), Vec3(1f, 0f, 0f)))
    }

    @Test
    fun project_mapsWorldPointToScreenPixels() {
        val p = ArProjection.project(translationMatrix(), Vec3(0f, 0f, 0f), 1080, 1920)
        assertNotNull(p)
        // ndc = (0.5, -0.25) → x = (1.5/2)*1080 = 810, y = (1.25/2)*1920 = 1200
        assertEquals(810f, p!!.x, 1e-3f)
        assertEquals(1200f, p.y, 1e-3f)
        assertTrue(p.visible)
    }

    @Test
    fun project_returnsNullBehindCameraAndForBadInput() {
        val behind = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, -1f,
            0f, 0f, 0f, 0f
        )
        // clipW = -z → z = 1이면 -1 (카메라 뒤)
        assertNull(ArProjection.project(behind, Vec3(0f, 0f, 1f), 1080, 1920))
        assertNull(ArProjection.project(floatArrayOf(1f), Vec3(0f, 0f, 0f), 1080, 1920))
        assertNull(ArProjection.project(translationMatrix(), Vec3(0f, 0f, 0f), 0, 1920))
    }

    @Test
    fun project_marksPointsOutsideTheViewportInvisible() {
        val p = ArProjection.project(translationMatrix(tx = 3f, ty = 0f), Vec3(0f, 0f, 0f), 1080, 1920)
        assertNotNull(p)
        assertFalse(p!!.visible)
        assertEquals(2160f, p.x, 1e-3f)
    }

    @Test
    fun project_usesTheSameNdcForAnyCanvasSize() {
        val matrix = translationMatrix()
        val world = Vec3(0.2f, 0.4f, 1.5f)
        val screen = ArProjection.project(matrix, world, 1080, 1920)!!
        val snapshot = ArProjection.project(matrix, world, 540, 960)!!
        assertEquals(screen.x / 2f, snapshot.x, 1e-3f)
        assertEquals(screen.y / 2f, snapshot.y, 1e-3f)
    }

    @Test
    fun toNdc_isConsistentWithProject() {
        val matrix = translationMatrix()
        val ndc = ArProjection.toNdc(matrix, Vec3(0f, 0f, 0f))!!
        assertEquals(0.5f, ndc.x, 1e-6f)
        assertEquals(-0.25f, ndc.y, 1e-6f)
        assertNull(ArProjection.toNdc(floatArrayOf(0f), Vec3(0f, 0f, 0f)))
        val behind = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, -1f,
            0f, 0f, 0f, 0f
        )
        assertNull(ArProjection.toNdc(behind, Vec3(0f, 0f, 2f)))
    }

    @Test
    fun formatLength_handlesNanAndInfinity() {
        assertEquals("--", ArMeasure.formatLength(Double.NaN))
        assertEquals("--", ArMeasure.formatLength(Double.POSITIVE_INFINITY))
    }
}
