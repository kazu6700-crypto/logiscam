package com.brinworks.logiscam

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.BeforeAfterPlan
import com.brinworks.logiscam.core.ClockReading
import com.brinworks.logiscam.core.ClockSource
import com.brinworks.logiscam.core.ExportPlan
import com.brinworks.logiscam.core.LevelGuide
import com.brinworks.logiscam.core.LevelIndicator
import com.brinworks.logiscam.core.LevelReading
import com.brinworks.logiscam.core.MemoPolicy
import com.brinworks.logiscam.core.PhotoMeasurement
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.SessionExportPlan
import com.brinworks.logiscam.core.SessionShot
import com.brinworks.logiscam.core.ShotAdvice
import com.brinworks.logiscam.core.ShotQuality
import com.brinworks.logiscam.core.ShareConfirm
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.TimeTrust
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.ui.CameraOverlayView
import com.brinworks.logiscam.ui.GuideText
import com.brinworks.logiscam.ui.HelpCopy
import com.brinworks.logiscam.util.AndroidCaptureClock
import com.brinworks.logiscam.util.BeforeAfterComposer
import com.brinworks.logiscam.util.CapturedJpeg
import com.brinworks.logiscam.util.ExportStore
import com.brinworks.logiscam.util.LocaleHelper
import com.brinworks.logiscam.util.PdfReportWriter
import com.brinworks.logiscam.util.PhotoStore
import com.brinworks.logiscam.util.ShotQualityAnalyzer
import com.brinworks.logiscam.util.ShareHelper
import com.brinworks.logiscam.util.WatermarkRenderer
import com.brinworks.logiscam.util.ZipReportWriter
import com.brinworks.logiscam.util.imageProxyToJpeg
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 린캠 메인 화면(v0.3.0 타임마크 UI)입니다.
 *
 * - 날짜(워터마크) 모드: 라이브 워터마크 미리보기, 템플릿 3종(입고검수·작업완료·불량기록), 현장명·메모 입력,
 *   촬영 직후 PDF·ZIP 저장 / 카카오톡 공유 / 원본·워터마크 사본 비교.
 * - 사진 측정 모드: 기준물과 잴 물건을 촬영하면 치수 측정 화면(MeasureActivity)으로 이동합니다.
 * - AR 줄자: ARCore 실시간 측정 화면(ARMeasureActivity)을 엽니다.
 */
class MainActivity : AppCompatActivity() {

    private enum class Mode { DATE, PHOTO }

    private data class ShotAssets(
        val originalBytes: ByteArray?,
        val stampedBytes: ByteArray,
        val originalUri: Uri?,
        val stampedUri: Uri?
    )

    private lateinit var previewView: PreviewView
    private lateinit var cameraOverlay: CameraOverlayView
    private lateinit var liveTag: TextView
    private lateinit var tvPermission: TextView
    private lateinit var btnHelp: TextView
    private lateinit var btnTorch: TextView
    private lateinit var btnFlip: TextView
    private lateinit var btnModeDate: TextView
    private lateinit var btnModePhoto: TextView
    private lateinit var btnModeAr: TextView
    private lateinit var datePanel: View
    private lateinit var btnTplInbound: TextView
    private lateinit var btnTplWork: TextView
    private lateinit var btnTplDefect: TextView
    private lateinit var etSite: EditText
    private lateinit var etMemo: EditText
    private lateinit var tvHelper: TextView
    private lateinit var tvGuide: TextView
    private lateinit var btnShutter: View
    private lateinit var tvStorage: TextView
    private lateinit var btnSessionPill: TextView
    private lateinit var btnExport: TextView
    private lateinit var btnKakao: TextView
    private lateinit var liveWatermarkCard: View
    private lateinit var tvLiveTemplate: TextView
    private lateinit var tvLiveClock: TextView
    private lateinit var tvLiveLines: TextView

    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var cameraReady = false
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var torchOn = false
    private var mode = Mode.DATE
    private var isCapturing = false
    private var template: WatermarkTemplate = WatermarkTemplate.INBOUND_CHECK

