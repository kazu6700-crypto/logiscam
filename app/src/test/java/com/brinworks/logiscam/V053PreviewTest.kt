package com.brinworks.logiscam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AddressFormat
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.ClockSource
import com.brinworks.logiscam.core.PhotoFrame
import com.brinworks.logiscam.core.PhotoQuality
import com.brinworks.logiscam.core.StampSize
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.ui.CameraOverlayView
import com.brinworks.logiscam.ui.PhotoQualitySheetUi
import com.brinworks.logiscam.ui.WatermarkPreviewView
import com.brinworks.logiscam.util.CapturedJpeg
import com.brinworks.logiscam.util.PhotoEncoder
import com.brinworks.logiscam.util.WatermarkRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
 * v0.5.3 Robolectric NATIVE 렌더링 미리보기(시각 검수용 PNG, `app/build/v053_evidence/`).
 *
 * ① `v053_01_preview_frame.png` — 날짜 모드 화면: 저장 사진과 같은 3:4 뷰파인더 프레임 안에 스탬프 미리보기·상단 화질 칩(표준)
 * ② `v053_02_saved_photo_dorip.png` — 저장 사진(1368×1824) 합성: `경기도 이천시 백사면 도립리` 주소 표시
 * ③ `v053_03_compare_preview_saved.png` — 왼쪽 뷰파인더 프레임 vs 오른쪽 저장 사진 나란히 비교
 * ④ `v053_04_photo_quality_sheet_standard.png` — 사진 화질 선택 시트(표준 선택)
 * ⑤ `v053_05_photo_quality_sheet_economy.png` — 사진 화질 선택 시트(절약 선택)
 * ⑥ `v053_06_preview_high_quality_chip.png` — 고화질을 고른 날짜 모드 화면(상단 칩 `화질 고화질`)
 *
 * 핵심 검증: 뷰파인더 프레임에 그린 스탬프와 저장 사진에 구운 스탬프의 **프레임 기준 정규화 좌표·비율**이 1:1 (±1%)로 같습니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V053PreviewTest {

    private val evidenceDir = File("build/v053_evidence")
    private val seoul = ZoneId.of("Asia/Seoul")
    private val baseMillis = ZonedDateTime.of(2026, 12, 29, 18, 18, 0, 0, seoul).toInstant().toEpochMilli()

    /** 실측 형태의 주소: 구성 요소에는 백사면까지, 리는 주소 한 줄에만 있는 경우 */
    private val doripAddress: String = AddressFormat.shortAddress(
        AddressFormat.Parts(
            adminArea = "경기도",
            locality = "이천시",
            subLocality = "백사면",
            thoroughfare = "이여로",
            addressLine = "대한민국 경기도 이천시 백사면 도립리 93"
        ),
        AppLanguage.KOREAN
    )!!

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun px(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()

    private fun savePng(name: String, bitmap: Bitmap) {
        evidenceDir.mkdirs()
        FileOutputStream(File(evidenceDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun sampleData(address: String = doripAddress): WatermarkData = WatermarkData(
        template = WatermarkTemplate.INBOUND_CHECK,
        capturedAtMillis = baseMillis,
        zone = seoul,
        siteName = "이천 보세창고 A동",
        memo = "입구 검수 완료",
        hasLogo = false,
        timeSource = ClockSource.ANDROID_NETWORK,
        wallClockChanged = false,
        deviceClockDisagrees = false,
        stampSize = StampSize.DEFAULT,
        address = address,
        latitude = null,
        longitude = null
    )

    private fun measureLayout(root: View, w: Int, h: Int) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
    }

    private fun measureSheet(root: View, w: Int, maxH: Int) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST)
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
    }

    /** 카메라가 비추는 장면 흉내(창고·상자). 스탬프 파란 막대 색(#4D9BFF)과 겹치지 않는 색만 씁니다. */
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

    // ---------------------------------------------------------------- 스탬프 좌표 비교용 측정

    private data class Box(val left: Float, val top: Float, val width: Float, val height: Float)

    /**
     * 프레임(원점 origin, 크기 region) 안에서 스탬프 파란 세로바(#4D9BFF)의 정규화 경계 상자를 찾습니다.
     * 스탬프는 왼쪽 아래에 있으므로 왼쪽 60%·아래 40% 안만 찾습니다(오른쪽 줌 칩의 파란 선택 원 등과 구분).
     */
    private fun findBlueBar(bitmap: Bitmap, originX: Int, originY: Int, regionW: Int, regionH: Int): Box? {
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        val startY = originY + (regionH * 0.60f).toInt()
        val endX = originX + (regionW * 0.60f).toInt()
        for (y in startY until originY + regionH) {
            for (x in originX until endX) {
                val c = bitmap.getPixel(x, y)
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (r in 60..95 && g in 140..172 && b >= 240) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return null
        return Box(
            left = (minX - originX).toFloat() / regionW,
            top = (minY - originY).toFloat() / regionH,
            width = (maxX - minX + 1).toFloat() / regionW,
            height = (maxY - minY + 1).toFloat() / regionH
        )
    }

    /** 프레임 아래쪽 주소 줄 자리(맨 아래 3~10% H)에 밝은 글자가 있는지, 왼쪽 시작 위치 비율을 돌려줍니다. */
    private fun addressLineLeftRatio(bitmap: Bitmap, originX: Int, originY: Int, regionW: Int, regionH: Int): Float? {
        var minX = Int.MAX_VALUE
        var count = 0
        val fromY = originY + (regionH * 0.90f).toInt()
        val toY = originY + (regionH * 0.97f).toInt()
        for (y in fromY until min(toY, originY + regionH)) {
            for (x in originX until originX + regionW) {
                val c = bitmap.getPixel(x, y)
                if (Color.red(c) > 210 && Color.green(c) > 215 && Color.blue(c) > 220) {
                    count++
                    if (x < minX) minX = x
                }
            }
        }
        if (count < 50) return null
        return (minX - originX).toFloat() / regionW
    }

    private fun min(a: Int, b: Int): Int = if (a < b) a else b

    // ---------------------------------------------------------------- ① 날짜 모드 화면(3:4 뷰파인더 프레임)

    private fun buildDateScreen(
        w: Int,
        h: Int,
        qualityLabel: String,
        data: WatermarkData
    ): Pair<Bitmap, PhotoFrame.Rect> {
        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_main, null)
        root.setBackgroundColor(Color.TRANSPARENT)
        measureLayout(root, w, h)

        val topBar = root.findViewById<View>(R.id.topBar)
        val dock = root.findViewById<View>(R.id.bottomDock)
        assertTrue("top bar must be laid out", topBar.bottom > 0)
        assertTrue("bottom dock must be laid out", dock.top > 0 && dock.height > 0)
        // MainActivity.applyViewfinderFrame 과 같은 규칙
        val frame = PhotoFrame.fit(w, h, topBar.bottom, h - dock.top)

        root.findViewById<View>(R.id.permCard).visibility = View.GONE
        root.findViewById<View>(R.id.tvWarnPill).visibility = View.GONE
        root.findViewById<View>(R.id.tvPhotoGuidePill).visibility = View.GONE
        root.findViewById<View>(R.id.btnCountBadge).visibility = View.GONE
        root.findViewById<View>(R.id.btnVideoQuality).visibility = View.GONE
        root.findViewById<View>(R.id.tvRecElapsed).visibility = View.GONE
        root.findViewById<View>(R.id.tvPhotoHint).visibility = View.GONE
        root.findViewById<View>(R.id.btnVideoShutter).visibility = View.GONE
        root.findViewById<View>(R.id.btnVideoPause).visibility = View.GONE

        val frameView = root.findViewById<FrameLayout>(R.id.viewfinderFrame)
        frameView.setBackgroundColor(Color.TRANSPARENT) // 카메라 장면을 뒤에 직접 그려 넣습니다
        root.findViewById<View>(R.id.previewView).visibility = View.INVISIBLE
        val flp = frameView.layoutParams as FrameLayout.LayoutParams
        flp.width = frame.width
        flp.height = frame.height
        flp.leftMargin = frame.left
        flp.topMargin = frame.top
        flp.gravity = Gravity.TOP or Gravity.START
        frameView.layoutParams = flp

        val overlay = root.findViewById<CameraOverlayView>(R.id.cameraOverlay)
        overlay.visibility = View.VISIBLE
        overlay.frameRect = frame
        overlay.photoMode = false
        overlay.showGrid = false
        overlay.levelVisible = false

        val watermarkPreview = root.findViewById<WatermarkPreviewView>(R.id.watermarkPreview)
        watermarkPreview.visibility = View.VISIBLE
        watermarkPreview.show(data, AppLanguage.KOREAN)
        val wlp = watermarkPreview.layoutParams as FrameLayout.LayoutParams
        wlp.width = frame.width
        wlp.height = frame.height
        wlp.leftMargin = frame.left
        wlp.topMargin = frame.top
        wlp.bottomMargin = 0
        wlp.gravity = Gravity.TOP or Gravity.START
        watermarkPreview.layoutParams = wlp

        // 상단 화질 칩(현재 화질)
        val chip = root.findViewById<TextView>(R.id.btnPhotoQuality)
        chip.visibility = View.VISIBLE
        chip.text = ctx.getString(R.string.photo_quality_chip, qualityLabel)

        // 모드 세그먼트: 날짜 선택
        val dateTab = root.findViewById<TextView>(R.id.btnModeDate)
        dateTab.setBackgroundResource(R.drawable.bg_segment_active)
        dateTab.setTextColor(Color.WHITE)

        // 오른쪽 줌 스택(1x 선택)
        root.findViewById<View>(R.id.rightStack).visibility = View.VISIBLE
        root.findViewById<LinearLayout>(R.id.zoomBar).visibility = View.VISIBLE
        for ((id, label) in listOf(R.id.btnZoom3 to "3x", R.id.btnZoom2 to "2x", R.id.btnZoom1 to "1x", R.id.btnZoom06 to "0.6x")) {
            val button = root.findViewById<TextView>(id)
            button.visibility = View.VISIBLE
            button.text = label
            button.setBackgroundResource(if (id == R.id.btnZoom1) R.drawable.bg_zoom_chip_active else R.drawable.bg_glass_circle)
        }
        root.findViewById<View>(R.id.tvZoomReadout).visibility = View.GONE

        // 프레임 크기가 정해진 뒤 한 번 더 레이아웃
        measureLayout(root, w, h)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF0B1220.toInt())
        val scene = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
        drawCameraScene(Canvas(scene), frame.width, frame.height)
        canvas.drawBitmap(scene, frame.left.toFloat(), frame.top.toFloat(), null)
        scene.recycle()
        root.draw(canvas)
        return out to frame
    }

    @Test
    fun previewFrameStampMatchesSavedPhotoStamp_oneToOne() {
        val ctx = themed()
        val w = px(ctx, 384)
        val h = px(ctx, 780) // xxhdpi: 1152×2340
        val data = sampleData()
        assertEquals("경기도 이천시 백사면 도립리", doripAddress)

        // ① 날짜 모드 화면(프리뷰) — 3:4 프레임
        val (screen, frame) = buildDateScreen(w, h, PhotoQuality.STANDARD.label(AppLanguage.KOREAN), data)
        savePng("v053_01_preview_frame.png", screen)

        assertEquals(0.75f, frame.aspectRatio, 0.002f)
        assertTrue("frame must sit below the top bar", frame.top >= px(ctx, 56))
        assertTrue("frame must stay above the bottom dock", frame.bottom <= h - px(ctx, 170))
        // 표준 화질 화면의 상단 칩
        val chipText = themed().getString(R.string.photo_quality_chip, "표준")
        assertEquals("화질 표준", chipText)

        // ② 저장 사진 합성(1368×1824 — 실기기 저장 크기와 같은 3:4)
        val savedW = 1368
        val savedH = 1824
        val base = Bitmap.createBitmap(savedW, savedH, Bitmap.Config.ARGB_8888)
        drawCameraScene(Canvas(base), savedW, savedH)
        val saved = WatermarkRenderer.render(base, data, AppLanguage.KOREAN)
        base.recycle()
        savePng("v053_02_saved_photo_dorip.png", saved)

        // ③ 정규화 좌표 비교: 프리뷰(프레임 기준) vs 저장 사진(사진 기준)
        val previewBar = findBlueBar(screen, frame.left, frame.top, frame.width, frame.height)
        val savedBar = findBlueBar(saved, 0, 0, savedW, savedH)
        assertNotNull("blue bar must be drawn on the preview frame", previewBar)
        assertNotNull("blue bar must be drawn on the saved photo", savedBar)
        val p = previewBar!!
        val s = savedBar!!

        assertEquals("bar left ratio (3.5% W)", s.left, p.left, 0.004f)
        assertEquals("bar top ratio (frame H)", s.top, p.top, 0.006f)
        assertEquals("bar width ratio (0.5% W)", s.width, p.width, 0.004f)
        assertEquals("bar height ratio (frame H)", s.height, p.height, 0.012f)
        // 위치 자체가 기대값 근처인지(파란 막대는 왼쪽 3.5% 여백 뒤, 아래쪽 25% 안)
        assertTrue("bar should be inside the bottom-left area but was ${p.left},${p.top}", p.left < 0.6f && p.top > 0.70f)

        // 주소 줄(도립리까지)이 프리뷰·저장 사진 모두 맨 아래 같은 자리에 있음
        val previewAddrLeft = addressLineLeftRatio(screen, frame.left, frame.top, frame.width, frame.height)
        val savedAddrLeft = addressLineLeftRatio(saved, 0, 0, savedW, savedH)
        assertNotNull("address line must show in the preview frame (도립리)", previewAddrLeft)
        assertNotNull("address line must show in the saved photo (도립리)", savedAddrLeft)
        assertEquals("address left margin ratio (3.5% W)", savedAddrLeft!!, previewAddrLeft!!, 0.01f)

        // ④ 나란히 비교 PNG: 왼쪽 프리뷰 프레임, 오른쪽 저장 사진
        val panelH = 900
        val panelW = (panelH * 0.75f).toInt()
        val labelH = 70
        val gap = 18
        val compare = Bitmap.createBitmap(panelW * 2 + gap, panelH + labelH, Bitmap.Config.ARGB_8888)
        val cc = Canvas(compare)
        cc.drawColor(0xFF0B1220.toInt())
        val previewCrop = Bitmap.createBitmap(screen, frame.left, frame.top, frame.width, frame.height)
        cc.drawBitmap(Bitmap.createScaledBitmap(previewCrop, panelW, panelH, true), 0f, labelH.toFloat(), null)
        cc.drawBitmap(Bitmap.createScaledBitmap(saved, panelW, panelH, true), (panelW + gap).toFloat(), labelH.toFloat(), null)
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF5F8FC.toInt()
            textSize = 30f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        cc.drawText("뷰파인더 프레임 3:4 (${frame.width}×${frame.height})", 8f, 46f, labelPaint)
        cc.drawText("저장 사진 3:4 (${savedW}×${savedH})", (panelW + gap + 8).toFloat(), 46f, labelPaint)
        savePng("v053_03_compare_preview_saved.png", compare)

        previewCrop.recycle()
        compare.recycle()
        screen.recycle()
        saved.recycle()
    }

    @Test
    fun previewScreenWithHighQualityChip() {
        val ctx = themed()
        val w = px(ctx, 384)
        val h = px(ctx, 780)
        val (screen, _) = buildDateScreen(w, h, PhotoQuality.HIGH.label(AppLanguage.KOREAN), sampleData())
        savePng("v053_06_preview_high_quality_chip.png", screen)
        screen.recycle()
    }

    // ---------------------------------------------------------------- ④⑤ 사진 화질 선택 시트

    private fun renderQualitySheet(selected: PhotoQuality): Bitmap {
        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(R.layout.sheet_photo_quality, null)
        PhotoQualitySheetUi.bind(root, selected, AppLanguage.KOREAN) { }
        val w = px(ctx, 384)
        measureSheet(root, w, px(ctx, 600))
        assertTrue("sheet must have height", root.measuredHeight > px(ctx, 200))
        val out = Bitmap.createBitmap(w, root.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF0B1220.toInt())
        root.draw(canvas)
        return out
    }

    @Test
    fun renderPhotoQualitySheet_standardSelected() {
        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(R.layout.sheet_photo_quality, null)
        PhotoQualitySheetUi.bind(root, PhotoQuality.STANDARD, AppLanguage.KOREAN) { }
        assertEquals("고화질", root.findViewById<TextView>(R.id.tvQualityHighTitle).text.toString())
        assertEquals("표준", root.findViewById<TextView>(R.id.tvQualityStandardTitle).text.toString())
        assertEquals("절약", root.findViewById<TextView>(R.id.tvQualityEconomyTitle).text.toString())
        assertEquals("원본 해상도 · JPEG 95", root.findViewById<TextView>(R.id.tvQualityHighDesc).text.toString())
        assertEquals("최대 2560px · JPEG 85 (기본)", root.findViewById<TextView>(R.id.tvQualityStandardDesc).text.toString())
        assertEquals("최대 1920px · JPEG 72 · 가벼운 용량", root.findViewById<TextView>(R.id.tvQualityEconomyDesc).text.toString())
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.ivQualityStandardCheck).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.ivQualityHighCheck).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.ivQualityEconomyCheck).visibility)

        val bitmap = renderQualitySheet(PhotoQuality.STANDARD)
        savePng("v053_04_photo_quality_sheet_standard.png", bitmap)
        bitmap.recycle()
    }

    @Test
    fun renderPhotoQualitySheet_economySelected() {
        val bitmap = renderQualitySheet(PhotoQuality.ECONOMY)
        savePng("v053_05_photo_quality_sheet_economy.png", bitmap)
        bitmap.recycle()
    }

    // ---------------------------------------------------------------- 사진 화질 → 실제 저장 처리

    @Test
    fun photoEncoder_appliesResolutionCapAndJpegQuality() {
        // 2400×1800: 표준(상한 2560)은 그대로, 절약(상한 1920)은 1920×1440으로 줄임
        val source = Bitmap.createBitmap(2400, 1800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source)
        drawCameraScene(canvas, 2400, 1800)
        // 잡음 같은 색 변화를 조금 넣어 JPEG 품질 차이가 파일 크기에 드러나게 합니다.
        val dots = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 400) {
            dots.color = 0xFF000000.toInt() or ((i * 2654435761L).toInt() and 0x00FFFFFF)
            canvas.drawRect((i * 37 % 2300).toFloat(), (i * 53 % 1700).toFloat(), (i * 37 % 2300) + 24f, (i * 53 % 1700) + 24f, dots)
        }

        val standardSame = com.brinworks.logiscam.util.PhotoEncoder.scaleIfNeeded(source, PhotoQuality.STANDARD)
        assertTrue("standard cap 2560 keeps 2400×1800 as-is", standardSame === source)

        val economy = com.brinworks.logiscam.util.PhotoEncoder.scaleIfNeeded(source, PhotoQuality.ECONOMY)
        assertTrue("economy must scale down", economy !== source)
        assertEquals(1920, economy.width)
        assertEquals(1440, economy.height)

        val highBytes = com.brinworks.logiscam.util.PhotoEncoder.encodeJpeg(source, PhotoQuality.HIGH)
        val standardBytes = com.brinworks.logiscam.util.PhotoEncoder.encodeJpeg(source, PhotoQuality.STANDARD)
        val economyBytes = com.brinworks.logiscam.util.PhotoEncoder.encodeJpeg(economy, PhotoQuality.ECONOMY)
        assertTrue("high JPEG 95 must be larger than standard JPEG 85 (${highBytes.size} vs ${standardBytes.size})", highBytes.size > standardBytes.size)
        assertTrue("economy (1920 cap + JPEG 72) must be much smaller (${economyBytes.size} vs ${highBytes.size})", economyBytes.size < highBytes.size / 2)
        // 디코딩 크기 확인: 절약 저장본은 장축 1920
        val decoded = android.graphics.BitmapFactory.decodeByteArray(economyBytes, 0, economyBytes.size)
        assertNotNull(decoded)
        assertEquals(1920, maxOf(decoded!!.width, decoded.height))
        decoded.recycle()

        // 고화질 원본은 카메라 JPEG 바이트를 그대로 보존
        val fakeCamera = CapturedJpeg(byteArrayOf(1, 2, 3, 4), 90)
        val preserved = com.brinworks.logiscam.util.PhotoEncoder.originalJpegBytes(fakeCamera.bytes, source, true, PhotoQuality.HIGH)
        assertTrue(preserved === fakeCamera.bytes)
        val reencoded = com.brinworks.logiscam.util.PhotoEncoder.originalJpegBytes(fakeCamera.bytes, economy, true, PhotoQuality.ECONOMY)
        assertTrue(reencoded !== fakeCamera.bytes && reencoded.isNotEmpty())

        economy.recycle()
        source.recycle()
    }
}
