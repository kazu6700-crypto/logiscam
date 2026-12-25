package com.brinworks.logiscam.core

import kotlin.math.abs

/**
 * 한 프레임의 밝기·선명도·흔들림 지표입니다.
 * 모두 0~255 밝기 기준의 밝은 회색조 값으로 계산합니다.
 *
 * - [sharpness]: 라플라시안 응답의 분산. 값이 작을수록 흐립니다. 계산할 수 없으면 NaN입니다.
 * - [motion]   : 직전 프레임과의 평균 절대 차이. 직전 프레임이 없으면 0입니다.
 */
data class ShotMetrics(
    val meanLuma: Double,
    val darkRatio: Double,
    val brightRatio: Double,
    val sharpness: Double,
    val motion: Double
)

/** 촬영 보조 경고의 종류입니다. [messageKey]는 strings.xml의 키 이름과 같습니다. */
enum class ShotIssueKind(val messageKey: String) {
    LOW_LIGHT("guide_low_light"),
    OVEREXPOSED("guide_overexposed"),
    BLURRY("guide_blurry"),
    SHAKY("guide_shaky")
}

/** 경고 단계입니다. [CAUTION]은 주의, [WARN]은 촬영을 권하지 않는 상태입니다. */
enum class ShotSeverity { CAUTION, WARN }

data class ShotIssue(val kind: ShotIssueKind, val severity: ShotSeverity)

/** 한 프레임에 대한 경고 묶음입니다. [issues]는 심한 순서로 정렬되어 있습니다. */
data class ShotAdvice(val issues: List<ShotIssue>) {
    val level: ShotSeverity? = issues.maxByOrNull { it.severity.ordinal }?.severity
    val primary: ShotIssue? = issues.maxByOrNull { it.severity.ordinal }
    val ok: Boolean get() = issues.isEmpty()
}

/**
 * 저조도·과노출·흐림·흔들림을 판정합니다. 순수 Kotlin이라 단위 테스트로 검증합니다.
 *
 * 선명도([ShotQuality.SHARPNESS_*]) 기준은 짧은 변이 256px인 회색조 프레임을 기준으로
 * 잡았습니다. 해상도가 크게 다르면 기준 값을 다시 맞춰야 하므로, 호출하는 쪽에서
 * [com.brinworks.logiscam.util.ShotQualityAnalyzer]로 256px 폭에 맞춰 내려 쓴 값을 넘깁니다.
 */
object ShotQuality {

    /** 이 값보다 어둡게 계산된 픽셀을 어두운 픽셀로 봅니다. */
    const val DARK_PIXEL = 60

    /** 이 값보다 밝은 픽셀을 과노출 픽셀로 봅니다. */
    const val BRIGHT_PIXEL = 240

    const val MEAN_DARK_WARN = 40.0
    const val MEAN_DARK_CAUTION = 60.0
    const val DARK_RATIO_WARN = 0.60
    const val DARK_RATIO_CAUTION = 0.35
    const val BRIGHT_RATIO_WARN = 0.50
    const val BRIGHT_RATIO_CAUTION = 0.30
    const val SHARPNESS_WARN = 60.0
    const val SHARPNESS_CAUTION = 120.0
    const val MOTION_WARN = 16.0
    const val MOTION_CAUTION = 8.0

    /** 회색조 프레임으로 지표를 계산합니다. [previous]는 직전 프레임이며 없으면 흔들림은 0입니다. */
    fun analyzeLuma(
        luma: IntArray,
        width: Int,
        height: Int,
        previous: IntArray? = null
    ): ShotMetrics {
        require(width > 0 && height > 0) { "width and height must be positive" }
        require(luma.size >= width * height) { "luma is smaller than width * height" }
        val count = width * height

        var sum = 0.0
        var dark = 0
        var bright = 0
        for (i in 0 until count) {
            val value = luma[i].coerceIn(0, 255)
            sum += value
            if (value < DARK_PIXEL) dark++
            if (value >= BRIGHT_PIXEL) bright++
        }

        val prev = previous
        // 직전 프레임은 같은 크기일 때만 비교합니다. 크기가 다르면 흔들림은 0입니다.
        val motion = if (prev != null && prev.size == count) {
            meanAbsoluteDifference(luma, prev, count)
        } else {
            0.0
        }

        return ShotMetrics(
            meanLuma = sum / count,
            darkRatio = dark.toDouble() / count,
            brightRatio = bright.toDouble() / count,
            sharpness = laplacianVariance(luma, width, height),
            motion = motion
        )
    }

