package com.brinworks.logiscam

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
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
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * v0.6.4 중국어(간체) 지원·상단 언어 선택 칩 계약 테스트(Robolectric + 리소스 + 순수 Kotlin).
 *
 * 대표님 지시(2026-12-31 15:27~15:28 통화): "영어랑 중국어를 되게끔 만들자" ·
 * "맨 위에 화질 표준 옆에 언어 선택이라는 게 있게 만들어."
 *
 * ① values-zh-rCN/strings.xml 이 한국어 리소스의 모든 키를 덮고, 형식 지정자(%s·%d·%1$02d)·줄바꿈 수가 같다
 * ② LocaleHelper.wrap(CHINESE) 이 중국어 리소스(간체)를 돌려주고, 저장값 'zh'가 시스템 언어보다 우선한다
 * ③ core 문구(워터마크·요일·PDF·CSV·공유·측정·전후 비교·동영상 캡션)에 중국어 분기가 빠짐없이 있다
 * ④ 상단바 언어 칩(btnLanguage)이 화질 칩 바로 오른쪽·같은 유리 필 스타일(28dp·12sp bold)로 있다
 * ⑤ 384dp 좁은 화면에서 한/영/중 모두 제목·화질 칩·언어 칩·오른쪽 아이콘 3개가 겹치지 않는다
 * ⑥ 칩을 누르면 언어 선택 시트(한국어/English/中文 (简体))가 열리고, 고르면 저장·재생성되어 중국어 화면으로 바뀌며
 *    촬영 목록(세션)이 유지된다. 촬영·녹화 중에는 시트를 열지 않고 안내만 한다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
class V064LanguageTest {

    private val prefsName = "logiscam"
    private val zone = ZoneId.of("Asia/Seoul")
    private val monday = ZonedDateTime.of(2026, 12, 28, 10, 28, 0, 0, zone).toInstant().toEpochMilli()

