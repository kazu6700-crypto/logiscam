package com.brinworks.logiscam

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Size
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.BeforeAfterPlan
import com.brinworks.logiscam.core.ClockReading
import com.brinworks.logiscam.core.ClockSource
import com.brinworks.logiscam.core.ExportPlan
import com.brinworks.logiscam.core.LevelGuide
import com.brinworks.logiscam.core.LevelIndicator
import com.brinworks.logiscam.core.LevelReading
import com.brinworks.logiscam.core.PhotoMeasurement
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.SessionExportPlan
import com.brinworks.logiscam.core.SessionShot
import com.brinworks.logiscam.core.ShotAdvice
import com.brinworks.logiscam.core.ShotQuality
import com.brinworks.logiscam.core.ShotIssueKind
import com.brinworks.logiscam.core.ShareConfirm
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.StampSize
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.core.ZoomControl
import com.brinworks.logiscam.ui.CameraOverlayView
import com.brinworks.logiscam.ui.HandLengthSheet
import com.brinworks.logiscam.ui.ShutterButton
import com.brinworks.logiscam.ui.WatermarkPreviewView
import com.brinworks.logiscam.util.AndroidCaptureClock
import com.brinworks.logiscam.util.BeforeAfterComposer
import com.brinworks.logiscam.util.CapturedJpeg
import com.brinworks.logiscam.util.ExportStore
import com.brinworks.logiscam.util.HandReferenceStore
import com.brinworks.logiscam.util.LocaleHelper
import com.brinworks.logiscam.util.PdfReportWriter
import com.brinworks.logiscam.util.PhotoStore
import com.brinworks.logiscam.util.ShareHelper
import com.brinworks.logiscam.util.ShotQualityAnalyzer
import com.brinworks.logiscam.util.WatermarkRenderer
import com.brinworks.logiscam.util.ZipReportWriter
import com.brinworks.logiscam.util.imageProxyToJpeg
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.min

/**
 * 린캠 메인 화면 v0.4.0 (ui_benchmark_v1.md §5.1~§5.4).
 *
 * - 뷰파인더가 화면 끝까지 차지하고, 상단바 56dp(앱 이름 + 아이콘 3개), 하단 독(세그먼트 44 + 슬롯 48 + 셔터 줄 88).
 * - 상시 안내문 0줄. 경고는 조건부 pill 1개(4초), 장수 배지는 1장 이상일 때만.
 * - 템플릿(스탬프)·현장/메모는 시트로 옮겼고, ⋮ 시트에 격자 토글·도움말·오차 안내·PRO 진입점이 있습니다.
 * - 수익화 자리: 레이아웃의 proBadgeSlot·adSlot 은 지금 숨김이며, 결제·광고 SDK·서버 호출은 없습니다.
 */
class MainActivity : AppCompatActivity() {

    private enum class Mode { DATE, PHOTO }

    private data class ShotAssets(
        val originalBytes: ByteArray?,
        val stampedBytes: ByteArray,
        val originalUri: Uri?,
        val stampedUri: Uri?
    )

    companion object {
        /** 경고 pill 표시 시간과 재판정 간격 (§5.1) */
        private const val WARN_SHOW_MS = 4_000L
        private const val WARN_EVERY_MS = 8_000L
    }

    // 상단바
    private lateinit var btnTorch: View
    private lateinit var btnTorchIcon: ImageView
    private lateinit var btnFlip: View
    private lateinit var btnMore: View
    // 뷰파인더
    private lateinit var previewView: PreviewView
    private lateinit var cameraOverlay: CameraOverlayView
    private lateinit var watermarkPreview: WatermarkPreviewView
    private lateinit var tvWarnPill: TextView
    private lateinit var btnCountBadge: TextView
    private lateinit var permCard: LinearLayout
    private lateinit var btnGrantPerm: TextView
    // 하단 독
    private lateinit var btnModeDate: TextView
    private lateinit var btnModePhoto: TextView
    private lateinit var btnModeAr: TextView
    private lateinit var tvPhotoHint: TextView
    private lateinit var btnThumb: View
    private lateinit var ivThumb: ImageView
    private lateinit var ivThumbEmpty: ImageView
    private lateinit var tvThumbCount: TextView
    private lateinit var btnShutter: ShutterButton
    private lateinit var btnStamp: View
    private lateinit var ivStampIcon: ImageView
    // v0.4.2: 뷰파인더 하단 줌 배율 선택 바 · 사진 측정 모드 1줄 안내 pill
    private lateinit var zoomBar: LinearLayout
    private lateinit var tvZoomReadout: TextView
    private lateinit var btnZoom06: TextView
    private lateinit var btnZoom1: TextView
    private lateinit var btnZoom2: TextView
    private lateinit var btnZoom3: TextView
    private lateinit var tvPhotoGuidePill: TextView

    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var cameraReady = false
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var torchOn = false
    private var mode = Mode.DATE
    private var isCapturing = false

    // v0.4.2 줌: 기기 ZoomState 범위에서 골라낸 배율만 버튼으로 보여 줍니다.
    private var supportedZoomRatios: List<Float> = emptyList()
    private var currentZoomRatio: Float = ZoomControl.DEFAULT_RATIO
    private var pendingResetZoom = false

    // v0.4.4: 뷰파인더 오른쪽 투명 스택(격자·스탬프 편집)·하단 독·스탬프 글자 크기
    private lateinit var bottomDock: View
    private lateinit var rightStack: View
    private lateinit var btnQuickGrid: View
    private lateinit var ivQuickGrid: ImageView
    private lateinit var btnQuickStamp: View
    private var stampSize: StampSize = StampSize.DEFAULT

    // 현장·메모 데이터 (v0.4.0: 입력칸 대신 시트에서 편집)
    private var template: WatermarkTemplate = WatermarkTemplate.INBOUND_CHECK
    private var siteName: String = ""
    private var memo: String = ""
    private var gridOn = false

    // 기준물(사진 측정 모드 시트에서 고름)
    private var refType: ReferenceType = ReferenceType.SHIPPING_LABEL
    private var longHorizontal: Boolean = true

    /** 이번 실행(세션)에서 찍은 사진 목록과 실제 바이트입니다. 앱을 끄면 사라집니다. */
    private val session = ShotSession()
    private val assets = HashMap<Int, ShotAssets>()
    private val thumbCache = HashMap<Int, Bitmap>()

    private val language: AppLanguage
        get() = AppLanguage.fromTag(resources.configuration.locales[0].language) ?: AppLanguage.KOREAN

    private val prefs by lazy { getSharedPreferences("logiscam", MODE_PRIVATE) }

    /** v0.4.3: 내 손(검지 / 한 뼘) 길이(cm) 로컬 저장소입니다. */
    private val handStore by lazy { HandReferenceStore(prefs) }

