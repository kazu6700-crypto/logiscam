package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** v0.4.4 워터마크(메모 위 · 큰 시계 + 파란 세로바 + 날짜/요일 아래) 문구·비율 테스트. */
class WatermarkV1Test {

    private val zone = ZoneId.of("Asia/Seoul")
    private val millis = ZonedDateTime.of(2026, 12, 27, 17, 42, 14, 0, zone).toInstant().toEpochMilli()

    private fun data(
        template: WatermarkTemplate = WatermarkTemplate.INBOUND_CHECK,
        source: ClockSource? = ClockSource.ANDROID_NETWORK,
        wallChanged: Boolean = false,
        deviceDisagrees: Boolean = false,
        site: String? = "이천 보세창고 A동",
        memo: String? = "박스 3개 적재 완료",
        stampSize: StampSize = StampSize.DEFAULT,
        address: String? = "경기도 이천시 백사면 도림리",
        latitude: Double? = null,
        longitude: Double? = null
    ) = WatermarkData(
        template = template,
        capturedAtMillis = millis,
        zone = zone,
        siteName = site,
        memo = memo,
        timeSource = source,
        wallClockChanged = wallChanged,
        deviceClockDisagrees = deviceDisagrees,
        stampSize = stampSize,
        address = address,
        latitude = latitude,
        longitude = longitude
    )

    @Test
    fun timeText_hasNoSeconds() {
        assertEquals("17:42", WatermarkComposer.timeText(millis, zone))
    }

    @Test
    fun dateText_isDottedDate() {
        assertEquals("2026.12.27", WatermarkComposer.dateText(millis, zone))
    }

