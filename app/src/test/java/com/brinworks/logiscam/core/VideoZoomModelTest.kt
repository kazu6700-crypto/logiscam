package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.2 동영상 0.6× 초광각 — 기기 능력 판정·줌 칩 목록·배율 요청(적용/카메라 전환/불가) 테스트. */
class VideoZoomModelTest {

    // ① 논리 멀티카메라가 0.6~10 배율을 지원하는 기기(예: 갤럭시 S 계열 Android 11+)
    private val logical = VideoZoomModel.capability(
        VideoZoomModel.CameraInfo(logicalMinRatio = 0.6f, logicalMaxRatio = 10f, maxDigitalZoom = 10f)
    )

    // ② 논리 카메라는 1× 이상만, 후면에 초광각 물리 카메라가 따로 있는 기기
    private val switchable = VideoZoomModel.capability(
        VideoZoomModel.CameraInfo(logicalMinRatio = 1f, logicalMaxRatio = 8f, maxDigitalZoom = 8f, hasUltraWideSwitch = true)
    )

    // ③ 초광각이 전혀 없는 기기(크롭 줌만)
    private val cropOnly = VideoZoomModel.capability(
        VideoZoomModel.CameraInfo(logicalMinRatio = null, logicalMaxRatio = null, maxDigitalZoom = 4f)
    )

    // ④ 초광각 물리 카메라를 실제로 연 상태(그 카메라의 1× = 주 카메라의 0.6×)
    private val ultraWideActive = VideoZoomModel.capability(
        VideoZoomModel.CameraInfo(logicalMinRatio = 1f, logicalMaxRatio = 1f, maxDigitalZoom = 2f, isUltraWideCamera = true)
    )

    @Test
    fun logicalMultiCamera_shows06PresetAndAppliesZoomRatioDirectly() {
        assertTrue(logical.usesZoomRatioApi)
        assertEquals(0.6f, logical.minDisplayRatio, 0.0001f)
        assertEquals(listOf(0.6f, 1f, 2f, 3f), logical.supportedPresets())

        // 0.6×를 누르면 같은 카메라에 CONTROL_ZOOM_RATIO 0.6을 요청합니다(녹화 중에도 가능).
        val t = VideoZoomModel.target(0.6f, logical, recording = false)
        assertTrue(t is VideoZoomModel.ZoomTarget.Apply)
        t as VideoZoomModel.ZoomTarget.Apply
        assertEquals(0.6f, t.cameraRatio, 0.0001f)
        assertEquals(0.6f, t.displayRatio, 0.0001f)
        // 녹화 중에도 논리 배율은 그대로 바꿀 수 있습니다.
        val during = VideoZoomModel.target(0.6f, logical, recording = true)
        assertTrue(during is VideoZoomModel.ZoomTarget.Apply)
        // 1×·2×·3× 도 논리 배율로 바로 적용
        assertEquals(1f, (VideoZoomModel.target(1f, logical, false) as VideoZoomModel.ZoomTarget.Apply).cameraRatio, 0.0001f)
        assertEquals(3f, (VideoZoomModel.target(3f, logical, false) as VideoZoomModel.ZoomTarget.Apply).cameraRatio, 0.0001f)
        // 범위를 넘는 배율은 불가
        assertTrue(VideoZoomModel.target(12f, logical, false) is VideoZoomModel.ZoomTarget.Unsupported)
    }

    @Test
    fun ultraWideSwitchDevice_shows06AndSwitchesPhysicalCameraOnlyWhenIdle() {
        assertTrue(switchable.hasUltraWideSwitch)
        assertTrue(switchable.usesZoomRatioApi) // 1× 이상은 논리 배율(1~8) 그대로 사용
        assertEquals(0.6f, switchable.minDisplayRatio, 0.0001f)
        assertEquals(listOf(0.6f, 1f, 2f, 3f), VideoZoomModel.supportedPresets(0.6f to switchable.maxDisplayRatio))

        // 0.6× → 초광각 물리 카메라로 전환(그 카메라 1×, 표시 0.6×)
        val idle = VideoZoomModel.target(0.6f, switchable, recording = false)
        assertTrue(idle is VideoZoomModel.ZoomTarget.Switch)
        idle as VideoZoomModel.ZoomTarget.Switch
        assertTrue(idle.toUltraWide)
        assertEquals(1f, idle.cameraRatio, 0.0001f)
        assertEquals(0.6f, idle.displayRatio, 0.0001f)

        // 녹화 중에는 카메라를 다시 열 수 없으므로 바꾸지 않습니다.
        val recording = VideoZoomModel.target(0.6f, switchable, recording = true)
        assertTrue(recording is VideoZoomModel.ZoomTarget.Unsupported)

        // 1×·2×는 같은 주 카메라에서 논리 배율로 적용
        val one = VideoZoomModel.target(1f, switchable, false) as VideoZoomModel.ZoomTarget.Apply
        assertEquals(1f, one.cameraRatio, 0.0001f)
        assertEquals(2f, (VideoZoomModel.target(2f, switchable, false) as VideoZoomModel.ZoomTarget.Apply).cameraRatio, 0.0001f)
    }

