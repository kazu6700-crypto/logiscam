package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v0.10.0 사물 박스 경계 보정(BoxEdgeRefiner) — 순수 Kotlin(JVM) 단위 테스트입니다.
 * 합성 밝기 이미지(밝은 바탕 + 어두운 사각형)로 "박스 변이 실제 경계로 다가가는지"를 확인합니다.
 */
class BoxEdgeRefinerTest {

    private val width = 200
    private val height = 200

    /** 밝은 바탕(220) 위에 어두운 사각형(60)이 [left, right) × [top, bottom) 에 놓인 합성 이미지입니다. */
    private fun syntheticLuma(left: Int, top: Int, right: Int, bottom: Int): IntArray {
        val luma = IntArray(width * height) { 220 }
        for (y in top until bottom) {
            for (x in left until right) {
                luma[y * width + x] = 60
            }
        }
        return luma
    }

    @Test
    fun refine_snapsOffsetBoxTowardTrueBrightnessEdges() {
        // 실제 사물 경계: x 60..139, y 50..129 (80×80)
        val luma = syntheticLuma(60, 50, 140, 130)
        // 감지 모델이 4~6px 바깥으로 잡은 박스
        val detected = AiBox(56.0, 53.0, 144.0, 127.0, label = "tumbler", score = 0.82)
        val refined = BoxEdgeRefiner.refine(luma, width, height, detected, radiusPx = 8)

        // 네 변이 실제 경계(60·140·50·130 부근)로 다가와야 합니다(밝기 차이는 경계 양쪽 1px 안에서 최대 → ±2px 허용).
        assertTrue("left ${refined.left} → 60 부근", refined.left in 58.0..61.0)
        assertTrue("right ${refined.right} → 140 부근", refined.right in 138.0..141.0)
        assertTrue("top ${refined.top} → 50 부근", refined.top in 48.0..51.0)
        assertTrue("bottom ${refined.bottom} → 130 부근", refined.bottom in 128.0..131.0)
        // 원래 박스보다 경계에 가까워졌습니다.
        assertTrue(refined.left > detected.left)
        assertTrue(refined.right < detected.right)
        assertTrue(refined.top < detected.top)
        assertTrue(refined.bottom > detected.bottom)
        // 크기·라벨·점수는 보존됩니다(84×84 이내여야 함).
        assertEquals("tumbler", refined.label)
        assertEquals(0.82, refined.score, 0.0)
        assertTrue("width ${refined.widthPx}", refined.widthPx in 76.0..84.0)
        assertTrue("height ${refined.heightPx}", refined.heightPx in 76.0..84.0)
    }

    @Test
    fun refine_keepsOriginalBoxWhenNoEdgeInsideRadius() {
        val luma = syntheticLuma(60, 50, 140, 130)
        // 모든 변이 실제 경계에서 20px 넘게 떨어진 박스 → 탐색 반지름(6px) 안에 경계가 없습니다.
        val far = AiBox(20.0, 20.0, 180.0, 190.0)
        val refined = BoxEdgeRefiner.refine(luma, width, height, far, radiusPx = 6)
        assertEquals(far, refined)
    }

    @Test
    fun refine_keepsOriginalBoxOnFlatImage() {
        val flat = IntArray(width * height) { 128 }
        val box = AiBox(50.0, 60.0, 120.0, 140.0)
        assertEquals(box, BoxEdgeRefiner.refine(flat, width, height, box, radiusPx = 8))
    }

    @Test
    fun refine_keepsOriginalBoxForBadInput() {
        val luma = syntheticLuma(60, 50, 140, 130)
        val good = AiBox(56.0, 53.0, 144.0, 127.0)
        // 잘못된 박스
        val inverted = AiBox(144.0, 53.0, 56.0, 127.0)
        assertEquals(inverted, BoxEdgeRefiner.refine(luma, width, height, inverted, radiusPx = 8))
        // 밝기 배열이 모자람
        assertEquals(good, BoxEdgeRefiner.refine(IntArray(10), width, height, good, radiusPx = 8))
        // 반지름 0 → 탐색 안 함
        assertEquals(good, BoxEdgeRefiner.refine(luma, width, height, good, radiusPx = 0))
        // 아주 작은 이미지
        assertEquals(good, BoxEdgeRefiner.refine(luma, 2, 2, good, radiusPx = 8))
    }

    @Test
    fun refine_doesNotCrossOverOnVerySmallBox() {
        // 폭 6px 박스를 양쪽에서 조여 4px 미만이 되면 원래 박스를 그대로 돌려줍니다.
        val luma = IntArray(40 * 40) { 220 }
        for (y in 0 until 40) for (x in 18 until 22) luma[y * 40 + x] = 20
        val box = AiBox(18.0, 10.0, 22.0, 30.0)
        val refined = BoxEdgeRefiner.refine(luma, 40, 40, box, radiusPx = 5)
        // 뒤집히거나 사라지지 않고 유효한 박스여야 합니다.
        assertTrue(refined.isValid)
        assertTrue(refined.widthPx >= BoxEdgeRefiner.MIN_REFINED_PX)
    }

    @Test
    fun defaultRadiusPx_isFourPercentOfShortSideCappedAt24() {
        assertEquals(2, BoxEdgeRefiner.defaultRadiusPx(AiBox(0.0, 0.0, 100.0, 50.0))) // 50×0.04=2
        assertEquals(24, BoxEdgeRefiner.defaultRadiusPx(AiBox(0.0, 0.0, 1000.0, 900.0))) // 36 → 24 상한
        assertEquals(0, BoxEdgeRefiner.defaultRadiusPx(AiBox(0.0, 0.0, 0.0, 50.0))) // 잘못된 박스
    }

    @Test
    fun lumaFromArgb_usesPerceivedBrightnessWeights() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val red = 0xFFFF0000.toInt()
        val green = 0xFF00FF00.toInt()
        val blue = 0xFF0000FF.toInt()
        val luma = BoxEdgeRefiner.lumaFromArgb(intArrayOf(white, black, red, green, blue))
        assertEquals(255, luma[0])
        assertEquals(0, luma[1])
        assertEquals(76, luma[2]) // 255×0.299
        assertEquals(149, luma[3]) // 255×0.587
        assertEquals(29, luma[4]) // 255×0.114
    }
}
