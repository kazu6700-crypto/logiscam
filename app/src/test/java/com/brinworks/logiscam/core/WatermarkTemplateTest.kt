package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** core/WatermarkTemplate.kt 단위 테스트(10케이스). */
class WatermarkTemplateTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private val millis = ZonedDateTime.of(2026, 12, 24, 17, 43, 5, 0, zone).toInstant().toEpochMilli()

    @Test
    fun fromId_roundTripsAllTemplatesAndFallsBackToInbound() {
        WatermarkTemplate.entries.forEach { assertEquals(it, WatermarkTemplate.fromId(it.id)) }
        assertEquals(WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.fromId(null))
        assertEquals(WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.fromId("unknown"))
    }

    @Test
    fun titles_matchLanguage() {
        assertEquals("입고검수", WatermarkTemplate.INBOUND_CHECK.title(AppLanguage.KOREAN))
        assertEquals("작업완료", WatermarkTemplate.WORK_DONE.title(AppLanguage.KOREAN))
        assertEquals("불량기록", WatermarkTemplate.DEFECT.title(AppLanguage.KOREAN))
        assertEquals("Inbound check", WatermarkTemplate.INBOUND_CHECK.title(AppLanguage.ENGLISH))
        assertEquals("Work done", WatermarkTemplate.WORK_DONE.title(AppLanguage.ENGLISH))
        assertEquals("Defect log", WatermarkTemplate.DEFECT.title(AppLanguage.ENGLISH))
    }

    @Test
    fun defaultMemo_matchesTemplateAndLanguage() {
        assertEquals("이상 없음", WatermarkTemplate.INBOUND_CHECK.defaultMemo(AppLanguage.KOREAN))
        assertEquals("No issues", WatermarkTemplate.INBOUND_CHECK.defaultMemo(AppLanguage.ENGLISH))
        assertEquals("", WatermarkTemplate.WORK_DONE.defaultMemo(AppLanguage.KOREAN))
        assertEquals("", WatermarkTemplate.WORK_DONE.defaultMemo(AppLanguage.ENGLISH))
        assertEquals("파손 흠집 확인", WatermarkTemplate.DEFECT.defaultMemo(AppLanguage.KOREAN))
        assertEquals("Damaged or scratched", WatermarkTemplate.DEFECT.defaultMemo(AppLanguage.ENGLISH))
    }

    @Test
    fun showsSeconds_dependsOnTemplate() {
        assertTrue(WatermarkTemplate.INBOUND_CHECK.showsSeconds)
        assertFalse(WatermarkTemplate.WORK_DONE.showsSeconds)
        assertTrue(WatermarkTemplate.DEFECT.showsSeconds)

        val inbound = WatermarkComposer.lines(data(WatermarkTemplate.INBOUND_CHECK), AppLanguage.KOREAN)
        assertEquals("2026-12-24 17:43:05", inbound[1])
        val workDone = WatermarkComposer.lines(data(WatermarkTemplate.WORK_DONE), AppLanguage.KOREAN)
        assertEquals("2026-12-24 17:43", workDone[1])
    }

    @Test
    fun composer_putsTitleFirstThenFieldsInWatermarkFieldOrder() {
        val data = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            siteName = "3센터",
            memo = "이상 없음",
            coordinates = Coordinates(37.5665, 126.978),
            hasLogo = true,
            timeSource = ClockSource.ANDROID_NETWORK,
            deviceClockDisagrees = true
        )
        assertEquals(
            listOf(
                "입고검수",
                "2026-12-24 17:43:05",
                "현장: 3센터",
                "메모: 이상 없음",
                "위도 37.56650, 경도 126.97800",
                "시간 기준: 네트워크 기준(OS) · 기기 시계와 차이 있음"
            ),
            WatermarkComposer.lines(data, AppLanguage.KOREAN)
        )
        assertEquals(
            listOf(
                WatermarkField.DATE_TIME,
                WatermarkField.SITE,
                WatermarkField.MEMO,
                WatermarkField.COORDINATES,
                WatermarkField.TIME_SOURCE
            ),
            WatermarkField.entries.toList()
        )
    }

    @Test
    fun composer_omitsBlankAndMissingOptionalFields() {
        val data = WatermarkData(
            template = WatermarkTemplate.WORK_DONE,
            capturedAtMillis = millis,
            zone = zone,
            siteName = "   ",
            memo = "",
            coordinates = null,
            timeSource = null
        )
        assertEquals(
            listOf("작업완료", "2026-12-24 17:43"),
            WatermarkComposer.lines(data, AppLanguage.KOREAN)
        )
    }

    @Test
    fun coordinatesLine_alwaysWritesLatitudeThenLongitude() {
        val coords = Coordinates(37.5665, 126.978)
        assertEquals("위도 37.56650, 경도 126.97800", WatermarkComposer.coordinatesLine(coords, AppLanguage.KOREAN))
        assertEquals("Lat 37.56650, Lng 126.97800", WatermarkComposer.coordinatesLine(coords, AppLanguage.ENGLISH))
    }

    @Test
    fun coordinates_invalidOrNullIslandAreOmitted() {
        assertFalse(Coordinates(0.0, 0.0).isUsable)
        assertTrue(Coordinates(0.0, 0.0).isNullIsland)
        assertFalse(Coordinates(91.0, 10.0).isValid)
        assertFalse(Coordinates(37.0, 181.0).isValid)
        assertFalse(Coordinates(Double.NaN, 127.0).isValid)
        assertFalse(Coordinates(37.0, Double.POSITIVE_INFINITY).isValid)

        listOf(null, Coordinates(0.0, 0.0), Coordinates(-95.0, 127.0)).forEach { coords ->
            assertNull(WatermarkComposer.coordinatesLine(coords, AppLanguage.KOREAN))
        }
        val data = WatermarkData(
            template = WatermarkTemplate.DEFECT,
            capturedAtMillis = millis,
            zone = zone,
            coordinates = Coordinates(0.0, 0.0)
        )
        assertFalse(WatermarkComposer.lines(data, AppLanguage.KOREAN).any { it.contains("위도") })
    }

    @Test
    fun composer_appendsTimeSourceAndClockWarnings() {
        val offline = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            timeSource = ClockSource.DEVICE_OFFLINE,
            wallClockChanged = true
        )
        assertEquals(
            "시간 기준: 오프라인 · 기기 시간(미확인) · 기기 시계 변경 감지",
            WatermarkComposer.lines(offline, AppLanguage.KOREAN).last()
        )
        val unavailable = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            timeSource = ClockSource.DEVICE_NETWORK_UNAVAILABLE
        )
        assertEquals(
            "시간 기준: 기기 시간(네트워크 확인 불가)",
            WatermarkComposer.lines(unavailable, AppLanguage.KOREAN).last()
        )
        val english = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            timeSource = ClockSource.ANDROID_NETWORK
        )
        assertEquals(
            "Time: Network time (OS)",
            WatermarkComposer.lines(english, AppLanguage.ENGLISH).last()
        )
    }

    @Test
    fun composer_englishLabelsAndDateTimeFollowZone() {
        val utc = ZoneId.of("UTC")
        val data = WatermarkData(
            template = WatermarkTemplate.DEFECT,
            capturedAtMillis = millis,
            zone = utc,
            siteName = "Dock B",
            memo = "Damaged or scratched"
        )
        assertEquals(
            listOf(
                "Defect log",
                "2026-12-24 08:43:05",
                "Site: Dock B",
                "Memo: Damaged or scratched"
            ),
            WatermarkComposer.lines(data, AppLanguage.ENGLISH)
        )
        assertEquals("현장명", WatermarkField.SITE.label(AppLanguage.KOREAN))
        assertEquals("Site name", WatermarkField.SITE.label(AppLanguage.ENGLISH))
    }

    private fun data(template: WatermarkTemplate) = WatermarkData(
        template = template,
        capturedAtMillis = millis,
        zone = zone
    )
}
