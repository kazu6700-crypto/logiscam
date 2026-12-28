package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.0 동영상 화질 3단계 enum·해상도·비트레이트 계산 테스트. */
class VideoQualityTest {

    @Test
    fun qualities_areThreeStepsFrom540To1080() {
        assertEquals(listOf("540P", "720P", "1080P"), VideoQuality.entries.map { it.label })
        assertEquals(VideoQuality.P720, VideoQuality.DEFAULT)
    }

    @Test
    fun portraitAndLandscapeSizes_matchEachQuality() {
        assertEquals(VideoSize(540, 960), VideoQuality.P540.portraitSize())
        assertEquals(VideoSize(720, 1280), VideoQuality.P720.portraitSize())
        assertEquals(VideoSize(1080, 1920), VideoQuality.P1080.portraitSize())

        assertEquals(VideoSize(960, 540), VideoQuality.P540.landscapeSize())
        assertEquals(VideoSize(1280, 720), VideoQuality.P720.landscapeSize())
        assertEquals(VideoSize(1920, 1080), VideoQuality.P1080.landscapeSize())

        // 세로 프레임과 가로 카메라 크기는 같은 9:16 비율의 회전쌍입니다.
        VideoQuality.entries.forEach { q ->
            assertEquals(16f / 9f, q.portraitSize().aspectRatio, 0.001f)
            assertEquals(16f / 9f, q.landscapeSize().aspectRatio, 0.001f)
            assertEquals(q.longSide, q.portraitSize().height)
            assertEquals(q.shortSide, q.portraitSize().width)
            assertEquals(q.portraitSize(), q.size(portrait = true))
            assertEquals(q.landscapeSize(), q.size(portrait = false))
        }
    }

    @Test
    fun bitrate_staysFlatFor9x16FramesAndRisesWithQuality() {
        // 가로 1920x1080, 세로 1080x1920 모두 픽셀 수는 같습니다.
        assertEquals(VideoQuality.P540.portraitSize().area, VideoQuality.P540.landscapeSize().area)
        assertEquals(VideoQuality.P720.portraitSize().area, VideoQuality.P720.landscapeSize().area)
        assertEquals(VideoQuality.P1080.portraitSize().area, VideoQuality.P1080.landscapeSize().area)

        assertTrue(VideoQuality.P540.bitrate < VideoQuality.P720.bitrate)
        assertTrue(VideoQuality.P720.bitrate < VideoQuality.P1080.bitrate)
        assertEquals(30, VideoQuality.FPS)
    }

    @Test
    fun fromNameAndLabel_fallBackTo720p() {
        assertEquals(VideoQuality.P1080, VideoQuality.fromName("P1080"))
        assertEquals(VideoQuality.P540, VideoQuality.fromName("P540"))
        assertEquals(VideoQuality.DEFAULT, VideoQuality.fromName(null))
        assertEquals(VideoQuality.DEFAULT, VideoQuality.fromName("UNKNOWN"))
        assertEquals(VideoQuality.P540, VideoQuality.fromLabel("540p"))
        assertEquals(VideoQuality.P1080, VideoQuality.fromLabel(" 1080P "))
        assertEquals(VideoQuality.DEFAULT, VideoQuality.fromLabel("4K"))
        assertEquals("video_quality", VideoQuality.PREFS_KEY)
    }

    @Test
    fun next_cycles540To720To1080AndBack() {
        assertEquals(VideoQuality.P720, VideoQuality.next(VideoQuality.P540))
        assertEquals(VideoQuality.P1080, VideoQuality.next(VideoQuality.P720))
        assertEquals(VideoQuality.P540, VideoQuality.next(VideoQuality.P1080))
    }
}
