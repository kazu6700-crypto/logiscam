package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** core/ShotSession.kt 단위 테스트(14케이스). */
class ShotSessionTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun millis(day: Int, hour: Int, minute: Int, second: Int): Long =
        ZonedDateTime.of(2026, 12, day, hour, minute, second, 0, zone).toInstant().toEpochMilli()

    private fun sessionWithTwo(): ShotSession = ShotSession().apply {
        add(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis(25, 14, 35, 7),
            zone = zone,
            siteName = "3센터",
            memo = "이상 없음",
            timeSource = ClockSource.ANDROID_NETWORK
        )
        add(
            template = WatermarkTemplate.DEFECT,
            capturedAtMillis = millis(25, 14, 36, 12),
            zone = zone,
            siteName = "3센터",
            memo = "파손, 흠집",
            timeSource = ClockSource.DEVICE_OFFLINE,
            wallClockChanged = true
        )
    }

    @Test
    fun add_assignsSequentialIdsAndSelectsByDefault() {
        val session = sessionWithTwo()
        assertEquals(2, session.size)
        assertEquals(listOf(1, 2), session.all().map { it.id })
        assertTrue(session.all().all { it.selected })
        assertEquals(2, session.selectedCount)
        assertTrue(session.allSelected)
    }

    @Test
    fun add_keepsTemplateMemoSiteAndClockFlags() {
        val shot = sessionWithTwo().find(2)!!
        assertEquals(WatermarkTemplate.DEFECT, shot.template)
        assertEquals("파손, 흠집", shot.memo)
        assertEquals("3센터", shot.siteName)
        assertEquals(ClockSource.DEVICE_OFFLINE, shot.timeSource)
        assertTrue(shot.wallClockChanged)
        assertFalse(shot.deviceClockDisagrees)
        assertEquals(millis(25, 14, 36, 12), shot.capturedAtMillis)
        assertTrue(shot.hasOriginal)
    }

    @Test
    fun watermarkData_mirrorsTheShot() {
        val shot = sessionWithTwo().find(1)!!
        val data = shot.watermarkData()
        assertEquals(shot.template, data.template)
        assertEquals(shot.capturedAtMillis, data.capturedAtMillis)
        assertEquals(shot.zone, data.zone)
        assertEquals(shot.siteName, data.siteName)
        assertEquals(shot.memo, data.memo)
        assertEquals(shot.timeSource, data.timeSource)
        assertFalse(data.hasLogo)
    }

    @Test
    fun remove_keepsTheNextIdUnused() {
        val session = sessionWithTwo()
        assertTrue(session.remove(2))
        assertFalse(session.remove(2))
        val third = session.add(WatermarkTemplate.WORK_DONE, millis(25, 14, 40, 0), zone)
        assertEquals(3, third.id)
        assertEquals(2, session.size)
    }

    @Test
    fun setSelected_updatesOneShotAndRejectsUnknownId() {
        val session = sessionWithTwo()
        assertTrue(session.setSelected(1, false))
        assertEquals(1, session.selectedCount)
        assertEquals(listOf(2), session.selected().map { it.id })
        assertFalse(session.allSelected)
        assertFalse(session.setSelected(99, false))
        assertTrue(session.selectedCount == 1)
    }

    @Test
    fun toggleAllSelection_selectsAllWhenSomeMissingThenClears() {
        val session = sessionWithTwo()
        session.setSelected(1, false)
        assertTrue(session.toggleAllSelection())
        assertTrue(session.allSelected)
        assertFalse(session.toggleAllSelection())
        assertEquals(0, session.selectedCount)
        assertTrue(session.selected().isEmpty())
    }

    @Test
    fun selected_preservesCaptureOrder() {
        val session = sessionWithTwo()
        session.add(WatermarkTemplate.WORK_DONE, millis(25, 14, 50, 0), zone)
        session.setSelected(2, false)
        assertEquals(listOf(1, 3), session.selected().map { it.id })
    }

    @Test
    fun exportItems_useStampedNamesAndShotMetadata() {
        val items = SessionExportPlan.exportItems(sessionWithTwo().all())
        assertEquals(listOf("LOGISCAM_0001_stamp.jpg", "LOGISCAM_0002_stamp.jpg"), items.map { it.fileName })
        assertEquals(WatermarkTemplate.DEFECT, items[1].template)
        assertEquals("파손, 흠집", items[1].memo)
        assertEquals(millis(25, 14, 35, 7), items[0].capturedAtMillis)
    }

    @Test
    fun zipEntryNames_numberPhotosFromOneAndEndWithManifest() {
        val names = SessionExportPlan.zipEntryNames(sessionWithTwo().all(), zone)
        assertEquals(
            listOf(
                "01_inbound_check_20261225_143507.jpg",
                "02_defect_20261225_143612.jpg",
                ExportPlan.MANIFEST_NAME
            ),
            names
        )
    }

    @Test
    fun manifestCsv_containsSelectedShotsOnlyWhenGivenSelection() {
        val session = sessionWithTwo()
        session.setSelected(1, false)
        val csv = SessionExportPlan.manifestCsv(session.selected(), zone, AppLanguage.KOREAN)
        val rows = csv.removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(2, rows.size)
        assertEquals("1,불량기록,2026-12-25 14:36:12,기기 시계 변경 경고,3센터,\"파손, 흠집\",,", rows[1])
    }

    @Test
    fun exportItems_mapClockReadingToReportTimeSource() {
        val session = sessionWithTwo()
        session.add(WatermarkTemplate.WORK_DONE, millis(25, 14, 40, 0), zone, timeSource = ClockSource.DEVICE_NETWORK_UNAVAILABLE)
        session.add(WatermarkTemplate.WORK_DONE, millis(25, 14, 41, 0), zone, timeSource = ClockSource.DEVICE_NETWORK_UNAVAILABLE, deviceClockDisagrees = true)
        session.add(WatermarkTemplate.WORK_DONE, millis(25, 14, 42, 0), zone)
        session.add(WatermarkTemplate.WORK_DONE, millis(25, 14, 43, 0), zone, wallClockChanged = true)
        val items = SessionExportPlan.exportItems(session.all())
        assertEquals(
            listOf(
                TimeSource.NETWORK_VERIFIED,
                TimeSource.CLOCK_CHANGED,
                TimeSource.DEVICE_UNVERIFIED,
                TimeSource.CLOCK_CHANGED,
                null,
                TimeSource.CLOCK_CHANGED
            ),
            items.map { it.timeSource }
        )
    }

    @Test
    fun names_useEarliestCapturedAtAmongTheGivenShots() {
        val shots = sessionWithTwo().all().reversed()
        assertEquals("LINCAM_20261225_143507.zip", SessionExportPlan.zipName(shots, zone))
        assertEquals("LINCAM_20261225_143507.pdf", SessionExportPlan.pdfName(shots, zone))
        assertNull(SessionExportPlan.zipName(emptyList(), zone))
        assertNull(SessionExportPlan.pdfName(emptyList(), zone))
        assertNull(SessionExportPlan.baseTime(emptyList()))
    }

    @Test
    fun shareCaption_formatsTemplateAndDateTime() {
        val shots = sessionWithTwo().all()
        assertEquals("입고검수 · 2026-12-25 14:35:07", SessionExportPlan.shareCaption(shots[0], AppLanguage.KOREAN))
        assertEquals("Defect log · 2026-12-25 14:36:12", SessionExportPlan.shareCaption(shots[1], AppLanguage.ENGLISH))
        assertEquals("로지스캠 사진 2장 · 2026-12-25 14:35:07", SessionExportPlan.shareBundleCaption(shots, AppLanguage.KOREAN))
        assertEquals("LogiScam · 2 photos · 2026-12-25 14:35:07", SessionExportPlan.shareBundleCaption(shots, AppLanguage.ENGLISH))
    }

    @Test
    fun exportCaptionLines_includeTemplateMemoSiteAndTimeSourceLast() {
        val shot = sessionWithTwo().find(2)!!
        assertEquals(
            listOf(
                "불량기록",
                "촬영 시각 2026-12-25 14:36:12",
                "현장 3센터",
                "메모 파손, 흠집",
                "시간 기준 기기 시계 변경 경고"
            ),
            ExportPlan.captionLines(shot.exportItem(), zone, AppLanguage.KOREAN)
        )

        val en = ExportPlan.captionLines(shot.exportItem(), zone, AppLanguage.ENGLISH)
        assertEquals("Defect log", en.first())
        assertTrue(en.contains("Captured at 2026-12-25 14:36:12"))
        assertTrue(en.contains("Site 3센터"))
        assertTrue(en.contains("Memo 파손, 흠집"))
        assertEquals("Time source: Device clock changed warning", en.last())
    }

    @Test
    fun pdfTitle_andUnknownTimeSourceCaption_followLanguage() {
        assertEquals("로지스캠 현장 보고서", SessionExportPlan.pdfTitle(AppLanguage.KOREAN))
        assertEquals("LogiScam field report", SessionExportPlan.pdfTitle(AppLanguage.ENGLISH))
        val copyOnly = sessionWithTwo().find(1)!!.copy(hasOriginal = false, siteName = null, memo = null, timeSource = null)
        assertEquals(
            listOf("입고검수", "촬영 시각 2026-12-25 14:35:07", "시간 기준 미상"),
            ExportPlan.captionLines(copyOnly.exportItem(), zone, AppLanguage.KOREAN)
        )
    }
}
