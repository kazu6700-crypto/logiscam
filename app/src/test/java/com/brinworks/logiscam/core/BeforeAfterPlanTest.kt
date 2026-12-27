package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/** core/BeforeAfterPlan.kt 단위 테스트(6케이스). */
class BeforeAfterPlanTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun shot(id: Int, template: WatermarkTemplate, hour: Int, minute: Int, second: Int): SessionShot {
        val millis = ZonedDateTime.of(2026, 12, 25, hour, minute, second, 0, zone).toInstant().toEpochMilli()
        return SessionShot(id = id, template = template, capturedAtMillis = millis, zone = zone)
    }

    @Test
    fun pick_returnsNullForFewerThanTwoShots() {
        assertNull(BeforeAfterPlan.pick(emptyList()))
        assertNull(BeforeAfterPlan.pick(listOf(shot(1, WatermarkTemplate.INBOUND_CHECK, 14, 35, 7))))
    }

    @Test
    fun pick_usesFirstAndLastInCaptureOrder() {
        val shots = listOf(
            shot(1, WatermarkTemplate.INBOUND_CHECK, 14, 35, 7),
            shot(2, WatermarkTemplate.WORK_DONE, 14, 36, 0),
            shot(3, WatermarkTemplate.WORK_DONE, 14, 40, 0)
        )
        val pairing = BeforeAfterPlan.pick(shots)!!
        assertEquals(1, pairing.before.id)
        assertEquals(3, pairing.after.id)
    }

    @Test
    fun pick_worksWithExactlyTwoShots() {
        val shots = listOf(
            shot(1, WatermarkTemplate.DEFECT, 9, 0, 0),
            shot(2, WatermarkTemplate.WORK_DONE, 9, 30, 0)
        )
        val pairing = BeforeAfterPlan.pick(shots)!!
        assertEquals(WatermarkTemplate.DEFECT, pairing.before.template)
        assertEquals(WatermarkTemplate.WORK_DONE, pairing.after.template)
    }

    @Test
    fun fileName_usesBeforeCaptureTime() {
        val pairing = BeforeAfterPlan.pick(
            listOf(
                shot(1, WatermarkTemplate.INBOUND_CHECK, 14, 35, 7),
                shot(2, WatermarkTemplate.WORK_DONE, 14, 36, 12)
            )
        )!!
        assertEquals("LOGISCAM_BEFORE_AFTER_20261225_143507.jpg", BeforeAfterPlan.fileName(pairing, zone))
    }

    @Test
    fun title_andLabels_followLanguage() {
        assertEquals("린캠 전/후 비교", BeforeAfterPlan.title(AppLanguage.KOREAN, "린캠"))
        assertEquals("LIN CAM Before / After", BeforeAfterPlan.title(AppLanguage.ENGLISH, "LIN CAM"))
        assertEquals("전" to "후", BeforeAfterPlan.labels(AppLanguage.KOREAN))
        assertEquals("Before" to "After", BeforeAfterPlan.labels(AppLanguage.ENGLISH))
    }

    @Test
    fun caption_usesPhotoMeasureTitleForMeasurementShots() {
        val millis = ZonedDateTime.of(2026, 12, 27, 17, 45, 0, 0, zone).toInstant().toEpochMilli()
        val measure = SessionShot(
            id = 2,
            template = null,
            capturedAtMillis = millis,
            zone = zone,
            hasOriginal = false,
            measurement = PhotoMeasurement(widthMm = 47.0)
        )
        val pairing = BeforeAfterPlan.pick(
            listOf(shot(1, WatermarkTemplate.INBOUND_CHECK, 14, 35, 7), measure)
        )!!
        assertEquals(
            "전 14:35:07 (입고검수) → 후 17:45:00 (사진 측정)",
            BeforeAfterPlan.caption(pairing, AppLanguage.KOREAN)
        )
    }

    @Test
    fun caption_containsBothTimesAndTemplates() {
        val pairing = BeforeAfterPlan.pick(
            listOf(
                shot(1, WatermarkTemplate.INBOUND_CHECK, 14, 35, 7),
                shot(2, WatermarkTemplate.WORK_DONE, 14, 36, 12)
            )
        )!!
        assertEquals(
            "전 14:35:07 (입고검수) → 후 14:36:12 (작업완료)",
            BeforeAfterPlan.caption(pairing, AppLanguage.KOREAN)
        )
        assertEquals(
            "Before 14:35:07 (Inbound check) → After 14:36:12 (Work done)",
            BeforeAfterPlan.caption(pairing, AppLanguage.ENGLISH)
        )
    }
}
