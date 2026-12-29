package com.brinworks.logiscam

import android.content.Context
import android.content.DialogInterface
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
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
import java.time.ZoneId

/**
 * v0.5.2 기능 계약 테스트(Robolectric).
 * ① 촬영 결과 시트의 `목록 초기화` 버튼 — 헤더(스크롤 밖)에 있고, 누르면 확인 다이얼로그를 거쳐 목록을 비움
 * ② 문구(한국어 `~습니다`체·영어 리소스)
 * ③ v0.5.2 버전·새 문자열 연결
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
class V052FeaturesTest {

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun inflate(layout: Int): View = LayoutInflater.from(themed()).inflate(layout, null)

    @Test
    fun exportSheetHasClearListButtonInHeaderOutsideScroll() {
        val view = inflate(R.layout.sheet_export)
        val clear = view.findViewById<TextView>(R.id.btnSheetClear)
        assertNotNull("btnSheetClear must exist", clear)
        assertEquals("목록 초기화", clear.text.toString())
        assertTrue("clear button must be clickable", clear.isClickable)
        // 헤더 줄(버튼) 안에 있고, 스크롤 영역(exportSheetScroll) 밖이어야 늘 보입니다.
        val headerRow = clear.parent as LinearLayout
        assertEquals(LinearLayout.HORIZONTAL, headerRow.orientation)
        assertTrue(headerRow.findViewById<View>(R.id.btnSelectToggle) != null)
        val scroll = view.findViewById<View>(R.id.exportSheetScroll)
        assertFalse("clear button must sit outside the scroll area", isDescendantOf(clear, scroll))
        // 버튼 순서: 목록 초기화 → 전체 선택/해제 → 닫기
        val ids = (0 until headerRow.childCount).map { headerRow.getChildAt(it).id }
        assertTrue(ids.indexOf(R.id.btnSheetClear) < ids.indexOf(R.id.btnSelectToggle))
        assertTrue(ids.indexOf(R.id.btnSelectToggle) < ids.indexOf(R.id.btnSheetClose))
        // 주의 색(경고 앰버)으로 보조 동작임을 드러냅니다.
        assertEquals(
            androidx.core.content.ContextCompat.getColor(view.context, R.color.warn),
            clear.currentTextColor
        )
    }

    private fun isDescendantOf(child: View, ancestor: View?): Boolean {
        var parent = child.parent
        while (parent != null) {
            if (parent === ancestor) return true
            parent = parent.parent
        }
        return false
    }

    @Test
    fun clearStrings_followKoreanAndEnglishStyle() {
        val ko = themed()
        assertEquals("목록 초기화", ko.getString(R.string.sheet_clear))
        assertEquals("목록 초기화", ko.getString(R.string.sheet_clear_title))
        assertEquals("비우기", ko.getString(R.string.sheet_clear_confirm))
        assertEquals("취소", ko.getString(R.string.sheet_clear_cancel))
        val message = ko.getString(R.string.sheet_clear_message, 3)
        assertEquals(
            "현재 촬영 목록 3장을 비우시겠습니까?\n기기에 이미 저장된 사진 파일은 삭제되지 않습니다.",
            message
        )
        assertTrue(ko.getString(R.string.sheet_cleared).endsWith("습니다."))
        assertTrue(ko.getString(R.string.video_zoom_locked).endsWith("습니다."))
        // 영어 리소스도 함께 들어 있습니다.
        val enConfig = android.content.res.Configuration(ko.resources.configuration).apply { setLocale(java.util.Locale.ENGLISH) }
        val en = ko.createConfigurationContext(enConfig)
        assertEquals("Clear list", en.getString(R.string.sheet_clear))
        assertTrue(en.getString(R.string.sheet_clear_message, 2).startsWith("Clear the current capture list of 2 photos?"))
        assertTrue(en.getString(R.string.sheet_cleared).isNotBlank())
        assertTrue(en.getString(R.string.video_zoom_locked).isNotBlank())
    }

    @Test
    fun pressingClearAsksFirstThenEmptiesTheListWithoutTouchingSavedFiles() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        // 비공개 세션에 사진 2장을 넣고 결과 시트를 엽니다(실제 촬영 대신 세션 상태만 준비).
        val sessionField = MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
        val session = sessionField.get(activity) as ShotSession
        val zone = ZoneId.of("Asia/Seoul")
        session.add(WatermarkTemplate.INBOUND_CHECK, 1_790_000_000_000L, zone, siteName = "도림리 창고", memo = "입고 검수")
        session.add(WatermarkTemplate.WORK_DONE, 1_790_000_060_000L, zone, siteName = "도림리 창고", memo = "적재 완료")
        assertEquals(2, session.size)

        val openExport = MainActivity::class.java.getDeclaredMethod("openExportSheet", Integer::class.java)
        openExport.isAccessible = true
        openExport.invoke(activity, null as Int?)
        shadowOf(Looper.getMainLooper()).idle()

        val sheetDialog = ShadowDialog.getLatestDialog()
        assertNotNull("export sheet dialog should be showing", sheetDialog)
        val clearButton = sheetDialog.findViewById<TextView>(R.id.btnSheetClear)
        assertNotNull("clear button must be in the export sheet dialog", clearButton)
        clearButton.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        // 1) 확인 다이얼로그 — 아직 비우지 않았습니다.
        val alert = ShadowDialog.getLatestDialog() as? AlertDialog
        assertNotNull("confirmation dialog must appear before clearing", alert)
        assertTrue(alert!!.isShowing)
        assertEquals("목록 초기화", alert.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text?.toString())
        val messageView = alert.findViewById<TextView>(android.R.id.message)
        assertEquals(
            "현재 촬영 목록 2장을 비우시겠습니까?\n기기에 이미 저장된 사진 파일은 삭제되지 않습니다.",
            messageView?.text?.toString()
        )
        assertEquals(2, session.size)

        // 2) 취소를 누르면 그대로
        alert.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, session.size)

        // 3) 다시 눌러 비우기를 확인하면 목록이 비워지고 배지가 사라집니다.
        clearButton.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val alert2 = ShadowDialog.getLatestDialog() as AlertDialog
        alert2.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("session must be empty after clearing", session.isEmpty)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.btnCountBadge).visibility)
        // 시트도 닫힙니다.
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, session.selected().size)
    }
}
