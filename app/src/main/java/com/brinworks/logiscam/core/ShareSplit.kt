package com.brinworks.logiscam.core

/**
 * v0.8.0: 안심 공유 — 여러 장 공유 시 100장 초과 분할 계산입니다. (Hesed Soft `현장카메라` 벤치마킹)
 *
 * 카카오톡 등 일부 공유 앱은 한 번에 많은 장(수백 장)을 받으면 실패하거나 느려집니다.
 * 그래서 [MAX_PER_SHARE]장을 넘으면 100장씩 묶음으로 나누어 보내도록 계산합니다. 순수 Kotlin입니다.
 */
data class ShareBatch(
    /** 0부터 시작하는 묶음 번호 */
    val index: Int,
    val totalBatches: Int,
    /** 원래 목록에서 0부터 시작하는 시작 위치(포함) */
    val startInclusive: Int,
    /** 원래 목록에서 끝 위치(제외) */
    val endExclusive: Int
) {
    /** 화면에 보여 주는 1부터 시작하는 첫 장 번호 */
    val firstOneBased: Int get() = startInclusive + 1

    /** 화면에 보여 주는 마지막 장 번호 */
    val lastOneBased: Int get() = endExclusive

    /** 이 묶음에 들어가는 장수 */
    val count: Int get() = (endExclusive - startInclusive).coerceAtLeast(0)
}

object ShareSplit {

    /** 한 번에 공유하는 최대 장수입니다. */
    const val MAX_PER_SHARE = 100

    /** 전체 장수가 한 번에 보내기엔 많아 나누어야 하는지입니다. */
    fun needsSplit(total: Int): Boolean = total > MAX_PER_SHARE

    /** 묶음 수입니다. 0장이면 0, 101장이면 2, 250장이면 3입니다. */
    fun batchCount(total: Int): Int {
        if (total <= 0) return 0
        return (total + MAX_PER_SHARE - 1) / MAX_PER_SHARE
    }

    /** 전체 묶음 목록입니다. 예: 250장 → [0..100), [100..200), [200..250) */
    fun batches(total: Int): List<ShareBatch> {
        if (total <= 0) return emptyList()
        val count = batchCount(total)
        return (0 until count).map { i ->
            val start = i * MAX_PER_SHARE
            ShareBatch(i, count, start, minOf(start + MAX_PER_SHARE, total))
        }
    }

    /**
     * [startOffset]번째(0부터) 사진이 속한 묶음입니다.
     * 시작 위치는 100장 경계로 맞춥니다. 범위 밖이면 null입니다.
     */
    fun batchAt(total: Int, startOffset: Int): ShareBatch? {
        if (total <= 0 || startOffset < 0 || startOffset >= total) return null
        val aligned = (startOffset / MAX_PER_SHARE) * MAX_PER_SHARE
        val index = aligned / MAX_PER_SHARE
        return ShareBatch(index, batchCount(total), aligned, minOf(aligned + MAX_PER_SHARE, total))
    }

    /** 묶음에 해당하는 실제 목록 조각입니다. */
    fun <T> slice(list: List<T>, batch: ShareBatch): List<T> {
        val from = batch.startInclusive.coerceIn(0, list.size)
        val to = batch.endExclusive.coerceIn(from, list.size)
        return list.subList(from, to)
    }
}
