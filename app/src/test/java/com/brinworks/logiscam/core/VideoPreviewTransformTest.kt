package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.5.0 동영상 TextureView 가운데 크롭 배율·세로 버퍼 크기 테스트. */
class VideoPreviewTransformTest {

    @Test
    fun centerCropScale_coversTheViewWithoutDistortion() {
        // 20:9 화면(1080×2400)에 9:16 버퍼(720×1280): 세로 기준 1.875배가 더 커서 화면을 가득 채웁니다.
        assertEquals(1.875f, VideoPreviewTransform.centerCropScale(1080, 2400, 720, 1280), 1e-4f)
        // 같은 9:16 화면(1080×1920)은 정확히 1.5배
        assertEquals(1.5f, VideoPreviewTransform.centerCropScale(1080, 1920, 720, 1280), 1e-4f)
        // 20:9 화면(384×780dp → px 1080×2194)
        assertEquals(1.714f, VideoPreviewTransform.centerCropScale(1080, 2194, 720, 1280), 0.002f)
        // 1080P 버퍼도 같은 비율이면 배율만 작아집니다.
        assertEquals(1.0f, VideoPreviewTransform.centerCropScale(1080, 1920, 1080, 1920), 1e-4f)
    }

    @Test
    fun centerCropScale_invalidSizes_defaultTo1() {
        assertEquals(1f, VideoPreviewTransform.centerCropScale(0, 0, 720, 1280), 0f)
        assertEquals(1f, VideoPreviewTransform.centerCropScale(1080, 1920, 0, 0), 0f)
        assertEquals(1f, VideoPreviewTransform.centerCropScale(-10, 1920, 720, 1280), 0f)
    }

    @Test
    fun portraitBuffer_swapsLandscapeCameraSize() {
        assertEquals(VideoSize(720, 1280), VideoPreviewTransform.portraitBuffer(1280, 720))
        assertEquals(VideoSize(540, 960), VideoPreviewTransform.portraitBuffer(960, 540))
        assertEquals(VideoSize(1080, 1920), VideoPreviewTransform.portraitBuffer(1920, 1080))
        // 이미 세로로 들어와도 그대로
        assertEquals(VideoSize(720, 1280), VideoPreviewTransform.portraitBuffer(720, 1280))
    }
}
