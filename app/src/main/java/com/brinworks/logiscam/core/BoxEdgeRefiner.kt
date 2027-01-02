package com.brinworks.logiscam.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * v0.10.0: 사물 감지(Object Detector)가 준 박스의 네 변을 사진의 밝기 경계(윤곽선)에 맞춰 조금 다듬습니다.
 *
 * 감지 모델의 박스는 대략적인 위치만 줍니다(안쪽으로 조금 들거나 바깥으로 조금 나옴). 변마다 ±[radiusPx] 안에서
 * 변에 수직인 방향의 밝기 차이(에지)가 가장 큰 줄을 찾아 그 위치로 옮깁니다. 경계가 흐릿해 최대 차이가
 * [minGradient] 보다 작으면 그 변은 손대지 않습니다. 밝기 배열([IntArray], 0~255)만 받는 순수 Kotlin이라
 * 기기 없이 JVM 단위 테스트로 검증합니다.
 */
object BoxEdgeRefiner {

    /** 다듬을 탐색 반지름 = 박스 짧은 변의 4%, 최대 24px. */
    const val DEFAULT_RADIUS_RATIO = 0.04
    const val MAX_RADIUS_PX = 24

    /** 이보다 약한 경계(밝기 차이 평균)는 윤곽선으로 보지 않고 원래 변을 둡니다. */
    const val DEFAULT_MIN_GRADIENT = 10

    /** 변 하나를 검사할 때 표본으로 삼는 점 수입니다. */
    const val DEFAULT_SAMPLES = 15

    /** 모서리 부근은 다른 변·배경 영향이 커서 변 길이의 양끝 15%는 건너뜁니다. */
    private const val EDGE_SKIP_RATIO = 0.15

    /** 보정 뒤 박스가 이보다 작아지면 잘못 잡은 것으로 보고 원래 박스를 돌려줍니다. */
    const val MIN_REFINED_PX = 4.0

