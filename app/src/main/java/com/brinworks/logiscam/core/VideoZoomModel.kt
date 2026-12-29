package com.brinworks.logiscam.core

import kotlin.math.abs

/**
 * 동영상(Camera2) 줌 — 0.6× 초광각 배율과 초광각 물리 카메라 전환을 판단하는 순수 계산입니다. (v0.5.2)
 *
 * 기기마다 초광각을 여는 방법이 달라서 세 갈래로 나눕니다.
 * 1. **논리 멀티카메라 배율**(Android 11+, `CONTROL_ZOOM_RATIO_RANGE` 최솟값이 1 미만, 예: 0.6~10):
 *    같은 카메라 안에서 `CONTROL_ZOOM_RATIO = 0.6`을 그대로 요청합니다(녹화 중에도 전환 가능).
 * 2. **초광각 물리 카메라 전환**(논리 카메라가 1× 이상만 지원하지만, 후면에 화각이 더 넓은 카메라가 따로 있는 기기):
 *    `0.6×`를 누르면 초광각 카메라를 열고(그 카메라의 1× = 주 카메라의 0.6×), `1×` 이상을 누르면 주 카메라로 돌아옵니다.
 *    카메라를 다시 여는 동안에는 녹화가 끊기므로 **녹화 중에는 전환하지 않습니다**.
 * 3. 둘 다 없으면 0.6× 칩을 숨기고 1×~크롭 줌만 씁니다.
 */
object VideoZoomModel {

    /** 대표님이 요청한 초광각 배율 */
    const val ULTRA_WIDE_PRESET = 0.6f

    /** 초광각 물리 카메라의 1×가 주 카메라의 0.6×에 해당합니다. */
    const val ULTRA_WIDE_SCALE = 0.6f

    /** 동영상 모드 줌 칩 후보입니다. (사진 모드와 같은 [ZoomControl.DEFAULT_PRESETS]) */
    val VIDEO_PRESETS: List<Float> = listOf(0.6f, 1f, 2f, 3f)

    private const val EPSILON = 0.011f

    /** 카메라 하나(주 카메라 또는 초광각 카메라)의 특성에서 읽은 값입니다. */
    data class CameraInfo(
        /** `CONTROL_ZOOM_RATIO_RANGE.lower` (Android 11+). 없으면 null */
        val logicalMinRatio: Float? = null,
        /** `CONTROL_ZOOM_RATIO_RANGE.upper` (Android 11+). 없으면 null */
        val logicalMaxRatio: Float? = null,
        /** `SCALER_AVAILABLE_MAX_DIGITAL_ZOOM` */
        val maxDigitalZoom: Float = 1f,
        /** 지금 연 카메라가 초광각 물리 카메라인지 */
        val isUltraWideCamera: Boolean = false,
        /** 주 카메라에서 전환할 수 있는 초광각 물리 카메라가 있는지 */
        val hasUltraWideSwitch: Boolean = false
    )

    /** 화면에 보여 줄 줌 범위(표시 배율 기준)와 카메라에 요청할 배율 범위입니다. */
    data class Capability(
        val minDisplayRatio: Float,
        val maxDisplayRatio: Float,
        val minCameraRatio: Float,
        val maxCameraRatio: Float,
        /** `CONTROL_ZOOM_RATIO`(논리 배율)를 쓸 수 있는지. false면 `SCALER_CROP_REGION` 크롭 */
        val usesZoomRatioApi: Boolean,
        /** 0.6×를 초광각 물리 카메라 전환으로 낼 수 있는지(주 카메라에만 참) */
        val hasUltraWideSwitch: Boolean,
        /** 지금 초광각 물리 카메라를 쓰고 있는지 */
        val ultraWideActive: Boolean
    ) {
        /** 이 카메라 안에서 낼 수 있는 줌 칩 목록(표시 배율) */
        fun supportedPresets(presets: List<Float> = VIDEO_PRESETS): List<Float> =
            ZoomControl.supportedRatios(minDisplayRatio, maxDisplayRatio, presets)

        /** 카메라에 요청할 배율 → 화면 표시 배율 */
        fun toDisplayRatio(cameraRatio: Float): Float =
            if (ultraWideActive) cameraRatio * ULTRA_WIDE_SCALE else cameraRatio

        /** 화면 표시 배율 → 카메라에 요청할 배율 */
        fun toCameraRatio(displayRatio: Float): Float =
            if (ultraWideActive) displayRatio / ULTRA_WIDE_SCALE else displayRatio
    }

    /** 배율 요청의 결과입니다. */
    sealed class ZoomTarget {
        /** 지금 카메라에 이 배율을 적용합니다(녹화 중에도 가능). */
        data class Apply(val cameraRatio: Float, val displayRatio: Float) : ZoomTarget()

        /** 다른 물리 카메라를 다시 엽니다(녹화 중에는 불가). */
        data class Switch(val toUltraWide: Boolean, val cameraRatio: Float, val displayRatio: Float) : ZoomTarget()

        /** 이 기기·상태에서는 할 수 없습니다(녹화 중 물리 카메라 전환 등). */
        object Unsupported : ZoomTarget()
    }

