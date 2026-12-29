package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** core/ShotSession.kt 단위 테스트(15케이스). v0.4.4: 위치 제거, 요일 포함 시각, 스탬프 크기 단계 보관. */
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
    fun add_keepsTemplateMemoSiteClockFlagsAndStampSize() {
        val session = ShotSession()
        session.add(
            template = WatermarkTemplate.DEFECT,
            capturedAtMillis = millis(25, 14, 36, 12),
            zone = zone,
            siteName = "3센터",
            memo = "파손, 흠집",
            stampSize = StampSize.LARGE,
            timeSource = ClockSource.DEVICE_OFFLINE,
            wallClockChanged = true
        )
        val shot = session.find(1)!!
        assertEquals(WatermarkTemplate.DEFECT, shot.template)
        assertEquals("파손, 흠집", shot.memo)
        assertEquals("3센터", shot.siteName)
        assertEquals(StampSize.LARGE, shot.stampSize)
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
        assertEquals(shot.stampSize, data.stampSize)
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
        assertEquals(
            "1,불량기록,2026.12.25 (금) 14:36,기기 시계 변경 경고,3센터,\"파손, 흠집\",,,,,,",
            rows[1]
        )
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
    fun shareCaption_formatsTemplateAndDateTimeWithWeekday() {
        val shots = sessionWithTwo().all()
        assertEquals("입고검수 · 2026.12.25 (금) 14:35", SessionExportPlan.shareCaption(shots[0], AppLanguage.KOREAN))
        assertEquals("Defect log · 2026.12.25 (Fri) 14:36", SessionExportPlan.shareCaption(shots[1], AppLanguage.ENGLISH))
        assertEquals("린캠 사진 2장 · 2026.12.25 (금) 14:35", SessionExportPlan.shareBundleCaption(shots, AppLanguage.KOREAN, "린캠"))
        assertEquals("LIN CAM · 2 photos · 2026.12.25 (Fri) 14:35", SessionExportPlan.shareBundleCaption(shots, AppLanguage.ENGLISH, "LIN CAM"))
    }

    @Test
    fun exportCaptionLines_includeNumberLineMemoSiteTimeSourceAndOriginalNote() {
        val shot = sessionWithTwo().find(2)!!
        assertEquals(
            listOf(
                "02 · 불량기록",
                "촬영 시각 2026.12.25 (금) 14:36",
                "현장 3센터",
                "메모 파손, 흠집",
                "시간 기준 기기 시계 변경 경고",
                "원본 사진 함께 보관"
            ),
            ExportPlan.captionLines(shot.exportItem(), zone, AppLanguage.KOREAN)
        )

        val en = ExportPlan.captionLines(shot.exportItem(), zone, AppLanguage.ENGLISH)
        assertEquals("02 · Defect log", en.first())
        assertTrue(en.contains("Captured at 2026.12.25 (Fri) 14:36"))
        assertTrue(en.contains("Site 3센터"))
        assertTrue(en.contains("Memo 파손, 흠집"))
        assertTrue(en.contains("Time source: Device clock changed warning"))
        assertEquals("Original photo kept", en.last())
    }

    @Test
    fun pdfTitle_andUnknownTimeSourceCaption_followLanguage() {
        assertEquals("린캠 현장 보고서", SessionExportPlan.pdfTitle(AppLanguage.KOREAN, "린캠"))
        assertEquals("LIN CAM field report", SessionExportPlan.pdfTitle(AppLanguage.ENGLISH, "LIN CAM"))
        val copyOnly = sessionWithTwo().find(1)!!.copy(hasOriginal = false, siteName = null, memo = null, timeSource = null)
        assertEquals(
            listOf("01 · 입고검수", "촬영 시각 2026.12.25 (금) 14:35", "시간 기준 미상", "워터마크 사본만 보관"),
            ExportPlan.captionLines(copyOnly.exportItem(), zone, AppLanguage.KOREAN)
        )
    }

    @Test
    fun addMeasure_createsMeasurementShotWithTitleAndExportMetadata() {
        val session = ShotSession()
        val measurement = PhotoMeasurement(
            widthMm = 47.0,
            depthMm = 59.0,
            heightMm = 74.0,
            reference = ReferenceType.SHIPPING_LABEL
        )
        val shot = session.addMeasure(
            capturedAtMillis = millis(27, 17, 45, 0),
            zone = zone,
            measurement = measurement,
            timeSource = ClockSource.ANDROID_NETWORK
        )
        assertEquals(1, shot.id)
        assertEquals(null, shot.template)
        assertTrue(shot.isMeasureShot)
        assertFalse(shot.hasOriginal)
        assertEquals("사진 측정", shot.title(AppLanguage.KOREAN))
        assertEquals("Photo measure", shot.title(AppLanguage.ENGLISH))
        assertEquals("LINCAM_0001_measure.jpg", shot.stampedName())
        assertEquals("사진 측정 · 2026.12.27 (일) 17:45", SessionExportPlan.shareCaption(shot, AppLanguage.KOREAN))

        val item = shot.exportItem()
        assertEquals(measurement, item.measurement)
        assertEquals(TimeSource.NETWORK_VERIFIED, item.timeSource)
        assertEquals(1, item.number)
        assertEquals(false, item.hasOriginal)
        assertEquals("01_photo_measure_20261227_174500.jpg", SessionExportPlan.zipPhotoNames(listOf(shot), zone).first())
        val lines = ExportPlan.captionLines(item, zone, AppLanguage.KOREAN)
        assertEquals("01 · 사진 측정", lines.first())
        assertTrue(lines.contains("측정 가로 47 mm · 세로 59 mm · 높이 74 mm"))
        assertTrue(lines.contains("측정 기준물 운송장 100 × 150 mm · 오차 ±1~2cm"))
        assertEquals("측정 결과 이미지만 보관", lines.last())
    }

    @Test
    fun manifestCsv_writesMeasurementColumnsForMeasureShotAndBlanksForWatermarkShot() {
        val session = sessionWithTwo()
        session.addMeasure(
            capturedAtMillis = millis(27, 17, 45, 0),
            zone = zone,
            measurement = PhotoMeasurement(widthMm = 47.0, depthMm = 59.0, heightMm = 74.0, reference = ReferenceType.CARD),
            timeSource = ClockSource.ANDROID_NETWORK
        )
        val rows = SessionExportPlan.manifestCsv(session.all(), zone, AppLanguage.KOREAN)
            .removePrefix("\uFEFF").trimEnd().split("\r\n")
        assertEquals(4, rows.size)
        assertTrue(rows[1].endsWith("3센터,이상 없음,,,,,,"))
        assertEquals(
            "3,사진 측정,2026.12.27 (일) 17:45,네트워크 확인,,,47,59,74,신용카드 85.6 × 53.98 mm,±1~2cm,",
            rows[3]
        )
    }

    // ---------------------------------------------------------------- v0.5.2

    @Test
    fun clear_emptiesTheListButKeepsNumberingAndSavedFilesUntouched() {
        val session = sessionWithTwo()
        assertEquals(2, session.size)
        assertEquals(2, session.selectedCount)

        session.clear()

        assertTrue(session.isEmpty)
        assertEquals(0, session.size)
        assertEquals(0, session.selectedCount)
        assertTrue(session.all().isEmpty())
        assertTrue(session.selected().isEmpty())
        assertFalse(session.allSelected)
        // 번호는 재사용하지 않습니다: 다음 촬영은 03번.
        val next = session.add(WatermarkTemplate.WORK_DONE, millis(25, 15, 0, 0), zone)
        assertEquals(3, next.id)
        assertEquals(1, session.size)
        assertTrue(session.find(1) == null && session.find(2) == null)
    }

    @Test
    fun addAndWatermarkData_carryAddressAndCoordinates() {
        val session = ShotSession()
        val shot = session.add(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = millis(29, 11, 30, 0),
            zone = zone,
            address = "경기도 이천시 백사면 도림리",
            latitude = 37.40712,
            longitude = 127.53959
        )
        assertEquals("경기도 이천시 백사면 도림리", shot.address)
        assertEquals(37.40712, shot.latitude!!, 1e-6)
        assertEquals(127.53959, shot.longitude!!, 1e-6)
        val data = shot.watermarkData()
        assertEquals("경기도 이천시 백사면 도림리", data.address)
        assertEquals(37.40712, data.latitude!!, 1e-6)
        assertEquals(127.53959, data.longitude!!, 1e-6)
        val item = shot.exportItem()
        assertEquals("경기도 이천시 백사면 도림리", item.address)
        assertEquals(37.40712, item.latitude!!, 1e-6)

        // 공유 캡션에는 주소가 이어 붙습니다(있는 경우만).
        assertEquals(
            "입고검수 · 2026.12.29 (화) 11:30 · 경기도 이천시 백사면 도림리",
            SessionExportPlan.shareCaption(shot, AppLanguage.KOREAN)
        )
        // 주소가 없으면 위경도 폴백이 붙습니다.
        val coordShot = shot.copy(address = null)
        assertEquals(
            "입고검수 · 2026.12.29 (화) 11:30 · 위도 37.40712, 경도 127.53959",
            SessionExportPlan.shareCaption(coordShot, AppLanguage.KOREAN)
        )
    }
}
