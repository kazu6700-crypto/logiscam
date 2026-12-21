package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {

    @Test
    fun orderQuad_returnsClockwiseFromTopLeft_forScrambledCorners() {
        val tl = Vec2(20.0, 30.0)
        val tr = Vec2(220.0, 40.0)
        val br = Vec2(230.0, 180.0)
        val bl = Vec2(10.0, 170.0)
        val ordered = orderQuad(listOf(br, tl, bl, tr))
        assertNotNull(ordered)
        assertEquals(listOf(tl, tr, br, bl), ordered)
    }

    @Test
    fun polygonArea_computesRectangleArea() {
        val rect = listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0), Vec2(10.0, 5.0), Vec2(0.0, 5.0))
        assertEquals(50.0, polygonArea(rect), 1e-9)
    }

    @Test
    fun orderQuad_rejectsCollinearPoints() {
        val points = listOf(Vec2(0.0, 0.0), Vec2(5.0, 0.0), Vec2(10.0, 0.0), Vec2(15.0, 0.0))
        assertEquals(null, orderQuad(points))
    }

    @Test
    fun isConvexQuad_detectsConcaveQuad() {
        val concave = listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0), Vec2(3.0, 3.0), Vec2(0.0, 10.0))
        assertFalse(isConvexQuad(concave))
        val convex = listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0), Vec2(10.0, 10.0), Vec2(0.0, 10.0))
        assertTrue(isConvexQuad(convex))
    }

    @Test
    fun edgeAverages_followQuadOrientation() {
        val wide = listOf(Vec2(0.0, 0.0), Vec2(40.0, 0.0), Vec2(40.0, 10.0), Vec2(0.0, 10.0))
        assertEquals(40.0, horizontalEdgeAverage(wide), 1e-9)
        assertEquals(10.0, verticalEdgeAverage(wide), 1e-9)
        assertTrue(inferLongHorizontal(wide))
    }
}
