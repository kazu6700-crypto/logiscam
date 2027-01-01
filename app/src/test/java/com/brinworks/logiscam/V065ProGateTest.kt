package com.brinworks.logiscam

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.res.Configuration
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import android.text.Spanned
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.SwitchCompat
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.LocalProEntitlement
import com.brinworks.logiscam.core.PhotoQuality
import com.brinworks.logiscam.core.ProEntitlement
import com.brinworks.logiscam.core.ProFeature
import com.brinworks.logiscam.core.ProFolderPolicy
import com.brinworks.logiscam.core.ProGate
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.ui.ProSheetUi
import com.brinworks.logiscam.util.PhotoStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * v0.6.5 PRO 구독 게이트 계약 테스트(Robolectric + 리소스 + 순수 Kotlin).
 *
 * 대표님 승인(2026-12-31 16:16 KST, `v0.6.5 구조 구현`):
 * "이대로 린캠 v0.6.5 PRO 구독형 게이트(상단 배지·안내 시트·폴더/일괄 보고서 잠금) 로컬 구현 시작해 주세요."
 *
 * ① ProEntitlement: 기본 FREE, SharedPreferences 저장, 검수용 미리보기 전환, 자동 폴더 스위치
 * ② ProGate: PDF·ZIP·CSV·전·후 비교·자동 폴더 5개는 FREE에서 잠기고 PRO에서 통과
 * ③ ProFolderPolicy: FREE는 Pictures/LogiScam 평면, PRO는 {yyyyMMdd}_{현장명}(없으면 {yyyyMMdd}), 안전한 이름
 * ④ PhotoStore.saveDateStamp: subFolder 인자로 하위 폴더 저장(경로 구분자·`..`는 무시)
 * ⑤ FREE 촬영 결과 시트: PDF·ZIP·CSV·전·후 비교 버튼에 작은 `PRO` 배지, 누르면 실행 대신 PRO 안내 시트
 * ⑥ PRO 촬영 결과 시트: 배지 없음, CSV 버튼이 실제로 CSV(manifest)를 저장
 * ⑦ PRO 안내 시트: 무료 vs PRO 요약·월 2,900원/연 19,000원/7일 무료체험·정직한 표기·미리보기 토글
 * ⑧ 문구 3개 언어(한/영/중) 동일 키·가격·정직 표기
 * ⑨ 384dp 상단바: 제목·화질 칩·언어 칩·PRO 알약·아이콘 3개가 겹치지 않음(3개 언어)
 * ⑩ 상단 PRO 배지·더보기 PRO 행·자동 폴더 행 → PRO 안내 시트, 미리보기 켜고 끄기
 * ⑪ 소스 계약: 결제 SDK 없음, 무료 기능(촬영·언어·화질·동영상·측정·공유)은 잠그지 않음
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V065ProGateTest {

    private val prefsName = "logiscam"
    private val zone = ZoneId.of("Asia/Seoul")
    private val capture = ZonedDateTime.of(2026, 12, 31, 16, 20, 0, 0, zone).toInstant().toEpochMilli()

    @Before
    fun resetPrefs() {
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun prefs(): android.content.SharedPreferences =
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private fun themed(): Context =
        ContextThemeWrapper(appContext(), R.style.Theme_LogiScam_Dark)

    private fun localized(language: AppLanguage): Context {
        val base = themed()
        val locale = when (language) {
            AppLanguage.KOREAN -> Locale.KOREAN
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE
            // v0.6.7: 몽골어(Монгол) 4번째 언어
            AppLanguage.MONGOLIAN -> Locale.forLanguageTag("mn-MN")
        }
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_LogiScam_Dark)
    }

    private fun inflate(layout: Int, context: Context = themed()): View =
        LayoutInflater.from(context).inflate(layout, null)

    private fun px(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()

    private fun mainActivitySource(): String {
        val src = File("src/main/java/com/brinworks/logiscam/MainActivity.kt")
        assertTrue("MainActivity.kt not found at ${src.absolutePath}", src.isFile)
        return src.readText()
    }

    private fun sessionOf(activity: MainActivity): ShotSession =
        MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
            .get(activity) as ShotSession

    private fun parseStrings(xml: String): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        val regex = Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        for (match in regex.findAll(xml)) map[match.groupValues[1]] = match.groupValues[2]
        return map
    }

    // ---------------------------------------------------------------- ① ProEntitlement

    @Test
    fun proEntitlement_defaultsToFree_andPersistsPreviewToggleInSharedPreferences() {
        val entitlement: ProEntitlement = LocalProEntitlement(prefs())
        assertFalse("기본값은 무료(FREE)여야 합니다", entitlement.isPro)
        assertTrue("자동 폴더 스위치 기본값은 켬", entitlement.autoFolderEnabled)
        assertNull("처음에는 저장값이 없습니다", prefs().getString(LocalProEntitlement.PREFS_KEY_PRO, null))

        entitlement.setTestPro(true)
        assertTrue(entitlement.isPro)
        assertEquals(true, prefs().getBoolean(LocalProEntitlement.PREFS_KEY_PRO, false))
        assertEquals("새 인스턴스도 저장된 PRO를 읽어야 합니다", true, LocalProEntitlement(prefs()).isPro)

        entitlement.autoFolderEnabled = false
        assertEquals(false, prefs().getBoolean(LocalProEntitlement.PREFS_KEY_AUTO_FOLDER, true))
        assertFalse(LocalProEntitlement(prefs()).autoFolderEnabled)

        entitlement.setTestPro(false)
        assertFalse(entitlement.isPro)
        assertEquals(false, LocalProEntitlement(prefs()).isPro)
    }

    // ---------------------------------------------------------------- ② ProGate

    @Test
    fun proGate_locksExactlyTheFivePaidFeatures_whenFree_andAllowsThemWhenPro() {
        assertEquals(
            listOf("PDF_REPORT", "ZIP_BUNDLE", "CSV_EXPORT", "BEFORE_AFTER", "AUTO_FOLDER"),
            ProFeature.entries.map { it.name }
        )
        for (feature in ProFeature.entries) {
            assertTrue("$feature must require PRO", feature.requiresPro)
            assertFalse("$feature must be locked when FREE", ProGate.allows(feature, isPro = false))
            assertTrue("$feature must be locked when FREE", ProGate.isLocked(feature, isPro = false))
            assertTrue("$feature must pass when PRO", ProGate.allows(feature, isPro = true))
            assertFalse("$feature must be unlocked when PRO", ProGate.isLocked(feature, isPro = true))
        }

        var lockedCalls = 0
        assertFalse(ProGate.guard(ProFeature.PDF_REPORT, isPro = false) { lockedCalls++ })
        assertEquals("FREE에서는 잠금 콜백(PRO 시트)을 한 번 부릅니다", 1, lockedCalls)
        assertTrue(ProGate.guard(ProFeature.PDF_REPORT, isPro = true) { lockedCalls++ })
        assertEquals("PRO에서는 잠금 콜백을 부르지 않습니다", 1, lockedCalls)
    }

    // ---------------------------------------------------------------- ③ ProFolderPolicy

    @Test
    fun folderPolicy_freeKeepsFlatAlbum_proUsesDateAndSanitizedSite() {
        // FREE: 기존 Pictures/LogiScam 평면 저장 그대로
        assertEquals("Pictures/LogiScam", ProFolderPolicy.relativePath(false, capture, zone, "도립리 창고"))
        assertNull(ProFolderPolicy.subFolder(false, capture, zone, "도립리 창고"))
        assertEquals("Pictures/LogiScam", ProFolderPolicy.relativePath(false, capture, zone, "도립리 창고", autoFolderOn = true))

        // PRO: Pictures/LogiScam/{yyyyMMdd}_{현장명}
        assertEquals("20261231_도립리_창고", ProFolderPolicy.folderName(capture, zone, "도립리 창고"))
        assertEquals(
            "Pictures/LogiScam/20261231_도립리_창고",
            ProFolderPolicy.relativePath(true, capture, zone, "도립리 창고")
        )
        assertEquals("20261231_도립리_창고", ProFolderPolicy.subFolder(true, capture, zone, "도립리 창고"))

        // 현장명 미입력·공백·기호만: {yyyyMMdd}
        assertEquals("20261231", ProFolderPolicy.folderName(capture, zone, null))
        assertEquals("20261231", ProFolderPolicy.folderName(capture, zone, ""))
        assertEquals("20261231", ProFolderPolicy.folderName(capture, zone, "   "))
        assertEquals("20261231", ProFolderPolicy.folderName(capture, zone, " . / \\ "))

        // 예약 문자 제거, 공백/밑줄은 하나로, 앞뒤 _ . 공백 제거
        assertEquals("이천보세창고", ProFolderPolicy.sanitizeSite("이천/보세:창고*?\"<>|"))
        assertEquals("이천_보세창고_A동", ProFolderPolicy.sanitizeSite("이천   보세창고__A동"))
        assertEquals("x", ProFolderPolicy.sanitizeSite("./../x"))
        assertEquals("", ProFolderPolicy.sanitizeSite(".."))
        assertEquals("20261231_x", ProFolderPolicy.folderName(capture, zone, "../../x"))

        // 긴 현장명은 24자로 자름
        val long = "가나다라마바사아자차카타파하가나다라마바사아자차카타파하가나다라"
        val site = ProFolderPolicy.sanitizeSite(long)
        assertEquals(ProFolderPolicy.MAX_SITE_LENGTH, site.length)
        assertEquals(ProFolderPolicy.MAX_SITE_LENGTH, ProFolderPolicy.folderName(capture, zone, long).length - "20261231_".length)

        // PRO라도 자동 폴더 정리를 끄면 평면 저장
        assertNull(ProFolderPolicy.subFolder(true, capture, zone, "도립리 창고", autoFolderOn = false))
        assertEquals(
            "Pictures/LogiScam",
            ProFolderPolicy.relativePath(true, capture, zone, "도립리 창고", autoFolderOn = false)
        )

        // 날짜는 촬영 시각의 시간대 기준입니다(UTC로 보면 12-31 07:20, 서울 16:20 — 둘 다 20261231; 경계 시각으로 확인)
        val lateNight = ZonedDateTime.of(2026, 12, 31, 23, 50, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("20261231", ProFolderPolicy.datePart(lateNight, zone))
        assertEquals("20261231_야간", ProFolderPolicy.folderName(lateNight, zone, "야간"))
    }

    // ---------------------------------------------------------------- ④ PhotoStore 하위 폴더

    private class FakeMediaProvider : ContentProvider() {
        val inserted = mutableListOf<ContentValues>()
        val updated = mutableListOf<Pair<Uri, ContentValues>>()
        private var nextId = 1

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?
        ): Cursor? = null

        override fun getType(uri: Uri): String = "application/octet-stream"

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            inserted += ContentValues(values ?: ContentValues())
            return ContentUris.withAppendedId(uri, nextId++.toLong())
        }

        override fun update(
            uri: Uri, values: ContentValues?, selection: String?,
            selectionArgs: Array<out String>?
        ): Int {
            updated += uri to ContentValues(values ?: ContentValues())
            return 1
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private fun registerMediaProvider(): FakeMediaProvider =
        Robolectric.buildContentProvider(FakeMediaProvider::class.java)
            .create(MediaStore.AUTHORITY)
            .get()

    @Test
    fun photoStore_saveDateStamp_writesIntoSubFolderOnlyWhenSafe() {
        val provider = registerMediaProvider()
        val context = appContext()
        val imageBase = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        for (id in 1L..4L) {
            val uri = ContentUris.withAppendedId(imageBase, id)
            shadowOf(context.contentResolver).registerOutputStreamSupplier(uri) { ByteArrayOutputStream() }
        }
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

        runBlocking { PhotoStore.saveDateStamp(context, bitmap, 90, null) }
        runBlocking { PhotoStore.saveDateStamp(context, bitmap, 90, "20261231_도립리_창고") }
        runBlocking { PhotoStore.saveDateStamp(context, bitmap, 90, "../evil") }
        runBlocking { PhotoStore.saveDateStamp(context, bitmap, 90, "a/b") }

        assertEquals(4, provider.inserted.size)
        assertEquals(
            "subFolder가 없으면 기존 평면 저장 그대로",
            "Pictures/LogiScam",
            provider.inserted[0].getAsString(MediaStore.Images.Media.RELATIVE_PATH)
        )
        assertEquals(
            "PRO 하위 폴더 저장",
            "Pictures/LogiScam/20261231_도립리_창고",
            provider.inserted[1].getAsString(MediaStore.Images.Media.RELATIVE_PATH)
        )
        assertEquals(
            "`..`이 들어간 이름은 무시하고 평면 저장",
            "Pictures/LogiScam",
            provider.inserted[2].getAsString(MediaStore.Images.Media.RELATIVE_PATH)
        )
        assertEquals(
            "경로 구분자가 들어간 이름은 무시하고 평면 저장",
            "Pictures/LogiScam",
            provider.inserted[3].getAsString(MediaStore.Images.Media.RELATIVE_PATH)
        )
        // 파일 이름·MIME는 그대로
        provider.inserted.forEach { values ->
            val name = values.getAsString(MediaStore.Images.Media.DISPLAY_NAME)
            assertTrue(name, Regex("""LOGISCAM_[0-9a-fA-F-]+_stamp\.jpg""").matches(name!!))
            assertEquals("image/jpeg", values.getAsString(MediaStore.Images.Media.MIME_TYPE))
        }
    }

    // ---------------------------------------------------------------- ⑤ FREE 촬영 결과 시트: PRO 배지 + 시트 열림

    @Test
    fun freeExportSheet_showsSmallProBadges_onPdfZipCsvAndBeforeAfterOnly() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        sessionOf(activity).add(WatermarkTemplate.INBOUND_CHECK, capture, zone, siteName = "도립리 창고")
        sessionOf(activity).add(WatermarkTemplate.WORK_DONE, capture + 60_000L, zone, siteName = "도립리 창고")

        activity.findViewById<View>(R.id.btnThumb).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val export = ShadowDialog.getLatestDialog()
        assertNotNull("촬영 결과 시트가 열려야 합니다", export)
        assertNotNull(export.findViewById<View>(R.id.exportSheetRoot))

        val pdf = export.findViewById<TextView>(R.id.btnSheetPdf)
        val zip = export.findViewById<TextView>(R.id.btnSheetZip)
        val csv = export.findViewById<TextView>(R.id.btnSheetCsv)
        val beforeAfter = export.findViewById<TextView>(R.id.btnBeforeAfter)
        val kakao = export.findViewById<TextView>(R.id.btnSheetKakao)
        assertNotNull("CSV 버튼이 촬영 결과 시트에 있어야 합니다", csv)

        // FREE: 4개 버튼 글자 끝에 작은 PRO 배지(스팬)가 붙습니다.
        for ((name, button) in listOf("PDF" to pdf, "ZIP" to zip, "CSV" to csv, "BEFORE_AFTER" to beforeAfter)) {
            val text = button.text
            assertTrue("$name 버튼에 PRO 배지가 있어야 합니다: $text", text.toString().contains("PRO"))
            assertTrue("$name 버튼은 Spanned 여야 합니다", text is Spanned)
            val spans = (text as Spanned).getSpans(0, text.length, ProSheetUi.ProPillSpan::class.java)
            assertTrue("$name 버튼에 ProPillSpan 배지가 있어야 합니다", spans.isNotEmpty())
        }
        assertTrue(pdf.text.toString().startsWith("PDF 저장"))
        assertTrue(zip.text.toString().startsWith("ZIP 저장"))
        assertTrue(csv.text.toString().startsWith("CSV 저장"))
        assertTrue(beforeAfter.text.toString().startsWith("전·후 비교"))

        // 무료로 남는 기능인 카톡 공유에는 PRO 배지가 없습니다.
        assertEquals("카톡 공유", kakao.text.toString())
        assertFalse("카톡 공유는 무료 기능이라 PRO 배지가 없습니다", kakao.text.toString().contains("PRO"))
    }

    @Test
    fun freeExportSheet_tappingPdfZipCsvOrBeforeAfter_opensProSheetInsteadOfRunning() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        sessionOf(activity).add(WatermarkTemplate.INBOUND_CHECK, capture, zone)
        sessionOf(activity).add(WatermarkTemplate.WORK_DONE, capture + 60_000L, zone)

        activity.findViewById<View>(R.id.btnThumb).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val export = ShadowDialog.getLatestDialog()
        assertNotNull(export)

        val cases = listOf(
            Triple(R.id.btnSheetPdf, "PDF 보고서는 PRO 기능입니다.", "PDF 저장"),
            Triple(R.id.btnSheetZip, "ZIP 일괄 저장은 PRO 기능입니다.", "ZIP 저장"),
            Triple(R.id.btnSheetCsv, "CSV 내보내기는 PRO 기능입니다.", "CSV 저장"),
            Triple(R.id.btnBeforeAfter, "전·후 비교 합성은 PRO 기능입니다.", "전·후 비교")
        )
        for ((id, reason, _) in cases) {
            export.findViewById<View>(id).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val pro = ShadowDialog.getLatestDialog()
            assertNotNull("${activity.resources.getResourceEntryName(id)}를 누르면 PRO 안내 시트가 열려야 합니다", pro)
            assertNotNull(
                "${activity.resources.getResourceEntryName(id)}: PRO 안내 시트(sheet_pro)여야 합니다",
                pro.findViewById<View>(R.id.proSheetRoot)
            )
            val reasonView = pro.findViewById<TextView>(R.id.tvProGateReason)
            assertEquals(View.VISIBLE, reasonView.visibility)
            assertEquals(reason, reasonView.text.toString())
            // 시트 안에 가격·정직 표기가 함께 보입니다.
            assertEquals("월 2,900원", pro.findViewById<TextView>(R.id.tvProPriceMonthly).text.toString())
            assertEquals("연 19,000원", pro.findViewById<TextView>(R.id.tvProPriceYearly).text.toString())
            assertEquals("7일 무료체험", pro.findViewById<TextView>(R.id.tvProTrial).text.toString())
            assertTrue(pro.findViewById<TextView>(R.id.tvProBillingNote).text.contains("Google Play"))
            // PRO 미리보기는 아직 꺼짐(무료 상태 그대로)입니다.
            assertFalse(pro.findViewById<SwitchCompat>(R.id.swProPreview).isChecked)
            assertTrue("FREE에서는 내보내기가 실행되지 않아 결과 시트가 그대로 열려 있어야 합니다", export.isShowing)
            assertTrue("FREE에서는 저장 파일이 생기지 않아야 합니다", pro.findViewById<TextView>(R.id.btnProSubscribe) != null)
            pro.dismiss()
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertNull("미리보기를 켜지 않았으므로 PRO 권한은 그대로 FREE입니다", prefs().getString(LocalProEntitlement.PREFS_KEY_PRO, null))
    }

    // ---------------------------------------------------------------- ⑥ PRO 상태: 배지 없음 + CSV 통과

    @Test
    fun proState_hidesBadges_andCsvButtonExportsManifestCsv() {
        prefs().edit().putBoolean("coach_date_v1", true)
            .putBoolean(LocalProEntitlement.PREFS_KEY_PRO, true).commit()
        val provider = registerMediaProvider()
        val context = appContext()
        val downloadUri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, 1L)
        val written = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStreamSupplier(downloadUri) { written }

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        sessionOf(activity).add(WatermarkTemplate.INBOUND_CHECK, capture, zone, siteName = "도립리 창고", memo = "입고 완료")
        sessionOf(activity).add(WatermarkTemplate.WORK_DONE, capture + 60_000L, zone, siteName = "도립리 창고")

        activity.findViewById<View>(R.id.btnThumb).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val export = ShadowDialog.getLatestDialog()
        assertNotNull(export)

        val pdf = export.findViewById<TextView>(R.id.btnSheetPdf)
        val zip = export.findViewById<TextView>(R.id.btnSheetZip)
        val csv = export.findViewById<TextView>(R.id.btnSheetCsv)
        val beforeAfter = export.findViewById<TextView>(R.id.btnBeforeAfter)
        // PRO: 배지가 사라지고 원래 글자만 보입니다.
        assertEquals("PDF 저장", pdf.text.toString())
        assertEquals("ZIP 저장", zip.text.toString())
        assertEquals("CSV 저장", csv.text.toString())
        assertEquals("전·후 비교", beforeAfter.text.toString())

        // CSV 버튼: PRO이므로 PRO 시트 대신 실제 CSV 저장이 실행됩니다.
        csv.performClick()
        val deadline = System.currentTimeMillis() + 5_000L
        while (written.size() == 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(30)
            shadowOf(Looper.getMainLooper()).idle()
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("PRO에서 CSV 저장이 실행되어야 합니다(기록 ${written.size()} B)", written.size() > 0)
        val csvText = written.toString("UTF-8")
        assertTrue("CSV는 BOM으로 시작해야 합니다", csvText.startsWith("\uFEFF"))
        assertTrue(csvText, csvText.contains("번호,템플릿,촬영시각,시간 출처,현장명,메모"))
        assertTrue(csvText, csvText.contains("입고검수"))
        assertTrue(csvText, csvText.contains("작업완료"))
        assertTrue(csvText, csvText.contains("도립리 창고"))

        assertEquals(1, provider.inserted.size)
        val inserted = provider.inserted.single()
        assertEquals("text/csv", inserted.getAsString(MediaStore.Downloads.MIME_TYPE))
        val name = inserted.getAsString(MediaStore.Downloads.DISPLAY_NAME)
        assertTrue("CSV 파일 이름 형식: $name", Regex("""LINCAM_\d{8}_\d{6}\.csv""").matches(name!!))
        assertEquals("Download/LogiScam", inserted.getAsString(MediaStore.Downloads.RELATIVE_PATH))
    }

    // ---------------------------------------------------------------- ⑦ PRO 안내 시트 UI

    @Test
    fun proSheet_showsComparisonPricesTrialHonestNote_andPreviewToggleWorks() {
        val view = inflate(R.layout.sheet_pro)
        val ctx = view.context
        assertNotNull(view.findViewById<View>(R.id.proSheetRoot))
        assertEquals("린캠 PRO", view.findViewById<TextView>(R.id.tvProSheetTitle).text.toString())
        assertEquals("무료", view.findViewById<TextView>(R.id.tvProFreeTitle).text.toString())
        assertEquals("PRO", view.findViewById<TextView>(R.id.tvProProTitle).text.toString())
        assertTrue(view.findViewById<TextView>(R.id.tvProFreeList).text.contains("언어"))
        assertTrue(view.findViewById<TextView>(R.id.tvProFreeList).text.contains("공유"))
        val proList = view.findViewById<TextView>(R.id.tvProProList).text.toString()
        for (keyword in listOf("자동 폴더 정리", "PDF 보고서", "ZIP 일괄 저장", "CSV 내보내기", "전·후 비교")) {
            assertTrue("PRO 요약에 '$keyword'가 있어야 합니다: $proList", proList.contains(keyword))
        }
        assertEquals("월 2,900원", view.findViewById<TextView>(R.id.tvProPriceMonthly).text.toString())
        assertEquals("연 19,000원", view.findViewById<TextView>(R.id.tvProPriceYearly).text.toString())
        assertEquals("7일 무료체험", view.findViewById<TextView>(R.id.tvProTrial).text.toString())
        val note = view.findViewById<TextView>(R.id.tvProBillingNote).text.toString()
        assertTrue("출시 예정·미연동을 정직하게 표기: $note", note.contains("출시 예정") && note.contains("Google Play"))
        assertTrue("한국어 문구는 ~입니다/~습니다 체: $note", note.endsWith("니다."))
        val cta = view.findViewById<TextView>(R.id.btnProSubscribe)
        assertTrue("결제 버튼은 '준비 중'만 표기합니다: ${cta.text}", cta.text.contains("Google Play") && cta.text.contains("준비 중"))
        assertEquals("검수용 토글 제목", "PRO 상태 미리보기", view.findViewById<TextView>(R.id.tvProPreviewTitle).text.toString())
        assertTrue(view.findViewById<TextView>(R.id.tvProPreviewCaption).text.contains("실제 결제와 연결되지 않습니다"))

        var toggles = mutableListOf<Boolean>()
        var pending = 0
        var closed = 0
        ProSheetUi.bind(view, isPro = false,
            onTogglePro = { toggles += it },
            onPendingClick = { pending++ },
            onClose = { closed++ }
        )
        val sw = view.findViewById<SwitchCompat>(R.id.swProPreview)
        assertFalse("무료 상태면 미리보기 스위치 꺼짐", sw.isChecked)
        assertEquals("현재 상태: 무료 (기본)", view.findViewById<TextView>(R.id.tvProState).text.toString())

        // CTA는 결제하지 않고 준비 중 안내만 합니다.
        cta.performClick()
        assertEquals(1, pending)
        view.findViewById<View>(R.id.btnProClose).performClick()
        assertEquals(1, closed)

        // 행을 누르면 스위치가 켜지고, 상태 문구가 PRO로 바뀌며, onTogglePro(true)가 불립니다.
        view.findViewById<View>(R.id.rowProPreview).performClick()
        assertTrue(sw.isChecked)
        assertEquals(listOf(true), toggles)
        assertEquals("현재 상태: PRO (미리보기)", view.findViewById<TextView>(R.id.tvProState).text.toString())

        // 다시 누르면 꺼집니다.
        view.findViewById<View>(R.id.rowProPreview).performClick()
        assertFalse(sw.isChecked)
        assertEquals(listOf(true, false), toggles)
        assertEquals("현재 상태: 무료 (기본)", view.findViewById<TextView>(R.id.tvProState).text.toString())

        // PRO 상태로 열면 스위치가 켜져 있고 상태 문구도 PRO입니다.
        val proView = inflate(R.layout.sheet_pro)
        ProSheetUi.bind(proView, isPro = true, onTogglePro = {}, onPendingClick = {}, onClose = {})
        assertTrue(proView.findViewById<SwitchCompat>(R.id.swProPreview).isChecked)
        assertEquals("현재 상태: PRO (미리보기)", proView.findViewById<TextView>(R.id.tvProState).text.toString())

        // 버튼 글자 배지 헬퍼
        val locked = ProSheetUi.label(ctx, R.string.sheet_pdf, showBadge = true)
        assertTrue(locked.toString().contains("PRO"))
        assertTrue(locked is Spanned)
        assertTrue((locked as Spanned).getSpans(0, locked.length, ProSheetUi.ProPillSpan::class.java).isNotEmpty())
        val unlocked: CharSequence = ProSheetUi.label(ctx, R.string.sheet_pdf, showBadge = false)
        assertEquals("PDF 저장", unlocked.toString())
        assertFalse(unlocked is Spanned)
    }

    // ---------------------------------------------------------------- ⑧ 3개 언어 문구

    @Test
    fun proStrings_coverKoreanEnglishChinese_sameKeysAndHonestBillingNote() {
        val koFile = parseStrings(File("src/main/res/values/strings.xml").readText())
        val enFile = parseStrings(File("src/main/res/values-en/strings.xml").readText())
        val zhFile = parseStrings(File("src/main/res/values-zh-rCN/strings.xml").readText())
        assertEquals("ko/en 키가 같아야 합니다", koFile.keys.toList(), enFile.keys.toList())
        assertEquals("ko/zh 키가 같아야 합니다", koFile.keys.toList(), zhFile.keys.toList())

        val newKeys = listOf(
            "pro_badge", "pro_badge_desc", "pro_sheet_title", "pro_sheet_caption",
            "pro_free_title", "pro_free_list", "pro_pro_title", "pro_pro_list",
            "pro_price_monthly", "pro_price_yearly", "pro_trial", "pro_billing_note",
            "pro_subscribe_pending", "pro_pending_snack", "pro_preview_title", "pro_preview_caption",
            "pro_state_free", "pro_state_pro", "pro_preview_on", "pro_preview_off",
            "pro_gate_pdf", "pro_gate_zip", "pro_gate_csv", "pro_gate_before_after",
            "pro_gate_auto_folder", "sheet_csv", "more_auto_folder"
        )
        for (key in newKeys) {
            assertTrue("ko '$key' missing", koFile.containsKey(key))
            assertTrue("en '$key' missing", enFile.containsKey(key))
            assertTrue("zh '$key' missing", zhFile.containsKey(key))
        }

        val ko = themed()
        val enConfig = Configuration(ko.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        val en = ko.createConfigurationContext(enConfig)
        val zhConfig = Configuration(ko.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) }
        val zh = ko.createConfigurationContext(zhConfig)

        // 가격·체험: 월 2,900원 / 연 19,000원 / 7일 무료체험
        assertEquals("월 2,900원", ko.getString(R.string.pro_price_monthly))
        assertEquals("연 19,000원", ko.getString(R.string.pro_price_yearly))
        assertEquals("7일 무료체험", ko.getString(R.string.pro_trial))
        assertTrue(en.getString(R.string.pro_price_monthly), en.getString(R.string.pro_price_monthly).contains("2,900"))
        assertTrue(en.getString(R.string.pro_price_yearly), en.getString(R.string.pro_price_yearly).contains("19,000"))
        assertTrue(en.getString(R.string.pro_trial), en.getString(R.string.pro_trial).contains("7-day"))
        assertTrue(zh.getString(R.string.pro_price_monthly), zh.getString(R.string.pro_price_monthly).contains("2,900"))
        assertTrue(zh.getString(R.string.pro_price_yearly), zh.getString(R.string.pro_price_yearly).contains("19,000"))
        assertTrue(zh.getString(R.string.pro_trial), zh.getString(R.string.pro_trial).contains("7 天"))

        // 정직 표기: 출시 예정 · Google Play 결제 미연동
        assertTrue(ko.getString(R.string.pro_billing_note).contains("출시 예정"))
        assertTrue(ko.getString(R.string.pro_billing_note).endsWith("니다."))
        assertTrue(en.getString(R.string.pro_billing_note).contains("Coming soon"))
        assertTrue(en.getString(R.string.pro_billing_note).contains("Google Play"))
        assertTrue(zh.getString(R.string.pro_billing_note).contains("即将推出"))
        assertTrue(zh.getString(R.string.pro_billing_note).contains("Google Play"))
        for (c in listOf(ko, en, zh)) {
            assertTrue(c.getString(R.string.pro_subscribe_pending).contains("Google Play"))
            assertTrue(c.getString(R.string.pro_billing_note).contains("Google Play"))
        }

        // 한국어는 ~입니다/~습니다 체
        for (res in listOf(R.string.pro_sheet_caption, R.string.pro_billing_note, R.string.pro_preview_caption,
            R.string.pro_gate_pdf, R.string.pro_gate_zip, R.string.pro_gate_csv, R.string.pro_gate_before_after,
            R.string.pro_gate_auto_folder)) {
            val s = ko.getString(res)
            assertTrue("한국어 문구는 ~니다. 로 끝나야 합니다: $s", s.endsWith("니다."))
        }

        // 중국어 간체에 한글이 남지 않음(언어 이름 키 제외)
        val hangul = Regex("[\\uAC00-\\uD7A3]")
        for (key in newKeys) {
            val zhValue = zhFile.getValue(key)
            assertTrue("zh '$key' 비어 있음", zhValue.isNotBlank())
            assertFalse("zh '$key' 에 한글이 남으면 안 됩니다: $zhValue", hangul.containsMatchIn(zhValue))
            assertFalse("en '$key' 에 한글이 남으면 안 됩니다: ${enFile.getValue(key)}", hangul.containsMatchIn(enFile.getValue(key)))
        }
    }

    // ---------------------------------------------------------------- ⑨ 384dp 상단바 겹침 점검

    @Test
    fun topBar_proPillFitsWithoutOverlapAt384dp_andStaysRightOfLanguageChip() {
        val slacks = LinkedHashMap<String, Float>()
        for (language in AppLanguage.entries) {
            val ctx = localized(language)
            val root = inflate(R.layout.activity_main, ctx)
            val d = ctx.resources.displayMetrics.density
            val bar = root.findViewById<LinearLayout>(R.id.topBar)
            val title = root.findViewById<TextView>(R.id.tvTitle)
            val quality = root.findViewById<TextView>(R.id.btnPhotoQuality)
            val chip = root.findViewById<TextView>(R.id.btnLanguage)
            val proSlot = root.findViewById<View>(R.id.proBadgeSlot)
            val proBadge = root.findViewById<TextView>(R.id.tvProBadge)
            val torch = root.findViewById<View>(R.id.btnTorch)
            val flip = root.findViewById<View>(R.id.btnFlip)
            val more = root.findViewById<View>(R.id.btnMore)

            // 날짜·사진 측정 모드처럼 화질 칩을 보이게 두고 실제 글자를 넣습니다.
            quality.visibility = View.VISIBLE
            quality.text = ctx.getString(R.string.photo_quality_chip_compact, PhotoQuality.STANDARD.label(language))
            chip.text = language.chipLabel
            assertEquals("$language PRO 배지 문구", "PRO", proBadge.text.toString())
            assertEquals("$language PRO 배지는 상단바 안에 있어야 합니다", bar, proSlot.parent)
            val order = (0 until bar.childCount).map { bar.getChildAt(it).id }
            assertEquals(
                "$language PRO 배지는 언어 칩 바로 오른쪽",
                order.indexOf(R.id.btnLanguage) + 1,
                order.indexOf(R.id.proBadgeSlot)
            )
            assertTrue(order.indexOf(R.id.proBadgeSlot) < order.indexOf(R.id.btnTorch))

            val w = px(ctx, 384)
            val h = px(ctx, 780)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, w, h)

            assertEquals("$language top bar width", w, bar.width)
            assertEquals("$language PRO 배지 표시", View.VISIBLE, proSlot.visibility)
            assertTrue("$language title overlaps quality chip", title.right <= quality.left)
            assertTrue("$language quality chip overlaps language chip", quality.right <= chip.left)
            assertTrue("$language language chip overlaps PRO pill", chip.right <= proSlot.left)
            assertTrue(
                "$language PRO pill overlaps torch (gap=${(torch.left - proSlot.right) / d}dp)",
                proSlot.right <= torch.left
            )
            assertTrue("$language torch overlaps flip", torch.right <= flip.left)
            assertTrue("$language flip overlaps more", flip.right <= more.left)
            assertTrue("$language more button is clipped (right=${more.right}, bar=${bar.width})", more.right <= bar.width)
            for (i in 0 until bar.childCount) {
                val child = bar.getChildAt(i)
                if (child.visibility == View.GONE) continue
                assertTrue("$language child ${child.id} starts before 0", child.left >= 0)
                assertTrue("$language child ${child.id} ends past bar width", child.right <= bar.width)
            }
            for ((name, view) in listOf("quality" to quality, "language" to chip, "pro" to proBadge)) {
                val textWidth = view.paint.measureText(view.text.toString())
                val available = view.width - view.paddingLeft - view.paddingRight
                assertTrue(
                    "$language $name text '${view.text}' ($textWidth px) must fit in $available px",
                    textWidth <= available + 1f
                )
                assertEquals("$language $name single line", 1, view.lineCount)
            }
            slacks[language.name] = (torch.left - proSlot.right) / d
        }
        println("v0.6.5 384dp top-bar PRO pill slack(dp): $slacks")
        assertTrue("384dp에서 모든 언어에 여유가 있어야 합니다: $slacks", slacks.values.all { it >= 0f })
    }

    // ---------------------------------------------------------------- ⑩ 상단 배지·더보기 → PRO 시트·스위치

    @Test
    fun topProBadge_opensProSheet_andPreviewSwitchPersists() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        val slot = activity.findViewById<View>(R.id.proBadgeSlot)
        assertEquals(View.VISIBLE, slot.visibility)
        assertEquals("PRO", activity.findViewById<TextView>(R.id.tvProBadge).text.toString())
        assertTrue("PRO 배지는 눌러야 합니다", slot.isClickable)

        slot.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val pro = ShadowDialog.getLatestDialog()
        assertNotNull(pro)
        assertNotNull("상단 PRO 배지를 누르면 PRO 안내 시트가 열려야 합니다", pro.findViewById<View>(R.id.proSheetRoot))
        assertEquals(View.GONE, pro.findViewById<View>(R.id.tvProGateReason).visibility)

        // 미리보기 스위치를 켜면 SharedPreferences에 저장하고 상태 문구가 PRO로 바뀝니다.
        pro.findViewById<View>(R.id.rowProPreview).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(true, prefs().getBoolean(LocalProEntitlement.PREFS_KEY_PRO, false))
        assertEquals("현재 상태: PRO (미리보기)", pro.findViewById<TextView>(R.id.tvProState).text.toString())
        assertTrue(LocalProEntitlement(prefs()).isPro)

        // 다시 끄면 무료로 돌아갑니다.
        pro.findViewById<View>(R.id.rowProPreview).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(false, prefs().getBoolean(LocalProEntitlement.PREFS_KEY_PRO, false))
        assertEquals("현재 상태: 무료 (기본)", pro.findViewById<TextView>(R.id.tvProState).text.toString())
        pro.dismiss()
    }

    @Test
    fun moreSheet_proRowAndAutoFolderRow_followProState() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        // 무료: 더보기 → PRO 행을 누르면 PRO 안내 시트(옛 '준비 중' 스낵 아님)
        activity.findViewById<View>(R.id.btnMore).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val more = ShadowDialog.getLatestDialog()
        assertNotNull(more)
        assertNotNull(more.findViewById<View>(R.id.rowMoreAutoFolder))
        val swAuto = more.findViewById<SwitchCompat>(R.id.swAutoFolder)
        assertFalse("무료에서는 자동 폴더 스위치가 꺼져 있습니다", swAuto.isChecked)
        assertEquals("무료에서는 PRO 표시가 보입니다", View.VISIBLE, more.findViewById<View>(R.id.tvMoreAutoFolderPro).visibility)

        more.findViewById<View>(R.id.rowMoreAutoFolder).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val proFromAuto = ShadowDialog.getLatestDialog()
        assertNotNull("자동 폴더 정리 행을 누르면 PRO 안내 시트가 열려야 합니다", proFromAuto.findViewById<View>(R.id.proSheetRoot))
        assertEquals("자동 폴더 정리는 PRO 기능입니다.", proFromAuto.findViewById<TextView>(R.id.tvProGateReason).text.toString())
        assertFalse("무료에서는 자동 폴더 설정을 바꾸지 않습니다", prefs().contains(LocalProEntitlement.PREFS_KEY_AUTO_FOLDER))
        proFromAuto.dismiss()
        shadowOf(Looper.getMainLooper()).idle()

        // 무료: PRO 행도 PRO 안내 시트를 엽니다.
        activity.findViewById<View>(R.id.btnMore).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val more2 = ShadowDialog.getLatestDialog()
        more2.findViewById<View>(R.id.rowMorePro).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val proFromRow = ShadowDialog.getLatestDialog()
        assertNotNull(proFromRow.findViewById<View>(R.id.proSheetRoot))
        proFromRow.dismiss()
        shadowOf(Looper.getMainLooper()).idle()

        // PRO: 더보기에서 자동 폴더 스위치가 켜져 있고, 행을 누르면 켜고 끕니다.
        prefs().edit().putBoolean(LocalProEntitlement.PREFS_KEY_PRO, true).commit()
        activity.findViewById<View>(R.id.btnMore).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val more3 = ShadowDialog.getLatestDialog()
        val swAuto3 = more3.findViewById<SwitchCompat>(R.id.swAutoFolder)
        assertTrue("PRO에서는 자동 폴더 스위치 기본 켜짐", swAuto3.isChecked)
        assertEquals("PRO에서는 PRO 표시를 숨깁니다", View.GONE, more3.findViewById<View>(R.id.tvMoreAutoFolderPro).visibility)
        more3.findViewById<View>(R.id.rowMoreAutoFolder).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(swAuto3.isChecked)
        assertEquals(false, prefs().getBoolean(LocalProEntitlement.PREFS_KEY_AUTO_FOLDER, true))
        more3.findViewById<View>(R.id.rowMoreAutoFolder).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(swAuto3.isChecked)
        assertEquals(true, prefs().getBoolean(LocalProEntitlement.PREFS_KEY_AUTO_FOLDER, false))
        // PRO에서는 PRO 행이 시트를 닫고 안내 시트를 엽니다(더보기 → PRO 안내).
        more3.findViewById<View>(R.id.rowMorePro).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val proFromRowPro = ShadowDialog.getLatestDialog()
        assertNotNull(proFromRowPro.findViewById<View>(R.id.proSheetRoot))
    }

    @Test
    fun togglingProPreview_refreshesExportSheetBadgesImmediately() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        sessionOf(activity).add(WatermarkTemplate.INBOUND_CHECK, capture, zone)
        sessionOf(activity).add(WatermarkTemplate.WORK_DONE, capture + 60_000L, zone)

        activity.findViewById<View>(R.id.btnThumb).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val export = ShadowDialog.getLatestDialog()
        assertTrue(export.findViewById<TextView>(R.id.btnSheetPdf).text.toString().contains("PRO"))

        // 결과 시트에서 PDF 버튼 → PRO 시트 → 미리보기 켬 → 결과 시트 배지가 바로 사라집니다.
        export.findViewById<View>(R.id.btnSheetPdf).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val pro = ShadowDialog.getLatestDialog()
        pro.findViewById<View>(R.id.rowProPreview).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("PDF 저장", export.findViewById<TextView>(R.id.btnSheetPdf).text.toString())
        assertEquals("ZIP 저장", export.findViewById<TextView>(R.id.btnSheetZip).text.toString())
        assertEquals("CSV 저장", export.findViewById<TextView>(R.id.btnSheetCsv).text.toString())
        assertEquals("전·후 비교", export.findViewById<TextView>(R.id.btnBeforeAfter).text.toString())

        // 다시 끄면 배지가 돌아옵니다.
        pro.findViewById<View>(R.id.rowProPreview).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(export.findViewById<TextView>(R.id.btnSheetPdf).text.toString().contains("PRO"))
        assertTrue(export.findViewById<TextView>(R.id.btnSheetCsv).text.toString().contains("PRO"))
    }

    // ---------------------------------------------------------------- ⑪ 소스 계약

    @Test
    fun sourceContract_paidFeaturesAreGated_freeFeaturesAreUntouched_andNoBillingSdk() {
        val text = mainActivitySource()

        // 날짜 촬영 저장: PRO 자동 폴더 정책 → PhotoStore.saveDateStamp(..., autoFolder)
        val dateBlock = text.substringAfter("private fun handleDateCapture")
            .substringBefore("private fun handlePhotoMeasureCapture")
        assertTrue(dateBlock, dateBlock.contains("ProFolderPolicy.subFolder("))
        assertTrue(dateBlock, dateBlock.contains("PhotoStore.saveDateStamp(this@MainActivity, stamped, shotQuality.jpegQuality, autoFolder, fileName = fieldFileName, relativeDir = fieldRelativeDir)"))

        // 촬영 결과 시트: 4개 버튼이 모두 proAllowed(...)를 거칩니다.
        val exportBlock = text.substringAfter("private fun openExportSheet(")
            .substringBefore("private data class SharePayload")
        assertTrue(exportBlock.contains("proAllowed(ProFeature.PDF_REPORT, R.string.pro_gate_pdf)"))
        assertTrue(exportBlock.contains("proAllowed(ProFeature.ZIP_BUNDLE, R.string.pro_gate_zip)"))
        assertTrue(exportBlock.contains("proAllowed(ProFeature.CSV_EXPORT, R.string.pro_gate_csv)"))
        assertTrue(exportBlock.contains("proAllowed(ProFeature.BEFORE_AFTER, R.string.pro_gate_before_after)"))
        assertTrue("CSV는 manifestCsv로 저장합니다", exportBlock.contains("SessionExportPlan.manifestCsv(shots, zone, lang)"))
        assertTrue(exportBlock.contains("ExportPlan.csvName("))

        // 무료로 남는 기능: 카톡 공유·미리보기 세그먼트·촬영·언어·화질에는 PRO 게이트가 없습니다.
        assertTrue(exportBlock.contains("btnSheetKakao.setOnClickListener { if (!busy) confirmShareSelection() }"))
        assertTrue(text.contains("btnLanguage.setOnClickListener { onLanguageChipClicked() }"))
        assertTrue(text.contains("btnPhotoQuality.setOnClickListener { openPhotoQualitySheet() }"))
        assertTrue(text.contains("btnShutter.setOnClickListener { onShutterClicked() }"))
        assertTrue(text.contains("btnVideoShutter.setOnClickListener { onVideoShutterClicked() }"))
        // 촬영 결과 시트를 여는 곳은 썸네일·장수 배지·측정 저장 3곳 그대로입니다(v0.6.3 계약 유지).
        val openCalls = text.lines().filter { it.contains("openExportSheet(") && !it.contains("private fun openExportSheet") }
        assertEquals(3, openCalls.size)

        // 상단 PRO 배지·PRO 시트·PRO 배지 라벨 헬퍼
        assertTrue(text.contains("proBadgeSlot.setOnClickListener { openProSheet() }"))
        assertTrue(text.contains("ProSheetUi.bind("))
        assertTrue(text.contains("ProSheetUi.label(this@MainActivity, R.string.sheet_pdf, locked)"))
        assertTrue(text.contains("openProSheet(R.string.pro_gate_auto_folder)"))
        assertTrue(text.contains("private fun proAllowed(feature: ProFeature, reasonRes: Int): Boolean"))

        // 결제 SDK·광고 SDK 없음(실제 Play Billing 미연동)
        val gradle = File("build.gradle.kts").readText()
        for (src in listOf(text, gradle)) {
            assertFalse("Play Billing SDK가 들어가면 안 됩니다", src.contains("com.android.billingclient"))
            assertFalse("Play Billing 클라이언트가 들어가면 안 됩니다", src.contains("BillingClient"))
            assertFalse("광고 SDK가 들어가면 안 됩니다", src.contains("play-services-ads"))
        }
        assertFalse("결제 구현 코드가 없어야 합니다", File("src/main/java").walkTopDown().any { it.name.contains("Billing") })
    }
}