    @Before
    fun resetPrefs() {
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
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
            // v0.6.7: 몽골어(Монгол) 4번째 언어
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

    // ---------------------------------------------------------------- ① 리소스(zh-rCN)

    @Test
    fun zhStrings_coverEveryKeyWithMatchingFormatSpecifiers() {
        val koFile = File("src/main/res/values/strings.xml")
        val zhFile = File("src/main/res/values-zh-rCN/strings.xml")
        assertTrue("values-zh-rCN/strings.xml missing at ${zhFile.absolutePath}", zhFile.isFile)
        val ko = parseStrings(koFile.readText())
        val zh = parseStrings(zhFile.readText())

        assertTrue("ko strings should be > 250 keys: ${ko.size}", ko.size > 250)
        assertEquals("zh key count must equal ko", ko.keys.size, zh.keys.size)
        assertEquals("missing zh keys", emptySet<String>(), ko.keys - zh.keys)
        assertEquals("extra zh keys", emptySet<String>(), zh.keys - ko.keys)
        assertEquals("zh key order should follow ko", ko.keys.toList(), zh.keys.toList())

        val spec = Regex("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]")
        val hangul = Regex("[\\uAC00-\\uD7A3]")
        val cjk = Regex("[\\u4E00-\\u9FFF]")
        for ((key, koValue) in ko) {
            val zhValue = zh.getValue(key)
            assertTrue("zh '$key' must not be blank", zhValue.isNotBlank())
            assertEquals(
                "format specifiers of '$key' ($koValue → $zhValue)",
                spec.findAll(koValue).map { it.value }.toList(),
                spec.findAll(zhValue).map { it.value }.toList()
            )
            assertEquals(
                "newline count of '$key'",
                Regex("\\\\n").findAll(koValue).count(),
                Regex("\\\\n").findAll(zhValue).count()
            )
            if (key != "language_option_ko") {
                assertFalse("zh '$key' still contains Hangul: $zhValue", hangul.containsMatchIn(zhValue))
            }
        }
        // 언어 이름 3개 중 한국어만 원어 표기(한국어)이고, 나머지 번역문은 중국어 간체로 채워져 있습니다.
        val withCjk = zh.values.count { cjk.containsMatchIn(it) }
        assertTrue("translated Chinese strings too few: $withCjk / ${zh.size}", withCjk >= 235)
    }

    @Test
    fun englishStrings_alsoGainTheSameLanguageKeys() {
        val ko = parseStrings(File("src/main/res/values/strings.xml").readText())
        val en = parseStrings(File("src/main/res/values-en/strings.xml").readText())
        assertEquals(ko.keys.toList(), en.keys.toList())
        assertTrue(en.getValue("language_sheet_title").isNotBlank())
        assertTrue(en.getValue("language_change_busy").isNotBlank())
        assertFalse("en has no Hangul outside native language name",
            en.filterKeys { it != "language_option_ko" }.values.any { Regex("[\\uAC00-\\uD7A3]").containsMatchIn(it) }
        )
    }

    // ---------------------------------------------------------------- ② LocaleHelper

    @Test
    fun localeHelper_chineseWrapsSimplifiedChineseResources() {
        val context = appContext()
        val zh = LocaleHelper.wrap(context, AppLanguage.CHINESE)
        assertEquals(Locale.SIMPLIFIED_CHINESE, zh.resources.configuration.locales[0])
        assertEquals("LIN CAM", zh.getString(R.string.app_name))
        assertEquals("日期", zh.getString(R.string.mode_date))
        assertEquals("照片测量", zh.getString(R.string.mode_photo))
        assertEquals("选择语言", zh.getString(R.string.language_sheet_title))
        assertEquals("画质 标准", zh.getString(R.string.photo_quality_chip, PhotoQuality.STANDARD.label(AppLanguage.CHINESE)))
        assertTrue(zh.getString(R.string.date_saved).contains("缩略图"))

        // 저장값 'zh'가 시스템 언어(한국어)보다 우선합니다.
        LocaleHelper.save(context, AppLanguage.CHINESE)
        assertEquals("zh", LocaleHelper.savedTag(context))
        assertEquals(AppLanguage.CHINESE, LocaleHelper.current(context))
        assertEquals("中文 (简体)", LocaleHelper.displayName(context))
    }

    // ---------------------------------------------------------------- ③ core 중국어 문구

    @Test
    fun chineseWatermarkStrings_coverTemplateWeekdaySiteAndLines() {
        assertEquals("入库检验", WatermarkTemplate.INBOUND_CHECK.title(AppLanguage.CHINESE))
        assertEquals("作业完成", WatermarkTemplate.WORK_DONE.title(AppLanguage.CHINESE))
        assertEquals("不良记录", WatermarkTemplate.DEFECT.title(AppLanguage.CHINESE))
        assertEquals("星期一", WatermarkComposer.weekdayText(monday, zone, AppLanguage.CHINESE))
        assertEquals("周一", WatermarkComposer.weekdayShortText(monday, zone, AppLanguage.CHINESE))
        assertEquals("2026.12.28 (周一) 10:28", WatermarkComposer.dateTimeText(monday, zone, AppLanguage.CHINESE))

        val data = WatermarkData(
            template = WatermarkTemplate.INBOUND_CHECK,
            capturedAtMillis = monday,
            zone = zone,
            siteName = "도립리 창고",
            memo = "입고 완료",
            address = "경기도 이천시 백사면 도립리"
        )
        assertEquals("现场 도립리 창고", WatermarkComposer.siteLine(data, AppLanguage.CHINESE))
        assertEquals(
            listOf("입고 완료", "2026.12.28 (周一) 10:28", "现场 도립리 창고", "경기도 이천시 백사면 도립리"),
            WatermarkComposer.lines(data, AppLanguage.CHINESE)
        )
        // 시간 기준 줄(PDF·CSV용)과 라벨도 중국어입니다.
        assertTrue(WatermarkComposer.timeSourceLine(data, AppLanguage.CHINESE) == null)
        assertTrue(
            WatermarkComposer.stampKey(data, AppLanguage.CHINESE) != WatermarkComposer.stampKey(data, AppLanguage.KOREAN)
        )
    }

    @Test
    fun chineseLabels_coverQualityStampReferenceTimeAndMeasureSides() {
        assertEquals(listOf("高清", "标准", "经济"), PhotoQuality.entries.map { it.label(AppLanguage.CHINESE) })
        assertEquals("普通", StampSize.DEFAULT.label(AppLanguage.CHINESE))
        assertEquals("特大", StampSize.XLARGE.label(AppLanguage.CHINESE))
        assertEquals("网络已验证", TimeSource.NETWORK_VERIFIED.label(AppLanguage.CHINESE))
        assertEquals("未确认的设备时间", TimeSource.DEVICE_UNVERIFIED.label(AppLanguage.CHINESE))
        assertEquals("设备时钟变更警告", TimeSource.CLOCK_CHANGED.label(AppLanguage.CHINESE))

        assertEquals("运单", ReferenceType.SHIPPING_LABEL.displayName(AppLanguage.CHINESE))
        assertEquals("A4纸", ReferenceType.A4.displayName(AppLanguage.CHINESE))
        assertEquals("银行卡", ReferenceType.CARD.displayName(AppLanguage.CHINESE))
        assertEquals("我的手（食指）", ReferenceType.MY_INDEX_FINGER.displayName(AppLanguage.CHINESE))
        assertEquals("我的手（一拃）", ReferenceType.MY_HAND_SPAN.displayName(AppLanguage.CHINESE))
        assertEquals("需要输入长度", ReferenceType.MY_INDEX_FINGER.sizeTextFor(null, AppLanguage.CHINESE))
        assertEquals("7.8 cm", ReferenceType.MY_INDEX_FINGER.sizeTextFor(7.8, AppLanguage.CHINESE))

        assertEquals("食指", HandReference.INDEX_FINGER.shortName(AppLanguage.CHINESE))
        assertEquals("一拃", HandReference.HAND_SPAN.shortName(AppLanguage.CHINESE))
        assertEquals("以我的食指为基准（估算）", HandReference.INDEX_FINGER.basisLabel(AppLanguage.CHINESE))

        assertEquals("左上", CornerSlot.TOP_LEFT.label(AppLanguage.CHINESE))
        assertEquals("右下", CornerSlot.BOTTOM_RIGHT.label(AppLanguage.CHINESE))
        assertEquals("宽度", MeasureSide.WIDTH.label(AppLanguage.CHINESE))
        assertEquals("深度", MeasureSide.DEPTH.label(AppLanguage.CHINESE))
        assertEquals("高度", MeasureSide.HEIGHT.label(AppLanguage.CHINESE))
    }

    @Test
    fun chineseMeasurement_exportCsvAndShareCopy() {
        val measurement = PhotoMeasurement(
            widthMm = 47.0, depthMm = 59.0, heightMm = 74.0, reference = ReferenceType.SHIPPING_LABEL
        )
        assertEquals("宽度 47 mm · 深度 59 mm · 高度 74 mm", measurement.summaryText(AppLanguage.CHINESE))
        assertEquals("±1–2 cm", measurement.toleranceText(AppLanguage.CHINESE))
        assertEquals(
            "宽度 47 mm · 深度 59 mm · 高度 74 mm · 参照物 运单 100 × 150 mm · 误差 ±1–2 cm",
            measurement.sheetLine(AppLanguage.CHINESE)
        )
        assertEquals(
            listOf("测量 宽度 47 mm · 深度 59 mm · 高度 74 mm", "测量基准物 运单 100 × 150 mm · 误差 ±1–2 cm"),
            measurement.captionLines(AppLanguage.CHINESE)
        )
        assertEquals("照片测量", PhotoMeasurement.measureTitle(AppLanguage.CHINESE))
        assertEquals(
            "这是用 1 个参照物推算的值。误差约为 ±1–2 cm。三条边都与参照物处于同一平面时才准确。",
            measurement.noticeText(AppLanguage.CHINESE)
        )

        val hand = PhotoMeasurement(
            widthMm = 243.0, depthMm = 156.0, reference = ReferenceType.MY_INDEX_FINGER, handLengthCm = 7.8
        )
        assertEquals(
            "宽度 约 24.3 cm · 深度 约 15.6 cm · 以我的食指为基准（估算） 7.8 cm · 误差 ±5–10%",
            hand.sheetLine(AppLanguage.CHINESE)
        )
        assertEquals(
            "推算值 · 斜着拍摄可能产生 ±5–10% 误差",
            hand.noticeText(AppLanguage.CHINESE)
        )
        assertEquals("约 24.3 cm", LinearScaleMeasure.formatApprox(24.3, AppLanguage.CHINESE))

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
        val lines = ExportPlan.captionLines(item, zone, AppLanguage.CHINESE)
        assertEquals("01 · 照片测量", lines[0])
        assertEquals("拍摄时间 2026.12.28 (周一) 10:28", lines[1])
        assertEquals("现场 도립리 창고", lines[2])
        assertEquals("地址 경기도 이천시 백사면 도립리", lines[3])
        assertEquals("备注 입고 완료", lines[4])
        assertEquals("测量 宽度 47 mm · 深度 59 mm · 高度 74 mm", lines[5])
        assertEquals("测量基准物 运单 100 × 150 mm · 误差 ±1–2 cm", lines[6])
        assertEquals("时间基准 网络已验证", lines[7])
        assertEquals("原图一并保留", lines[8])

        assertEquals("仅保留水印副本", ExportPlan.originalLine(false, false, AppLanguage.CHINESE))
        assertEquals("仅保留测量结果图", ExportPlan.originalLine(false, true, AppLanguage.CHINESE))
        assertEquals("时间基准 未知", ExportPlan.timeSourceLine(null, AppLanguage.CHINESE))
        val csv = ExportPlan.manifestCsv(listOf(item), zone, AppLanguage.CHINESE)
        assertTrue(csv, csv.contains("编号,类型,拍摄时间,时间基准,现场名称,备注,宽度(mm),深度(mm),高度(mm),参照物,误差,地址"))
        assertTrue(csv, csv.contains("照片测量"))
        assertTrue(csv, csv.contains("运单 100 × 150 mm"))
        assertTrue(csv, csv.contains("±1–2 cm"))
        val stampOnlyCsv = ExportPlan.manifestCsv(listOf(item.copy(measurement = null)), zone, AppLanguage.CHINESE)
        assertTrue(stampOnlyCsv, stampOnlyCsv.contains("入库检验"))

        assertEquals("LIN CAM 现场报告", SessionExportPlan.pdfTitle(AppLanguage.CHINESE, "LIN CAM"))
        assertEquals(
            "LIN CAM 照片 2张 · 2026.12.28 (周一) 10:28",
            SessionExportPlan.shareBundleCaption(
                listOf(
                    SessionShot(1, WatermarkTemplate.INBOUND_CHECK, monday, zone),
                    SessionShot(2, WatermarkTemplate.WORK_DONE, monday + 60_000L, zone)
                ),
                AppLanguage.CHINESE, "LIN CAM"
            )
        )
        assertEquals("入库检验 · 2026.12.28 (周一) 10:28", SessionExportPlan.shareCaption(
            SessionShot(1, WatermarkTemplate.INBOUND_CHECK, monday, zone, address = null), AppLanguage.CHINESE
        ))
        assertEquals("LIN CAM 前后对比", BeforeAfterPlan.title(AppLanguage.CHINESE, "LIN CAM"))
        assertEquals("前" to "后", BeforeAfterPlan.labels(AppLanguage.CHINESE))
        assertEquals("LIN CAM 视频 · 00:12", VideoExportPlan.shareCaption("00:12", AppLanguage.CHINESE))

        val share = ShareConfirm.copy(photoCount = 2, watermarked = true, language = AppLanguage.CHINESE)
        assertEquals("确认分享到 KakaoTalk", share.title)
        assertTrue(share.message.contains("照片 2张（水印副本）"))
        assertEquals("分享到 KakaoTalk", share.confirm)
        assertEquals("取消", share.cancel)

        assertEquals("纬度 37.40712, 经度 127.53959",
            AddressFormat.coordinateText(37.40712, 127.53959, AppLanguage.CHINESE))
        val parts = AddressFormat.Parts(
            adminArea = "경기도", locality = "이천시", subLocality = "백사면",
            addressLine = "대한민국 경기도 이천시 백사면 도립리 93"
        )
        assertEquals("경기도 이천시 백사면 도립리", AddressFormat.shortAddress(parts, AppLanguage.CHINESE))

        // 중국어 스탬프 비교: 전·후 캡션도 중국어
        val pairing = BeforeAfterPlan.Pairing(
            SessionShot(1, WatermarkTemplate.INBOUND_CHECK, monday, zone),
            SessionShot(2, WatermarkTemplate.WORK_DONE, monday + 60_000L, zone)
        )
        assertEquals(
            "前 10:28 (入库检验) → 后 10:29 (作业完成)",
            BeforeAfterPlan.caption(pairing, AppLanguage.CHINESE)
        )
    }

    // ---------------------------------------------------------------- ④ 상단바 언어 칩 계약

    @Test
    fun topBar_languageChipSitsRightOfPhotoQualityChip_inGlassPillStyle() {
        val root = inflate(R.layout.activity_main)
        val ctx = root.context
        val bar = root.findViewById<LinearLayout>(R.id.topBar)
        val chip = root.findViewById<TextView>(R.id.btnLanguage)
        assertNotNull("btnLanguage must exist", chip)
        assertEquals("btnLanguage must sit in the top bar", bar, chip.parent)

        val order = (0 until bar.childCount).map { bar.getChildAt(it).id }
        assertTrue(order.indexOf(R.id.tvTitle) < order.indexOf(R.id.btnPhotoQuality))
        assertEquals(
            "btnLanguage must be immediately right of btnPhotoQuality",
            order.indexOf(R.id.btnPhotoQuality) + 1,
            order.indexOf(R.id.btnLanguage)
        )
        assertTrue(order.indexOf(R.id.btnLanguage) < order.indexOf(R.id.btnTorch))

        assertTrue(chip.isClickable)
        assertTrue(chip.isFocusable)
        assertEquals(View.VISIBLE, chip.visibility)
        assertEquals(px(ctx, 28), chip.layoutParams.height)
        assertEquals(12f, chip.textSize / ctx.resources.displayMetrics.scaledDensity, 0.05f)
        assertEquals(Typeface.BOLD, chip.typeface.style)
        assertEquals(ContextCompat.getColor(ctx, R.color.white), chip.currentTextColor)
        // 화질 칩과 같은 유리 필(bg_glass_pill) 배경입니다.
        val glass = ContextCompat.getDrawable(ctx, R.drawable.bg_glass_pill)!!.javaClass
        assertEquals(glass, chip.background.javaClass)
        assertEquals(glass, root.findViewById<TextView>(R.id.btnPhotoQuality).background.javaClass)
    }

    // ---------------------------------------------------------------- ⑤ 384dp 좁은 화면 겹침 점검

    @Test
    fun topBar_fitsWithoutOverlapAt384dp_inKoreanEnglishAndChinese() {
        for (language in AppLanguage.entries) {
            val ctx = localized(language)
            val root = inflate(R.layout.activity_main, ctx)
            val d = ctx.resources.displayMetrics.density
            val title = root.findViewById<TextView>(R.id.tvTitle)
            val quality = root.findViewById<TextView>(R.id.btnPhotoQuality)
            val chip = root.findViewById<TextView>(R.id.btnLanguage)
            val torch = root.findViewById<View>(R.id.btnTorch)
            val more = root.findViewById<View>(R.id.btnMore)
            // 날짜·사진 측정 모드처럼 화질 칩을 보이게 두고 실제 글자를 넣습니다.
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

            val bar = root.findViewById<LinearLayout>(R.id.topBar)
            assertEquals("$language top bar width", w, bar.width)
            // 왼쪽 → 오른쪽 순서로 겹치지 않고, 오른쪽 아이콘 3개가 화면 안에 들어옵니다.
            assertTrue("$language title overlaps quality chip", title.right <= quality.left)
            assertTrue("$language quality chip overlaps language chip", quality.right <= chip.left)
            assertTrue(
                "$language language chip overlaps torch (gap=${(torch.left - chip.right) / d}dp)",
                chip.right + px(ctx, 4) <= torch.left
            )
            assertTrue("$language more button is clipped (right=${more.right}, bar=${bar.width})", more.right <= bar.width)
            for (i in 0 until bar.childCount) {
                val child = bar.getChildAt(i)
                if (child.visibility == View.GONE) continue
                assertTrue("$language child ${child.id} starts before 0", child.left >= 0)
                assertTrue("$language child ${child.id} ends past bar width", child.right <= bar.width)
            }
            // 칩 글자가 칩 안에 다 들어갑니다(잘림 없음).
            for ((name, view) in listOf("quality" to quality, "language" to chip)) {
                val textWidth = view.paint.measureText(view.text.toString())
                val available = view.width - view.paddingLeft - view.paddingRight
                assertTrue(
                    "$language $name text '${view.text}' ($textWidth px) must fit in $available px",
                    textWidth <= available + 1f
                )
                assertEquals("$language $name single line", 1, view.lineCount)
            }
        }
    }

    // ---------------------------------------------------------------- ⑥ 칩 표시·시트·전환

    @Test
    fun languageSheet_bindsRowsAndReportsPickedLanguage() {
        val view = inflate(R.layout.sheet_language)
        var picked: AppLanguage? = null
        LanguageSheetUi.bind(view, AppLanguage.CHINESE) { picked = it }

        assertEquals("언어 선택", view.findViewById<TextView>(R.id.tvLanguageSheetTitle).text.toString())
        assertEquals("한국어", view.findViewById<TextView>(R.id.tvLanguageKo).text.toString())
        assertEquals("English", view.findViewById<TextView>(R.id.tvLanguageEn).text.toString())
        assertEquals("中文 (简体)", view.findViewById<TextView>(R.id.tvLanguageZh).text.toString())
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.ivLanguageZhCheck).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.ivLanguageKoCheck).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.ivLanguageEnCheck).visibility)
        assertNotNull(view.findViewById<View>(R.id.btnLanguageClose))

        view.findViewById<View>(R.id.rowLanguageEn).performClick()
        assertEquals(AppLanguage.ENGLISH, picked)
        view.findViewById<View>(R.id.rowLanguageKo).performClick()
        assertEquals(AppLanguage.KOREAN, picked)
        view.findViewById<View>(R.id.rowLanguageZh).performClick()
        assertEquals(AppLanguage.CHINESE, picked)
    }

    @Test
    fun languageChip_showsCurrentLanguage_andOpensSheetWithThreeLanguages() {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        shadowOf(Looper.getMainLooper()).idle()

        val chip = activity.findViewById<TextView>(R.id.btnLanguage)
        assertEquals("기본 표시는 현재 언어(한국어)", "한국어", chip.text.toString())
        assertEquals("언어 · 한국어", chip.contentDescription.toString())

        chip.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("언어 칩을 누르면 언어 선택 시트가 열려야 합니다", dialog)
        assertNotNull(dialog.findViewById(R.id.languageSheetRoot))
        assertEquals("언어 선택", dialog.findViewById<TextView>(R.id.tvLanguageSheetTitle).text.toString())
        assertEquals("한국어", dialog.findViewById<TextView>(R.id.tvLanguageKo).text.toString())
        assertEquals("English", dialog.findViewById<TextView>(R.id.tvLanguageEn).text.toString())
        assertEquals("中文 (简体)", dialog.findViewById<TextView>(R.id.tvLanguageZh).text.toString())
        assertEquals(View.VISIBLE, dialog.findViewById<View>(R.id.ivLanguageKoCheck).visibility)
        assertEquals(View.GONE, dialog.findViewById<View>(R.id.ivLanguageZhCheck).visibility)
    }

    @Test
    fun pickingChinese_savesChoice_recreatesInChinese_andKeepsShotList() {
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
        dialog.findViewById<View>(R.id.rowLanguageZh).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val prefs = before.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        assertEquals("고른 언어가 저장되어야 합니다", "zh", prefs.getString("app_language", null))

        val after = controller.get()
        assertEquals("화면이 중국어로 다시 열려야 합니다", "中文", after.findViewById<TextView>(R.id.btnLanguage).text.toString())
        assertEquals("LIN CAM", after.findViewById<TextView>(R.id.tvTitle).text.toString())
        assertEquals("日期", after.findViewById<TextView>(R.id.btnModeDate).text.toString())
        assertEquals("视频", after.findViewById<TextView>(R.id.btnModeVideo).text.toString())
        assertEquals("照片测量", after.findViewById<TextView>(R.id.btnModePhoto).text.toString())
        assertEquals("语言 · 中文 (简体)", after.findViewById<TextView>(R.id.btnLanguage).contentDescription.toString())
        assertEquals("画质 标准", after.findViewById<TextView>(R.id.btnPhotoQuality).text.toString())

        val kept = MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
            .get(after) as ShotSession
        assertEquals("언어를 바꿔도 촬영 목록은 그대로여야 합니다", 1, kept.size)
        assertEquals("입고검수", kept.all().first().title(AppLanguage.KOREAN))

        // 다시 열어도 저장된 중국어가 유지됩니다.
        val again = Robolectric.buildActivity(MainActivity::class.java).create().get()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("中文", again.findViewById<TextView>(R.id.btnLanguage).text.toString())
        assertEquals("선택한 언어는 시스템 언어보다 우선(저장값 우선)", AppLanguage.CHINESE, LocaleHelper.current(again))
    }

    @Test
    fun languageChip_isBlockedWhileCapturing_andDoesNotOpenSheet() {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val capturing = MainActivity::class.java.getDeclaredField("isCapturing").apply { isAccessible = true }
        capturing.setBoolean(activity, true)

        activity.findViewById<TextView>(R.id.btnLanguage).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertNull("촬영 중에는 언어 선택 시트를 열지 않습니다", ShadowDialog.getLatestDialog())
        val prefs = activity.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        assertNull("촬영 중에는 언어를 바꾸지 않습니다", prefs.getString("app_language", null))
    }

    @Test
    fun languageChipSource_guardsBusyAndPersistsChoiceWithRetainedSession() {
        val src = File("src/main/java/com/brinworks/logiscam/MainActivity.kt")
        assertTrue("MainActivity.kt not found at ${src.absolutePath}", src.isFile)
        val text = src.readText()
        assertTrue(text.contains("btnLanguage.setOnClickListener { onLanguageChipClicked() }"))
        val clickBlock = text.substringAfter("private fun onLanguageChipClicked()")
            .substringBefore("private fun openLanguageSheet()")
        assertTrue(clickBlock.contains("if (isCaptureBusy())"))
        assertTrue(clickBlock.contains("R.string.language_change_busy"))
        val setBlock = text.substringAfter("private fun setAppLanguage(")
            .substringBefore("/** v0.5.3: 상단바 화질 칩")
        assertTrue(setBlock.contains("LocaleHelper.save(this, picked)"))
        assertTrue(setBlock.contains("retainedForLanguage = LanguageRetainedState("))
        assertTrue(setBlock.contains("recreate()"))
        assertTrue(text.contains("LanguageSheetUi.bind(view, language)"))
        assertTrue(text.contains("btnLanguage.text = language.chipLabel"))
    }
}
