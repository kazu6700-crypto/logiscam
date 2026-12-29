package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.3 뷰파인더 프레임(저장 사진과 같은 3:4) 계산 테스트. */
class PhotoFrameTest {

    @Test
    fun fit_fullWidthWhenHeightAllows() {
        // 갤럭시 A33 꼴(1080×2400): 상단바 146px, 하단 독 495px → 남는 높이 1759px
        val rect = PhotoFrame.fit(1080, 2400, 146, 495)
        assertEquals(1080, rect.width)
        assertEquals(1440, rect.height)
        assertEquals(0, rect.left)
        // 상단바 아래·하단 독 위 남는 공간의 가운데: 146 + (1759-1440)/2 = 305
        assertEquals(305, rect.top)
        assertEquals(1745, rect.bottom)
        assertTrue("bottom must stay above the dock top", rect.bottom <= 2400 - 495)
        assertEquals(0.75f, rect.aspectRatio, 0.001f)
        assertEquals(0.75f, PhotoFrame.ASPECT_RATIO, 0.0001f)
    }

    @Test
    fun fit_shrinksWidthOnShortScreens() {
        // 좁고 짧은 화면(360×640dp 꼴 720×1280px): 상단바 100, 하단 독 400 → 남는 높이 780px
        val rect = PhotoFrame.fit(720, 1280, 100, 400)
        assertEquals(780, rect.height)
        assertEquals(585, rect.width)
        assertEquals(67, rect.left) // (720-585)/2 = 67
        assertEquals(100, rect.top)
        assertEquals(880, rect.bottom) // 1280 - 400(하단 독)
        assertEquals(0.75f, rect.aspectRatio, 0.001f)
        assertTrue(rect.right <= 720)
    }

    @Test
    fun fit_neverOverlapsTopOrBottomInset() {
        val rect = PhotoFrame.fit(1152, 2340, 168, 528)
        assertTrue(rect.top >= 168)
        assertTrue(rect.bottom <= 2340 - 528)
        assertTrue(rect.left >= 0 && rect.right <= 1152)
        assertEquals(0.75f, rect.aspectRatio, 0.001f)
        // 384×780dp(xxhdpi) 화면: 남는 높이 1644px, 폭 1152 → 1152×1536
        assertEquals(1152, rect.width)
        assertEquals(1536, rect.height)
        assertEquals(168 + (1644 - 1536) / 2, rect.top)
    }

    @Test
    fun fit_handlesDegenerateInputsSafely() {
        assertEquals(PhotoFrame.Rect(0, 0, 0, 0), PhotoFrame.fit(0, 100, 10, 10))
        assertEquals(PhotoFrame.Rect(0, 0, 0, 0), PhotoFrame.fit(100, -5, 10, 10))
        // 남는 높이가 없으면 빈 프레임(음수 크기를 돌려주지 않음)
        val none = PhotoFrame.fit(100, 100, 60, 60)
        assertTrue(none.isEmpty)
        // 비정상 비율이면 기본 3:4로 돌아갑니다.
        val fallback = PhotoFrame.fit(600, 1000, 0, 0, aspectRatio = 0f)
        assertEquals(600, fallback.width)
        assertEquals(800, fallback.height)
    }

    @Test
    fun fit_customLandscapeAspectStillCenters() {
        // 4:3 가로(1.333…) 프레임도 같은 규칙으로 계산합니다.
        val rect = PhotoFrame.fit(1000, 600, 50, 50, aspectRatio = 4f / 3f)
        assertEquals(500, rect.height)
        assertEquals(667, rect.width)
        assertEquals(50, rect.top)
        assertTrue(rect.left >= 0 && rect.right <= 1000)
    }
}
