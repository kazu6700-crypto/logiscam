package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** v0.4.2 스탬프 기본값(날짜·시간·현재 위치) — 위치 포맷·폴백·워터마크/PDF 일관성 테스트. */
class LocationFormatterTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private val millis = ZonedDateTime.of(2026, 12, 28, 9, 15, 30, 0, zone).toInstant().toEpochMilli()
    private val icheon = Coordinates(37.2726, 127.4905)

    @Test
    fun shortAddress_buildsShortKoreanAdministrativeName() {
        assertEquals("경기 이천시 백사면", LocationFormatter.shortAddress("경기도", "이천시", "백사면"))
        assertEquals("서울 강남구 역삼동", LocationFormatter.shortAddress("서울특별시", "강남구", "역삼동"))
        assertEquals("부산 해운대구 우동", LocationFormatter.shortAddress("부산광역시", "해운대구", "우동"))
        assertEquals("제주 제주시", LocationFormatter.shortAddress("제주특별자치도", "제주시", null))
        // 최대 3조각, 빈 값·중복은 건너뜁니다.
        assertEquals("경기 이천시 백사면", LocationFormatter.shortAddress("경기도", "이천시", "백사면", "이여로 204"))
        assertEquals("경기 이천시", LocationFormatter.shortAddress("경기도", "이천시", " ", "이천시"))
        assertNull(LocationFormatter.shortAddress(null, " ", ""))
    }

    @Test
    fun coordinatesText_formatsTwoDecimalsAndRejectsNullIsland() {
        assertEquals("37.27, 127.49", LocationFormatter.coordinatesText(37.2726, 127.4905))
        assertNull(LocationFormatter.coordinatesText(0.0, 0.0))
        assertNull(LocationFormatter.coordinatesText(95.0, 127.0))
    }

    @Test
    fun displayText_prefersAddressThenCoordinatesThenLocating() {
        assertEquals(
            "경기 이천시 백사면",
            LocationFormatter.displayText(true, "경기 이천시 백사면", icheon, AppLanguage.KOREAN)
        )
        assertEquals(
            "37.27, 127.49",
            LocationFormatter.displayText(true, null, icheon, AppLanguage.KOREAN)
        )
        assertEquals("위치 확인 중", LocationFormatter.displayText(true, null, null, AppLanguage.KOREAN))
        assertEquals("Locating…", LocationFormatter.displayText(true, null, null, AppLanguage.ENGLISH))
    }

    @Test
    fun displayText_withoutPermissionSaysPermissionNeededButNeverBlocks() {
        assertEquals(
            "위치 권한 필요",
            LocationFormatter.displayText(false, "경기 이천시 백사면", icheon, AppLanguage.KOREAN)
        )
        assertEquals(
            "Location permission needed",
            LocationFormatter.displayText(false, null, null, AppLanguage.ENGLISH)
        )
    }

    @Test
    fun watermarkLocationLine_usesLocationTextOrFallsBackToCoordinates() {
        val withLocation = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            coordinates = icheon,
            locationText = "경기 이천시 백사면"
        )
        assertEquals("위치 경기 이천시 백사면", WatermarkComposer.locationLine(withLocation, AppLanguage.KOREAN))
        assertEquals("Location 경기 이천시 백사면", WatermarkComposer.locationLine(withLocation, AppLanguage.ENGLISH))
        val lines = WatermarkComposer.lines(withLocation, AppLanguage.KOREAN)
        assertTrue(lines.contains("위치: 경기 이천시 백사면"))
        assertFalse(lines.any { it.contains("위도") })

        val fallback = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            coordinates = icheon
        )
        assertEquals(
            "위도 37.27260, 경도 127.49050",
            WatermarkComposer.locationLine(fallback, AppLanguage.KOREAN)
        )
    }

    @Test
    fun watermarkLocationLine_showsPermissionNeededAndLocatingTexts() {
        val denied = WatermarkData(
            template = WatermarkTemplate.WORK_DONE,
            capturedAtMillis = millis,
            zone = zone,
            locationText = LocationFormatter.displayText(false, null, null, AppLanguage.KOREAN)
        )
        assertEquals("위치 권한 필요", WatermarkComposer.locationLine(denied, AppLanguage.KOREAN))
        val locating = WatermarkData(
            template = WatermarkTemplate.WORK_DONE,
            capturedAtMillis = millis,
            zone = zone,
            locationText = LocationFormatter.displayText(true, null, null, AppLanguage.KOREAN)
        )
        assertEquals("위치 확인 중", WatermarkComposer.locationLine(locating, AppLanguage.KOREAN))
        val deniedEn = WatermarkData(
            template = WatermarkTemplate.WORK_DONE,
            capturedAtMillis = millis,
            zone = zone,
            locationText = LocationFormatter.displayText(false, null, null, AppLanguage.ENGLISH)
        )
        assertEquals("Location permission needed", WatermarkComposer.locationLine(deniedEn, AppLanguage.ENGLISH))
    }

    @Test
    fun defaultStamp_hasDateTimeAndLocationTogether() {
        val data = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            memo = "이상 없음",
            coordinates = icheon,
            locationText = "경기 이천시 백사면",
            timeSource = ClockSource.ANDROID_NETWORK
        )
        val lines = WatermarkComposer.lines(data, AppLanguage.KOREAN)
        // 기본 스탬프 = 날짜·시간 + 현재 위치.
        assertEquals("2026-12-28 09:15:30", lines[1])
        assertTrue(lines.contains("위치: 경기 이천시 백사면"))
    }

    @Test
    fun pdfCaptionAndSessionUseLocationTextConsistently() {
        val item = ExportItem(
            fileName = "LOGISCAM_20261228_091530.jpg",
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            siteName = "이천 보세창고 A동",
            memo = "이상 없음",
            coordinates = icheon,
            locationText = "경기 이천시 백사면",
            timeSource = TimeSource.NETWORK_VERIFIED
        )
        val caption = ExportPlan.captionLines(item, zone, AppLanguage.KOREAN)
        assertTrue(caption.contains("위치 경기 이천시 백사면"))
        assertFalse(caption.any { it.contains("위도") })
        assertTrue(caption.contains("현장 이천 보세창고 A동"))

        val session = ShotSession()
        val shot = session.add(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis,
            zone = zone,
            siteName = "이천 보세창고 A동",
            memo = "이상 없음",
            coordinates = icheon,
            locationText = "경기 이천시 백사면",
            timeSource = ClockSource.ANDROID_NETWORK
        )
        assertEquals("경기 이천시 백사면", shot.locationText)
        assertEquals("경기 이천시 백사면", shot.watermarkData().locationText)
        assertEquals("경기 이천시 백사면", shot.exportItem().locationText)
        assertTrue(ExportPlan.captionLines(shot.exportItem(), zone, AppLanguage.KOREAN).contains("위치 경기 이천시 백사면"))
    }
}