    @Test
    fun weekdayText_followsLanguageAndDate() {
        assertEquals("일요일", WatermarkComposer.weekdayText(millis, zone, AppLanguage.KOREAN))
        assertEquals("일", WatermarkComposer.weekdayShortText(millis, zone, AppLanguage.KOREAN))
        assertEquals("Sunday", WatermarkComposer.weekdayText(millis, zone, AppLanguage.ENGLISH))
        assertEquals("Sun", WatermarkComposer.weekdayShortText(millis, zone, AppLanguage.ENGLISH))

        // 2026-12-28 월요일 10:28 — 대표님이 요청한 예시 형식
        val monday = ZonedDateTime.of(2026, 12, 28, 10, 28, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("2026.12.28 (월) 10:28", WatermarkComposer.dateTimeText(monday, zone, AppLanguage.KOREAN))
        assertEquals("2026.12.28 (Mon) 10:28", WatermarkComposer.dateTimeText(monday, zone, AppLanguage.ENGLISH))
    }

    @Test
    fun dateTimeText_neverDropsWeekdayForAllSevenDays() {
        val names = listOf("월", "화", "수", "목", "금", "토", "일")
        val start = ZonedDateTime.of(2026, 12, 28, 9, 5, 0, 0, zone) // 월요일
        for (offset in 0..6) {
            val t = start.plusDays(offset.toLong()).toInstant().toEpochMilli()
            val text = WatermarkComposer.dateTimeText(t, zone, AppLanguage.KOREAN)
            assertTrue("weekday missing in $text", text.contains("(${names[offset]})"))
            assertTrue(text.matches(Regex("\\d{4}\\.\\d{2}\\.\\d{2} \\([월화수목금토일]\\) \\d{2}:\\d{2}")))
        }
    }

    @Test
    fun memoLine_isRawTopTextAndSkipsBlank() {
        val d = data()
        assertEquals("박스 3개 적재 완료", WatermarkComposer.memoLine(d))
        assertNull(WatermarkComposer.memoLine(data(memo = null)))
        assertNull(WatermarkComposer.memoLine(data(memo = "   ")))
        // v0.4.4: 기본 메모 "이상 없음"은 자동으로 채우지 않습니다.
        val empty = WatermarkData(WatermarkTemplate.INBOUND_CHECK, millis, zone)
        assertNull(WatermarkComposer.memoLine(empty))
    }

    @Test
    fun siteLine_hasPrefixAndSkipsBlank() {
        val d = data()
        assertEquals("현장 이천 보세창고 A동", WatermarkComposer.siteLine(d, AppLanguage.KOREAN))
        assertEquals("Site 이천 보세창고 A동", WatermarkComposer.siteLine(d, AppLanguage.ENGLISH))
        assertNull(WatermarkComposer.siteLine(data(site = "  "), AppLanguage.KOREAN))
    }

    @Test
    fun lines_orderIsMemoThenDateTimeThenSiteThenAddress() {
        val lines = WatermarkComposer.lines(data(), AppLanguage.KOREAN)
        assertEquals("박스 3개 적재 완료", lines[0])
        assertEquals("2026.12.27 (일) 17:42", lines[1])
        assertEquals("현장 이천 보세창고 A동", lines[2])
        // v0.5.2: 예전 초록색 "● 시간 기준 · …" 줄 자리에 주소가 들어갑니다.
        assertEquals("경기도 이천시 백사면 도림리", lines[3])
        // 템플릿 이름은 워터마크에 찍히지 않습니다(PDF·파일 이름에만 쓰임).
        assertTrue(lines.none { it == "입고검수" })
    }

    @Test
    fun stampLines_noLongerContainTimeSourceDotOrLabel() {
        // 네트워크 기준·오프라인·시계 변경 어느 경우에도 스탬프 줄에는 시간 기준 문구가 없습니다.
        val cases = listOf(
            data(source = ClockSource.ANDROID_NETWORK),
            data(source = ClockSource.DEVICE_OFFLINE, wallChanged = true),
            data(source = ClockSource.DEVICE_NETWORK_UNAVAILABLE, deviceDisagrees = true),
            data(source = null)
        )
        for (d in cases) {
            for (language in AppLanguage.entries) {
                val lines = WatermarkComposer.lines(d, language)
                assertTrue("time source leaked: $lines", lines.none { it.contains("시간 기준") || it.contains("Time") || it.startsWith("●") })
                assertTrue(lines.none { it.contains("네트워크") || it.contains("network") || it.contains("시계") })
            }
        }
        // 시간 출처 데이터 자체는 보고서용으로 남아 있습니다(timeSourceLine).
        assertTrue(WatermarkComposer.timeSourceLine(data(source = ClockSource.ANDROID_NETWORK), AppLanguage.KOREAN)!!.startsWith("시간 기준:"))
    }

    @Test
    fun locationLine_prefersAddressThenCoordinateFallbackThenNull() {
        assertEquals("경기도 이천시 백사면 도림리", WatermarkComposer.locationLine(data(), AppLanguage.KOREAN))
        // 주소가 없으면 위경도 폴백
        val coord = data(address = null, latitude = 37.40712, longitude = 127.53959)
        assertEquals("위도 37.40712, 경도 127.53959", WatermarkComposer.locationLine(coord, AppLanguage.KOREAN))
        assertEquals("Lat 37.40712, Lon 127.53959", WatermarkComposer.locationLine(coord, AppLanguage.ENGLISH))
        // 주소·좌표 둘 다 없으면 줄이 없습니다(빈 줄·점 없음).
        assertNull(WatermarkComposer.locationLine(data(address = null), AppLanguage.KOREAN))
        // 빈 문자열 주소도 없는 것으로 봅니다.
        assertEquals("위도 37.40712, 경도 127.53959", WatermarkComposer.locationLine(data(address = "  ", latitude = 37.40712, longitude = 127.53959), AppLanguage.KOREAN))
    }

    @Test
    fun layoutRatios_areMuchLargerThanV040() {
        // v0.4.4 기본(보통) — 1080px 폭 사진 기준
        assertEquals(64.8f, WatermarkLayout.memoSize(1080f), 0.05f)
        assertEquals(124.2f, WatermarkLayout.timeSize(1080f), 0.05f)
        assertEquals(51.84f, WatermarkLayout.dateSize(1080f), 0.05f)
        assertEquals(32.4f, WatermarkLayout.bodySize(1080f), 0.05f)
        assertEquals(32.4f, WatermarkLayout.addressSize(1080f), 0.05f)
        assertEquals(5.4f, WatermarkLayout.barWidth(1080f), 0.01f)
        assertEquals(37.8f, WatermarkLayout.marginX(1080f), 0.05f)
        assertEquals(37.8f, WatermarkLayout.marginY(1080f), 0.05f)
        // v0.4.0의 날짜 2.6% W(28px)보다 1.8배 이상, 시각 5.2% W(56px)보다 2배 이상 큽니다.
        assertTrue(WatermarkLayout.dateSize(1080f) > 1080f * 0.026f * 1.7f)
        assertTrue(WatermarkLayout.timeSize(1080f) > 1080f * 0.052f * 2f)
        // 글자 블록 최대 폭은 사진 폭의 90% 안에 들어가고, 좌측 여백을 뺀 가용 폭입니다.
        assertEquals(1080f * 0.90f - 37.8f, WatermarkLayout.maxTextWidth(1080f), 0.05f)
        assertTrue(WatermarkLayout.maxTextWidth(1080f) <= 1080f * WatermarkLayout.MAX_WIDTH_RATIO)
    }

    @Test
    fun layoutRatios_scaleWithStampSizeAndPreviewWidth() {
        val small = WatermarkLayout.timeSize(392f)
        val large = WatermarkLayout.timeSize(1080f)
        assertEquals(small / 392f, large / 1080f, 1e-4f)
        // 작은 폭에서도 세로바는 최소 2px
        assertTrue(WatermarkLayout.barWidth(300f) >= 2f)

        // 5단계 배율이 글자 크기에 그대로 곱해집니다.
        StampSize.entries.forEach { size ->
            assertEquals(
                WatermarkLayout.timeSize(1080f, size.scale),
                WatermarkLayout.timeSize(1080f) * size.scale,
                0.05f
            )
        }
        assertEquals(
            WatermarkLayout.timeSize(1080f, StampSize.MEDIUM.scale),
            WatermarkLayout.timeSize(1080f),
            0.001f
        )
    }
}
