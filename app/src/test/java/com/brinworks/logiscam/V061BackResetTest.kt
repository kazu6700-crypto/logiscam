package com.brinworks.logiscam

import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.BackAction
import com.brinworks.logiscam.core.BackResetPolicy
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.WatermarkTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.ZoneId
import java.util.Locale

/**
 * v0.6.1 뒤로가기 = 촬영 목록 즉시 초기화 계약 테스트(Robolectric + 순수 Kotlin).
 *
 * ① 정책: 진행 중(촬영·저장·녹화)이면 무시, 사진이 남아 있으면 초기화, 비어 있으면 앱 종료
 * ② 뒤로가기 한 번으로 세션 목록이 즉시 비워지고 앱은 종료되지 않음(확인 팝업 없음)
 * ③ 목록이 비어 있을 때 뒤로가기는 기본 뒤로가기(앱 종료)로 넘어감
 * ④ 촬영 중(isCapturing)에는 목록을 비우지 않고 작업을 보호
 * ⑤ 초기화 뒤 다시 찍은 사진 번호는 이어짐(번호 재사용 없음)
 * ⑥ 문구 리소스(한국어·영어)와 소스 구조(공통 clearCurrentSession·콜백 등록·버전 0.6.1)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
class V061BackResetTest {

    private val zone = ZoneId.of("Asia/Seoul")

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun sessionOf(activity: MainActivity): ShotSession {
        val field = MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
        return field.get(activity) as ShotSession
    }

    private fun setCapturing(activity: MainActivity, value: Boolean) {
        val field = MainActivity::class.java.getDeclaredField("isCapturing").apply { isAccessible = true }
        field.setBoolean(activity, value)
    }

    // ---------------------------------------------------------------- ① 정책

    @Test
    fun policy_ignoresBackWhileBusy() {
        assertEquals(BackAction.IGNORE_BUSY, BackResetPolicy.decide(busy = true, sessionEmpty = false))
        assertEquals(BackAction.IGNORE_BUSY, BackResetPolicy.decide(busy = true, sessionEmpty = true))
    }

    @Test
    fun policy_clearsOnlyWhenShotsExist_andExitsWhenEmpty() {
        assertEquals(BackAction.CLEAR_SESSION, BackResetPolicy.decide(busy = false, sessionEmpty = false))
        assertEquals(BackAction.EXIT, BackResetPolicy.decide(busy = false, sessionEmpty = true))
    }

    // ---------------------------------------------------------------- ② 뒤로가기 = 즉시 초기화

    @Test
    fun backWithShots_clearsListWithoutDialog_andKeepsAppOpen() {
        // 뒤로가기 콜백은 Activity가 STARTED 상태일 때 OnBackPressedDispatcher에 붙으므로 setup()으로 띄웁니다.
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val session = sessionOf(activity)
        session.add(WatermarkTemplate.INBOUND_CHECK, 1_790_000_000_000L, zone, siteName = "도립리 창고")
        session.add(WatermarkTemplate.WORK_DONE, 1_790_000_060_000L, zone, siteName = "도립리 창고")
        assertEquals(2, session.size)

        activity.onBackPressedDispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("뒤로가기 한 번으로 촬영 목록이 비워져야 합니다", session.isEmpty)
        assertEquals(0, session.size)
        assertFalse("목록을 비울 때는 앱을 종료하지 않습니다", activity.isFinishing)
    }

    // ---------------------------------------------------------------- ③ 빈 목록이면 기본 뒤로가기(종료)

    @Test
    fun backWithEmptyList_fallsBackToDefaultBack_exit() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val session = sessionOf(activity)
        assertTrue(session.isEmpty)

        activity.onBackPressedDispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("비울 목록이 없으면 기본 뒤로가기로 앱이 종료되어야 합니다", activity.isFinishing)
    }

    // ---------------------------------------------------------------- ④ 진행 중 작업 보호

    @Test
    fun backWhileCapturing_keepsList_andDoesNotExit() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val session = sessionOf(activity)
        session.add(WatermarkTemplate.INBOUND_CHECK, 1_790_000_000_000L, zone)
        setCapturing(activity, true)

        activity.onBackPressedDispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("촬영 중에는 목록을 비우지 않습니다", 1, session.size)
        assertFalse("촬영 중에는 앱을 종료하지 않습니다", activity.isFinishing)

        // 촬영이 끝나면 같은 뒤로가기가 다시 초기화합니다.
        setCapturing(activity, false)
        activity.onBackPressedDispatcher.onBackPressed()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(session.isEmpty)
        assertFalse(activity.isFinishing)
    }

    // ---------------------------------------------------------------- ⑤ 번호 미재사용·재촬영

    @Test
    fun shotSessionClear_keepsNumberingWithoutReuse() {
        val session = ShotSession()
        session.add(WatermarkTemplate.INBOUND_CHECK, 1_000L, zone)
        session.add(WatermarkTemplate.DEFECT, 2_000L, zone)
        session.add(WatermarkTemplate.WORK_DONE, 3_000L, zone)
        assertEquals(listOf(1, 2, 3), session.all().map { it.id })

        session.clear()
        assertTrue(session.isEmpty)
        assertEquals(0, session.size)

        val again = session.add(WatermarkTemplate.INBOUND_CHECK, 4_000L, zone)
        assertEquals("초기화 뒤에도 사진 번호는 이어져야 합니다(재사용 금지)", 4, again.id)
        assertEquals(1, session.size)
        assertEquals("LOGISCAM_0004_stamp.jpg", again.stampedName())
        assertEquals(listOf(4), session.all().map { it.id })
    }

    // ---------------------------------------------------------------- ⑥ 문구·소스 구조·버전

    @Test
    fun backResetStrings_followKoreanAndEnglish() {
        val ko = themed()
        assertEquals("촬영 목록을 초기화했어요. 기기 사진은 유지됩니다.", ko.getString(R.string.back_reset_cleared))
        assertTrue(ko.getString(R.string.back_reset_busy).endsWith("주세요."))

        val enConfig = Configuration(ko.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        val en = ko.createConfigurationContext(enConfig)
        assertEquals("Shot list cleared. Photos on your device are kept.", en.getString(R.string.back_reset_cleared))
        assertTrue(en.getString(R.string.back_reset_busy).isNotBlank())
    }

    @Test
    fun mainActivitySource_registersBackCallback_andSharesClearCurrentSession() {
        val src = File("src/main/java/com/brinworks/logiscam/MainActivity.kt")
        assertTrue("MainActivity.kt not found at ${src.absolutePath}", src.isFile)
        val text = src.readText()

        assertTrue("뒤로가기 콜백을 OnBackPressedDispatcher에 등록해야 합니다",
            text.contains("onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true)"))
        assertTrue("공통 초기화 메서드 clearCurrentSession()이 있어야 합니다",
            text.contains("private fun clearCurrentSession()"))
        assertTrue("정책(BackResetPolicy.decide)으로 뒤로가기 동작을 정해야 합니다",
            text.contains("BackResetPolicy.decide("))

        // v0.5.2 `목록 초기화` 버튼과 v0.6.1 뒤로가기가 같은 clearCurrentSession()을 씁니다.
        val clearBlock = text.substringAfter("btnSheetClear.setOnClickListener")
            .substringBefore("btnSheetPdf.setOnClickListener")
        assertTrue("btnSheetClear는 clearCurrentSession()을 호출해야 합니다", clearBlock.contains("clearCurrentSession()"))
        assertFalse("btnSheetClear에 중복된 session.clear()가 남으면 안 됩니다", clearBlock.contains("session.clear()"))

        // v0.6.1 뒤로가기 콜백도 clearCurrentSession()을 호출하고 스낵바 문구를 보여 줍니다.
        val backBlock = text.substringAfter("private fun registerBackToResetCallback()")
            .substringBefore("private fun isCaptureBusy()")
        assertTrue(backBlock.contains("clearCurrentSession()"))
        assertTrue(backBlock.contains("R.string.back_reset_cleared"))
        assertTrue(backBlock.contains("R.string.back_reset_busy"))
        assertTrue(backBlock.contains("isEnabled = false"))
        assertTrue(backBlock.contains("onBackPressedDispatcher.onBackPressed()"))
    }

    @Test
    // v0.10.0에서 버전이 30 / 0.10.0으로 올라갔습니다(뒤로가기 초기화 기능은 그대로).
    fun appVersion_isV0100() {
        val gradle = File("build.gradle.kts")
        assertTrue("app/build.gradle.kts not found", gradle.isFile)
        val text = gradle.readText()
        assertTrue(text.contains("versionCode = 30"))
        assertTrue(text.contains("versionName = \"0.10.0\""))
        assertTrue("패키지명은 유지되어야 합니다", text.contains("applicationId = \"com.brinworks.logiscam\""))
    }
}
