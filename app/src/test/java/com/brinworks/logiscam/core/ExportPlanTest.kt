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
        coordinates: Coordinates? = Coordinates(37.5665, 126.978)
    ) = ExportItem(
        fileName = fileName,
        template = template,
        capturedAtMillis = millis,
        siteName = siteName,
        memo = memo,
        coordinates = coordinates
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
        // 다른 케이스(01_, 10_)와 같은 두 자리 번호 형식으로 맞춥니다.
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
    fun manifestCsv_hasBomKoreanHeaderAndOneRowPerItem() {
        val csv = ExportPlan.manifestCsv(
            listOf(
                item(memo = "이상 없음"),
                item(template = WatermarkTemplate.DEFECT, memo = "파손, 흠집", coordinates = null)
            ),
            zone,
            AppLanguage.KOREAN
        )
        assertTrue(csv.startsWith("\uFEFF번호,템플릿,촬영시각,현장명,메모,위도,경도\r\n"))
        val rows = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(3, rows.size)
        assertEquals("1,입고검수,2026-12-24 17:43:05,3센터,이상 없음,37.56650,126.97800", rows[1])
        assertEquals("2,불량기록,2026-12-24 17:43:05,3센터,\"파손, 흠집\",,", rows[2])
    }

    @Test
    fun manifestCsv_englishHeader() {
        val csv = ExportPlan.manifestCsv(emptyList(), zone, AppLanguage.ENGLISH)
        assertTrue(csv.removePrefix("\uFEFF").startsWith("No,Template,Captured at,Site,Memo,Latitude,Longitude\r\n"))
    }

    @Test
    fun manifestCsv_missingOrZeroCoordinatesLeaveBlankCells() {
        val csv = ExportPlan.manifestCsv(
            listOf(item(coordinates = Coordinates(0.0, 0.0))),
            zone,
            AppLanguage.KOREAN
        )
        val row = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")[1]
        assertEquals("1,입고검수,2026-12-24 17:43:05,3센터,이상 없음,,", row)
    }
}
