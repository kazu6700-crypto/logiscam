package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** core/WatermarkTemplate.kt 단위 테스트(v0.4.4: 위치 제거·요일 포함·메모 선택 항목). */
class WatermarkTemplateTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private val millis = ZonedDateTime.of(2026, 12, 24, 17, 43, 5, 0, zone).toInstant().toEpochMilli() // 목요일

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
    fun composer_putsMemoFirstThenFieldsInWatermarkFieldOrder() {
        val data = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            siteName = "3센터",
            memo = "입구 검수 완료",
            hasLogo = true,
            timeSource = ClockSource.ANDROID_NETWORK,
            deviceClockDisagrees = true,
            address = "경기도 이천시 백사면 도림리"
        )
        assertEquals(
            listOf(
                "입구 검수 완료",
                "2026.12.24 (목) 17:43",
                "현장 3센터",
                "경기도 이천시 백사면 도림리"
            ),
            WatermarkComposer.lines(data, AppLanguage.KOREAN)
        )
        assertEquals(
            listOf(
                WatermarkField.MEMO,
                WatermarkField.DATE_TIME,
                WatermarkField.SITE,
                WatermarkField.ADDRESS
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
            timeSource = null
        )
        // 메모가 비어 있으면 날짜·시간·요일 한 줄만 남습니다(템플릿 이름도 찍지 않음).
        assertEquals(
            listOf("2026.12.24 (목) 17:43"),
            WatermarkComposer.lines(data, AppLanguage.KOREAN)
        )
    }

    @Test
    fun composer_showsAddressOnStampInsteadOfTimeSource() {
        val data = WatermarkData(
            template = WatermarkTemplate.DEFECT,
            capturedAtMillis = millis,
            zone = zone,
            memo = "파손",
            siteName = "3센터",
            timeSource = ClockSource.ANDROID_NETWORK,
            address = "경기도 이천시 백사면 도림리"
        )
        val lines = WatermarkComposer.lines(data, AppLanguage.KOREAN)
        assertEquals("경기도 이천시 백사면 도림리", lines.last())
        assertFalse(lines.any { it.contains("시간 기준") || it.contains("●") || it.contains("네트워크") })
        // 주소가 없으면 위경도 폴백, 그것도 없으면 주소 줄 자체가 없습니다.
        val coordOnly = data.copy(address = null, latitude = 37.40712, longitude = 127.53959)
        assertEquals("위도 37.40712, 경도 127.53959", WatermarkComposer.lines(coordOnly, AppLanguage.KOREAN).last())
        val noLocation = data.copy(address = null)
        assertFalse(WatermarkComposer.lines(noLocation, AppLanguage.KOREAN).any { it.contains("시간 기준") || it.contains("위도") })
    }

    @Test
    fun composer_neverPrintsTimeSourceOrClockWarningsOnStamp() {
        val offline = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            timeSource = ClockSource.DEVICE_OFFLINE,
            wallClockChanged = true
        )
        assertEquals(listOf("2026.12.24 (목) 17:43"), WatermarkComposer.lines(offline, AppLanguage.KOREAN))
        // 시계 경고 데이터는 내부/보고서용으로 남습니다.
        assertEquals(
            "시간 기준: 오프라인 · 기기 시간(미확인) · 기기 시계 변경 감지",
            WatermarkComposer.timeSourceLine(offline, AppLanguage.KOREAN)
        )
        val unavailable = offline.copy(timeSource = ClockSource.DEVICE_NETWORK_UNAVAILABLE, wallClockChanged = false)
        assertEquals(
            "시간 기준: 기기 시간(네트워크 확인 불가)",
            WatermarkComposer.timeSourceLine(unavailable, AppLanguage.KOREAN)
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
                "Damaged or scratched",
                "2026.12.24 (Thu) 08:43",
                "Site Dock B"
            ),
            WatermarkComposer.lines(data, AppLanguage.ENGLISH)
        )
        assertEquals("현장명", WatermarkField.SITE.label(AppLanguage.KOREAN))
        assertEquals("Site name", WatermarkField.SITE.label(AppLanguage.ENGLISH))
        assertEquals("메모", WatermarkField.MEMO.label(AppLanguage.KOREAN))
        assertEquals("Memo", WatermarkField.MEMO.label(AppLanguage.ENGLISH))
        assertEquals("주소", WatermarkField.ADDRESS.label(AppLanguage.KOREAN))
        assertEquals("Address", WatermarkField.ADDRESS.label(AppLanguage.ENGLISH))
    }

    @Test
    fun dateTimeText_usesDottedDateWithoutSeconds() {
        assertEquals("2026.12.24 (목) 17:43", WatermarkComposer.dateTimeText(millis, zone, AppLanguage.KOREAN))
        assertEquals("2026.12.24 (Thu) 17:43", WatermarkComposer.dateTimeText(millis, zone, AppLanguage.ENGLISH))
        assertTrue(!WatermarkComposer.dateTimeText(millis, zone, AppLanguage.KOREAN).contains(":05"))
    }
}
