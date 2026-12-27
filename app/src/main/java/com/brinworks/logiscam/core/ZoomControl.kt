package com.brinworks.logiscam.core

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 카메라 줌 선택 바(v0.4.2)에 쓰는 순수 계산입니다.
 *
 * - 기기의 CameraX `ZoomState.minZoomRatio ~ maxZoomRatio` 범위 안에 실제로 들어오는 배율만 버튼으로 보여 줍니다.
 *   (예: 0.6x 는 초광각을 지원하는 기기에서만, 3x 는 maxZoomRatio 가 3 이상일 때만 나타납니다.)
 * - 핀치 줌 배율도 같은 범위로 자릅니다.
 */
object ZoomControl {

    /** 기본 배율입니다. 카메라를 바꾸면 이 배율로 돌아갑니다. */
    const val DEFAULT_RATIO = 1f

    /** 줌 바에 올리는 후보 배율입니다. 실제 지원 범위에 따라 일부만 표시합니다. */
    val DEFAULT_PRESETS: List<Float> = listOf(0.6f, 1f, 2f, 3f)

    /** 부동소수점 비교 허용 오차입니다. (0.6f 가 minZoomRatio 0.5999999 와 같다고 보기 위해) */
    private const val EPSILON = 0.011f

    /** min/max 가 실제 배율 범위로 쓸 수 있는 값인지 확인합니다. */
    fun isValidRange(minZoom: Float, maxZoom: Float): Boolean =
        minZoom.isFinite() && maxZoom.isFinite() && minZoom > 0f && maxZoom >= minZoom

    /** 배율을 기기 범위 안으로 자릅니다. 범위가 잘못되면 기본 1x 입니다. */
    fun clamp(ratio: Float, minZoom: Float, maxZoom: Float): Float {
        if (!isValidRange(minZoom, maxZoom)) return DEFAULT_RATIO
        if (!ratio.isFinite()) return DEFAULT_RATIO.coerceIn(minZoom, maxZoom)
        return ratio.coerceIn(minZoom, maxZoom)
    }

    /**
     * 기기 범위 [minZoom, maxZoom] 안에 들어오는 후보 배율만 골라 오름차순으로 돌려줍니다.
     * 범위가 잘못됐거나 들어오는 배율이 없으면 빈 목록입니다.
     */
    fun supportedRatios(
        minZoom: Float,
        maxZoom: Float,
        presets: List<Float> = DEFAULT_PRESETS
    ): List<Float> {
        if (!isValidRange(minZoom, maxZoom)) return emptyList()
        return presets
            .filter { it.isFinite() && it > 0f && it >= minZoom - EPSILON && it <= maxZoom + EPSILON }
            .map { it.coerceIn(minZoom, maxZoom) }
            .distinct()
            .sorted()
    }

    /** 버튼·라벨에 쓰는 배율 문자열입니다. 0.6x · 1x · 2x · 1.4x */
    fun format(ratio: Float): String {
        if (!ratio.isFinite() || ratio <= 0f) return "--"
        val tenths = (ratio * 10f).roundToInt()
        val rounded = tenths / 10f
        return if (abs(rounded - floor(rounded)) < 0.001f) {
            String.format(Locale.ROOT, "%.0fx", rounded)
        } else {
            String.format(Locale.ROOT, "%.1fx", rounded)
        }
    }

    /** 현재 배율과 같은(오차 0.05 이내) 후보 배율을 찾습니다. 없으면 null(핀치로 임의 배율에 있는 상태). */
    fun matchingPreset(ratio: Float, supported: List<Float>): Float? =
        supported.firstOrNull { abs(it - ratio) <= 0.05f }
}
