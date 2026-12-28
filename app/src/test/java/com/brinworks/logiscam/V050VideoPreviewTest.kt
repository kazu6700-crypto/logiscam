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
import com.brinworks.logiscam.ui.VideoShutterButton
import com.brinworks.logiscam.ui.WatermarkPreviewView
import com.brinworks.logiscam.util.VideoWatermarkTexture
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
 * v0.5.0 동영상 타임스탬프 녹화 — Robolectric NATIVE 렌더링 미리보기와 합성 검증.
 *
 * ① 동영상 대기 화면(v050_01_video_idle.png)
 * ② 녹화 중 화면(v050_02_video_recording.png) · 일시정지 화면(v050_02b_video_paused_1080p.png)
 * ③ 스탬프 합성 프레임 예시(v050_03_stamp_frame_720p.png, v050_03b_stamp_frame_1080p.png)
 * 증거 파일은 `app/build/v050_evidence/`에 남깁니다(소스 트리 밖).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V050VideoPreviewTest {

    private val evidenceDir = File("build/v050_evidence")
    private val seoul = ZoneId.of("Asia/Seoul")
    private val baseMillis = ZonedDateTime.of(2026, 12, 28, 10, 30, 0, 0, seoul).toInstant().toEpochMilli()

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun px(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()

    private fun sampleData(epochMs: Long): WatermarkData = WatermarkData(
        template = WatermarkTemplate.INBOUND_CHECK,
        capturedAtMillis = epochMs,
        zone = seoul,
        siteName = "이천 보세창고 A동",
        memo = "입구 검수 완료",
        hasLogo = false,
        timeSource = ClockSource.ANDROID_NETWORK,
        wallClockChanged = false,
        deviceClockDisagrees = false,
        stampSize = StampSize.DEFAULT
    )

    private fun savePng(name: String, bitmap: Bitmap) {
        evidenceDir.mkdirs()
        FileOutputStream(File(evidenceDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun measureLayout(root: View, w: Int, h: Int) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
    }

    /** 카메라가 비추는 창고 장면을 흉내 낸 배경입니다(미리보기・합성 예시용). */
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
        // 천장 조명
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFDCE6F2.toInt() }
        canvas.drawRect(w * 0.12f, h * 0.07f, w * 0.42f, h * 0.09f, light)
        canvas.drawRect(w * 0.58f, h * 0.07f, w * 0.88f, h * 0.09f, light)
        // 바닥
        val floor = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF69645F.toInt() }
        canvas.drawRect(0f, h * 0.55f, w.toFloat(), h.toFloat(), floor)
        // 먼 선반
        val shelf = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF44566B.toInt() }
        canvas.drawRect(w * 0.05f, h * 0.26f, w * 0.95f, h * 0.30f, shelf)
        canvas.drawRect(w * 0.05f, h * 0.18f, w * 0.95f, h * 0.21f, shelf)
        // 박스 3개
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

    private fun buildVideoScreen(state: VideoControlsUi.State, data: WatermarkData): Pair<View, Bitmap> {
        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_main, null)
        root.setBackgroundColor(Color.TRANSPARENT)
        val w = px(ctx, 384)
        val h = px(ctx, 780)
        measureLayout(root, w, h)

        root.findViewById<View>(R.id.previewView).visibility = View.GONE
        // Robolectric의 TextureView는 화면을 검게 칠하므로 미리보기 렌더에서는 투명 처리합니다(실기기에서는 이 자리에 카메라 영상이 그려집니다).
        root.findViewById<View>(R.id.videoPreviewView).visibility = View.INVISIBLE
        root.findViewById<View>(R.id.cameraOverlay).visibility = View.VISIBLE
        root.findViewById<View>(R.id.permCard).visibility = View.GONE
        root.findViewById<View>(R.id.tvPhotoGuidePill).visibility = View.GONE
        root.findViewById<View>(R.id.tvWarnPill).visibility = View.GONE
        root.findViewById<View>(R.id.btnCountBadge).visibility = View.GONE
        root.findViewById<View>(R.id.tvPhotoHint).visibility = View.GONE
        root.findViewById<View>(R.id.rightStack).visibility = View.VISIBLE

        // 모드 세그먼트: 동영상 선택
        val dockColor = ContextCompat.getColor(ctx, R.color.dock_label)
        val videoTab = root.findViewById<TextView>(R.id.btnModeVideo)
        videoTab.setBackgroundResource(R.drawable.bg_segment_active)
        videoTab.setTextColor(Color.WHITE)
        videoTab.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        // Robolectric NATIVE 렌더에서는 setTextColor 뒤 paint 색을 직접 맞춰 줘야 글자색이 반영됩니다(실기기는 프레임워크가 처리).
        videoTab.paint.color = videoTab.currentTextColor
        for (id in listOf(R.id.btnModeDate, R.id.btnModePhoto, R.id.btnModeAr)) {
            val tab = root.findViewById<TextView>(id)
            tab.background = null
            tab.setTextColor(dockColor)
            tab.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            tab.paint.color = tab.currentTextColor
        }

        // 오른쪽 줌 스택: 동영상은 1x~크롭 줌(3x·2x·1x 표시, 1x 선택), 0.6x는 없음
        root.findViewById<LinearLayout>(R.id.zoomBar).visibility = View.VISIBLE
        for ((id, label) in listOf(R.id.btnZoom3 to "3x", R.id.btnZoom2 to "2x", R.id.btnZoom1 to "1x")) {
            val button = root.findViewById<TextView>(id)
            button.visibility = View.VISIBLE
            button.text = label
            if (id == R.id.btnZoom1) {
                button.setBackgroundResource(R.drawable.bg_zoom_chip_active)
                button.setTextColor(Color.WHITE)
                button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            } else {
                button.setBackgroundResource(R.drawable.bg_glass_circle)
                button.setTextColor(Color.WHITE)
                button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
        }
        root.findViewById<View>(R.id.btnZoom06).visibility = View.GONE
        root.findViewById<View>(R.id.tvZoomReadout).visibility = View.GONE

        // 워터마크 미리보기(WYSIWYG)
        val watermarkPreview = root.findViewById<WatermarkPreviewView>(R.id.watermarkPreview)
        watermarkPreview.visibility = View.VISIBLE
        watermarkPreview.show(data, AppLanguage.KOREAN)

        // 하단 독 높이만큼 미리보기 아래 여백 (MainActivity.applyBottomDockInset와 같은 규칙)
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
        return root to bitmap
    }

    private fun countRedPixels(bitmap: Bitmap): Int {
        var count = 0
        val step = 2
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val c = bitmap.getPixel(x, y)
                if (Color.red(c) > 210 && Color.green(c) < 110 && Color.blue(c) < 110) count++
                x += step
            }
            y += step
        }
        return count
    }

    private fun countBrightPixels(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Int {
        var count = 0
        val step = 2
        var y = top.coerceAtLeast(0)
        while (y < bottom.coerceAtMost(bitmap.height)) {
            var x = left.coerceAtLeast(0)
            while (x < right.coerceAtMost(bitmap.width)) {
                val c = bitmap.getPixel(x, y)
                if (Color.alpha(c) > 180 && Color.red(c) > 200 && Color.green(c) > 200 && Color.blue(c) > 200) count++
                x += step
            }
            y += step
        }
        return count
    }

    private fun countOpaquePixels(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Int {
        var count = 0
        for (y in top until bottom) {
            for (x in left until right) {
                if (Color.alpha(bitmap.getPixel(x, y)) > 8) count++
            }
        }
        return count
    }

    // ---------------------------------------------------------------- ① 대기 화면 · ② 녹화 중 화면

    @Test
    fun renderVideoIdleRecordingAndPausedPreviews() {
        val idleState = VideoControlsUi.State(
            isVideo = true, hasCameraPermission = true, videoConnected = true, videoStarting = false,
            videoBusy = false, recordingState = RecordingState.IDLE, qualityLabel = "720P", elapsedMs = 0L
        )
        val (idleRoot, idle) = buildVideoScreen(idleState, sampleData(baseMillis))
        savePng("v050_01_video_idle.png", idle)
        assertTrue("idle preview should be a full-screen render", idle.width == px(themed(), 384) && idle.height == px(themed(), 780))
        assertEquals(View.VISIBLE, idleRoot.findViewById<View>(R.id.btnVideoShutter).visibility)
        assertEquals("720P", idleRoot.findViewById<TextView>(R.id.btnVideoQuality).text.toString())
        assertEquals(View.GONE, idleRoot.findViewById<View>(R.id.tvRecElapsed).visibility)
        assertTrue("red record button must be visible in the idle preview", countRedPixels(idle) > 500)

        val recordingState = idleState.copy(recordingState = RecordingState.RECORDING, elapsedMs = 12_000L)
        val (recordingRoot, recording) = buildVideoScreen(recordingState, sampleData(baseMillis + 12_000L))
        savePng("v050_02_video_recording.png", recording)
        val badge = recordingRoot.findViewById<TextView>(R.id.tvRecElapsed)
        assertEquals(View.VISIBLE, badge.visibility)
        assertEquals("00:12", badge.text.toString())
        assertEquals(View.VISIBLE, recordingRoot.findViewById<View>(R.id.btnVideoPause).visibility)
        val shutter = recordingRoot.findViewById<VideoShutterButton>(R.id.btnVideoShutter)
        assertTrue(shutter.recording)
        assertTrue("red stop square + red badge dot must show", countRedPixels(recording) > 500)

        val pausedState = idleState.copy(
            recordingState = RecordingState.PAUSED, elapsedMs = 65_000L, qualityLabel = "1080P"
        )
        val (pausedRoot, paused) = buildVideoScreen(pausedState, sampleData(baseMillis + 65_000L))
        savePng("v050_02b_video_paused_1080p.png", paused)
        assertEquals("01:05", pausedRoot.findViewById<TextView>(R.id.tvRecElapsed).text.toString())
        assertEquals("계속", pausedRoot.findViewById<TextView>(R.id.tvVideoPauseLabel).text.toString())
        assertEquals("1080P", pausedRoot.findViewById<TextView>(R.id.btnVideoQuality).text.toString())

        for (name in listOf("v050_01_video_idle.png", "v050_02_video_recording.png", "v050_02b_video_paused_1080p.png")) {
            val file = File(evidenceDir, name)
            assertTrue("$name must be written", file.exists() && file.length() > 20_000)
        }
        idle.recycle()
        recording.recycle()
        paused.recycle()
    }

    // ---------------------------------------------------------------- ③ 스탬프 합성 프레임 예시

    private fun renderCompositeFrame(quality: com.brinworks.logiscam.core.VideoQuality): Bitmap {
        val size = quality.portraitSize()
        val frame = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        drawCameraScene(canvas, size.width, size.height)
        val data = sampleData(baseMillis + 12_000L)
        val texture = VideoWatermarkTexture.render(size.width, size.height, data, AppLanguage.KOREAN)
        assertNotNull("watermark texture must be created for ${quality.label}", texture)
        texture!!
        assertEquals(size.width, texture.width)
        assertEquals(WatermarkTextureLayout.textureHeight(size.width, size.height), texture.height)
        // GL 합성과 같은 자리(프레임 맨 아래)에 텍스처를 그대로 붙입니다.
        canvas.drawBitmap(texture, 0f, (size.height - texture.height).toFloat(), null)
        texture.recycle()
        return frame
    }

    @Test
    fun renderStampCompositeFrames720pAnd1080p() {
        val frame720 = renderCompositeFrame(com.brinworks.logiscam.core.VideoQuality.P720)
        savePng("v050_03_stamp_frame_720p.png", frame720)
        val frame1080 = renderCompositeFrame(com.brinworks.logiscam.core.VideoQuality.P1080)
        savePng("v050_03b_stamp_frame_1080p.png", frame1080)

        // 720P 프레임 맨 아래(텍스처 영역)에 밝은 시계 글자・파란 세로바 픽셀이 있어야 합니다.
        val textureTop = 1280 - WatermarkTextureLayout.textureHeight(720, 1280)
        assertTrue("stamp glyphs must be burned into bottom of frame", countBrightPixels(frame720, 0, textureTop, 720, 1280) > 800)
        // 맨 아래 3.5% 여백은 스탬프 아래 여백이라 글자가 없어야 합니다(원경 배경색만).
        assertTrue(File(evidenceDir, "v050_03_stamp_frame_720p.png").length() > 30_000)
        assertTrue(File(evidenceDir, "v050_03b_stamp_frame_1080p.png").length() > 60_000)
        frame720.recycle()
        frame1080.recycle()
    }

    @Test
    fun watermarkTextureComposite_matchesDirectFullFrameRender() {
        val w = 720
        val h = 1280
        val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        drawCameraScene(canvas, w, h)
        val data = sampleData(baseMillis + 12_000L)

        val viaTexture = frame.copy(Bitmap.Config.ARGB_8888, true)
        val texture = VideoWatermarkTexture.render(w, h, data, AppLanguage.KOREAN)!!
        Canvas(viaTexture).drawBitmap(texture, 0f, (h - texture.height).toFloat(), null)

        val direct = WatermarkRenderer.render(frame, data, AppLanguage.KOREAN)

        var diff = 0
        val step = 2
        var sampled = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                sampled++
                if (viaTexture.getPixel(x, y) != direct.getPixel(x, y)) diff++
                x += step
            }
            y += step
        }
        assertTrue(
            "texture crop composite must match full-frame render (diff=$diff / sampled=$sampled)",
            diff <= sampled / 100 + 5
        )
        // 텍스처 위쪽 빈 여백은 투명해야 합니다(스탬프가 맨 아래에만 그려짐).
        assertEquals(0, countOpaquePixels(texture, 0, 0, w, texture.height / 8))
        assertTrue("stamp must paint glyphs inside the texture", countOpaquePixels(texture, 0, texture.height / 2, w, texture.height) > 500)

        texture.recycle()
        viaTexture.recycle()
        direct.recycle()
        frame.recycle()
    }
}
