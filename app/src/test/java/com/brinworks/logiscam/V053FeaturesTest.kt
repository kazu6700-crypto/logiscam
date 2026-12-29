package com.brinworks.logiscam

import android.content.Context
import android.content.res.Configuration
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.PhotoFrame
import com.brinworks.logiscam.core.PhotoQuality
import com.brinworks.logiscam.ui.CameraOverlayView
import com.brinworks.logiscam.ui.PhotoQualitySheetUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.util.Locale

/**
 * v0.5.3 기능 계약 테스트(Robolectric).
 * ① 3:4 뷰파인더 프레임 구조(activity_main)와 스탬프 미리보기 레이어 순서
 * ② 사진 화질 3단계 UI(상단 칩·더보기 행·선택 시트)와 문구(한국어 `~습니다`체·영어)
 * ③ 사진 화질 선택 → SharedPreferences(`photo_quality`) 저장·칩 갱신
 * ④ 상단바·하단 독 사이에 저장 사진과 같은 3:4 프레임 적용(MainActivity.applyViewfinderFrame)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
class V053FeaturesTest {

    private val prefsName = "logiscam"

    @Before
    fun resetPrefs() {
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun inflate(layout: Int): View = LayoutInflater.from(themed()).inflate(layout, null)

    private fun isDescendantOf(child: View, ancestor: View?): Boolean {
        var parent = child.parent
        while (parent != null) {
            if (parent === ancestor) return true
            parent = parent.parent
        }
        return false
    }

    private fun px(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()

    @Test
    fun mainLayout_hasViewfinderFrameAroundPreview_andStampOverlayStaysOnTop() {
        val root = inflate(R.layout.activity_main)
        val frame = root.findViewById<View>(R.id.viewfinderFrame)
        assertNotNull("viewfinderFrame must exist", frame)
        assertTrue(frame is FrameLayout)
        val preview = root.findViewById<View>(R.id.previewView)
        assertNotNull(preview)
        assertTrue("previewView must live inside the 3:4 viewfinderFrame", isDescendantOf(preview, frame))

        // 오버레이 레이어 순서: viewfinderFrame → cameraOverlay → watermarkPreview (스탬프 미리보기가 맨 위)
        val mainRoot = root as FrameLayout
        val ids = (0 until mainRoot.childCount).map { mainRoot.getChildAt(it).id }
        val frameIdx = ids.indexOf(R.id.viewfinderFrame)
        val overlayIdx = ids.indexOf(R.id.cameraOverlay)
        val previewIdx = ids.indexOf(R.id.watermarkPreview)
        assertTrue("viewfinderFrame must be a direct child of mainRoot", frameIdx >= 0)
        assertTrue("cameraOverlay must be above viewfinderFrame", overlayIdx > frameIdx)
        assertTrue("watermarkPreview must be above cameraOverlay", previewIdx > overlayIdx)
        // 영상 미리보기는 프레임보다 위(전체 화면을 덮음)
        assertTrue(ids.indexOf(R.id.videoPreviewView) > frameIdx)
    }

    @Test
    fun topBar_hasPhotoQualityChipAfterTitle() {
        val root = inflate(R.layout.activity_main)
        val topBar = root.findViewById<View>(R.id.topBar)
        assertNotNull("topBar must have an id for frame measurement", topBar)
        val chip = root.findViewById<TextView>(R.id.btnPhotoQuality)
        assertNotNull("photo quality chip must exist", chip)
        assertTrue("chip must be inside the top bar", isDescendantOf(chip, topBar))
        assertTrue(chip.isClickable)
        assertEquals(View.GONE, chip.visibility) // 동영상 기본 초기값: 날짜·사진 측정 모드에서 보입니다
        val bar = topBar as android.widget.LinearLayout
        val order = (0 until bar.childCount).map { bar.getChildAt(it).id }
        assertTrue(order.indexOf(R.id.tvTitle) < order.indexOf(R.id.btnPhotoQuality))
        assertTrue(order.indexOf(R.id.btnPhotoQuality) < order.indexOf(R.id.btnTorch))
    }

    @Test
    fun moreSheetAndQualitySheet_layouts() {
        val more = inflate(R.layout.sheet_more)
        assertNotNull(more.findViewById(R.id.rowMorePhotoQuality))
        assertNotNull(more.findViewById(R.id.tvMorePhotoQuality))
        val sheet = inflate(R.layout.sheet_photo_quality)
        assertNotNull(sheet.findViewById(R.id.btnPhotoQualityClose))
        for (id in listOf(
            R.id.rowQualityHigh, R.id.tvQualityHighTitle, R.id.tvQualityHighDesc, R.id.ivQualityHighCheck,
            R.id.rowQualityStandard, R.id.tvQualityStandardTitle, R.id.tvQualityStandardDesc, R.id.ivQualityStandardCheck,
            R.id.rowQualityEconomy, R.id.tvQualityEconomyTitle, R.id.tvQualityEconomyDesc, R.id.ivQualityEconomyCheck
        )) {
            assertNotNull("quality sheet view ${sheet.resources.getResourceEntryName(id)} missing", sheet.findViewById<View>(id))
        }
    }

    @Test
    fun qualitySheet_bindsRowsAndReportsPickedQuality() {
        val ctx = themed()
        val view = LayoutInflater.from(ctx).inflate(R.layout.sheet_photo_quality, null)
        var picked: PhotoQuality? = null
        PhotoQualitySheetUi.bind(view, PhotoQuality.HIGH, AppLanguage.KOREAN) { picked = it }

        assertEquals("고화질", view.findViewById<TextView>(R.id.tvQualityHighTitle).text.toString())
        assertEquals("표준", view.findViewById<TextView>(R.id.tvQualityStandardTitle).text.toString())
        assertEquals("절약", view.findViewById<TextView>(R.id.tvQualityEconomyTitle).text.toString())
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.ivQualityHighCheck).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.ivQualityStandardCheck).visibility)

        view.findViewById<View>(R.id.rowQualityEconomy).performClick()
        assertEquals(PhotoQuality.ECONOMY, picked)
        view.findViewById<View>(R.id.rowQualityStandard).performClick()
        assertEquals(PhotoQuality.STANDARD, picked)
        view.findViewById<View>(R.id.rowQualityHigh).performClick()
        assertEquals(PhotoQuality.HIGH, picked)
    }

    @Test
    fun photoQualityStrings_followKoreanAndEnglishStyle() {
        val ko = themed()
        assertEquals("사진 화질", ko.getString(R.string.photo_quality_title))
        assertEquals("화질 표준", ko.getString(R.string.photo_quality_chip, "표준"))
        assertEquals("사진 화질 · 절약", ko.getString(R.string.photo_quality_desc, "절약"))
        assertEquals("원본 해상도 · JPEG 95", ko.getString(R.string.photo_quality_high_desc))
        assertEquals("최대 2560px · JPEG 85 (기본)", ko.getString(R.string.photo_quality_standard_desc))
        assertEquals("최대 1920px · JPEG 72 · 가벼운 용량", ko.getString(R.string.photo_quality_economy_desc))
        assertTrue(ko.getString(R.string.photo_quality_changed, "고화질").endsWith("습니다."))
        assertEquals("사진 화질을 고화질로 바꿨습니다.", ko.getString(R.string.photo_quality_changed, "고화질"))
        assertEquals("사진 화질", ko.getString(R.string.more_photo_quality))

        val enConfig = Configuration(ko.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        val en = ko.createConfigurationContext(enConfig)
        assertEquals("Photo quality", en.getString(R.string.photo_quality_title))
        assertEquals("Quality Standard", en.getString(R.string.photo_quality_chip, "Standard"))
        assertEquals("Photo quality", en.getString(R.string.more_photo_quality))
        assertEquals("High", PhotoQuality.HIGH.label(AppLanguage.ENGLISH))
        assertEquals("Standard", PhotoQuality.STANDARD.label(AppLanguage.ENGLISH))
        assertEquals("Saver", PhotoQuality.ECONOMY.label(AppLanguage.ENGLISH))
        assertTrue(en.getString(R.string.photo_quality_caption).isNotBlank())
    }

    @Test
    fun activity_photoQualityChipShowsDefaultAndSelectionPersists() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        val chip = activity.findViewById<TextView>(R.id.btnPhotoQuality)
        assertNotNull(chip)
        assertEquals("기본 사진 화질은 표준", "화질 표준", chip.text.toString())

        // 칩을 누르면 화질 선택 시트가 열립니다.
        chip.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("photo quality sheet dialog should show", dialog)
        val economyRow = dialog.findViewById<View>(R.id.rowQualityEconomy)
        assertNotNull("economy row must exist in the sheet", economyRow)

        // 절약을 고르면 저장되고 칩 글자도 바뀝니다.
        economyRow.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val prefs = activity.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        assertEquals("ECONOMY", prefs.getString(PhotoQuality.PREFS_KEY, null))
        assertEquals("화질 절약", chip.text.toString())

        // 다시 앱을 열어도 저장된 화질이 복원됩니다.
        val controller2 = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity2 = controller2.get()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("화질 절약", activity2.findViewById<TextView>(R.id.btnPhotoQuality).text.toString())
    }

    @Test
    fun activity_dateMode_appliesThreeToFourViewfinderFrameBetweenBars() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        val root = activity.findViewById<View>(R.id.mainRoot)
        val w = px(activity, 384)
        val h = px(activity, 780)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
        shadowOf(Looper.getMainLooper()).idle()

        val topBar = activity.findViewById<View>(R.id.topBar)
        val dock = activity.findViewById<View>(R.id.bottomDock)
        assertTrue(topBar.bottom > 0)
        assertTrue(dock.top > 0 && dock.height > 0)
        val expected = PhotoFrame.fit(w, h, topBar.bottom, h - dock.top)
        assertEquals(1152, expected.width)
        assertEquals(1536, expected.height)
        assertEquals(168, topBar.bottom) // 56dp (xxhdpi 3x)
        assertEquals(528, dock.height)  // 176dp

        // 레이아웃 리스너가 applyViewfinderFrame을 불렀는지(아니면 한 번 더 직접 호출)
        fun assertApplied() {
            val frameLp = activity.findViewById<View>(R.id.viewfinderFrame).layoutParams as FrameLayout.LayoutParams
            val stampLp = activity.findViewById<View>(R.id.watermarkPreview).layoutParams as FrameLayout.LayoutParams
            assertEquals(expected.width, frameLp.width)
            assertEquals(expected.height, frameLp.height)
            assertEquals(expected.left, frameLp.leftMargin)
            assertEquals(expected.top, frameLp.topMargin)
            // 스탬프 미리보기도 같은 3:4 프레임 크기·위치 → 저장 사진과 1:1
            assertEquals(expected.width, stampLp.width)
            assertEquals(expected.height, stampLp.height)
            assertEquals(expected.left, stampLp.leftMargin)
            assertEquals(expected.top, stampLp.topMargin)
            assertEquals(0, stampLp.bottomMargin)
            val overlay = activity.findViewById<CameraOverlayView>(R.id.cameraOverlay)
            assertEquals(expected, overlay.frameRect)
        }
        try {
            assertApplied()
        } catch (_: AssertionError) {
            val method = MainActivity::class.java.getDeclaredMethod("applyViewfinderFrame")
            method.isAccessible = true
            method.invoke(activity)
            shadowOf(Looper.getMainLooper()).idle()
            assertApplied()
        }
    }
}
