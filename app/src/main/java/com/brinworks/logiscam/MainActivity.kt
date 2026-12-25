package com.brinworks.logiscam

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Typeface
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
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
import com.brinworks.logiscam.core.ClockReading
import com.brinworks.logiscam.core.DateStampFormatter
import com.brinworks.logiscam.core.LevelGuide
import com.brinworks.logiscam.core.LevelIndicator
import com.brinworks.logiscam.core.LevelReading
import com.brinworks.logiscam.core.ShotAdvice
import com.brinworks.logiscam.core.ShotQuality
import com.brinworks.logiscam.core.TimeSource
import com.brinworks.logiscam.ui.CameraOverlayView
import com.brinworks.logiscam.ui.GuideText
import com.brinworks.logiscam.ui.HelpCopy
import com.brinworks.logiscam.util.AndroidCaptureClock
import com.brinworks.logiscam.util.CapturedJpeg
import com.brinworks.logiscam.util.DateStampRenderer
import com.brinworks.logiscam.util.LocaleHelper
import com.brinworks.logiscam.util.PhotoStore
import com.brinworks.logiscam.util.ShotQualityAnalyzer
import com.brinworks.logiscam.util.imageProxyToJpeg
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private enum class Mode { DATE, SIZE }

    private lateinit var previewView: PreviewView
    private lateinit var cameraOverlay: CameraOverlayView
    private lateinit var liveTag: TextView
    private lateinit var tvPermission: TextView
    private lateinit var btnHelp: TextView
    private lateinit var btnModeDate: TextView
    private lateinit var btnModeSize: TextView
    private lateinit var tvHelper: TextView
    private lateinit var tvGuide: TextView
    private lateinit var btnShutter: View
    private lateinit var tvStorage: TextView

    private var imageCapture: ImageCapture? = null
    private var mode = Mode.DATE
    private var isCapturing = false

    // 촬영 보조(팰린): 수평 가이드와 저조도·흔들림 경고. 촬영은 막지 않고 안내만 띄웁니다.
    private var sensorManager: SensorManager? = null
    private var smoothedLevel: LevelReading? = null
    private var levelGuide: LevelGuide? = null
    private var shotAdvice: ShotAdvice? = null
    private val shotState = ShotQualityAnalyzer.State()
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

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

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            tvPermission.visibility = View.GONE
            startCamera()
        } else {
            tvPermission.text = "카메라 권한이 필요합니다. 아래 촬영 버튼을 누르면 권한을 다시 요청합니다."
            tvPermission.visibility = View.VISIBLE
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        cameraOverlay = findViewById(R.id.cameraOverlay)
        liveTag = findViewById(R.id.liveTag)
        tvPermission = findViewById(R.id.tvPermission)
        btnHelp = findViewById(R.id.btnHelp)
        btnModeDate = findViewById(R.id.btnModeDate)
        btnModeSize = findViewById(R.id.btnModeSize)
        tvHelper = findViewById(R.id.tvHelper)
        tvGuide = findViewById(R.id.tvGuide)
        btnShutter = findViewById(R.id.btnShutter)
        tvStorage = findViewById(R.id.tvStorage)

        liveTag.text = "● LIVE · AUTO"

        btnHelp.setOnClickListener { showHelpDialog() }
        btnModeDate.setOnClickListener { setMode(Mode.DATE) }
        btnModeSize.setOnClickListener { setMode(Mode.SIZE) }
        btnShutter.setOnClickListener { onShutterClicked() }

        AndroidCaptureClock.read(this) // Establish a session wall/monotonic anchor.
        setMode(Mode.DATE)

        val prefs = getSharedPreferences("logiscam", MODE_PRIVATE)
        val firstLaunch = !prefs.getBoolean("help_seen_v1", false)
        if (firstLaunch) {
            prefs.edit().putBoolean("help_seen_v1", true).apply()
            showHelpDialog(onDismiss = { ensureCameraPermission() })
        } else {
            ensureCameraPermission()
        }
    }

    override fun onResume() {
        super.onResume()
        shotState.reset()
        registerLevelSensor()
    }

    override fun onPause() {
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

    /** 촬영 상태 경고가 있으면 먼저, 없으면 수평 가이드를 띄웁니다. 둘 다 없으면 숨깁니다. */
    private fun refreshGuideText() {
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

    private fun ensureCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            tvPermission.visibility = View.GONE
            startCamera()
        } else {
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
                val boundWithAnalysis = try {
                    provider.bindToLifecycle(
                        this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, analysis
                    )
                    true
                } catch (_: Throwable) {
                    false
                }
                if (!boundWithAnalysis) {
                    // 분석용 사용을 붙이지 못하면 기존처럼 미리보기·촬영만으로 엽니다.
                    provider.bindToLifecycle(
                        this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture
                    )
                }
                imageCapture = capture
            } catch (_: Throwable) {
                tvPermission.text = "카메라를 시작하지 못했습니다. 잠시 뒤 다시 시도합니다."
                tvPermission.visibility = View.VISIBLE
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setMode(newMode: Mode) {
        mode = newMode
        shotState.reset()
        shotAdvice = null
        refreshGuideText()
        val dateSelected = newMode == Mode.DATE
        styleModeButton(btnModeDate, dateSelected)
        styleModeButton(btnModeSize, !dateSelected)
        cameraOverlay.modeLabel = if (dateSelected) "DATE" else "SIZE"
        if (dateSelected) {
            tvHelper.text = getString(R.string.time_date_help)
            tvStorage.text = "Pictures/LogiScam · JPEG · 날짜 고정"
            btnShutter.contentDescription = "날짜 사진 찍기"
        } else {
            tvHelper.text = "기준물과 잴 물건을 함께 담아 촬영합니다. 촬영한 사진에서 기준물의 네 모서리와 두 점을 찍어 치수를 잽니다."
            tvStorage.text = "촬영 후 치수 측정 화면으로 이동합니다"
            btnShutter.contentDescription = "사이즈 측정 사진 찍기"
        }
    }

    private fun styleModeButton(button: TextView, selected: Boolean) {
        if (selected) {
            button.setBackgroundResource(R.drawable.bg_segment_active)
            button.setTextColor(ContextCompat.getColor(this, R.color.white))
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        } else {
            button.background = null
            button.setTextColor(ContextCompat.getColor(this, R.color.muted))
            button.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL))
        }
    }

    private fun onShutterClicked() {
        if (isCapturing) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        if (mode == Mode.DATE && Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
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
                        if (captureMode == Mode.DATE) AndroidCaptureClock.read(this@MainActivity) else null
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
                        handleSizeCapture(jpeg)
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

    private fun handleDateCapture(jpeg: CapturedJpeg, clock: ClockReading) {
        val stamp = DateStampFormatter.formatWithOffset(clock.epochMs)
        val source = getString(when (clock.source) {
            TimeSource.ANDROID_NETWORK -> R.string.time_network_source
            TimeSource.DEVICE_OFFLINE -> R.string.time_offline_source
            TimeSource.DEVICE_NETWORK_UNAVAILABLE -> R.string.time_unverified_source
        })
        val flag = when {
            clock.wallClockChanged -> getString(R.string.time_clock_changed)
            clock.deviceClockDisagrees -> getString(R.string.time_clock_differs)
            else -> null
        }
        val provenance = listOfNotNull(source, flag).joinToString(" · ")
        lifecycleScope.launch {
            val stamped = withContext(Dispatchers.Default) {
                val bitmap = jpeg.decode() ?: return@withContext null
                try { DateStampRenderer.render(bitmap, stamp, provenance) } finally { bitmap.recycle() }
            }
            if (stamped == null) {
                captureFailed()
                return@launch
            }
            val saved = PhotoStore.saveDatePair(this@MainActivity, jpeg.bytes, stamped)
            resetShutter()
            if (!saved) {
                stamped.recycle()
                Toast.makeText(this@MainActivity, R.string.time_save_failed, Toast.LENGTH_LONG).show()
            } else {
                showPreviewDialog(stamped, provenance)
            }
        }
    }

    private fun showPreviewDialog(bitmap: Bitmap, provenance: String) {
        val view = layoutInflater.inflate(R.layout.dialog_photo_preview, null)
        view.findViewById<ImageView>(R.id.ivPreview).setImageBitmap(bitmap)
        view.findViewById<TextView>(R.id.tvPreviewNote).text = getString(R.string.time_preview_note, provenance)
        MaterialAlertDialogBuilder(this)
            .setTitle("날짜 사진")
            .setView(view)
            .setPositiveButton("확인", null)
            .show()
    }

    private fun handleSizeCapture(jpeg: CapturedJpeg) {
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
                startActivity(
                    Intent(this@MainActivity, MeasureActivity::class.java)
                        .putExtra(MeasureActivity.EXTRA_PHOTO_PATH, file.absolutePath)
                        .putExtra(MeasureActivity.EXTRA_PHOTO_ROTATION, jpeg.rotationDegrees)
                )
            }
        }
    }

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
