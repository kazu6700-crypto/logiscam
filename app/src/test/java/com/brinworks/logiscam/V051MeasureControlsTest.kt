package com.brinworks.logiscam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.Vec2
import com.brinworks.logiscam.ui.MeasureView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot

/**
 * v0.5.1 「사이즈 측정」 컨트롤 개편 — Robolectric 실측 렌더링·레이아웃 검증입니다.
 *
 * ① 3단계 세 변 측정 완료: `약 16.0 / 13.5 / 5.0 cm` 모두 표시 + 기준물 한 줄 접힘 + 위쪽 작은 알약 배지
 * ② 하단 `가로` 칸 탭 → 가로만 활성(accent), 나머지 옅음 / 한 번 더 탭 → 가로 다시 재기
 * ③ 확대(2.6×) + 돋보기(루페) + `1×` 리셋 버튼
 * ④ 좁은 화면(360dp)에서 긴 값 `약 123.4 cm`가 한 줄에 잘리지 않고 표시
 * 증거 PNG·수치는 `app/build/v051_evidence/`에 남깁니다(소스 트리 밖).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w360dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V051MeasureControlsTest {

    private val evidenceDir = File("build/v051_evidence")
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // ---------------------------------------------------------------- 기반 도구

    private fun photoFile(w: Int = 900, h: Int = 1200): File {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.drawColor(Color.rgb(196, 191, 182))
        val floor = Paint().apply { color = Color.rgb(176, 168, 156) }
        c.drawRect(0f, h * 0.62f, w.toFloat(), h.toFloat(), floor)
        val boxFace = Paint().apply { color = Color.rgb(150, 116, 82) }
        val boxTop = Paint().apply { color = Color.rgb(174, 138, 100) }
        c.drawRect(w * 0.12f, h * 0.2f, w * 0.72f, h * 0.55f, boxFace)
        c.drawRect(w * 0.12f, h * 0.17f, w * 0.72f, h * 0.2f, boxTop)
        // 확대·돋보기 화면에서 배율이 눈에 보이도록 옅은 격자와 글자를 그려 둡니다.
        val grid = Paint().apply { color = Color.argb(90, 60, 50, 40); strokeWidth = 3f }
        var gx = 60f
        while (gx < w) { c.drawLine(gx, 0f, gx, h.toFloat(), grid); gx += 100f }
        var gy = 60f
        while (gy < h) { c.drawLine(0f, gy, w.toFloat(), gy, grid); gy += 100f }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(70, 50, 32); textSize = 54f }
        c.drawText("A-01", w * 0.18f, h * 0.30f, label)
        c.drawText("LOT 261229", w * 0.18f, h * 0.47f, label)
        val f = File(context.cacheDir, "measure_capture_v051.jpg")
        f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return f
    }

    private class Driver(val activity: MeasureActivity) {
        val decor: View = activity.window.decorView
        val density: Float = activity.resources.displayMetrics.density
        val mv: MeasureView = activity.findViewById(R.id.measureView)

        fun click(id: Int) {
            activity.findViewById<View>(id).performClick()
        }

        fun tap(x: Double, y: Double) {
            mv.onTap?.invoke(Vec2(x, y))
        }

        /** 요청Layout으로 밀린 배치를 실제 크기로 다시 계산합니다(Robolectric은 자동 레이아웃 패스를 돌리지 않음). */
        fun layout() {
            ShadowLooper.idleMainLooper()
            val w = decor.width
            val h = decor.height
            decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, w, h)
        }

        fun render(): Bitmap {
            val bmp = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(Color.BLACK)
            decor.draw(c)
            return bmp
        }

        fun text(id: Int): String = activity.findViewById<TextView>(id).text.toString()
        fun visible(id: Int): Boolean = activity.findViewById<View>(id).visibility == View.VISIBLE
        fun px(dp: Float): Int = (dp * density).toInt()
    }

    private fun launchHand(handCm: String = "7.5", refType: String = "MY_INDEX_FINGER"): Driver {
        context.getSharedPreferences("logiscam", Context.MODE_PRIVATE).edit()
            .clear().putString("app_language", "ko").putString("hand_len_index_finger", handCm).commit()
        val intent = Intent(context, MeasureActivity::class.java).apply {
            putExtra(MeasureActivity.EXTRA_PHOTO_PATH, photoFile().absolutePath)
            putExtra(MeasureActivity.EXTRA_REF_TYPE, refType)
        }
        val activity = Robolectric.buildActivity(MeasureActivity::class.java, intent).setup().get()
        return Driver(activity).also { it.layout() }
    }

    /** 손 모드 3단계까지: 손가락 두 점(px [refPx]) → 가로·세로·높이 두 점씩. */
    private fun Driver.measureHand(refPx: Double, widthPx: Double, depthPx: Double, heightPx: Double) {
        click(R.id.btnMeasureStart) // 1단계 → 손가락 2탭
        tap(300.0, 900.0)
        tap(300.0, 900.0 + refPx)
        tap(200.0, 400.0)
        tap(200.0 + widthPx, 400.0)
        tap(600.0, 300.0)
        tap(600.0, 300.0 + depthPx)
        tap(700.0, 700.0)
        tap(700.0, 700.0 + heightPx)
        layout()
    }

    private fun savePng(name: String, bitmap: Bitmap) {
        evidenceDir.mkdirs()
        FileOutputStream(File(evidenceDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun saveText(name: String, text: String) {
        evidenceDir.mkdirs()
        File(evidenceDir, name).writeText(text)
    }

    private fun relLuminance(color: Int): Float {
        fun ch(c: Int): Float {
            val s = c / 255f
            return if (s <= 0.03928f) s / 12.92f else Math.pow(((s + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        return 0.2126f * ch(Color.red(color)) + 7152f / 10000f * ch(Color.green(color)) + 0.0722f * ch(Color.blue(color))
    }

    // ---------------------------------------------------------------- ① 3단계 완료 상태

    @Test
    fun step3Complete_showsAllThreeValues_collapsedReference_andSmallTopPill() {
        val d = launchHand()
        val report = StringBuilder()
        d.measureHand(refPx = 150.0, widthPx = 320.0, depthPx = 270.0, heightPx = 100.0) // 7.5cm 기준 → 16.0 / 13.5 / 5.0

        // 값 3칸: 숫자(가변)와 `약`·단위가 분리되어 모두 숫자가 보입니다(v0.5.0의 `가로 약   cm` 빈칸 버그).
        for ((cellId, numberId, approxId, unitId, expected) in listOf(
            listOf(R.id.cellWidth, R.id.tvWidth, R.id.tvWidthApprox, R.id.tvWidthUnit, "16.0"),
            listOf(R.id.cellDepth, R.id.tvDepth, R.id.tvDepthApprox, R.id.tvDepthUnit, "13.5"),
            listOf(R.id.cellHeight, R.id.tvHeight, R.id.tvHeightApprox, R.id.tvHeightUnit, "5.0")
        )) {
            val cell = d.activity.findViewById<View>(cellId as Int)
            val number = d.activity.findViewById<TextView>(numberId as Int)
            val approx = d.activity.findViewById<TextView>(approxId as Int)
            val unit = d.activity.findViewById<TextView>(unitId as Int)
            val row = unit.parent as View
            assertEquals("number text", expected, number.text.toString())
            assertEquals("approx prefix", "약", if (approx.visibility == View.VISIBLE) approx.text.toString() else "")
            assertEquals("unit", "cm", unit.text.toString())
            assertTrue("number text size >= 9sp", number.textSize / d.density >= 9f - 0.5f)
            assertEquals("number single line", 1, number.lineCount)
            assertTrue("number line fits: ${number.layout.getLineWidth(0)} <= ${number.width}", number.layout.getLineWidth(0) <= number.width + 0.5f)
            assertTrue("number width > 0", number.width > 0)
            assertTrue("unit inside cell", unit.width > 0 && unit.right <= row.width && unit.top >= 0 && unit.bottom <= row.height)
            assertTrue("number inside row", number.right <= row.width)
            report.append("${d.activity.resources.getResourceEntryName(numberId as Int)} text='${number.text}' cell=${cell.width}x${cell.height} number=${number.width}x${number.height} textSize=${"%.1f".format(number.textSize / d.density)}sp lineW=${number.layout.getLineWidth(0)} approx=${approx.width} unit=${unit.width}\n")
        }

        // 기준물 칩 영역은 한 줄 요약으로 접힘
        assertTrue("summary row visible", d.visible(R.id.refSummaryRow))
        assertFalse("chips collapsed in step 3", d.visible(R.id.refChipsArea))
        assertEquals("기준 내 손 (검지) · 7.5 cm", d.text(R.id.tvRefSummary))
        assertEquals("변경", d.text(R.id.btnRefChange))
        assertFalse("step headline hidden in step 3", d.visible(R.id.tvStepHeadline))
        assertTrue("save button visible", d.visible(R.id.btnSaveResult))
        assertTrue("all done status", d.text(R.id.tvStatus).contains("세 변의 측정이 끝났습니다"))

        // 사진 영역이 넉넉해졌는지(360×740dp에서 캔버스 높이)
        val canvasHeightDp = d.mv.height / d.density
        val canvasWidthDp = d.mv.width / d.density
        report.append("canvas=${"%.1f".format(canvasWidthDp)}x${"%.1f".format(canvasHeightDp)}dp density=${d.density}\n")
        assertTrue("photo canvas expanded in step 3 (${canvasHeightDp}dp)", canvasHeightDp >= 270f)

        // 위쪽 작은 알약 배지(중앙 대형 토스트가 아님)
        val pill = d.activity.findViewById<View>(R.id.tvCenterResult)
        assertTrue("pill visible", d.visible(R.id.tvCenterResult))
        assertEquals("높이 약 5.0 cm", d.text(R.id.tvCenterResult))
        assertTrue("pill sits at the top of the photo (top=${pill.top})", pill.top <= d.px(12f))
        assertTrue("pill is small (height=${pill.height}px)", pill.height <= d.px(34f))
        assertTrue("pill is a pill, not a centered toast (centerY=${pill.top + pill.height / 2} vs canvas ${d.mv.height})", pill.top + pill.height / 2 < d.mv.height * 0.15f)
        assertTrue("pill narrower than canvas", pill.width < d.mv.width * 0.6f)
        assertFalse("pill never takes touches", pill.isClickable)
        assertFalse("pill not focusable", pill.isFocusable)
        report.append("pill top=${pill.top} size=${pill.width}x${pill.height} canvas=${d.mv.width}x${d.mv.height}\n")

        // MeasureView 상태: 3단계 활성 축 강조
        assertTrue("dimInactiveSides", d.mv.dimInactiveSides)
        assertTrue("faintReferencePoints", d.mv.faintReferencePoints)
        assertEquals("selected side = height", 2, d.mv.activeSideIndex)

        savePng("v051_01_step3_complete.png", d.render())
        saveText("v051_measure_report.txt", report.toString())
    }

    // ---------------------------------------------------------------- ② 활성 축 전환·다시 재기

    @Test
    fun tappingAxisCell_highlightsOnlyThatSide_andSecondTapRemeasuresIt() {
        val d = launchHand()
        d.measureHand(refPx = 150.0, widthPx = 320.0, depthPx = 270.0, heightPx = 100.0)
        val accentSoft = ContextCompat.getColor(d.activity, R.color.accent_soft)
        val text3 = ContextCompat.getColor(d.activity, R.color.text3)

        // 지금은 높이가 활성(latest) — 가로·세로 라벨은 옅은 색
        assertEquals(accentSoft, d.activity.findViewById<TextView>(R.id.tvHeightLabel).currentTextColor)
        assertEquals(text3, d.activity.findViewById<TextView>(R.id.tvWidthLabel).currentTextColor)

        // 가로 칸 탭 → 가로만 활성
        d.click(R.id.cellWidth)
        d.layout()
        assertEquals("active side moved to width", 0, d.mv.activeSideIndex)
        assertEquals(accentSoft, d.activity.findViewById<TextView>(R.id.tvWidthLabel).currentTextColor)
        assertEquals(text3, d.activity.findViewById<TextView>(R.id.tvDepthLabel).currentTextColor)
        assertEquals(text3, d.activity.findViewById<TextView>(R.id.tvHeightLabel).currentTextColor)
        assertTrue("height cell dimmed", d.activity.findViewById<View>(R.id.cellHeight).alpha < 0.95f)
        assertEquals("width cell full", 1f, d.activity.findViewById<View>(R.id.cellWidth).alpha)
        assertTrue("status explains selection: ${d.text(R.id.tvStatus)}", d.text(R.id.tvStatus).contains("가로 선택됨"))
        // 값은 그대로
        assertEquals("16.0", d.text(R.id.tvWidth))
        assertEquals("13.5", d.text(R.id.tvDepth))
        assertEquals("5.0", d.text(R.id.tvHeight))
        savePng("v051_02_active_axis_width.png", d.render())

        // 가로 칸을 한 번 더 탭 → 가로 다시 재기(가로·세로·높이 점이 모두 비워짐)
        d.click(R.id.cellWidth)
        d.layout()
        assertEquals("—", d.text(R.id.tvWidth))
        assertEquals("—", d.text(R.id.tvDepth))
        assertEquals("—", d.text(R.id.tvHeight))
        assertEquals(0, d.mv.activeSideIndex)
        assertTrue("remeasure prompt: ${d.text(R.id.tvStatus)}", d.text(R.id.tvStatus).contains("가로: 시작점을 누르세요"))
        assertTrue("approx prefix hidden without value", !d.visible(R.id.tvWidthApprox))

        // 가로를 다시 찍으면 값이 돌아오고 활성은 세로로 넘어갑니다.
        d.tap(200.0, 400.0)
        d.tap(520.0, 400.0)
        d.layout()
        assertEquals("16.0", d.text(R.id.tvWidth))
        assertEquals(1, d.mv.activeSideIndex)
    }

    @Test
    fun changeButton_expandsReferenceChips_andPickingAnotherReturnsToStep1() {
        val d = launchHand()
        d.measureHand(refPx = 150.0, widthPx = 320.0, depthPx = 270.0, heightPx = 100.0)
        assertFalse(d.visible(R.id.refChipsArea))

        d.click(R.id.btnRefChange)
        d.layout()
        assertTrue("chips expanded", d.visible(R.id.refChipsArea))
        assertEquals("접기", d.text(R.id.btnRefChange))
        assertTrue(d.visible(R.id.refSummaryRow))

        d.click(R.id.btnRefChange)
        d.layout()
        assertFalse("chips collapsed again", d.visible(R.id.refChipsArea))
        assertEquals("변경", d.text(R.id.btnRefChange))

        // 펼친 뒤 다른 기준물(`A4 용지`)을 고르면 1단계로 돌아가 안내 카드가 보입니다.
        d.click(R.id.btnRefChange)
        d.layout()
        d.click(R.id.btnRefA4)
        d.layout()
        assertTrue("guide card visible after changing reference", d.visible(R.id.stepGuideCard))
        assertTrue("chips visible in step 1", d.visible(R.id.refChipsArea))
        assertFalse("summary hidden outside step 3", d.visible(R.id.refSummaryRow))
    }

    @Test
    fun skippedHeight_tappingHeightCell_resumesHeight() {
        val d = launchHand()
        d.click(R.id.btnMeasureStart)
        d.tap(300.0, 900.0)
        d.tap(300.0, 1050.0)
        d.tap(200.0, 400.0)
        d.tap(520.0, 400.0)
        d.tap(600.0, 300.0)
        d.tap(600.0, 570.0)
        d.layout()
        d.click(R.id.btnResetRef) // 높이 건너뛰기
        d.layout()
        assertEquals("—", d.text(R.id.tvHeight))
        assertTrue(d.text(R.id.tvStatus).contains("높이를 건너뛰었습니다"))

        d.click(R.id.cellHeight)
        d.layout()
        assertTrue("skip cleared: ${d.text(R.id.tvStatus)}", d.text(R.id.tvStatus).contains("높이: 시작점을 누르세요"))
        d.tap(700.0, 700.0)
        d.tap(700.0, 800.0)
        d.layout()
        assertEquals("5.0", d.text(R.id.tvHeight))
    }

    // ---------------------------------------------------------------- ③ 확대·돋보기·1× 리셋

    private fun pointerEvent(action: Int, ids: IntArray, xs: FloatArray, ys: FloatArray): MotionEvent {
        val props = Array(ids.size) { i -> MotionEvent.PointerProperties().apply { id = ids[i]; toolType = MotionEvent.TOOL_TYPE_FINGER } }
        val coords = Array(ids.size) { i -> MotionEvent.PointerCoords().apply { x = xs[i]; y = ys[i]; pressure = 1f; size = 1f } }
        return MotionEvent.obtain(0L, 0L, action, ids.size, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
    }

    @Test
    fun pinchZoom_pan_resetButton_andLoupeRender() {
        val d = launchHand()
        d.measureHand(refPx = 150.0, widthPx = 320.0, depthPx = 270.0, heightPx = 100.0)
        assertFalse("1x reset hidden at default zoom", d.visible(R.id.btnZoomReset))

        // 핀치: 두 손가락 거리 200px → 320px (1.6배)
        val down = pointerEvent(MotionEvent.ACTION_DOWN, intArrayOf(0), floatArrayOf(300f), floatArrayOf(600f))
        d.mv.dispatchTouchEvent(down)
        val pDown = pointerEvent(
            MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            intArrayOf(0, 1), floatArrayOf(300f, 500f), floatArrayOf(600f, 600f)
        )
        d.mv.dispatchTouchEvent(pDown)
        val move = pointerEvent(MotionEvent.ACTION_MOVE, intArrayOf(0, 1), floatArrayOf(300f, 620f), floatArrayOf(600f, 600f))
        d.mv.dispatchTouchEvent(move)
        val up1 = pointerEvent(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), intArrayOf(0, 1), floatArrayOf(300f, 620f), floatArea(600f, 600f))
        d.mv.dispatchTouchEvent(up1)
        val up = pointerEvent(MotionEvent.ACTION_UP, intArrayOf(0), floatArrayOf(300f), floatArrayOf(600f))
        d.mv.dispatchTouchEvent(up)

        assertEquals("pinch zoomed 1.6x", 1.6f, d.mv.zoomLevel(), 0.05f)
        assertTrue(d.mv.isZoomed())
        assertTrue("1x reset shown when zoomed", d.visible(R.id.btnZoomReset))
        // 핀치·패닝은 점·활성 축을 건드리지 않습니다.
        assertEquals("active side unchanged by pinch", 2, d.mv.activeSideIndex)
        assertEquals("16.0", d.text(R.id.tvWidth))

        // 확대 상태 한 손가락 패닝
        val before = d.mv.imageToScreen(Vec2(450.0, 600.0))
        d.mv.panBy(-40f, -30f)
        val after = d.mv.imageToScreen(Vec2(450.0, 600.0))
        assertEquals(-40f, after.x.toFloat() - before.x.toFloat(), 0.5f)
        assertEquals(-30f, after.y.toFloat() - before.y.toFloat(), 0.5f)

        // 돋보기: 확대 상태에서 손가락을 대고 있으면 손가락 위에 루페가 그려집니다.
        // 배율이 눈에 보이도록 글자(`LOT 261229`) 근처를 겹치지 않게 찍습니다.
        d.mv.resetZoom()
        d.mv.setZoom(2.6f)
        d.layout()
        val touchPoint = d.mv.imageToScreen(Vec2(250.0, 560.0))
        val touchX = touchPoint.x.toFloat()
        val touchY = touchPoint.y.toFloat()
        assertTrue("touch point inside the canvas", touchX in 1f..(d.mv.width - 1f) && touchY in 1f..(d.mv.height - 1f))
        assertTrue(
            "touch point is away from measurement handles",
            d.mv.measurementPoints().all { p ->
                val sp = d.mv.imageToScreen(p)
                hypot((sp.x - touchX).toFloat(), (sp.y - touchY).toFloat()) > 34f * d.density
            }
        )
        d.mv.dispatchTouchEvent(MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, touchX, touchY, 0))
        assertTrue("zoomed 2.6x", d.mv.zoomLevel() > 2.5f)
        assertEquals("loupe touch on empty area keeps active side", 2, d.mv.activeSideIndex)
        assertEquals(6, d.mv.measurementPoints().size)
        assertTrue("1x reset shown when zoomed", d.visible(R.id.btnZoomReset))
        val bitmap = d.render()
        savePng("v051_03_zoom_loupe.png", bitmap)
        d.mv.dispatchTouchEvent(MotionEvent.obtain(0L, 10L, MotionEvent.ACTION_UP, touchX, touchY, 0))

        // `1×` 리셋 버튼 → 기본 배율, 버튼 숨김
        d.click(R.id.btnZoomReset)
        d.layout()
        assertEquals(1f, d.mv.zoomLevel(), 0.001f)
        assertFalse("1x reset hidden after reset", d.visible(R.id.btnZoomReset))
    }

    private fun floatArea(x: Float, y: Float): FloatArray = floatArrayOf(x, y)

    @Test
    fun handleDrag_usesWideHitArea_andActivatesThatSide() {
        val d = launchHand()
        d.measureHand(refPx = 150.0, widthPx = 320.0, depthPx = 270.0, heightPx = 100.0)
        assertEquals(2, d.mv.activeSideIndex) // 높이가 활성
        assertEquals("16.0", d.text(R.id.tvWidth))

        // 가로 첫 점(사진 좌표 200,400)의 화면 위치에서 오른쪽으로 18dp 떨어진 곳을 눌러도 잡혀야 합니다(히트 지름 44dp).
        val screen = d.mv.imageToScreen(Vec2(200.0, 400.0))
        val downX = screen.x.toFloat() + 18f * d.density
        val downY = screen.y.toFloat()
        d.mv.dispatchTouchEvent(MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, downX, downY, 0))
        // 다른 변의 핸들을 잡으면 그 변이 활성으로 바뀝니다.
        assertEquals("grabbing width handle activates width", 0, d.mv.activeSideIndex)

        // 끌어서 왼쪽으로 옮깁니다(사진 200,400 → 100,400) → 가로가 16.0 → 21.0cm로 늘어납니다.
        val target = d.mv.imageToScreen(Vec2(100.0, 400.0))
        d.mv.dispatchTouchEvent(MotionEvent.obtain(0L, 20L, MotionEvent.ACTION_MOVE, target.x.toFloat(), target.y.toFloat(), 0))
        d.mv.dispatchTouchEvent(MotionEvent.obtain(0L, 40L, MotionEvent.ACTION_UP, target.x.toFloat(), target.y.toFloat(), 0))
        d.layout()
        assertEquals("21.0", d.text(R.id.tvWidth))
        assertEquals("focus kept on width after drag", 0, d.mv.activeSideIndex)
    }

    // ---------------------------------------------------------------- ④ 360dp 좁은 화면 + 긴 값

    @Test
    fun narrow360_longValuesFitInOneLineWithoutClipping() {
        val d = launchHand()
        // 손가락 30px = 7.5cm → 1px = 0.25cm. 가로 493.6px = 123.4cm, 세로 270px = 67.5cm, 높이 100px = 25.0cm
        d.measureHand(refPx = 30.0, widthPx = 493.6, depthPx = 270.0, heightPx = 100.0)
        assertEquals("123.4", d.text(R.id.tvWidth))
        assertEquals("67.5", d.text(R.id.tvDepth))
        assertEquals("25.0", d.text(R.id.tvHeight))

        val report = StringBuilder()
        for ((numberId, approxId, unitId, cellId) in listOf(
            listOf(R.id.tvWidth, R.id.tvWidthApprox, R.id.tvWidthUnit, R.id.cellWidth),
            listOf(R.id.tvDepth, R.id.tvDepthApprox, R.id.tvDepthUnit, R.id.cellDepth),
            listOf(R.id.tvHeight, R.id.tvHeightApprox, R.id.tvHeightUnit, R.id.cellHeight)
        )) {
            val number = d.activity.findViewById<TextView>(numberId as Int)
            val approx = d.activity.findViewById<TextView>(approxId as Int)
            val unit = d.activity.findViewById<TextView>(unitId as Int)
            val cell = d.activity.findViewById<View>(cellId as Int)
            assertEquals("one line", 1, number.lineCount)
            val lineWidth = number.layout.getLineWidth(0)
            assertTrue("$numberId line ($lineWidth) must fit its view (${number.width})", lineWidth <= number.width + 0.5f)
            assertTrue("$numberId textSize >= 9sp (${number.textSize / d.density})", number.textSize / d.density >= 9f - 0.5f)
            assertTrue("approx visible", approx.visibility == View.VISIBLE)
            assertTrue("unit visible and inside cell", unit.width > 0 && unit.right <= cell.width)
            assertTrue("number+approx+unit on one row (unit.top=${unit.top}, number.bottom=${number.bottom})", unit.top < number.bottom && unit.bottom > number.top)
            report.append("width=${cell.width}px number='${number.text}' w=${number.width} textSize=${"%.1f".format(number.textSize / d.density)}sp lineW=$lineWidth approx='${approx.text}'(${approx.width}px) unit='${unit.text}'(${unit.width}px)\n")
        }
        savePng("v051_04_narrow360_long_values.png", d.render())
        saveText("v051_long_values_report.txt", report.toString())
    }

    // ---------------------------------------------------------------- 이미지 존재 확인 (렌더가 비어 있지 않은지)

    @Test
    fun renderedScreensContainBrightValueText() {
        val d = launchHand()
        d.measureHand(refPx = 150.0, widthPx = 320.0, depthPx = 270.0, heightPx = 100.0)
        val bitmap = d.render()
        val cell = d.activity.findViewById<View>(R.id.cellWidth)
        // 하단 칸이 화면 아래쪽에 있고, 값 글자가 흰색으로 밝게 그려졌는지 픽셀로 확인합니다.
        assertTrue(cell.height > 0 && cell.width > 0)
        var ox = 0
        var oy = 0
        var v: View? = cell
        while (v != null && v !== d.decor) {
            ox += v.left
            oy += v.top
            v = v.parent as? View
        }
        var bright = 0
        for (y in oy until minOf(oy + cell.height, bitmap.height)) {
            for (x in ox until minOf(ox + cell.width, bitmap.width)) {
                if (relLuminance(bitmap.getPixel(x, y)) > 0.4f) bright++
            }
        }
        // 글자 획은 안티앨리어싱으로 최대 휘도가 약 0.69까지 나옵니다. 칸 배경(#1D2B3F, 약 0.03)과 뚜렷이 갈리는
        // 밝은 픽셀(휘도 > 0.4)이 글자 획만큼 있어야 합니다.
        assertTrue("value digits render bright inside the width cell (bright px=$bright)", bright > 300)
    }
}