    /** ARGB 픽셀 배열을 밝기(0~255, 사람 눈 기준 가중치) 배열로 바꿉니다. */
    fun lumaFromArgb(pixels: IntArray): IntArray {
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            out[i] = (r * 299 + g * 587 + b * 114) / 1000
        }
        return out
    }

    /** 박스 짧은 변의 4%를 탐색 반지름으로 씁니다(최대 [MAX_RADIUS_PX]). */
    fun defaultRadiusPx(box: AiBox): Int {
        if (!box.isValid) return 0
        val shortSide = min(box.widthPx, box.heightPx)
        return (shortSide * DEFAULT_RADIUS_RATIO).roundToInt().coerceIn(0, MAX_RADIUS_PX)
    }

    /**
     * [box] 의 네 변을 [luma] 이미지(가로 [width], 세로 [height])의 경계에 맞춥니다.
     * 밝기 배열이 모자라거나 박스가 잘못됐거나 다듬은 결과가 너무 작으면 원래 [box] 를 그대로 돌려줍니다.
     */
    fun refine(
        luma: IntArray,
        width: Int,
        height: Int,
        box: AiBox,
        radiusPx: Int = defaultRadiusPx(box),
        minGradient: Int = DEFAULT_MIN_GRADIENT,
        samples: Int = DEFAULT_SAMPLES
    ): AiBox {
        if (!box.isValid || width < 3 || height < 3 || luma.size < width * height) return box
        val radius = radiusPx.coerceAtLeast(0)
        if (radius == 0) return box
        val left = snapVertical(luma, width, height, box.left.roundToInt(), box.top, box.bottom, radius, minGradient, samples)
        val right = snapVertical(luma, width, height, box.right.roundToInt(), box.top, box.bottom, radius, minGradient, samples)
        val top = snapHorizontal(luma, width, height, box.top.roundToInt(), box.left, box.right, radius, minGradient, samples)
        val bottom = snapHorizontal(luma, width, height, box.bottom.roundToInt(), box.left, box.right, radius, minGradient, samples)
        val refined = AiBox(
            left = (left ?: box.left).toDouble(),
            top = (top ?: box.top).toDouble(),
            right = (right ?: box.right).toDouble(),
            bottom = (bottom ?: box.bottom).toDouble(),
            label = box.label,
            score = box.score
        )
        if (!refined.isValid) return box
        if (refined.widthPx < MIN_REFINED_PX || refined.heightPx < MIN_REFINED_PX) return box
        // 한 변이 다른 변을 넘어서 박스가 뒤집히면 원래 박스를 그대로 씁니다.
        if (refined.left >= refined.right || refined.top >= refined.bottom) return box
        return refined
    }

    /** 세로 변(왼쪽·오른쪽)을 좌우로 ±[radius] 탐색해 밝기 차이가 가장 큰 x 를 찾습니다. 없으면 null. */
    private fun snapVertical(
        luma: IntArray,
        width: Int,
        height: Int,
        initialX: Int,
        top: Double,
        bottom: Double,
        radius: Int,
        minGradient: Int,
        samples: Int
    ): Int? {
        val y0 = max(1, top.roundToInt())
        val y1 = min(height - 2, bottom.roundToInt())
        if (y1 - y0 < 2) return null
        val skip = ((y1 - y0) * EDGE_SKIP_RATIO).roundToInt()
        val ya = y0 + skip
        val yb = y1 - skip
        if (yb < ya) return null
        val n = samples.coerceAtLeast(1)
        var bestX: Int? = null
        var bestScore = 0.0
        for (offset in probeOffsets(radius)) {
            val x = initialX + offset
            if (x < 1 || x > width - 2) continue
            var sum = 0L
            for (k in 0 until n) {
                val y = ya + ((yb - ya) * k) / max(1, n - 1)
                sum += abs(luma[y * width + (x + 1)] - luma[y * width + (x - 1)])
            }
            val score = sum.toDouble() / n
            if (score > bestScore + 1e-9) {
                bestScore = score
                bestX = x
            }
        }
        return if (bestX != null && bestScore >= minGradient) bestX else null
    }

    /** 가로 변(위·아래)을 상하로 ±[radius] 탐색해 밝기 차이가 가장 큰 y 를 찾습니다. 없으면 null. */
    private fun snapHorizontal(
        luma: IntArray,
        width: Int,
        height: Int,
        initialY: Int,
        left: Double,
        right: Double,
        radius: Int,
        minGradient: Int,
        samples: Int
    ): Int? {
        val x0 = max(1, left.roundToInt())
        val x1 = min(width - 2, right.roundToInt())
        if (x1 - x0 < 2) return null
        val skip = ((x1 - x0) * EDGE_SKIP_RATIO).roundToInt()
        val xa = x0 + skip
        val xb = x1 - skip
        if (xb < xa) return null
        val n = samples.coerceAtLeast(1)
        var bestY: Int? = null
        var bestScore = 0.0
        for (offset in probeOffsets(radius)) {
            val y = initialY + offset
            if (y < 1 || y > height - 2) continue
            var sum = 0L
            for (k in 0 until n) {
                val x = xa + ((xb - xa) * k) / max(1, n - 1)
                sum += abs(luma[(y + 1) * width + x] - luma[(y - 1) * width + x])
            }
            val score = sum.toDouble() / n
            if (score > bestScore + 1e-9) {
                bestScore = score
                bestY = y
            }
        }
        return if (bestY != null && bestScore >= minGradient) bestY else null
    }

    /** 0(제자리)부터 가까운 순서로 ±1, ±2, ... — 세기가 같으면 제자리를 고릅니다. */
    private fun probeOffsets(radius: Int): List<Int> {
        val out = ArrayList<Int>(radius * 2 + 1)
        out += 0
        for (d in 1..radius) {
            out += -d
            out += d
        }
        return out
    }
}