    @Test
    fun ultraWideCameraActive_displays06ForIts1xAndSwitchesBackForOneX() {
        assertTrue(ultraWideActive.ultraWideActive)
        assertEquals(0.6f, ultraWideActive.minDisplayRatio, 0.0001f)
        assertEquals(0.6f, ultraWideActive.toDisplayRatio(1f), 0.0001f)
        assertEquals(1f, ultraWideActive.toCameraRatio(0.6f), 0.0001f)

        // 초광각 화각 안의 핀치(0.75×)는 같은 카메라 배율 1.25×로 처리
        val pinch = VideoZoomModel.target(0.75f, ultraWideActive, recording = false)
        assertTrue(pinch is VideoZoomModel.ZoomTarget.Apply)
        pinch as VideoZoomModel.ZoomTarget.Apply
        assertEquals(1.25f, pinch.cameraRatio, 0.001f)
        assertEquals(0.75f, pinch.displayRatio, 0.001f)

        // 1×를 누르면 주 카메라로 돌아갑니다(대기 중).
        val back = VideoZoomModel.target(1f, ultraWideActive, recording = false)
        assertTrue(back is VideoZoomModel.ZoomTarget.Switch)
        back as VideoZoomModel.ZoomTarget.Switch
        assertEquals(false, back.toUltraWide)
        assertEquals(1f, back.displayRatio, 0.0001f)
        // 2×를 누르면 주 카메라를 2배로 열어 돌아갑니다.
        val backTwo = VideoZoomModel.target(2f, ultraWideActive, recording = false) as VideoZoomModel.ZoomTarget.Switch
        assertEquals(2f, backTwo.cameraRatio, 0.0001f)
        // 녹화 중에는 주 카메라로 돌아가지 않습니다.
        assertTrue(VideoZoomModel.target(1f, ultraWideActive, recording = true) is VideoZoomModel.ZoomTarget.Unsupported)
    }

    @Test
    fun cropOnlyDevice_hides06PresetAndUsesCropForOneXAndAbove() {
        assertTrue(!cropOnly.usesZoomRatioApi)
        assertEquals(1f, cropOnly.minDisplayRatio, 0.0001f)
        assertEquals(listOf(1f, 2f, 3f), cropOnly.supportedPresets())
        assertEquals(4f, cropOnly.maxDisplayRatio, 0.0001f)
        val t = VideoZoomModel.target(2f, cropOnly, recording = true) as VideoZoomModel.ZoomTarget.Apply
        assertEquals(2f, t.cameraRatio, 0.0001f)
        // 지원하지 않는 0.6×는 1×로 잘려 적용됩니다(칩 자체가 숨겨짐).
        val low = VideoZoomModel.target(0.6f, cropOnly, recording = false) as VideoZoomModel.ZoomTarget.Apply
        assertEquals(1f, low.cameraRatio, 0.0001f)
        assertEquals(1f, low.displayRatio, 0.0001f)
    }

    @Test
    fun supportedPresets_fallBackToOneXAndMatchingPresetWorks() {
        assertEquals(listOf(1f), VideoZoomModel.supportedPresets(1f to 1.2f))
        assertEquals(listOf(0.6f, 1f, 2f, 3f), VideoZoomModel.supportedPresets(0.6f to 10f))
        assertEquals(emptyList<Float>(), VideoZoomModel.supportedPresets(null))
        assertEquals(0.6f, VideoZoomModel.matchingPreset(0.58f, listOf(0.6f, 1f, 2f, 3f)))
        assertEquals(1f, VideoZoomModel.matchingPreset(1.04f, listOf(0.6f, 1f, 2f, 3f)))
        assertEquals(null, VideoZoomModel.matchingPreset(1.4f, listOf(0.6f, 1f, 2f, 3f)))
    }

    @Test
    fun capability_handlesInvalidOrMissingValuesSafely() {
        val nan = VideoZoomModel.capability(
            VideoZoomModel.CameraInfo(logicalMinRatio = Float.NaN, logicalMaxRatio = Float.NaN, maxDigitalZoom = Float.NaN)
        )
        assertEquals(1f, nan.minDisplayRatio, 0.0001f)
        assertEquals(1f, nan.maxDisplayRatio, 0.0001f)
        assertTrue(!nan.usesZoomRatioApi)
        // 논리 범위가 이미 0.6 미만이면 초광각 전환은 필요 없습니다.
        val wide = VideoZoomModel.capability(
            VideoZoomModel.CameraInfo(logicalMinRatio = 0.5f, logicalMaxRatio = 5f, maxDigitalZoom = 5f, hasUltraWideSwitch = true)
        )
        assertEquals(0.5f, wide.minDisplayRatio, 0.0001f)
        assertTrue(!wide.hasUltraWideSwitch)
        assertEquals(listOf(0.6f, 1f, 2f, 3f), wide.supportedPresets())
    }
}
