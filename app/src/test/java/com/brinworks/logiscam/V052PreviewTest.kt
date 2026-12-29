package com.brinworks.logiscam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.ClockSource
import com.brinworks.logiscam.core.RecordingState
import com.brinworks.logiscam.core.StampSize
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.core.WatermarkTextureLayout
import com.brinworks.logiscam.ui.VideoControlsUi
import com.brinworks.logiscam.ui.WatermarkPreviewView
import com.brinworks.logiscam.util.VideoWatermarkTexture
import com.brinworks.logiscam.util.WatermarkRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * v0.5.2 Robolectric NATIVE 렌더링 미리보기(시각 검수용 PNG, `app/build/v052_evidence/`).
 *
 * ① `v052_01_stamp_address.png` — 스탬프: 초록색 시간 기준 줄이 없고 그 자리에 주소가 표시됨
 * ② `v052_02_export_sheet_clear.png` — 촬영 결과 시트: 헤더의 `목록 초기화` 버튼
 * ③ `v052_03_video_zoom06.png` — 동영상 모드: `0.6x / 1x / 2x / 3x` 줌 칩, 0.6x 선택 상태
 * ④ `v052_04_stamp_no_location.png` — 위치 권한 거부/오프라인: 초록 줄 없이 주소 줄만 비어 있음
 *    `v052_04b_stamp_coord_fallback.png` — 인터넷 없음: 위경도 폴백이 주소 자리에 표시됨
 * ⑤ `v052_05_export_empty_after_clear.png` — 목록 초기화 뒤 빈 상태(찍은 사진이 없습니다)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V052PreviewTest {

    private val evidenceDir = File("build/v052_evidence")
    private val seoul = ZoneId.of("Asia/Seoul")
    private val baseMillis = ZonedDateTime.of(2026, 12, 29, 11, 30, 0, 0, seoul).toInstant().toEpochMilli()
    private val address = "경기도 이천시 백사면 도림리"

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun px(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()

    private fun savePng(name: String, bitmap: Bitmap) {
        evidenceDir.mkdirs()
        FileOutputStream(File(evidenceDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun sampleData(
        epochMs: Long,
        address: String? = this.address,
        latitude: Double? = null,
        longitude: Double? = null,
        timeSource: ClockSource? = ClockSource.ANDROID_NETWORK
    ): WatermarkData = WatermarkData(
        template = WatermarkTemplate.INBOUND_CHECK,
        capturedAtMillis = epochMs,
        zone = seoul,
        siteName = "이천 보세창고 A동",
        memo = "입구 검수 완료",
        hasLogo = false,
        timeSource = timeSource,
        wallClockChanged = false,
        deviceClockDisagrees = false,
        stampSize = StampSize.DEFAULT,
        address = address,
        latitude = latitude,
        longitude = longitude
    )

    private fun measureLayout(root: View, w: Int, h: Int) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
    }

    /** 카메라가 비추는 창고 장면을 흉내 낸 배경입니다(배경에 초록색은 쓰지 않습니다 — 스탬프 초록 점 검출용). */
    private fun drawCameraScene(canvas: Canvas, w: Int, h: Int) {
        val bg = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, h.toFloat(),
                intArrayOf(0xFF27313F.toInt(), 0xFF3C4A5A.toInt(), 0xFF5A5F63.toInt()),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFDCE6F2.toInt() }
        canvas.drawRect(w * 0.12f, h * 0.07f, w * 0.42f, h * 0.09f, light)
        canvas.drawRect(w * 0.58f, h * 0.07f, w * 0.88f, h * 0.09f, light)
        val floor = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF69645F.toInt() }
        canvas.drawRect(0f, h * 0.55f, w.toFloat(), h.toFloat(), floor)
        val shelf = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF44566B.toInt() }
        canvas.drawRect(w * 0.05f, h * 0.26f, w * 0.95f, h * 0.30f, shelf)
        canvas.drawRect(w * 0.05f, h * 0.18f, w * 0.95f, h * 0.21f, shelf)
        drawBox(canvas, w * 0.08f, h * 0.36f, w * 0.42f, h * 0.63f, 0xFFC89B63.toInt(), 0xFF8A6A43.toInt(), "A-01")
        drawBox(canvas, w * 0.48f, h * 0.41f, w * 0.80f, h * 0.66f, 0xFFB88C58.toInt(), 0xFF7E6039.toInt(), "B-12")
        drawBox(canvas, w * 0.24f, h * 0.55f, w * 0.60f, h * 0.80f, 0xFFD2A76C.toInt(), 0xFF93714A.toInt(), "C-07")
    }

    private fun drawBox(
        canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float,
        face: Int, side: Int, label: String
    ) {
        val w = right - left
        val h = bottom - top
        val facePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = face }
        val sidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = side }
        canvas.drawRect(left, top, right - w * 0.18f, bottom, facePaint)
        canvas.drawRect(right - w * 0.18f, top + h * 0.08f, right, bottom, sidePaint)
        val tape = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE8D9BF.toInt() }
        canvas.drawRect(left + w * 0.26f, top, left + w * 0.32f, bottom, tape)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2A2118.toInt()
            textSize = h * 0.13f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        canvas.drawText(label, left + w * 0.42f, top + h * 0.24f, textPaint)
    }

    /** 예전 초록색 시간 기준 줄(#3DDC97)이 스탬프 영역에 남아 있는지 셉니다. */
    private fun countTrustGreenPixels(bitmap: Bitmap, top: Int): Int {
        var count = 0
        for (y in top until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val c = bitmap.getPixel(x, y)
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (g > 170 && g - r > 60 && g - b > 40) count++
            }
        }
        return count
    }

    private fun countWarmAmberPixels(bitmap: Bitmap, top: Int): Int {
        // 미검증(주황 #FFB547) 점도 없어야 합니다.
        var count = 0
        for (y in top until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val c = bitmap.getPixel(x, y)
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (r > 220 && g in 150..200 && b < 110) count++
            }
        }
        return count
    }

    // ---------------------------------------------------------------- ① 스탬프(주소)

    @Test
    fun renderStampWithAddress_hasNoGreenTimeLineAndShowsAddress() {
        val w = 1080
        val h = 1440
        val base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        drawCameraScene(Canvas(base), w, h)
        val stamped = WatermarkRenderer.render(base, sampleData(baseMillis), AppLanguage.KOREAN)
        base.recycle()
        savePng("v052_01_stamp_address.png", stamped)

        // 초록색(#3DDC97) 시간 기준 점·줄이 스탬프(아래 35%)에 없어야 합니다.
        val top = (h * 0.65f).toInt()
        assertEquals("green time-source dot/line must be gone", 0, countTrustGreenPixels(stamped, top))
        assertEquals("amber unverified dot must be gone", 0, countWarmAmberPixels(stamped, top))

        // 예전에는 초록 줄이 있던 맨 아래 자리에 흰빛 글자(주소)가 찍혀 있습니다.
        // 주소 줄 영역: 맨 아래 여백(3.5% H) 바로 위 ~ 약 6% H 사이에서 밝은 글자 픽셀이 있어야 합니다.
        var bright = 0
        val bottom = h - (h * 0.035f).toInt()
        for (y in (bottom - (h * 0.055f).toInt()) until bottom) {
            for (x in 0 until w) {
                val c = stamped.getPixel(x, y)
                if (Color.red(c) > 200 && Color.green(c) > 200 && Color.blue(c) > 200) bright++
            }
        }
        assertTrue("address line should draw bright text at the old trust-line spot (was $bright)", bright > 400)

        // 비율: 주소 글자 크기 3.0% W
        assertEquals(32.4f, com.brinworks.logiscam.core.WatermarkLayout.addressSize(1080f), 0.05f)
        stamped.recycle()
    }

    // ---------------------------------------------------------------- ④ 위치 없음 / 위경도 폴백

    @Test
    fun renderStampWithoutLocation_hasCleanEmptySlot_andCoordinateFallback() {
        val w = 1080
        val h = 1440
        val base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        drawCameraScene(Canvas(base), w, h)

        val noLocation = WatermarkRenderer.render(
            base,
            sampleData(baseMillis, address = null, latitude = null, longitude = null),
            AppLanguage.KOREAN
        )
        savePng("v052_04_stamp_no_location.png", noLocation)
        val top = (h * 0.65f).toInt()
        assertEquals(0, countTrustGreenPixels(noLocation, top))
        assertEquals(0, countWarmAmberPixels(noLocation, top))
        noLocation.recycle()

        val coord = WatermarkRenderer.render(
            base,
            sampleData(baseMillis, address = null, latitude = 37.40712, longitude = 127.53959),
            AppLanguage.KOREAN
        )
        savePng("v052_04b_stamp_coord_fallback.png", coord)
        assertEquals(0, countTrustGreenPixels(coord, top))
        coord.recycle()
        base.recycle()
    }

    // ---------------------------------------------------------------- ② 촬영 결과 시트 + 목록 초기화

    @Test
    fun renderExportSheetWithClearButton() {
        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(R.layout.sheet_export, null) as View
        val w = px(ctx, 384)
        val h = px(ctx, 760)
        // 첫 레이아웃을 한 번 거친 뒤(실제 시트처럼 보여 준 다음 갱신하는 순서) 스타일을 입힙니다.
        measureLayout(root, w, h)

        // 미리보기 사진(스탬프가 찍힌 장면)
        val stamp = buildStampBitmap(960, 1280)
        root.findViewById<ImageView>(R.id.ivSheetPreview).setImageBitmap(stamp)
        root.findViewById<TextView>(R.id.tvSheetCount).text = ctx.getString(R.string.sheet_selected_count, 2, 2)
        root.findViewById<TextView>(R.id.btnSelectToggle).text = ctx.getString(R.string.sheet_select_none)
        root.findViewById<TextView>(R.id.tvSheetPreviewTag).text = ctx.getString(R.string.sheet_preview_stamped)
        root.findViewById<TextView>(R.id.btnSheetClear).text = ctx.getString(R.string.sheet_clear)

        // 세그먼트: 워터마크본 선택
        val stampedBtn = root.findViewById<TextView>(R.id.btnPreviewStamped)
        stampedBtn.setBackgroundResource(R.drawable.bg_segment_active)
        stampedBtn.setTextColor(Color.WHITE)
        stampedBtn.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        stampedBtn.paint.color = stampedBtn.currentTextColor
        for (id in listOf(R.id.btnPreviewOriginal, R.id.btnBeforeAfter)) {
            val b = root.findViewById<TextView>(id)
            b.setTextColor(ContextCompat.getColor(ctx, R.color.text2))
            b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            b.paint.color = b.currentTextColor
        }

        // 썸네일 2장
        val strip = root.findViewById<LinearLayout>(R.id.shotStrip)
        val thumbSize = px(ctx, 64)
        for (i in 1..2) {
            val item = FrameLayout(ctx)
            item.layoutParams = LinearLayout.LayoutParams(thumbSize, thumbSize).apply { marginEnd = px(ctx, 8) }
            val iv = ImageView(ctx)
            iv.layoutParams = FrameLayout.LayoutParams(thumbSize, thumbSize)
            iv.scaleType = ImageView.ScaleType.CENTER_CROP
            iv.setImageBitmap(Bitmap.createScaledBitmap(stamp, thumbSize, thumbSize, true))
            iv.setBackgroundResource(R.drawable.bg_thumb_sel)
            item.addView(iv)
            val badge = TextView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(px(ctx, 18), px(ctx, 18), android.view.Gravity.END or android.view.Gravity.TOP)
                gravity = android.view.Gravity.CENTER
                includeFontPadding = false
                text = ctx.getString(R.string.shot_number, i)
                textSize = 10f
                setTextColor(Color.WHITE)
                setBackgroundResource(R.drawable.bg_count_circle)
            }
            item.addView(badge)
            strip.addView(item)
        }
        // 알림 영역(adSlotSheet)은 숨김 유지
        root.findViewById<View>(R.id.adSlotSheet).visibility = View.GONE

        val previewFrame = root.findViewById<View>(R.id.previewFrame)
        previewFrame.layoutParams = previewFrame.layoutParams.apply { height = px(ctx, 280) }
        measureLayout(root, w, h)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF0B1220.toInt())
        root.draw(canvas)
        savePng("v052_02_export_sheet_clear.png", out)

        val clear = root.findViewById<TextView>(R.id.btnSheetClear)
        assertEquals(View.VISIBLE, clear.visibility)
        assertEquals("목록 초기화", clear.text.toString())
        assertTrue("clear button must be laid out with size", clear.width > 0 && clear.height > 0)
        assertTrue("clear button must be inside sheet width", clear.right <= w)
        out.recycle()
    }

    private fun buildStampBitmap(w: Int, h: Int): Bitmap {
        val base = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        drawCameraScene(Canvas(base), w, h)
        val stamped = WatermarkRenderer.render(base, sampleData(baseMillis), AppLanguage.KOREAN)
        base.recycle()
        return stamped
    }

    // ---------------------------------------------------------------- ⑤ 초기화 후 빈 상태

    @Test
    fun renderEmptyStateAfterClear() {
        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(R.layout.sheet_empty, null)
        val w = px(ctx, 384)
        val h = px(ctx, 360)
        measureLayout(root, w, h)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF0B1220.toInt())
        root.draw(canvas)
        savePng("v052_05_export_empty_after_clear.png", out)
        assertEquals("찍은 사진이 없습니다", root.findViewById<TextView>(R.id.tvEmptyTitle).text.toString())
        assertEquals("촬영하면 이곳에서 저장하고 공유할 수 있습니다.", root.findViewById<TextView>(R.id.tvEmptyBody).text.toString())
        out.recycle()
    }

    // ---------------------------------------------------------------- ③ 동영상 모드 + 0.6x 칩

    private fun buildVideoScreen(state: VideoControlsUi.State, data: WatermarkData): Bitmap {
        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_main, null)
        root.setBackgroundColor(Color.TRANSPARENT)
        val w = px(ctx, 384)
        val h = px(ctx, 780)
        measureLayout(root, w, h)

        root.findViewById<View>(R.id.previewView).visibility = View.GONE
        root.findViewById<View>(R.id.videoPreviewView).visibility = View.INVISIBLE
        root.findViewById<View>(R.id.cameraOverlay).visibility = View.VISIBLE
        root.findViewById<View>(R.id.permCard).visibility = View.GONE
        root.findViewById<View>(R.id.tvPhotoGuidePill).visibility = View.GONE
        root.findViewById<View>(R.id.tvWarnPill).visibility = View.GONE
        root.findViewById<View>(R.id.btnCountBadge).visibility = View.GONE
        root.findViewById<View>(R.id.tvPhotoHint).visibility = View.GONE
        root.findViewById<View>(R.id.rightStack).visibility = View.VISIBLE

        val dockColor = ContextCompat.getColor(ctx, R.color.dock_label)
        val videoTab = root.findViewById<TextView>(R.id.btnModeVideo)
        videoTab.setBackgroundResource(R.drawable.bg_segment_active)
        videoTab.setTextColor(Color.WHITE)
        videoTab.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        videoTab.paint.color = videoTab.currentTextColor
        for (id in listOf(R.id.btnModeDate, R.id.btnModePhoto, R.id.btnModeAr)) {
            val tab = root.findViewById<TextView>(id)
            tab.background = null
            tab.setTextColor(dockColor)
            tab.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            tab.paint.color = tab.currentTextColor
        }

        // v0.5.2 오른쪽 줌 스택: 0.6x 가 보이고 선택(초광각), 1x·2x·3x 도 표시
        root.findViewById<LinearLayout>(R.id.zoomBar).visibility = View.VISIBLE
        for ((id, label) in listOf(R.id.btnZoom3 to "3x", R.id.btnZoom2 to "2x", R.id.btnZoom1 to "1x", R.id.btnZoom06 to "0.6x")) {
            val button = root.findViewById<TextView>(id)
            button.visibility = View.VISIBLE
            button.text = label
            if (id == R.id.btnZoom06) {
                button.setBackgroundResource(R.drawable.bg_zoom_chip_active)
                button.setTextColor(Color.WHITE)
                button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            } else {
                button.setBackgroundResource(R.drawable.bg_glass_circle)
                button.setTextColor(Color.WHITE)
                button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
            button.paint.color = button.currentTextColor
        }
        root.findViewById<View>(R.id.tvZoomReadout).visibility = View.GONE

        val watermarkPreview = root.findViewById<WatermarkPreviewView>(R.id.watermarkPreview)
        watermarkPreview.visibility = View.VISIBLE
        watermarkPreview.show(data, AppLanguage.KOREAN)
        val dock = root.findViewById<View>(R.id.bottomDock)
        val lp = watermarkPreview.layoutParams as FrameLayout.LayoutParams
        lp.bottomMargin = dock.height
        watermarkPreview.layoutParams = lp

        VideoControlsUi.bind(
            state = state,
            btnVideoShutter = root.findViewById(R.id.btnVideoShutter),
            btnVideoPause = root.findViewById(R.id.btnVideoPause),
            ivVideoPauseIcon = root.findViewById(R.id.ivVideoPauseIcon),
            tvVideoPauseLabel = root.findViewById(R.id.tvVideoPauseLabel),
            tvRecElapsed = root.findViewById(R.id.tvRecElapsed),
            btnVideoQuality = root.findViewById(R.id.btnVideoQuality),
            btnStamp = root.findViewById(R.id.btnStamp),
            btnQuickStamp = root.findViewById(R.id.btnQuickStamp)
        )
        measureLayout(root, w, h)

        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawCameraScene(canvas, w, h)
        root.draw(canvas)
        return bitmap
    }

    @Test
    fun renderVideoModeWith06ZoomChipSelected() {
        val state = VideoControlsUi.State(
            isVideo = true, hasCameraPermission = true, videoConnected = true, videoStarting = false,
            videoBusy = false, recordingState = RecordingState.IDLE, qualityLabel = "720P", elapsedMs = 0L
        )
        val screen = buildVideoScreen(state, sampleData(baseMillis))
        savePng("v052_03_video_zoom06.png", screen)

        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_main, null)
        val bar = root.findViewById<LinearLayout>(R.id.zoomBar)
        val order = (0 until bar.childCount).map { bar.getChildAt(it).id }
        // 위에서 아래: 3x → 2x → 1x → 0.6x (기존 순서 유지)
        assertTrue(order.indexOf(R.id.btnZoom3) < order.indexOf(R.id.btnZoom2))
        assertTrue(order.indexOf(R.id.btnZoom2) < order.indexOf(R.id.btnZoom1))
        assertTrue(order.indexOf(R.id.btnZoom1) < order.indexOf(R.id.btnZoom06))
        screen.recycle()
    }

    // ---------------------------------------------------------------- 동영상 프레임 스탬프 텍스처에도 주소

    @Test
    fun videoWatermarkTexture_carriesAddressLine() {
        val frameW = 720
        val frameH = 1280
        val texture = VideoWatermarkTexture.render(frameW, frameH, sampleData(baseMillis), AppLanguage.KOREAN)
        assertTrue(texture != null)
        val tex = texture!!
        assertEquals(frameW, tex.width)
        assertEquals(WatermarkTextureLayout.textureHeight(frameW, frameH), tex.height)
        // 텍스처 맨 아래(주소 줄 자리)에 흰빛 글자가 있어야 합니다.
        var bright = 0
        for (y in (tex.height - (tex.height * 0.14f).toInt()) until tex.height) {
            for (x in 0 until tex.width) {
                val c = tex.getPixel(x, y)
                if (Color.alpha(c) > 200 && Color.red(c) > 200 && Color.green(c) > 200 && Color.blue(c) > 200) bright++
            }
        }
        assertTrue("address line should be drawn in the video watermark texture (was $bright)", bright > 200)
        // 초록색 점은 없어야 합니다.
        assertEquals(0, countTrustGreenPixels(tex, tex.height / 2))
        tex.recycle()
    }
}
