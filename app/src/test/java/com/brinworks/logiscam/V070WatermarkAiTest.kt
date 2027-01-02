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
import androidx.appcompat.widget.SwitchCompat
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.EnhanceAnalysis
import com.brinworks.logiscam.core.EnhanceMode
import com.brinworks.logiscam.core.PhotoEnhance
import com.brinworks.logiscam.core.PhotoQuality
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.StampSize
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkConfig
import com.brinworks.logiscam.core.WatermarkConfigStore
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkItem
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.ui.EnhanceSheetUi
import com.brinworks.logiscam.ui.WatermarkEditSheetUi
import com.brinworks.logiscam.ui.WatermarkPreviewView
import com.brinworks.logiscam.util.DateStampRenderer
import com.brinworks.logiscam.util.PhotoEnhancer
import com.brinworks.logiscam.util.WatermarkRenderer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * v0.7.0 계약 테스트 — 워터마크 편집 시트·항목별 표시 토글·6종 템플릿·온디바이스 AI 스마트 보정.
 *
 * 대표님 승인(“이 설계안대로 린캠 v0.7.0(워터마크 편집·6종 템플릿·온디바이스 AI 스마트 보정) 로컬 구현 시작해 주세요.”):
 * ① core/WatermarkConfig — 항목 6개(로고·메모/제목·날짜·시간·현장명·주소·좌표) 토글, v0.6.7 회귀 방지 기본값, SharedPreferences 저장
 * ② WatermarkTemplate — 기존 3종 유지 + COMMUTE·STUDY·DAILY_MEAL 3종, 4개 언어(ko/en/zh-rCN/mn) 310키
 * ③ WatermarkComposer·WatermarkRenderer·DateStampRenderer·WatermarkPreviewView — 토글을 미리보기와 저장 사진에 똑같이 반영
 * ④ ui/WatermarkEditSheetUi + sheet_stamp — 6칸 템플릿 격자·토글 6개·스탬프 크기 5단계, 384dp 4개 언어 칩 맞춤
 * ⑤ core/PhotoEnhance + util/PhotoEnhancer — 모드 4종(끄기/자연스럽게/선명하게/화사하게), 밝기·대비·화이트밸런스(그레이월드)·
 *    채도·선명도(3×3 언샤프), 분석(평균 밝기·역광·강도), 검정/흰색/1×1 안전
 * ⑥ 촬영 순서: 원본 보정 → 워터마크 마지막(글자 번짐·왜곡 차단), 결과 시트 보정 칩·원본↔보정 비교·분석 안내
 * ⑦ 384dp 상단바 4개 언어 겹침 없음, 미리보기 PNG 저장, 소스 계약(외부 전송·클라우드 AI·광고/결제 SDK 없음)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V070WatermarkAiTest {

    private val prefsName = "logiscam"
    private val zone = ZoneId.of("Asia/Seoul")
    private val monday = ZonedDateTime.of(2027, 1, 4, 9, 5, 0, 0, zone).toInstant().toEpochMilli()
    private val previewDir = File("build/v070_preview")

    @Before
    fun resetPrefs() {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun prefs() = appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)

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

    private fun sampleData(
        memo: String? = "입구 검수 완료",
        site: String? = "이천 보세창고 A동",
        address: String? = "경기도 이천시 백사면 도립리",
        lat: Double? = 37.40712,
        lon: Double? = 127.53959,
        config: WatermarkConfig = WatermarkConfig.DEFAULT,
        template: WatermarkTemplate = WatermarkTemplate.INBOUND_CHECK
    ) = WatermarkData(
        template = template,
        capturedAtMillis = monday,
        zone = zone,
        siteName = site,
        memo = memo,
        stampSize = StampSize.DEFAULT,
        address = address,
        latitude = lat,
        longitude = lon,
        config = config
    )

    private fun countNonBackground(bitmap: Bitmap, background: Int): Int {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels.count { it != background }
    }

    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun lumaOf(p: Int): Double {
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return 0.299 * r + 0.587 * g + 0.114 * b
    }

    private fun meanLuma(pixels: IntArray): Double = pixels.sumOf { lumaOf(it) } / pixels.size

    private fun channelAvg(pixels: IntArray, shift: Int): Double =
        pixels.sumOf { ((it shr shift) and 0xFF).toInt() }.toDouble() / pixels.size

    private fun lumaVariance(pixels: IntArray): Double {
        val values = pixels.map { lumaOf(it) }
        val mean = values.average()
        return values.sumOf { (it - mean) * (it - mean) } / values.size
    }

    // ---------------------------------------------------------------- ① WatermarkConfig

    @Test
    fun watermarkConfig_defaultsMatchV067_andWithChangesOnlyOneItem() {
        val d = WatermarkConfig.DEFAULT
        assertFalse("로고 기본값은 꺼짐(v0.6.7 회귀 방지)", d.showLogo)
        assertTrue("메모 기본값은 켜짐", d.showMemo)
        assertTrue("날짜·시간 기본값은 켜짐", d.showDateTime)
        assertTrue("현장명 기본값은 켜짐", d.showSite)
        assertTrue("주소 기본값은 켜짐", d.showAddress)
        assertFalse("좌표 기본값은 꺼짐(v0.6.7 회귀 방지)", d.showCoordinates)
        assertEquals("011110", d.keyCode())
        assertFalse(d.isBlank)
        assertTrue(d.hasAnyText)

        assertEquals(6, WatermarkItem.entries.size)
        for (item in WatermarkItem.entries) {
            assertEquals("wm_show_${item.key}", item.prefsKey)
            for (lang in AppLanguage.entries) {
                assertTrue("${item.name} ${lang.name} label blank", item.label(lang).isNotBlank())
            }
            val flipped = d.with(item, !d.isOn(item))
            assertEquals(!d.isOn(item), flipped.isOn(item))
            // 한 항목만 바뀌고 나머지 5개는 그대로입니다.
            for (other in WatermarkItem.entries) {
                if (other != item) assertEquals("${other.name} must not change", d.isOn(other), flipped.isOn(other))
            }
        }
        val allOn = WatermarkItem.entries.fold(WatermarkConfig.DEFAULT) { c, i -> c.with(i, true) }
        assertEquals("111111", allOn.keyCode())
        val allOff = WatermarkItem.entries.fold(allOn) { c, i -> c.with(i, false) }
        assertEquals("000000", allOff.keyCode())
        assertTrue(allOff.isBlank)
        assertFalse(allOff.hasAnyText)
        assertEquals("로고", WatermarkItem.LOGO.label(AppLanguage.KOREAN))
        assertEquals("Logo", WatermarkItem.LOGO.label(AppLanguage.ENGLISH))
        assertEquals("标志", WatermarkItem.LOGO.label(AppLanguage.CHINESE))
        assertEquals("Лого", WatermarkItem.LOGO.label(AppLanguage.MONGOLIAN))
        assertEquals("Coordinates", WatermarkItem.COORDINATES.label(AppLanguage.ENGLISH))
    }

    @Test
    fun configStore_loadsV067DefaultsWhenAbsent_andRoundTripsInSharedPreferences() {
        assertEquals(WatermarkConfig.DEFAULT, WatermarkConfigStore.load(prefs()))
        // 일부만 저장돼 있으면 없는 항목은 기본값으로 채웁니다.
        prefs().edit().putBoolean("wm_show_memo", false).commit()
        val partial = WatermarkConfigStore.load(prefs())
        assertFalse(partial.showMemo)
        assertTrue(partial.showDateTime)
        assertTrue(partial.showAddress)
        assertFalse(partial.showLogo)

        val custom = WatermarkConfig(
            showLogo = true,
            showMemo = false,
            showDateTime = true,
            showSite = false,
            showAddress = true,
            showCoordinates = true
        )
        WatermarkConfigStore.save(prefs(), custom)
        assertEquals(custom, WatermarkConfigStore.load(prefs()))
        assertTrue(prefs().getBoolean("wm_show_logo", false))
        assertFalse(prefs().getBoolean("wm_show_memo", true))
        assertTrue(prefs().getBoolean("wm_show_coords", false))
        // 모든 항목이 개별 키로 저장됩니다.
        for (item in WatermarkItem.entries) {
            assertTrue("${item.prefsKey} missing", prefs().contains(item.prefsKey))
        }
    }

    // ---------------------------------------------------------------- ② 6종 템플릿·4개 언어

    @Test
    fun sixTemplates_haveIdsAndTitlesInFourLanguages_andFromIdIsBackwardCompatible() {
        assertEquals(
            listOf("INBOUND_CHECK", "WORK_DONE", "DEFECT", "COMMUTE", "STUDY", "DAILY_MEAL"),
            WatermarkTemplate.entries.map { it.name }
        )
        assertEquals("입고검수", WatermarkTemplate.INBOUND_CHECK.title(AppLanguage.KOREAN))
        assertEquals("작업완료", WatermarkTemplate.WORK_DONE.title(AppLanguage.KOREAN))
        assertEquals("불량기록", WatermarkTemplate.DEFECT.title(AppLanguage.KOREAN))
        // 신규 3종 4개 언어 100% 일치
        assertEquals("출퇴근", WatermarkTemplate.COMMUTE.title(AppLanguage.KOREAN))
        assertEquals("Clock in-out", WatermarkTemplate.COMMUTE.title(AppLanguage.ENGLISH))
        assertEquals("上下班", WatermarkTemplate.COMMUTE.title(AppLanguage.CHINESE))
        assertEquals("Ирсэн·явсан", WatermarkTemplate.COMMUTE.title(AppLanguage.MONGOLIAN))

        assertEquals("학습기록", WatermarkTemplate.STUDY.title(AppLanguage.KOREAN))
        assertEquals("Study log", WatermarkTemplate.STUDY.title(AppLanguage.ENGLISH))
        assertEquals("学习记录", WatermarkTemplate.STUDY.title(AppLanguage.CHINESE))
        assertEquals("Суралцсан бүртгэл", WatermarkTemplate.STUDY.title(AppLanguage.MONGOLIAN))

        assertEquals("일상·식단", WatermarkTemplate.DAILY_MEAL.title(AppLanguage.KOREAN))
        assertEquals("Daily & meal", WatermarkTemplate.DAILY_MEAL.title(AppLanguage.ENGLISH))
        assertEquals("日常·饮食", WatermarkTemplate.DAILY_MEAL.title(AppLanguage.CHINESE))
        assertEquals("Өдөр тутам·хоол", WatermarkTemplate.DAILY_MEAL.title(AppLanguage.MONGOLIAN))

        assertEquals("commute", WatermarkTemplate.COMMUTE.id)
        assertEquals("study", WatermarkTemplate.STUDY.id)
        assertEquals("daily_meal", WatermarkTemplate.DAILY_MEAL.id)
        for (tpl in WatermarkTemplate.entries) {
            assertEquals(tpl, WatermarkTemplate.fromId(tpl.id))
            for (lang in AppLanguage.entries) assertTrue("${tpl.name} ${lang.name}", tpl.title(lang).isNotBlank())
        }
        // 하위 호환: 모르는 id·null은 기존처럼 입고검수
        assertEquals(WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.fromId(null))
        assertEquals(WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.fromId("unknown"))
        assertEquals(WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.fromId(""))
    }

    @Test
    fun fourLanguageStrings_haveSameKeysAndOrder_withV092KeysAt418() {
        val ko = parseStrings(File("src/main/res/values/strings.xml").readText())
        val en = parseStrings(File("src/main/res/values-en/strings.xml").readText())
        val zh = parseStrings(File("src/main/res/values-zh-rCN/strings.xml").readText())
        val mn = parseStrings(File("src/main/res/values-mn/strings.xml").readText())

        assertEquals("4개 언어 키 개수가 모두 같아야 합니다", ko.size, en.size)
        assertEquals(ko.size, zh.size)
        assertEquals(ko.size, mn.size)
        assertEquals("v0.10.0 키 개수", 430, ko.size)
        assertEquals("en 키 순서", ko.keys.toList(), en.keys.toList())
        assertEquals("zh 키 순서", ko.keys.toList(), zh.keys.toList())
        assertEquals("mn 키 순서", ko.keys.toList(), mn.keys.toList())

        val spec = Regex("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]")
        val hangul = Regex("[\\uAC00-\\uD7A3]")
        val newKeys = listOf(
            "wm_template_commute", "wm_template_study", "wm_template_daily",
            "stamp_items_label", "stamp_item_logo", "stamp_item_memo", "stamp_item_datetime",
            "stamp_item_site", "stamp_item_address", "stamp_item_coords", "stamp_items_caption",
            "enhance_section_label", "enhance_caption", "enhance_chip_desc", "enhance_compare_label",
            "enhance_changed", "enhance_apply_note",
            "enhance_hint_backlit", "enhance_hint_dark", "enhance_hint_bright", "enhance_hint_ok",
            "enhance_hint_detail"
        )
        assertEquals(22, newKeys.size)
        for (key in ko.keys) {
            for (map in listOf(en, zh, mn)) {
                assertTrue("'$key' blank", map.getValue(key).isNotBlank())
                assertEquals(
                    "format specifiers of '$key'",
                    spec.findAll(ko.getValue(key)).map { it.value }.toList(),
                    spec.findAll(map.getValue(key)).map { it.value }.toList()
                )
                assertEquals(
                    "newline count of '$key'",
                    Regex("\\\\n").findAll(ko.getValue(key)).count(),
                    Regex("\\\\n").findAll(map.getValue(key)).count()
                )
            }
        }
        for (key in newKeys) {
            assertTrue("ko '$key' blank", ko.getValue(key).isNotBlank())
            // 몽골어 새 키에 한글이 남으면 안 됩니다(고유명사·원어 표기 제외).
            assertFalse("mn '$key' has Hangul: ${mn.getValue(key)}", hangul.containsMatchIn(mn.getValue(key)))
        }
        // 템플릿 이름 4개 언어 값
        assertEquals("출퇴근", ko.getValue("wm_template_commute"))
        assertEquals("Clock in-out", en.getValue("wm_template_commute"))
        assertEquals("上下班", zh.getValue("wm_template_commute"))
        assertEquals("Ирсэн·явсан", mn.getValue("wm_template_commute"))
        assertEquals("일상·식단", ko.getValue("wm_template_daily"))
        assertEquals("Daily &amp; meal", en.getValue("wm_template_daily"))
        // 시트 제목은 `스탬프 편집`으로 바뀌었습니다.
        assertEquals("스탬프 편집", ko.getValue("stamp_sheet_title"))
        assertEquals("Edit stamp", en.getValue("stamp_sheet_title"))
        assertEquals("编辑水印", zh.getValue("stamp_sheet_title"))
        assertEquals("Тамга засах", mn.getValue("stamp_sheet_title"))
        // 정직한 온디바이스 표기
        assertTrue(ko.getValue("enhance_section_label").contains("온디바이스"))
        assertTrue(ko.getValue("enhance_caption").contains("외부로 전송되지 않습니다"))
        assertTrue(ko.getValue("enhance_caption").contains("클라우드 생성형 AI 아님"))
        assertTrue(en.getValue("enhance_caption").contains("never uploaded"))
        assertTrue(zh.getValue("enhance_caption").contains("不会上传"))
        assertTrue(zh.getValue("enhance_section_label").contains("本机"))
        assertTrue(mn.getValue("enhance_section_label").contains("Утсан дотор"))
    }

    // ---------------------------------------------------------------- ③ 토글 반영(문구·미리보기·렌더러)

    @Test
    fun composer_defaultMatchesV067_andTogglesHideOrShowEachLine() {
        val data = sampleData()
        assertEquals(
            listOf("입구 검수 완료", "2027.01.04 (월) 09:05", "현장 이천 보세창고 A동", "경기도 이천시 백사면 도립리"),
            WatermarkComposer.lines(data, AppLanguage.KOREAN)
        )
        // 메모 끄기
        assertEquals(
            listOf("2027.01.04 (월) 09:05", "현장 이천 보세창고 A동", "경기도 이천시 백사면 도립리"),
            WatermarkComposer.lines(data.copy(config = data.config.with(WatermarkItem.MEMO, false)), AppLanguage.KOREAN)
        )
        // 날짜·시간 끄기
        assertEquals(
            listOf("입구 검수 완료", "현장 이천 보세창고 A동", "경기도 이천시 백사면 도립리"),
            WatermarkComposer.lines(data.copy(config = data.config.with(WatermarkItem.DATE_TIME, false)), AppLanguage.KOREAN)
        )
        // 현장명 끄기
        assertEquals(
            listOf("입구 검수 완료", "2027.01.04 (월) 09:05", "경기도 이천시 백사면 도립리"),
            WatermarkComposer.lines(data.copy(config = data.config.with(WatermarkItem.SITE, false)), AppLanguage.KOREAN)
        )
        // 주소 끄기 → 위치 줄 없음
        assertEquals(
            listOf("입구 검수 완료", "2027.01.04 (월) 09:05", "현장 이천 보세창고 A동"),
            WatermarkComposer.lines(data.copy(config = data.config.with(WatermarkItem.ADDRESS, false)), AppLanguage.KOREAN)
        )
        // 좌표 켜기 → 주소가 있어도 맨 아래 위경도 줄 추가
        val withCoords = data.copy(config = data.config.with(WatermarkItem.COORDINATES, true))
        assertEquals(
            listOf(
                "입구 검수 완료", "2027.01.04 (월) 09:05", "현장 이천 보세창고 A동",
                "경기도 이천시 백사면 도립리", "위도 37.40712, 경도 127.53959"
            ),
            WatermarkComposer.lines(withCoords, AppLanguage.KOREAN)
        )
        assertEquals(
            "Lat 37.40712, Lon 127.53959",
            WatermarkComposer.coordinateLine(withCoords, AppLanguage.ENGLISH)
        )
        // 주소 끄고 좌표만 켜면 좌표 한 줄만 남습니다.
        val onlyCoords = data.copy(config = WatermarkConfig(false, false, false, false, false, true))
        assertEquals(listOf("위도 37.40712, 경도 127.53959"), WatermarkComposer.lines(onlyCoords, AppLanguage.KOREAN))
        // 주소가 없고 좌표가 없으면 좌표 토글을 켜도 줄이 없습니다.
        val noLocation = sampleData(address = null, lat = null, lon = null)
            .copy(config = WatermarkConfig(false, false, false, false, false, true))
        assertEquals(emptyList<String>(), WatermarkComposer.lines(noLocation, AppLanguage.KOREAN))
        // 주소 폴백(위경도)과 좌표 줄이 같은 문구면 두 번 찍지 않습니다.
        val fallback = sampleData(address = null).copy(config = WatermarkConfig(false, false, false, false, true, true))
        assertEquals(listOf("위도 37.40712, 경도 127.53959"), WatermarkComposer.lines(fallback, AppLanguage.KOREAN))
        // 로고는 글자 줄 목록이 아니라 렌더러가 따로 그립니다(줄 목록 변화 없음).
        val logoOn = data.copy(config = data.config.with(WatermarkItem.LOGO, true))
        assertEquals(WatermarkComposer.lines(data, AppLanguage.KOREAN), WatermarkComposer.lines(logoOn, AppLanguage.KOREAN))
        // 모두 끄면 빈 목록
        val blank = data.copy(config = WatermarkConfig(false, false, false, false, false, false))
        assertEquals(emptyList<String>(), WatermarkComposer.lines(blank, AppLanguage.KOREAN))
        // 모르는 config가 기본값과 같으면 v0.6.7과 동일합니다(좌표·로고 없음).
        assertNull(WatermarkComposer.coordinateLine(data, AppLanguage.KOREAN))
        // 동영상 스탬프 키에 토글 상태가 들어갑니다.
        val baseKey = WatermarkComposer.stampKey(data, AppLanguage.KOREAN)
        assertTrue(baseKey != WatermarkComposer.stampKey(logoOn, AppLanguage.KOREAN))
        assertTrue(baseKey != WatermarkComposer.stampKey(withCoords, AppLanguage.KOREAN))
        assertTrue(baseKey != WatermarkComposer.stampKey(
            data.copy(config = data.config.with(WatermarkItem.MEMO, false)), AppLanguage.KOREAN
        ))
    }

    @Test
    fun renderer_appliesEachToggle_andBlankConfigLeavesPhotoUntouched() {
        val background = Color.rgb(12, 20, 32)
        val source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        source.eraseColor(background)
        val data = sampleData()

        val defaultOut = WatermarkRenderer.render(source, data, AppLanguage.KOREAN)
        val defaultCount = countNonBackground(defaultOut, background)
        assertTrue("기본 스탬프가 그려져야 합니다: $defaultCount", defaultCount > 500)

        val blankConfig = WatermarkConfig(false, false, false, false, false, false)
        val blankOut = WatermarkRenderer.render(source, data.copy(config = blankConfig), AppLanguage.KOREAN)
        assertEquals("모든 항목을 끄면 사진에 아무것도 그리지 않습니다", 0, countNonBackground(blankOut, background))
        for (item in listOf(WatermarkItem.MEMO, WatermarkItem.DATE_TIME, WatermarkItem.SITE, WatermarkItem.ADDRESS)) {
            val off = WatermarkRenderer.render(
                source, data.copy(config = data.config.with(item, false)), AppLanguage.KOREAN
            )
            val offCount = countNonBackground(off, background)
            assertTrue("${item.name} 끄면 픽셀이 줄어야 합니다: default=$defaultCount off=$offCount", offCount < defaultCount)
        }
        // 로고·좌표는 켜면 픽셀이 늘어납니다.
        val logoOn = WatermarkRenderer.render(
            source, data.copy(config = data.config.with(WatermarkItem.LOGO, true)), AppLanguage.KOREAN
        )
        assertTrue(countNonBackground(logoOn, background) > defaultCount)
        val coordsOn = WatermarkRenderer.render(
            source, data.copy(config = data.config.with(WatermarkItem.COORDINATES, true)), AppLanguage.KOREAN
        )
        assertTrue(countNonBackground(coordsOn, background) > defaultCount)
        // 극단 입력에서도 안전합니다.
        val tiny = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(background) }
        assertNotNull(WatermarkRenderer.render(tiny, data.copy(config = WatermarkConfig(true, true, true, true, true, true)), AppLanguage.MONGOLIAN))
        assertNotNull(WatermarkRenderer.render(tiny, data.copy(config = blankConfig), AppLanguage.CHINESE))
    }

    @Test
    fun dateStampRenderer_followsConfig_withoutChangingV067Default() {
        val background = Color.rgb(10, 16, 24)
        val source = Bitmap.createBitmap(300, 220, Bitmap.Config.ARGB_8888)
        source.eraseColor(background)
        val defaultOut = DateStampRenderer.render(source, "2027.01.04 09:05", "네트워크 기준(OS)")
        val defaultCount = countNonBackground(defaultOut, background)
        assertTrue(defaultCount > 100)

        val noDate = DateStampRenderer.render(
            source, "2027.01.04 09:05", "네트워크 기준(OS)",
            WatermarkConfig(showLogo = false, showDateTime = false)
        )
        assertEquals("날짜·시간을 끄고 로고도 끄면 날짜 상자를 그리지 않습니다", 0, countNonBackground(noDate, background))

        val logoOnly = DateStampRenderer.render(
            source, "2027.01.04 09:05", "네트워크 기준(OS)",
            WatermarkConfig(showLogo = true, showDateTime = false)
        )
        assertTrue("로고만 켜면 로고 줄만 그립니다", countNonBackground(logoOnly, background) > 0)
        assertTrue(countNonBackground(logoOnly, background) < defaultCount)
    }

    @Test
    fun previewView_reflectsConfigInRealTime() {
        val ctx = themed()
        val view = WatermarkPreviewView(ctx)
        val w = px(ctx, 300)
        val h = px(ctx, 200)

        fun drawView(data: WatermarkData): Bitmap {
            view.show(data, AppLanguage.KOREAN)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            return bmp
        }

        val data = sampleData()
        val defaultBmp = drawView(data)
        val defaultAlpha = countNonBackground(defaultBmp, 0)
        assertTrue("미리보기에 스탬프가 보여야 합니다", defaultAlpha > 100)

        val blankBmp = drawView(data.copy(config = WatermarkConfig(false, false, false, false, false, false)))
        assertEquals("모두 끄면 미리보기에도 아무것도 그리지 않습니다", 0, countNonBackground(blankBmp, 0))

        val logoBmp = drawView(data.copy(config = data.config.with(WatermarkItem.LOGO, true)))
        assertTrue(countNonBackground(logoBmp, 0) > defaultAlpha)

        val dateOffBmp = drawView(data.copy(config = data.config.with(WatermarkItem.DATE_TIME, false)))
        assertTrue(countNonBackground(dateOffBmp, 0) < defaultAlpha)
    }

    // ---------------------------------------------------------------- ④ 워터마크 편집 시트 UI

    @Test
    fun editSheetUi_bindsSixTemplatesSixTogglesAndSize_withoutLoopingCallbacks() {
        val ctx = themed()
        val view = inflate(R.layout.sheet_stamp, ctx)
        val pickedTemplates = ArrayList<WatermarkTemplate>()
        val configs = ArrayList<WatermarkConfig>()
        val sizes = ArrayList<StampSize>()

        WatermarkEditSheetUi.bind(
            view = view,
            language = AppLanguage.KOREAN,
            template = WatermarkTemplate.INBOUND_CHECK,
            config = WatermarkConfig.DEFAULT,
            stampSize = StampSize.MEDIUM,
            onTemplate = { pickedTemplates += it },
            onConfig = { configs += it },
            onSize = { sizes += it }
        )

        // 6칸 템플릿 격자
        val templates = mapOf(
            R.id.btnTplInbound to "입고검수", R.id.btnTplWork to "작업완료", R.id.btnTplDefect to "불량기록",
            R.id.btnTplCommute to "출퇴근", R.id.btnTplStudy to "학습기록", R.id.btnTplDaily to "일상·식단"
        )
        for ((id, title) in templates) {
            assertEquals(title, view.findViewById<TextView>(id).text.toString())
        }
        view.findViewById<View>(R.id.btnTplCommute).performClick()
        assertEquals(listOf(WatermarkTemplate.COMMUTE), pickedTemplates)

        // 토글 6개 기본값(v0.6.7 동일: 로고 OFF, 메모·날짜·현장·주소 ON, 좌표 OFF)
        val switches = mapOf(
            R.id.swWmLogo to false, R.id.swWmMemo to true, R.id.swWmDateTime to true,
            R.id.swWmSite to true, R.id.swWmAddress to true, R.id.swWmCoords to false
        )
        for ((id, expected) in switches) {
            assertEquals(expected, view.findViewById<SwitchCompat>(id).isChecked)
        }
        assertEquals("로고", view.findViewById<TextView>(R.id.tvWmLogoLabel).text.toString())
        assertEquals("메모/제목", view.findViewById<TextView>(R.id.tvWmMemoLabel).text.toString())
        assertEquals("날짜·시간", view.findViewById<TextView>(R.id.tvWmDateTimeLabel).text.toString())
        assertEquals("현장명", view.findViewById<TextView>(R.id.tvWmSiteLabel).text.toString())
        assertEquals("주소", view.findViewById<TextView>(R.id.tvWmAddressLabel).text.toString())
        assertEquals("좌표", view.findViewById<TextView>(R.id.tvWmCoordsLabel).text.toString())

        // 행 클릭으로 토글
        view.findViewById<View>(R.id.rowWmLogo).performClick()
        assertEquals(1, configs.size)
        assertTrue(configs.last().showLogo)
        assertTrue("다른 항목은 그대로", configs.last().showMemo)
        view.findViewById<View>(R.id.rowWmDateTime).performClick()
        assertEquals(2, configs.size)
        assertFalse(configs.last().showDateTime)
        assertTrue(configs.last().showLogo)
        // 스위치를 직접 바꿔도 콜백은 한 번만
        val swMemo = view.findViewById<SwitchCompat>(R.id.swWmMemo)
        swMemo.isChecked = false
        assertEquals(3, configs.size)
        assertFalse(configs.last().showMemo)
        // 같은 값으로 다시 설정하면 콜백 없음
        swMemo.isChecked = false
        assertEquals(3, configs.size)

        // 스탬프 크기 5단계
        val sizeTexts = (0..4).map { view.findViewById<TextView>(ctx.resources.getIdentifier("btnSize$it", "id", ctx.packageName)).text.toString() }
        assertEquals(listOf("아주 작게", "작게", "보통", "크게", "아주 크게"), sizeTexts)
        view.findViewById<View>(R.id.btnSize3).performClick()
        assertEquals(listOf(StampSize.LARGE), sizes)

        // render()는 콜백 없이 상태만 다시 칠합니다.
        val beforeConfigs = configs.size
        val state = WatermarkConfig.DEFAULT.with(WatermarkItem.SITE, false).with(WatermarkItem.LOGO, true)
        WatermarkEditSheetUi.render(view, WatermarkTemplate.STUDY, state, StampSize.XLARGE)
        assertEquals("render는 콜백을 부르지 않습니다", beforeConfigs, configs.size)
        assertTrue(view.findViewById<SwitchCompat>(R.id.swWmLogo).isChecked)
        assertFalse(view.findViewById<SwitchCompat>(R.id.swWmSite).isChecked)
        assertEquals(
            ctx.getColor(R.color.white),
            view.findViewById<TextView>(R.id.btnTplStudy).currentTextColor
        )
        assertEquals(
            ctx.getColor(R.color.text2),
            view.findViewById<TextView>(R.id.btnTplInbound).currentTextColor
        )
        // render 뒤에도 클릭 콜백은 계속 살아 있습니다.
        view.findViewById<View>(R.id.rowWmCoords).performClick()
        assertEquals(beforeConfigs + 1, configs.size)
        assertTrue(configs.last().showCoordinates)
    }

    @Test
    fun editSheetLayout_hasAllV070Controls_andTemplateGridFitsAt384dpInFourLanguages() {
        val requiredIds = listOf(
            "stampSheetScroll", "btnStampClose", "stampPreviewBox", "stampPreviewView", "stampTemplateRow",
            "btnTplInbound", "btnTplWork", "btnTplDefect", "btnTplCommute", "btnTplStudy", "btnTplDaily",
            "stampToggleList", "rowWmLogo", "swWmLogo", "rowWmMemo", "swWmMemo", "rowWmDateTime", "swWmDateTime",
            "rowWmSite", "swWmSite", "rowWmAddress", "swWmAddress", "rowWmCoords", "swWmCoords",
            "etStampMemo", "etStampSite", "stampSizeRow", "btnSize0", "btnSize4"
        )
        val layoutXml = File("src/main/res/layout/sheet_stamp.xml").readText()
        for (id in requiredIds) assertTrue("@+id/$id missing in sheet_stamp.xml", layoutXml.contains("@+id/$id"))

        for (language in AppLanguage.entries) {
            val ctx = localized(language)
            val view = inflate(R.layout.sheet_stamp, ctx)
            // 번역문이 바뀌지 않도록 설계된 긴 칩(몽골어 포함)이 잘리지 않는지 실제 폭으로 확인합니다.
            WatermarkEditSheetUi.bind(
                view, language, WatermarkTemplate.INBOUND_CHECK, WatermarkConfig.DEFAULT, StampSize.MEDIUM, {}, {}, {}
            )
            val w = px(ctx, 384)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(px(ctx, 2400), View.MeasureSpec.AT_MOST)
            )
            view.layout(0, 0, w, view.measuredHeight)
            for (id in listOf(R.id.btnTplInbound, R.id.btnTplWork, R.id.btnTplDefect, R.id.btnTplCommute, R.id.btnTplStudy, R.id.btnTplDaily)) {
                val chip = view.findViewById<TextView>(id)
                val textWidth = chip.paint.measureText(chip.text.toString())
                val available = chip.width - chip.paddingLeft - chip.paddingRight
                assertTrue(
                    "$language ${ctx.resources.getResourceEntryName(id)} '${chip.text}' (${textWidth}px) must fit in ${available}px",
                    chip.width > 0 && textWidth <= available + 1f
                )
            }
            // 토글 6개 행이 모두 보이고 스위치 6개가 있습니다.
            for (id in listOf(R.id.rowWmLogo, R.id.rowWmMemo, R.id.rowWmDateTime, R.id.rowWmSite, R.id.rowWmAddress, R.id.rowWmCoords)) {
                val row = view.findViewById<View>(id)
                assertTrue("$language row width", row.width > 0)
            }
            assertEquals(6, listOf(R.id.swWmLogo, R.id.swWmMemo, R.id.swWmDateTime, R.id.swWmSite, R.id.swWmAddress, R.id.swWmCoords).count {
                view.findViewById<SwitchCompat>(it).isChecked || !view.findViewById<SwitchCompat>(it).isChecked
            })
        }
    }

    // ---------------------------------------------------------------- ⑤ PhotoEnhance 순수 계산

    @Test
    fun enhanceModes_haveFourModesAndFourLanguageLabels() {
        assertEquals(listOf("OFF", "NATURAL", "CRISP_DOC", "VIVID_FOOD"), EnhanceMode.entries.map { it.name })
        assertEquals("끄기", EnhanceMode.OFF.label(AppLanguage.KOREAN))
        assertEquals("자연스럽게", EnhanceMode.NATURAL.label(AppLanguage.KOREAN))
        assertEquals("선명하게", EnhanceMode.CRISP_DOC.label(AppLanguage.KOREAN))
        assertEquals("화사하게", EnhanceMode.VIVID_FOOD.label(AppLanguage.KOREAN))
        assertEquals("Natural", EnhanceMode.NATURAL.label(AppLanguage.ENGLISH))
        assertEquals("自然", EnhanceMode.NATURAL.label(AppLanguage.CHINESE))
        assertEquals("Байгалийн", EnhanceMode.NATURAL.label(AppLanguage.MONGOLIAN))
        assertEquals("Off", EnhanceMode.OFF.label(AppLanguage.ENGLISH))
        assertEquals("关闭", EnhanceMode.OFF.label(AppLanguage.CHINESE))
        assertEquals("Унтраах", EnhanceMode.OFF.label(AppLanguage.MONGOLIAN))
        for (mode in EnhanceMode.entries) {
            for (lang in AppLanguage.entries) assertTrue(mode.label(lang).isNotBlank())
        }
        assertEquals("enhance_mode", EnhanceMode.PREFS_KEY)
        assertEquals(EnhanceMode.OFF, EnhanceMode.DEFAULT)
        assertEquals(EnhanceMode.OFF, EnhanceMode.fromName(null))
        assertEquals(EnhanceMode.OFF, EnhanceMode.fromName("nope"))
        assertEquals(EnhanceMode.CRISP_DOC, EnhanceMode.fromName("CRISP_DOC"))
        assertTrue(PhotoEnhance.params(EnhanceMode.OFF, EnhanceAnalysis.EMPTY).isIdentity)
    }

    @Test
    fun analyze_detectsDarkBrightBacklit_andRejectsBadInput() {
        val dark = IntArray(32 * 32) { 40 }
        val darkAnalysis = PhotoEnhance.analyze(dark, 32, 32)
        assertEquals(40.0, darkAnalysis.meanLuma, 0.001)
        assertEquals(1.0, darkAnalysis.darkRatio, 0.001)
        assertEquals(0.0, darkAnalysis.brightRatio, 0.001)
        assertEquals(0.75f, darkAnalysis.strength, 0.001f)
        assertFalse(darkAnalysis.backlit)
        assertEquals(40, darkAnalysis.meanLumaInt)

        val bright = IntArray(32 * 32) { 250 }
        val brightAnalysis = PhotoEnhance.analyze(bright, 32, 32)
        assertEquals(1.0, brightAnalysis.brightRatio, 0.001)
        assertEquals(0.55f, brightAnalysis.strength, 0.001f)

        // 역광: 가운데 50% 상자는 밝고 가장자리는 어둡습니다.
        val w = 40
        val h = 40
        val backlitLuma = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if (x in 10 until 30 && y in 10 until 30) 220 else 40
        }
        val backlit = PhotoEnhance.analyze(backlitLuma, w, h)
        assertTrue(backlit.backlit)
        assertEquals(220.0, backlit.centerLuma, 0.001)
        assertEquals(40.0, backlit.borderLuma, 0.001)
        assertEquals(0.80f, backlit.strength, 0.001f)

        val flat = IntArray(32 * 32) { 128 }
        val flatAnalysis = PhotoEnhance.analyze(flat, 32, 32)
        assertFalse(flatAnalysis.backlit)
        assertEquals(0.35f, flatAnalysis.strength, 0.001f)
        assertEquals(35, flatAnalysis.strengthPercent)
        assertEquals(128, flatAnalysis.meanLumaInt)

        // 빈 값·잘못된 크기
        assertEquals(EnhanceAnalysis.EMPTY, PhotoEnhance.analyze(IntArray(0), 10, 10))
        assertEquals(EnhanceAnalysis.EMPTY, PhotoEnhance.analyze(IntArray(10), 0, 10))
        assertEquals(EnhanceAnalysis.EMPTY, PhotoEnhance.analyze(IntArray(10), 4, 4))
        // analyzeRgba
        val pixels = IntArray(16) { argb(128, 128, 128) }
        val rgba = PhotoEnhance.analyzeRgba(pixels, 4, 4)
        assertEquals(128.0, rgba.meanLuma, 0.5)
    }

    @Test
    fun whiteBalance_grayWorldGains_areClamped_andNeutralizeColorCast() {
        // 노란 조명처럼 R가 센 사진 → R 이득을 줄이고 B·G 이득을 올립니다.
        val gains = PhotoEnhance.grayWorldGains(180.0 * 10, 100.0 * 10, 100.0 * 10, 10)
        assertTrue(gains[0] < 1f)
        assertTrue(gains[1] > 1f)
        assertTrue(gains[2] > 1f)
        for (g in gains) assertTrue("gain out of clamp: $g", g in 0.80f..1.25f)
        // 빈 값
        assertArrayEquals(floatArrayOf(1f, 1f, 1f), PhotoEnhance.grayWorldGains(0.0, 0.0, 0.0, 0), 0.001f)
        assertArrayEquals(floatArrayOf(1f, 1f, 1f), PhotoEnhance.grayWorldGains(0.0, 0.0, 0.0, 10), 0.001f)
        // 극단적인 색 치우침도 0.80~1.25 안으로 제한
        val extreme = PhotoEnhance.grayWorldGains(255.0, 1.0, 1.0, 10)
        for (g in extreme) assertTrue(g in 0.80f..1.25f)

        val pixels = IntArray(16) { argb(180, 100, 100) }
        val out = PhotoEnhance.apply(pixels, 4, 4, EnhanceMode.NATURAL)
        val gapBefore = channelAvg(pixels, 16) - channelAvg(pixels, 0)
        val gapAfter = channelAvg(out, 16) - channelAvg(out, 0)
        assertTrue("R-B 차이가 줄어야 합니다: before=$gapBefore after=$gapAfter", gapAfter < gapBefore)
    }

    @Test
    fun apply_naturalBrightensDarkDocAddsContrastVividAddsSaturation_andOffIsIdentity() {
        val darkGray = IntArray(64) { argb(90, 90, 90) }
        val offOut = PhotoEnhance.apply(darkGray, 8, 8, EnhanceMode.OFF)
        assertArrayEquals(darkGray, offOut)
        assertNotSame(darkGray, offOut)

        val natural = PhotoEnhance.apply(darkGray, 8, 8, EnhanceMode.NATURAL)
        assertTrue("자연스럽게는 어두운 사진을 밝힙니다", meanLuma(natural) > meanLuma(darkGray))

        // 선명하게: 낮은 대비 그라디언트의 대비(분산)를 키웁니다.
        val gradient = IntArray(16 * 16) { i ->
            val v = 90 + (i % 16) * 4 // 90..150 저대비
            argb(v, v, v)
        }
        val beforeVar = lumaVariance(gradient)
        val crisp = PhotoEnhance.apply(gradient, 16, 16, EnhanceMode.CRISP_DOC)
        assertTrue("선명하게는 대비를 키웁니다: $beforeVar → ${lumaVariance(crisp)}", lumaVariance(crisp) > beforeVar)

        // 화사하게: 색 채도(최대-최소 채널 차이)를 키웁니다.
        // 채널 평균이 고른(흰색 기준이 무너지지 않는) 빨강·청록 반반 사진으로 화이트밸런스 영향 없이 채도만 봅니다.
        val colorful = IntArray(16) { i -> if (i % 2 == 0) argb(200, 80, 80) else argb(80, 200, 200) }
        fun spread(p: Int): Int {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            return max(r, max(g, b)) - min(r, min(g, b))
        }
        val vivid = PhotoEnhance.apply(colorful, 4, 4, EnhanceMode.VIVID_FOOD)
        assertTrue("화사하게는 채도를 키웁니다: ${spread(colorful[0])} → ${spread(vivid[0])}", spread(vivid[0]) > spread(colorful[0]))
        val vividParams = PhotoEnhance.params(EnhanceMode.VIVID_FOOD, PhotoEnhance.analyzeRgba(colorful, 4, 4))
        assertTrue("화사하게 채도 계수는 1보다 커야 합니다: ${vividParams.saturation}", vividParams.saturation > 1f)

        val pNatural = PhotoEnhance.params(EnhanceMode.NATURAL, PhotoEnhance.analyze(IntArray(16) { 90 }, 4, 4))
        assertTrue(pNatural.exposureGain > 1f)
        assertTrue(pNatural.sharpen > 0f)
        val pCrisp = PhotoEnhance.params(EnhanceMode.CRISP_DOC, PhotoEnhance.analyze(IntArray(16) { 128 }, 4, 4))
        assertTrue(pCrisp.contrast > 1f)
        assertTrue(pCrisp.sharpen > pNatural.sharpen)
        val pVivid = PhotoEnhance.params(EnhanceMode.VIVID_FOOD, PhotoEnhance.analyze(IntArray(16) { 128 }, 4, 4))
        assertTrue(pVivid.saturation > pCrisp.saturation)
        // 모든 값이 유한하고 상식적인 범위입니다.
        for (p in listOf(pNatural, pCrisp, pVivid)) {
            listOf(p.exposureGain, p.contrast, p.saturation, p.sharpen, p.wbR, p.wbG, p.wbB).forEach {
                assertTrue("non-finite param", it.isFinite())
            }
            assertTrue(p.exposureGain in 0.5f..2f)
            assertTrue(p.contrast in 0.8f..1.5f)
        }
    }

    @Test
    fun apply_extremeInputs_blackWhiteTinyAndEmpty_areSafeAndClamped() {
        for (mode in EnhanceMode.entries) {
            // 1×1 검정
            val black = intArrayOf(argb(0, 0, 0))
            val blackOut = PhotoEnhance.apply(black, 1, 1, mode)
            assertEquals("검정은 $mode 뒤에도 검정이어야 합니다", argb(0, 0, 0), blackOut[0])
            // 1×1 흰색: 넘침·뒤집힘 없이 거의 흰색(250~255)을 유지해야 합니다.
            val white = intArrayOf(argb(255, 255, 255))
            val whiteOut = PhotoEnhance.apply(white, 1, 1, mode)
            val wr = (whiteOut[0] shr 16) and 0xFF
            val wg = (whiteOut[0] shr 8) and 0xFF
            val wb = whiteOut[0] and 0xFF
            assertTrue("흰색이 $mode 뒤에 250~255 범위여야 합니다: $wr,$wg,$wb", wr in 250..255 && wg in 250..255 && wb in 250..255)
            // 3×3 패턴: 알파 유지·0~255 범위
            val pattern = IntArray(9) { i -> argb((i * 37) % 256, (i * 91) % 256, (i * 53) % 256) }
            val out = PhotoEnhance.apply(pattern, 3, 3, mode)
            assertEquals(9, out.size)
            for (p in out) {
                assertEquals(0xFF, (p ushr 24) and 0xFF)
                assertTrue(((p shr 16) and 0xFF) in 0..255)
                assertTrue(((p shr 8) and 0xFF) in 0..255)
                assertTrue((p and 0xFF) in 0..255)
            }
            // 빈 입력·0 크기
            val empty = PhotoEnhance.apply(IntArray(0), 0, 0, mode)
            assertEquals(0, empty.size)
            val tooSmall = PhotoEnhance.apply(IntArray(4), 10, 10, mode)
            assertEquals(4, tooSmall.size)
        }
        // 아주 작은 2×2에서도 분석·적용 안전
        val tiny = IntArray(4) { argb(120, 130, 140) }
        val analysis = PhotoEnhance.analyzeRgba(tiny, 2, 2)
        assertTrue(analysis.meanLuma.isFinite())
        assertTrue(analysis.strength in 0.2f..0.9f)
        assertNotNull(PhotoEnhance.apply(tiny, 2, 2, EnhanceMode.CRISP_DOC, analysis))
        // 분석을 직접 넘기면 그대로 씁니다.
        val forced = PhotoEnhance.apply(tiny, 2, 2, EnhanceMode.NATURAL, EnhanceAnalysis.EMPTY)
        assertNotNull(forced)
    }

    // ---------------------------------------------------------------- ⑥ PhotoEnhancer(Bitmap)

    @Test
    fun photoEnhancer_offReturnsSameBitmap_naturalBrightens_smallAndAnalyzeSafe() {
        val bmp = Bitmap.createBitmap(48, 36, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(argb(90, 90, 90))
        val off = PhotoEnhancer.enhance(bmp, EnhanceMode.OFF)
        assertSame("끄기는 원본을 그대로 돌려줍니다", bmp, off)
        val natural = PhotoEnhancer.enhance(bmp, EnhanceMode.NATURAL)
        assertNotSame(bmp, natural)
        assertEquals(48, natural.width)
        assertEquals(36, natural.height)
        val outPixels = IntArray(48 * 36)
        natural.getPixels(outPixels, 0, 48, 0, 0, 48, 36)
        assertTrue("자연스럽게 보정 후 평균 밝기가 올라가야 합니다", meanLuma(outPixels) > 90.0)

        for (mode in listOf(EnhanceMode.CRISP_DOC, EnhanceMode.VIVID_FOOD)) {
            val out = PhotoEnhancer.enhance(bmp, mode)
            assertNotSame(bmp, out)
            assertEquals(48, out.width)
        }
        val analysis = PhotoEnhancer.analyze(bmp)
        assertTrue("균일한 회색(90)의 평균 밝기: ${analysis.meanLuma}", abs(analysis.meanLuma - 90.0) < 2.0)
        assertFalse(analysis.backlit)

        val tiny = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(argb(255, 255, 255)) }
        val tinyOut = PhotoEnhancer.enhance(tiny, EnhanceMode.CRISP_DOC)
        assertEquals(1, tinyOut.width)
        assertEquals(1, tinyOut.height)
        assertEquals(255, tinyOut.getPixel(0, 0) and 0xFF)
    }

    // ---------------------------------------------------------------- ⑦ 결과 시트 보정 UI·저장

    @Test
    fun enhanceSheetUi_bindsFourChips_hintAndCompareSwitch() {
        val ctx = themed()
        val view = inflate(R.layout.sheet_export, ctx)
        val picked = ArrayList<EnhanceMode>()
        EnhanceSheetUi.bindModes(view, AppLanguage.KOREAN, EnhanceMode.OFF) { picked += it }
        assertEquals("끄기", view.findViewById<TextView>(R.id.btnEnhanceOff).text.toString())
        assertEquals("자연스럽게", view.findViewById<TextView>(R.id.btnEnhanceNatural).text.toString())
        assertEquals("선명하게", view.findViewById<TextView>(R.id.btnEnhanceCrisp).text.toString())
        assertEquals("화사하게", view.findViewById<TextView>(R.id.btnEnhanceVivid).text.toString())
        assertTrue(view.findViewById<TextView>(R.id.btnEnhanceOff).currentTextColor == ctx.getColor(R.color.white))
        assertTrue(view.findViewById<TextView>(R.id.btnEnhanceNatural).currentTextColor == ctx.getColor(R.color.text2))
        view.findViewById<View>(R.id.btnEnhanceVivid).performClick()
        assertEquals(listOf(EnhanceMode.VIVID_FOOD), picked)
        EnhanceSheetUi.renderModes(view, EnhanceMode.CRISP_DOC)
        assertEquals(ctx.getColor(R.color.white), view.findViewById<TextView>(R.id.btnEnhanceCrisp).currentTextColor)
        assertEquals(ctx.getColor(R.color.text2), view.findViewById<TextView>(R.id.btnEnhanceVivid).currentTextColor)

        // 분석 안내 문구
        assertNull(EnhanceSheetUi.hint(ctx, null))
        val backlit = EnhanceAnalysis(85.0, 0.6, 0.1, 220.0, 40.0, true, 0.8f)
        val hint = EnhanceSheetUi.hint(ctx, backlit)
        assertNotNull(hint)
        assertTrue(hint!!.contains("역광"))
        assertTrue(hint.contains("평균 밝기 85"))
        assertTrue(hint.contains("80%"))
        val dark = EnhanceAnalysis(50.0, 0.9, 0.0, 50.0, 50.0, false, 0.75f)
        assertTrue(EnhanceSheetUi.hint(ctx, dark)!!.contains("어두운"))
        val bright = EnhanceAnalysis(200.0, 0.0, 0.6, 200.0, 200.0, false, 0.55f)
        assertTrue(EnhanceSheetUi.hint(ctx, bright)!!.contains("밝은 부분"))
        val flat = EnhanceAnalysis(128.0, 0.0, 0.0, 128.0, 128.0, false, 0.35f)
        assertTrue(EnhanceSheetUi.hint(ctx, flat)!!.contains("고르게"))
        EnhanceSheetUi.showHint(view, hint)
        assertEquals(View.VISIBLE, view.findViewById<TextView>(R.id.tvEnhanceHint).visibility)
        EnhanceSheetUi.showHint(view, null)
        assertEquals(View.GONE, view.findViewById<TextView>(R.id.tvEnhanceHint).visibility)

        // 온디바이스·오프라인 정직 표기 문구가 레이아웃에 있습니다.
        assertEquals(
            ctx.getString(R.string.enhance_section_label),
            view.findViewById<TextView>(R.id.tvEnhanceLabel).text.toString()
        )
        assertTrue(view.findViewById<TextView>(R.id.tvEnhanceCaption).text.contains("온디바이스"))
    }

    @Test
    fun exportSheetEnhanceChips_persistMode_andCompareSwitchSafelyHandlesMissingOriginal() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val sessionField = MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
        val session = sessionField.get(activity) as ShotSession
        session.add(WatermarkTemplate.COMMUTE, monday, zone, siteName = "도립리 창고")
        activity.findViewById<View>(R.id.btnThumb).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val export = ShadowDialog.getLatestDialog()
        assertNotNull("촬영 결과 시트가 열려야 합니다", export)
        assertNotNull(export.findViewById<View>(R.id.exportSheetRoot))

        export.findViewById<View>(R.id.btnEnhanceCrisp).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("CRISP_DOC", prefs().getString(EnhanceMode.PREFS_KEY, null))
        // 다른 모드로 바꾸면 다시 저장됩니다.
        export.findViewById<View>(R.id.btnEnhanceVivid).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("VIVID_FOOD", prefs().getString(EnhanceMode.PREFS_KEY, null))
        // 저장된 보정 모드 문구는 4개 언어 모두 있습니다.
        assertEquals(
            "스마트 보정을 화사하게로 바꿨습니다.",
            activity.getString(R.string.enhance_changed, EnhanceMode.VIVID_FOOD.label(AppLanguage.KOREAN))
        )

        // 원본 바이트가 없는 사진에서 비교 스위치를 켜면 안내만 하고 꺼진 상태로 돌아옵니다.
        val sw = export.findViewById<SwitchCompat>(R.id.swEnhanceCompare)
        assertFalse(sw.isChecked)
        export.findViewById<View>(R.id.rowEnhanceCompare).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("원본이 없으면 비교 스위치는 켜지지 않습니다", sw.isChecked)

        // 상단바·시트 레이아웃에 보정 칩 4개·비교 스위치·안내가 들어 있습니다.
        for (id in listOf(R.id.btnEnhanceOff, R.id.btnEnhanceNatural, R.id.btnEnhanceCrisp, R.id.btnEnhanceVivid, R.id.rowEnhanceCompare, R.id.swEnhanceCompare, R.id.tvEnhanceHint)) {
            assertNotNull(export.findViewById<View>(id))
        }
        export.dismiss()
        shadowOf(Looper.getMainLooper()).idle()
    }

    // ---------------------------------------------------------------- ⑧ 384dp 상단바 4개 언어 + 미리보기 PNG

    @Test
    fun topBar_fitsAt384dp_allFourLanguages_slackReported() {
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
            val torch = root.findViewById<View>(R.id.btnTorch)
            quality.visibility = View.VISIBLE
            quality.text = ctx.getString(R.string.photo_quality_chip_compact, PhotoQuality.STANDARD.label(language))
            chip.text = language.chipLabel
            val w = px(ctx, 384)
            val h = px(ctx, 780)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, w, h)
            assertTrue("$language title overlaps quality", title.right <= quality.left)
            assertTrue("$language quality overlaps language", quality.right <= chip.left)
            assertTrue("$language language overlaps PRO", chip.right <= proSlot.left)
            assertTrue("$language PRO overlaps torch", proSlot.right <= torch.left)
            assertTrue("$language top bar clipped", torch.right <= bar.width)
            val slack = (torch.left - proSlot.right) / d
            slacks[language.name] = slack
            assertTrue("$language slack must be >= 0: $slack dp", slack >= 0f)
        }
        File(previewDir, "topbar_slack_384dp.txt").writeText(
            slacks.entries.joinToString("\n") { "${it.key}: ${"%.1f".format(Locale.ROOT, it.value)}dp 여유" }
        )
        println("v0.7.0 384dp top-bar slack(dp): $slacks")
        assertEquals(4, slacks.size)
        // v0.6.7 실측값(ko 58.7 · en 32.3 · zh 20.7 · mn 23.3)과 같은 여유가 유지됩니다.
        assertTrue("ko slack ${slacks["KOREAN"]}", slacks.getValue("KOREAN") >= 55f)
        assertTrue("en slack ${slacks["ENGLISH"]}", slacks.getValue("ENGLISH") >= 30f)
        assertTrue("zh slack ${slacks["CHINESE"]}", slacks.getValue("CHINESE") >= 18f)
        assertTrue("mn slack ${slacks["MONGOLIAN"]}", slacks.getValue("MONGOLIAN") >= 20f)
    }

    @Test
    fun previewPngs_stampEditSheet_exportEnhance_watermarkAllOn() {
        previewDir.mkdirs()
        // 1) 워터마크 편집 시트(6칸 격자 + 토글 6개), 한국어 384dp
        val ko = localized(AppLanguage.KOREAN)
        val sheet = inflate(R.layout.sheet_stamp, ko)
        val logoConfig = WatermarkConfig.DEFAULT.with(WatermarkItem.LOGO, true)
        WatermarkEditSheetUi.bind(
            sheet, AppLanguage.KOREAN, WatermarkTemplate.COMMUTE,
            logoConfig, StampSize.MEDIUM, {}, {}, {}
        )
        // 실제 시트처럼 미리보기(WYSIWYG)에 방금 고른 템플릿·토글이 그려지게 합니다.
        sheet.findViewById<WatermarkPreviewView>(R.id.stampPreviewView)
            .show(sampleData(config = logoConfig, template = WatermarkTemplate.COMMUTE), AppLanguage.KOREAN)
        val w = px(ko, 384)
        sheet.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(ko, 2400), View.MeasureSpec.AT_MOST)
        )
        sheet.layout(0, 0, w, sheet.measuredHeight)
        savePng("v070_01_stamp_edit_sheet_ko.png", render(sheet))

        // 2) 촬영 결과 시트의 AI 보정 영역(칩 4개·비교 스위치·분석 안내)
        val export = inflate(R.layout.sheet_export, ko)
        EnhanceSheetUi.bindModes(export, AppLanguage.KOREAN, EnhanceMode.NATURAL) {}
        val analysis = PhotoEnhance.analyze(
            IntArray(40 * 40) { i -> if ((i % 40) in 10 until 30 && (i / 40) in 10 until 30) 220 else 40 }, 40, 40
        )
        EnhanceSheetUi.showHint(export, EnhanceSheetUi.hint(ko, analysis))
        export.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(ko, 2600), View.MeasureSpec.AT_MOST)
        )
        export.layout(0, 0, w, export.measuredHeight)
        savePng("v070_02_export_enhance_ui_ko.png", render(export))

        // 3) 모든 항목을 켠 스탬프(로고 + 메모 + 날짜·시간 + 현장명 + 주소 + 좌표)
        val photo = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.rgb(28, 36, 48))
        val allOn = WatermarkConfig(true, true, true, true, true, true)
        val stamped = WatermarkRenderer.render(photo, sampleData(config = allOn, template = WatermarkTemplate.DAILY_MEAL), AppLanguage.KOREAN)
        savePng("v070_03_watermark_all_items_on.png", stamped)
        // 4) 보정 전/후 비교용 — 위는 밝고 아래는 어두운 장면(역광 기운)에 자연스럽게 보정
        val flat = Bitmap.createBitmap(240, 180, Bitmap.Config.ARGB_8888)
        val scene = IntArray(240 * 180) { i ->
            val x = i % 240
            val y = i / 240
            val base = 100 - (y * 60 / 180) // 위 100 → 아래 40 어두운 그라디언트
            val block = x in 60..179 && y in 70..139
            if (block) argb((base + 55).coerceAtMost(255), (base - 25).coerceAtLeast(0), (base - 65).coerceAtLeast(0))
            else argb(base, base - 4, base - 8)
        }
        flat.setPixels(scene, 0, 240, 0, 0, 240, 180)
        val enhanced = PhotoEnhancer.enhance(flat, EnhanceMode.NATURAL)
        val compare = Bitmap.createBitmap(480, 180, Bitmap.Config.ARGB_8888)
        val c = Canvas(compare)
        c.drawBitmap(flat, 0f, 0f, null)
        c.drawBitmap(enhanced, 240f, 0f, null)
        savePng("v070_04_enhance_before_after.png", compare)

        for (name in listOf(
            "v070_01_stamp_edit_sheet_ko.png", "v070_02_export_enhance_ui_ko.png",
            "v070_03_watermark_all_items_on.png", "v070_04_enhance_before_after.png"
        )) {
            val f = File(previewDir, name)
            assertTrue("preview missing: ${f.absolutePath}", f.isFile && f.length() > 500)
        }
    }

    // ---------------------------------------------------------------- ⑨ 소스 계약

    @Test
    fun sourceContract_enhanceRunsBeforeWatermark_configWired_andNoCloudOrAdSdk() {
        val javaRoot = File("src/main/java/com/brinworks/logiscam")
        val main = File(javaRoot, "MainActivity.kt").readText()
        val dateBlock = main.substringAfter("private fun handleDateCapture")
            .substringBefore("private fun handlePhotoMeasureCapture")
        // 촬영 순서: 분석 → 보정(원본) → 워터마크 → JPEG → 저장
        val iAnalyze = dateBlock.indexOf("PhotoEnhancer.analyze(scaled)")
        val iEnhance = dateBlock.indexOf("PhotoEnhancer.enhance(scaled, shotEnhance, analysis)")
        val iWatermark = dateBlock.indexOf("WatermarkRenderer.render(enhanced, data, lang)")
        val iEncode = dateBlock.indexOf("PhotoEncoder.encodeJpeg(stamped, shotQuality)")
        val iSave = dateBlock.indexOf("PhotoStore.saveDateStamp(this@MainActivity, stamped")
        assertTrue("analyze before enhance", iAnalyze in 0 until iEnhance)
        assertTrue("enhance before watermark", iEnhance < iWatermark)
        assertTrue("watermark before encode", iWatermark < iEncode)
        assertTrue("encode before save", iEncode < iSave)
        assertTrue(dateBlock.contains("config = shotConfig"))
        assertTrue(dateBlock.contains("val shotConfig = watermarkConfig"))
        assertTrue(dateBlock.contains("val shotEnhance = enhanceMode"))

        // 미리보기·녹화에도 토글이 실린다
        assertEquals(1, main.substringAfter("private fun refreshLiveWatermark").substringBefore("private fun styleTorchButton").lines().count { it.contains("config = watermarkConfig") })
        assertTrue(main.contains("config = recConfig"))
        assertTrue(main.contains("recConfig = watermarkConfig"))
        // 시트 연결
        assertTrue(main.contains("WatermarkEditSheetUi.bind("))
        assertTrue(main.contains("EnhanceSheetUi.bindModes("))
        assertTrue(main.contains("EnhanceMode.PREFS_KEY"))
        assertTrue(main.contains("WatermarkConfigStore.load(prefs)"))
        assertTrue(main.contains("WatermarkConfigStore.save(prefs, watermarkConfig)"))

        // 렌더러가 항목 토글을 직접 반영
        val renderer = File(javaRoot, "util/WatermarkRenderer.kt").readText()
        for (token in listOf("config.showLogo", "config.showMemo", "config.showDateTime", "config.showSite", "visibleAddressLine", "coordinateLine", "LOGO_TEXT")) {
            assertTrue("WatermarkRenderer must contain $token", renderer.contains(token))
        }
        // 프리뷰 뷰는 렌더러.draw를 그대로 호출(WYSIWYG)
        val preview = File(javaRoot, "ui/WatermarkPreviewView.kt").readText()
        assertTrue(preview.contains("WatermarkRenderer.draw("))

        // 온디바이스 보정: 네트워크·클라우드·외부 AI 호출 없음
        val enhanceCore = File(javaRoot, "core/PhotoEnhance.kt").readText()
        val enhancer = File(javaRoot, "util/PhotoEnhancer.kt").readText()
        for (text in listOf(enhanceCore, enhancer)) {
            for (banned in listOf("HttpURLConnection", "URL(", "http://", "https://", "okhttp", "retrofit", "firebase", "mlkit", "tensorflow", "openai", "gemini")) {
                assertFalse("외부 AI/네트워크 호출 금지: $banned", text.contains(banned, ignoreCase = true))
            }
        }
        // gradle: 광고·결제·외부 AI SDK 없음
        val gradle = File("build.gradle.kts").readText()
        for (banned in listOf("play-services-ads", "billingclient", "okhttp", "retrofit", "firebase", "mlkit", "tensorflow")) {
            assertFalse("$banned 를 추가하면 안 됩니다", gradle.contains(banned))
        }
        // 패키지명 유지
        assertTrue(gradle.contains("applicationId = \"com.brinworks.logiscam\""))
        // 레이아웃 계약
        val stampXml = File("src/main/res/layout/sheet_stamp.xml").readText()
        assertTrue(stampXml.contains("btnTplCommute") && stampXml.contains("btnTplStudy") && stampXml.contains("btnTplDaily"))
        assertTrue(stampXml.contains("rowWmLogo") && stampXml.contains("swWmCoords"))
        val exportXml = File("src/main/res/layout/sheet_export.xml").readText()
        assertTrue(exportXml.contains("btnEnhanceNatural") && exportXml.contains("swEnhanceCompare"))
        assertTrue(exportXml.contains("@string/enhance_caption"))
    }
}
