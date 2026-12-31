package com.brinworks.logiscam

import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.WatermarkTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.ZoneId
import java.util.Locale

/**
 * v0.6.3 촬영 결과 자동 열림 제거 계약 테스트(Robolectric + 소스 계약).
 *
 * 대표님 지시: "사진을 찍으면 바로 폴더 안으로 들어가지 않잖아. 이게 자꾸 이렇게 나가면 귀찮거든.
 * 촬영 결과를 내가 들어가서 보이게끔 해야지."
 * ① 날짜 모드 저장(handleDateCapture)은 촬영 결과 시트(openExportSheet)를 자동으로 열지 않고 저장 스낵만 띄운다.
 * ② 썸네일(btnThumb)·장수 배지(btnCountBadge)를 누르면 촬영 결과 시트가 열린다.
 * ③ 측정 모드 저장 경로(handleMeasureResult)의 openExportSheet 호출은 이번 범위 밖이라 그대로 남는다.
 * ④ 저장 안내 문구(date_saved)는 한국어 `~습니다` 체 + 영어 리소스 모두 있다.
 * ⑤ 도움말 문구가 "촬영 직후 자동으로 열린다"는 옛 설명을 담고 있지 않다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
class V063NoAutoExportTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun mainActivitySource(): String {
        val src = File("src/main/java/com/brinworks/logiscam/MainActivity.kt")
        assertTrue("MainActivity.kt not found at ${src.absolutePath}", src.isFile)
        return src.readText()
    }

    // ---------------------------------------------------------------- ① 자동 열림 제거

    @Test
    fun dateCapture_savesWithoutOpeningExportSheet_andShowsSavedSnack() {
        val text = mainActivitySource()
        val dateBlock = text.substringAfter("private fun handleDateCapture")
            .substringBefore("private fun handlePhotoMeasureCapture")

        assertFalse("날짜 촬영 저장 뒤 openExportSheet를 자동으로 부르면 안 됩니다",
            dateBlock.contains("openExportSheet("))
        assertTrue("저장 안내 스낵(date_saved)을 띄워야 합니다",
            dateBlock.contains("R.string.date_saved"))
        assertTrue("저장에 성공한 경우에만 저장 스낵을 띄웁니다",
            dateBlock.contains("if (saved != null) showSnack(getString(R.string.date_saved))"))
        assertTrue("저장 실패 안내는 그대로 남아야 합니다",
            dateBlock.contains("time_save_failed"))
    }

    @Test
    fun exportSheetIsOnlyOpenedByThumbBadge_andMeasureSavePath() {
        val text = mainActivitySource()
        val callLines = text.lines().filter { it.contains("openExportSheet(") && !it.contains("private fun openExportSheet") }

        assertTrue("썸네일 클릭으로 결과 시트를 열어야 합니다",
            callLines.any { it.contains("btnThumb.setOnClickListener { openExportSheet(null) }") })
        assertTrue("장수 배지 클릭으로 결과 시트를 열어야 합니다",
            callLines.any { it.contains("btnCountBadge.setOnClickListener { openExportSheet(null) }") })
        // 호출 지점: 썸네일·배지 리스너 2곳 + 측정 결과 저장 1곳(범위 밖, 유지)
        assertEquals("자동 호출이 남지 않도록 호출 지점은 3곳만 있어야 합니다: $callLines",
            3, callLines.size)

        val measureBlock = text.substringAfter("private fun handleMeasureResult")
            .substringBefore("// ------------------------------------------------------------------ 세션 표시")
        assertTrue("측정 결과 저장 경로의 시트 호출은 이번 지시 범위 밖이라 그대로 둡니다",
            measureBlock.contains("openExportSheet(focusShotId = shot.id)"))
    }

    // ---------------------------------------------------------------- ② 눌렀을 때만 열림 (Robolectric)

    @Test
    fun tappingThumbOpensExportSheet() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        shadowOf(Looper.getMainLooper()).idle()
        val session = MainActivity::class.java.getDeclaredField("session")
            .apply { isAccessible = true }.get(activity) as ShotSession
        session.add(WatermarkTemplate.INBOUND_CHECK, 1_790_000_000_000L, zone, siteName = "도림리 창고")
        assertEquals(1, session.size)

        val thumb = activity.findViewById<View>(R.id.btnThumb)
        thumb.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("썸네일을 누르면 촬영 결과 시트가 열려야 합니다", dialog)
        assertNotNull("결과 시트에 목록 초기화 버튼이 있어야 합니다",
            dialog.findViewById<TextView>(R.id.btnSheetClear))
    }

    @Test
    fun tappingCountBadgeOpensExportSheet() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        shadowOf(Looper.getMainLooper()).idle()
        val session = MainActivity::class.java.getDeclaredField("session")
            .apply { isAccessible = true }.get(activity) as ShotSession
        session.add(WatermarkTemplate.INBOUND_CHECK, 1_790_000_000_000L, zone)
        session.add(WatermarkTemplate.WORK_DONE, 1_790_000_060_000L, zone)

        val badge = activity.findViewById<TextView>(R.id.btnCountBadge)
        badge.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("장수 배지를 누르면 촬영 결과 시트가 열려야 합니다", dialog)
        assertNotNull(dialog.findViewById<TextView>(R.id.btnSheetClear))
    }

    // ---------------------------------------------------------------- ③ 문구

    @Test
    fun dateSavedString_followsKoreanAndEnglish() {
        val ko = themed()
        val koSaved = ko.getString(R.string.date_saved)
        assertTrue("한국어 안내는 ~습니다/~입니다 체여야 합니다: $koSaved", koSaved.endsWith("니다."))
        assertTrue("안내에 썸네일·장수 배지로 여는 방법이 들어가야 합니다", koSaved.contains("썸네일"))
        assertTrue(koSaved.contains("장수 배지"))

        val enConfig = Configuration(ko.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        val en = ko.createConfigurationContext(enConfig)
        val enSaved = en.getString(R.string.date_saved)
        assertTrue(enSaved.isNotBlank())
        assertTrue("영어 안내에도 thumbnail 안내가 들어가야 합니다", enSaved.contains("thumbnail"))
        assertTrue(enSaved.contains("count badge"))

        val koHelp = ko.getString(R.string.help_usage_body)
        assertFalse("도움말에 '촬영 직후 자동으로 시트가 열린다'는 옛 설명이 남으면 안 됩니다",
            koHelp.contains("촬영 직후 결과 시트"))
        assertTrue(koHelp.contains("썸네일"))
        val enHelp = en.getString(R.string.help_usage_body)
        assertTrue(enHelp.contains("thumbnail"))
    }
}
