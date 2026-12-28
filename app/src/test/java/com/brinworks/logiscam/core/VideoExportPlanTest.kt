package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** v0.5.0 동영상 파일 이름·저장 위치·공유 문구 테스트. */
class VideoExportPlanTest {

    private val seoul = ZoneId.of("Asia/Seoul")

    @Test
    fun fileName_isLincamUnderscoreLocalDateTimeMp4() {
        val ms = ZonedDateTime.of(2026, 12, 28, 10, 30, 5, 0, seoul).toInstant().toEpochMilli()
        val name = VideoExportPlan.fileName(ms, seoul)
        assertEquals("LINCAM_20261228_103005.mp4", name)
        assertTrue(name.startsWith("LINCAM_"))
        assertTrue(name.endsWith(".mp4"))
        assertTrue(name.matches(Regex("LINCAM_\\d{8}_\\d{6}\\.mp4")))
    }

    @Test
    fun fileName_padsSingleDigitMonthDayHourMinuteSecond() {
        val ms = ZonedDateTime.of(2027, 1, 2, 3, 4, 5, 0, seoul).toInstant().toEpochMilli()
        assertEquals("LINCAM_20270102_030405.mp4", VideoExportPlan.fileName(ms, seoul))
    }

    @Test
    fun fileName_usesGivenZone() {
        val ms = ZonedDateTime.of(2026, 12, 28, 10, 30, 5, 0, seoul).toInstant().toEpochMilli()
        // 서울 10:30:05 = UTC 01:30:05
        assertEquals("LINCAM_20261228_013005.mp4", VideoExportPlan.fileName(ms, ZoneId.of("UTC")))
    }

    @Test
    fun storageLocation_isMoviesLogiScamAndMp4() {
        assertEquals("Movies/LogiScam", VideoExportPlan.RELATIVE_PATH)
        assertEquals("Movies/LogiScam", VideoExportPlan.locationText())
        assertEquals("video/mp4", VideoExportPlan.MIME_TYPE)
        assertEquals("LogiScam", VideoExportPlan.ALBUM)
    }

    @Test
    fun shareCaption_followsLanguage() {
        assertEquals("린캠 동영상 · 00:12", VideoExportPlan.shareCaption("00:12", AppLanguage.KOREAN))
        assertEquals("LIN CAM video · 00:12", VideoExportPlan.shareCaption("00:12", AppLanguage.ENGLISH))
    }

    @Test
    fun uniqueName_addsCounterOnlyOnCollision() {
        assertEquals("LINCAM_20261228_103005.mp4", VideoExportPlan.uniqueName("LINCAM_20261228_103005.mp4") { false })
        val taken = setOf("LINCAM_20261228_103005.mp4", "LINCAM_20261228_103005_2.mp4")
        assertEquals(
            "LINCAM_20261228_103005_3.mp4",
            VideoExportPlan.uniqueName("LINCAM_20261228_103005.mp4") { it in taken }
        )
        assertFalse(VideoExportPlan.uniqueName("a.mp4") { it == "a.mp4" } == "a.mp4")
    }
}
