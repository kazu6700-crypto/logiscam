package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** v0.4.0 워터마크 v1(ui_benchmark_v1.md §5.9) 문구·비율 테스트. */
class WatermarkV1Test {

    private val zone = ZoneId.of("Asia/Seoul")
    private val millis = ZonedDateTime.of(2026, 12, 27, 17, 42, 14, 0, zone).toInstant().toEpochMilli()

    private fun data(
        template: WatermarkTemplate = WatermarkTemplate.INBOUND_CHECK,
        source: ClockSource? = ClockSource.ANDROID_NETWORK,
        wallChanged: Boolean = false,
        deviceDisagrees: Boolean = false,
        site: String? = "이천 보세창고 A동",
        memo: String? = "박스 3개 적재 완료"
    ) = WatermarkData(
        template = template,
        capturedAtMillis = millis,
        zone = zone,
        siteName = site,
        memo = memo,
        timeSource = source,
        wallClockChanged = wallChanged,
        deviceClockDisagrees = deviceDisagrees
    )

    @Test
    fun timeText_showsSecondsOnlyForInboundAndDefect() {
        assertEquals("17:42:14", WatermarkComposer.timeText(millis, zone, WatermarkTemplate.INBOUND_CHECK.showsSeconds))
        assertEquals("17:42:14", WatermarkComposer.timeText(millis, zone, WatermarkTemplate.DEFECT.showsSeconds))
        assertEquals("17:42", WatermarkComposer.timeText(millis, zone, WatermarkTemplate.WORK_DONE.showsSeconds))
    }

    @Test
    fun dateText_isIsoDateNextToTime() {
        assertEquals("2026-12-27", WatermarkComposer.dateText(millis, zone))
    }

    @Test
    fun siteAndMemoLines_havePrefixAndSkipBlank() {
        val d = data()
        assertEquals("현장 이천 보세창고 A동", WatermarkComposer.siteLine(d, AppLanguage.KOREAN))
        assertEquals("메모 박스 3개 적재 완료", WatermarkComposer.memoLine(d, AppLanguage.KOREAN))
        assertEquals("Site 이천 보세창고 A동", WatermarkComposer.siteLine(d, AppLanguage.ENGLISH))
        assertEquals("Memo 박스 3개 적재 완료", WatermarkComposer.memoLine(d, AppLanguage.ENGLISH))
        assertNull(WatermarkComposer.siteLine(data(site = "  "), AppLanguage.KOREAN))
        assertNull(WatermarkComposer.memoLine(data(memo = null), AppLanguage.KOREAN))
    }

    @Test
    fun trustLine_textFollowsTrustAndColorGrade() {
        val verified = WatermarkComposer.trustLine(data(source = ClockSource.ANDROID_NETWORK), AppLanguage.KOREAN)!!
        assertEquals("● 시간 기준 · 네트워크 확인", verified.text)
        assertEquals(TimeTrust.VERIFIED, verified.trust)

        val unverified = WatermarkComposer.trustLine(data(source = ClockSource.DEVICE_OFFLINE), AppLanguage.KOREAN)!!
        assertEquals("● 시간 기준 · 기기 시계", unverified.text)
        assertEquals(TimeTrust.UNVERIFIED, unverified.trust)

        val changed = WatermarkComposer.trustLine(data(wallChanged = true), AppLanguage.KOREAN)!!
        assertEquals("● 시간 기준 · 시계 변경 감지", changed.text)
        assertEquals(TimeTrust.WARNING, changed.trust)

        val en = WatermarkComposer.trustLine(data(source = ClockSource.DEVICE_NETWORK_UNAVAILABLE), AppLanguage.ENGLISH)!!
        assertEquals("● Time · device clock", en.text)

        assertNull(WatermarkComposer.trustLine(data(source = null), AppLanguage.KOREAN))
    }

    @Test
    fun layoutRatios_matchConfirmedSpec_forFullPhotoWidth() {
        // 1080px 폭 사진 기준 §5.9 환산 예시
        assertEquals(56.16f, WatermarkLayout.timeSize(1080f), 0.05f)
        assertEquals(28.08f, WatermarkLayout.dateSize(1080f), 0.05f)
        assertEquals(25.92f, WatermarkLayout.titleSize(1080f), 0.05f)
        assertEquals(27.0f, WatermarkLayout.bodySize(1080f), 0.05f)
        assertEquals(23.76f, WatermarkLayout.trustSize(1080f), 0.05f)
        assertEquals(4f, WatermarkLayout.barWidth(1080f), 0.01f)
        assertEquals(37.8f, WatermarkLayout.marginX(1080f), 0.05f)
        assertEquals(37.8f, WatermarkLayout.marginY(1080f), 0.05f)
        // 글자 블록 최대 폭은 사진 폭의 62% 안에 들어갑니다.
        assertTrue(WatermarkLayout.maxTextWidth(1080f) < 1080f * WatermarkLayout.MAX_WIDTH_RATIO)
        assertTrue(WatermarkLayout.maxTextWidth(1080f) > 1080f * 0.55f)
    }

    @Test
    fun layoutRatios_keepProportionOnPreviewWidth() {
        // 미리보기 폭이 달라도 비율은 같습니다(WYSIWYG).
        val small = WatermarkLayout.timeSize(392f)
        val large = WatermarkLayout.timeSize(1080f)
        assertEquals(small / 392f, large / 1080f, 1e-4f)
        // 작은 폭에서도 세로바는 최소 2px
        assertTrue(WatermarkLayout.barWidth(300f) >= 2f)
    }
}