    // v0.4.2 핀치 줌: 두 손가락으로 벌리면 배율을 바꿉니다.
    private val scaleDetector by lazy {
        ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!cameraReady || !hasCameraPermission()) return false
                val state = camera?.cameraInfo?.zoomState?.value ?: return false
                val next = currentZoomRatio * detector.scaleFactor
                applyZoomRatio(ZoomControl.clamp(next, state.minZoomRatio, state.maxZoomRatio))
                return true
            }
        })
    }

    // 촬영 보조(팰린): 수평 가이드와 저조도·흔들림 경고. 촬영은 막지 않고 조건부 pill로만 안내합니다.
    private var sensorManager: SensorManager? = null
    private var smoothedLevel: LevelReading? = null
    private var levelGuide: LevelGuide? = null
    private var shotAdvice: ShotAdvice? = null
    private val shotState = ShotQualityAnalyzer.State()
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    // 라이브 워터마크 시계: 1초마다 갱신합니다.
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTicker = object : Runnable {
        override fun run() {
            refreshLiveWatermark()
            if (mode == Mode.DATE && !isFinishing) {
                val delay = 1000L - (System.currentTimeMillis() % 1000L)
                clockHandler.postDelayed(this, delay.coerceAtLeast(50L))
            }
        }
    }

    // 조건부 경고 pill: 8초 간격으로 판정하고, 띄우면 4초 뒤에 숨깁니다.
    private val warnHandler = Handler(Looper.getMainLooper())
    private var warnVisible = false
    private val warnHide = Runnable {
        tvWarnPill.visibility = View.GONE
        warnVisible = false
    }
    private val warnEvaluator = object : Runnable {
        override fun run() {
            evaluateWarning()
            warnHandler.postDelayed(this, WARN_EVERY_MS)
        }
    }

    private val levelListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val reading = LevelIndicator.fromGravity(
                event.values[0].toDouble(), event.values[1].toDouble(), event.values[2].toDouble()
            ) ?: return
            val smoothed = LevelIndicator.smooth(smoothedLevel, reading)
            smoothedLevel = smoothed
            levelGuide = LevelIndicator.evaluate(smoothed)
            updateLevelOverlay()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permCard.visibility = View.GONE
            startCamera()
        } else {
            cameraReady = false
            updatePermissionUi()
        }
    }

    private val measureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            handleMeasureResult(result.data)
        } else {
            resetShutter()
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            captureNow()
        } else {
            showSnack(getString(R.string.storage_permission_needed))
        }
    }

    private val arLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // v0.4.3: AR 화면에 카메라를 넘기려고 미리 풀어 둔 CameraX 카메라를 다시 붙입니다.
        if (hasCameraPermission()) {
            try { startCamera() } catch (_: Throwable) { }
        }
        if (result.resultCode == ARMeasureActivity.RESULT_SWITCH_TO_PHOTO) {
            setMode(Mode.PHOTO)
            showSnack(getString(R.string.ar_unsupported_toast))
        } else {
            applyModeStyle()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        cameraOverlay = findViewById(R.id.cameraOverlay)
        watermarkPreview = findViewById(R.id.watermarkPreview)
        tvWarnPill = findViewById(R.id.tvWarnPill)
        btnCountBadge = findViewById(R.id.btnCountBadge)
        permCard = findViewById(R.id.permCard)
        btnGrantPerm = findViewById(R.id.btnGrantPerm)
        btnTorch = findViewById(R.id.btnTorch)
        btnTorchIcon = findViewById(R.id.btnTorchIcon)
        btnFlip = findViewById(R.id.btnFlip)
        btnMore = findViewById(R.id.btnMore)
        btnModeDate = findViewById(R.id.btnModeDate)
        btnModePhoto = findViewById(R.id.btnModePhoto)
        btnModeAr = findViewById(R.id.btnModeAr)
        tvPhotoHint = findViewById(R.id.tvPhotoHint)
        btnThumb = findViewById(R.id.btnThumb)
        ivThumb = findViewById(R.id.ivThumb)
        ivThumbEmpty = findViewById(R.id.ivThumbEmpty)
        tvThumbCount = findViewById(R.id.tvThumbCount)
        btnShutter = findViewById(R.id.btnShutter)
        btnStamp = findViewById(R.id.btnStamp)
        ivStampIcon = findViewById(R.id.ivStampIcon)
        zoomBar = findViewById(R.id.zoomBar)
        tvZoomReadout = findViewById(R.id.tvZoomReadout)
        btnZoom06 = findViewById(R.id.btnZoom06)
        btnZoom1 = findViewById(R.id.btnZoom1)
        btnZoom2 = findViewById(R.id.btnZoom2)
        btnZoom3 = findViewById(R.id.btnZoom3)
        tvPhotoGuidePill = findViewById(R.id.tvPhotoGuidePill)
        bottomDock = findViewById(R.id.bottomDock)
        rightStack = findViewById(R.id.rightStack)
        btnQuickGrid = findViewById(R.id.btnQuickGrid)
        ivQuickGrid = findViewById(R.id.ivQuickGrid)
        btnQuickStamp = findViewById(R.id.btnQuickStamp)

        // 저장된 설정 복원 (v0.4.4: 메모 기본값 없음 — 비어 있으면 메모 줄이 찍히지 않습니다)
        template = WatermarkTemplate.fromId(prefs.getString("wm_template", null))
        siteName = prefs.getString("wm_site", "") ?: ""
        // v0.4.3 이하에서 자동으로 박혔을 수 있는 기본 메모("이상 없음" 등)는 빈 값으로 시작합니다.
        val savedMemo = WatermarkComposer.migrateStoredMemo(prefs.getString("wm_memo", ""))
        memo = savedMemo
        if (savedMemo != (prefs.getString("wm_memo", "") ?: "")) {
            prefs.edit().putString("wm_memo", savedMemo).apply()
        }
        stampSize = StampSize.fromStep(prefs.getInt(StampSize.PREFS_KEY, StampSize.DEFAULT.step))
        gridOn = prefs.getBoolean("grid_on", false)
        refType = ReferenceType.entries.firstOrNull { it.name == prefs.getString("ref_type", null) }
            ?: ReferenceType.SHIPPING_LABEL
        longHorizontal = prefs.getBoolean("ref_long_horizontal", true)

        styleTorchButton()
        updatePermissionUi()

        btnTorch.setOnClickListener { toggleTorch() }
        btnFlip.setOnClickListener { flipCamera() }
        btnMore.setOnClickListener { openMoreSheet() }
        btnGrantPerm.setOnClickListener { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
        btnModeDate.setOnClickListener { setMode(Mode.DATE) }
        btnModePhoto.setOnClickListener { setMode(Mode.PHOTO) }
        btnModeAr.setOnClickListener { openArRuler() }
        btnQuickGrid.setOnClickListener {
            setGridEnabled(!gridOn)
            styleQuickGrid()
        }
        btnQuickStamp.setOnClickListener {
            if (mode == Mode.DATE) openStampSheet() else openReferenceSheet()
        }
        btnThumb.setOnClickListener { openExportSheet(null) }
        btnCountBadge.setOnClickListener { openExportSheet(null) }
        btnShutter.setOnClickListener { onShutterClicked() }
        btnStamp.setOnClickListener {
            if (mode == Mode.DATE) openStampSheet() else openReferenceSheet()
        }
        // v0.4.2 줌 버튼: 눌린 즉시 CameraControl.setZoomRatio로 적용합니다.
        btnZoom06.setOnClickListener { applyZoomRatio(0.6f) }
        btnZoom1.setOnClickListener { applyZoomRatio(1f) }
        btnZoom2.setOnClickListener { applyZoomRatio(2f) }
        btnZoom3.setOnClickListener { applyZoomRatio(3f) }
        bottomDock.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyBottomDockInset() }

        updateSessionUi()
        AndroidCaptureClock.read(this) // Establish a session wall/monotonic anchor.
        setMode(Mode.DATE)

        // 첫 실행(날짜 모드): 코치마크 시트 1회 → 확인 후 카메라 권한 요청.
        if (!prefs.getBoolean("coach_date_v1", false)) {
            prefs.edit().putBoolean("coach_date_v1", true).apply()
            showCoachSheet { ensureCameraPermission() }
        } else {
            ensureCameraPermission()
        }
    }

    override fun onResume() {
        super.onResume()
        shotState.reset()
        registerLevelSensor()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraReady = false
        }
        updatePermissionUi()
        applyModeStyle()
        if (mode == Mode.DATE) {
            clockHandler.removeCallbacks(clockTicker)
            clockHandler.post(clockTicker)
        }
        warnHandler.removeCallbacks(warnEvaluator)
        warnHandler.postDelayed(warnEvaluator, 400L)
    }

    override fun onPause() {
        clockHandler.removeCallbacks(clockTicker)
        warnHandler.removeCallbacks(warnEvaluator)
        warnHandler.removeCallbacks(warnHide)
        warnVisible = false
        tvWarnPill.visibility = View.GONE
        unregisterLevelSensor()
        super.onPause()
    }

    override fun onDestroy() {
        analysisExecutor.shutdown()
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // v0.4.2 핀치 줌: 카메라가 준비됐을 때만 두 손가락 제스처를 배율에 반영합니다.
        if (cameraReady && hasCameraPermission()) {
            try { scaleDetector.onTouchEvent(ev) } catch (_: Throwable) { }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun registerLevelSensor() {
        val manager = sensorManager
            ?: (getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.also { sensorManager = it }
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: return
        smoothedLevel = null
        manager.registerListener(levelListener, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    private fun unregisterLevelSensor() {
        sensorManager?.unregisterListener(levelListener)
    }

    // ------------------------------------------------------------------ 조건부 경고 pill · 수평계

    /** 수평계 선: 기울기 > 2° (또는 상하 기울어짐)일 때만, ±1° 안이면 accent 그 외 warn. */
    private fun updateLevelOverlay() {
        val reading = smoothedLevel
        val guide = levelGuide
        if (reading == null || guide == null || mode != Mode.DATE || !cameraReady) {
            cameraOverlay.levelVisible = false
            return
        }
        val roll = abs(reading.rollDeg)
        val pitchOff = !guide.onTarget && guide.direction == null
        val visible = roll > 2.0 || pitchOff
        cameraOverlay.levelVisible = visible
        cameraOverlay.levelAccent = roll <= 1.0
    }

    private fun currentWarningText(): String? {
        val advice = shotAdvice
        if (advice != null && !advice.ok) {
            return when (advice.primary?.kind) {
                ShotIssueKind.LOW_LIGHT -> getString(R.string.warn_dark)
                ShotIssueKind.OVEREXPOSED -> getString(R.string.warn_bright)
                ShotIssueKind.BLURRY, ShotIssueKind.SHAKY -> getString(R.string.warn_shaky)
                null -> null
            }
        }
        val guide = levelGuide
        if (guide != null && !guide.onTarget) return getString(R.string.warn_tilt)
        return null
    }

    private fun evaluateWarning() {
        if (mode != Mode.DATE || !cameraReady || isFinishing || warnVisible) return
        val text = currentWarningText() ?: return
        tvWarnPill.text = text
        tvWarnPill.visibility = View.VISIBLE
        warnVisible = true
        warnHandler.removeCallbacks(warnHide)
        warnHandler.postDelayed(warnHide, WARN_SHOW_MS)
    }

    // ------------------------------------------------------------------ 모드

    private fun setMode(newMode: Mode) {
        mode = newMode
        shotState.reset()
        shotAdvice = null
        warnHandler.removeCallbacks(warnHide)
        tvWarnPill.visibility = View.GONE
        warnVisible = false
        applyModeStyle()
        if (newMode == Mode.DATE) {
            refreshLiveWatermark()
            clockHandler.removeCallbacks(clockTicker)
            clockHandler.post(clockTicker)
        } else {
            clockHandler.removeCallbacks(clockTicker)
            watermarkPreview.show(null, language)
            // 기준물이 필요한 이유는 사진 측정 모드에 처음 들어갈 때 한 번 보여 줍니다.
            if (!prefs.getBoolean("help_seen_photo_v1", false)) {
                prefs.edit().putBoolean("help_seen_photo_v1", true).apply()
                showHelpSheet(R.string.help_photo_title, R.string.help_photo_body)
            }
        }
    }

    /** 현재 모드에 맞춰 모드 세그먼트·슬롯·버튼 아이콘·뷰파인더 오버레이를 맞춥니다. */
    private fun applyModeStyle() {
        val isDate = mode == Mode.DATE
        styleSegmentButton(btnModeDate, isDate)
        styleSegmentButton(btnModePhoto, !isDate)
        styleSegmentButton(btnModeAr, false)

        cameraOverlay.photoMode = !isDate
        cameraOverlay.showGrid = isDate && gridOn
        if (!isDate) cameraOverlay.levelVisible = false

        btnQuickGrid.visibility = if (isDate) View.VISIBLE else View.GONE
        tvPhotoHint.visibility = if (isDate) View.GONE else View.VISIBLE
        tvPhotoHint.text = photoHintText()
        updatePhotoGuidePill()

        ivStampIcon.setImageResource(if (isDate) R.drawable.ic_style else R.drawable.ic_straighten)
        btnStamp.contentDescription = getString(if (isDate) R.string.stamp_desc else R.string.ref_desc)
        btnShutter.contentDescription = getString(if (isDate) R.string.shutter_desc_date else R.string.shutter_desc_photo)

        styleQuickGrid()
        if (isDate) {
            refreshLiveWatermark()
        } else {
            watermarkPreview.show(null, language)
        }
        updatePermissionUi()
        updateLevelOverlay()
    }

    /** 사진 측정 모드 슬롯의 1줄 안내: 선택한 기준물 이름과 규격(예: 기준물 운송장 100 × 150 mm · 0.5–1.0 m에서 촬영).
     *  v0.4.3: 내 손 기준이면 저장해 둔 길이(cm)를 보여 줍니다. */
    private fun photoHintText(): String {
        val size = refType.sizeTextFor(handStore.lengthCm(refType))
        return getString(R.string.photo_hint, refType.displayName(language) + " " + size)
    }

    private fun styleSegmentButton(button: TextView, selected: Boolean) {
        if (selected) {
            button.setBackgroundResource(R.drawable.bg_segment_active)
            button.setTextColor(ContextCompat.getColor(this, R.color.white))
            button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        } else {
            button.background = null
            // v0.4.5: 하단 스크림 위 비활성 세그먼트도 밝은 배경에 묻히지 않게 밝은 글자색을 씁니다.
            button.setTextColor(ContextCompat.getColor(this, R.color.dock_label))
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        }
    }

    private fun openArRuler() {
        // v0.4.3: ARCore가 카메라를 열기 전에 CameraX가 카메라를 놓아주도록 미리 풀어 둡니다.
        // 붙잡고 있으면 ARMeasureActivity.onResume의 Session.resume()이 CameraNotAvailableException으로 실패합니다.
        try {
            cameraReady = false
            val future = ProcessCameraProvider.getInstance(this)
            if (future.isDone) future.get().unbindAll()
        } catch (_: Throwable) { }
        // ARCore 확인과 세션 생성은 ARMeasureActivity 안에서 합니다. 쓸 수 없으면 결과 코드로 사진 측정 모드를 엽니다.
        styleSegmentButton(btnModeDate, false)
        styleSegmentButton(btnModePhoto, false)
        styleSegmentButton(btnModeAr, true)
        arLauncher.launch(Intent(this, ARMeasureActivity::class.java))
    }

    // ------------------------------------------------------------------ 현장·메모·템플릿 (시트)

    private fun persistWatermarkSettings() {
        prefs.edit()
            .putString("wm_template", template.id)
            .putString("wm_site", siteName)
            .putString("wm_memo", memo)
            .putInt(StampSize.PREFS_KEY, stampSize.step)
            .apply()
    }

    /** v0.4.4: 기록 종류(템플릿)를 바꿉니다. 메모·현장명은 그대로 유지합니다(기본 메모 자동 입력 없음). */
    private fun selectTemplate(newTemplate: WatermarkTemplate) {
        if (template == newTemplate) return
        template = newTemplate
        persistWatermarkSettings()
        refreshLiveWatermark()
    }

    /**
     * v0.4.4 스탬프 편집 시트(스탬프 레이어): 미리보기 + 기록 종류 + 메모 + 현장명 + 글자 크기 5단계.
     * Timemark의 Edit Stamp처럼 누르거나 입력하면 즉시 반영되고 저장 버튼은 없습니다.
     */
    private fun openStampSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_stamp, null)
        dialog.setContentView(view)
        view.findViewById<View>(R.id.btnStampClose).setOnClickListener { dialog.dismiss() }

        val preview = view.findViewById<WatermarkPreviewView>(R.id.stampPreviewView)
        val etMemo = view.findViewById<EditText>(R.id.etStampMemo)
        val etSite = view.findViewById<EditText>(R.id.etStampSite)
        val tplButtons = listOf(
            view.findViewById<TextView>(R.id.btnTplInbound) to WatermarkTemplate.INBOUND_CHECK,
            view.findViewById<TextView>(R.id.btnTplWork) to WatermarkTemplate.WORK_DONE,
            view.findViewById<TextView>(R.id.btnTplDefect) to WatermarkTemplate.DEFECT
        )
        val sizeButtons = listOf(
            view.findViewById<TextView>(R.id.btnSize0) to StampSize.XSMALL,
            view.findViewById<TextView>(R.id.btnSize1) to StampSize.SMALL,
            view.findViewById<TextView>(R.id.btnSize2) to StampSize.MEDIUM,
            view.findViewById<TextView>(R.id.btnSize3) to StampSize.LARGE,
            view.findViewById<TextView>(R.id.btnSize4) to StampSize.XLARGE
        )

        fun styleChip(button: TextView, selected: Boolean) {
            if (selected) {
                button.setBackgroundResource(R.drawable.bg_chip_active)
                button.setTextColor(ContextCompat.getColor(this, R.color.white))
                button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            } else {
                button.setBackgroundResource(R.drawable.bg_chip)
                button.setTextColor(ContextCompat.getColor(this, R.color.text2))
                button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
        }

        fun freshPreviewData(): WatermarkData {
            val clock = try {
                AndroidCaptureClock.read(this)
            } catch (_: RuntimeException) {
                null
            }
            return WatermarkData(
                template = template,
                capturedAtMillis = clock?.epochMs ?: System.currentTimeMillis(),
                zone = ZoneId.systemDefault(),
                siteName = siteName.trim().takeIf { it.isNotEmpty() },
                memo = memo.trim().takeIf { it.isNotEmpty() },
                hasLogo = false,
                timeSource = clock?.source,
                wallClockChanged = clock?.wallClockChanged ?: false,
                deviceClockDisagrees = clock?.deviceClockDisagrees ?: false,
                stampSize = stampSize
            )
        }

        fun refreshSheetPreview() {
            preview.show(freshPreviewData(), language)
        }

        fun refreshSheet() {
            tplButtons.forEach { (button, tpl) -> styleChip(button, template == tpl) }
            sizeButtons.forEach { (button, size) ->
                button.text = size.label(language)
                styleChip(button, stampSize == size)
            }
            refreshSheetPreview()
        }

        tplButtons.forEach { (button, tpl) ->
            button.setOnClickListener {
                selectTemplate(tpl)
                refreshSheet()
            }
        }
        sizeButtons.forEach { (button, size) ->
            button.setOnClickListener {
                stampSize = size
                persistWatermarkSettings()
                refreshLiveWatermark()
                refreshSheet()
            }
        }

        etMemo.setText(memo)
        etMemo.doAfterTextChanged { text ->
            memo = text?.toString().orEmpty()
            persistWatermarkSettings()
            refreshLiveWatermark()
            refreshSheetPreview()
        }
        etSite.setText(siteName)
        etSite.doAfterTextChanged { text ->
            siteName = text?.toString().orEmpty()
            persistWatermarkSettings()
            refreshLiveWatermark()
            refreshSheetPreview()
        }

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                BottomSheetBehavior.from(sheet).apply {
                    skipCollapsed = true
                    state = BottomSheetBehavior.STATE_EXPANDED
                }
            }
            // 키보드가 올라와도 메모·현장명 입력칸과 글자 크기까지 스크롤해 닿을 수 있게 IME 높이만큼 아래 여백을 줍니다.
            ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
                val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                v.updatePadding(bottom = imeBottom)
                insets
            }
            ViewCompat.requestApplyInsets(view)
        }
        dialog.show()
        refreshSheet()
    }

    /** 하단 독 높이만큼 워터마크 미리보기 아래 여백을 맞춰, 미리보기 워터마크가 독 위에 뜨게 합니다. (v0.4.4) */
    private fun applyBottomDockInset() {
        if (!::watermarkPreview.isInitialized || !::bottomDock.isInitialized) return
        val dockHeight = bottomDock.height
        if (dockHeight <= 0) return
        val lp = watermarkPreview.layoutParams
        if (lp is FrameLayout.LayoutParams && lp.bottomMargin != dockHeight) {
            lp.bottomMargin = dockHeight
            watermarkPreview.layoutParams = lp
        }
    }

    /** 기준물 시트 (§5.2): 3행 + 내 손(검지·한 뼘) 2행 + 긴 변 토글. 행을 누르면 즉시 적용·닫힘.
     *  v0.4.3: 내 손 행은 저장된 길이(cm)를 보여 주고, 길이가 없으면 입력 시트를 바로 엽니다. */
    private fun openReferenceSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_reference, null)
        dialog.setContentView(view)
        view.findViewById<View>(R.id.btnRefSheetClose).setOnClickListener { dialog.dismiss() }
        val rows = view.findViewById<LinearLayout>(R.id.refRows)
        ReferenceType.entries.forEach { type ->
            val row = layoutInflater.inflate(R.layout.item_reference_row, rows, false)
            row.findViewById<TextView>(R.id.tvRefName).text = type.displayName(language)
            val savedCm = handStore.lengthCm(type)
            row.findViewById<TextView>(R.id.tvRefSize).text = type.sizeTextFor(savedCm)
            val selected = refType == type
            row.setBackgroundResource(if (selected) R.drawable.bg_stamp_row_sel else R.drawable.bg_stamp_row)
            row.findViewById<View>(R.id.ivRefCheck).visibility = if (selected) View.VISIBLE else View.GONE
            val edit = row.findViewById<TextView>(R.id.tvRefEdit)
            if (type.isHand) {
                edit.text = getString(if (savedCm != null) R.string.hand_length_edit else R.string.hand_length_enter)
                edit.visibility = View.VISIBLE
                edit.setOnClickListener {
                    dialog.dismiss()
                    openHandLengthSheet(type)
                }
            } else {
                edit.visibility = View.GONE
            }
            row.setOnClickListener {
                if (type.isHand && savedCm == null) {
                    dialog.dismiss()
                    openHandLengthSheet(type)
                    return@setOnClickListener
                }
                refType = type
                prefs.edit().putString("ref_type", type.name).apply()
                tvPhotoHint.text = photoHintText()
                dialog.dismiss()
            }
            rows.addView(row)
        }
        val sw = view.findViewById<SwitchCompat>(R.id.swLongHorizontal)
        sw.isChecked = longHorizontal
        view.findViewById<View>(R.id.rowRefOrientation).setOnClickListener {
            longHorizontal = !longHorizontal
            sw.isChecked = longHorizontal
            prefs.edit().putBoolean("ref_long_horizontal", longHorizontal).apply()
        }
        showSheet(dialog, expand = true)
    }

    /** v0.4.3: 내 손 길이(cm)를 입력·수정하고 저장하면 그 기준물을 선택합니다. */
    private fun openHandLengthSheet(type: ReferenceType) {
        val hand = type.hand ?: return
        HandLengthSheet.show(this, type, handStore.lengthCm(hand)) { cm ->
            handStore.save(hand, cm)
            refType = type
            prefs.edit().putString("ref_type", type.name).apply()
            tvPhotoHint.text = photoHintText()
        }
    }

    /** 더보기(⋮) 시트 (§5.8): 격자 토글 · 도움말 · 오차 안내 · PRO 진입점 · 저장 위치 · 앱 정보 */
    private fun openMoreSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_more, null)
        dialog.setContentView(view)
        view.findViewById<View>(R.id.btnMoreClose).setOnClickListener { dialog.dismiss() }

        val swGrid = view.findViewById<SwitchCompat>(R.id.swGrid)
        swGrid.isChecked = gridOn
        view.findViewById<View>(R.id.rowMoreGrid).setOnClickListener {
            setGridEnabled(!gridOn)
            swGrid.isChecked = gridOn
        }
        view.findViewById<View>(R.id.rowMoreHelp).setOnClickListener {
            dialog.dismiss()
            showHelpSheet(R.string.help_usage_title, R.string.help_usage_body)
        }
        view.findViewById<View>(R.id.rowMoreTolerance).setOnClickListener {
            dialog.dismiss()
            showHelpSheet(R.string.help_photo_title, R.string.help_photo_body)
        }
        // 수익화 진입점: v0.4.0에서는 "준비 중" 안내만 합니다(결제·계정·서버 호출 없음).
        view.findViewById<View>(R.id.rowMorePro).setOnClickListener {
            dialog.dismiss()
            showSnack(getString(R.string.pro_coming_soon))
        }
        view.findViewById<TextView>(R.id.tvAppInfo).text =
            getString(R.string.more_app_info, appVersionName())
        showSheet(dialog)
    }

    private fun setGridEnabled(on: Boolean) {
        gridOn = on
        prefs.edit().putBoolean("grid_on", on).apply()
        cameraOverlay.showGrid = on && mode == Mode.DATE
        styleQuickGrid()
    }

    // ------------------------------------------------------------------ 시트 공통

    /**
     * 바텀시트 배경(라운드 24 surface)은 각 시트 레이아웃이 그리므로, Material 기본 배경만 투명하게 지웁니다.
     * [expand]가 true면 접힌 상태(skipCollapsed)를 건너뛰고 바로 펼친 상태(STATE_EXPANDED)로 엽니다.
     */
    private fun showSheet(dialog: BottomSheetDialog, expand: Boolean = false) {
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (expand && sheet != null) {
                BottomSheetBehavior.from(sheet).apply {
                    skipCollapsed = true
                    state = BottomSheetBehavior.STATE_EXPANDED
                }
            }
        }
        dialog.show()
    }

    private fun showHelpSheet(titleRes: Int, bodyRes: Int) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_help, null)
        dialog.setContentView(view)
        view.findViewById<TextView>(R.id.tvHelpSheetTitle).setText(titleRes)
        view.findViewById<TextView>(R.id.tvHelpSheetBody).setText(bodyRes)
        view.findViewById<View>(R.id.btnHelpSheetOk).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btnHelpSheetClose).setOnClickListener { dialog.dismiss() }
        showSheet(dialog)
    }

    private fun showCoachSheet(onDismiss: () -> Unit) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_coach, null)
        dialog.setContentView(view)
        var handled = false
        val done = {
            if (!handled) {
                handled = true
                dialog.dismiss()
                onDismiss()
            }
        }
        view.findViewById<View>(R.id.btnCoachOk).setOnClickListener { done() }
        dialog.setOnDismissListener { if (!handled) { handled = true; onDismiss() } }
        dialog.setCancelable(false)
        showSheet(dialog)
    }

    private fun openEmptySheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_empty, null)
        dialog.setContentView(view)
        view.findViewById<View>(R.id.btnEmptyAction).setOnClickListener { dialog.dismiss() }
        showSheet(dialog)
    }

    private fun showSnack(message: String) {
        val root = findViewById<View>(R.id.mainRoot)
        val bar = Snackbar.make(root, message, Snackbar.LENGTH_SHORT)
        bar.setBackgroundTint(ContextCompat.getColor(this, R.color.surface2))
        bar.setTextColor(ContextCompat.getColor(this, R.color.text))
        // 높이 40dp·라운드 10dp 토큰(§5.8)
        bar.view.setBackgroundResource(R.drawable.bg_snack)
        // v0.4.1: 스낵바(PRO 안내 등)가 셔터 줄을 가리지 않도록 하단 독 위에 띄웁니다.
        findViewById<View>(R.id.bottomDock)?.let { bar.setAnchorView(it) }
        bar.show()
    }

    private fun appVersionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (_: Throwable) {
        ""
    }

    // ------------------------------------------------------------------ 라이브 워터마크

    private fun refreshLiveWatermark() {
        if (!::watermarkPreview.isInitialized || mode != Mode.DATE) return
        val clock = try {
            AndroidCaptureClock.read(this)
        } catch (_: RuntimeException) {
            null
        } ?: return
        val data = WatermarkData(
            template = template,
            capturedAtMillis = clock.epochMs,
            zone = ZoneId.systemDefault(),
            siteName = siteName.trim().takeIf { it.isNotEmpty() },
            memo = memo.trim().takeIf { it.isNotEmpty() },
            hasLogo = false,
            timeSource = clock.source,
            wallClockChanged = clock.wallClockChanged,
            deviceClockDisagrees = clock.deviceClockDisagrees,
            stampSize = stampSize
        )
        watermarkPreview.show(data, language)
    }

    // ------------------------------------------------------------------ 손전등·전후면 카메라

    private fun styleTorchButton() {
        if (!::btnTorchIcon.isInitialized) return
        if (torchOn) {
            btnTorchIcon.setBackgroundResource(R.drawable.bg_icon_circle_active)
            btnTorchIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.white))
            btnTorch.contentDescription = getString(R.string.torch_off)
        } else {
            btnTorchIcon.setBackgroundResource(R.drawable.bg_glass_circle)
            btnTorchIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.white))
            btnTorch.contentDescription = getString(R.string.torch_on)
        }
    }

    private fun toggleTorch() {
        val cam = camera
        if (cam == null || !cam.cameraInfo.hasFlashUnit()) {
            showSnack(getString(R.string.torch_unavailable))
            return
        }
        torchOn = !torchOn
        try {
            cam.cameraControl.enableTorch(torchOn)
        } catch (_: Throwable) {
            torchOn = false
        }
        styleTorchButton()
    }

    private fun flipCamera() {
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        torchOn = false
        pendingResetZoom = true
        currentZoomRatio = ZoomControl.DEFAULT_RATIO
        supportedZoomRatios = emptyList()
        updateZoomUi()
        styleTorchButton()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        }
    }

    // ------------------------------------------------------------------ 카메라 · 권한

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** 권한 카드·셔터 활성·미리보기 표시를 권한/준비 상태에 맞춥니다. 권한이 없으면 배지·경고·워터마크·수평계를 모두 숨깁니다. */
    private fun updatePermissionUi() {
        if (!::permCard.isInitialized) return
        val granted = hasCameraPermission()
        if (!granted) {
            cameraReady = false
            permCard.visibility = View.VISIBLE
            btnShutter.isEnabled = false
            btnCountBadge.visibility = View.GONE
            tvWarnPill.visibility = View.GONE
            watermarkPreview.visibility = View.INVISIBLE
            cameraOverlay.visibility = View.INVISIBLE
            cameraOverlay.levelVisible = false
            rightStack.visibility = View.GONE
        } else {
            permCard.visibility = View.GONE
            cameraOverlay.visibility = View.VISIBLE
            rightStack.visibility = View.VISIBLE
            btnShutter.isEnabled = cameraReady && !isCapturing
            watermarkPreview.visibility = if (mode == Mode.DATE) View.VISIBLE else View.INVISIBLE
            refreshSessionBadge()
        }
        updateZoomUi()
        updatePhotoGuidePill()
    }

    /** 사진 측정 모드 1줄 안내 pill은 카메라가 준비됐을 때만 뷰파인더 위에 띄웁니다. */
    private fun updatePhotoGuidePill() {
        if (!::tvPhotoGuidePill.isInitialized) return
        val show = mode == Mode.PHOTO && hasCameraPermission() && cameraReady
        tvPhotoGuidePill.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun ensureCameraPermission() {
        if (hasCameraPermission()) {
            permCard.visibility = View.GONE
            startCamera()
        } else {
            cameraReady = false
            updatePermissionUi()
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val selector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1600, 1200),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setResolutionSelector(selector)
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(640, 480),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            )
                            .build()
                    )
                    .build()
                analysis.setAnalyzer(analysisExecutor) { image ->
                    val advice = try {
                        val luma = ShotQualityAnalyzer.lumaFromImageProxy(image)
                        if (luma != null) {
                            ShotQuality.advice(shotState.analyze(luma, image.width, image.height))
                        } else null
                    } catch (_: Throwable) {
                        null
                    } finally {
                        image.close()
                    }
                    runOnUiThread { shotAdvice = advice }
                }
                provider.unbindAll()
                val selectorCamera = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                val boundWithAnalysis = try {
                    camera = provider.bindToLifecycle(this, selectorCamera, preview, capture, analysis)
                    true
                } catch (_: Throwable) {
                    false
                }
                if (!boundWithAnalysis) {
                    // 분석용 사용을 붙이지 못하면 기존처럼 미리보기·촬영만으로 엽니다.
                    camera = provider.bindToLifecycle(this, selectorCamera, preview, capture)
                }
                imageCapture = capture
                cameraReady = true
                if (torchOn) {
                    try { camera?.cameraControl?.enableTorch(true) } catch (_: Throwable) { torchOn = false }
                }
                // v0.4.2: 이 카메라의 실제 줌 범위(minZoomRatio~maxZoomRatio)로 줌 바를 구성하고 배율을 맞춥니다.
                camera?.let { bindZoom(it) }
                styleTorchButton()
                updatePermissionUi()
                updateLevelOverlay()
            } catch (_: Throwable) {
                cameraReady = false
                supportedZoomRatios = emptyList()
                updatePermissionUi()
                if (hasCameraPermission()) {
                    // 권한은 있는데 카메라를 열지 못한 경우: 카드에 안내만 남깁니다.
                    permCard.visibility = View.VISIBLE
                    val title = permCard.getChildAt(0) as? TextView
                    val body = permCard.getChildAt(1) as? TextView
                    title?.text = getString(R.string.camera_start_failed)
                    body?.text = getString(R.string.camera_perm_body)
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    // ------------------------------------------------------------------ 줌(광각·기본·망원) · 핀치 줌 (v0.4.2)

    /**
     * 카메라가 붙은 뒤 한 번 부릅니다. CameraX ZoomState 를 관찰해 실제 지원하는 배율만 버튼으로 보여 주고,
     * 카메라를 바꾸면 1x 로 되돌립니다.
     */
    private fun bindZoom(cam: Camera) {
        try {
            cam.cameraInfo.zoomState.observe(this) { state: ZoomState? ->
                if (state == null) return@observe
                val presets = ZoomControl.supportedRatios(state.minZoomRatio, state.maxZoomRatio)
                if (presets != supportedZoomRatios) {
                    supportedZoomRatios = presets
                    styleZoomButtons()
                }
                if (pendingResetZoom) {
                    pendingResetZoom = false
                    val reset = ZoomControl.clamp(ZoomControl.DEFAULT_RATIO, state.minZoomRatio, state.maxZoomRatio)
                    currentZoomRatio = reset
                    try { cam.cameraControl.setZoomRatio(reset) } catch (_: Throwable) { }
                } else {
                    currentZoomRatio = state.zoomRatio
                }
                updateZoomUi()
            }
        } catch (_: Throwable) {
            supportedZoomRatios = emptyList()
            updateZoomUi()
        }
    }

    /** 지금 배율을 CameraControl.setZoomRatio 로 즉시 적용합니다. */
    private fun applyZoomRatio(target: Float) {
        val cam = camera ?: return
        val state = try { cam.cameraInfo.zoomState.value } catch (_: Throwable) { null } ?: return
        if (!ZoomControl.isValidRange(state.minZoomRatio, state.maxZoomRatio)) return
        val clamped = ZoomControl.clamp(target, state.minZoomRatio, state.maxZoomRatio)
        try {
            cam.cameraControl.setZoomRatio(clamped)
            currentZoomRatio = clamped
            updateZoomUi()
        } catch (_: Throwable) {
            // 이 기기에서 배율을 받지 않으면 버튼 상태만 유지합니다.
        }
    }

    /** 지원 범위에 들어온 배율 버튼만 보여 주고 글자를 맞춥니다. */
    private fun styleZoomButtons() {
        if (!::btnZoom06.isInitialized) return
        val buttons = listOf(btnZoom06 to 0.6f, btnZoom1 to 1f, btnZoom2 to 2f, btnZoom3 to 3f)
        for ((button, preset) in buttons) {
            button.text = ZoomControl.format(preset)
            button.visibility = if (ZoomControl.matchingPreset(preset, supportedZoomRatios) != null) View.VISIBLE else View.GONE
        }
    }

    /** 현재 배율에 맞춰 선택된 버튼 강조·핀치 중간 배율 라벨·권한 거부 시 숨김을 반영합니다. */
    private fun updateZoomUi() {
        if (!::zoomBar.isInitialized) return
        val show = hasCameraPermission() && cameraReady && supportedZoomRatios.isNotEmpty()
        zoomBar.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return
        styleZoomButtons()
        val selected = ZoomControl.matchingPreset(currentZoomRatio, supportedZoomRatios)
        val buttons = listOf(btnZoom06 to 0.6f, btnZoom1 to 1f, btnZoom2 to 2f, btnZoom3 to 3f)
        for ((button, preset) in buttons) {
            val isSelected = selected != null && kotlin.math.abs(selected - preset) < 0.01f
            if (isSelected) {
                button.setBackgroundResource(R.drawable.bg_zoom_chip_active)
                button.setTextColor(ContextCompat.getColor(this, R.color.white))
                button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            } else {
                button.setBackgroundResource(R.drawable.bg_glass_circle)
                button.setTextColor(ContextCompat.getColor(this, R.color.white))
                button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
        }
        if (selected == null) {
            tvZoomReadout.text = ZoomControl.format(currentZoomRatio)
            tvZoomReadout.visibility = View.VISIBLE
        } else {
            tvZoomReadout.visibility = View.GONE
        }
    }

    /** v0.4.4: 오른쪽 스택의 격자 버튼 — 켜짐이면 액센트 원, 꺼짐이면 유리 원. */
    private fun styleQuickGrid() {
        if (!::ivQuickGrid.isInitialized) return
        ivQuickGrid.setBackgroundResource(
            if (gridOn) R.drawable.bg_zoom_chip_active else R.drawable.bg_glass_circle
        )
    }

    private fun onShutterClicked() {
        if (isCapturing) return
        if (!hasCameraPermission()) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        captureNow()
    }

    private fun captureNow() {
        val capture = imageCapture ?: return
        if (isCapturing) return
        val captureMode = mode
        isCapturing = true
        btnShutter.isEnabled = false
        btnShutter.busy = true
        capture.takePicture(
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val time = try {
                        AndroidCaptureClock.read(this@MainActivity)
                    } catch (_: RuntimeException) {
                        null
                    }
                    val jpeg = try { imageProxyToJpeg(image) } finally { image.close() }
                    if (jpeg == null) {
                        captureFailed()
                        return
                    }
                    if (captureMode == Mode.DATE) {
                        if (time == null) captureFailed() else handleDateCapture(jpeg, time)
                    } else {
                        handlePhotoMeasureCapture(jpeg, time)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    captureFailed()
                }
            }
        )
    }

    private fun captureFailed() {
        resetShutter()
        showSnack(getString(R.string.capture_failed))
    }

    private fun resetShutter() {
        isCapturing = false
        btnShutter.busy = false
        btnShutter.isEnabled = cameraReady && hasCameraPermission()
    }

    // ------------------------------------------------------------------ 날짜(워터마크) 촬영

    private fun handleDateCapture(jpeg: CapturedJpeg, clock: ClockReading) {
        val shotTemplate = template
        val shotSite = siteName.trim().takeIf { it.isNotEmpty() }
        val shotMemo = memo.trim().takeIf { it.isNotEmpty() }
        val zone = ZoneId.systemDefault()
        val lang = language
        val shotStampSize = stampSize
        val data = WatermarkData(
            template = shotTemplate,
            capturedAtMillis = clock.epochMs,
            zone = zone,
            siteName = shotSite,
            memo = shotMemo,
            hasLogo = false,
            timeSource = clock.source,
            wallClockChanged = clock.wallClockChanged,
            deviceClockDisagrees = clock.deviceClockDisagrees,
            stampSize = shotStampSize
        )
        lifecycleScope.launch {
            val result = withContext(Dispatchers.Default) {
                val bitmap = jpeg.decode() ?: return@withContext null
                val stamped = try {
                    WatermarkRenderer.render(bitmap, data, lang)
                } finally {
                    bitmap.recycle()
                }
                val bytes = ZipReportWriter.jpegBytes(stamped, 95)
                val saved = PhotoStore.saveDatePair(this@MainActivity, jpeg.bytes, stamped)
                stamped.recycle()
                bytes to saved
            }
            resetShutter()
            if (result == null) {
                showSnack(getString(R.string.time_save_failed))
                return@launch
            }
            val (stampedBytes, saved) = result
            if (saved == null) {
                showSnack(getString(R.string.time_save_failed))
            }
            val shot = session.add(
                template = shotTemplate,
                capturedAtMillis = clock.epochMs,
                zone = zone,
                siteName = shotSite,
                memo = shotMemo,
                stampSize = shotStampSize,
                timeSource = clock.source,
                wallClockChanged = clock.wallClockChanged,
                deviceClockDisagrees = clock.deviceClockDisagrees,
                hasOriginal = true
            )
            assets[shot.id] = ShotAssets(
                originalBytes = jpeg.bytes,
                stampedBytes = stampedBytes,
                originalUri = saved?.originalUri,
                stampedUri = saved?.stampUri
            )
            updateSessionUi()
            openExportSheet(focusShotId = shot.id)
        }
    }

    private fun handlePhotoMeasureCapture(jpeg: CapturedJpeg, clock: ClockReading?) {
        lifecycleScope.launch {
            val file = PhotoStore.writeCaptureCache(this@MainActivity, jpeg.bytes)
            resetShutter()
            if (file == null) {
                showSnack(getString(R.string.capture_prepare_failed))
            } else {
                val intent = Intent(this@MainActivity, MeasureActivity::class.java)
                    .putExtra(MeasureActivity.EXTRA_PHOTO_PATH, file.absolutePath)
                    .putExtra(MeasureActivity.EXTRA_PHOTO_ROTATION, jpeg.rotationDegrees)
                    .putExtra(MeasureActivity.EXTRA_CAPTURED_AT, clock?.epochMs ?: System.currentTimeMillis())
                    .putExtra(MeasureActivity.EXTRA_WALL_CHANGED, clock?.wallClockChanged ?: false)
                    .putExtra(MeasureActivity.EXTRA_DEVICE_DISAGREES, clock?.deviceClockDisagrees ?: false)
                    .putExtra(MeasureActivity.EXTRA_REF_TYPE, refType.name)
                    .putExtra(MeasureActivity.EXTRA_LONG_HORIZONTAL, longHorizontal)
                clock?.source?.let { intent.putExtra(MeasureActivity.EXTRA_CLOCK_SOURCE, it.name) }
                measureLauncher.launch(intent)
            }
        }
    }

    /** 사진 측정 화면에서 `결과 저장 · PDF에 추가`를 누르면 돌아오는 치수·기준물·결과 사진을 세션에 붙입니다. */
    private fun handleMeasureResult(data: Intent?) {
        if (data == null) return
        val imagePath = data.getStringExtra(MeasureActivity.RESULT_IMAGE_PATH)
        if (imagePath == null) {
            showSnack(getString(R.string.measure_save_failed))
            return
        }
        fun valueExtra(key: String): Double? =
            if (data.hasExtra(key)) {
                data.getDoubleExtra(key, Double.NaN).takeIf { it.isFinite() && it >= 0.0 }
            } else null
        val reference = ReferenceType.entries.firstOrNull {
            it.name == data.getStringExtra(MeasureActivity.RESULT_REFERENCE)
        } ?: ReferenceType.SHIPPING_LABEL
        val handLengthCm = if (reference.isHand && data.hasExtra(MeasureActivity.RESULT_HAND_CM)) {
            data.getDoubleExtra(MeasureActivity.RESULT_HAND_CM, Double.NaN).takeIf { it.isFinite() && it > 0.0 }
        } else null
        val measurement = PhotoMeasurement(
            widthMm = valueExtra(MeasureActivity.RESULT_WIDTH_MM),
            depthMm = valueExtra(MeasureActivity.RESULT_DEPTH_MM),
            heightMm = valueExtra(MeasureActivity.RESULT_HEIGHT_MM),
            reference = reference,
            longHorizontal = data.getBooleanExtra(MeasureActivity.RESULT_LONG_HORIZONTAL, true),
            handLengthCm = handLengthCm
        )
        if (!measurement.hasAnyValue) return
        val source = ClockSource.entries.firstOrNull {
            it.name == data.getStringExtra(MeasureActivity.EXTRA_CLOCK_SOURCE)
        }
        val capturedAt = data.getLongExtra(MeasureActivity.EXTRA_CAPTURED_AT, System.currentTimeMillis())
        val wallChanged = data.getBooleanExtra(MeasureActivity.EXTRA_WALL_CHANGED, false)
        val disagrees = data.getBooleanExtra(MeasureActivity.EXTRA_DEVICE_DISAGREES, false)
        val zone = ZoneId.systemDefault()
        lifecycleScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                val resultFile = File(imagePath)
                val read = try { resultFile.readBytes() } catch (_: Throwable) { null }
                runCatching { resultFile.delete() }
                read
            }
            if (bytes == null || bytes.isEmpty()) {
                showSnack(getString(R.string.measure_save_failed))
                return@launch
            }
            val shot = session.addMeasure(
                capturedAtMillis = capturedAt,
                zone = zone,
                measurement = measurement,
                timeSource = source,
                wallClockChanged = wallChanged,
                deviceClockDisagrees = disagrees,
                hasOriginal = false
            )
            assets[shot.id] = ShotAssets(
                originalBytes = null,
                stampedBytes = bytes,
                originalUri = null,
                stampedUri = null
            )
            updateSessionUi()
            showSnack(getString(R.string.measure_saved))
            openExportSheet(focusShotId = shot.id)
        }
    }

    // ------------------------------------------------------------------ 세션 표시 (장수 배지 · 썸네일)

    /** 뷰파인더 사진 장수 배지(1장 이상일 때만)와 썸네일 표시를 맞춥니다. */
    private fun refreshSessionBadge() {
        if (!::btnCountBadge.isInitialized) return
        if (!hasCameraPermission()) {
            btnCountBadge.visibility = View.GONE
            return
        }
        if (session.size > 0) {
            btnCountBadge.text = getString(R.string.count_badge, session.size)
            btnCountBadge.visibility = View.VISIBLE
        } else {
            btnCountBadge.visibility = View.GONE
        }
    }

    private fun updateSessionUi() {
        refreshSessionBadge()
        val last = session.all().lastOrNull()
        val bitmap = last?.let { thumbFor(it.id) }
        if (last == null || bitmap == null) {
            ivThumb.setImageDrawable(null)
            ivThumb.visibility = View.GONE
            ivThumbEmpty.visibility = View.VISIBLE
            tvThumbCount.visibility = View.GONE
        } else {
            ivThumb.setImageBitmap(bitmap)
            ivThumb.visibility = View.VISIBLE
            ivThumbEmpty.visibility = View.GONE
            tvThumbCount.text = session.size.toString()
            tvThumbCount.visibility = View.VISIBLE
        }
    }

    private fun decodeJpeg(bytes: ByteArray?, maxPx: Int): Bitmap? {
        if (bytes == null || bytes.isEmpty()) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > maxPx || bounds.outHeight / sample > maxPx) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        } catch (_: Throwable) {
            null
        }
    }

    private fun thumbFor(shotId: Int): Bitmap? {
        thumbCache[shotId]?.let { return it }
        val bitmap = decodeJpeg(assets[shotId]?.stampedBytes, 200) ?: return null
        thumbCache[shotId] = bitmap
        return bitmap
    }

    // ------------------------------------------------------------------ 촬영 결과 시트 (§5.6)

    private fun openExportSheet(focusShotId: Int?) {
        if (session.isEmpty) {
            openEmptySheet()
            return
        }
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_export, null)
        dialog.setContentView(view)

        val tvSheetCount = view.findViewById<TextView>(R.id.tvSheetCount)
        val btnSelectToggle = view.findViewById<TextView>(R.id.btnSelectToggle)
        val btnSheetClose = view.findViewById<View>(R.id.btnSheetClose)
        val exportScroll = view.findViewById<View>(R.id.exportSheetScroll)
        val previewFrame = view.findViewById<FrameLayout>(R.id.previewFrame)
        val ivSheetPreview = view.findViewById<ImageView>(R.id.ivSheetPreview)
        val tvSheetPreviewTag = view.findViewById<TextView>(R.id.tvSheetPreviewTag)
        val tvSheetMeasure = view.findViewById<TextView>(R.id.tvSheetMeasure)
        val btnPreviewStamped = view.findViewById<TextView>(R.id.btnPreviewStamped)
        val btnPreviewOriginal = view.findViewById<TextView>(R.id.btnPreviewOriginal)
        val btnBeforeAfter = view.findViewById<TextView>(R.id.btnBeforeAfter)
        val shotStrip = view.findViewById<LinearLayout>(R.id.shotStrip)
        val btnSheetPdf = view.findViewById<TextView>(R.id.btnSheetPdf)
        val btnSheetZip = view.findViewById<TextView>(R.id.btnSheetZip)
        val btnSheetKakao = view.findViewById<TextView>(R.id.btnSheetKakao)

        var previewId = focusShotId ?: session.all().last().id
        var showOriginal = false
        var busy = false
        val density = resources.displayMetrics.density
        val screenHeight = resources.displayMetrics.heightPixels
        // 미리보기 높이(v0.4.1): min(340dp, 화면 40%) — 비율 기반으로 컴팩트하게. 측정값 줄이 뜨면 그만큼 줄입니다.
        val basePreviewHeight = min(340f * density, screenHeight * 0.40f).toInt()
        val measureLineReserve = (44f * density).toInt()

        // v0.4.1: 시트 총높이가 화면 가용 높이(상태바·내비게이션 바 제외)를 넘으면 가운데(미리보기·세그먼트·썸네일)
        // 부분만 줄여 스크롤되게 합니다. 하단 액션(PDF·ZIP·카톡·저장 위치)은 고정이라 드래그 없이 바로 보입니다.
        fun fitMiddleToScreen(attempt: Int = 0) {
            view.post {
                if (!dialog.isShowing || attempt > 3) return@post
                val insets = ViewCompat.getRootWindowInsets(view)
                val topInset = insets?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
                val bottomInset = insets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
                val available = screenHeight - topInset - bottomInset
                val total = view.height
                val scrollHeight = exportScroll.height
                if (total > available && scrollHeight > 0) {
                    val newHeight = (scrollHeight - (total - available)).coerceAtLeast((96f * density).toInt())
                    exportScroll.layoutParams = exportScroll.layoutParams.apply { height = newHeight }
                    exportScroll.requestLayout()
                    fitMiddleToScreen(attempt + 1)
                }
            }
        }

        fun styleSegment(button: TextView, active: Boolean, enabled: Boolean = true) {
            if (active) {
                button.setBackgroundResource(R.drawable.bg_segment_active)
                button.setTextColor(ContextCompat.getColor(this, R.color.white))
                button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            } else {
                button.background = null
                button.setTextColor(
                    ContextCompat.getColor(
                        this,
                        if (enabled) R.color.text2 else R.color.text3
                    )
                )
                button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
            button.alpha = if (enabled) 1f else 0.45f
        }

        fun refresh() {
            val all = session.all()
            val selected = session.selected()
            if (session.find(previewId) == null) previewId = all.last().id
            tvSheetCount.text = getString(R.string.sheet_selected_count, selected.size, all.size)
            btnSelectToggle.text = getString(
                if (session.allSelected) R.string.sheet_select_none else R.string.sheet_select_all
            )

            val previewShot = session.find(previewId)
            val previewMeasurement = previewShot?.measurement
            val isMeasurePreview = previewMeasurement != null
            val shotAssets = assets[previewId]
            val canOriginal = shotAssets?.originalBytes != null
            if (showOriginal && !canOriginal) showOriginal = false
            val previewBytes = if (showOriginal) shotAssets?.originalBytes else shotAssets?.stampedBytes
            ivSheetPreview.setImageBitmap(decodeJpeg(previewBytes, 1200))
            ivSheetPreview.contentDescription = getString(
                when {
                    showOriginal -> R.string.sheet_preview_original
                    isMeasurePreview -> R.string.sheet_preview_measured
                    else -> R.string.sheet_preview_stamped
                }
            )
            tvSheetPreviewTag.text = getString(
                when {
                    showOriginal -> R.string.sheet_preview_original
                    isMeasurePreview -> R.string.sheet_preview_measured
                    else -> R.string.sheet_preview_stamped
                }
            )
            btnPreviewStamped.text = getString(
                if (isMeasurePreview) R.string.sheet_preview_measured else R.string.sheet_preview_stamped
            )
            btnPreviewOriginal.visibility = if (isMeasurePreview) View.GONE else View.VISIBLE
            val measureLine = previewMeasurement?.sheetLine(language)
            tvSheetMeasure.text = measureLine.orEmpty()
            tvSheetMeasure.visibility = if (measureLine != null) View.VISIBLE else View.GONE
            val previewHeight = basePreviewHeight - if (measureLine != null) measureLineReserve else 0
            previewFrame.layoutParams = previewFrame.layoutParams.apply { height = previewHeight }
            previewFrame.post { previewFrame.requestLayout() }
            fitMiddleToScreen()

            styleSegment(btnPreviewStamped, active = !showOriginal)
            styleSegment(btnPreviewOriginal, active = showOriginal, enabled = canOriginal)

            val canCompare = selected.size >= 2 && !busy
            styleSegment(btnBeforeAfter, active = false, enabled = canCompare)

            shotStrip.removeAllViews()
            all.forEach { shot ->
                val size = (64 * density).toInt()
                val badgeSize = (18 * density).toInt()
                val item = FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(size, size).apply {
                        marginEnd = (8 * density).toInt()
                    }
                }
                val image = ImageView(this).apply {
                    layoutParams = FrameLayout.LayoutParams(size, size)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(thumbFor(shot.id))
                    setBackgroundResource(
                        if (shot.selected) R.drawable.bg_thumb_sel else R.drawable.bg_thumb_unsel
                    )
                    clipToOutline = true
                    alpha = if (shot.selected) 1f else 0.4f
                    contentDescription = getString(R.string.shot_label, shot.id, shot.title(language))
                }
                item.addView(image)
                val badge = TextView(this).apply {
                    layoutParams = FrameLayout.LayoutParams(badgeSize, badgeSize, Gravity.END or Gravity.TOP)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    text = getString(R.string.shot_number, shot.id)
                    textSize = 10f
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.white))
                    setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
                    setBackgroundResource(
                        if (shot.selected) R.drawable.bg_count_circle else R.drawable.bg_icon_circle
                    )
                }
                item.addView(badge)
                item.setOnClickListener {
                    previewId = shot.id
                    session.setSelected(shot.id, !shot.selected)
                    refresh()
                }
                item.setOnLongClickListener {
                    // 길게 누르면 이번 세션에서 그 사진을 뺍니다(저장된 파일은 그대로 둡니다).
                    session.remove(shot.id)
                    assets.remove(shot.id)
                    thumbCache.remove(shot.id)?.recycle()
                    updateSessionUi()
                    if (session.isEmpty) dialog.dismiss() else refresh()
                    true
                }
                shotStrip.addView(item)
            }

            val hasSelection = selected.isNotEmpty()
            val active = hasSelection && !busy
            listOf(btnSheetPdf, btnSheetZip, btnSheetKakao).forEach {
                it.isEnabled = active
                it.alpha = if (active) 1f else 0.5f
            }
        }

        fun setBusy(value: Boolean) {
            busy = value
            refresh()
        }

        fun finishExport(uri: Uri?, label: String, count: Int) {
            setBusy(false)
            if (uri != null) {
                showSnack(getString(R.string.sheet_exported, label, count))
                dialog.dismiss()
            } else {
                showSnack(getString(R.string.sheet_export_failed))
            }
        }

        fun exportPdf() {
            val shots = session.selected()
            if (shots.isEmpty()) {
                showSnack(getString(R.string.sheet_nothing_selected))
                return
            }
            val zone = ZoneId.systemDefault()
            val lang = language
            val appName = getString(R.string.app_name)
            val appNameEn = getString(R.string.app_name_en)
            val version = appVersionName()
            val name = SessionExportPlan.pdfName(shots, zone) ?: return
            setBusy(true)
            lifecycleScope.launch {
                val uri = withContext(Dispatchers.Default) {
                    ExportStore.writeReport(this@MainActivity, name, "application/pdf") { out ->
                        val pages = shots.mapNotNull { shot ->
                            val stamped = assets[shot.id]?.stampedBytes ?: return@mapNotNull null
                            val bitmap = decodeJpeg(stamped, 1600) ?: return@mapNotNull null
                            PdfReportWriter.Page(bitmap, ExportPlan.captionLines(shot.exportItem(), zone, lang))
                        }
                        val generated = getString(
                            R.string.pdf_generated_at,
                            ExportPlan.displayDateTime(System.currentTimeMillis(), zone, lang),
                            shots.size,
                            appNameEn,
                            version
                        )
                        try {
                            PdfReportWriter.write(
                                out,
                                SessionExportPlan.pdfTitle(lang, appName),
                                generated,
                                pages
                            ) { page, total ->
                                getString(R.string.pdf_footer, appName, appNameEn, page, total)
                            }
                        } finally {
                            pages.forEach { it.image.recycle() }
                        }
                    }
                }
                finishExport(uri, "PDF", shots.size)
            }
        }

        fun zipBytes(shots: List<SessionShot>, zone: ZoneId, lang: AppLanguage): ByteArray {
            val names = SessionExportPlan.zipPhotoNames(shots, zone)
            val entries = ArrayList<Pair<String, ByteArray>>()
            shots.forEachIndexed { index, shot ->
                val stamped = assets[shot.id]?.stampedBytes ?: return@forEachIndexed
                entries += names[index] to stamped
            }
            entries += ExportPlan.MANIFEST_NAME to
                SessionExportPlan.manifestCsv(shots, zone, lang).toByteArray(Charsets.UTF_8)
            val stream = java.io.ByteArrayOutputStream()
            ZipReportWriter.write(stream, entries)
            return stream.toByteArray()
        }

        fun exportZip() {
            val shots = session.selected()
            if (shots.isEmpty()) {
                showSnack(getString(R.string.sheet_nothing_selected))
                return
            }
            val zone = ZoneId.systemDefault()
            val lang = language
            val name = SessionExportPlan.zipName(shots, zone) ?: return
            setBusy(true)
            lifecycleScope.launch {
                val uri = withContext(Dispatchers.IO) {
                    val bytes = zipBytes(shots, zone, lang)
                    ExportStore.writeReport(this@MainActivity, name, "application/zip") { out -> out.write(bytes) }
                }
                finishExport(uri, "ZIP", shots.size)
            }
        }

        fun shareSelection() {
            val shots = session.selected()
            if (shots.isEmpty()) {
                showSnack(getString(R.string.sheet_nothing_selected))
                return
            }
            val lang = language
            val appName = getString(R.string.app_name)
            setBusy(true)
            lifecycleScope.launch {
                val payload = withContext(Dispatchers.IO) { prepareShare(shots) }
                val shared = when {
                    payload == null -> false
                    payload.isZip -> payload.uris.firstOrNull()?.let {
                        ShareHelper.share(
                            this@MainActivity,
                            it,
                            "application/zip",
                            SessionExportPlan.shareBundleCaption(shots, lang, appName),
                            preferKakao = true
                        )
                    } ?: false
                    else -> ShareHelper.shareMultiple(
                        this@MainActivity,
                        payload.uris,
                        "image/jpeg",
                        if (shots.size == 1) SessionExportPlan.shareCaption(shots.first(), lang)
                        else SessionExportPlan.shareBundleCaption(shots, lang, appName),
                        preferKakao = true
                    )
                }
                setBusy(false)
                if (!shared) {
                    showSnack(getString(R.string.export_no_app))
                }
            }
        }

        /** 카카오톡이 바로 최근 대화 목록을 띄우므로, 잘못 보내지 않도록 사진 수·워터마크 여부를 보여 주고 한 번 묻습니다. */
        fun confirmShareSelection() {
            val shots = session.selected()
            if (shots.isEmpty()) {
                showSnack(getString(R.string.sheet_nothing_selected))
                return
            }
            val copy = ShareConfirm.copy(shots.size, watermarked = true, language = language)
            MaterialAlertDialogBuilder(this)
                .setTitle(copy.title)
                .setMessage(copy.message)
                .setNegativeButton(copy.cancel, null)
                .setPositiveButton(copy.confirm) { _, _ -> if (!busy) shareSelection() }
                .show()
        }

        fun showBeforeAfter() {
            val shots = session.selected()
            val pairing = BeforeAfterPlan.pick(shots)
            if (pairing == null) {
                showSnack(getString(R.string.before_after_need_two))
                return
            }
            val lang = language
            val appName = getString(R.string.app_name)
            setBusy(true)
            lifecycleScope.launch {
                val composed = withContext(Dispatchers.Default) {
                    val beforeBytes = assets[pairing.before.id]?.stampedBytes ?: return@withContext null
                    val afterBytes = assets[pairing.after.id]?.stampedBytes ?: return@withContext null
                    val beforeBitmap = decodeJpeg(beforeBytes, 1000) ?: return@withContext null
                    val afterBitmap = decodeJpeg(afterBytes, 1000) ?: return@withContext null
                    val (beforeLabel, afterLabel) = BeforeAfterPlan.labels(lang)
                    try {
                        BeforeAfterComposer.compose(
                            beforeBitmap, afterBitmap,
                            BeforeAfterPlan.title(lang, appName), beforeLabel, afterLabel,
                            BeforeAfterPlan.caption(pairing, lang)
                        )
                    } finally {
                        beforeBitmap.recycle()
                        afterBitmap.recycle()
                    }
                }
                setBusy(false)
                if (composed == null) {
                    showSnack(getString(R.string.sheet_export_failed))
                } else {
                    showBeforeAfterDialog(composed, pairing)
                }
            }
        }

        btnPreviewStamped.setOnClickListener {
            showOriginal = false
            refresh()
        }
        btnPreviewOriginal.setOnClickListener {
            if (assets[previewId]?.originalBytes == null) {
                showSnack(getString(R.string.shot_original_missing))
            } else {
                showOriginal = true
                refresh()
            }
        }
        btnBeforeAfter.setOnClickListener {
            if (busy) return@setOnClickListener
            if (session.selected().size < 2) {
                showSnack(getString(R.string.before_after_need_two))
            } else {
                showBeforeAfter()
            }
        }
        btnSelectToggle.setOnClickListener {
            session.toggleAllSelection()
            refresh()
        }
        btnSheetPdf.setOnClickListener { if (!busy) exportPdf() }
        btnSheetZip.setOnClickListener { if (!busy) exportZip() }
        btnSheetKakao.setOnClickListener { if (!busy) confirmShareSelection() }
        btnSheetClose.setOnClickListener { dialog.dismiss() }

        // v0.4.0에서는 기본 위치(접힘)로 열려 하단 PDF·ZIP·카톡 버튼이 화면 밖으로 잘렸습니다.
        showSheet(dialog, expand = true)
        refresh()
    }

    private data class SharePayload(val uris: ArrayList<Uri>, val isZip: Boolean)

    /**
     * 선택한 사진을 카카오톡 공유에 쓸 수 있게 주소 목록으로 준비합니다.
     * 사진이 모두 MediaStore 주소를 가지면 사진 여러 장으로, 하나라도 없으면 ZIP 하나로 묶어 보냅니다.
     */
    private fun prepareShare(shots: List<SessionShot>): SharePayload? {
        val uris = ArrayList<Uri>()
        for (shot in shots) {
            val shotAssets = assets[shot.id] ?: return null
            val uri = shotAssets.stampedUri
                ?: ExportStore.writeShareFile(this, "LINCAM_share_${shot.id}.jpg") { out ->
                    out.write(shotAssets.stampedBytes)
                }
            uris.add(uri ?: return buildZipSharePayload(shots))
        }
        return SharePayload(uris, isZip = false)
    }

    private fun buildZipSharePayload(shots: List<SessionShot>): SharePayload? {
        val zone = ZoneId.systemDefault()
        val names = SessionExportPlan.zipPhotoNames(shots, zone)
        val entries = ArrayList<Pair<String, ByteArray>>()
        shots.forEachIndexed { index, shot ->
            val stamped = assets[shot.id]?.stampedBytes ?: return@forEachIndexed
            entries += names[index] to stamped
        }
        entries += ExportPlan.MANIFEST_NAME to
            SessionExportPlan.manifestCsv(shots, zone, language).toByteArray(Charsets.UTF_8)
        val stream = java.io.ByteArrayOutputStream()
        ZipReportWriter.write(stream, entries)
        val bytes = stream.toByteArray()
        val zipName = SessionExportPlan.zipName(shots, zone) ?: "LINCAM_share.zip"
        val uri = ExportStore.writeShareFile(this, zipName) { out -> out.write(bytes) } ?: return null
        return SharePayload(arrayListOf(uri), isZip = true)
    }

    // ------------------------------------------------------------------ 전/후 비교

    private fun showBeforeAfterDialog(composed: Bitmap, pairing: BeforeAfterPlan.Pairing) {
        val view = layoutInflater.inflate(R.layout.dialog_before_after, null)
        view.findViewById<ImageView>(R.id.ivBeforeAfter).setImageBitmap(composed)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(BeforeAfterPlan.title(language, getString(R.string.app_name)))
            .setView(view)
            .create()
        view.findViewById<TextView>(R.id.btnBeforeAfterClose).setOnClickListener { dialog.dismiss() }
        view.findViewById<TextView>(R.id.btnBeforeAfterSave).setOnClickListener {
            lifecycleScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    PhotoStore.saveSingleImage(
                        this@MainActivity,
                        composed,
                        BeforeAfterPlan.fileName(pairing)
                    )
                }
                dialog.dismiss()
                showSnack(getString(if (saved) R.string.before_after_saved else R.string.sheet_export_failed))
            }
        }
        dialog.show()
    }
}
