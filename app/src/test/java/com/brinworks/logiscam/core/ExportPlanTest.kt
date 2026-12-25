package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ExportPlanTest {

    private val zone = ZoneId.of("Asia/Seoul")
    private val millis = ZonedDateTime.of(2026, 12, 24, 17, 43, 5, 0, zone).toInstant().toEpochMilli()

    private fun item(
        fileName: String = "LOGISCAM_20261224_174305.jpg",
        template: WatermarkTemplate = WatermarkTemplate.INBOUND_CHECK,
        siteName: String? = "3센터",
        memo: String? = "이상 없음",
        coordinates: Coordinates? = Coordinates(37.5665, 126.978),
        timeSource: TimeSource? = TimeSource.NETWORK_VERIFIED
    ) = ExportItem(
        fileName = fileName,
        template = template,
        capturedAtMillis = millis,
        siteName = siteName,
        memo = memo,
        coordinates = coordinates,
        timeSource = timeSource
    )

    @Test
    fun timestamp_andFileNames_followFixedPattern() {
        assertEquals("20261224_174305", ExportPlan.timestamp(millis, zone))
        assertEquals("LINCAM_20261224_174305.zip", ExportPlan.zipName(millis, zone))
        assertEquals("LINCAM_20261224_174305.pdf", ExportPlan.pdfName(millis, zone))
        assertEquals("2026-12-24 17:43:05", ExportPlan.dateTimeText(millis, zone))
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
    fun manifestCsv_hasBomKoreanHeaderWithTimeSourceColumn() {
        val csv = ExportPlan.manifestCsv(
            listOf(
                item(memo = "이상 없음", timeSource = TimeSource.NETWORK_VERIFIED),
                item(
                    template = WatermarkTemplate.DEFECT,
                    memo = "파손, 흠집",
                    coordinates = null,
                    timeSource = TimeSource.DEVICE_UNVERIFIED
                )
            ),
            zone,
            AppLanguage.KOREAN
        )
        assertTrue(csv.startsWith("\uFEFF번호,템플릿,촬영시각,시간 출처,현장명,메모,위도,경도\r\n"))
        val rows = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(3, rows.size)
        assertEquals("1,입고검수,2026-12-24 17:43:05,네트워크 확인,3센터,이상 없음,37.56650,126.97800", rows[1])
        assertEquals("2,불량기록,2026-12-24 17:43:05,미확인 기기 시간,3센터,\"파손, 흠집\",,", rows[2])
    }

    @Test
    fun manifestCsv_englishHeaderIncludesTimeSource() {
        val csv = ExportPlan.manifestCsv(emptyList(), zone, AppLanguage.ENGLISH)
        assertTrue(
            csv.removePrefix("\uFEFF")
                .startsWith("No,Template,Captured at,Time source,Site,Memo,Latitude,Longitude\r\n")
        )
    }

    @Test
    fun manifestCsv_unknownTimeSourceLeavesBlankCell() {
        val csv = ExportPlan.manifestCsv(listOf(item(timeSource = null)), zone, AppLanguage.KOREAN)
        val row = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")[1]
        assertEquals("1,입고검수,2026-12-24 17:43:05,,3센터,이상 없음,37.56650,126.97800", row)
    }

    @Test
    fun manifestCsv_missingOrZeroCoordinatesLeaveBlankCells() {
        val csv = ExportPlan.manifestCsv(
            listOf(item(coordinates = Coordinates(0.0, 0.0))),
            zone,
            AppLanguage.KOREAN
        )
        val row = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")[1]
        assertEquals("1,입고검수,2026-12-24 17:43:05,네트워크 확인,3센터,이상 없음,,", row)
    }

    @Test
    fun timeSource_labelsFollowLanguage() {
        assertEquals("네트워크 확인", TimeSource.NETWORK_VERIFIED.label(AppLanguage.KOREAN))
        assertEquals("Unverified device time", TimeSource.DEVICE_UNVERIFIED.label(AppLanguage.ENGLISH))
        assertEquals(TimeSource.CLOCK_CHANGED, TimeSource.fromId("clock_changed"))
        assertEquals(null, TimeSource.fromId("mystery"))
    }

    @Test
    fun captionLines_koreanIncludeTimeSourceLast() {
        val lines = ExportPlan.captionLines(item(), zone, AppLanguage.KOREAN)
        assertEquals(
            listOf(
                "입고검수",
                "촬영 시각 2026-12-24 17:43:05",
                "현장 3센터",
                "메모 이상 없음",
                "위도 37.56650, 경도 126.97800",
                "시간 기준 네트워크 확인"
            ),
            lines
        )
    }

    @Test
    fun captionLines_englishWarnOnClockChange() {
        val lines = ExportPlan.captionLines(
            item(timeSource = TimeSource.CLOCK_CHANGED, coordinates = null, siteName = " ", memo = null),
            zone,
            AppLanguage.ENGLISH
        )
        assertEquals(
            listOf(
                "Inbound check",
                "Captured at 2026-12-24 17:43:05",
                "Time source: Device clock changed warning"
            ),
            lines
        )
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
}
