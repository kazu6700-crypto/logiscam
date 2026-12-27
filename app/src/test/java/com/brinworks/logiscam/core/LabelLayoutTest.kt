package com.brinworks.logiscam.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** core/LabelLayout.kt 단위 테스트(5케이스). */
class LabelLayoutTest {

    private val boundsW = 1000f
    private val boundsH = 1400f
    private val margin = 8f
    private val gap = 6f

    @Test
    fun singleLabel_sitsAboveItsAnchor() {
        val placed = LabelLayout.place(
            listOf(LabelRequest("47 mm", 500f, 400f, 120f, 40f)),
            boundsW, boundsH, margin, gap
        ).single()
        assertTrue(placed.top + placed.height <= 400f)
        assertTrue(placed.left <= 500f && placed.right >= 500f)
    }

    @Test
    fun closeLabels_doNotOverlapEachOther() {
        val requests = listOf(
            LabelRequest("47 mm", 500f, 600f, 120f, 40f),
            LabelRequest("59 mm", 510f, 610f, 120f, 40f),
            LabelRequest("74 mm", 520f, 620f, 120f, 40f)
        )
        val placed = LabelLayout.place(requests, boundsW, boundsH, margin, gap)
        for (i in placed.indices) {
            for (j in i + 1 until placed.size) {
                assertFalse("labels $i and $j overlap", placed[i].intersects(placed[j], 0f))
            }
        }
    }

    @Test
    fun everyLabelStaysInsideBounds() {
        val requests = listOf(
            LabelRequest("47 mm", 10f, 10f, 160f, 40f),
            LabelRequest("59 mm", 995f, 1395f, 160f, 40f),
            LabelRequest("74 mm", 500f, 1390f, 160f, 40f)
        )
        val placed = LabelLayout.place(requests, boundsW, boundsH, margin, gap)
        placed.forEach { p ->
            assertTrue(p.left >= margin)
            assertTrue(p.top >= margin)
            assertTrue(p.right <= boundsW - margin)
            assertTrue(p.bottom <= boundsH - margin)
        }
    }

    @Test
    fun horizontalPositionCentresOnAnchorAndClampsToMargin() {
        val placed = LabelLayout.place(
            listOf(
                LabelRequest("47 mm", 500f, 300f, 120f, 40f),
                LabelRequest("59 mm", 20f, 800f, 120f, 40f)
            ),
            boundsW, boundsH, margin, gap
        )
        assertTrue(kotlin.math.abs(placed[0].left - 440f) < 0.01f)
        assertTrue(kotlin.math.abs(placed[1].left - margin) < 0.01f)
    }

    @Test
    fun farApartLabelsKeepTheirDefaultAbovePosition() {
        val placed = LabelLayout.place(
            listOf(
                LabelRequest("47 mm", 300f, 400f, 120f, 40f),
                LabelRequest("59 mm", 700f, 900f, 120f, 40f)
            ),
            boundsW, boundsH, margin, gap
        )
        assertTrue(kotlin.math.abs(placed[0].top - (400f - 40f - gap)) < 0.01f)
        assertTrue(kotlin.math.abs(placed[1].top - (900f - 40f - gap)) < 0.01f)
    }
}