    fun capability(info: CameraInfo): Capability {
        val digital = if (info.maxDigitalZoom.isFinite() && info.maxDigitalZoom >= 1f) info.maxDigitalZoom else 1f
        val logicalValid = info.logicalMinRatio != null && info.logicalMaxRatio != null &&
            ZoomControl.isValidRange(info.logicalMinRatio, info.logicalMaxRatio)

        if (info.isUltraWideCamera) {
            // 초광각 물리 카메라: 그 카메라의 1×가 표시 0.6×입니다.
            val camMin = if (logicalValid) maxOf(info.logicalMinRatio!!, 1f) else 1f
            val camMax = maxOf(if (logicalValid) info.logicalMaxRatio!! else 1f, digital, 1f)
            return Capability(
                minDisplayRatio = ULTRA_WIDE_SCALE * camMin,
                maxDisplayRatio = ULTRA_WIDE_SCALE * camMax,
                minCameraRatio = camMin,
                maxCameraRatio = camMax,
                usesZoomRatioApi = logicalValid,
                hasUltraWideSwitch = false,
                ultraWideActive = true
            )
        }

        // 주 카메라: 논리 배율이 1 미만을 지원하면 그 범위를 그대로 씁니다.
        val logicalUltraWide = logicalValid && info.logicalMinRatio!! < 1f
        val camMin = when {
            logicalValid -> maxOf(info.logicalMinRatio!!, 0.1f)
            else -> 1f
        }
        val camMax = if (logicalValid) maxOf(info.logicalMaxRatio!!, 1f) else digital
        val minDisplay = when {
            logicalUltraWide -> camMin
            info.hasUltraWideSwitch -> ULTRA_WIDE_PRESET
            else -> 1f
        }
        return Capability(
            minDisplayRatio = minDisplay,
            maxDisplayRatio = maxOf(camMax, 1f),
            minCameraRatio = camMin,
            maxCameraRatio = maxOf(camMax, 1f),
            usesZoomRatioApi = logicalValid,
            hasUltraWideSwitch = info.hasUltraWideSwitch && !logicalUltraWide,
            ultraWideActive = false
        )
    }

    /** 화면의 줌 칩 목록입니다. 초광각을 쓰는 중에도 주 카메라 기준 목록(0.6·1·2·3)을 그대로 보여 줍니다. */
    fun supportedPresets(displayRange: Pair<Float, Float>?, presets: List<Float> = VIDEO_PRESETS): List<Float> {
        val range = displayRange ?: return emptyList()
        val list = ZoomControl.supportedRatios(range.first, range.second, presets)
        return if (list.isEmpty() && range.second >= 1f - EPSILON) listOf(1f) else list
    }

    /**
     * 표시 배율 [displayRatio]를 누르면 무엇을 해야 하는지 정합니다.
     * @param recording 녹화(또는 일시정지) 중이면 물리 카메라 전환은 하지 않습니다.
     */
    fun target(displayRatio: Float, cap: Capability, recording: Boolean): ZoomTarget {
        val r = if (displayRatio.isFinite() && displayRatio > 0f) displayRatio else 1f

        if (cap.ultraWideActive) {
            if (r < 1f - EPSILON) {
                // 아직 초광각 화각 안이면 같은 카메라의 배율로 처리합니다(녹화 중에도 가능).
                val cam = cap.toCameraRatio(r).coerceIn(cap.minCameraRatio, cap.maxCameraRatio)
                return ZoomTarget.Apply(cam, cap.toDisplayRatio(cam))
            }
            // 1× 이상: 주 카메라로 돌아가야 하므로 녹화 중에는 바꾸지 않습니다.
            if (recording) return ZoomTarget.Unsupported
            val cam = r.coerceAtLeast(1f)
            return ZoomTarget.Switch(toUltraWide = false, cameraRatio = cam, displayRatio = cam)
        }

        if (r < 1f - EPSILON) {
            // 논리 배율(CONTROL_ZOOM_RATIO)은 그 카메라의 배율 범위(예: 0.6~) 안에서만 직접 적용됩니다.
            // 논리 범위가 1× 이상만이면(초광각 물리 카메라 전환 기기) 아래 전환 경로로 갑니다.
            if (cap.usesZoomRatioApi && r >= cap.minCameraRatio - EPSILON) {
                val cam = r.coerceIn(cap.minCameraRatio, cap.maxCameraRatio)
                return ZoomTarget.Apply(cam, cap.toDisplayRatio(cam))
            }
            if (cap.hasUltraWideSwitch) {
                if (recording) return ZoomTarget.Unsupported
                return ZoomTarget.Switch(toUltraWide = true, cameraRatio = 1f, displayRatio = ULTRA_WIDE_PRESET)
            }
            val cam = 1f.coerceIn(cap.minCameraRatio, cap.maxCameraRatio)
            return ZoomTarget.Apply(cam, cap.toDisplayRatio(cam))
        }

        if (r > cap.maxDisplayRatio + EPSILON) return ZoomTarget.Unsupported
        val cam = r.coerceIn(cap.minCameraRatio, cap.maxCameraRatio)
        return ZoomTarget.Apply(cam, cap.toDisplayRatio(cam))
    }

    /** 표시 배율이 어떤 줌 칩과 같은지(오차 0.05) 찾습니다. */
    fun matchingPreset(displayRatio: Float, presets: List<Float>): Float? =
        presets.firstOrNull { abs(it - displayRatio) <= 0.05f }
}
