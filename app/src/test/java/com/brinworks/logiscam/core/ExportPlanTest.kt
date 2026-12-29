package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ExportPlanTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private val millis = ZonedDateTime.of(2026, 12, 24, 17, 43, 5, 0, zone).toInstant().toEpochMilli() // 목요일

    private fun item(
        fileName: String = "LOGISCAM_20261224_174305.jpg",
        template: WatermarkTemplate? = WatermarkTemplate.INBOUND_CHECK,
        siteName: String? = "3센터",
        memo: String? = "이상 없음",
        timeSource: TimeSource? = TimeSource.NETWORK_VERIFIED,
        number: Int = 1,
        measurement: PhotoMeasurement? = null,
        hasOriginal: Boolean = true,
        address: String? = null,
        latitude: Double? = null,
        longitude: Double? = null
    ) = ExportItem(
        fileName = fileName,
        template = template,
        capturedAtMillis = millis,
        siteName = siteName,
        memo = memo,
        timeSource = timeSource,
        number = number,
        measurement = measurement,
        hasOriginal = hasOriginal,
        address = address,
        latitude = latitude,
        longitude = longitude
    )

    @Test
    fun timestamp_andFileNames_followFixedPattern() {
        assertEquals("20261224_174305", ExportPlan.timestamp(millis, zone))
        assertEquals("LINCAM_20261224_174305.zip", ExportPlan.zipName(millis, zone))
        assertEquals("LINCAM_20261224_174305.pdf", ExportPlan.pdfName(millis, zone))
        // 기계용 ISO 형식은 그대로 두고, 화면·PDF용은 요일 포함·초 없음입니다.
        assertEquals("2026-12-24 17:43:05", ExportPlan.dateTimeText(millis, zone))
        assertEquals("2026.12.24 (목) 17:43", ExportPlan.displayDateTime(millis, zone, AppLanguage.KOREAN))
        assertEquals("2026.12.24 (Thu) 17:43", ExportPlan.displayDateTime(millis, zone, AppLanguage.ENGLISH))
    }

    @Test
    fun entryName_hasIndexTemplateIdAndTimestamp() {
        assertEquals(
            "01_inbound_check_20261224_174305.jpg",
            ExportPlan.entryName(1, item(), zone)
        )
        assertEquals(
            "10_defect_20261224_174305.jpg",
            ExportPlan.entryName(10, item(template = WatermarkTemplate.DEFECT), zone)
        )
    }

    @Test
    fun entryName_fallsBackToJpgForUnknownExtension() {
        val weird = item(fileName = "capture")
        assertEquals("02_inbound_check_20261224_174305.jpg", ExportPlan.entryName(2, weird, zone))
    }

    @Test
    fun csvCell_quotesOnlyWhenNeeded() {
        assertEquals("3센터", ExportPlan.csvCell("3센터"))
        assertEquals("\"파손, 흠집\"", ExportPlan.csvCell("파손, 흠집"))
        assertEquals("\"그는 \"\"확인\"\" 이라 했다\"", ExportPlan.csvCell("그는 \"확인\" 이라 했다"))
        assertEquals("\"두줄\n메모\"", ExportPlan.csvCell("두줄\n메모"))
    }

    @Test
    fun manifestCsv_hasBomKoreanHeaderWithoutLocationColumns() {
        val csv = ExportPlan.manifestCsv(
            listOf(
                item(memo = "이상 없음", timeSource = TimeSource.NETWORK_VERIFIED),
                item(
                    template = WatermarkTemplate.DEFECT,
                    memo = "파손, 흠집",
                    timeSource = TimeSource.DEVICE_UNVERIFIED
                )
            ),
            zone,
            AppLanguage.KOREAN
        )
        assertTrue(
            csv.startsWith(
                "\uFEFF번호,템플릿,촬영시각,시간 출처,현장명,메모,가로(mm),세로(mm),높이(mm),기준물,오차,주소\r\n"
            )
        )
        val rows = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(3, rows.size)
        assertEquals("1,입고검수,2026.12.24 (목) 17:43,네트워크 확인,3센터,이상 없음,,,,,,", rows[1])
        assertEquals("2,불량기록,2026.12.24 (목) 17:43,미확인 기기 시간,3센터,\"파손, 흠집\",,,,,,", rows[2])
        assertTrue(!csv.contains("위도") && !csv.contains("경도"))
    }

    @Test
    fun manifestCsv_englishHeaderIncludesTimeSource() {
        val csv = ExportPlan.manifestCsv(emptyList(), zone, AppLanguage.ENGLISH)
        assertTrue(
            csv.removePrefix("\uFEFF")
                .startsWith(
                    "No,Template,Captured at,Time source,Site,Memo,Width (mm),Depth (mm),Height (mm),Reference,Tolerance,Address\r\n"
                )
        )
    }

    @Test
    fun manifestCsv_englishDateTimeIncludesWeekdayShort() {
        val csv = ExportPlan.manifestCsv(listOf(item()), zone, AppLanguage.ENGLISH)
        val row = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")[1]
        assertEquals(
            "1,Inbound check,2026.12.24 (Thu) 17:43,Network verified,3센터,이상 없음,,,,,,",
            row
        )
    }

    @Test
    fun manifestCsv_unknownTimeSourceLeavesBlankCell() {
        val csv = ExportPlan.manifestCsv(listOf(item(timeSource = null)), zone, AppLanguage.KOREAN)
        val row = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")[1]
        assertEquals("1,입고검수,2026.12.24 (목) 17:43,,3센터,이상 없음,,,,,,", row)
    }

    @Test
    fun timeSource_labelsFollowLanguage() {
        assertEquals("네트워크 확인", TimeSource.NETWORK_VERIFIED.label(AppLanguage.KOREAN))
        assertEquals("Unverified device time", TimeSource.DEVICE_UNVERIFIED.label(AppLanguage.ENGLISH))
        assertEquals(TimeSource.CLOCK_CHANGED, TimeSource.fromId("clock_changed"))
        assertEquals(null, TimeSource.fromId("mystery"))
    }

    @Test
    fun captionLines_koreanStartWithNumberLineAndEndWithOriginalNote() {
        val lines = ExportPlan.captionLines(item(), zone, AppLanguage.KOREAN)
        assertEquals(
            listOf(
                "01 · 입고검수",
                "촬영 시각 2026.12.24 (목) 17:43",
                "현장 3센터",
                "메모 이상 없음",
                "시간 기준 네트워크 확인",
                "원본 사진 함께 보관"
            ),
            lines
        )
    }

    @Test
    fun captionLines_englishWarnOnClockChange() {
        val lines = ExportPlan.captionLines(
            item(timeSource = TimeSource.CLOCK_CHANGED, siteName = " ", memo = null),
            zone,
            AppLanguage.ENGLISH
        )
        assertEquals(
            listOf(
                "01 · Inbound check",
                "Captured at 2026.12.24 (Thu) 17:43",
                "Time source: Device clock changed warning",
                "Original photo kept"
            ),
            lines
        )
    }

    @Test
    fun captionLines_includeMeasurementValuesReferenceAndTolerance() {
        val measurement = PhotoMeasurement(
            widthMm = 470.0,
            depthMm = 314.0,
            heightMm = 280.0,
            reference = ReferenceType.A4
        )
        val lines = ExportPlan.captionLines(
            item(number = 3, measurement = measurement, hasOriginal = false, memo = null),
            zone,
            AppLanguage.KOREAN
        )
        assertEquals("03 · 사진 측정", lines.first())
        assertTrue(lines.contains("측정 가로 47.0 cm · 세로 31.4 cm · 높이 28.0 cm"))
        assertTrue(lines.contains("측정 기준물 A4 용지 210 × 297 mm · 오차 ±1~2cm"))
        assertEquals("시간 기준 네트워크 확인", lines[lines.size - 2])
        assertEquals("측정 결과 이미지만 보관", lines.last())

        val en = ExportPlan.captionLines(
            item(number = 3, measurement = measurement, hasOriginal = false, memo = null),
            zone,
            AppLanguage.ENGLISH
        )
        assertEquals("03 · Photo measure", en.first())
        assertTrue(en.contains("Measure W 47.0 cm · D 31.4 cm · H 28.0 cm"))
        assertTrue(en.contains("Reference A4 sheet 210 × 297 mm · tolerance ±1–2 cm"))
        assertEquals("Measured image only", en.last())
    }

    @Test
    fun manifestCsv_appendsMeasurementColumnsWhenPresent() {
        val measurement = PhotoMeasurement(
            widthMm = 47.0,
            depthMm = 59.0,
            heightMm = 74.0,
            reference = ReferenceType.SHIPPING_LABEL
        )
        val csv = ExportPlan.manifestCsv(
            listOf(item(template = null, measurement = measurement, memo = null)),
            zone,
            AppLanguage.KOREAN
        )
        val row = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")[1]
        assertEquals(
            "1,사진 측정,2026.12.24 (목) 17:43,네트워크 확인,3센터,,47,59,74,운송장 100 × 150 mm,±1~2cm,",
            row
        )
    }

    @Test
    fun entryName_usesPhotoMeasureKindForMeasurementShots() {
        val measurement = PhotoMeasurement(widthMm = 47.0)
        assertEquals(
            "01_photo_measure_20261224_174305.jpg",
            ExportPlan.entryName(1, item(template = null, measurement = measurement), zone)
        )
    }

    @Test
    fun originalLine_followsOriginalFlagAndShotKind() {
        assertEquals("원본 사진 함께 보관", ExportPlan.originalLine(true, false, AppLanguage.KOREAN))
        assertEquals("워터마크 사본만 보관", ExportPlan.originalLine(false, false, AppLanguage.KOREAN))
        assertEquals("측정 결과 이미지만 보관", ExportPlan.originalLine(false, true, AppLanguage.KOREAN))
        assertEquals("Original photo kept", ExportPlan.originalLine(true, false, AppLanguage.ENGLISH))
        assertEquals("Watermarked copy only", ExportPlan.originalLine(false, false, AppLanguage.ENGLISH))
        assertEquals("Measured image only", ExportPlan.originalLine(false, true, AppLanguage.ENGLISH))
    }

    @Test
    fun captionLines_unknownTimeSourceIsMarkedNotBlank() {
        assertEquals(
            "시간 기준 미상",
            ExportPlan.timeSourceLine(null, AppLanguage.KOREAN)
        )
        assertEquals(
            "Time source: Unknown",
            ExportPlan.timeSourceLine(null, AppLanguage.ENGLISH)
        )
    }

    // ---------------------------------------------------------------- v0.5.2 주소

    @Test
    fun captionLines_addAddressLineAfterSiteOnlyWhenPresent() {
        val withAddress = ExportPlan.captionLines(
            item(address = "경기도 이천시 백사면 도림리"), zone, AppLanguage.KOREAN
        )
        assertEquals(
            listOf(
                "01 · 입고검수",
                "촬영 시각 2026.12.24 (목) 17:43",
                "현장 3센터",
                "주소 경기도 이천시 백사면 도림리",
                "메모 이상 없음",
                "시간 기준 네트워크 확인",
                "원본 사진 함께 보관"
            ),
            withAddress
        )
        val en = ExportPlan.captionLines(item(address = "Gyeonggi-do, Icheon-si, Baeksa-myeon, Dorim-ri"), zone, AppLanguage.ENGLISH)
        assertTrue(en.contains("Address Gyeonggi-do, Icheon-si, Baeksa-myeon, Dorim-ri"))
        // 주소가 없으면 예전처럼 주소 줄이 없습니다.
        assertTrue(ExportPlan.captionLines(item(), zone, AppLanguage.KOREAN).none { it.startsWith("주소") })
        // 주소가 없고 좌표만 있으면 위경도 폴백이 주소 줄로 들어갑니다.
        val coord = ExportPlan.captionLines(
            item(latitude = 37.40712, longitude = 127.53959), zone, AppLanguage.KOREAN
        )
        assertTrue(coord.contains("주소 위도 37.40712, 경도 127.53959"))
    }

    @Test
    fun manifestCsv_writesAddressColumn() {
        val csv = ExportPlan.manifestCsv(
            listOf(
                item(address = "경기도 이천시 백사면 도림리"),
                item(latitude = 37.40712, longitude = 127.53959),
                item()
            ),
            zone,
            AppLanguage.KOREAN
        )
        val rows = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(4, rows.size)
        assertTrue(rows[0].endsWith(",주소"))
        assertTrue(rows[1].endsWith(",경기도 이천시 백사면 도림리"))
        assertTrue(rows[2].endsWith(",\"위도 37.40712, 경도 127.53959\""))
        assertTrue(rows[3].endsWith(","))
        assertTrue(!rows[1].contains("위도"))
    }
}
