package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** v0.5.0 동영상 워터마크 텍스처 크기·비율·NDC 좌표와 스탬프 갱신 키 테스트. */
class WatermarkTextureLayoutTest {

    @Test
    fun textureSize_keepsFrameWidthAndUses62PercentOfWidthHeight() {
        // 720×1280: 텍스처 720×446, 프레임 맨 아래(834..1280)에 붙습니다.
        assertEquals(446, WatermarkTextureLayout.textureHeight(720, 1280))
        assertEquals(VideoSize(720, 446), WatermarkTextureLayout.textureSize(720, 1280))
        val region = WatermarkTextureLayout.region(720, 1280)
        assertEquals(0f, region.left, 0f)
        assertEquals(834f, region.top, 0f)
        assertEquals(720f, region.right, 0f)
        assertEquals(1280f, region.bottom, 0f)
        assertEquals(720f, region.width, 0f)
        assertEquals(446f, region.height, 0f)

        // 1080×1920: 텍스처 1080×670
        assertEquals(670, WatermarkTextureLayout.textureHeight(1080, 1920))
        assertEquals(335, WatermarkTextureLayout.textureHeight(540, 960))

        // 텍스처는 프레임 폭의 62% 높이로, 세 화질 모두 5단계 '아주 크게' 스탬프보다 넉넉합니다.
        VideoQuality.entries.forEach { q ->
            val size = q.portraitSize()
            val tex = WatermarkTextureLayout.textureSize(size.width, size.height)
            assertEquals(size.width, tex.width)
            assertTrue("texture height should be ~62% of frame width", kotlin.math.abs(tex.height - size.width * 0.62f) <= 1f)
            assertTrue("texture height must stay within frame", tex.height <= size.height)
            val ratio = tex.height.toFloat() / size.height
            assertEquals(0.62f * size.width / size.height, ratio, 0.002f)
        }
    }

    @Test
    fun textureHeight_handlesTinyOrInvalidFrames() {
        assertEquals(0, WatermarkTextureLayout.textureHeight(0, 1280))
        assertEquals(0, WatermarkTextureLayout.textureHeight(720, 0))
        assertEquals(0, WatermarkTextureLayout.textureHeight(-1, -1))
        assertEquals(VideoSize(0, 0), WatermarkTextureLayout.textureSize(0, 0))
        // 폭이 아주 큰(가로) 프레임처럼 비율이 뒤집혀도 프레임 높이를 넘지 않습니다.
        assertEquals(100, WatermarkTextureLayout.textureHeight(1000, 100))
    }

    @Test
    fun canvasTranslate_movesFullFrameWatermarkOntoBottomCrop() {
        // 720×1280 프레임, 텍스처 446px → 캔버스를 위로 834px 옮겨 그립니다.
        assertEquals(-834f, WatermarkTextureLayout.canvasTranslateY(1280, 446), 0f)
        assertEquals(-1250f, WatermarkTextureLayout.canvasTranslateY(1920, 670), 0f)
        assertEquals(0f, WatermarkTextureLayout.canvasTranslateY(1280, 1280), 0f)
    }

    @Test
    fun ndcCoordinates_placeTextureAtBottomOfFrame() {
        assertEquals(-1f, WatermarkTextureLayout.ndcBottom(), 0f)
        val top = WatermarkTextureLayout.ndcTop(1280, 446)
        assertEquals(-1f + 2f * 446f / 1280f, top, 1e-4f)
        assertTrue(top > -1f && top < 0f)
        // 텍스처가 프레임 전체 높이면 위 끝이 +1
        assertEquals(1f, WatermarkTextureLayout.ndcTop(1280, 1280), 1e-4f)
        assertEquals(1f, WatermarkTextureLayout.ndcTop(0, 0), 1e-4f)
    }

    @Test
    fun stampKey_changesOnlyWhenDisplayedStampChanges() {
        val zone = ZoneId.of("Asia/Seoul")
        val base = ZonedDateTime.of(2026, 12, 28, 10, 30, 5, 0, zone).toInstant().toEpochMilli()
        fun data(
            ms: Long,
            memo: String? = "입구 검수",
            site: String? = "이천 A동",
            size: StampSize = StampSize.DEFAULT,
            address: String? = "경기도 이천시 백사면 도림리"
        ) = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = ms,
            zone = zone,
            siteName = site,
            memo = memo,
            timeSource = ClockSource.ANDROID_NETWORK,
            stampSize = size,
            address = address
        )

        val key = WatermarkComposer.stampKey(data(base), AppLanguage.KOREAN)
        // 같은 분(10:30:05 → 10:30:59)은 초가 없으므로 같은 키입니다.
        assertEquals(key, WatermarkComposer.stampKey(data(base + 54_000L), AppLanguage.KOREAN))
        // 다음 분(10:31:00)은 키가 달라집니다.
        assertTrue(key != WatermarkComposer.stampKey(data(base + 55_000L), AppLanguage.KOREAN))
        // 메모·현장명·글자 크기·언어가 바뀌면 키가 달라집니다.
        assertTrue(key != WatermarkComposer.stampKey(data(base, memo = "다른 메모"), AppLanguage.KOREAN))
        assertTrue(key != WatermarkComposer.stampKey(data(base, site = "평택 B동"), AppLanguage.KOREAN))
        assertTrue(key != WatermarkComposer.stampKey(data(base, size = StampSize.LARGE), AppLanguage.KOREAN))
        assertTrue(key != WatermarkComposer.stampKey(data(base), AppLanguage.ENGLISH))
        // 날짜가 바뀌면(자정) 키가 달라집니다.
        val midnight = ZonedDateTime.of(2026, 12, 29, 0, 0, 1, 0, zone).toInstant().toEpochMilli()
        assertTrue(key != WatermarkComposer.stampKey(data(midnight), AppLanguage.KOREAN))
        // v0.5.2: 주소가 바뀌거나 생기면(위치 갱신) 스탬프를 다시 그리도록 키가 달라집니다.
        assertTrue(key != WatermarkComposer.stampKey(data(base, address = "서울특별시 강남구 역삼동"), AppLanguage.KOREAN))
        assertTrue(key != WatermarkComposer.stampKey(data(base, address = null), AppLanguage.KOREAN))
        // 시간 기준이 바뀌어도 스탬프에는 안 찍으므로 키가 같습니다.
        val offline = data(base).copy(timeSource = ClockSource.DEVICE_OFFLINE, wallClockChanged = true)
        assertEquals(key, WatermarkComposer.stampKey(offline, AppLanguage.KOREAN))
    }
}
