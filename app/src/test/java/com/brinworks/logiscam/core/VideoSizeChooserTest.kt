package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.5.0 카메라 버퍼 크기 선택(화질 → 16:9 후보) 테스트. */
class VideoSizeChooserTest {

    private val phoneSizes = listOf(
        VideoSize(1920, 1080),
        VideoSize(1440, 1080),
        VideoSize(1280, 720),
        VideoSize(960, 540),
        VideoSize(640, 480),
        VideoSize(1920, 1440)
    )

    @Test
    fun choose_prefersSame16x9AspectAtLeastTargetThenSmallestArea() {
        assertEquals(VideoSize(960, 540), VideoSizeChooser.choose(phoneSizes, VideoQuality.P540))
        assertEquals(VideoSize(1280, 720), VideoSizeChooser.choose(phoneSizes, VideoQuality.P720))
        assertEquals(VideoSize(1920, 1080), VideoSizeChooser.choose(phoneSizes, VideoQuality.P1080))
    }

    @Test
    fun choose_normalizesSwappedPortraitCandidatesToLandscape() {
        val swapped = listOf(VideoSize(720, 1280), VideoSize(540, 960), VideoSize(1080, 1920))
        assertEquals(VideoSize(1280, 720), VideoSizeChooser.choose(swapped, VideoQuality.P720))
        assertEquals(VideoSize(1920, 1080), VideoSizeChooser.choose(swapped, VideoQuality.P1080))
    }

    @Test
    fun choose_fallsBackToLargestSixteenNineWhenNoneReachTarget() {
        val small = listOf(VideoSize(1280, 720), VideoSize(960, 540), VideoSize(800, 600))
        assertEquals(VideoSize(1280, 720), VideoSizeChooser.choose(small, VideoQuality.P1080))
    }

    @Test
    fun choose_acceptsNear16x9SizesLike1920x1088() {
        val near = listOf(VideoSize(1920, 1088), VideoSize(1280, 720))
        assertEquals(VideoSize(1920, 1088), VideoSizeChooser.choose(near, VideoQuality.P1080))
        assertEquals(VideoSize(1280, 720), VideoSizeChooser.choose(near, VideoQuality.P720))
    }

    @Test
    fun choose_without16x9_usesClosestAspectThenClosestLongSide() {
        val fourThree = listOf(VideoSize(640, 480), VideoSize(1600, 1200), VideoSize(1280, 960))
        assertEquals(VideoSize(1280, 960), VideoSizeChooser.choose(fourThree, VideoQuality.P720))
        val mixed = listOf(VideoSize(640, 480), VideoSize(1024, 768), VideoSize(800, 600))
        assertEquals(VideoSize(1024, 768), VideoSizeChooser.choose(mixed, VideoQuality.P1080))
    }

    @Test
    fun choose_emptyCandidates_returnsTargetLandscapeSize() {
        assertEquals(VideoSize(1280, 720), VideoSizeChooser.choose(emptyList(), VideoQuality.P720))
        assertEquals(VideoSize(960, 540), VideoSizeChooser.choose(listOf(VideoSize(0, 0)), VideoQuality.P540))
    }
}