    /** 4방향 라플라시안 응답의 분산입니다. 프레임이 3×3보다 작으면 NaN을 돌려줍니다. */
    fun laplacianVariance(luma: IntArray, width: Int, height: Int): Double {
        if (width < 3 || height < 3) return Double.NaN
        val count = (width - 2) * (height - 2)
        val responses = DoubleArray(count)
        var index = 0
        var sum = 0.0
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val response = 4.0 * luma[row + x] -
                    luma[row - width + x] -
                    luma[row + width + x] -
                    luma[row + x - 1] -
                    luma[row + x + 1]
                responses[index] = response
                sum += response
                index++
            }
        }
        val mean = sum / count
        var variance = 0.0
        for (value in responses) {
            val diff = value - mean
            variance += diff * diff
        }
        return variance / count
    }

    /** 두 회색조 프레임의 평균 절대 차이입니다. 앞의 [count]개 픽셀만 비교합니다. */
    fun meanAbsoluteDifference(current: IntArray, previous: IntArray, count: Int = current.size): Double {
        val size = minOf(count, current.size, previous.size)
        if (size <= 0) return 0.0
        var sum = 0.0
        for (i in 0 until size) {
            sum += abs(current[i] - previous[i])
        }
        return sum / size
    }

    /** 지표를 경고로 바꿉니다. 문제가 없으면 빈 목록입니다. */
    fun advice(metrics: ShotMetrics): ShotAdvice {
        val issues = ArrayList<ShotIssue>(4)

        val lightSeverity = worse(
            lowIsWorse(metrics.meanLuma, MEAN_DARK_WARN, MEAN_DARK_CAUTION),
            highIsWorse(metrics.darkRatio, DARK_RATIO_WARN, DARK_RATIO_CAUTION)
        )
        if (lightSeverity != null) issues += ShotIssue(ShotIssueKind.LOW_LIGHT, lightSeverity)

        val brightSeverity = highIsWorse(
            metrics.brightRatio,
            BRIGHT_RATIO_WARN,
            BRIGHT_RATIO_CAUTION
        )
        if (brightSeverity != null) issues += ShotIssue(ShotIssueKind.OVEREXPOSED, brightSeverity)

        if (metrics.sharpness.isFinite()) {
            val sharpSeverity = lowIsWorse(metrics.sharpness, SHARPNESS_WARN, SHARPNESS_CAUTION)
            if (sharpSeverity != null) issues += ShotIssue(ShotIssueKind.BLURRY, sharpSeverity)
        }

        val shakeSeverity = highIsWorse(metrics.motion, MOTION_WARN, MOTION_CAUTION)
        if (shakeSeverity != null) issues += ShotIssue(ShotIssueKind.SHAKY, shakeSeverity)

        return ShotAdvice(issues.sortedByDescending { it.severity.ordinal })
    }

    private fun lowIsWorse(value: Double, warnBelow: Double, cautionBelow: Double): ShotSeverity? = when {
        !value.isFinite() -> null
        value < warnBelow -> ShotSeverity.WARN
        value < cautionBelow -> ShotSeverity.CAUTION
        else -> null
    }

    private fun highIsWorse(value: Double, warnAbove: Double, cautionAbove: Double): ShotSeverity? = when {
        !value.isFinite() -> null
        value > warnAbove -> ShotSeverity.WARN
        value > cautionAbove -> ShotSeverity.CAUTION
        else -> null
    }

    private fun worse(a: ShotSeverity?, b: ShotSeverity?): ShotSeverity? = when {
        a == null -> b
        b == null -> a
        a.ordinal >= b.ordinal -> a
        else -> b
    }
}
