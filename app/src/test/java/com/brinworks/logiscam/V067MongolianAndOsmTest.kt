package com.brinworks.logiscam

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AddressFormat
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.BeforeAfterPlan
import com.brinworks.logiscam.core.CornerSlot
import com.brinworks.logiscam.core.ExportItem
import com.brinworks.logiscam.core.ExportPlan
import com.brinworks.logiscam.core.HandReference
import com.brinworks.logiscam.core.LinearScaleMeasure
import com.brinworks.logiscam.core.MeasureSide
import com.brinworks.logiscam.core.OsmAddress
import com.brinworks.logiscam.core.PhotoMeasurement
import com.brinworks.logiscam.core.PhotoQuality
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.SessionExportPlan
import com.brinworks.logiscam.core.SessionShot
import com.brinworks.logiscam.core.ShareConfirm
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.StampSize
import com.brinworks.logiscam.core.TimeSource
import com.brinworks.logiscam.core.VideoExportPlan
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.ui.LanguageSheetUi
import com.brinworks.logiscam.util.LocaleHelper
import com.brinworks.logiscam.util.LocationAddressProvider
import com.brinworks.logiscam.util.NominatimReverseFallback
import com.brinworks.logiscam.util.OsmReverseFallback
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
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * v0.6.7 몽골어(`mn`, `Монгол`) 4번째 언어 + zh-CN/mn OSM Nominatim 보조 조회 + 영문 주소 순서 수정 계약 테스트.
 *
 * 대표님 지시(2027-01-01 새해 첫 개발 요청, v0.6.6 실기기 中文 스크린샷 `Gyeonggi-do Icheon Mojeon-ri Baeksa-myeon` 확인 뒤):
 * ① 영문 주소 `리`·`면` 순서 수정 — 영문 주소 한 줄(작은 단위 → 큰 단위)을 계층 순위로 다시 세워
 *    `Gyeonggi-do Icheon Baeksa-myeon Mojeon-ri`(중국어 화면) / `Gyeonggi-do, Icheon, Baeksa-myeon, Mojeon-ri`(영어)로 찍힙니다.
 * ② `zh-CN`·`mn` 무료 OpenStreetMap Nominatim 보조 역지오코딩 — Google Geocoder가 해당 문자(한자/키릴)를 주지 못할 때만 부르고,
 *    실패·타임아웃·비해당 문자면 기존 Google 결과(또는 위경도 폴백)를 유지합니다. 정책 User-Agent·2초 간격·3.5초 타임아웃.
 * ③ 몽골어(`mn`, `Монгол`) 4번째 언어 — values-mn 전 키 번역, core 언어 분기 전수, 언어 선택 시트 4번째 행, 384dp 상단바.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V067MongolianAndOsmTest {

    private val prefsName = "logiscam"
    private val zone = ZoneId.of("Asia/Seoul")
    private val monday = ZonedDateTime.of(2026, 12, 28, 10, 28, 0, 0, zone).toInstant().toEpochMilli()
    private val previewDir = File("build/v067_preview")

    /** 실제 Nominatim jsonv2 응답(2027-01-01 확인, 이천시 백사면 모전리 부근 37.30498,127.47102, zoom=14, accept-language=zh-CN). */
    private val zhMojeonJson = """{"place_id":222211101,"licence":"Data © OpenStreetMap contributors, ODbL 1.0. http://osm.org/copyright","osm_type":"node","osm_id":415154746,"lat":"37.3049800","lon":"127.4710200","category":"place","type":"village","place_rank":19,"importance":0.14672354390783546,"addresstype":"village","name":"모전리","display_name":"모전리, 栢沙面, 利川市, 京畿道, 17316, 韩国 / 南韓","address":{"village":"모전리","town":"栢沙面","city":"利川市","province":"京畿道","ISO3166-2-lvl4":"KR-41","postcode":"17316","country":"韩国 / 南韓","country_code":"kr"},"boundingbox":["37.2849800","37.3249800","127.4510200","127.4910200"]}"""

    /** 같은 지점, accept-language=mn 응답 — 도·시는 키릴(Кёнги аймаг·Ичонь), 면·리는 OSM에 몽골어 이름이 없어 한국어 그대로. */
    private val mnMojeonJson = """{"place_id":222211102,"licence":"Data © OpenStreetMap contributors, ODbL 1.0. http://osm.org/copyright","osm_type":"node","osm_id":415154746,"lat":"37.3049800","lon":"127.4710200","category":"place","type":"village","place_rank":19,"importance":0.14672354390783546,"addresstype":"village","name":"모전리","display_name":"모전리, 백사면, Ичонь, Кёнги аймаг, 17316, Өмнөд Солонгос","address":{"village":"모전리","town":"백사면","city":"Ичонь","province":"Кёнги аймаг","ISO3166-2-lvl4":"KR-41","postcode":"17316","country":"Өмнөд Солонгос","country_code":"kr"},"boundingbox":["37.2849800","37.3249800","127.4510200","127.4910200"]}"""

    /** 테스트용 mock 좌표(37.40712,127.53959)의 실제 zh-CN 응답 — 읍·면 없이 리·시·도만. */
    private val zhProbeJson = """{"place_id":221035612,"licence":"Data © OpenStreetMap contributors, ODbL 1.0. http://osm.org/copyright","osm_type":"node","osm_id":415154747,"lat":"37.4051600","lon":"127.5547300","category":"place","type":"village","place_rank":19,"importance":0.14672354390783546,"addresstype":"village","name":"천서리","display_name":"천서리, 驪州市, 京畿道, 12608, 韩国 / 南韓","address":{"village":"천서리","city":"驪州市","province":"京畿道","ISO3166-2-lvl4":"KR-41","postcode":"12608","country":"韩国 / 南韓","country_code":"kr"}}"""

    @Before
    fun resetPrefs() {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
        NominatimReverseFallback.resetThrottleForTests()
    }

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun themed(): Context =
        ContextThemeWrapper(appContext(), R.style.Theme_LogiScam_Dark)

    private fun localized(language: AppLanguage): Context {
        val base = themed()
        val locale = when (language) {
            AppLanguage.KOREAN -> Locale.KOREAN
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE
            AppLanguage.MONGOLIAN -> Locale.forLanguageTag("mn-MN")
        }
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_LogiScam_Dark)
    }

    private fun inflate(layout: Int, context: Context = themed()): View =
        LayoutInflater.from(context).inflate(layout, null)

    private fun px(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()

    private fun parseStrings(xml: String): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        val regex = Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        for (match in regex.findAll(xml)) map[match.groupValues[1]] = match.groupValues[2]
        return map
    }

    private fun savePng(name: String, bitmap: Bitmap) {
        runCatching {
            previewDir.mkdirs()
            FileOutputStream(File(previewDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun render(root: View): Bitmap {
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(11, 18, 32))
        root.draw(canvas)
        return bmp
    }

    private fun putCachedSnapshot(address: String?, languageTag: String?, at: Long = System.currentTimeMillis(), lat: Double = 37.40712, lon: Double = 127.53959) {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
            .putString("loc_address_v1", address)
            .putLong("loc_lat_bits_v1", lat.toRawBits())
            .putLong("loc_lon_bits_v1", lon.toRawBits())
            .putLong("loc_at_v1", at)
            .putString("loc_lang_v1", languageTag)
            .commit()
    }

    // ---------------------------------------------------------------- ① 리소스 4개 언어 키

    @Test
    fun fourLanguageStrings_coverEveryKeyInSameOrder_withMatchingSpecifiersAndNewlines() {
        val koFile = File("src/main/res/values/strings.xml")
        val enFile = File("src/main/res/values-en/strings.xml")
        val zhFile = File("src/main/res/values-zh-rCN/strings.xml")
        val mnFile = File("src/main/res/values-mn/strings.xml")
        assertTrue("values-mn/strings.xml missing at ${mnFile.absolutePath}", mnFile.isFile)
        val ko = parseStrings(koFile.readText())
        val en = parseStrings(enFile.readText())
        val zh = parseStrings(zhFile.readText())
        val mn = parseStrings(mnFile.readText())

        assertEquals("4개 언어 키 개수가 모두 같아야 합니다", ko.size, en.size)
        assertEquals(ko.size, zh.size)
        assertEquals("mn key count must equal ko", ko.size, mn.size)
        assertEquals("mn missing keys", emptySet<String>(), ko.keys - mn.keys)
        assertEquals("mn extra keys", emptySet<String>(), mn.keys - ko.keys)
        assertEquals("mn key order should follow ko", ko.keys.toList(), mn.keys.toList())
        // v0.9.0에서 새 키 61개(인트로·구글 로그인·드라이브 연동)가 늘어 417키가 되었습니다.
        assertEquals("en key count", ko.size, 417)

        val spec = Regex("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]")
        val hangul = Regex("[\\uAC00-\\uD7A3]")
        val cyrillic = Regex("[\\u0400-\\u04FF]")
        var withCyrillic = 0
        for ((key, koValue) in ko) {
            val mnValue = mn.getValue(key)
            assertTrue("mn '$key' must not be blank", mnValue.isNotBlank())
            assertEquals(
                "format specifiers of '$key' ($koValue → $mnValue)",
                spec.findAll(koValue).map { it.value }.toList(),
                spec.findAll(mnValue).map { it.value }.toList()
            )
            assertEquals(
                "newline count of '$key'",
                Regex("\\\\n").findAll(koValue).count(),
                Regex("\\\\n").findAll(mnValue).count()
            )
            if (key != "language_option_ko") {
                assertFalse("mn '$key' still contains Hangul: $mnValue", hangul.containsMatchIn(mnValue))
            }
            if (cyrillic.containsMatchIn(mnValue)) withCyrillic++
        }
        assertTrue("몽골어 번역문이 충분치 않습니다: $withCyrillic / ${mn.size}", withCyrillic >= 250)

        // 언어 이름 4개는 어느 언어 화면에서든 각 언어의 원래 이름으로 고정합니다.
        for (map in listOf(ko, en, zh, mn)) {
            assertEquals("한국어", map.getValue("language_option_ko"))
            assertEquals("English", map.getValue("language_option_en"))
            assertEquals("中文 (简体)", map.getValue("language_option_zh"))
            assertEquals("Монгол", map.getValue("language_option_mn"))
        }
        // 몽골어 앱 이름은 브랜드명 LIN CAM 그대로
        assertEquals("LIN CAM", mn.getValue("app_name"))
        assertEquals("Огноо", mn.getValue("mode_date"))
        assertEquals("Хэмжилт", mn.getValue("mode_photo"))
        assertEquals("Хэл сонгох", mn.getValue("language_sheet_title"))
    }

    @Test
    fun mongolianStrings_keepMongolianWordCheck_andExistingLanguagesUntouched() {
        val mn = parseStrings(File("src/main/res/values-mn/strings.xml").readText())
        val zh = parseStrings(File("src/main/res/values-zh-rCN/strings.xml").readText())
        // 몽골어 요일은 워터마크 코어의 요일 배열과 같은 표기를 씁니다(Даваа … Ням).
        assertTrue(mn.getValue("pro_price_monthly").contains("2,900"))
        assertTrue(mn.getValue("pro_price_yearly").contains("19,000"))
        assertTrue(mn.getValue("pro_trial").contains("7 хоног"))
        assertTrue(mn.getValue("pro_billing_note").contains("Google Play"))
        assertTrue(mn.getValue("pro_billing_note").contains("Удахгүй"))
        // 기존 중국어 화면 문구 회귀 없음(대표님 v0.6.6 실기기 화면)
        assertEquals("日期", zh.getValue("mode_date"))
        assertEquals("照片测量", zh.getValue("mode_photo"))
        // PRO 무료 목록 언어 안내에 몽골어를 더했습니다.
        assertTrue(mn.getValue("pro_free_list").contains("монгол"))
        val ko = parseStrings(File("src/main/res/values/strings.xml").readText())
        assertTrue(ko.getValue("pro_free_list").contains("한/영/중/몽"))
    }

    // ---------------------------------------------------------------- ② AppLanguage·LocaleHelper

    @Test
    fun appLanguage_mongolianIsFourthWithTagNameChip_andLocaleIsMnMN() {
        assertEquals(
            listOf("KOREAN", "ENGLISH", "CHINESE", "MONGOLIAN"),
            AppLanguage.entries.map { it.name }
        )
        val mn = AppLanguage.MONGOLIAN
        assertEquals("mn", mn.tag)
        assertEquals("Монгол", mn.displayName)
        assertEquals("MN", mn.chipLabel)
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.fromTag("mn"))
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.fromTag("mn-MN"))
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.resolve("mn", "ko-KR"))
        assertEquals(AppLanguage.KOREAN, AppLanguage.toggle(AppLanguage.MONGOLIAN))
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.toggle(AppLanguage.CHINESE))

        val locale = LocaleHelper.localeFor(AppLanguage.MONGOLIAN)
        assertEquals("mn-MN", locale.toLanguageTag())
        assertEquals("mn", locale.language)
        assertEquals("MN", locale.country)
        // 기존 언어 로캘·캐시 키는 그대로입니다.
        assertEquals("ko", LocaleHelper.localeFor(AppLanguage.KOREAN).toLanguageTag())
        assertEquals("en", LocaleHelper.localeFor(AppLanguage.ENGLISH).toLanguageTag())
        assertEquals("zh-CN", LocaleHelper.localeFor(AppLanguage.CHINESE).toLanguageTag())
    }

    @Test
    fun localeHelper_mongolianWrapsMongolianResources_andSavedChoiceWins() {
        val context = appContext()
        val mn = LocaleHelper.wrap(context, AppLanguage.MONGOLIAN)
        assertEquals(Locale.forLanguageTag("mn-MN"), mn.resources.configuration.locales[0])
        assertEquals("LIN CAM", mn.getString(R.string.app_name))
        assertEquals("Огноо", mn.getString(R.string.mode_date))
        assertEquals("Хэмжилт", mn.getString(R.string.mode_photo))
        assertEquals("Хэл сонгох", mn.getString(R.string.language_sheet_title))
        assertEquals("Чанар Стандарт", mn.getString(R.string.photo_quality_chip, PhotoQuality.STANDARD.label(AppLanguage.MONGOLIAN)))
        assertTrue(mn.getString(R.string.date_saved).contains("Хураангуй"))

        LocaleHelper.save(context, AppLanguage.MONGOLIAN)
        assertEquals("mn", LocaleHelper.savedTag(context))
        assertEquals(AppLanguage.MONGOLIAN, LocaleHelper.current(context))
        assertEquals("Монгол", LocaleHelper.displayName(context))
    }

    // ---------------------------------------------------------------- ③ 언어 선택 시트 4번째 행

    @Test
    fun languageSheet_bindsFourthMongolianRow_andReportsPickedLanguage() {
        val view = inflate(R.layout.sheet_language)
        assertNotNull(view.findViewById<View>(R.id.rowLanguageMn))
        var picked: AppLanguage? = null
        LanguageSheetUi.bind(view, AppLanguage.MONGOLIAN) { picked = it }

        assertEquals("한국어", view.findViewById<TextView>(R.id.tvLanguageKo).text.toString())
        assertEquals("English", view.findViewById<TextView>(R.id.tvLanguageEn).text.toString())
        assertEquals("中文 (简体)", view.findViewById<TextView>(R.id.tvLanguageZh).text.toString())
        assertEquals("Монгол", view.findViewById<TextView>(R.id.tvLanguageMn).text.toString())
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.ivLanguageMnCheck).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.ivLanguageKoCheck).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.ivLanguageEnCheck).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.ivLanguageZhCheck).visibility)

        view.findViewById<View>(R.id.rowLanguageMn).performClick()
        assertEquals(AppLanguage.MONGOLIAN, picked)
        view.findViewById<View>(R.id.rowLanguageZh).performClick()
        assertEquals(AppLanguage.CHINESE, picked)
        view.findViewById<View>(R.id.rowLanguageKo).performClick()
        assertEquals(AppLanguage.KOREAN, picked)
        // 선택이 바뀌면 체크 표시도 그 행으로 옮겨집니다.
        LanguageSheetUi.bind(view, AppLanguage.CHINESE) { picked = it }
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.ivLanguageZhCheck).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.ivLanguageMnCheck).visibility)
    }

    @Test
    fun pickingMongolian_savesMn_recreatesInMongolian_andKeepsShotList() {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .edit().putBoolean("coach_date_v1", true).commit()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val before = controller.get()
        assertEquals("한국어", before.findViewById<TextView>(R.id.btnLanguage).text.toString())

        val session = MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
            .get(before) as ShotSession
        session.add(WatermarkTemplate.INBOUND_CHECK, monday, zone, siteName = "도립리 창고")
        assertEquals(1, session.size)

        before.findViewById<TextView>(R.id.btnLanguage).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull(dialog)
        assertNotNull("언어 선택 시트에 4번째 몽골어 행이 있어야 합니다", dialog.findViewById<View>(R.id.rowLanguageMn))
        assertEquals("Монгол", dialog.findViewById<TextView>(R.id.tvLanguageMn).text.toString())
        dialog.findViewById<View>(R.id.rowLanguageMn).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val prefs = before.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        assertEquals("고른 언어가 저장되어야 합니다", "mn", prefs.getString("app_language", null))

        val after = controller.get()
        assertEquals("화면이 몽골어로 다시 열려야 합니다", "MN", after.findViewById<TextView>(R.id.btnLanguage).text.toString())
        assertEquals("LIN CAM", after.findViewById<TextView>(R.id.tvTitle).text.toString())
        assertEquals("Огноо", after.findViewById<TextView>(R.id.btnModeDate).text.toString())
        assertEquals("Видео", after.findViewById<TextView>(R.id.btnModeVideo).text.toString())
        assertEquals("Хэмжилт", after.findViewById<TextView>(R.id.btnModePhoto).text.toString())
        assertEquals("Хэл · Монгол", after.findViewById<TextView>(R.id.btnLanguage).contentDescription.toString())
        // 상단바 화질 칩은 384dp에서 겹치지 않게 몽골어도 짧게 화질 이름만 보여 줍니다(`Стандарт`).
        assertEquals("Стандарт", after.findViewById<TextView>(R.id.btnPhotoQuality).text.toString())
        assertEquals("Зургийн чанар · Стандарт", after.findViewById<TextView>(R.id.btnPhotoQuality).contentDescription.toString())

        val kept = MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
            .get(after) as ShotSession
        assertEquals("언어를 바꿔도 촬영 목록은 그대로여야 합니다", 1, kept.size)
        assertEquals("입고검수", kept.all().first().title(AppLanguage.KOREAN))
        assertEquals("Орлогын шалгалт", kept.all().first().title(AppLanguage.MONGOLIAN))

        // 다시 열어도 저장된 몽골어가 유지됩니다.
        val again = Robolectric.buildActivity(MainActivity::class.java).create().get()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("MN", again.findViewById<TextView>(R.id.btnLanguage).text.toString())
        assertEquals(AppLanguage.MONGOLIAN, LocaleHelper.current(again))
    }

    // ---------------------------------------------------------------- ④ 384dp 상단바(4개 언어)

    @Test
    fun topBar_fitsWithoutOverlapAt384dp_forAllFourLanguages_andWritesPreviewPngs() {
        val slacks = LinkedHashMap<String, Float>()
        previewDir.mkdirs()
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

            quality.visibility = View.VISIBLE
            quality.text = ctx.getString(R.string.photo_quality_chip_compact, PhotoQuality.STANDARD.label(language))
            quality.contentDescription = ctx.getString(R.string.photo_quality_desc, PhotoQuality.STANDARD.label(language))
            chip.text = language.chipLabel
            chip.contentDescription = ctx.getString(R.string.language_chip_desc, language.displayName)

            val w = px(ctx, 384)
            val h = px(ctx, 780)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, w, h)

            assertEquals("$language top bar width", w, bar.width)
            assertTrue("$language title overlaps quality chip", title.right <= quality.left)
            assertTrue("$language quality chip overlaps language chip", quality.right <= chip.left)
            assertTrue("$language language chip overlaps PRO pill", chip.right <= proSlot.left)
            assertTrue(
                "$language PRO pill overlaps torch (gap=${(torch.left - proSlot.right) / d}dp)",
                proSlot.right <= torch.left
            )
            assertTrue("$language torch overlaps flip", torch.right <= flip.left)
            assertTrue("$language flip overlaps more", flip.right <= more.left)
            assertTrue("$language more button is clipped", more.right <= bar.width)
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
            val slackDp = (torch.left - proSlot.right) / d
            slacks[language.name] = slackDp
            assertEquals("MN 칩은 한국어/中文보다 좁아 여유가 있어야 합니다", "MN", AppLanguage.MONGOLIAN.chipLabel)
            assertTrue("${language.name} slack must be >= 0: $slackDp dp", slackDp >= 0f)

            // 상단바 렌더 미리보기 PNG(상단 64dp만 잘라 저장)
            val top = Bitmap.createBitmap(w, px(ctx, 64), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(top)
            canvas.drawColor(Color.rgb(20, 24, 30))
            canvas.save()
            canvas.translate(0f, 0f)
            bar.draw(canvas)
            canvas.restore()
            savePng("v067_topbar_${language.tag}.png", top)
            if (language == AppLanguage.MONGOLIAN) {
                // 상단바 전체 렌더(칩·PRO 배지까지)
                val full = Bitmap.createBitmap(w, px(ctx, 56), Bitmap.Config.ARGB_8888)
                val c2 = Canvas(full)
                c2.drawColor(Color.rgb(11, 18, 32))
                bar.draw(c2)
                savePng("v067_01_topbar_mongolian_MN.png", full)
            }
        }
        File(previewDir, "topbar_slack_384dp.txt").writeText(
            slacks.entries.joinToString("\n") { "${it.key}: ${"%.1f".format(it.value)}dp 여유" }
        )
        println("v0.6.7 384dp top-bar slack(dp): $slacks")
        assertEquals(4, slacks.size)
        assertTrue("384dp에서 모든 언어에 여유가 있어야 합니다: $slacks", slacks.values.all { it >= 0f })
        // v0.6.5 실측(ko 58.7 · en 32.3 · zh 20.7)에 몽골어(23.3dp)가 더해져도 4개 언어 모두 여유가 있습니다.
        assertTrue("몽골어 상단바 여유가 15dp 이상이어야 합니다: ${slacks["MONGOLIAN"]}dp", slacks.getValue("MONGOLIAN") >= 15f)
    }

    @Test
    fun languageSheet_mongolianRenderPreviewPng() {
        val ctx = localized(AppLanguage.MONGOLIAN)
        val view = inflate(R.layout.sheet_language, ctx)
        LanguageSheetUi.bind(view, AppLanguage.MONGOLIAN) {}
        val w = px(ctx, 384)
        val h = px(ctx, 420)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST)
        )
        view.layout(0, 0, w, view.measuredHeight)
        assertEquals("Хэл сонгох", view.findViewById<TextView>(R.id.tvLanguageSheetTitle).text.toString())
        assertEquals("Монгол", view.findViewById<TextView>(R.id.tvLanguageMn).text.toString())
        savePng("v067_02_language_sheet_mongolian.png", render(view))
    }

    // ---------------------------------------------------------------- ⑤ 영문 주소 리·면 순서

    @Test
    fun screenshotCase_romanizedAddressInChineseMode_fixesRiBeforeMyeonOrder() {
        // v0.6.6 실기기 zh-CN 스크린샷: `Gyeonggi-do Icheon Mojeon-ri Baeksa-myeon`
        // Google Geocoder가 서양식 주소 한 줄(작은 단위 → 큰 단위)을 주고 구성 요소에 면이 빠졌을 때
        val parts = AddressFormat.Parts(
            adminArea = "Gyeonggi-do",
            locality = "Icheon",
            addressLine = "Mojeon-ri, Baeksa-myeon, Icheon-si, Gyeonggi-do, South Korea"
        )
        assertEquals(
            "Gyeonggi-do Icheon Baeksa-myeon Mojeon-ri",
            AddressFormat.shortAddress(parts, AppLanguage.CHINESE)
        )
        assertEquals(
            "Gyeonggi-do, Icheon, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(parts, AppLanguage.ENGLISH)
        )
        assertEquals(
            "Gyeonggi-do, Icheon, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(parts, AppLanguage.MONGOLIAN)
        )
        // 한국어 화면은 기존(v0.6.5)처럼 한글 조각만 받습니다 — 로마자 한 줄은 보탭니다 않음(회귀 없음).
        assertEquals(
            "Gyeonggi-do Icheon",
            AddressFormat.shortAddress(parts, AppLanguage.KOREAN)
        )
    }

    @Test
    fun englishParts_withAddressLine_placeMyeonBeforeRi_inEnglishAndChinese() {
        val parts = AddressFormat.Parts(
            adminArea = "Gyeonggi-do",
            locality = "Icheon-si",
            subLocality = "Baeksa-myeon",
            thoroughfare = "Iyeo-ro",
            addressLine = "Mojeon-ri, Baeksa-myeon, Icheon-si, Gyeonggi-do, South Korea"
        )
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(parts, AppLanguage.ENGLISH)
        )
        assertEquals(
            "Gyeonggi-do Icheon-si Baeksa-myeon Mojeon-ri",
            AddressFormat.shortAddress(parts, AppLanguage.CHINESE)
        )
        // 기존 v0.6.6 테스트 형태(큰 단위 → 작은 단위로 이미 정렬된 한 줄)도 그대로입니다.
        val sortedLine = AddressFormat.Parts(
            adminArea = "Gyeonggi-do", locality = "Icheon-si", subLocality = "Baeksa-myeon", thoroughfare = "Mojeon-ri"
        )
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(sortedLine, AppLanguage.ENGLISH)
        )
        val lineOnly = AddressFormat.Parts(addressLine = "South Korea Gyeonggi-do Icheon-si Baeksa-myeon Mojeon-ri 93")
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(lineOnly, AppLanguage.ENGLISH)
        )
    }

    @Test
    fun subLocalityHoldingRi_addressLineMyeonIsInsertedBeforeRi() {
        // 구성 요소에 리가 면보다 먼저(또는 면 없이 리만) 들어와도 면이 제 자리에 끼워집니다.
        val riOnly = AddressFormat.Parts(
            adminArea = "Gyeonggi-do",
            locality = "Icheon-si",
            subLocality = "Mojeon-ri",
            addressLine = "Mojeon-ri, Baeksa-myeon, Icheon-si, Gyeonggi-do"
        )
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(riOnly, AppLanguage.ENGLISH)
        )
        // addressLine이 전혀 없고 thoroughfare에 리가 와도 면 뒤에 붙습니다.
        val tailOnly = AddressFormat.Parts(
            adminArea = "Gyeonggi-do", locality = "Icheon-si", subLocality = "Baeksa-myeon", thoroughfare = "Mojeon-ri"
        )
        assertEquals("Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri", AddressFormat.shortAddress(tailOnly, AppLanguage.ENGLISH))
    }

    @Test
    fun hierarchyRank_ordersDoSiGuMyeonRi_andKoreanChineseRegressionIsUntouched() {
        assertEquals(0, AddressFormat.hierarchyRank("Gyeonggi-do"))
        assertEquals(1, AddressFormat.hierarchyRank("Icheon-si"))
        assertEquals(1, AddressFormat.hierarchyRank("Yangpyeong-gun"))
        assertEquals(2, AddressFormat.hierarchyRank("Gangnam-gu"))
        assertEquals(3, AddressFormat.hierarchyRank("Baeksa-myeon"))
        assertEquals(4, AddressFormat.hierarchyRank("Mojeon-ri"))
        assertEquals(0, AddressFormat.hierarchyRank("경기도"))
        assertEquals(1, AddressFormat.hierarchyRank("이천시"))
        assertEquals(2, AddressFormat.hierarchyRank("강남구"))
        assertEquals(3, AddressFormat.hierarchyRank("백사면"))
        assertEquals(4, AddressFormat.hierarchyRank("도립리"))
        assertEquals(0, AddressFormat.hierarchyRank("京畿道"))
        assertEquals(1, AddressFormat.hierarchyRank("利川市"))
        assertEquals(3, AddressFormat.hierarchyRank("栢沙面"))
        assertEquals(4, AddressFormat.hierarchyRank("모전리"))
        assertEquals(AddressFormat.UNKNOWN_RANK, AddressFormat.hierarchyRank("Icheon"))

        // 한국어·중국어 기존 동작 회귀 없음
        val ko = AddressFormat.Parts(adminArea = "경기도", locality = "이천시", subLocality = "백사면", thoroughfare = "도립리")
        assertEquals("경기도 이천시 백사면 도립리", AddressFormat.shortAddress(ko, AppLanguage.KOREAN))
        val koLine = AddressFormat.Parts(addressLine = "대한민국 경기도 이천시 백사면 도립리 93")
        assertEquals("경기도 이천시 백사면 도립리", AddressFormat.shortAddress(koLine, AppLanguage.KOREAN))
        val zh = AddressFormat.Parts(adminArea = "京畿道", locality = "利川市", subLocality = "柏沙面", thoroughfare = "毛田里")
        assertEquals("京畿道 利川市 柏沙面 毛田里", AddressFormat.shortAddress(zh, AppLanguage.CHINESE))
        val zhLine = AddressFormat.Parts(addressLine = "韩国 京畿道 利川市 柏沙面 毛田里93")
        assertEquals("京畿道 利川市 柏沙面 毛田里", AddressFormat.shortAddress(zhLine, AppLanguage.CHINESE))
        val seoul = AddressFormat.Parts(adminArea = "서울특별시", locality = "강남구", subLocality = "역삼동", thoroughfare = "역삼로")
        assertEquals("서울특별시 강남구 역삼동", AddressFormat.shortAddress(seoul, AppLanguage.KOREAN))
    }

    @Test
    fun mongolianShortAddress_handlesRomanAndCyrillicParts_withMongolianCoordinateFallback() {
        val roman = AddressFormat.Parts(
            adminArea = "Gyeonggi-do", locality = "Icheon", addressLine = "Mojeon-ri, Baeksa-myeon, Icheon-si, Gyeonggi-do"
        )
        assertEquals("Gyeonggi-do, Icheon, Baeksa-myeon, Mojeon-ri", AddressFormat.shortAddress(roman, AppLanguage.MONGOLIAN))

        // 키릴 응답(단어 안에 띄어쓰기·하이픈 허용): 도·시·동 조각을 키릴로 받아도 다듬습니다.
        val cyr = AddressFormat.Parts(
            adminArea = "Кёнги аймаг",
            locality = "Ичонь хот",
            thoroughfare = "Жишиг баг"
        )
        assertEquals("Кёнги аймаг, Ичонь хот, Жишиг баг", AddressFormat.shortAddress(cyr, AppLanguage.MONGOLIAN))

        // 국가명(Өмнөд Солонгос)과 숫자는 버립니다.
        val withCountry = AddressFormat.Parts(
            adminArea = "Өмнөд Солонгос", locality = "Кёнги аймаг",
            addressLine = "Өмнөд Солонгос, Кёнги аймаг, Ичонь хот, 17316"
        )
        assertEquals("Кёнги аймаг, Ичонь хот", AddressFormat.shortAddress(withCountry, AppLanguage.MONGOLIAN))
        // 몽골어 한 줄 주소는 쉼표 덩어리 단위로 읽어 띄어쓴 행정구역 이름(`Ичонь хот`)을 깨지 않습니다.
        val lineOnlyMn = AddressFormat.Parts(addressLine = "Өмнөд Солонгос, Кёнги аймаг, Ичонь хот, Ичонь" )
        assertEquals("Кёнги аймаг, Ичонь хот", AddressFormat.shortAddress(lineOnlyMn, AppLanguage.MONGOLIAN))

        assertEquals(
            "Өргөрөг 37.40712, Уртраг 127.53959",
            AddressFormat.coordinateText(37.40712, 127.53959, AppLanguage.MONGOLIAN)
        )
        assertEquals(
            "Өргөрөг 37.40712, Уртраг 127.53959",
            AddressFormat.locationLine(null, 37.40712, 127.53959, AppLanguage.MONGOLIAN)
        )
    }

    // ---------------------------------------------------------------- ⑥ OsmAddress 순수 로직

    @Test
    fun hasHan_detectsChineseCharactersOnly() {
        assertTrue(OsmAddress.hasHan("京畿道 利川市 栢沙面"))
        assertTrue(OsmAddress.hasHan("栢沙面"))
        assertFalse(OsmAddress.hasHan("Gyeonggi-do Icheon Baeksa-myeon Mojeon-ri"))
        assertFalse(OsmAddress.hasHan("경기도 이천시 백사면 모전리"))
        assertFalse(OsmAddress.hasHan("Кёнги аймаг Ичонь"))
        assertFalse(OsmAddress.hasHan(null))
        assertFalse(OsmAddress.hasHan(""))
        assertFalse(OsmAddress.hasHan("   "))
    }

    @Test
    fun hasCyrillic_detectsMongolianCyrillicOnly() {
        assertTrue(OsmAddress.hasCyrillic("Кёнги аймаг Ичонь"))
        assertTrue(OsmAddress.hasCyrillic("Өмнөд Солонгос"))
        assertTrue(OsmAddress.hasCyrillic("Ёжү"))
        assertFalse(OsmAddress.hasCyrillic("Gyeonggi-do Icheon Baeksa-myeon"))
        assertFalse(OsmAddress.hasCyrillic("경기도 이천시"))
        assertFalse(OsmAddress.hasCyrillic("京畿道 利川市"))
        assertFalse(OsmAddress.hasCyrillic(null))
        assertFalse(OsmAddress.hasCyrillic(""))
    }

    @Test
    fun needsSecondaryLookup_onlyForChineseAndMongolian_whenGoogleLacksTargetScript() {
        val roman = "Gyeonggi-do Icheon Baeksa-myeon Mojeon-ri"
        // 중국어: 한자가 없으면(로마자·한글·없음) 보조 조회
        assertTrue(OsmAddress.needsSecondaryLookup(AppLanguage.CHINESE, roman))
        assertTrue(OsmAddress.needsSecondaryLookup(AppLanguage.CHINESE, "경기도 이천시 백사면 모전리"))
        assertTrue(OsmAddress.needsSecondaryLookup(AppLanguage.CHINESE, null))
        assertFalse(OsmAddress.needsSecondaryLookup(AppLanguage.CHINESE, "京畿道 利川市 栢沙面"))
        // 몽골어: 키릴이 없으면 보조 조회
        assertTrue(OsmAddress.needsSecondaryLookup(AppLanguage.MONGOLIAN, roman))
        assertTrue(OsmAddress.needsSecondaryLookup(AppLanguage.MONGOLIAN, "경기도 이천시"))
        assertTrue(OsmAddress.needsSecondaryLookup(AppLanguage.MONGOLIAN, null))
        assertFalse(OsmAddress.needsSecondaryLookup(AppLanguage.MONGOLIAN, "Кёнги аймаг, Ичонь"))
        // ko / en: 언제나 false — Nominatim을 부르지 않습니다.
        for (lang in listOf(AppLanguage.KOREAN, AppLanguage.ENGLISH)) {
            assertFalse(OsmAddress.needsSecondaryLookup(lang, null))
            assertFalse(OsmAddress.needsSecondaryLookup(lang, roman))
            assertFalse(OsmAddress.needsSecondaryLookup(lang, "京畿道"))
            assertFalse(OsmAddress.needsSecondaryLookup(lang, "Кёнги аймаг"))
        }
        assertEquals("zh-CN", OsmAddress.acceptLanguage(AppLanguage.CHINESE))
        assertEquals("mn", OsmAddress.acceptLanguage(AppLanguage.MONGOLIAN))
        assertNull(OsmAddress.acceptLanguage(AppLanguage.KOREAN))
        assertNull(OsmAddress.acceptLanguage(AppLanguage.ENGLISH))
    }

    @Test
    fun chooseAddress_prefersNominatimOnlyWhenItHasTargetScript_elseKeepsGoogle() {
        val roman = "Gyeonggi-do Icheon Baeksa-myeon Mojeon-ri"
        val zh = "京畿道 利川市 栢沙面 모전리"
        val mn = "Кёнги аймаг, Ичонь, 백사면, 모전리"
        // 중국어: Google이 로마자뿐 → Nominatim 한자 결과 채택
        assertEquals(zh, OsmAddress.chooseAddress(AppLanguage.CHINESE, roman, zh))
        // Google이 이미 한자 → Nominatim이 와도 Google 그대로
        assertEquals("京畿道 利川市", OsmAddress.chooseAddress(AppLanguage.CHINESE, "京畿道 利川市", zh))
        // Nominatim 실패·비해당 문자(로마자·키릴·빈 값) → 기존 Google 결과 유지
        assertEquals(roman, OsmAddress.chooseAddress(AppLanguage.CHINESE, roman, null))
        assertEquals(roman, OsmAddress.chooseAddress(AppLanguage.CHINESE, roman, "Gyeonggi-do Icheon"))
        assertEquals(roman, OsmAddress.chooseAddress(AppLanguage.CHINESE, roman, mn))
        assertEquals(roman, OsmAddress.chooseAddress(AppLanguage.CHINESE, roman, "   "))
        // 둘 다 없으면 null → 스탬프는 위경도 폴백
        assertNull(OsmAddress.chooseAddress(AppLanguage.CHINESE, null, null))
        assertNull(OsmAddress.chooseAddress(AppLanguage.CHINESE, null, "Gyeonggi-do Icheon"))
        // 몽골어: Google 로마자 + Nominatim 키릴 → 키릴 채택
        assertEquals(mn, OsmAddress.chooseAddress(AppLanguage.MONGOLIAN, roman, mn))
        assertEquals(roman, OsmAddress.chooseAddress(AppLanguage.MONGOLIAN, roman, null))
        assertEquals(roman, OsmAddress.chooseAddress(AppLanguage.MONGOLIAN, roman, zh))
        assertEquals(roman, OsmAddress.chooseAddress(AppLanguage.MONGOLIAN, roman, "Gyeonggi-do Icheon"))
        // ko / en: 언제나 Google 결과 그대로
        assertEquals(roman, OsmAddress.chooseAddress(AppLanguage.ENGLISH, roman, zh))
        assertNull(OsmAddress.chooseAddress(AppLanguage.KOREAN, null, zh))
        assertEquals("경기도 이천시", OsmAddress.chooseAddress(AppLanguage.KOREAN, "경기도 이천시", mn))
    }

    @Test
    fun reverseUrl_isJsonv2WithLatLonAcceptLanguageAndZoom14() {
        assertEquals(
            "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=37.30498&lon=127.47102&accept-language=zh-CN&zoom=14",
            OsmAddress.reverseUrl(37.30498, 127.47102, AppLanguage.CHINESE)
        )
        assertEquals(
            "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=37.30498&lon=127.47102&accept-language=mn&zoom=14",
            OsmAddress.reverseUrl(37.30498, 127.47102, AppLanguage.MONGOLIAN)
        )
        // ko / en은 보조 조회 대상이 아닙니다.
        assertNull(OsmAddress.reverseUrl(37.30498, 127.47102, AppLanguage.KOREAN))
        assertNull(OsmAddress.reverseUrl(37.30498, 127.47102, AppLanguage.ENGLISH))
        assertNull(OsmAddress.reverseUrl(Double.NaN, 127.47102, AppLanguage.CHINESE))
        assertNull(OsmAddress.reverseUrl(37.3, 200.0, AppLanguage.CHINESE))
        assertTrue(OsmAddress.ENDPOINT.startsWith("https://nominatim.openstreetmap.org/"))
        assertEquals(14, OsmAddress.ZOOM)
    }

    @Test
    fun nominatimPolicy_userAgentTimeoutAndTwoSecondThrottle() {
        // User-Agent: 의미 있는 앱 이름·버전, Pickle 단어 금지
        // v0.9.0에서 User-Agent 버전 표기가 0.9.0으로 올라갔습니다.
        assertTrue(OsmAddress.USER_AGENT.contains("LinCam-TimestampCamera/0.9.0"))
        assertTrue(OsmAddress.USER_AGENT.contains("brinworks.dev"))
        assertFalse(OsmAddress.USER_AGENT.lowercase(Locale.ROOT).contains("pickle"))
        assertTrue(OsmAddress.USER_AGENT.length in 16..200)
        // 짧은 타임아웃 3~4초
        assertTrue("connect timeout ${OsmAddress.CONNECT_TIMEOUT_MS}", OsmAddress.CONNECT_TIMEOUT_MS in 3_000..4_000)
        assertTrue("read timeout ${OsmAddress.READ_TIMEOUT_MS}", OsmAddress.READ_TIMEOUT_MS in 3_000..4_000)
        // 최소 요청 간격 1.5~2.5초, 기본 2초
        assertTrue(OsmAddress.MIN_INTERVAL_MS in 1_500..2_500)
        assertEquals(2_000L, OsmAddress.MIN_INTERVAL_MS)
        assertTrue(OsmAddress.throttleAllows(0L, 1_000L))
        assertTrue(OsmAddress.throttleAllows(-1L, 1_000L))
        assertTrue("1.9초 뒤 재요청은 막습니다", !OsmAddress.throttleAllows(1_000L, 2_900L))
        assertTrue("2초 뒤 재요청은 허용", OsmAddress.throttleAllows(1_000L, 3_000L))
        assertTrue("시간이 뒤로 간 경우(시계 보정)는 막지 않음", OsmAddress.throttleAllows(5_000L, 1_000L))
    }

    // ---------------------------------------------------------------- ⑦ Nominatim JSON 파서

    @Test
    fun parseAddressFields_readsAddressObjectFromRealNominatimResponse() {
        val fields = OsmAddress.parseAddressFields(zhMojeonJson)
        assertNotNull(fields)
        assertEquals("모전리", fields!!["village"])
        assertEquals("栢沙面", fields["town"])
        assertEquals("利川市", fields["city"])
        assertEquals("京畿道", fields["province"])
        assertEquals("kr", fields["country_code"])
        assertTrue("addrresstype 키는 address 객체의 문자열 쌍이 아닙니다", fields.containsKey("ISO3166-2-lvl4"))
    }

    @Test
    fun formatResponse_chineseRealSample_joinsHanPartsWithSpace() {
        assertEquals("京畿道 利川市 栢沙面 모전리", OsmAddress.formatResponse(zhMojeonJson, AppLanguage.CHINESE))
        // 읍·면 없이 리·시·도만 오는 실제 응답
        assertEquals("京畿道 驪州市 천서리", OsmAddress.formatResponse(zhProbeJson, AppLanguage.CHINESE))
    }

    @Test
    fun formatResponse_mongolianRealSample_joinsWithComma_andKeepsCyrillic() {
        assertEquals("Кёнги аймаг, Ичонь, 백사면, 모전리", OsmAddress.formatResponse(mnMojeonJson, AppLanguage.MONGOLIAN))
        assertTrue(OsmAddress.hasCyrillic(OsmAddress.formatResponse(mnMojeonJson, AppLanguage.MONGOLIAN)))
    }

    @Test
    fun formatResponse_emptyInvalidAndUnrelatedJson_returnsNull() {
        val cases = listOf(
            null,
            "",
            "   ",
            "not json",
            "{}",
            "{\"error\":\"Unable to geocode\"}",
            "{\"address\":{}}",
            "{\"address\":\"문자열\"}",
            "{\"address\":null}",
            "{\"address\":{\"city\":\"利川市\"", // 잘린 JSON
            // 행정구역 조각이 없는 응답(도로명·번호·국가만)
            "{\"address\":{\"road\":\"이여로 204\",\"postcode\":\"17316\",\"country\":\"韩国 / 南韓\"}}",
            "[]"
        )
        for (json in cases) {
            assertNull("bad json should be null: $json", OsmAddress.formatResponse(json, AppLanguage.CHINESE))
        }
        for (json in listOf<String?>(null, "", "   ", "not json", "{}", "{\"error\":\"Unable to geocode\"}", "{\"address\":{}}", "[]")) {
            assertNull("bad json should have no address fields: $json", OsmAddress.parseAddressFields(json))
        }
        // 도로명·번호·국가만 있는 응답은 address 객체는 읽히지만 행정구역 주소가 없어 null입니다.
        val roadOnly = "{\"address\":{\"road\":\"이여로 204\",\"postcode\":\"17316\",\"country\":\"韩国 / 南韓\"}}"
        assertNotNull(OsmAddress.parseAddressFields(roadOnly))
        assertNull(OsmAddress.formatResponse(roadOnly, AppLanguage.CHINESE))
    }

    @Test
    fun formatAddress_dropsNumbersSlashDuplicates_andHandlesUnicodeEscapes() {
        // 도로명(road)·번호·슬래시 국가명은 쓰지 않습니다.
        val fields = linkedMapOf(
            "province" to "京畿道",
            "city" to "利川市",
            "county" to "利川市", // 같은 값 중복
            "town" to "栢沙面",
            "village" to "모전리93", // 숫자가 붙은 조각
            "road" to "이여로 204",
            "country" to "韩国 / 南韓"
        )
        assertEquals("京畿道 利川市 栢沙面", OsmAddress.formatAddress(fields, AppLanguage.CHINESE))
        // 포함 관계 중복(면 이름이 시 이름 안에 있는 경우 등)은 짧은 쪽만
        assertEquals(
            "Icheon-si, Baeksa-myeon",
            OsmAddress.formatAddress(
                linkedMapOf("city" to "Icheon-si", "town" to "Icheon", "suburb" to "Baeksa-myeon"),
                AppLanguage.MONGOLIAN
            )
        )
        // 문자열 안의 이스케이프(\uXXXX, \")를 읽습니다.
        val escaped = "{\"address\":{\"province\":\"\\u4eac\\u757f\\u9053\",\"city\":\"利川\\u5e02\",\"town\":\"\\\"栢\\\"沙面\"}}"
        assertEquals("京畿道 利川市 \"栢\"沙面", OsmAddress.formatResponse(escaped, AppLanguage.CHINESE))
        // 'addresstype' 같은 비슷한 키 이름에 속지 않습니다.
        val lookalike = "{\"addresstype\":{\"city\":\"Wrong\"},\"address\":{\"city\":\"利川市\"}}"
        assertEquals("利川市", OsmAddress.formatResponse(lookalike, AppLanguage.CHINESE))
    }

    // ---------------------------------------------------------------- ⑧ NominatimReverseFallback(가짜 fetcher)

    @Test
    fun nominatimFallback_callsFetcherWithPolicyUserAgentAndUrl_andFormatsResult() {
        val calls = ArrayList<Pair<String, String>>()
        val fallback = NominatimReverseFallback(
            fetcher = { url, ua -> calls += url to ua; zhMojeonJson },
            clock = { 1_000_000L }
        )
        val result = fallback.reverse(37.30498, 127.47102, AppLanguage.CHINESE)
        assertEquals("京畿道 利川市 栢沙面 모전리", result)
        assertEquals(1, calls.size)
        assertEquals(OsmAddress.USER_AGENT, calls[0].second)
        assertTrue(calls[0].first, calls[0].first.contains("accept-language=zh-CN"))
        assertTrue(calls[0].first, calls[0].first.contains("format=jsonv2"))
        assertTrue(calls[0].first, calls[0].first.contains("zoom=14"))
        assertTrue(calls[0].first, calls[0].first.contains("lat=37.30498"))
        assertTrue(calls[0].first, calls[0].first.contains("lon=127.47102"))
        assertFalse(calls[0].second.lowercase(Locale.ROOT).contains("pickle"))
    }

    @Test
    fun nominatimFallback_throttlesToOneRequestPerTwoSeconds_sharedAcrossCalls() {
        var now = 1_000_000L
        var fetches = 0
        val fallback = NominatimReverseFallback(
            fetcher = { _, _ -> fetches++; zhMojeonJson },
            clock = { now }
        )
        assertEquals("京畿道 利川市 栢沙面 모전리", fallback.reverse(37.30498, 127.47102, AppLanguage.CHINESE))
        assertEquals(1, fetches)
        // 0.5초 뒤: 간격 제한에 걸려 fetcher를 부르지 않고 null
        now += 500L
        assertNull(fallback.reverse(37.30498, 127.47102, AppLanguage.CHINESE))
        assertEquals("2초가 지나지 않으면 Nominatim을 다시 부르지 않습니다", 1, fetches)
        // 2.5초 뒤: 다시 허용
        now += 2_000L
        assertEquals("京畿道 利川市 栢沙面 모전리", fallback.reverse(37.30498, 127.47102, AppLanguage.CHINESE))
        assertEquals(2, fetches)
    }

    @Test
    fun nominatimFallback_rejectsWrongScriptOrFailure_andSkipsForKoEn() {
        // 중국어인데 로마자뿐인 응답 → null(기존 Google 결과 유지)
        val romanJson = "{\"address\":{\"city\":\"Icheon-si\",\"town\":\"Baeksa-myeon\",\"village\":\"Mojeon-ri\"}}"
        val zhFallback = NominatimReverseFallback(fetcher = { _, _ -> romanJson }, clock = { 10_000L })
        assertNull(zhFallback.reverse(37.3, 127.4, AppLanguage.CHINESE))
        NominatimReverseFallback.resetThrottleForTests()

        // 몽골어인데 한자뿐인 응답 → null
        val mnFallback = NominatimReverseFallback(fetcher = { _, _ -> zhMojeonJson }, clock = { 20_000L })
        assertNull(mnFallback.reverse(37.3, 127.4, AppLanguage.MONGOLIAN))
        NominatimReverseFallback.resetThrottleForTests()

        // 실패(null)·예외 → null (밖으로 던지지 않음)
        val nullFallback = NominatimReverseFallback(fetcher = { _, _ -> null }, clock = { 30_000L })
        assertNull(nullFallback.reverse(37.3, 127.4, AppLanguage.CHINESE))
        NominatimReverseFallback.resetThrottleForTests()
        val throwingFallback = NominatimReverseFallback(
            fetcher = { _, _ -> throw IllegalStateException("network down") }, clock = { 40_000L }
        )
        assertNull(throwingFallback.reverse(37.3, 127.4, AppLanguage.CHINESE))
        NominatimReverseFallback.resetThrottleForTests()

        // ko / en은 Nominatim을 아예 부르지 않습니다.
        var calls = 0
        val koFallback = NominatimReverseFallback(fetcher = { _, _ -> calls++; zhMojeonJson }, clock = { 50_000L })
        assertNull(koFallback.reverse(37.3, 127.4, AppLanguage.KOREAN))
        assertNull(koFallback.reverse(37.3, 127.4, AppLanguage.ENGLISH))
        assertEquals(0, calls)
    }

    // ---------------------------------------------------------------- ⑨ LocationAddressProvider 연결

    private fun provider(language: AppLanguage, fallback: OsmReverseFallback): LocationAddressProvider =
        LocationAddressProvider(appContext(), language, fallback) {}

    @Test
    fun provider_chineseAndMongolian_useOsmFallbackOnlyWhenGoogleLacksTargetScript() {
        val roman = "Gyeonggi-do Icheon Baeksa-myeon Mojeon-ri"
        val seen = ArrayList<Triple<Double, Double, AppLanguage>>()
        var osmResult: String? = "京畿道 利川市 栢沙面 모전리"
        val fake = OsmReverseFallback { lat, lon, lang -> seen += Triple(lat, lon, lang); osmResult }

        val zh = provider(AppLanguage.CHINESE, fake)
        try {
            // Google이 로마자뿐 → Nominatim 보조 결과 채택
            assertEquals("京畿道 利川市 栢沙面 모전리", zh.resolveWithOsmFallback(37.30498, 127.47102, roman))
            assertEquals(1, seen.size)
            assertEquals(AppLanguage.CHINESE, seen[0].third)
            // Google이 이미 한자 → 보조 조회를 부르지 않음
            assertEquals("京畿道 利川市", zh.resolveWithOsmFallback(37.30498, 127.47102, "京畿道 利川市"))
            assertEquals(1, seen.size)
            // Nominatim 실패(null)·비해당 문자(로마자) → 기존 Google 결과 유지
            osmResult = null
            assertEquals(roman, zh.resolveWithOsmFallback(37.30498, 127.47102, roman))
            osmResult = "Gyeonggi-do Icheon"
            assertEquals(roman, zh.resolveWithOsmFallback(37.30498, 127.47102, roman))
            // 둘 다 없으면 null → 위경도 폴백
            osmResult = null
            assertNull(zh.resolveWithOsmFallback(37.30498, 127.47102, null))
        } finally {
            zh.shutdown()
        }

        // 몽골어: Google 로마자뿐 → Nominatim 키릴 결과 채택
        val mnSeen = ArrayList<AppLanguage>()
        var mnResult: String? = "Кёнги аймаг, Ичонь, 백사면, 모전리"
        val mn = provider(AppLanguage.MONGOLIAN) { _, _, lang -> mnSeen += lang; mnResult }
        try {
            assertEquals(
                "Кёнги аймаг, Ичонь, 백사면, 모전리",
                mn.resolveWithOsmFallback(37.30498, 127.47102, roman)
            )
            assertEquals(listOf(AppLanguage.MONGOLIAN), mnSeen)
            // Google이 이미 키릴 → 보조 조회 없음
            assertEquals("Кёнги аймаг, Ичонь", mn.resolveWithOsmFallback(37.30498, 127.47102, "Кёнги аймаг, Ичонь"))
            assertEquals(1, mnSeen.size)
            // Nominatim 실패 → Google 로마자 유지
            mnResult = null
            assertEquals(roman, mn.resolveWithOsmFallback(37.30498, 127.47102, roman))
        } finally {
            mn.shutdown()
        }

        // ko / en: 보조 조회를 절대 부르지 않습니다(Google 결과 그대로).
        var koCalls = 0
        val never = OsmReverseFallback { _, _, _ -> koCalls++; "京畿道 利川市" }
        val ko = provider(AppLanguage.KOREAN, never)
        val en = provider(AppLanguage.ENGLISH, never)
        try {
            assertEquals(roman, ko.resolveWithOsmFallback(37.3, 127.4, roman))
            assertEquals("경기도 이천시", ko.resolveWithOsmFallback(37.3, 127.4, "경기도 이천시"))
            assertEquals(roman, en.resolveWithOsmFallback(37.3, 127.4, roman))
            assertNull(ko.resolveWithOsmFallback(37.3, 127.4, null))
            assertEquals("안 부르는지", 0, koCalls)
        } finally {
            ko.shutdown()
            en.shutdown()
        }
    }

    @Test
    fun provider_mongolianCacheKeyIsMnMN_andCachedAddressKeptOnlyForMongolian() {
        val mnAddress = "Кёнги аймаг, Ичонь, 백사면, 모전리"
        putCachedSnapshot(mnAddress, "mn-MN")

        val mn = provider(AppLanguage.MONGOLIAN) { _, _, _ -> null }
        assertEquals("같은 언어 태그(mn-MN)면 저장된 주소를 그대로 보여 줍니다", mnAddress, mn.current().address)
        assertEquals("mn-MN", mn.current().languageTag)
        mn.shutdown()

        // 다른 언어 화면에서는 몽골어 캐시 주소를 버리고 좌표만 남깁니다(새 언어로 재조회).
        for (other in listOf(AppLanguage.KOREAN, AppLanguage.ENGLISH, AppLanguage.CHINESE)) {
            putCachedSnapshot(mnAddress, "mn-MN")
            val p = provider(other) { _, _, _ -> null }
            assertNull("$other 화면에서는 몽골어 주소를 버립니다", p.current().address)
            assertTrue("좌표는 유지", p.current().hasCoordinates)
            p.shutdown()
        }

        // 중국어 캐시 주소는 몽골어 화면에서 버립니다.
        putCachedSnapshot("京畿道 利川市 栢沙面", "zh-CN")
        val mnFromZh = provider(AppLanguage.MONGOLIAN) { _, _, _ -> null }
        assertNull(mnFromZh.current().address)
        assertTrue(mnFromZh.current().hasCoordinates)
        mnFromZh.shutdown()

        // 캐시 재사용 판단도 언어 태그(캐시 키 mn-MN)가 같을 때만 true
        val now = 1_000_000_000L
        assertTrue(AddressFormat.canReuseCachedAddress(37.3, 127.4, now - 60_000L, 37.3, 127.4, now, 100.0, 600_000L, "mn-MN", "mn-MN"))
        assertFalse(AddressFormat.canReuseCachedAddress(37.3, 127.4, now - 60_000L, 37.3, 127.4, now, 100.0, 600_000L, "ko", "mn-MN"))
        assertFalse(AddressFormat.canReuseCachedAddress(37.3, 127.4, now - 60_000L, 37.3, 127.4, now, 100.0, 600_000L, null, "mn-MN"))
    }

    @Test
    fun provider_offlineOrNominatimFailure_fallsBackToGoogleOrCurrentLanguageCoordinateText() {
        // 오프라인: Google·Nominatim 둘 다 실패 → null → 현재 언어 위경도 폴백
        for (language in listOf(AppLanguage.CHINESE, AppLanguage.MONGOLIAN)) {
            val offline = provider(language) { _, _, _ -> null }
            try {
                val resolved = offline.resolveWithOsmFallback(37.40712, 127.53959, null)
                assertNull(resolved)
                val line = AddressFormat.locationLine(resolved, 37.40712, 127.53959, language)
                assertEquals(
                    if (language == AppLanguage.CHINESE) "纬度 37.40712, 经度 127.53959" else "Өргөрөг 37.40712, Уртраг 127.53959",
                    line
                )
            } finally {
                offline.shutdown()
            }
        }
        // Nominatim이 예외를 던져도 공급자는 Google 결과를 그대로 유지합니다.
        val throwing = provider(AppLanguage.MONGOLIAN) { _, _, _ -> throw RuntimeException("timeout") }
        try {
            val roman = "Gyeonggi-do Icheon Baeksa-myeon Mojeon-ri"
            assertEquals(roman, throwing.resolveWithOsmFallback(37.3, 127.4, roman))
        } finally {
            throwing.shutdown()
        }
    }

    // ---------------------------------------------------------------- ⑩ 몽골어 core 문구

    @Test
    fun mongolianWatermark_coverTemplatesWeekdaySiteAndTimeSource() {
        assertEquals("Орлогын шалгалт", WatermarkTemplate.INBOUND_CHECK.title(AppLanguage.MONGOLIAN))
        assertEquals("Ажил дууссан", WatermarkTemplate.WORK_DONE.title(AppLanguage.MONGOLIAN))
        assertEquals("Гэмтлийн бүртгэл", WatermarkTemplate.DEFECT.title(AppLanguage.MONGOLIAN))
        assertEquals("Даваа", WatermarkComposer.weekdayText(monday, zone, AppLanguage.MONGOLIAN))
        assertEquals("Да", WatermarkComposer.weekdayShortText(monday, zone, AppLanguage.MONGOLIAN))
        assertEquals("2026.12.28 (Да) 10:28", WatermarkComposer.dateTimeText(monday, zone, AppLanguage.MONGOLIAN))
        // 일요일은 Ням / Ня
        val sunday = ZonedDateTime.of(2026, 12, 27, 23, 5, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Ням", WatermarkComposer.weekdayText(sunday, zone, AppLanguage.MONGOLIAN))
        assertEquals("Ня", WatermarkComposer.weekdayShortText(sunday, zone, AppLanguage.MONGOLIAN))
        assertEquals("2026.12.27 (Ня) 23:05", WatermarkComposer.dateTimeText(sunday, zone, AppLanguage.MONGOLIAN))

        val data = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = monday,
            zone = zone,
            siteName = "도립리 창고",
            memo = "입고 완료",
            address = "경기도 이천시 백사면 도립리"
        )
        assertEquals("Талбай 도립리 창고", WatermarkComposer.siteLine(data, AppLanguage.MONGOLIAN))
        assertEquals(
            listOf("입고 완료", "2026.12.28 (Да) 10:28", "Талбай 도립리 창고", "경기도 이천시 백사면 도립리"),
            WatermarkComposer.lines(data, AppLanguage.MONGOLIAN)
        )
        // 시간 기준 줄(PDF·CSV용) 몽골어
        val withSource = data.copy(timeSource = ClockSourceForTest.NETWORK)
        assertEquals("Цагийн эх сурвалж: Сүлжээний цаг (OS)", WatermarkComposer.timeSourceLine(withSource, AppLanguage.MONGOLIAN))
        assertNotEquals(WatermarkComposer.stampKey(data, AppLanguage.KOREAN), WatermarkComposer.stampKey(data, AppLanguage.MONGOLIAN))
        // 워터마크 필드 라벨
        assertEquals("Хаяг", com.brinworks.logiscam.core.WatermarkField.ADDRESS.label(AppLanguage.MONGOLIAN))
        assertEquals("Тэмдэглэл", com.brinworks.logiscam.core.WatermarkField.MEMO.label(AppLanguage.MONGOLIAN))
    }

    /** 테스트에서만 쓰는 ClockSource 별칭(같은 패키지 core 타입). */
    private object ClockSourceForTest {
        val NETWORK = com.brinworks.logiscam.core.ClockSource.ANDROID_NETWORK
    }

    @Test
    fun mongolianLabels_coverQualityStampReferenceTimeAndMeasureSides() {
        assertEquals(listOf("Өндөр", "Стандарт", "Хэмнэлттэй"), PhotoQuality.entries.map { it.label(AppLanguage.MONGOLIAN) })
        assertEquals("Хэвийн", StampSize.DEFAULT.label(AppLanguage.MONGOLIAN))
        assertEquals("Хэт том", StampSize.XLARGE.label(AppLanguage.MONGOLIAN))
        assertEquals("Хэт жижиг", StampSize.XSMALL.label(AppLanguage.MONGOLIAN))
        assertEquals("Сүлжээгээр баталгаажсан", TimeSource.NETWORK_VERIFIED.label(AppLanguage.MONGOLIAN))
        assertEquals("Баталгаажаагүй төхөөрөмжийн цаг", TimeSource.DEVICE_UNVERIFIED.label(AppLanguage.MONGOLIAN))
        assertEquals("Төхөөрөмжийн цаг өөрчлөгдсөн анхааруулга", TimeSource.CLOCK_CHANGED.label(AppLanguage.MONGOLIAN))

        assertEquals("Хүргэлтийн хуудас", ReferenceType.SHIPPING_LABEL.displayName(AppLanguage.MONGOLIAN))
        assertEquals("A4 цаас", ReferenceType.A4.displayName(AppLanguage.MONGOLIAN))
        assertEquals("Банкны карт", ReferenceType.CARD.displayName(AppLanguage.MONGOLIAN))
        assertEquals("Миний гар (долоовор хуруу)", ReferenceType.MY_INDEX_FINGER.displayName(AppLanguage.MONGOLIAN))
        assertEquals("Миний гар (алд)", ReferenceType.MY_HAND_SPAN.displayName(AppLanguage.MONGOLIAN))
        assertEquals("Урт оруулах шаардлагатай", ReferenceType.MY_INDEX_FINGER.sizeTextFor(null, AppLanguage.MONGOLIAN))
        assertEquals("7.8 cm", ReferenceType.MY_INDEX_FINGER.sizeTextFor(7.8, AppLanguage.MONGOLIAN))

        assertEquals("долоовор хуруу", HandReference.INDEX_FINGER.shortName(AppLanguage.MONGOLIAN))
        assertEquals("алд", HandReference.HAND_SPAN.shortName(AppLanguage.MONGOLIAN))
        assertEquals("Жишиг: Миний долоовор хуруу (тооцоолол)", HandReference.INDEX_FINGER.basisLabel(AppLanguage.MONGOLIAN))

        assertEquals("Зүүн дээд", CornerSlot.TOP_LEFT.label(AppLanguage.MONGOLIAN))
        assertEquals("Баруун доод", CornerSlot.BOTTOM_RIGHT.label(AppLanguage.MONGOLIAN))
        assertEquals("Өргөн", MeasureSide.WIDTH.label(AppLanguage.MONGOLIAN))
        assertEquals("Гүн", MeasureSide.DEPTH.label(AppLanguage.MONGOLIAN))
        assertEquals("Өндөр", MeasureSide.HEIGHT.label(AppLanguage.MONGOLIAN))
    }

    @Test
    fun mongolianMeasurement_exportCsvShareAndBeforeAfter() {
        val measurement = PhotoMeasurement(
            widthMm = 47.0, depthMm = 59.0, heightMm = 74.0, reference = ReferenceType.SHIPPING_LABEL
        )
        assertEquals("Өргөн 47 mm · Гүн 59 mm · Өндөр 74 mm", measurement.summaryText(AppLanguage.MONGOLIAN))
        assertEquals("±1–2 cm", measurement.toleranceText(AppLanguage.MONGOLIAN))
        assertEquals(
            "Өргөн 47 mm · Гүн 59 mm · Өндөр 74 mm · Жишиг Хүргэлтийн хуудас 100 × 150 mm · Алдаа ±1–2 cm",
            measurement.sheetLine(AppLanguage.MONGOLIAN)
        )
        assertEquals(
            listOf("Хэмжилт Өргөн 47 mm · Гүн 59 mm · Өндөр 74 mm", "Хэмжилтийн жишиг зүйл Хүргэлтийн хуудас 100 × 150 mm · алдаа ±1–2 cm"),
            measurement.captionLines(AppLanguage.MONGOLIAN)
        )
        assertEquals("Зураг хэмжилт", PhotoMeasurement.measureTitle(AppLanguage.MONGOLIAN))
        assertEquals(
            "Нэг жишигээр тооцоолсон утга. Алдаа ±1–2 cm орчим. Гурван тал бүгд жишигтэй нэг хавтгайд байх үед л зөв болно.",
            measurement.noticeText(AppLanguage.MONGOLIAN)
        )

        val hand = PhotoMeasurement(
            widthMm = 243.0, depthMm = 156.0, reference = ReferenceType.MY_INDEX_FINGER, handLengthCm = 7.8
        )
        assertEquals(
            "Өргөн ойролцоогоор 24.3 cm · Гүн ойролцоогоор 15.6 cm · Жишиг: Миний долоовор хуруу (тооцоолол) 7.8 cm · Алдаа ±5–10%",
            hand.sheetLine(AppLanguage.MONGOLIAN)
        )
        assertEquals(
            "Тооцоолол · хазайж авбал ±5~10% алдаа гарах боломжтой",
            hand.noticeText(AppLanguage.MONGOLIAN)
        )
        assertEquals("ойролцоогоор 24.3 cm", LinearScaleMeasure.formatApprox(24.3, AppLanguage.MONGOLIAN))

        val item = ExportItem(
            fileName = "LOGISCAM_0001_stamp.jpg",
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = monday,
            siteName = "도립리 창고",
            memo = "입고 완료",
            timeSource = TimeSource.NETWORK_VERIFIED,
            number = 1,
            measurement = measurement,
            hasOriginal = true,
            address = "경기도 이천시 백사면 도립리"
        )
        val lines = ExportPlan.captionLines(item, zone, AppLanguage.MONGOLIAN)
        assertEquals("01 · Зураг хэмжилт", lines[0])
        assertEquals("Авсан цаг 2026.12.28 (Да) 10:28", lines[1])
        assertEquals("Талбай 도립리 창고", lines[2])
        assertEquals("Хаяг 경기도 이천시 백사면 도립리", lines[3])
        assertEquals("Тэмдэглэл 입고 완료", lines[4])
        assertEquals("Хэмжилт Өргөн 47 mm · Гүн 59 mm · Өндөр 74 mm", lines[5])
        assertEquals("Хэмжилтийн жишиг зүйл Хүргэлтийн хуудас 100 × 150 mm · алдаа ±1–2 cm", lines[6])
        assertEquals("Цагийн эх сурвалж Сүлжээгээр баталгаажсан", lines[7])
        assertEquals("Эх зургийг хамт хадгалсан", lines[8])

        assertEquals("Зөвхөн усан тэмдэгтэй хуулбар", ExportPlan.originalLine(false, false, AppLanguage.MONGOLIAN))
        assertEquals("Зөвхөн хэмжилтийн үр дүнгийн зураг", ExportPlan.originalLine(false, true, AppLanguage.MONGOLIAN))
        assertEquals("Цагийн эх сурвалж Тодорхойгүй", ExportPlan.timeSourceLine(null, AppLanguage.MONGOLIAN))

        val csv = ExportPlan.manifestCsv(listOf(item), zone, AppLanguage.MONGOLIAN)
        assertTrue(csv, csv.contains("Дугаар,Төрөл,Авсан цаг,Цагийн эх сурвалж,Талбайн нэр,Тэмдэглэл,Өргөн(mm),Гүн(mm),Өндөр(mm),Жишиг,Алдаа,Хаяг"))
        assertTrue(csv, csv.contains("Зураг хэмжилт"))
        assertTrue(csv, csv.contains("Хүргэлтийн хуудас 100 × 150 mm"))
        assertTrue(csv, csv.contains("±1–2 cm"))
        val stampOnly = ExportPlan.manifestCsv(listOf(item.copy(measurement = null)), zone, AppLanguage.MONGOLIAN)
        assertTrue(stampOnly, stampOnly.contains("Орлогын шалгалт"))

        assertEquals("LIN CAM талбайн тайлан", SessionExportPlan.pdfTitle(AppLanguage.MONGOLIAN, "LIN CAM"))
        assertEquals(
            "LIN CAM · 2 зураг · 2026.12.28 (Да) 10:28",
            SessionExportPlan.shareBundleCaption(
                listOf(
                    SessionShot(1, WatermarkTemplate.INBOUND_CHECK, monday, zone),
                    SessionShot(2, WatermarkTemplate.WORK_DONE, monday + 60_000L, zone)
                ),
                AppLanguage.MONGOLIAN, "LIN CAM"
            )
        )
        assertEquals(
            "Орлогын шалгалт · 2026.12.28 (Да) 10:28",
            SessionExportPlan.shareCaption(SessionShot(1, WatermarkTemplate.INBOUND_CHECK, monday, zone, address = null), AppLanguage.MONGOLIAN)
        )
        assertEquals("LIN CAM Өмнө / дараа", BeforeAfterPlan.title(AppLanguage.MONGOLIAN, "LIN CAM"))
        assertEquals("Өмнө" to "Дараа", BeforeAfterPlan.labels(AppLanguage.MONGOLIAN))
        assertEquals("LIN CAM видео · 00:12", VideoExportPlan.shareCaption("00:12", AppLanguage.MONGOLIAN))
        val pairing = BeforeAfterPlan.Pairing(
            SessionShot(1, WatermarkTemplate.INBOUND_CHECK, monday, zone),
            SessionShot(2, WatermarkTemplate.WORK_DONE, monday + 60_000L, zone)
        )
        assertEquals(
            "Өмнө 10:28 (Орлогын шалгалт) → Дараа 10:29 (Ажил дууссан)",
            BeforeAfterPlan.caption(pairing, AppLanguage.MONGOLIAN)
        )

        val share = ShareConfirm.copy(photoCount = 2, watermarked = true, language = AppLanguage.MONGOLIAN)
        assertEquals("KakaoTalk-аар хуваалцахыг баталгаажуулах", share.title)
        assertTrue(share.message.contains("2 зураг"))
        assertTrue(share.message.contains("усан тэмдэгтэй хуулбар"))
        assertEquals("KakaoTalk-аар хуваалцах", share.confirm)
        assertEquals("Цуцлах", share.cancel)
        val shareOriginal = ShareConfirm.copy(photoCount = 1, watermarked = false, language = AppLanguage.MONGOLIAN)
        assertTrue(shareOriginal.message.contains("эх хувь"))
    }

    // ---------------------------------------------------------------- ⑪ 소스 계약

    @Test
    fun sourceContract_allCoreLanguageBranchesIncludeMongolian_andProviderIntegratesOsmSafely() {
        val javaRoot = File("src/main/java/com/brinworks/logiscam")
        val mustHaveMongolian = listOf(
            "core/WatermarkTemplate.kt", "core/StampSize.kt", "core/PhotoQuality.kt", "core/MeasureFlow.kt",
            "core/ReferenceSpec.kt", "core/TimeSource.kt", "core/VideoExportPlan.kt", "core/BeforeAfterPlan.kt",
            "core/ShareConfirm.kt", "core/LinearScaleMeasure.kt", "core/ExportPlan.kt", "core/PhotoMeasurement.kt",
            "core/ShotSession.kt", "core/AddressFormat.kt", "core/AppLanguage.kt", "ui/ReferenceGuideView.kt",
            "ui/LanguageSheetUi.kt", "util/LocaleHelper.kt"
        )
        for (rel in mustHaveMongolian) {
            val f = File(javaRoot, rel)
            assertTrue("$rel not found", f.isFile)
            assertTrue("$rel 에 AppLanguage.MONGOLIAN 분기가 있어야 합니다", f.readText().contains("MONGOLIAN"))
        }
        // 몽골어 분기 개수가 중국어 분기와 같은 파일(EN과 동등하게 전수 분기)
        for (rel in listOf("core/WatermarkTemplate.kt", "core/ExportPlan.kt", "core/PhotoMeasurement.kt", "core/LinearScaleMeasure.kt", "core/MeasureFlow.kt", "core/BeforeAfterPlan.kt")) {
            val text = File(javaRoot, rel).readText()
            val zh = Regex("AppLanguage\\.CHINESE ->").findAll(text).count()
            val mn = Regex("AppLanguage\\.MONGOLIAN ->").findAll(text).count()
            assertEquals("$rel: MONGOLIAN 분기 수가 CHINESE와 같아야 합니다", zh, mn)
            assertTrue("$rel: 중국어 분기가 0인데 확인 필요", zh > 0)
        }

        // LocationAddressProvider: 보조 조회는 필요한 경우에만, 실패해도 예외를 밖으로 내지 않음
        val provider = File(javaRoot, "util/LocationAddressProvider.kt").readText()
        assertTrue(provider.contains("OsmAddress.needsSecondaryLookup(language, primary)"))
        assertTrue(provider.contains("osmFallback.reverse(lat, lon, language)"))
        assertTrue(provider.contains("OsmAddress.chooseAddress(language, primary, secondary)"))
        assertTrue(provider.contains("class LocationAddressProvider("))
        assertTrue(provider.contains("osmFallback: OsmReverseFallback = NominatimReverseFallback()"))
        assertTrue(provider.contains("LocaleHelper.localeFor(language)"))

        // Nominatim 클라이언트: 정책 헤더·타임아웃·2초 간격·Pickle 단어 없음
        val nominatim = File(javaRoot, "util/NominatimReverseFallback.kt").readText()
        assertTrue(nominatim.contains("setRequestProperty(\"User-Agent\", userAgent)"))
        assertTrue(nominatim.contains("OsmAddress.CONNECT_TIMEOUT_MS"))
        assertTrue(nominatim.contains("OsmAddress.READ_TIMEOUT_MS"))
        assertTrue(nominatim.contains("OsmAddress.USER_AGENT"))
        assertTrue(nominatim.contains("OsmAddress.reverseUrl(lat, lon, language)"))
        val osm = File(javaRoot, "core/OsmAddress.kt").readText()
        assertFalse("User-Agent 에 Pickle 단어 금지", osm.lowercase(Locale.ROOT).contains("pickle"))
        assertFalse(nominatim.lowercase(Locale.ROOT).contains("pickle"))
        // 새 외부 SDK·JSON 라이브러리 없이 HttpURLConnection만 사용합니다.
        assertTrue(nominatim.contains("HttpURLConnection"))
        val gradle = File("build.gradle.kts").readText()
        for (banned in listOf("okhttp", "retrofit", "gson", "moshi", "play-services-ads", "billingclient")) {
            assertFalse("$banned 를 추가하면 안 됩니다", gradle.contains(banned))
        }
        // 매니페스트에 INTERNET 권한 유지
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.INTERNET"))
        // 4번째 언어 행·문구
        val sheet = File("src/main/res/layout/sheet_language.xml").readText()
        assertTrue(sheet.contains("rowLanguageMn"))
        assertTrue(sheet.contains("@string/language_option_mn"))
    }

    private fun assertNotEquals(a: Any?, b: Any?) {
        assertFalse("values should differ: $a", a == b)
    }
}
