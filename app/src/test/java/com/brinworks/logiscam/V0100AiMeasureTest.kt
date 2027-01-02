package com.brinworks.logiscam

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AiBox
import com.brinworks.logiscam.core.AiMeasureFailure
import com.brinworks.logiscam.core.AiMeasureOutcome
import com.brinworks.logiscam.core.MeasureStep
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.Vec2
import com.brinworks.logiscam.detect.AiEngine
import com.brinworks.logiscam.detect.AiMeasureService
import com.brinworks.logiscam.detect.MediaPipeAiEngine
import com.brinworks.logiscam.ui.MeasureView
import org.junit.After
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
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * v0.10.0 `AI 자동 분석` 화면 계약(Robolectric) — 온디바이스 모델 대신 가짜 엔진([AiEngine])을 끼워 화면 동작을 검증합니다.
 *
 * ① 레이아웃·문구 계약: `AI 자동 분석` 버튼(기존 52dp 실행 줄), 로딩 칩, 안내 줄, 4개 언어 12개 문구
 * ② 손 모드 성공: 파란 기준선(손가락 2점) + 초록 사물 박스 + 가로·세로 추정치 + 원근감 안내, 저장 가능
 * ③ 분석 중 로딩 칩·버튼 비활성, UI 스레드는 막지 않음(백그라운드에서 엔진 실행)
 * ④ 점 끌어 보정(가로 값·박스 갱신), 되돌리기 → 기존 수동 2탭 폴백 유지
 * ⑤ 실패(사물 없음) → 정직한 안내·토스트 후 수동 2탭 흐름 그대로 완주
 * ⑥ 내 손 길이 없음 → 입력 시트를 열고 엔진은 부르지 않음
 * ⑦ 카드 모드 성공 → 기준물 네 모서리(파란 사각형) + 평면 축척 값, 실패 시 REFERENCE_NOT_FOUND 안내
 * ⑧ 실제 MediaPipe 엔진은 JVM(Robolectric)처럼 네이티브 추론이 불가능한 곳에서도 죽지 않고 실패 사유를 돌려줌
 * ⑨ 미리보기 PNG(ko 성공/로딩/실패, en·zh·mn 성공)를 `build/v010_preview/`에 남기고 글자 잘림·겹침을 검사
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V0100AiMeasureTest {

    private val previewDir = File("build/v010_preview")
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // 사진(900×1200) 픽셀 좌표 — 검지 150px = 7.5cm(0.05cm/px), 사물 320×270px = 16.0cm × 13.5cm
    private val fingerStart = Vec2(300.0, 700.0)
    private val fingerEnd = Vec2(300.0, 850.0)
    private val objectBox = AiBox(150.0, 300.0, 470.0, 570.0, label = "cup", score = 0.86)

    // 카드(85.6 × 53.98 mm)를 2px/mm 로 그린 사각형과 같은 크기의 사물
    private val cardQuad = listOf(
        Vec2(420.0, 640.0),
        Vec2(420.0 + 171.2, 640.0),
        Vec2(420.0 + 171.2, 640.0 + 107.96),
        Vec2(420.0, 640.0 + 107.96)
    )
    private val cardObject = AiBox(180.0, 320.0, 180.0 + 171.2, 320.0 + 107.96, label = "cup", score = 0.8)

    private class Request(
        val referenceType: ReferenceType,
        val longHorizontal: Boolean,
        val orientationUserSet: Boolean,
        val handLengthCm: Double?,
        val width: Int,
        val height: Int
    )

    private class FakeEngine(
        var outcome: AiMeasureOutcome,
        private val block: CountDownLatch? = null,
        private val started: CountDownLatch? = null
    ) : AiEngine {
        val calls = AtomicInteger(0)
        @Volatile
        var lastRequest: Request? = null

        override fun analyze(
            context: Context,
            bitmap: Bitmap,
            referenceType: ReferenceType,
            longHorizontal: Boolean,
            orientationUserSet: Boolean,
            handLengthCm: Double?
        ): AiMeasureOutcome {
            calls.incrementAndGet()
            lastRequest = Request(referenceType, longHorizontal, orientationUserSet, handLengthCm, bitmap.width, bitmap.height)
            started?.countDown()
            block?.await(5, TimeUnit.SECONDS)
            return outcome
        }
    }

    private var engine: FakeEngine? = null

    @Before
    fun setUp() {
        context.getSharedPreferences("logiscam", Context.MODE_PRIVATE).edit().clear().commit()
        previewDir.mkdirs()
    }

    @After
    fun tearDown() {
        AiMeasureService.engine = MediaPipeAiEngine
        ShadowToast.reset()
    }

    private fun useEngine(fake: FakeEngine): FakeEngine {
        engine = fake
        AiMeasureService.engine = fake
        return fake
    }

    // ---------------------------------------------------------------- 도우미

    /** 합성 '창고 바닥 + 검지 + 텀블러' 사진입니다(대표님 개인 사진은 쓰지 않습니다). */
    private fun photoFile(w: Int = 900, h: Int = 1200): File {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        c.drawColor(Color.rgb(214, 208, 198)) // 회색 바닥
        c.drawRect(0f, h * 0.72f, w.toFloat(), h.toFloat(), Paint().apply { color = Color.rgb(188, 180, 166) })
        // 검지(살색 막대 + 손톱) — (300,700)~(300,850) 기준선이 검지 안에 놓이게
        val skin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(232, 186, 156) }
        c.drawRoundRect(RectF(252f, 640f, 348f, 910f), 44f, 44f, skin)
        c.drawRoundRect(RectF(276f, 668f, 324f, 716f), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(246, 220, 206) })
        // 텀블러(밝은 원통 + 파란 띠 + lid) — 사물 박스 (150,300)~(470,570)에 맞춤
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(242, 244, 247) }
        c.drawRoundRect(RectF(150f, 300f, 470f, 570f), 20f, 20f, body)
        c.drawRoundRect(RectF(150f, 300f, 470f, 336f), 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(47, 111, 235) })
        c.drawRoundRect(RectF(150f, 520f, 470f, 570f), 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(206, 214, 226) })
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 104, 124); style = Paint.Style.STROKE; strokeWidth = 6f
        }
        c.drawRoundRect(RectF(150f, 300f, 470f, 570f), 20f, 20f, outline)
        val f = File(context.cacheDir, "measure_capture_v010.jpg")
        f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it) }
        return f
    }

    private class Driver(val activity: MeasureActivity) {
        val decor: View = activity.window.decorView
        val density: Float = activity.resources.displayMetrics.density
        val mv: MeasureView = activity.findViewById(R.id.measureView)

        fun click(id: Int) {
            activity.findViewById<View>(id).performClick()
        }

        fun layout() {
            ShadowLooper.idleMainLooper()
            val w = decor.width
            val h = decor.height
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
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

        /** 백그라운드 추론(Dispatchers.Default)이 끝나 메인 루퍼로 돌아올 때까지 기다립니다. */
        fun awaitUntil(timeoutMs: Long = 6000, message: String, cond: () -> Boolean) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                ShadowLooper.idleMainLooper()
                if (cond()) return
                Thread.sleep(10)
            }
            ShadowLooper.idleMainLooper()
            assertTrue(message, cond())
        }
    }

    private fun launch(
        refType: String = "MY_INDEX_FINGER",
        handCm: String? = "7.5",
        language: String = "ko",
        photo: File = photoFile()
    ): Driver {
        val editor = context.getSharedPreferences("logiscam", Context.MODE_PRIVATE).edit().clear()
            .putString("app_language", language)
        if (handCm != null) {
            editor.putString("hand_len_index_finger", handCm).putString("hand_len_hand_span", "20.0")
        }
        editor.commit()
        val intent = Intent(context, MeasureActivity::class.java).apply {
            putExtra(MeasureActivity.EXTRA_PHOTO_PATH, photo.absolutePath)
            putExtra(MeasureActivity.EXTRA_REF_TYPE, refType)
        }
        val activity = Robolectric.buildActivity(MeasureActivity::class.java, intent).setup().get()
        return Driver(activity).also { it.layout() }
    }

    private fun handSuccess(
        hint: Boolean = true,
        refStart: Vec2 = fingerStart,
        refEnd: Vec2 = fingerEnd,
        box: AiBox = objectBox
    ): AiMeasureOutcome.Success = AiMeasureOutcome.Success(
        referencePoints = listOf(refStart, refEnd),
        objectBox = box,
        widthMm = 160.0,
        depthMm = 135.0,
        objectLabel = box.label,
        perspectiveHint = hint
    )

    private fun savePng(name: String, bitmap: Bitmap) {
        previewDir.mkdirs()
        FileOutputStream(File(previewDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun triggerAi(d: Driver) {
        d.click(R.id.btnAiAnalyze)
        d.awaitUntil(message = "AI 분석이 끝나야 합니다") {
            d.activity.findViewById<View>(R.id.aiLoading).visibility == View.GONE &&
                d.text(R.id.btnAiAnalyze) == d.activity.getString(R.string.measure_ai_button)
        }
        d.layout()
    }

    // ---------------------------------------------------------------- ① 레이아웃·문구 계약

    @Test
    fun layout_aiButtonSharesActionRow_loadingChipInPhoto_hintUnderStatus() {
        val layout = File("src/main/res/layout/activity_measure.xml").readText()
        // 버튼 3개(저장·다음·AI)가 한 52dp 실행 줄 안에 있습니다.
        val row = layout.substringAfter("android:id=\"@+id/measureActionRow\"").substringBefore("</LinearLayout>")
        assertTrue("btnAiAnalyze in action row", row.contains("android:id=\"@+id/btnAiAnalyze\""))
        assertTrue("btnMeasureStart in action row", row.contains("android:id=\"@+id/btnMeasureStart\""))
        assertTrue("btnSaveResult in action row", row.contains("android:id=\"@+id/btnSaveResult\""))
        assertTrue("action row keeps 52dp", Regex("measureActionRow[\\s\\S]*?android:layout_height=\"52dp\"").containsMatchIn(layout))
        // 로딩 칩은 사진 캔버스(FrameLayout) 안에 있고 터치를 가로채지 않습니다.
        val photoBlock = layout.substringAfter("android:id=\"@+id/measureView\"").substringBefore("<!-- 하단 카드 -->")
        assertTrue("aiLoading inside photo frame", photoBlock.contains("android:id=\"@+id/aiLoading\""))
        assertTrue(
            "로딩 칩은 안내 카드보다 위(z-order 나중)에 그려져야 합니다",
            layout.indexOf("android:id=\"@+id/aiLoading\"") > layout.indexOf("android:id=\"@+id/stepGuideCard\"")
        )
        val loading = layout.substringAfter("android:id=\"@+id/aiLoading\"").substringBefore("</LinearLayout>")
        assertTrue("loading not clickable", loading.contains("android:clickable=\"false\""))
        assertTrue("loading uses measure_ai_analyzing", loading.contains("@string/measure_ai_analyzing"))
        assertTrue("tvAiHint exists", layout.contains("android:id=\"@+id/tvAiHint\""))
        // AI 안내 줄은 상태 줄 바로 아래·값 칸 위에 있습니다.
        assertTrue(layout.indexOf("android:id=\"@+id/tvAiHint\"") > layout.indexOf("android:id=\"@+id/tvStatus\""))
        assertTrue(layout.indexOf("android:id=\"@+id/tvAiHint\"") < layout.indexOf("android:id=\"@+id/valueCellsRow\""))

        // 새 버튼 배경 drawable 이 있습니다.
        assertTrue(File("src/main/res/drawable/bg_btn_ai.xml").isFile)
        assertTrue(File("src/main/res/drawable/bg_ai_loading.xml").isFile)
    }

    @Test
    fun strings_aiKeysExistInAllFourLanguages_withExactKoreanPerspectiveHint() {
        val keys = listOf(
            "measure_ai_button", "measure_ai_analyzing", "measure_ai_perspective_hint", "measure_ai_hint_card",
            "measure_ai_fail_no_hand", "measure_ai_fail_low_confidence", "measure_ai_fail_hand_length",
            "measure_ai_fail_reference_short", "measure_ai_fail_no_object", "measure_ai_fail_invalid_size",
            "measure_ai_fail_reference_not_found", "measure_ai_fail_engine"
        )
        for (folder in listOf("values", "values-en", "values-zh-rCN", "values-mn")) {
            val xml = File("src/main/res/$folder/strings.xml").readText()
            for (key in keys) {
                assertTrue("$folder 에서 $key 누락", xml.contains("<string name=\"$key\">"))
                val value = Regex("<string name=\"$key\">(.*?)</string>").find(xml)?.groupValues?.get(1).orEmpty()
                assertTrue("$folder/$key 가 비어 있음", value.isNotBlank())
            }
        }
        val ko = context.getString(R.string.measure_ai_button)
        assertEquals("AI 자동 분석", ko)
        assertEquals("손과 사물을 같은 거리에 두면 오차가 줄어듭니다", context.getString(R.string.measure_ai_perspective_hint))
        assertEquals("AI 분석 중…", context.getString(R.string.measure_ai_analyzing))

        val en = File("src/main/res/values-en/strings.xml").readText()
        assertTrue(en.contains("Keep your hand and the object at the same distance to reduce error"))
        val zh = File("src/main/res/values-zh-rCN/strings.xml").readText()
        assertTrue(zh.contains("让手和物体保持相同距离，可减小误差"))
        val mn = File("src/main/res/values-mn/strings.xml").readText()
        assertTrue(mn.contains("Гар болон зүйлийг нэг зайд байлгавал алдаа багасна"))
    }

    // ---------------------------------------------------------------- ② 손 모드 성공

    @Test
    fun handSuccess_fillsReferenceBoxValuesAndPerspectiveHint_inOneGo() {
        val fake = useEngine(FakeEngine(handSuccess()))
        val d = launch()
        assertEquals("처음에는 수동 1단계", View.VISIBLE, d.activity.findViewById<View>(R.id.stepGuideCard).visibility)

        triggerAi(d)

        // 엔진에 사진·기준물·손 길이·방향 설정이 그대로 전달됐습니다.
        val req = fake.lastRequest
        assertNotNull(req)
        assertEquals(ReferenceType.MY_INDEX_FINGER, req!!.referenceType)
        assertEquals(7.5, req.handLengthCm!!, 1e-9)
        assertEquals(900, req.width)
        assertEquals(1200, req.height)

        // 3단계로 넘어가 저장 버튼이 보입니다.
        assertTrue("save button visible", d.visible(R.id.btnSaveResult))
        assertFalse("next button hidden in step 3", d.visible(R.id.btnMeasureStart))
        assertTrue("AI 버튼은 계속 보입니다", d.visible(R.id.btnAiAnalyze))
        assertTrue("기준 요약", d.text(R.id.tvRefSummary).startsWith("기준 내 손 (검지)"))
        assertTrue(d.text(R.id.tvRefSummary).contains("7.5 cm"))

        // 값 3칸: 가로 16.0 / 세로 13.5 cm, 높이는 비어 있음
        assertEquals("16.0", d.text(R.id.tvWidth))
        assertEquals("13.5", d.text(R.id.tvDepth))
        assertEquals("—", d.text(R.id.tvHeight))
        assertEquals("cm", d.text(R.id.tvWidthUnit))
        assertEquals("cm", d.text(R.id.tvDepthUnit))
        assertEquals(View.VISIBLE, d.activity.findViewById<View>(R.id.tvWidthApprox).visibility)
        assertEquals(View.VISIBLE, d.activity.findViewById<View>(R.id.tvDepthApprox).visibility)
        assertTrue("저장 가능", d.activity.findViewById<View>(R.id.btnSaveResult).isEnabled)

        // 사진 위: 파란 기준선(손가락 2점) + 초록 사물 박스 + 측정점 4개
        assertEquals(listOf(fingerStart, fingerEnd), d.mv.referencePoints())
        assertEquals(4, d.mv.measurementPoints().size)
        assertEquals(objectBox, d.mv.aiObjectBox)
        assertEquals(2, d.mv.activeSideIndex) // 다음 차례인 높이가 활성

        // 원근감 안내 문구(4개 언어 키)가 상태 줄 아래에 보입니다.
        assertTrue("tvAiHint visible", d.visible(R.id.tvAiHint))
        assertEquals("손과 사물을 같은 거리에 두면 오차가 줄어듭니다", d.text(R.id.tvAiHint))
        assertEquals(View.VISIBLE, d.activity.findViewById<View>(R.id.tvWidth).visibility)
    }

    @Test
    fun handSuccess_saveResultCarriesAiValuesToMain() {
        useEngine(FakeEngine(handSuccess()))
        val d = launch()
        triggerAi(d)
        d.click(R.id.btnSaveResult)
        d.awaitUntil(message = "저장이 끝나야 합니다") { d.activity.isFinishing }
        val shadow = shadowOf(d.activity)
        assertEquals(Activity.RESULT_OK, shadow.resultCode)
        val data = shadow.resultIntent
        assertNotNull(data)
        assertEquals(160.0, data.getDoubleExtra(MeasureActivity.RESULT_WIDTH_MM, -1.0), 0.01)
        assertEquals(135.0, data.getDoubleExtra(MeasureActivity.RESULT_DEPTH_MM, -1.0), 0.01)
        assertEquals("MY_INDEX_FINGER", data.getStringExtra(MeasureActivity.RESULT_REFERENCE) ?: "")
        assertEquals(7.5, data.getDoubleExtra(MeasureActivity.RESULT_HAND_CM, -1.0), 0.01)
        val imagePath = data.getStringExtra(MeasureActivity.RESULT_IMAGE_PATH)
        assertNotNull(imagePath)
        assertTrue(File(imagePath!!).isFile && File(imagePath).length() > 0)
    }

    // ---------------------------------------------------------------- ③ 로딩·비블로킹

    @Test
    fun analyzing_showsLoadingChipAndDisablesButton_whileEngineRunsInBackground() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val fake = useEngine(FakeEngine(handSuccess(), block = release, started = started))
        val d = launch()

        d.click(R.id.btnAiAnalyze)
        ShadowLooper.idleMainLooper()
        // UI 스레드는 막히지 않았고, 로딩 칩·버튼 글자가 진행을 보여 줍니다.
        assertTrue("loading chip visible", d.visible(R.id.aiLoading))
        assertEquals("AI 분석 중…", d.text(R.id.tvAiLoading))
        assertEquals("AI 분석 중…", d.text(R.id.btnAiAnalyze))
        assertFalse("AI 버튼 비활성", d.activity.findViewById<View>(R.id.btnAiAnalyze).isEnabled)
        assertTrue("AI 버튼 흐리게", d.activity.findViewById<View>(R.id.btnAiAnalyze).alpha < 0.9f)
        assertTrue("loading is not clickable", !d.activity.findViewById<View>(R.id.aiLoading).isClickable)
        // 백그라운드 스레드에서 엔진이 실제로 돌기 시작했습니다.
        assertTrue("engine started on background", started.await(3, TimeUnit.SECONDS))
        assertEquals(1, fake.calls.get())
        // 로딩 중에도 화면은 살아 있습니다(같은 순간 렌더 가능).
        savePng("v010_02_ai_loading_ko.png", d.render())

        // 분석이 끝나면 로딩 칩이 사라지고 결과가 채워집니다.
        release.countDown()
        d.awaitUntil(message = "분석 완료") { !d.visible(R.id.aiLoading) && d.visible(R.id.btnSaveResult) }
        d.layout()
        assertFalse("loading chip gone", d.visible(R.id.aiLoading))
        assertTrue("AI 버튼 다시 활성", d.activity.findViewById<View>(R.id.btnAiAnalyze).isEnabled)
        assertEquals("AI 자동 분석", d.text(R.id.btnAiAnalyze))
        assertEquals("16.0", d.text(R.id.tvWidth))
    }

    // ---------------------------------------------------------------- ④ 드래그 보정·되돌리기·수동 폴백

    @Test
    fun dragHandleAfterAi_updatesWidthAndBox_thenUndoFallsBackToManualTwoTaps() {
        useEngine(FakeEngine(handSuccess()))
        val d = launch()
        triggerAi(d)
        assertEquals("16.0", d.text(R.id.tvWidth))
        assertEquals(objectBox, d.mv.aiObjectBox)

        // 오른쪽 가운데 점(사진 470,435)을 잡아 오른쪽(사진 550,435)으로 끌면 폭 400px → 20.0cm
        val from = d.mv.imageToScreen(Vec2(470.0, 435.0))
        val to = d.mv.imageToScreen(Vec2(550.0, 435.0))
        d.mv.dispatchTouchEvent(MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, from.x.toFloat(), from.y.toFloat(), 0))
        d.mv.dispatchTouchEvent(MotionEvent.obtain(0L, 20L, MotionEvent.ACTION_MOVE, to.x.toFloat(), to.y.toFloat(), 0))
        d.mv.dispatchTouchEvent(MotionEvent.obtain(0L, 40L, MotionEvent.ACTION_UP, to.x.toFloat(), to.y.toFloat(), 0))
        d.layout()
        assertEquals("끌어 보정한 가로", "20.0", d.text(R.id.tvWidth))
        assertEquals("세로는 그대로", "13.5", d.text(R.id.tvDepth))
        val box = d.mv.aiObjectBox
        assertNotNull("사물 박스가 따라와야 합니다", box)
        assertEquals(150.0, box!!.left, 0.01)
        assertEquals(550.0, box.right, 0.01)
        assertEquals(270.0, box.heightPx, 0.01)
        assertTrue("보정 중에도 AI 안내 유지", d.visible(R.id.tvAiHint))

        // 되돌리기 1번: 점 3개 → 박스·안내 걷힘, 세로 값 비워짐(수동 흐름과 동일)
        d.click(R.id.btnUndo)
        d.layout()
        assertEquals(3, d.mv.measurementPoints().size)
        assertNull("점이 4개 미만이면 박스 없음", d.mv.aiObjectBox)
        assertFalse("AI 안내 걷힘", d.visible(R.id.tvAiHint))
        assertEquals("—", d.text(R.id.tvDepth))
        assertEquals("20.0", d.text(R.id.tvWidth))

        // 두 번째 되돌리기: 점 2개 → 가로 값은 남고 세로 칸이 활성
        d.click(R.id.btnUndo)
        d.layout()
        assertEquals(2, d.mv.measurementPoints().size)
        assertEquals("20.0", d.text(R.id.tvWidth))
        assertTrue("세로 프롬프트: ${d.text(R.id.tvStatus)}", d.text(R.id.tvStatus).contains("세로: 시작점을 누르세요"))

        // 세 번째 되돌리기: 점 1개 → 가로 값도 비워지고, 남은 첫 점의 끝점을 이어서 찍으라는 안내
        d.click(R.id.btnUndo)
        d.layout()
        assertEquals("—", d.text(R.id.tvWidth))
        assertTrue("수동 안내로 복귀: ${d.text(R.id.tvStatus)}", d.text(R.id.tvStatus).contains("가로:"))

        // 네 번째 되돌리기: 점 0개 → 3단계에 남지만 저장은 비활성
        d.click(R.id.btnUndo)
        d.layout()
        assertTrue("점 0개", d.mv.measurementPoints().isEmpty())
        assertFalse("저장 비활성", d.activity.findViewById<View>(R.id.btnSaveResult).isEnabled)

        // 다섯 번째 되돌리기: 손가락 2탭 단계(HAND_REF)로 돌아가고 저장 버튼이 숨습니다.
        d.click(R.id.btnUndo)
        d.layout()
        assertFalse("저장 버튼 숨김", d.visible(R.id.btnSaveResult))
        assertTrue("손가락 2탭 안내: ${d.text(R.id.tvStatus)}", d.text(R.id.tvStatus).contains("한쪽 끝을 누르세요"))

        // 수동 2탭으로 처음부터: 손가락 두 점 → 물체 가로·세로 두 점씩
        d.mv.onTap?.invoke(Vec2(300.0, 700.0))
        d.mv.onTap?.invoke(Vec2(300.0, 850.0))
        d.layout()
        assertTrue("수동 2탭으로 3단계 진입", d.visible(R.id.btnSaveResult))
        d.mv.onTap?.invoke(Vec2(200.0, 400.0))
        d.mv.onTap?.invoke(Vec2(520.0, 400.0))
        d.mv.onTap?.invoke(Vec2(600.0, 300.0))
        d.mv.onTap?.invoke(Vec2(600.0, 570.0))
        d.layout()
        assertEquals("16.0", d.text(R.id.tvWidth))
        assertEquals("13.5", d.text(R.id.tvDepth))
        assertTrue("수동 재측정 저장 가능", d.activity.findViewById<View>(R.id.btnSaveResult).isEnabled)
        assertNull("수동 측정에서는 사물 박스 없음", d.mv.aiObjectBox)
    }

    // ---------------------------------------------------------------- ⑤ 실패 → 수동 흐름 유지

    @Test
    fun failure_showsHonestMessageAndToast_thenManualTwoTapFlowStillWorks() {
        useEngine(FakeEngine(AiMeasureOutcome.Failure(AiMeasureFailure.NO_OBJECT)))
        val d = launch()
        triggerAi(d)

        // 1단계에 그대로 있고, 실패 사유가 안내 줄과 토스트에 정직하게 나옵니다.
        assertEquals(View.VISIBLE, d.activity.findViewById<View>(R.id.stepGuideCard).visibility)
        assertTrue("다음 버튼 그대로", d.visible(R.id.btnMeasureStart))
        assertTrue("AI 분석 버튼 그대로", d.visible(R.id.btnAiAnalyze))
        assertTrue("실패 안내 보임", d.visible(R.id.tvAiHint))
        assertEquals(d.activity.getString(R.string.measure_ai_fail_no_object), d.text(R.id.tvAiHint))
        assertEquals(d.activity.getColor(R.color.warn), d.activity.findViewById<TextView>(R.id.tvAiHint).currentTextColor)
        assertEquals(d.activity.getString(R.string.measure_ai_fail_no_object), ShadowToast.getTextOfLatestToast())
        assertTrue("점은 아직 없음", d.mv.measurementPoints().isEmpty())
        assertNull("박스 없음", d.mv.aiObjectBox)
        savePng("v010_03_ai_fail_ko.png", d.render())

        // 이어서 기존 수동 2탭 흐름을 그대로 완주합니다.
        d.click(R.id.btnMeasureStart) // 1단계 → 손가락 2탭
        d.layout()
        d.mv.onTap?.invoke(Vec2(300.0, 700.0))
        d.layout()
        assertFalse("수동 점을 찍으면 지난 AI 안내는 걷힙니다", d.visible(R.id.tvAiHint))
        d.mv.onTap?.invoke(Vec2(300.0, 850.0))
        d.mv.onTap?.invoke(Vec2(150.0, 435.0))
        d.mv.onTap?.invoke(Vec2(470.0, 435.0))
        d.mv.onTap?.invoke(Vec2(310.0, 300.0))
        d.mv.onTap?.invoke(Vec2(310.0, 570.0))
        d.layout()
        assertTrue(d.visible(R.id.btnSaveResult))
        assertEquals("16.0", d.text(R.id.tvWidth))
        assertEquals("13.5", d.text(R.id.tvDepth))
    }

    @Test
    fun failure_engineUnavailable_usesManualMessage() {
        useEngine(FakeEngine(AiMeasureOutcome.Failure(AiMeasureFailure.ENGINE_UNAVAILABLE)))
        val d = launch()
        triggerAi(d)
        assertEquals(d.activity.getString(R.string.measure_ai_fail_engine), d.text(R.id.tvAiHint))
        assertTrue(d.visible(R.id.btnMeasureStart))
    }

    // ---------------------------------------------------------------- ⑥ 손 길이 없음

    @Test
    fun missingHandLength_opensHandLengthSheetWithoutCallingEngine() {
        val fake = useEngine(FakeEngine(handSuccess()))
        val d = launch(handCm = null)
        d.click(R.id.btnAiAnalyze)
        ShadowLooper.idleMainLooper()
        d.layout()

        assertEquals("엔진을 부르지 않아야 합니다", 0, fake.calls.get())
        assertNotNull("손 길이 입력 시트가 열려야 합니다", ShadowDialog.getLatestDialog())
        assertEquals(d.activity.getString(R.string.measure_ai_fail_hand_length), d.text(R.id.tvAiHint))
        assertTrue("1단계 유지", d.visible(R.id.btnMeasureStart))
        assertEquals("AI 자동 분석", d.text(R.id.btnAiAnalyze))
        assertFalse("로딩 칩 없음", d.visible(R.id.aiLoading))
    }

    // ---------------------------------------------------------------- ⑦ 카드 모드

    @Test
    fun cardSuccess_fillsCornersAndPlaneValues_withCardHint() {
        val fake = useEngine(
            FakeEngine(
                AiMeasureOutcome.Success(
                    referencePoints = cardQuad,
                    objectBox = cardObject,
                    widthMm = 85.6,
                    depthMm = 53.98,
                    objectLabel = "cup",
                    perspectiveHint = false
                )
            )
        )
        val d = launch(refType = "CARD", handCm = "7.5")
        triggerAi(d)

        assertEquals(ReferenceType.CARD, fake.lastRequest!!.referenceType)
        assertTrue(d.visible(R.id.btnSaveResult))
        // 파란 기준선 = 카드 네 모서리(4점), 초록 사물 박스
        assertEquals(4, d.mv.referencePoints().size)
        assertEquals(cardQuad, d.mv.referencePoints())
        assertEquals(cardObject, d.mv.aiObjectBox)
        // 85.6mm·53.98mm → 10cm 미만은 mm로 표시(기존 formatDistance 규칙)
        assertEquals("86", d.text(R.id.tvWidth))
        assertEquals("54", d.text(R.id.tvDepth))
        assertEquals("mm", d.text(R.id.tvWidthUnit))
        assertEquals("mm", d.text(R.id.tvDepthUnit))
        // 카드 모드 안내는 손 원근감 문구가 아니라 카드용 안내입니다.
        assertEquals(d.activity.getString(R.string.measure_ai_hint_card), d.text(R.id.tvAiHint))
        assertTrue(d.activity.findViewById<View>(R.id.btnSaveResult).isEnabled)
    }

    @Test
    fun cardFailure_referenceNotFound_keepsManualCornerFlow() {
        useEngine(FakeEngine(AiMeasureOutcome.Failure(AiMeasureFailure.REFERENCE_NOT_FOUND)))
        val d = launch(refType = "A4", handCm = "7.5")
        triggerAi(d)
        assertEquals(d.activity.getString(R.string.measure_ai_fail_reference_not_found), d.text(R.id.tvAiHint))
        assertTrue(d.visible(R.id.btnMeasureStart))
        assertEquals("다음: 네 모서리 찍기", d.text(R.id.btnMeasureStart))
        // 수동 네 모서리 단계로 그대로 들어갈 수 있습니다.
        d.click(R.id.btnMeasureStart)
        d.layout()
        assertTrue("수동 모서리 단계", d.text(R.id.tvStatus).isNotEmpty())
        assertFalse(d.visible(R.id.btnSaveResult))
    }

    // ---------------------------------------------------------------- ⑧ 실제 엔진의 정직한 실패

    @Test
    fun realMediaPipeEngine_onJvmWithoutNativeLibrary_failsHonestlyInsteadOfCrashing() {
        AiMeasureService.engine = MediaPipeAiEngine
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val outcome = AiMeasureService.analyze(
            context, bitmap, ReferenceType.MY_INDEX_FINGER, longHorizontal = true, orientationUserSet = false, handLengthCm = 7.5
        )
        // JVM에는 안드로이드용 MediaPipe 네이티브 라이브러리가 없으므로 성공할 수 없습니다.
        // 죽지 않고 실패 사유(엔진 사용 불가·손 없음·치수 불가 중 하나)를 돌려주는 것만 확인합니다.
        assertTrue("실패로 돌아와야 합니다: $outcome", outcome is AiMeasureOutcome.Failure)
    }

    // ---------------------------------------------------------------- ⑨ 미리보기 렌더 + 글자 잘림·겹침 검사

    private fun assertAiLayoutNoClippingOrOverlap(d: Driver, label: String) {
        val ai = d.activity.findViewById<TextView>(R.id.btnAiAnalyze)
        val row = d.activity.findViewById<LinearLayout>(R.id.measureActionRow)
        assertTrue("$label AI 버튼 lineCount=1", ai.lineCount == 1)
        assertTrue("$label AI 글자 폭 ${ai.layout.getLineWidth(0)} <= 뷰 ${ai.width}", ai.layout.getLineWidth(0) <= ai.width + 0.5f)
        assertTrue("$label AI 버튼 높이 > 0", ai.height > 0)
        assertTrue("$label AI 버튼이 실행 줄 안", ai.left >= 0 && ai.right <= row.width && ai.bottom <= row.height)
        val primary = if (d.visible(R.id.btnSaveResult)) d.activity.findViewById<TextView>(R.id.btnSaveResult)
        else d.activity.findViewById<TextView>(R.id.btnMeasureStart)
        if (primary.visibility == View.VISIBLE) {
            assertTrue("$label 주 버튼 lineCount=1", primary.lineCount == 1)
            assertTrue(
                "$label 주 버튼 글자 폭 ${primary.layout.getLineWidth(0)} <= 뷰 ${primary.width}",
                primary.layout.getLineWidth(0) <= primary.width + 0.5f
            )
            assertTrue("$label AI 버튼과 주 버튼이 겹치지 않음", ai.right <= primary.left)
        }
        val hint = d.activity.findViewById<TextView>(R.id.tvAiHint)
        if (hint.visibility == View.VISIBLE) {
            assertTrue("$label 안내 줄 1~2줄 (${hint.lineCount})", hint.lineCount in 1..2)
            assertTrue("$label 안내 줄 잘리지 않음", hint.layout.getLineWidth(0) <= hint.width + 0.5f)
            val values = d.activity.findViewById<View>(R.id.valueCellsRow)
            assertTrue("$label 안내 줄이 값 칸과 겹치지 않음", hint.bottom <= values.top)
        }
        for ((numberId, cellId) in listOf(R.id.tvWidth to R.id.cellWidth, R.id.tvDepth to R.id.cellDepth, R.id.tvHeight to R.id.cellHeight)) {
            val number = d.activity.findViewById<TextView>(numberId)
            val cell = d.activity.findViewById<View>(cellId)
            assertTrue(
                "$label 숫자 한 줄 (id=$numberId, text='${number.text}', lines=${number.lineCount}, w=${number.width}, h=${number.height})",
                number.lineCount == 1
            )
            assertTrue("$label 숫자가 칸 안에", number.width > 0 && number.right <= cell.width + 0.5f)
        }
        // 실행 줄이 화면 밖으로 나가지 않고 사진 캔버스가 남아 있습니다.
        assertTrue("$label 캔버스 높이 ${d.mv.height / d.density}dp >= 240dp", d.mv.height / d.density >= 240f)
        assertTrue("$label 실행 줄이 화면 아래 안에", row.bottom <= d.decor.height)
    }

    @Test
    fun preview_aiMeasureSuccess_ko() {
        useEngine(FakeEngine(handSuccess()))
        val d = launch()
        triggerAi(d)
        assertAiLayoutNoClippingOrOverlap(d, "ko")
        val bitmap = d.render()
        savePng("v010_01_ai_measure_ko.png", bitmap)
        val file = File(previewDir, "v010_01_ai_measure_ko.png")
        assertTrue("미리보기 PNG 저장", file.isFile && file.length() > 20_000)
        assertFalse("검은 빈 화면이 아님", bitmap.getPixel(bitmap.width / 2, bitmap.height / 3) == Color.BLACK)
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS-w384dp-h780dp-xxhdpi")
    fun preview_aiMeasureSuccess_en() {
        val d = renderLocalizedSuccess("en")
        savePng("v010_04_ai_measure_en.png", d.render())
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w384dp-h780dp-xxhdpi")
    fun preview_aiMeasureSuccess_zh() {
        val d = renderLocalizedSuccess("zh")
        savePng("v010_05_ai_measure_zh.png", d.render())
    }

    @Test
    @Config(sdk = [34], qualifiers = "mn-rMN-w384dp-h780dp-xxhdpi")
    fun preview_aiMeasureSuccess_mn() {
        val d = renderLocalizedSuccess("mn")
        savePng("v010_06_ai_measure_mn.png", d.render())
    }

    private fun renderLocalizedSuccess(language: String): Driver {
        useEngine(FakeEngine(handSuccess()))
        val d = launch(language = language)
        triggerAi(d)
        // 언어별로 버튼·안내 문구가 그 언어 리소스로 바뀌었는지 확인합니다.
        assertEquals(d.activity.getString(R.string.measure_ai_button), d.text(R.id.btnAiAnalyze))
        assertEquals(d.activity.getString(R.string.measure_ai_perspective_hint), d.text(R.id.tvAiHint))
        assertEquals("16.0", d.text(R.id.tvWidth))
        assertEquals("13.5", d.text(R.id.tvDepth))
        assertAiLayoutNoClippingOrOverlap(d, language)
        return d
    }

    @Test
    fun preview_loadingAndFailureStates_ko() {
        // 로딩 상태는 별도 테스트에서 이미 저장하지만, 여기서는 실패 화면의 글자 잘림만 확인합니다.
        useEngine(FakeEngine(AiMeasureOutcome.Failure(AiMeasureFailure.NO_HAND)))
        val d = launch()
        triggerAi(d)
        val hint = d.activity.findViewById<TextView>(R.id.tvAiHint)
        assertTrue("실패 문구가 보임", hint.visibility == View.VISIBLE)
        assertTrue("실패 문구 잘림 없음", hint.layout.getLineWidth(0) <= hint.width + 0.5f)
        assertTrue("실패 문구 1~2줄 (${hint.lineCount})", hint.lineCount in 1..2)
        assertTrue("실패 안내가 값 칸과 겹치지 않음", hint.bottom <= d.activity.findViewById<View>(R.id.valueCellsRow).top)
        assertEquals(d.activity.getString(R.string.measure_ai_fail_no_hand), d.text(R.id.tvAiHint))
    }
}
