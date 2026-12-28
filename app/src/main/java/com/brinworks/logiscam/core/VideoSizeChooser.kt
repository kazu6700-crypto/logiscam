package com.brinworks.logiscam.core

import kotlin.math.abs

/**
 * 동영상 화질([VideoQuality])에 맞는 카메라 버퍼 크기를 고르는 순수 계산입니다. (v0.5.0)
 *
 * - 인코더 입력(세로 9:16)과 비율이 같아야 영상이 늘어나지 않으므로 **16:9 후보를 먼저** 고릅니다.
 * - 16:9 후보 중에서는 목표 해상도 이상이면서 가장 작은 것(없으면 가장 큰 것)을 고릅니다.
 * - 16:9 후보가 없으면 16:9에 가장 가까운 비율의 후보, 그것도 없으면 빈 목록일 때 목표 크기를 그대로 씁니다.
 * - 후보는 가로·세로 어느 순서로 들어와도 긴 변을 가로로 정규화해 돌려줍니다.
 */
object VideoSizeChooser {

    /** 16:9 비율(1.7778)과 이 정도 이내면 같은 16:9 계열(예: 1920×1088 포함)로 봅니다. */
    const val ASPECT_TOLERANCE = 0.03f

    private const val TARGET_ASPECT = 16f / 9f

    fun choose(candidates: List<VideoSize>, quality: VideoQuality): VideoSize {
        val target = quality.landscapeSize()
        val valid = candidates.filter { it.width > 0 && it.height > 0 }
        if (valid.isEmpty()) return target

        val normalized = valid.map { VideoSize(it.longSide, it.shortSide) }.distinct()
        val sixteenNine = normalized.filter { abs(it.aspectRatio - TARGET_ASPECT) <= ASPECT_TOLERANCE }

        if (sixteenNine.isNotEmpty()) {
            val atLeastTarget = sixteenNine.filter { it.longSide >= target.longSide }
            if (atLeastTarget.isNotEmpty()) {
                return atLeastTarget.minByOrNull { it.area }!!
            }
            return sixteenNine.maxByOrNull { it.area }!!
        }

        // 16:9 후보가 없는 기기: 16:9에 가장 가까운 비율 → 목표 해상도에 가장 가까운 크기
        val closestAspect = normalized.minByOrNull { abs(it.aspectRatio - TARGET_ASPECT) }!!
        val sameAspect = normalized.filter { abs(it.aspectRatio - closestAspect.aspectRatio) < 0.001f }
        return sameAspect.minByOrNull { abs(it.longSide - target.longSide) }!!
    }
}
