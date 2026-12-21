package com.brinworks.logiscam

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Typeface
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
import com.brinworks.logiscam.core.DateStampFormatter
import com.brinworks.logiscam.ui.CameraOverlayView
import com.brinworks.logiscam.ui.HelpCopy
import com.brinworks.logiscam.util.DateStampRenderer
import com.brinworks.logiscam.util.PhotoStore
import com.brinworks.logiscam.util.imageProxyToBitmap
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private lateinit var btnShutter: View
    private lateinit var tvStorage: TextView

    private var imageCapture: ImageCapture? = null
    private var mode = Mode.DATE
    private var isCapturing = false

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
        btnShutter = findViewById(R.id.btnShutter)
        tvStorage = findViewById(R.id.tvStorage)

        liveTag.text = "● LIVE · AUTO"

        btnHelp.setOnClickListener { showHelpDialog() }
        btnModeDate.setOnClickListener { setMode(Mode.DATE) }
        btnModeSize.setOnClickListener { setMode(Mode.SIZE) }
        btnShutter.setOnClickListener { onShutterClicked() }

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
                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture
                )
                imageCapture = capture
            } catch (_: Throwable) {
                tvPermission.text = "카메라를 시작하지 못했습니다. 잠시 뒤 다시 시도합니다."
                tvPermission.visibility = View.VISIBLE
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setMode(newMode: Mode) {
        mode = newMode
        val dateSelected = newMode == Mode.DATE
        styleModeButton(btnModeDate, dateSelected)
        styleModeButton(btnModeSize, !dateSelected)
        cameraOverlay.modeLabel = if (dateSelected) "DATE" else "SIZE"
        if (dateSelected) {
            tvHelper.text = "찍은 사진 오른쪽 아래에 현재 날짜와 시간이 박힙니다. 사진은 Pictures/LogiScam 폴더에 저장됩니다."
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
        isCapturing = true
        btnShutter.isEnabled = false
        btnShutter.alpha = 0.55f
        capture.takePicture(
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bitmap = imageProxyToBitmap(image)
                    try { image.close() } catch (_: Throwable) { }
                    if (bitmap == null) {
                        captureFailed()
                        return
                    }
                    when (mode) {
                        Mode.DATE -> handleDateCapture(bitmap)
                        Mode.SIZE -> handleSizeCapture(bitmap)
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

    private fun handleDateCapture(bitmap: Bitmap) {
        val stamp = DateStampFormatter.format(System.currentTimeMillis())
        lifecycleScope.launch {
            val stamped = withContext(Dispatchers.Default) { DateStampRenderer.render(bitmap, stamp) }
            val uri = PhotoStore.saveJpeg(this@MainActivity, stamped)
            resetShutter()
            if (uri == null) {
                Toast.makeText(
                    this@MainActivity,
                    "사진을 저장하지 못했습니다. 저장 공간을 확인한 뒤 다시 시도할 수 있습니다.",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                showPreviewDialog(stamped)
            }
        }
    }

    private fun showPreviewDialog(bitmap: Bitmap) {
        val view = layoutInflater.inflate(R.layout.dialog_photo_preview, null)
        view.findViewById<ImageView>(R.id.ivPreview).setImageBitmap(bitmap)
        view.findViewById<TextView>(R.id.tvPreviewNote).text =
            "Pictures/LogiScam 폴더에 저장했습니다.\n날짜와 시간은 사진 오른쪽 아래에 박혀 있습니다."
        MaterialAlertDialogBuilder(this)
            .setTitle("날짜 사진")
            .setView(view)
            .setPositiveButton("확인", null)
            .show()
    }

    private fun handleSizeCapture(bitmap: Bitmap) {
        lifecycleScope.launch {
            val file = PhotoStore.writeCaptureCache(this@MainActivity, bitmap)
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