    /** 이번 실행(세션)에서 찍은 사진 목록과 실제 바이트입니다. 앱을 끄면 사라집니다. */
    private val session = ShotSession()
    private val assets = HashMap<Int, ShotAssets>()
    private val thumbCache = HashMap<Int, Bitmap>()

    private val language: AppLanguage
        get() = AppLanguage.fromTag(resources.configuration.locales[0].language) ?: AppLanguage.KOREAN

    // 촬영 보조(팰린): 수평 가이드와 저조도·흔들림 경고. 촬영은 막지 않고 안내만 띄웁니다.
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

    private val levelListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val reading = LevelIndicator.fromGravity(
                event.values[0].toDouble(), event.values[1].toDouble(), event.values[2].toDouble()
            ) ?: return
            val smoothed = LevelIndicator.smooth(smoothedLevel, reading)
            smoothedLevel = smoothed
            levelGuide = LevelIndicator.evaluate(smoothed)
            refreshGuideText()
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val languageWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) {
            refreshLiveWatermark()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            tvPermission.visibility = View.GONE
            updateLiveTag()
            startCamera()
        } else {
            cameraReady = false
            tvPermission.text = "카메라 권한이 필요합니다. 아래 촬영 버튼을 누르면 권한을 다시 요청합니다."
            tvPermission.visibility = View.VISIBLE
            updateLiveTag()
            refreshGuideText()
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
            Toast.makeText(this, "사진을 저장하려면 저장 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private val arLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == ARMeasureActivity.RESULT_SWITCH_TO_PHOTO) {
            setMode(Mode.PHOTO)
            Toast.makeText(this, R.string.ar_unsupported_toast, Toast.LENGTH_LONG).show()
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
        liveTag = findViewById(R.id.liveTag)
        tvPermission = findViewById(R.id.tvPermission)
        btnHelp = findViewById(R.id.btnHelp)
        btnTorch = findViewById(R.id.btnTorch)
        btnFlip = findViewById(R.id.btnFlip)
        btnModeDate = findViewById(R.id.btnModeDate)
        btnModePhoto = findViewById(R.id.btnModePhoto)
        btnModeAr = findViewById(R.id.btnModeAr)
        datePanel = findViewById(R.id.datePanel)
        btnTplInbound = findViewById(R.id.btnTplInbound)
        btnTplWork = findViewById(R.id.btnTplWork)
        btnTplDefect = findViewById(R.id.btnTplDefect)
        etSite = findViewById(R.id.etSite)
        etMemo = findViewById(R.id.etMemo)
        tvHelper = findViewById(R.id.tvHelper)
        tvGuide = findViewById(R.id.tvGuide)
        btnShutter = findViewById(R.id.btnShutter)
        tvStorage = findViewById(R.id.tvStorage)
        btnSessionPill = findViewById(R.id.btnSessionPill)
        btnExport = findViewById(R.id.btnExport)
        btnKakao = findViewById(R.id.btnKakao)
        liveWatermarkCard = findViewById(R.id.liveWatermarkCard)
        tvLiveTemplate = findViewById(R.id.tvLiveTemplate)
        tvLiveClock = findViewById(R.id.tvLiveClock)
        tvLiveLines = findViewById(R.id.tvLiveLines)

        updateLiveTag()
        styleTorchButton()

        val prefs = getSharedPreferences("logiscam", MODE_PRIVATE)
        template = WatermarkTemplate.fromId(prefs.getString("wm_template", null))
        etSite.setText(prefs.getString("wm_site", "") ?: "")
        etMemo.setText(template.defaultMemo(language))

        btnHelp.setOnClickListener { showHelpDialog() }
        btnTorch.setOnClickListener { toggleTorch() }
        btnFlip.setOnClickListener { flipCamera() }
        btnModeDate.setOnClickListener { setMode(Mode.DATE) }
        btnModePhoto.setOnClickListener { setMode(Mode.PHOTO) }
        btnModeAr.setOnClickListener { openArRuler() }
        btnTplInbound.setOnClickListener { selectTemplate(WatermarkTemplate.INBOUND_CHECK) }
        btnTplWork.setOnClickListener { selectTemplate(WatermarkTemplate.WORK_DONE) }
        btnTplDefect.setOnClickListener { selectTemplate(WatermarkTemplate.DEFECT) }
        etSite.addTextChangedListener(languageWatcher)
        etMemo.addTextChangedListener(languageWatcher)
        btnShutter.setOnClickListener { onShutterClicked() }
        btnSessionPill.setOnClickListener { openExportSheet(null) }
        btnExport.setOnClickListener { openExportSheet(null) }
        btnKakao.setOnClickListener { openExportSheet(session.all().lastOrNull()?.id) }

        applyTemplateStyle()
        updateSessionUi()
        AndroidCaptureClock.read(this) // Establish a session wall/monotonic anchor.
        setMode(Mode.DATE)

        // 첫 실행은 날짜 모드입니다. 기준물 설명은 사진 측정 모드에 처음 들어갈 때 띄웁니다.
        ensureCameraPermission()
    }

    override fun onResume() {
        super.onResume()
        shotState.reset()
        registerLevelSensor()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraReady = false
        }
        updateLiveTag()
        refreshGuideText()
        applyModeStyle()
        if (mode == Mode.DATE) {
            clockHandler.removeCallbacks(clockTicker)
            clockHandler.post(clockTicker)
        }
    }

    override fun onPause() {
        clockHandler.removeCallbacks(clockTicker)
        unregisterLevelSensor()
        super.onPause()
    }

    override fun onDestroy() {
        analysisExecutor.shutdown()
        super.onDestroy()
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

    /** 촬영 상태 경고가 있으면 먼저, 없으면 수평 가이드를 띄웁니다. 둘 다 없거나 카메라가 준비되지 않았으면 숨깁니다. */
    private fun refreshGuideText() {
        if (!cameraReady) {
            tvGuide.visibility = View.GONE
            return
        }
        val advice = shotAdvice
        val messageRes = when {
            advice != null && !advice.ok -> GuideText.shotMessageRes(advice)
            levelGuide != null -> GuideText.levelMessageRes(levelGuide!!)
            else -> null
        }
        if (messageRes == null) {
            tvGuide.visibility = View.GONE
        } else {
            tvGuide.setText(messageRes)
            tvGuide.visibility = View.VISIBLE
        }
    }

    // ------------------------------------------------------------------ 모드와 템플릿

    private fun setMode(newMode: Mode) {
        mode = newMode
        shotState.reset()
        shotAdvice = null
        refreshGuideText()
        applyModeStyle()
        if (newMode == Mode.DATE) {
            refreshLiveWatermark()
            clockHandler.removeCallbacks(clockTicker)
            clockHandler.post(clockTicker)
        } else {
            clockHandler.removeCallbacks(clockTicker)
            // 기준물이 필요한 이유는 사진 측정 모드에 처음 들어갈 때 한 번 보여 줍니다.
            val prefs = getSharedPreferences("logiscam", MODE_PRIVATE)
            if (!prefs.getBoolean("help_seen_photo_v1", false)) {
                prefs.edit().putBoolean("help_seen_photo_v1", true).apply()
                showHelpDialog()
            }
        }
    }

    /** 현재 모드에 맞춰 모드 막대·안내 문구·워터마크 카드 표시를 맞춥니다. */
    private fun applyModeStyle() {
        val isDate = mode == Mode.DATE
        styleModeButton(btnModeDate, isDate)
        styleModeButton(btnModePhoto, !isDate)
        btnModeAr.background = null
        btnModeAr.setTextColor(ContextCompat.getColor(this, R.color.muted_dark))
        btnModeAr.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL))

        cameraOverlay.modeLabel = if (isDate) "DATE" else "PHOTO"
        cameraOverlay.badgeSubtitle = if (isDate) "WATERMARK" else "0.5–1.0 m"
        cameraOverlay.showBadge = !isDate
        cameraOverlay.showRuler = !isDate

        datePanel.visibility = if (isDate) View.VISIBLE else View.GONE
        liveWatermarkCard.visibility = if (isDate) View.VISIBLE else View.GONE
        if (isDate) {
            tvHelper.text = getString(R.string.helper_date)
            tvStorage.text = getString(R.string.storage_date)
            btnShutter.contentDescription = getString(R.string.shutter_desc_date)
        } else {
            tvHelper.text = getString(R.string.helper_photo)
            tvStorage.text = getString(R.string.storage_photo)
            btnShutter.contentDescription = getString(R.string.shutter_desc_photo)
        }
    }

    private fun styleModeButton(button: TextView, selected: Boolean) {
        if (selected) {
            button.setBackgroundResource(R.drawable.bg_segment_active)
            button.setTextColor(ContextCompat.getColor(this, R.color.white))
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        } else {
            button.background = null
            button.setTextColor(ContextCompat.getColor(this, R.color.muted_dark))
            button.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL))
        }
    }

    private fun selectTemplate(newTemplate: WatermarkTemplate) {
        if (template == newTemplate) return
        // 사용자가 직접 입력·수정한 메모는 보존하고, 비었거나 이전 템플릿 기본값일 때만 새 기본값을 씁니다.
        val currentMemo = etMemo.text?.toString().orEmpty()
        val nextMemo = MemoPolicy.afterTemplateSwitch(currentMemo, template, newTemplate, language)
        template = newTemplate
        if (currentMemo != nextMemo) etMemo.setText(nextMemo)
        applyTemplateStyle()
        getSharedPreferences("logiscam", MODE_PRIVATE).edit()
            .putString("wm_template", newTemplate.id)
            .apply()
        refreshLiveWatermark()
    }

    private fun applyTemplateStyle() {
        styleTemplateChip(btnTplInbound, template == WatermarkTemplate.INBOUND_CHECK)
        styleTemplateChip(btnTplWork, template == WatermarkTemplate.WORK_DONE)
        styleTemplateChip(btnTplDefect, template == WatermarkTemplate.DEFECT)
    }

    private fun styleTemplateChip(button: TextView, selected: Boolean) {
        if (selected) {
            button.setBackgroundResource(R.drawable.bg_chip_active_dark)
            button.setTextColor(ContextCompat.getColor(this, R.color.white))
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        } else {
            button.setBackgroundResource(R.drawable.bg_chip_dark)
            button.setTextColor(ContextCompat.getColor(this, R.color.muted_dark))
            button.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL))
        }
    }

    private fun openArRuler() {
        // ARCore 확인과 세션 생성은 ARMeasureActivity 안에서 합니다. 쓸 수 없으면 결과 코드로 사진 측정 모드를 엽니다.
        styleModeButton(btnModeDate, false)
        styleModeButton(btnModePhoto, false)
        btnModeAr.setBackgroundResource(R.drawable.bg_segment_active)
        btnModeAr.setTextColor(ContextCompat.getColor(this, R.color.white))
        btnModeAr.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        arLauncher.launch(Intent(this, ARMeasureActivity::class.java))
    }

    // ------------------------------------------------------------------ 라이브 워터마크

    private fun siteText(): String? = etSite.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    private fun memoText(): String? = etMemo.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    private fun refreshLiveWatermark() {
        if (!::tvLiveTemplate.isInitialized) return
        val clock = try {
            AndroidCaptureClock.read(this)
        } catch (_: RuntimeException) {
            null
        } ?: return
        val zone = ZoneId.systemDefault()
        val data = WatermarkData(
            template = template,
            capturedAtMillis = clock.epochMs,
            zone = zone,
            siteName = siteText(),
            memo = memoText(),
            coordinates = null,
            hasLogo = false,
            timeSource = clock.source,
            wallClockChanged = clock.wallClockChanged,
            deviceClockDisagrees = clock.deviceClockDisagrees
        )
        tvLiveTemplate.text = template.title(language)
        val lines = WatermarkComposer.lines(data, language)
        tvLiveClock.text = lines.getOrNull(1) ?: WatermarkComposer.dateTime(clock.epochMs, zone, template.showsSeconds)
        // 시간 신뢰 등급(네트워크 확인 / 미확인 / 경고)을 색으로 보여 줍니다.
        val trust = TimeTrust.of(clock.source, clock.wallClockChanged, clock.deviceClockDisagrees)
        tvLiveClock.setTextColor(
            when (trust) {
                TimeTrust.VERIFIED -> 0xFFFFFFFF.toInt()
                TimeTrust.UNVERIFIED -> 0xFFFFE2A8.toInt()
                TimeTrust.WARNING -> 0xFFFFB3A6.toInt()
            }
        )
        val sourceColor = when (trust) {
            TimeTrust.VERIFIED -> 0xFF9FE3B5.toInt()
            TimeTrust.UNVERIFIED -> 0xFFF2C97D.toInt()
            TimeTrust.WARNING -> 0xFFFF9B8A.toInt()
        }
        val sourcePrefix = if (language == AppLanguage.KOREAN) "시간 기준" else "Time:"
        val extra = lines.drop(2)
        val builder = SpannableStringBuilder()
        extra.forEachIndexed { index, line ->
            if (index > 0) builder.append("\n")
            val start = builder.length
            builder.append(line)
            if (line.startsWith(sourcePrefix)) {
                builder.setSpan(ForegroundColorSpan(sourceColor), start, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        tvLiveLines.text = builder
        tvLiveLines.visibility = if (extra.isEmpty()) View.GONE else View.VISIBLE
    }

    // ------------------------------------------------------------------ 손전등·전후면 카메라

    private fun styleTorchButton() {
        if (!::btnTorch.isInitialized) return
        if (torchOn) {
            btnTorch.setBackgroundResource(R.drawable.bg_chip_active_dark)
            btnTorch.setTextColor(ContextCompat.getColor(this, R.color.white))
            btnTorch.contentDescription = getString(R.string.torch_off)
        } else {
            btnTorch.setBackgroundResource(R.drawable.bg_icon_button_dark)
            btnTorch.setTextColor(ContextCompat.getColor(this, R.color.accent_light))
            btnTorch.contentDescription = getString(R.string.torch_on)
        }
    }

    private fun toggleTorch() {
        val cam = camera
        if (cam == null || !cam.cameraInfo.hasFlashUnit()) {
            Toast.makeText(this, R.string.torch_unavailable, Toast.LENGTH_SHORT).show()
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
        styleTorchButton()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        }
    }

    // ------------------------------------------------------------------ 카메라

    /** 카메라 권한 상태에 맞춰 왼쪽 위 LIVE 배지를 바꿉니다. 권한이 없거나 준비 중이면 LIVE를 띄우지 않습니다. */
    private fun updateLiveTag() {
        if (!::liveTag.isInitialized) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        liveTag.text = when {
            !granted -> getString(R.string.live_tag_permission)
            cameraReady -> getString(R.string.live_tag_live)
            else -> getString(R.string.live_tag_waiting)
        }
    }

    private fun ensureCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            tvPermission.visibility = View.GONE
            updateLiveTag()
            startCamera()
        } else {
            cameraReady = false
            updateLiveTag()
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
                    runOnUiThread {
                        shotAdvice = advice
                        refreshGuideText()
                    }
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
                updateLiveTag()
                refreshGuideText()
                if (torchOn) {
                    try { camera?.cameraControl?.enableTorch(true) } catch (_: Throwable) { torchOn = false }
                }
                styleTorchButton()
            } catch (_: Throwable) {
                cameraReady = false
                updateLiveTag()
                tvPermission.text = "카메라를 시작하지 못했습니다. 잠시 뒤 다시 시도합니다."
                tvPermission.visibility = View.VISIBLE
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun onShutterClicked() {
        if (isCapturing) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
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
        btnShutter.alpha = 0.55f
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
        isCapturing = false
        btnShutter.isEnabled = true
        btnShutter.alpha = 1f
        Toast.makeText(this, "촬영에 실패했습니다. 다시 시도할 수 있습니다.", Toast.LENGTH_SHORT).show()
    }

    private fun resetShutter() {
        isCapturing = false
        btnShutter.isEnabled = true
        btnShutter.alpha = 1f
    }

    // ------------------------------------------------------------------ 날짜(워터마크) 촬영

    private fun handleDateCapture(jpeg: CapturedJpeg, clock: ClockReading) {
        val shotTemplate = template
        val shotSite = siteText()
        val shotMemo = memoText()
        val zone = ZoneId.systemDefault()
        val lang = language
        val data = WatermarkData(
            template = shotTemplate,
            capturedAtMillis = clock.epochMs,
            zone = zone,
            siteName = shotSite,
            memo = shotMemo,
            coordinates = null,
            hasLogo = false,
            timeSource = clock.source,
            wallClockChanged = clock.wallClockChanged,
            deviceClockDisagrees = clock.deviceClockDisagrees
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
                Toast.makeText(this@MainActivity, R.string.time_save_failed, Toast.LENGTH_LONG).show()
                return@launch
            }
            val (stampedBytes, saved) = result
            if (saved == null) {
                Toast.makeText(this@MainActivity, R.string.time_save_failed, Toast.LENGTH_LONG).show()
            }
            val shot = session.add(
                template = shotTemplate,
                capturedAtMillis = clock.epochMs,
                zone = zone,
                siteName = shotSite,
                memo = shotMemo,
                coordinates = null,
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
                Toast.makeText(
                    this@MainActivity,
                    "사진을 준비하지 못했습니다. 다시 시도할 수 있습니다.",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                val intent = Intent(this@MainActivity, MeasureActivity::class.java)
                    .putExtra(MeasureActivity.EXTRA_PHOTO_PATH, file.absolutePath)
                    .putExtra(MeasureActivity.EXTRA_PHOTO_ROTATION, jpeg.rotationDegrees)
                    .putExtra(MeasureActivity.EXTRA_CAPTURED_AT, clock?.epochMs ?: System.currentTimeMillis())
                    .putExtra(MeasureActivity.EXTRA_WALL_CHANGED, clock?.wallClockChanged ?: false)
                    .putExtra(MeasureActivity.EXTRA_DEVICE_DISAGREES, clock?.deviceClockDisagrees ?: false)
                clock?.source?.let { intent.putExtra(MeasureActivity.EXTRA_CLOCK_SOURCE, it.name) }
                measureLauncher.launch(intent)
            }
        }
    }

    /** 사진 측정 화면에서 `측정 결과 저장`을 누르면 돌아오는 치수·기준물·결과 사진을 세션에 붙입니다. */
    private fun handleMeasureResult(data: Intent?) {
        if (data == null) return
        val imagePath = data.getStringExtra(MeasureActivity.RESULT_IMAGE_PATH)
        if (imagePath == null) {
            Toast.makeText(this, R.string.measure_save_failed, Toast.LENGTH_SHORT).show()
            return
        }
        fun valueExtra(key: String): Double? =
            if (data.hasExtra(key)) {
                data.getDoubleExtra(key, Double.NaN).takeIf { it.isFinite() && it >= 0.0 }
            } else null
        val reference = ReferenceType.entries.firstOrNull {
            it.name == data.getStringExtra(MeasureActivity.RESULT_REFERENCE)
        } ?: ReferenceType.SHIPPING_LABEL
        val measurement = PhotoMeasurement(
            widthMm = valueExtra(MeasureActivity.RESULT_WIDTH_MM),
            depthMm = valueExtra(MeasureActivity.RESULT_DEPTH_MM),
            heightMm = valueExtra(MeasureActivity.RESULT_HEIGHT_MM),
            reference = reference,
            longHorizontal = data.getBooleanExtra(MeasureActivity.RESULT_LONG_HORIZONTAL, true)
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
                Toast.makeText(this@MainActivity, R.string.measure_save_failed, Toast.LENGTH_SHORT).show()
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
            Toast.makeText(this@MainActivity, R.string.measure_saved, Toast.LENGTH_SHORT).show()
            openExportSheet(focusShotId = shot.id)
        }
    }

    // ------------------------------------------------------------------ 세션 목록과 내보내기 시트

    private fun updateSessionUi() {
        btnSessionPill.text = getString(R.string.session_pill, session.size)
        btnExport.text = getString(R.string.export_pill, session.size)
        val hasShots = session.size > 0
        btnKakao.alpha = if (hasShots) 1f else 0.5f
        btnSessionPill.alpha = if (hasShots) 1f else 0.7f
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

    private fun openExportSheet(focusShotId: Int?) {
        if (session.isEmpty) {
            Toast.makeText(this, R.string.sheet_no_shot, Toast.LENGTH_SHORT).show()
            return
        }
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_export, null)
        dialog.setContentView(view)

        val tvSheetCount = view.findViewById<TextView>(R.id.tvSheetCount)
        val btnSelectToggle = view.findViewById<TextView>(R.id.btnSelectToggle)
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
        val btnSheetClose = view.findViewById<TextView>(R.id.btnSheetClose)

        var previewId = focusShotId ?: session.all().last().id
        var showOriginal = false
        var busy = false
        val density = resources.displayMetrics.density

        fun shotLabel(shot: SessionShot): String {
            val time = ExportPlan.dateTimeText(shot.capturedAtMillis, shot.zone).substring(11, 16)
            return getString(R.string.shot_label, shot.id, time)
        }

        fun styleToggle(button: TextView, selected: Boolean) {
            if (selected) {
                button.setBackgroundResource(R.drawable.bg_chip_active_dark)
                button.setTextColor(ContextCompat.getColor(this, R.color.white))
                button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            } else {
                button.setBackgroundResource(R.drawable.bg_chip_dark)
                button.setTextColor(ContextCompat.getColor(this, R.color.muted_dark))
                button.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL))
            }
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
            val measureLine = previewMeasurement?.sheetLine(language)
            tvSheetMeasure.text = measureLine.orEmpty()
            tvSheetMeasure.visibility = if (measureLine != null) View.VISIBLE else View.GONE
            styleToggle(btnPreviewStamped, !showOriginal)
            styleToggle(btnPreviewOriginal, showOriginal)
            btnPreviewOriginal.alpha = if (canOriginal) 1f else 0.45f

            shotStrip.removeAllViews()
            all.forEach { shot ->
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding((3 * density).toInt(), 0, (3 * density).toInt(), 0)
                }
                val thumbSize = (62 * density).toInt()
                val image = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(thumbSize, thumbSize)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageBitmap(thumbFor(shot.id))
                    setBackgroundResource(
                        if (shot.selected) R.drawable.bg_thumb_sel else R.drawable.bg_thumb_unsel
                    )
                    clipToOutline = true
                    alpha = if (shot.selected) 1f else 0.4f
                }
                item.addView(image)
                val label = TextView(this).apply {
                    text = shotLabel(shot)
                    textSize = 9f
                    setTextColor(
                        ContextCompat.getColor(
                            this@MainActivity,
                            if (shot.id == previewId) R.color.accent_light else R.color.muted_dark
                        )
                    )
                    gravity = Gravity.CENTER
                }
                item.addView(label)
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
            val canCompare = selected.size >= 2 && !busy
            btnBeforeAfter.isEnabled = canCompare
            btnBeforeAfter.alpha = if (canCompare) 1f else 0.45f
            btnBeforeAfter.setBackgroundResource(R.drawable.bg_chip_dark)
            btnBeforeAfter.setTextColor(
                ContextCompat.getColor(this, if (canCompare) R.color.accent_light else R.color.muted_dark)
            )
            btnBeforeAfter.setTypeface(
                Typeface.create(if (canCompare) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            )
        }

        fun setBusy(value: Boolean) {
            busy = value
            refresh()
        }

        fun finishExport(uri: Uri?, label: String, count: Int) {
            setBusy(false)
            if (uri != null) {
                Toast.makeText(
                    this,
                    getString(R.string.sheet_exported, label, count),
                    Toast.LENGTH_LONG
                ).show()
                dialog.dismiss()
            } else {
                Toast.makeText(this, R.string.sheet_export_failed, Toast.LENGTH_LONG).show()
            }
        }

        fun exportPdf() {
            val shots = session.selected()
            if (shots.isEmpty()) {
                Toast.makeText(this, R.string.sheet_nothing_selected, Toast.LENGTH_SHORT).show()
                return
            }
            val zone = ZoneId.systemDefault()
            val lang = language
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
                            ExportPlan.dateTimeText(System.currentTimeMillis(), zone),
                            shots.size
                        )
                        try {
                            PdfReportWriter.write(out, SessionExportPlan.pdfTitle(lang), generated, pages)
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
                Toast.makeText(this, R.string.sheet_nothing_selected, Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, R.string.sheet_nothing_selected, Toast.LENGTH_SHORT).show()
                return
            }
            val lang = language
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
                            SessionExportPlan.shareBundleCaption(shots, lang),
                            preferKakao = true
                        )
                    } ?: false
                    else -> ShareHelper.shareMultiple(
                        this@MainActivity,
                        payload.uris,
                        "image/jpeg",
                        if (shots.size == 1) SessionExportPlan.shareCaption(shots.first(), lang)
                        else SessionExportPlan.shareBundleCaption(shots, lang),
                        preferKakao = true
                    )
                }
                setBusy(false)
                if (!shared) {
                    Toast.makeText(this@MainActivity, R.string.export_no_app, Toast.LENGTH_SHORT).show()
                }
            }
        }

        /** 카카오톡이 바로 최근 대화 목록을 띄우므로, 잘못 보내지 않도록 사진 수·워터마크 여부를 보여 주고 한 번 묻습니다. */
        fun confirmShareSelection() {
            val shots = session.selected()
            if (shots.isEmpty()) {
                Toast.makeText(this, R.string.sheet_nothing_selected, Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, R.string.before_after_need_two, Toast.LENGTH_SHORT).show()
                return
            }
            val lang = language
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
                            BeforeAfterPlan.title(lang), beforeLabel, afterLabel,
                            BeforeAfterPlan.caption(pairing, lang)
                        )
                    } finally {
                        beforeBitmap.recycle()
                        afterBitmap.recycle()
                    }
                }
                setBusy(false)
                if (composed == null) {
                    Toast.makeText(this@MainActivity, R.string.sheet_export_failed, Toast.LENGTH_SHORT).show()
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
                Toast.makeText(this, R.string.shot_original_missing, Toast.LENGTH_SHORT).show()
            } else {
                showOriginal = true
                refresh()
            }
        }
        btnSelectToggle.setOnClickListener {
            session.toggleAllSelection()
            refresh()
        }
        btnSheetPdf.setOnClickListener { if (!busy) exportPdf() }
        btnSheetZip.setOnClickListener { if (!busy) exportZip() }
        btnSheetKakao.setOnClickListener { if (!busy) confirmShareSelection() }
        btnBeforeAfter.setOnClickListener { if (!busy) showBeforeAfter() }
        btnSheetClose.setOnClickListener { dialog.dismiss() }

        dialog.show()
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
            .setTitle(BeforeAfterPlan.title(language))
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
                Toast.makeText(
                    this@MainActivity,
                    if (saved) R.string.before_after_saved else R.string.sheet_export_failed,
                    Toast.LENGTH_LONG
                ).show()
            }
        }
        dialog.show()
    }

    // ------------------------------------------------------------------ 도움말

    private fun showHelpDialog(onDismiss: (() -> Unit)? = null) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(HelpCopy.TITLE)
            .setMessage(HelpCopy.BODY)
            .setPositiveButton("확인", null)
            .create()
        dialog.setOnDismissListener { onDismiss?.invoke() }
        dialog.show()
    }
}
