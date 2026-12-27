package com.brinworks.logiscam.core

/** 측정선 위에 붙는 치수 칩(라벨) 하나를 배치할 때 필요한 값입니다. 좌표는 화면 픽셀입니다. */
data class LabelRequest(
    val text: String,
    val anchorX: Float,
    val anchorY: Float,
    val width: Float,
    val height: Float
)

/** 계산된 칩의 왼쪽 위와 크기입니다. */
data class LabelPlacement(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height

    fun intersects(other: LabelPlacement, gap: Float): Boolean =
        left < other.right + gap && other.left < right + gap &&
            top < other.bottom + gap && other.top < bottom + gap
}

/**
 * 서로 가까이 있는 치수 칩이 겹치지 않도록 배치합니다.
 * 각 칩은 자기 기준점(측정선 가운데) 위쪽을 먼저 노리고, 이미 놓인 칩과 겹치면
 * 아래쪽 → 위쪽 한 칸씩 → 아래쪽 한 칸씩의 순서로 비켜 놓습니다. 화면 밖으로는 나가지 않습니다.
 */
object LabelLayout {

    fun place(
        requests: List<LabelRequest>,
        boundsWidth: Float,
        boundsHeight: Float,
        margin: Float,
        gap: Float
    ): List<LabelPlacement> {
        val placed = ArrayList<LabelPlacement>(requests.size)
        for (request in requests) {
            val maxLeft = (boundsWidth - margin - request.width).coerceAtLeast(margin)
            val left = (request.anchorX - request.width / 2f).coerceIn(margin, maxLeft)
            val maxTop = (boundsHeight - margin - request.height).coerceAtLeast(margin)
            val step = request.height + gap

            val candidates = ArrayList<Float>(14)
            candidates += request.anchorY - request.height - gap // 기본: 측정선 위
            candidates += request.anchorY + gap // 대안: 측정선 아래
            for (level in 1..6) {
                candidates += request.anchorY - request.height - gap - level * step
                candidates += request.anchorY + gap + level * step
            }

            var chosenTop = clamp(candidates.first(), margin, maxTop)
            for (rawTop in candidates) {
                val top = clamp(rawTop, margin, maxTop)
                val candidate = LabelPlacement(left, top, request.width, request.height)
                if (placed.none { it.intersects(candidate, gap * 0.5f) }) {
                    chosenTop = top
                    break
                }
            }
            placed += LabelPlacement(left, chosenTop, request.width, request.height)
        }
        return placed
    }

    private fun clamp(value: Float, min: Float, max: Float): Float =
        if (max < min) min else value.coerceIn(min, max)
}
