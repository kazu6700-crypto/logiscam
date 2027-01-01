package com.brinworks.logiscam

import android.Manifest
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.res.Configuration
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.provider.MediaStore
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.SwitchCompat
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.ExifGpsSanitizer
import com.brinworks.logiscam.core.FieldBoard
import com.brinworks.logiscam.core.FieldCounter
import com.brinworks.logiscam.core.FieldNaming
import com.brinworks.logiscam.core.FieldSettings
import com.brinworks.logiscam.core.FieldSettingsStore
import com.brinworks.logiscam.core.FieldSortMode
import com.brinworks.logiscam.core.FieldTtsScript
import com.brinworks.logiscam.core.ShareBatch
import com.brinworks.logiscam.core.ShareSplit
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.StampSize
import com.brinworks.logiscam.core.WatermarkConfig
import com.brinworks.logiscam.core.WatermarkConfigStore
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.ui.FieldSheetUi
import com.brinworks.logiscam.ui.WatermarkEditSheetUi
import com.brinworks.logiscam.ui.WatermarkPreviewView
import com.brinworks.logiscam.util.PhotoStore
import com.brinworks.logiscam.util.ShareHelper
import com.brinworks.logiscam.util.WatermarkRenderer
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
import java.io.FileOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * v0.8.0 계약 테스트 — Google Play 현장카메라 3종 벤치마킹 로컬 구현.
 *
 * ① 자동 파일명·넘버링 (오토코인 + 필드스냅): core/FieldNaming — `현장명_001_점검자.jpg`, 특수문자 치환·길이 제한,
 *    3자리 번호, 번호 직접 수정(FieldCounter), 현장별/전체 카운터
 * ② 현장·폴더 자동 분류 (Hesed + 3개 앱 공통): FieldSortMode(현장별·날짜별·점검자별·기본 앨범),
 *    `DCIM/LINCAM/{분류}` relativeDir, PhotoStore.saveDateStamp(fileName, relativeDir) 안전 검증
 * ③ 현장보드(표 오버레이): core/FieldBoard + WatermarkConfig.showFieldBoard + WatermarkRenderer.drawFieldBoard
 * ④ 현장 편의 3종: 볼륨키 촬영(dispatchKeyEvent)·터치 잠금 오버레이·촬영 번호 TTS(FieldTtsScript/FieldTts)
 * ⑤ 안심 공유: ExifGpsSanitizer(GPS EXIF 제거 순수 Kotlin) + ShareSplit(100장 분할) + 기본값 ON
 * ⑥ 4개 언어 356키 완전 일치·384dp UI·미리보기 PNG·소스 계약(서버/광고/결제 SDK 없음·권한 추가 없음)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V080FieldCamTest {

    private val prefsName = "logiscam"
    private val zone = ZoneId.of("Asia/Seoul")
    private val monday = ZonedDateTime.of(2027, 1, 4, 9, 5, 0, 0, zone).toInstant().toEpochMilli()
    private val previewDir = File("build/v080_preview")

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
        previewDir.mkdirs()
        FileOutputStream(File(previewDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun render(root: View): Bitmap {
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(11, 18, 32))
        root.draw(canvas)
        return bmp
    }

    private fun sampleData(
        site: String? = "도립리 창고",
        memo: String? = "입구 검수 완료",
        address: String? = "경기도 이천시 백사면 도립리",
        lat: Double? = 37.40712,
        lon: Double? = 127.53959,
        config: WatermarkConfig = WatermarkConfig.DEFAULT
    ) = WatermarkData(
        template = WatermarkTemplate.INBOUND_CHECK,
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

    private fun countNonBackground(bitmap: Bitmap, background: Int, topFraction: Float = 1f): Int {
        val h = (bitmap.height * topFraction).toInt().coerceIn(1, bitmap.height)
        val pixels = IntArray(bitmap.width * h)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, h)
        return pixels.count { it != background }
    }

    // ---------------------------------------------------------------- ① FieldNaming

    @Test
    fun sanitizePart_andFileName_makeSafeNamesAndOmitEmptyParts() {
        // 특수문자는 _ 로 치환, 공백·_ 는 하나로, 앞뒤 _ . 공백은 제거
        assertEquals("도립리_창고_A동", FieldNaming.sanitizePart("  도립리/창고 : A동*?  "))
        assertEquals("a_b", FieldNaming.sanitizePart("a\\\\b"))
        assertEquals("a_b", FieldNaming.sanitizePart("a\"b".replace("\"", "|")))
        assertEquals("", FieldNaming.sanitizePart("..."))
        assertEquals("", FieldNaming.sanitizePart("../"))
        assertEquals("", FieldNaming.sanitizePart("   "))
        assertEquals("", FieldNaming.sanitizePart(null))
        assertEquals("가나다라마", FieldNaming.sanitizePart("가나다라마바사아자차", 5))
        assertFalse(FieldNaming.sanitizePart("a\u0001b").contains('\u0001'))

        // 파일 이름: 현장명_번호_점검자.jpg
        assertEquals("도립리_창고_001_김점검.jpg", FieldNaming.fileName("도립리 창고", 1, "김점검"))
        assertEquals("001_김점검.jpg", FieldNaming.fileName(null, 1, "김점검"))
        assertEquals("도립리_창고_007.jpg", FieldNaming.fileName("도립리 창고", 7, ""))
        assertEquals("001.jpg", FieldNaming.fileName("", 1, "   "))
        assertEquals("도립리_002_박점검.jpg", FieldNaming.fileName("도립리", 2, "박점검", "jpg"))
        assertEquals("도립리_1200_박점검.jpg", FieldNaming.fileName("도립리", 1200, "박점검"))
        // 특수문자가 들어와도 저장에 안전한 한 토막이 됩니다
        val nasty = FieldNaming.fileName("A/B:C*D?\"E<F>G|H\\\\I", 3, "점\\검/자")
        assertFalse(nasty.contains('/'))
        assertFalse(nasty.contains('\\'))
        assertFalse(nasty.contains(':'))
        assertFalse(nasty.contains(".."))
        assertTrue(nasty.endsWith(".jpg"))
        // 길이 제한(96자) — 아주 긴 이름도 잘립니다
        val longName = FieldNaming.fileName("가".repeat(80), 9, "나".repeat(80))
        assertTrue("length ${longName.length}", longName.length <= FieldNaming.MAX_FILE_NAME_LENGTH)
        assertTrue(longName.endsWith(".jpg"))
        // 3자리 채움·배지
        assertEquals("001", FieldNaming.formatNumber(1))
        assertEquals("042", FieldNaming.formatNumber(42))
        assertEquals("1000", FieldNaming.formatNumber(1000))
        assertEquals("No.007", FieldNaming.badge(7))
    }

    @Test
    fun parseNumber_acceptsOnlyPositiveDigitsAndClamps() {
        assertEquals(12, FieldNaming.parseNumber("12"))
        assertEquals(1, FieldNaming.parseNumber(" 1 "))
        assertEquals(999_999, FieldNaming.parseNumber("9999999"))
        assertNull(FieldNaming.parseNumber("0"))
        assertNull(FieldNaming.parseNumber("-3"))
        assertNull(FieldNaming.parseNumber("abc"))
        assertNull(FieldNaming.parseNumber(""))
        assertNull(FieldNaming.parseNumber(null))
        assertNull(FieldNaming.parseNumber("1.5"))
    }

    @Test
    fun sortFolder_putsFieldPhotosUnderDcimLincamSeparateFromPersonalAlbum() {
        assertEquals("20270104", FieldNaming.datePart(monday, zone))
        assertEquals("20270104", FieldNaming.folderName(FieldSortMode.DATE, monday, zone, "도립리 창고", "김점검"))
        assertEquals("도립리_창고", FieldNaming.folderName(FieldSortMode.SITE, monday, zone, "도립리 / 창고", "김점검"))
        assertEquals("김_점검", FieldNaming.folderName(FieldSortMode.INSPECTOR, monday, zone, "도립리 창고", "김 점검"))
        assertNull(FieldNaming.folderName(FieldSortMode.ALBUM, monday, zone, "도립리 창고", "김점검"))

        assertEquals("DCIM/LINCAM/도립리_창고", FieldNaming.relativeDir(FieldSortMode.SITE, monday, zone, "도립리 창고", "김점검"))
        assertEquals("DCIM/LINCAM/20270104", FieldNaming.relativeDir(FieldSortMode.DATE, monday, zone, "도립리 창고", "김점검"))
        assertEquals("DCIM/LINCAM/김점검", FieldNaming.relativeDir(FieldSortMode.INSPECTOR, monday, zone, "도립리 창고", "김점검"))
        assertNull(FieldNaming.relativeDir(FieldSortMode.ALBUM, monday, zone, "도립리 창고", "김점검"))
        // 현장명·점검자가 비면 날짜 폴더로 대신합니다
        assertEquals("DCIM/LINCAM/20270104", FieldNaming.relativeDir(FieldSortMode.SITE, monday, zone, "  ", "김점검"))
        assertEquals("DCIM/LINCAM/20270104", FieldNaming.relativeDir(FieldSortMode.INSPECTOR, monday, zone, "도립리", ""))
        // 경로 탈출 문자가 들어와도 폴더 한 토막으로 정리됩니니다
        val evil = FieldNaming.relativeDir(FieldSortMode.SITE, monday, zone, "../../etc/passwd", null)
        assertNotNull(evil)
        assertTrue(evil!!.startsWith("DCIM/LINCAM/"))
        assertFalse(evil.contains(".."))
        assertEquals(3, evil.split('/').size)

        // 분류 모드 저장값
        assertEquals(FieldSortMode.SITE, FieldSortMode.fromValue(null))
        assertEquals(FieldSortMode.SITE, FieldSortMode.fromValue("unknown"))
        for (mode in FieldSortMode.entries) assertEquals(mode, FieldSortMode.fromValue(mode.prefsValue))
    }

    @Test
    fun siteFromAddress_picksShortLastTokenAndIsSafe() {
        assertEquals("도립리", FieldNaming.siteFromAddress("경기도 이천시 백사면 도립리"))
        assertEquals("테헤란로", FieldNaming.siteFromAddress("서울특별시 강남구 테헤란로 123"))
        assertEquals("창고", FieldNaming.siteFromAddress("경기도 이천시 창고 2"))
        assertEquals("A_B", FieldNaming.siteFromAddress("경기도 이천시 A/B"))
        assertNull(FieldNaming.siteFromAddress(null))
        assertNull(FieldNaming.siteFromAddress("   "))
        assertNull(FieldNaming.siteFromAddress("..."))
    }

    @Test
    fun fieldCounter_startsAtOne_advancesPerShot_respectsManualEditAndScope() {
        val p = prefs()
        val siteScope = FieldNaming.counterScope(true, "도립리 창고")
        val otherScope = FieldNaming.counterScope(true, "이천 A동")
        val allScope = FieldNaming.counterScope(false, "도립리 창고")
        assertEquals("site_도립리_창고", siteScope)
        assertEquals("site_none", FieldNaming.counterScope(true, ""))
        assertEquals("all", allScope)
        assertEquals("all", FieldNaming.counterScope(false, "아무거나"))

        // 처음에는 1부터
        assertEquals(1, FieldCounter.peekNext(p, siteScope))
        // 저장하면 다음 번호로
        assertEquals(2, FieldCounter.advanceAfterShot(p, siteScope, 1))
        assertEquals(2, FieldCounter.peekNext(p, siteScope))
        assertEquals(3, FieldCounter.advanceAfterShot(p, siteScope, 2))
        // 다른 현장은 따로 셉니다
        assertEquals(1, FieldCounter.peekNext(p, otherScope))
        // 전체 하나로 세는 모드는 따로
        assertEquals(1, FieldCounter.peekNext(p, allScope))

        // 사용자가 번호를 직접 고치면 그 번호부터 이어서 증가
        FieldCounter.setNext(p, siteScope, 12)
        assertEquals(12, FieldCounter.peekNext(p, siteScope))
        // 촬영 중에 사용자가 20으로 바꿨다면(사용한 번호 12와 저장값 20이 다름) 덮어쓰지 않습니다
        FieldCounter.setNext(p, siteScope, 20)
        assertEquals(20, FieldCounter.advanceAfterShot(p, siteScope, 12))
        assertEquals(20, FieldCounter.peekNext(p, siteScope))
        // 그 다음 촬영(20 사용)은 21로
        assertEquals(21, FieldCounter.advanceAfterShot(p, siteScope, 20))
        // 최대 번호를 넘지 않습니다
        FieldCounter.setNext(p, siteScope, 999_999)
        assertEquals(999_999, FieldCounter.advanceAfterShot(p, siteScope, 999_999))
        // 범위 밖 설정은 1~999999로 보정
        FieldCounter.setNext(p, siteScope, -5)
        assertEquals(1, FieldCounter.peekNext(p, siteScope))
        FieldCounter.setNext(p, siteScope, 5_000_000)
        assertEquals(999_999, FieldCounter.peekNext(p, siteScope))
    }

    @Test
    fun fieldSettings_defaults_matchBrief_andRoundTripInPrefs() {
        val d = FieldSettings.DEFAULT
        assertEquals(FieldSortMode.SITE, d.sortMode)
        assertTrue("현장마다 번호 새로 시작 기본 켬", d.numberPerSite)
        assertTrue("볼륨키 촬영 기본 켬", d.volKeyShutter)
        assertFalse("TTS 기본 꺼짐", d.ttsOnSave)
        assertTrue("공유 시 GPS 제거 기본 켬", d.stripGpsOnShare)
        assertEquals("", d.inspector)

        assertEquals(d, FieldSettingsStore.load(prefs()))
        val custom = FieldSettings(
            inspector = "김점검",
            sortMode = FieldSortMode.DATE,
            numberPerSite = false,
            volKeyShutter = false,
            ttsOnSave = true,
            stripGpsOnShare = false
        )
        FieldSettingsStore.save(prefs(), custom)
        assertEquals(custom, FieldSettingsStore.load(prefs()))
        assertEquals("김점검", prefs().getString(FieldSettingsStore.KEY_INSPECTOR, null))
        assertEquals("date", prefs().getString(FieldSettingsStore.KEY_SORT_MODE, null))
        assertFalse(prefs().getBoolean(FieldSettingsStore.KEY_NUMBER_PER_SITE, true))
        assertFalse(prefs().getBoolean(FieldSettingsStore.KEY_VOL_SHUTTER, true))
        assertTrue(prefs().getBoolean(FieldSettingsStore.KEY_TTS_ON_SAVE, false))
        assertFalse(prefs().getBoolean(FieldSettingsStore.KEY_STRIP_GPS, true))
    }

    // ---------------------------------------------------------------- ③ 현장보드

    @Test
    fun fieldBoard_rowsAutoFillFromWatermarkData_inFourLanguages() {
        val data = sampleData()
        val ko = FieldBoard.rows(data, AppLanguage.KOREAN)
        assertEquals(listOf("현장명", "위치", "내용", "일자"), ko.map { it.label })
        assertEquals(
            listOf("도립리 창고", "경기도 이천시 백사면 도립리", "입구 검수 완료", "2027.01.04 (월)"),
            ko.map { it.value }
        )
        assertEquals(listOf("Site", "Location", "Details", "Date"), FieldBoard.rows(data, AppLanguage.ENGLISH).map { it.label })
        assertEquals(listOf("现场名称", "位置", "内容", "日期"), FieldBoard.rows(data, AppLanguage.CHINESE).map { it.label })
        assertEquals(listOf("Талбайн нэр", "Байршил", "Агуулга", "Огноо"), FieldBoard.rows(data, AppLanguage.MONGOLIAN).map { it.label })
        assertEquals("2027.01.04 (Mon)", FieldBoard.rows(data, AppLanguage.ENGLISH)[3].value)

        // 빈 값은 '-' 로 채우고, 내용이 비면 기록 종류(템플릿) 이름을 씁니다
        val empty = data.copy(siteName = null, memo = " ", address = null, latitude = null, longitude = null)
        val emptyRows = FieldBoard.rows(empty, AppLanguage.KOREAN)
        assertEquals("-", emptyRows[0].value)
        assertEquals("-", emptyRows[1].value)
        assertEquals("입고검수", emptyRows[2].value)
        // 주소가 없으면 위경도 폴백을 위치로 씁니다
        val coordsOnly = data.copy(address = null)
        assertEquals("위도 37.40712, 경도 127.53959", FieldBoard.rows(coordsOnly, AppLanguage.KOREAN)[1].value)
    }

    @Test
    fun fieldBoardConfig_isOffByDefault_andStoredSeparatelyFromSixItems() {
        val d = WatermarkConfig.DEFAULT
        assertFalse("현장보드 기본 꺼짐(v0.7.0 동작 유지)", d.showFieldBoard)
        assertEquals("011110", d.keyCode())
        assertEquals(6, com.brinworks.logiscam.core.WatermarkItem.entries.size)
        assertTrue(d.withFieldBoard(true).showFieldBoard)
        assertFalse(d.withFieldBoard(true).isBlank)
        val onlyBoard = WatermarkConfig(false, false, false, false, false, false, showFieldBoard = true)
        assertFalse(onlyBoard.isBlank)
        assertFalse(onlyBoard.hasAnyText)

        // prefs 저장/로드
        assertFalse(WatermarkConfigStore.load(prefs()).showFieldBoard)
        WatermarkConfigStore.save(prefs(), d.withFieldBoard(true))
        assertTrue(prefs().getBoolean(WatermarkConfigStore.BOARD_PREFS_KEY, false))
        assertTrue(WatermarkConfigStore.load(prefs()).showFieldBoard)

        // 동영상 스탬프 캐시 키에도 현장보드 ON/OFF가 들어갑니다
        val on = sampleData(config = d.withFieldBoard(true))
        val off = sampleData(config = d)
        assertTrue(
            com.brinworks.logiscam.core.WatermarkComposer.stampKey(on, AppLanguage.KOREAN) !=
                com.brinworks.logiscam.core.WatermarkComposer.stampKey(off, AppLanguage.KOREAN)
        )
    }

    @Test
    fun renderer_drawsFieldBoardAtTopOnlyWhenOn_andPreviewMatches() {
        val background = Color.rgb(12, 20, 32)
        val source = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        source.eraseColor(background)
        val data = sampleData()

        val offOut = WatermarkRenderer.render(source, data, AppLanguage.KOREAN)
        assertEquals("현장보드가 꺼져 있으면 위쪽은 비어 있습니다", 0, countNonBackground(offOut, background, topFraction = 0.25f))
        assertTrue("기본 스탬프는 아래쪽에 그려집니다", countNonBackground(offOut, background) > 500)

        val onOut = WatermarkRenderer.render(source, data.copy(config = data.config.withFieldBoard(true)), AppLanguage.KOREAN)
        val topPixels = countNonBackground(onOut, background, topFraction = 0.25f)
        assertTrue("현장보드가 위쪽에 표로 그려져야 합니다: $topPixels", topPixels > 800)
        assertTrue("기존 스탬프도 함께 남습니다", countNonBackground(onOut, background) > topPixels)

        // 표만 켜고 기존 항목을 모두 끄면 표만 그립니다
        val onlyBoard = WatermarkConfig(false, false, false, false, false, false, showFieldBoard = true)
        val boardOnly = WatermarkRenderer.render(source, data.copy(config = onlyBoard), AppLanguage.KOREAN)
        assertTrue(countNonBackground(boardOnly, background) > 800)

        // 모두 끄면 아무것도 그리지 않습니다
        val blank = WatermarkConfig(false, false, false, false, false, false, showFieldBoard = false)
        val blankOut = WatermarkRenderer.render(source, data.copy(config = blank), AppLanguage.KOREAN)
        assertEquals(0, countNonBackground(blankOut, background))

        // 4개 언어 모두 그립니다
        for (lang in AppLanguage.entries) {
            val out = WatermarkRenderer.render(source, data.copy(config = data.config.withFieldBoard(true)), lang)
            assertTrue("$lang board", countNonBackground(out, background, topFraction = 0.25f) > 500)
        }
        // 1×1 극단 입력에서도 안전
        val tiny = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { eraseColor(background) }
        assertNotNull(WatermarkRenderer.render(tiny, data.copy(config = data.config.withFieldBoard(true)), AppLanguage.MONGOLIAN))

        // 미리보기(WYSIWYG)도 같은 렌더러를 써서 현장보드가 보입니다
        val ctx = themed()
        val view = WatermarkPreviewView(ctx)
        val w = px(ctx, 300)
        val h = px(ctx, 225)
        fun drawPreview(cfg: WatermarkConfig): Bitmap {
            view.show(data.copy(config = cfg), AppLanguage.KOREAN)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, w, h)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            return bmp
        }
        val previewOff = countNonBackground(drawPreview(WatermarkConfig.DEFAULT), 0, topFraction = 0.25f)
        val previewOn = countNonBackground(drawPreview(WatermarkConfig.DEFAULT.withFieldBoard(true)), 0, topFraction = 0.25f)
        assertEquals(0, previewOff)
        assertTrue(previewOn > 100)
    }

    @Test
    fun stampSheet_boardToggle_isBoundAndRendersWithoutLoop() {
        val ctx = themed()
        val view = inflate(R.layout.sheet_stamp, ctx)
        val configs = ArrayList<WatermarkConfig>()
        WatermarkEditSheetUi.bind(
            view, AppLanguage.KOREAN, WatermarkTemplate.INBOUND_CHECK, WatermarkConfig.DEFAULT,
            StampSize.MEDIUM, {}, { configs += it }, {}
        )
        val swBoard = view.findViewById<SwitchCompat>(R.id.swWmBoard)
        assertFalse("기본 꺼짐", swBoard.isChecked)
        assertEquals("현장보드(표)", view.findViewById<TextView>(R.id.tvWmBoardLabel).text.toString())
        view.findViewById<View>(R.id.rowWmBoard).performClick()
        assertEquals(1, configs.size)
        assertTrue(configs.last().showFieldBoard)
        // 나머지 6개 항목은 그대로
        assertTrue(configs.last().showMemo)
        assertFalse(configs.last().showCoordinates)
        // render로 켜진 상태 반영(콜백 없음)
        WatermarkEditSheetUi.render(view, WatermarkTemplate.INBOUND_CHECK, WatermarkConfig.DEFAULT.withFieldBoard(true), StampSize.MEDIUM)
        assertTrue(swBoard.isChecked)
        assertEquals(1, configs.size)
        // render 뒤에도 클릭 콜백은 살아 있습니다
        view.findViewById<View>(R.id.rowWmBoard).performClick()
        assertEquals(2, configs.size)
        assertFalse(configs.last().showFieldBoard)
    }

    // ---------------------------------------------------------------- ② PhotoStore 저장 이름·분류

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

    @Test
    fun photoStore_saveDateStamp_usesFieldFileNameAndDcimLincamFolder_andIgnoresUnsafeValues() {
        val provider = Robolectric.buildContentProvider(FakeMediaProvider::class.java)
            .create(MediaStore.AUTHORITY)
            .get()
        val context = appContext()
        val imageBase = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        for (id in 1L..8L) {
            val uri = ContentUris.withAppendedId(imageBase, id)
            shadowOf(context.contentResolver).registerOutputStreamSupplier(uri) { ByteArrayOutputStream() }
        }
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

        runBlocking {
            PhotoStore.saveDateStamp(
                context, bitmap, 90, null,
                fileName = "도립리_창고_001_김점검.jpg",
                relativeDir = "DCIM/LINCAM/도립리_창고"
            )
        }
        runBlocking {
            PhotoStore.saveDateStamp(
                context, bitmap, 90, null,
                fileName = "../evil.jpg",
                relativeDir = "DCIM/../evil"
            )
        }
        runBlocking {
            PhotoStore.saveDateStamp(
                context, bitmap, 90, "20261231_도립리_창고",
                fileName = "a/b.jpg",
                relativeDir = null
            )
        }
        runBlocking {
            PhotoStore.saveDateStamp(
                context, bitmap, 90, null,
                fileName = "plain_name",
                relativeDir = "Pictures/LogiScam/sub"
            )
        }

        assertEquals(4, provider.inserted.size)
        assertEquals("자동 파일 이름", "도립리_창고_001_김점검.jpg", provider.inserted[0].getAsString(MediaStore.Images.Media.DISPLAY_NAME))
        assertEquals("현장 분류 폴더", "DCIM/LINCAM/도립리_창고", provider.inserted[0].getAsString(MediaStore.Images.Media.RELATIVE_PATH))
        assertEquals("image/jpeg", provider.inserted[0].getAsString(MediaStore.Images.Media.MIME_TYPE))

        // 안전하지 않은 파일 이름·경로는 무시하고 기존 저장 방식(LOGISCAM uuid_stamp.jpg · Pictures/LogiScam)으로 돌아갑니다
        val fallbackName = provider.inserted[1].getAsString(MediaStore.Images.Media.DISPLAY_NAME)!!
        assertTrue(fallbackName, Regex("""LOGISCAM_[0-9a-fA-F-]+_stamp\.jpg""").matches(fallbackName))
        assertEquals("Pictures/LogiScam", provider.inserted[1].getAsString(MediaStore.Images.Media.RELATIVE_PATH))

        // 파일 이름만 잘못되면 이름은 기존 형식, PRO 하위 폴더는 그대로
        val nameOnlyFallback = provider.inserted[2].getAsString(MediaStore.Images.Media.DISPLAY_NAME)!!
        assertTrue(nameOnlyFallback, Regex("""LOGISCAM_[0-9a-fA-F-]+_stamp\.jpg""").matches(nameOnlyFallback))
        assertEquals("Pictures/LogiScam/20261231_도립리_창고", provider.inserted[2].getAsString(MediaStore.Images.Media.RELATIVE_PATH))

        // 확장자가 없으면 .jpg를 붙이고, Pictures 아래 허용 경로는 그대로
        assertEquals("plain_name.jpg", provider.inserted[3].getAsString(MediaStore.Images.Media.DISPLAY_NAME))
        assertEquals("Pictures/LogiScam/sub", provider.inserted[3].getAsString(MediaStore.Images.Media.RELATIVE_PATH))

        // 검증기 직접 점검
        assertNull(PhotoStore.safeFileName(".."))
        assertNull(PhotoStore.safeFileName("a\\b.jpg"))
        assertNull(PhotoStore.safeRelativeDir("DCIM"))
        assertNull(PhotoStore.safeRelativeDir("DCIM/../evil"))
        assertNull(PhotoStore.safeRelativeDir("Download/evil"))
        assertNull(PhotoStore.safeRelativeDir("DCIM/a:b"))
        assertEquals("DCIM/LINCAM/도립리_창고", PhotoStore.safeRelativeDir("/DCIM/LINCAM/도립리_창고/"))
    }

    // ---------------------------------------------------------------- ④ 볼륨키·터치 잠금·TTS

    @Test
    fun fieldTtsScript_phrasesInFourLanguages_andDigitsFallback() {
        assertEquals("촬영 번호 12", FieldTtsScript.utterance(12, AppLanguage.KOREAN))
        assertEquals("Photo number 12", FieldTtsScript.utterance(12, AppLanguage.ENGLISH))
        assertEquals("拍摄编号 12", FieldTtsScript.utterance(12, AppLanguage.CHINESE))
        assertEquals("Зураг 12", FieldTtsScript.utterance(12, AppLanguage.MONGOLIAN))
        assertEquals("12", FieldTtsScript.digits(12))
        assertEquals("1", FieldTtsScript.digits(1))
        assertEquals("12", FieldTtsScript.fallbackUtterance(12, AppLanguage.MONGOLIAN))
        assertEquals(Locale.KOREAN, FieldTtsScript.localeFor(AppLanguage.KOREAN))
        assertEquals(Locale.SIMPLIFIED_CHINESE, FieldTtsScript.localeFor(AppLanguage.CHINESE))
        assertEquals("mn-MN", FieldTtsScript.localeFor(AppLanguage.MONGOLIAN).toLanguageTag())
    }

    @Test
    fun mainActivity_fieldPill_showsSiteAndNumber_andTapEditsNumber() {
        prefs().edit()
            .putBoolean("coach_date_v1", true)
            .putString("wm_site", "도립리 창고")
            .putInt(FieldCounter.prefsKey(FieldNaming.counterScope(true, "도립리 창고")), 7)
            .commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        val pill = activity.findViewById<TextView>(R.id.tvFieldPill)
        assertEquals(View.VISIBLE, pill.visibility)
        assertEquals("도립리 창고 · No.007", pill.text.toString())
        assertTrue(pill.contentDescription.contains("도립리 창고 · No.007"))

        // 누르면 번호 수정 대화상자가 열리고, 고친 번호가 다음 촬영 번호가 됩니다
        pill.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("번호 수정 대화상자가 열려야 합니다", dialog)
        val et = dialog.findViewById<EditText>(R.id.etFieldNumber)
        assertNotNull(et)
        assertEquals("7", et.text.toString())
        et.setText("12")
        dialog.findViewById<Button>(android.R.id.button1).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val scope = FieldNaming.counterScope(true, "도립리 창고")
        assertEquals(12, prefs().getInt(FieldCounter.prefsKey(scope), -1))
        assertEquals("도립리 창고 · No.012", pill.text.toString())

        // 숫자가 아닌 값은 바꾸지 않고 안내만 합니다
        pill.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog2 = ShadowDialog.getLatestDialog()
        dialog2.findViewById<EditText>(R.id.etFieldNumber).setText("abc")
        dialog2.findViewById<Button>(android.R.id.button1).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(12, prefs().getInt(FieldCounter.prefsKey(scope), -1))
    }

    @Test
    fun mainActivity_touchLock_coversScreenBlocksVolumeShutter_andLongPressUnlocks() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        val overlay = activity.findViewById<View>(R.id.touchLockOverlay)
        assertEquals(View.GONE, overlay.visibility)
        assertNotNull(activity.findViewById<View>(R.id.btnQuickLock))

        // 날짜 모드에서 볼륨키 촬영이 켜져 있으면 볼륨키를 소비합니다(볼륨 조절 대신 촬영)
        val volDown = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)
        val volUp = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)
        assertTrue("볼륨 위 키를 촬영 키로 소비", activity.dispatchKeyEvent(volDown))
        assertTrue("볼륨 아래 키를 촬영 키로 소비", activity.dispatchKeyEvent(volUp))

        // 잠금: 화면을 덮고, 잠금 중에는 볼륨키를 소비하지 않습니다(촬영 방지)
        activity.findViewById<View>(R.id.btnQuickLock).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(View.VISIBLE, overlay.visibility)
        assertFalse("잠금 중 볼륨키는 촬영하지 않습니다", activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))

        // 길게 눌러야 풀립니다
        assertTrue(overlay.performLongClick())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(View.GONE, overlay.visibility)
        assertTrue(activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))

        // 설정을 끄면 볼륨키를 소비하지 않습니다(일반 볼륨 조절)
        val settingsField = MainActivity::class.java.getDeclaredField("fieldSettings").apply { isAccessible = true }
        settingsField.set(activity, FieldSettings.DEFAULT.copy(volKeyShutter = false))
        assertFalse(activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))

        // 동영상 모드에서는 볼륨키 촬영을 쓰지 않습니다
        settingsField.set(activity, FieldSettings.DEFAULT.copy(volKeyShutter = true))
        activity.findViewById<View>(R.id.btnModeVideo).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("동영상 모드에서는 일반 동작", activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))
    }

    @Test
    fun mainActivity_moreSheet_opensFieldSettings_andPersistsChoices() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        activity.findViewById<View>(R.id.btnMore).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val more = ShadowDialog.getLatestDialog()
        assertNotNull(more)
        val rowField = more.findViewById<View>(R.id.rowMoreField)
        assertNotNull("더보기에 현장 촬영 설정 행이 있어야 합니다", rowField)
        rowField.performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val sheet = ShadowDialog.getLatestDialog()
        assertNotNull("현장 설정 시트가 열려야 합니다", sheet)
        assertNotNull(sheet.findViewById<View>(R.id.fieldSheetScroll))
        assertEquals("No.001", sheet.findViewById<TextView>(R.id.tvFieldNumber).text.toString())
        assertEquals("DCIM/LINCAM/현장명", sheet.findViewById<TextView>(R.id.tvFieldSortPath).text.toString())
        assertTrue(sheet.findViewById<SwitchCompat>(R.id.swVolShutter).isChecked)
        assertFalse(sheet.findViewById<SwitchCompat>(R.id.swTtsNumber).isChecked)
        assertTrue(sheet.findViewById<SwitchCompat>(R.id.swStripGps).isChecked)

        // 분류 칩: 날짜별
        sheet.findViewById<View>(R.id.btnSortDate).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("date", prefs().getString(FieldSettingsStore.KEY_SORT_MODE, null))
        assertEquals("DCIM/LINCAM/날짜(YYYYMMDD)", sheet.findViewById<TextView>(R.id.tvFieldSortPath).text.toString())

        // 스위치: GPS 제거 끄기 · 볼륨키 끄기 · TTS 켜기
        sheet.findViewById<View>(R.id.rowStripGps).performClick()
        sheet.findViewById<View>(R.id.rowVolShutter).performClick()
        sheet.findViewById<View>(R.id.rowTtsNumber).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(prefs().getBoolean(FieldSettingsStore.KEY_STRIP_GPS, true))
        assertFalse(prefs().getBoolean(FieldSettingsStore.KEY_VOL_SHUTTER, true))
        assertTrue(prefs().getBoolean(FieldSettingsStore.KEY_TTS_ON_SAVE, false))

        // 현장명 입력 → 저장·현장 필 갱신
        val etSite = sheet.findViewById<EditText>(R.id.etFieldSite)
        etSite.setText("이천 창고")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("이천 창고", prefs().getString("wm_site", null))
        assertEquals("이천 창고 · No.001", activity.findViewById<TextView>(R.id.tvFieldPill).text.toString())

        // 점검자 입력 → 저장. 그 뒤 스위치를 눌러도 점검자가 덮어써지지 않습니다
        val etInspector = sheet.findViewById<EditText>(R.id.etFieldInspector)
        etInspector.setText("김점검")
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("김점검", prefs().getString(FieldSettingsStore.KEY_INSPECTOR, null))
        sheet.findViewById<View>(R.id.rowNumberPerSite).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(prefs().getBoolean(FieldSettingsStore.KEY_NUMBER_PER_SITE, true))
        assertEquals("김점검", FieldSettingsStore.load(prefs()).inspector)

        // 번호 행 → 번호 수정 대화상자
        sheet.findViewById<View>(R.id.rowFieldNumber).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val numberDialog = ShadowDialog.getLatestDialog()
        assertNotNull(numberDialog.findViewById<EditText>(R.id.etFieldNumber))
    }

    @Test
    fun fieldSheetUi_bindsChipsSwitchesAndCallbacks() {
        val ctx = themed()
        val view = inflate(R.layout.sheet_field, ctx)
        var settings = FieldSettings.DEFAULT
        val changes = ArrayList<FieldSettings>()
        var edits = 0
        var fills = 0
        var closes = 0
        FieldSheetUi.bind(
            view = view,
            language = AppLanguage.KOREAN,
            settingsProvider = { settings },
            nextNumber = 5,
            onSettings = { settings = it; changes += it },
            onEditNumber = { edits++ },
            onFillAddress = { fills++ },
            onClose = { closes++ }
        )
        assertEquals("No.005", view.findViewById<TextView>(R.id.tvFieldNumber).text.toString())
        assertEquals("DCIM/LINCAM/현장명", view.findViewById<TextView>(R.id.tvFieldSortPath).text.toString())
        assertEquals("현장별", view.findViewById<TextView>(R.id.btnSortSite).text.toString())
        assertEquals("날짜별", view.findViewById<TextView>(R.id.btnSortDate).text.toString())
        assertEquals("점검자별", view.findViewById<TextView>(R.id.btnSortInspector).text.toString())
        assertEquals("기본 앨범", view.findViewById<TextView>(R.id.btnSortAlbum).text.toString())
        assertEquals(ctx.getColor(R.color.white), view.findViewById<TextView>(R.id.btnSortSite).currentTextColor)
        assertTrue(view.findViewById<SwitchCompat>(R.id.swNumberPerSite).isChecked)
        assertTrue(view.findViewById<SwitchCompat>(R.id.swVolShutter).isChecked)
        assertFalse(view.findViewById<SwitchCompat>(R.id.swTtsNumber).isChecked)
        assertTrue(view.findViewById<SwitchCompat>(R.id.swStripGps).isChecked)

        view.findViewById<View>(R.id.btnSortInspector).performClick()
        assertEquals(FieldSortMode.INSPECTOR, changes.last().sortMode)
        FieldSheetUi.render(view, settings, 5, AppLanguage.KOREAN)
        assertEquals("DCIM/LINCAM/점검자", view.findViewById<TextView>(R.id.tvFieldSortPath).text.toString())
        assertEquals(ctx.getColor(R.color.white), view.findViewById<TextView>(R.id.btnSortInspector).currentTextColor)
        assertEquals(ctx.getColor(R.color.text2), view.findViewById<TextView>(R.id.btnSortSite).currentTextColor)
        // 같은 칩을 다시 누르면 콜백 없음
        view.findViewById<View>(R.id.btnSortInspector).performClick()
        assertEquals(1, changes.size)

        view.findViewById<View>(R.id.rowTtsNumber).performClick()
        assertTrue(changes.last().ttsOnSave)
        view.findViewById<View>(R.id.rowVolShutter).performClick()
        assertFalse(changes.last().volKeyShutter)
        view.findViewById<View>(R.id.rowStripGps).performClick()
        assertFalse(changes.last().stripGpsOnShare)
        // 스위치를 직접 바꿔도 콜백 한 번
        val sw = view.findViewById<SwitchCompat>(R.id.swNumberPerSite)
        val before = changes.size
        sw.isChecked = false
        assertEquals(before + 1, changes.size)
        assertFalse(changes.last().numberPerSite)

        // 기본 앨범은 기존 경로를 보여 줍니다
        FieldSheetUi.render(view, settings.copy(sortMode = FieldSortMode.ALBUM), 12, AppLanguage.KOREAN)
        assertEquals("No.012", view.findViewById<TextView>(R.id.tvFieldNumber).text.toString())
        assertEquals("Pictures/LogiScam", view.findViewById<TextView>(R.id.tvFieldSortPath).text.toString())

        view.findViewById<View>(R.id.rowFieldNumber).performClick()
        view.findViewById<View>(R.id.btnFieldFillAddress).performClick()
        view.findViewById<View>(R.id.btnFieldClose).performClick()
        assertEquals(1, edits)
        assertEquals(1, fills)
        assertEquals(1, closes)
    }

    @Test
    fun fieldSheetLayout_fitsAt384dpInFourLanguages() {
        val requiredIds = listOf(
            "fieldSheetScroll", "btnFieldClose", "etFieldSite", "btnFieldFillAddress", "etFieldInspector",
            "btnSortSite", "btnSortDate", "btnSortInspector", "btnSortAlbum", "tvFieldSortPath",
            "rowFieldNumber", "tvFieldNumber", "rowNumberPerSite", "swNumberPerSite",
            "rowVolShutter", "swVolShutter", "rowTtsNumber", "swTtsNumber", "rowStripGps", "swStripGps"
        )
        val layoutXml = File("src/main/res/layout/sheet_field.xml").readText()
        for (id in requiredIds) assertTrue("@+id/$id missing in sheet_field.xml", layoutXml.contains("@+id/$id"))

        for (language in AppLanguage.entries) {
            val ctx = localized(language)
            val view = inflate(R.layout.sheet_field, ctx)
            FieldSheetUi.bind(view, language, { FieldSettings.DEFAULT }, 1, {}, {}, {}, {})
            val w = px(ctx, 384)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(px(ctx, 3200), View.MeasureSpec.AT_MOST)
            )
            view.layout(0, 0, w, view.measuredHeight)
            for (id in listOf(R.id.btnSortSite, R.id.btnSortDate, R.id.btnSortInspector, R.id.btnSortAlbum)) {
                val chip = view.findViewById<TextView>(id)
                val textWidth = chip.paint.measureText(chip.text.toString())
                val available = chip.width - chip.paddingLeft - chip.paddingRight
                assertTrue(
                    "$language ${ctx.resources.getResourceEntryName(id)} '${chip.text}' (${textWidth}px) must fit in ${available}px",
                    chip.width > 0 && textWidth <= available + 1f
                )
            }
            // 편의 스위치 행 4개가 모두 보입니다
            for (id in listOf(R.id.rowNumberPerSite, R.id.rowVolShutter, R.id.rowTtsNumber, R.id.rowStripGps)) {
                assertTrue("$language row width", view.findViewById<View>(id).width > 0)
            }
        }
    }

    @Test
    fun topBar_staysUnchanged_addsNoButtonsAt384dp_andFieldPillIsCompact() {
        for (language in AppLanguage.entries) {
            val ctx = localized(language)
            val root = inflate(R.layout.activity_main, ctx)
            val bar = root.findViewById<LinearLayout>(R.id.topBar)
            // 상단바 자식 수는 v0.7.0과 같습니다(제목·화질·언어·PRO·Space·손전등·전환·더보기 = 8)
            assertEquals("$language top bar child count", 8, bar.childCount)
            val pill = root.findViewById<TextView>(R.id.tvFieldPill)
            assertNotNull(pill)
            assertTrue("필 알약은 좁게: ${pill.maxWidth}", pill.maxWidth <= px(ctx, 168))
            val w = px(ctx, 384)
            val h = px(ctx, 780)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, w, h)
            assertTrue("$language pill inside width", pill.right <= w)
            // 상단바 아이콘 3개가 화면 안에 들어옵니다
            assertTrue(root.findViewById<View>(R.id.btnMore).right <= bar.width)
        }
    }

    // ---------------------------------------------------------------- ⑤ 안심 공유

    private fun putU16(buf: ByteArray, off: Int, v: Int, little: Boolean) {
        if (little) {
            buf[off] = (v and 0xFF).toByte()
            buf[off + 1] = ((v shr 8) and 0xFF).toByte()
        } else {
            buf[off] = ((v shr 8) and 0xFF).toByte()
            buf[off + 1] = (v and 0xFF).toByte()
        }
    }

    private fun putU32(buf: ByteArray, off: Int, v: Int, little: Boolean) {
        if (little) {
            buf[off] = (v and 0xFF).toByte()
            buf[off + 1] = ((v shr 8) and 0xFF).toByte()
            buf[off + 2] = ((v shr 16) and 0xFF).toByte()
            buf[off + 3] = ((v shr 24) and 0xFF).toByte()
        } else {
            buf[off] = ((v shr 24) and 0xFF).toByte()
            buf[off + 1] = ((v shr 16) and 0xFF).toByte()
            buf[off + 2] = ((v shr 8) and 0xFF).toByte()
            buf[off + 3] = (v and 0xFF).toByte()
        }
    }

    private fun readU16(buf: ByteArray, off: Int, little: Boolean): Int =
        if (little) (buf[off].toInt() and 0xFF) or ((buf[off + 1].toInt() and 0xFF) shl 8)
        else ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

    private fun buildJpeg(segments: List<Pair<Int, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0xFF); out.write(0xD8)
        for ((marker, payload) in segments) {
            out.write(0xFF); out.write(marker)
            val len = payload.size + 2
            out.write((len shr 8) and 0xFF); out.write(len and 0xFF)
            out.write(payload)
        }
        // SOS + 가짜 스캔 데이터 + EOI
        out.write(0xFF); out.write(0xDA); out.write(0); out.write(8); out.write(byteArrayOf(1, 2, 3, 4, 5, 6))
        out.write(0xFF); out.write(0xD9)
        return out.toByteArray()
    }

    /** GPS IFD(위도 37°24'10" N, 경도 127°32'22" E)가 들어 있는 Exif APP1 페이로드를 만듭니다. */
    private fun buildExifWithGps(little: Boolean): ByteArray {
        val tiff = ByteArray(128)
        val ii = if (little) 0x49 else 0x4D
        tiff[0] = ii.toByte(); tiff[1] = ii.toByte()
        putU16(tiff, 2, 42, little)
        putU32(tiff, 4, 8, little)
        // IFD0 at 8: Orientation(0x0112) + GPS IFD pointer(0x8825)
        putU16(tiff, 8, 2, little)
        putU16(tiff, 10, 0x0112, little); putU16(tiff, 12, 3, little); putU32(tiff, 14, 1, little); putU16(tiff, 18, 1, little)
        putU16(tiff, 22, 0x8825, little); putU16(tiff, 24, 4, little); putU32(tiff, 26, 1, little); putU32(tiff, 30, 38, little)
        putU32(tiff, 34, 0, little)
        // GPS IFD at 38: GPSLatitudeRef(ASCII "N"), GPSLatitude RATIONAL 3, GPSLongitude RATIONAL 3
        putU16(tiff, 38, 3, little)
        putU16(tiff, 40, 0x0001, little); putU16(tiff, 42, 2, little); putU32(tiff, 44, 2, little)
        tiff[48] = 'N'.code.toByte(); tiff[49] = 0
        putU16(tiff, 52, 0x0002, little); putU16(tiff, 54, 5, little); putU32(tiff, 56, 3, little); putU32(tiff, 60, 80, little)
        putU16(tiff, 64, 0x0004, little); putU16(tiff, 66, 5, little); putU32(tiff, 68, 3, little); putU32(tiff, 72, 104, little)
        putU32(tiff, 76, 0, little)
        // Data: 37/1, 24/1, 10/1 · 127/1, 32/1, 22/1
        putU32(tiff, 80, 37, little); putU32(tiff, 84, 1, little)
        putU32(tiff, 88, 24, little); putU32(tiff, 92, 1, little)
        putU32(tiff, 96, 10, little); putU32(tiff, 100, 1, little)
        putU32(tiff, 104, 127, little); putU32(tiff, 108, 1, little)
        putU32(tiff, 112, 32, little); putU32(tiff, 116, 1, little)
        putU32(tiff, 120, 22, little); putU32(tiff, 124, 1, little)
        return byteArrayOf(0x45, 0x78, 0x69, 0x66, 0x00, 0x00) + tiff
    }

    @Test
    fun exifGpsSanitizer_stripsGpsTagsAndData_inLittleAndBigEndian_andKeepsOtherSegments() {
        for (little in listOf(true, false)) {
            val exif = buildExifWithGps(little)
            val jpeg = buildJpeg(listOf(0xE1 to exif))
            assertTrue("GPS EXIF 감지 (little=$little)", ExifGpsSanitizer.hasGps(jpeg))
            val originalCopy = jpeg.copyOf()

            val clean = ExifGpsSanitizer.stripGps(jpeg)
            assertFalse("GPS 제거 후 (little=$little)", ExifGpsSanitizer.hasGps(clean))
            // 원본 배열은 그대로입니다
            assertTrue(originalCopy.contentEquals(jpeg))
            // 다른 오프셋을 깨지 않도록 TIFF 길이는 그대로 두고, IFD0 엔트리 하나(GPS 포인터)를 빼고 GPS IFD 내용(38..128)은 모두 0으로 지웁니다
            assertEquals(jpeg.size, clean.size)
            assertTrue(clean[0] == 0xFF.toByte() && clean[1] == 0xD8.toByte())
            assertEquals("Exif 헤더 유지", 0xE1, clean[3].toInt() and 0xFF)
            // TIFF 시작 = FFD8(2) + FFE1(2) + len(2) + "Exif\0\0"(6) = 12
            val tiff = 12
            assertEquals("IFD0 엔트리는 Orientation 1개만 남습니다", 1, readU16(clean, tiff + 8, little))
            // 다음 IFD 포인터는 한 칸 앞(offset 22..25 = TIFF 8 + 2 + 12)으로 옮겨집니다
            assertEquals(0, clean[tiff + 22].toInt())
            assertEquals("Orientation 태그 유지", 0x0112, readU16(clean, tiff + 10, little))
            for (i in 38 until 128) {
                assertEquals("GPS 영역이 지워져야 합니다(offset $i, little=$little)", 0, clean[tiff + i].toInt())
            }
            // 스캔 데이터와 EOI는 그대로 남습니다
            assertTrue(clean[clean.size - 2] == 0xFF.toByte() && clean[clean.size - 1] == 0xD9.toByte())
        }
    }

    @Test
    fun exifGpsSanitizer_dropsXmpWithGps_andPassesThroughNonExifOrBrokenData() {
        val xmp = "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta exif:GPSLatitude=\"37,24.1N\" GPSLongitude=\"127,32.4E\"/>"
            .toByteArray(Charsets.US_ASCII)
        val jfif = buildJpeg(listOf(0xE0 to ByteArray(14) { 0 }, 0xE1 to xmp))
        assertTrue("XMP 위치 태그 감지", ExifGpsSanitizer.hasGps(jfif))
        val cleanXmp = ExifGpsSanitizer.stripGps(jfif)
        assertFalse(ExifGpsSanitizer.hasGps(cleanXmp))
        assertTrue("XMP 구간이 빠져 줄어듭니다", cleanXmp.size < jfif.size)
        assertFalse(String(cleanXmp, Charsets.US_ASCII).contains("GPSLatitude"))

        // 위치 태그 없는 평범한 JPEG는 그대로
        val plain = buildJpeg(listOf(0xE0 to ByteArray(14) { 1 }, 0xE1 to "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta dc:title=\"x\"/>".toByteArray()))
        assertFalse(ExifGpsSanitizer.hasGps(plain))
        assertTrue(ExifGpsSanitizer.stripGps(plain).contentEquals(plain))

        // JPEG가 아니거나 잘린 데이터도 예외 없이 복사본을 돌려줍니다
        val text = "not a jpeg".toByteArray()
        assertFalse(ExifGpsSanitizer.hasGps(text))
        assertTrue(ExifGpsSanitizer.stripGps(text).contentEquals(text))
        val truncated = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0x00.toByte())
        assertFalse(ExifGpsSanitizer.hasGps(truncated))
        assertNotNull(ExifGpsSanitizer.stripGps(truncated))

        // ShareHelper 옵션: 기본 켬(제거) · 끄면 원본 바이트 그대로
        val gpsJpeg = buildJpeg(listOf(0xE1 to buildExifWithGps(true)))
        val prepared = ShareHelper.prepareShareBytes(gpsJpeg)
        assertFalse(ExifGpsSanitizer.hasGps(prepared))
        assertTrue(ExifGpsSanitizer.hasGps(ShareHelper.prepareShareBytes(gpsJpeg, stripGps = false)))
    }

    @Test
    fun shareSplit_splitsMoreThan100IntoBatchesOf100() {
        assertFalse(ShareSplit.needsSplit(0))
        assertFalse(ShareSplit.needsSplit(100))
        assertTrue(ShareSplit.needsSplit(101))
        assertEquals(0, ShareSplit.batchCount(0))
        assertEquals(1, ShareSplit.batchCount(100))
        assertEquals(2, ShareSplit.batchCount(101))
        assertEquals(3, ShareSplit.batchCount(250))
        assertEquals(emptyList<ShareBatch>(), ShareSplit.batches(0))

        val batches = ShareSplit.batches(250)
        assertEquals(3, batches.size)
        assertEquals(ShareBatch(0, 3, 0, 100), batches[0])
        assertEquals(ShareBatch(1, 3, 100, 200), batches[1])
        assertEquals(ShareBatch(2, 3, 200, 250), batches[2])
        assertEquals(201, batches[2].firstOneBased)
        assertEquals(1, batches[0].firstOneBased)
        assertEquals(100, batches[0].lastOneBased)
        assertEquals(250, batches[2].lastOneBased)
        assertEquals(50, batches[2].count)

        // 다음 묶음 위치(시작 위치)는 100장 경계로 맞춥니다
        assertEquals(0, ShareSplit.batchAt(250, 0)!!.index)
        assertEquals(1, ShareSplit.batchAt(250, 100)!!.index)
        assertEquals(1, ShareSplit.batchAt(250, 150)!!.index)
        assertEquals(2, ShareSplit.batchAt(250, 200)!!.index)
        assertNull(ShareSplit.batchAt(250, 250))
        assertNull(ShareSplit.batchAt(250, -1))
        assertNull(ShareSplit.batchAt(0, 0))

        // 실제 목록 조각
        val list = (1..250).toList()
        val chunks = ShareSplit.batches(250).map { ShareSplit.slice(list, it) }
        assertEquals(listOf(100, 100, 50), chunks.map { it.size })
        assertEquals(1, chunks[0].first())
        assertEquals(101, chunks[1].first())
        assertEquals(250, chunks[2].last())
    }

    @Test
    fun exportSheet_showsShareSafeNote_andOver100UsesSplitDialog() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val session = MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
            .get(activity) as ShotSession
        for (i in 1..101) {
            session.add(WatermarkTemplate.INBOUND_CHECK, monday + i * 1_000L, zone, siteName = "도립리 창고")
        }
        activity.findViewById<View>(R.id.btnThumb).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val export = ShadowDialog.getLatestDialog()
        assertNotNull(export)
        val note = export.findViewById<TextView>(R.id.tvShareSafeNote)
        assertNotNull(note)
        assertTrue("GPS 제거 안내가 보입니다: ${note.text}", note.text.contains("GPS"))

        // 101장 → 카톡 공유를 누르면 100장씩 나누어 공유 안내가 먼저 뜹니다
        export.findViewById<View>(R.id.btnSheetKakao).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val splitDialog = ShadowDialog.getLatestDialog()
        assertNotNull(splitDialog)
        val title = (splitDialog as? androidx.appcompat.app.AlertDialog)?.findViewById<TextView>(
            splitDialog.context.resources.getIdentifier("alertTitle", "id", "android")
        )
        if (title != null) assertEquals("100장씩 나누어 공유", title.text.toString())
        val positive = splitDialog.findViewById<Button>(android.R.id.button1)
        assertNotNull(positive)
        assertEquals("이 묶음 공유", positive.text.toString())
    }

    // ---------------------------------------------------------------- ⑥ 4개 언어 356키

    @Test
    fun fourLanguageStrings_haveSameKeysAndOrder_withV092KeysAt418() {
        val ko = parseStrings(File("src/main/res/values/strings.xml").readText())
        val en = parseStrings(File("src/main/res/values-en/strings.xml").readText())
        val zh = parseStrings(File("src/main/res/values-zh-rCN/strings.xml").readText())
        val mn = parseStrings(File("src/main/res/values-mn/strings.xml").readText())
        assertEquals(418, ko.size)
        assertEquals("en keys", ko.keys.toList(), en.keys.toList())
        assertEquals("zh keys", ko.keys.toList(), zh.keys.toList())
        assertEquals("mn keys", ko.keys.toList(), mn.keys.toList())

        val newKeys = listOf(
            "stamp_item_board", "more_field_settings", "field_sheet_title", "field_sheet_caption",
            "field_fill_address", "field_address_filled", "field_address_unavailable",
            "field_inspector_label", "field_inspector_hint", "field_name_caption",
            "field_sort_label", "field_sort_site", "field_sort_date", "field_sort_inspector",
            "field_sort_album", "field_sort_caption", "field_next_number", "field_number_hint",
            "field_number_caption", "field_number_per_site", "field_number_dialog_title",
            "field_number_dialog_caption", "field_number_ok", "field_number_cancel",
            "field_number_invalid", "field_number_changed", "field_convenience_label",
            "field_vol_shutter", "field_tts_number", "field_tts_caption", "field_lock_caption",
            "field_safe_share_label", "field_strip_gps", "field_strip_gps_caption",
            "field_keep_caption", "field_pill_desc", "touch_lock_desc", "touch_lock_unlock_hint",
            "touch_lock_unlocked", "share_safe_note_on", "share_safe_note_off", "share_split_title",
            "share_split_message", "share_split_confirm", "share_split_next_hint", "share_split_done"
        )
        assertEquals(46, newKeys.size)
        val spec = Regex("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]")
        val hangul = Regex("[\\uAC00-\\uD7A3]")
        for (key in newKeys) assertTrue("missing new key $key", ko.containsKey(key))
        for (key in ko.keys) {
            for (map in listOf(en, zh, mn)) {
                assertTrue("'$key' blank", map.getValue(key).isNotBlank())
                assertEquals(
                    "format specifiers of '$key'",
                    spec.findAll(ko.getValue(key)).map { it.value }.toList(),
                    spec.findAll(map.getValue(key)).map { it.value }.toList()
                )
            }
        }
        for (key in newKeys) {
            assertFalse("mn '$key' has Hangul", hangul.containsMatchIn(mn.getValue(key)))
            assertFalse("zh '$key' has Hangul", hangul.containsMatchIn(zh.getValue(key)))
            assertFalse("en '$key' has Hangul", hangul.containsMatchIn(en.getValue(key)))
        }
        assertEquals("현장 촬영 설정", ko.getValue("field_sheet_title"))
        assertEquals("Field camera settings", en.getValue("field_sheet_title"))
        assertEquals("现场拍摄设置", zh.getValue("field_sheet_title"))
        assertEquals("Талбайн зураг авалтын тохиргоо", mn.getValue("field_sheet_title"))
        assertEquals("길게 눌러 잠금 해제", ko.getValue("touch_lock_unlock_hint"))
        assertEquals("100장씩 나누어 공유", ko.getValue("share_split_title"))
        assertEquals("현장보드(표)", ko.getValue("stamp_item_board"))
        // 한국어 새 문구는 '~습니다/~입니다' 체입니다
        assertTrue(ko.getValue("field_sheet_caption").endsWith("니다."))
        assertTrue(ko.getValue("field_keep_caption").endsWith("니다."))
        assertTrue(ko.getValue("touch_lock_unlocked").endsWith("니다."))
    }

    // ---------------------------------------------------------------- 미리보기 PNG

    @Test
    fun previewPngs_fieldSheet_boardOverlay_mainFieldPill() {
        previewDir.mkdirs()
        val ko = localized(AppLanguage.KOREAN)

        // 1) 현장 촬영 설정 시트(분류 칩·번호·편의 스위치)
        val sheet = inflate(R.layout.sheet_field, ko)
        FieldSheetUi.bind(sheet, AppLanguage.KOREAN, { FieldSettings.DEFAULT }, 7, {}, {}, {}, {})
        val w = px(ko, 384)
        sheet.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(ko, 3200), View.MeasureSpec.AT_MOST)
        )
        sheet.layout(0, 0, w, sheet.measuredHeight)
        savePng("v080_01_field_sheet_ko.png", render(sheet))

        // 2) 현장보드(표) + 기존 스탬프를 함께 얹은 사진
        val photo = Bitmap.createBitmap(480, 360, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.rgb(28, 36, 48))
        val boardOn = WatermarkConfig.DEFAULT.withFieldBoard(true)
        val stamped = WatermarkRenderer.render(photo, sampleData(config = boardOn), AppLanguage.KOREAN)
        savePng("v080_02_field_board_on_photo.png", stamped)

        // 3) 메인 화면 384dp — 상단바 그대로 + 현장 필(현장명 · No.007) 위치 확인
        val root = inflate(R.layout.activity_main, ko)
        val pill = root.findViewById<TextView>(R.id.tvFieldPill)
        pill.text = "도립리 창고 · No.007"
        pill.visibility = View.VISIBLE
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(ko, 780), View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, px(ko, 780))
        savePng("v080_03_main_field_pill_ko.png", render(root))

        for (name in listOf("v080_01_field_sheet_ko.png", "v080_02_field_board_on_photo.png", "v080_03_main_field_pill_ko.png")) {
            val f = File(previewDir, name)
            assertTrue("preview missing: ${f.absolutePath}", f.isFile && f.length() > 500)
        }
    }

    // ---------------------------------------------------------------- 소스 계약

    @Test
    fun sourceContract_v080Wiring_noNewPermissionsOrSdks_andNoServerOrAds() {
        val javaRoot = File("src/main/java/com/brinworks/logiscam")
        val main = File(javaRoot, "MainActivity.kt").readText()
        val gradle = File("build.gradle.kts").readText()
        val manifest = File("src/main/AndroidManifest.xml").readText()

        // 볼륨키 촬영: dispatchKeyEvent + KEYCODE_VOLUME_UP/DOWN, 시트·잠금·동영상 때는 일반 동작
        assertTrue(main.contains("override fun dispatchKeyEvent(event: KeyEvent)"))
        assertTrue(main.contains("KeyEvent.KEYCODE_VOLUME_UP") && main.contains("KeyEvent.KEYCODE_VOLUME_DOWN"))
        assertTrue(main.contains("fieldSettings.volKeyShutter && mode == Mode.DATE && !touchLocked && openSheetCount == 0"))
        assertTrue(main.contains("onShutterClicked()"))

        // 터치 잠금
        assertTrue(main.contains("private fun lockTouch()"))
        assertTrue(main.contains("private fun unlockTouch()"))
        assertTrue(main.contains("touchLockOverlay.setOnLongClickListener"))
        assertTrue(main.contains("if (touchLocked) return"))

        // 자동 파일명·분류·번호
        assertTrue(main.contains("FieldNaming.fileName("))
        assertTrue(main.contains("FieldNaming.relativeDir("))
        assertTrue(main.contains("FieldCounter.peekNext(prefs, numberScope)"))
        assertTrue(main.contains("FieldCounter.advanceAfterShot(prefs, numberScope, shotNumber)"))
        assertTrue(main.contains("FieldSettingsStore.load(prefs)"))
        assertTrue(main.contains("FieldSettingsStore.save(prefs, fieldSettings)"))
        assertTrue(main.contains("FieldSheetUi.bind("))
        assertTrue(main.contains("openFieldNumberDialog()"))
        assertTrue(main.contains("openFieldSheet()"))

        // TTS
        assertTrue(main.contains("FieldTts(this)"))
        assertTrue(main.contains("tts.speakNumber(number, language)"))
        assertTrue(main.contains("fieldTts?.shutdown()"))

        // 안심 공유: GPS 제거 사본 + 100장 분할
        assertTrue(main.contains("ShareHelper.prepareShareBytes("))
        assertTrue(main.contains("val stripGps = fieldSettings.stripGpsOnShare"))
        assertTrue(main.contains("ShareSplit.needsSplit(shots.size)"))
        assertTrue(main.contains("ShareSplit.slice(shots, batch)"))
        val shareHelper = File(javaRoot, "util/ShareHelper.kt").readText()
        assertTrue(shareHelper.contains("fun prepareShareBytes(jpeg: ByteArray, stripGps: Boolean = true)"))
        assertTrue(shareHelper.contains("ExifGpsSanitizer.stripGps(jpeg)"))
        val sanitizer = File(javaRoot, "core/ExifGpsSanitizer.kt").readText()
        assertFalse("외부 라이브러리 없이 순수 Kotlin: $sanitizer", sanitizer.contains("androidx.exifinterface"))
        val renderer = File(javaRoot, "util/WatermarkRenderer.kt").readText()
        assertTrue(renderer.contains("drawFieldBoard(") && renderer.contains("FieldBoard.rows("))

        // 촬영 순서 유지: 분석 → 보정 → 워터마크(현장보드 포함) → JPEG → 저장
        val dateBlock = main.substringAfter("private fun handleDateCapture")
            .substringBefore("private fun handleFieldNumberDialog").let {
                // handleFieldNumberDialog 앞에 새로 넣은 메서드가 있으므로 촬영 블록만 잘라냅니다
                main.substringAfter("private fun handleDateCapture").substringBefore("// ------------------------------------------------------------------ v0.8.0 현장 카메라")
            }
        val iAnalyze = dateBlock.indexOf("PhotoEnhancer.analyze(scaled)")
        val iEnhance = dateBlock.indexOf("PhotoEnhancer.enhance(scaled, shotEnhance, analysis)")
        val iWatermark = dateBlock.indexOf("WatermarkRenderer.render(enhanced, data, lang)")
        val iEncode = dateBlock.indexOf("PhotoEncoder.encodeJpeg(stamped, shotQuality)")
        val iSave = dateBlock.indexOf("PhotoStore.saveDateStamp(this@MainActivity, stamped")
        assertTrue("analyze before enhance", iAnalyze in 0 until iEnhance)
        assertTrue("enhance before watermark", iEnhance < iWatermark)
        assertTrue("watermark before encode", iWatermark < iEncode)
        assertTrue("encode before save", iEncode < iSave)
        assertTrue(dateBlock.contains("fileName = fieldFileName, relativeDir = fieldRelativeDir"))

        // 권한 추가 없음 — 기존 7개 그대로
        val permissions = Regex("uses-permission[^>]*android:name=\"([^\"]+)\"").findAll(manifest)
            .map { it.groupValues[1] }.toSet()
        assertEquals(
            setOf(
                "android.permission.CAMERA",
                "android.permission.RECORD_AUDIO",
                "android.permission.WRITE_EXTERNAL_STORAGE",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.INTERNET",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION"
            ),
            permissions
        )
        // Android 11+ TTS 엔진 조회 선언
        assertTrue(manifest.contains("android.intent.action.TTS_SERVICE"))

        // 유지비 0원 원칙: 광고·결제·외부 AI·서버 SDK 추가 없음, 패키지·서명 설정 유지
        for (banned in listOf("play-services-ads", "billingclient", "okhttp", "retrofit", "firebase", "mlkit", "tensorflow", "exifinterface")) {
            assertFalse("$banned 를 추가하면 안 됩니다", gradle.contains(banned))
        }
        assertTrue(gradle.contains("applicationId = \"com.brinworks.logiscam\""))
        assertTrue(gradle.contains("storeFile = rootProject.file(\"debug.keystore\")"))
        // 새 파일들에 외부 전송 코드 없음
        for (rel in listOf(
            "core/FieldNaming.kt", "core/FieldSettings.kt", "core/FieldBoard.kt", "core/ShareSplit.kt",
            "core/ExifGpsSanitizer.kt", "core/FieldTtsScript.kt", "util/FieldTts.kt", "ui/FieldSheetUi.kt"
        )) {
            val text = File(javaRoot, rel).readText()
            // ExifGpsSanitizer의 http://ns.adobe.com/xap/1.0/ 는 XMP 구간을 알아보는 XML 네임스페이스 표기입니다(요청 아님).
            val banned = if (rel.endsWith("ExifGpsSanitizer.kt")) {
                listOf("HttpURLConnection", "URL(", "openConnection", "okhttp", "socket", "upload")
            } else {
                listOf("HttpURLConnection", "http://", "https://", "okhttp", "socket", "upload")
            }
            for (b in banned) assertFalse("$rel must not contain $b", text.contains(b, ignoreCase = true))
        }
    }
}
