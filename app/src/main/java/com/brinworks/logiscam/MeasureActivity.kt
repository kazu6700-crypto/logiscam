package com.brinworks.logiscam

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.Vec2
import com.brinworks.logiscam.core.calibratePlane
import com.brinworks.logiscam.core.formatDistance
import com.brinworks.logiscam.core.inferLongHorizontal
import com.brinworks.logiscam.core.orderQuad
import com.brinworks.logiscam.detect.ReferenceDetector
import com.brinworks.logiscam.ui.HelpCopy
import com.brinworks.logiscam.ui.MeasureView
import com.brinworks.logiscam.util.rotateCapture
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MeasureActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PHOTO_PATH = "photo_path"
        const val EXTRA_PHOTO_ROTATION = "photo_rotation"

        // MainActivity가 촬영 순간에 읽은 시각·시간 출처를 함께 넘겨받아, 저장할 때 그대로 돌려줍니다.
        const val EXTRA_CAPTURED_AT = "captured_at"
        const val EXTRA_CLOCK_SOURCE = "clock_source"
        const val EXTRA_WALL_CHANGED = "wall_changed"
        const val EXTRA_DEVICE_DISAGREES = "device_disagrees"

        // 측정 결과 저장(RESULT_OK) 때 MainActivity로 돌려주는 값입니다.
        const val RESULT_WIDTH_MM = "result_width_mm"
        const val RESULT_DEPTH_MM = "result_depth_mm"
        const val RESULT_HEIGHT_MM = "result_height_mm"
        const val RESULT_REFERENCE = "result_reference"
        const val RESULT_LONG_HORIZONTAL = "result_long_horizontal"
        const val RESULT_IMAGE_PATH = "result_image_path"
    }

    private enum class Phase { DETECTING, REF_AUTO, REF_MANUAL, MEASURE }

    private lateinit var measureView: MeasureView
    private lateinit var btnRetakeTop: TextView
    private lateinit var btnMeasureHelp: TextView
    private lateinit var btnRefLabel: TextView
    private lateinit var btnRefA4: TextView
    private lateinit var btnRefCard: TextView
    private lateinit var tvReferenceMeta: TextView
    private lateinit var btnOrientation: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvWidth: TextView
    private lateinit var tvDepth: TextView
    private lateinit var tvHeight: TextView
    private lateinit var btnMeasureStart: TextView
    private lateinit var btnUndo: TextView
    private lateinit var btnResetRef: TextView
    private lateinit var btnRetake: TextView
    private lateinit var btnSaveResult: TextView

    private var bitmap: Bitmap? = null
    private var spec: ReferenceType = ReferenceType.SHIPPING_LABEL
    private var phase: Phase = Phase.DETECTING
    private var longHorizontal: Boolean = true
    private var orientationUserSet = false
    private var calibration: com.brinworks.logiscam.core.PlaneCalibration? = null
    private var manualRef = ArrayList<Vec2>()
    private var manualError = false
    private var detectJob: Job? = null
    private var saving = false
    /** 마지막으로 계산한 가로·세로·높이(mm)입니다. 계산되지 않은 칸은 null입니다. */
    private var lastValues: List<Double?> = listOf(null, null, null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_measure)

        val path = intent.getStringExtra(EXTRA_PHOTO_PATH)
        val rotation = intent.getIntExtra(EXTRA_PHOTO_ROTATION, 0)
        val decoded = if (path != null) BitmapFactory.decodeFile(path)?.let { rotateCapture(it, rotation) } else null
        if (decoded == null) {
            Toast.makeText(this, "측정할 사진을 불러오지 못했습니다. 카메라 화면으로 돌아갑니다.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        bitmap = decoded

        measureView = findViewById(R.id.measureView)
        btnRetakeTop = findViewById(R.id.btnRetakeTop)
        btnMeasureHelp = findViewById(R.id.btnMeasureHelp)
        btnRefLabel = findViewById(R.id.btnRefLabel)
        btnRefA4 = findViewById(R.id.btnRefA4)
        btnRefCard = findViewById(R.id.btnRefCard)
        tvReferenceMeta = findViewById(R.id.tvReferenceMeta)
        btnOrientation = findViewById(R.id.btnOrientation)
        tvStatus = findViewById(R.id.tvStatus)
        tvWidth = findViewById(R.id.tvWidth)
        tvDepth = findViewById(R.id.tvDepth)
        tvHeight = findViewById(R.id.tvHeight)
        btnMeasureStart = findViewById(R.id.btnMeasureStart)
        btnUndo = findViewById(R.id.btnUndo)
        btnResetRef = findViewById(R.id.btnResetRef)
        btnRetake = findViewById(R.id.btnRetake)
        btnSaveResult = findViewById(R.id.btnSaveResult)

        measureView.setPhoto(decoded)
        measureView.onTap = { point -> handleTap(point) }
        measureView.onGeometryChanged = { refresh() }

        btnRetakeTop.setOnClickListener { finish() }
        btnRetake.setOnClickListener { finish() }
        btnMeasureHelp.setOnClickListener { showHelpDialog() }

        btnRefLabel.setOnClickListener { selectReference(ReferenceType.SHIPPING_LABEL) }
        btnRefA4.setOnClickListener { selectReference(ReferenceType.A4) }
        btnRefCard.setOnClickListener { selectReference(ReferenceType.CARD) }

        btnOrientation.setOnClickListener {
            longHorizontal = !longHorizontal
            orientationUserSet = true
            refresh()
        }
        btnMeasureStart.setOnClickListener {
            if (phase == Phase.REF_AUTO && calibration != null) {
                phase = Phase.MEASURE
                refresh()
            }
        }
        btnUndo.setOnClickListener { undo() }
        btnResetRef.setOnClickListener { handleResetReference() }
        btnSaveResult.setOnClickListener { saveResult() }

        updateRefChips()
        runAutoDetect()
    }

    override fun onDestroy() {
        detectJob?.cancel()
        if (isFinishing) {
            val path = intent.getStringExtra(EXTRA_PHOTO_PATH)
            if (path != null) runCatching {
                val file = File(path).canonicalFile
                if (file.parentFile == cacheDir.canonicalFile && file.name.startsWith("measure_capture_")) file.delete()
            }
        }
        super.onDestroy()
    }

    private fun selectReference(type: ReferenceType) {
        if (spec == type) return
        spec = type
        updateRefChips()
        refresh()
    }

    private fun updateRefChips() {
        styleChip(btnRefLabel, spec == ReferenceType.SHIPPING_LABEL)
        styleChip(btnRefA4, spec == ReferenceType.A4)
        styleChip(btnRefCard, spec == ReferenceType.CARD)
    }

    private fun styleChip(button: TextView, selected: Boolean) {
        if (selected) {
            button.setBackgroundResource(R.drawable.bg_chip_active)
            button.setTextColor(ContextCompat.getColor(this, R.color.white))
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        } else {
            button.setBackgroundResource(R.drawable.bg_chip)
            button.setTextColor(ContextCompat.getColor(this, R.color.text))
            button.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL))
        }
    }

    private fun runAutoDetect() {
        detectJob?.cancel()
        val bmp = bitmap ?: return
        phase = Phase.DETECTING
        manualError = false
        orientationUserSet = false
        manualRef.clear()
        measureView.setReferencePoints(emptyList())
        measureView.clearMeasurePoints()
        refresh()

        detectJob = lifecycleScope.launch {
            val detected = withContext(Dispatchers.Default) {
                ReferenceDetector.detect(bmp, spec)
            }
            if (isFinishing || isDestroyed) return@launch
            val ordered = detected?.let { orderQuad(it) }
            if (ordered != null) {
                phase = Phase.REF_AUTO
                longHorizontal = inferLongHorizontal(ordered)
                measureView.setReferencePoints(ordered)
            } else {
                phase = Phase.REF_MANUAL
                manualRef.clear()
                measureView.setReferencePoints(emptyList())
            }
            refresh()
        }
    }

    private fun startManualReference() {
        detectJob?.cancel()
        phase = Phase.REF_MANUAL
        manualError = false
        manualRef.clear()
        measureView.setReferencePoints(emptyList())
        measureView.clearMeasurePoints()
        refresh()
    }

    private fun handleResetReference() {
        when (phase) {
            Phase.DETECTING, Phase.REF_AUTO -> startManualReference()
            Phase.REF_MANUAL -> runAutoDetect()
            Phase.MEASURE -> startManualReference()
        }
    }

    private fun handleTap(point: Vec2) {
        when (phase) {
            Phase.DETECTING, Phase.REF_AUTO -> Unit
            Phase.REF_MANUAL -> {
                if (manualRef.size >= 4) return
                manualError = false
                manualRef.add(point)
                measureView.setReferencePoints(manualRef.toList())
                if (manualRef.size == 4) {
                    val ordered = orderQuad(manualRef)
                    if (ordered != null) {
                        val inferred = if (orientationUserSet) longHorizontal else inferLongHorizontal(ordered)
                        val test = calibratePlane(spec, ordered, inferred)
                        if (test != null) {
                            longHorizontal = inferred
                            measureView.setReferencePoints(ordered)
                            phase = Phase.MEASURE
                        } else {
                            manualError = true
                            manualRef.clear()
                            measureView.setReferencePoints(emptyList())
                        }
                    } else {
                        manualError = true
                        manualRef.clear()
                        measureView.setReferencePoints(emptyList())
                    }
                }
                refresh()
            }
            Phase.MEASURE -> {
                if (measureView.measurementPoints().size < 6) {
                    measureView.addMeasurePoint(point)
                    refresh()
                }
            }
        }
    }

    private fun undo() {
        when (phase) {
            Phase.REF_MANUAL -> {
                if (manualRef.isNotEmpty()) {
                    manualRef.removeAt(manualRef.lastIndex)
                    manualError = false
                    measureView.setReferencePoints(manualRef.toList())
                    refresh()
                }
            }
            Phase.MEASURE -> {
                measureView.removeLastMeasurePoint()
                refresh()
            }
            else -> Unit
        }
    }

    private fun refresh() {
        val corners = measureView.referencePoints()
        calibration = if (corners.size == 4) {
            calibratePlane(spec, corners, longHorizontal)
        } else {
            null
        }
        updateMeasurementValues()
        updateMeta()
        updateStatusAndButtons()
    }

    private fun updateMeta() {
        tvReferenceMeta.text = "기준 ${spec.sizeText}"
        btnOrientation.text = if (longHorizontal) "긴 변: 가로" else "긴 변: 세로"
    }

    private fun updateMeasurementValues() {
        val points = measureView.measurementPoints()
        val values = ArrayList<Double?>(3)
        val labels = ArrayList<String?>(3)
        for (pairIndex in 0 until 3) {
            val first = pairIndex * 2
            val second = first + 1
            val value = if (calibration != null && points.size > second) {
                calibration?.distanceMm(points[first], points[second])
            } else {
                null
            }
            values.add(value)
            labels.add(formatDistance(value))
        }
        tvWidth.text = labels[0]
        tvDepth.text = labels[1]
        tvHeight.text = labels[2]
        measureView.setMeasureLabels(labels)
        lastValues = values
    }

    private fun hasAnyValue(): Boolean = lastValues.any { it != null && it.isFinite() && it >= 0.0 }

    /**
     * 지금 화면의 측정값(가로·세로·높이)과 기준물·고지 오차를 사진 기록으로 저장해
     * MainActivity로 돌려보냅니다. 저장되면 촬영 결과 시트→PDF·ZIP·manifest.csv에 이어집니다.
     */
    private fun saveResult() {
        if (saving || phase != Phase.MEASURE || !hasAnyValue()) return
        val bitmap = measureView.renderResultBitmap()
        if (bitmap == null) {
            Toast.makeText(this, R.string.measure_save_failed, Toast.LENGTH_SHORT).show()
            return
        }
        saving = true
        btnSaveResult.isEnabled = false
        btnSaveResult.alpha = 0.55f
        val values = lastValues
        val specName = spec.name
        val longHorizontalValue = longHorizontal
        val echoCapturedAt = intent.getLongExtra(EXTRA_CAPTURED_AT, System.currentTimeMillis())
        val echoSource = intent.getStringExtra(EXTRA_CLOCK_SOURCE)
        val echoWallChanged = intent.getBooleanExtra(EXTRA_WALL_CHANGED, false)
        val echoDisagrees = intent.getBooleanExtra(EXTRA_DEVICE_DISAGREES, false)

        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val out = File.createTempFile("measure_result_", ".jpg", cacheDir)
                    val ok = out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    if (ok) out else { out.delete(); null }
                } catch (_: Throwable) {
                    null
                }
            }
            bitmap.recycle()
            if (file == null) {
                saving = false
                refresh()
                Toast.makeText(this@MeasureActivity, R.string.measure_save_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val data = Intent().apply {
                putExtra(RESULT_IMAGE_PATH, file.absolutePath)
                values[0]?.let { putExtra(RESULT_WIDTH_MM, it) }
                values[1]?.let { putExtra(RESULT_DEPTH_MM, it) }
                values[2]?.let { putExtra(RESULT_HEIGHT_MM, it) }
                putExtra(RESULT_REFERENCE, specName)
                putExtra(RESULT_LONG_HORIZONTAL, longHorizontalValue)
                putExtra(EXTRA_CAPTURED_AT, echoCapturedAt)
                if (echoSource != null) putExtra(EXTRA_CLOCK_SOURCE, echoSource)
                putExtra(EXTRA_WALL_CHANGED, echoWallChanged)
                putExtra(EXTRA_DEVICE_DISAGREES, echoDisagrees)
            }
            setResult(RESULT_OK, data)
            finish()
        }
    }

    private fun updateStatusAndButtons() {
        tvStatus.text = when (phase) {
            Phase.DETECTING -> "기준물을 찾고 있습니다. 잠시만 기다립니다."
            Phase.REF_AUTO -> if (calibration == null) {
                "기준물 모서리가 겹쳐 축척을 만들지 못했습니다. 모서리를 끌어 옮기거나 다시 지정합니다."
            } else {
                "기준물을 찾았습니다. 표시된 네 모서리를 확인한 뒤 측정하기를 누릅니다."
            }
            Phase.REF_MANUAL -> if (manualError) {
                "네 모서리가 겹쳐 사각형이 만들어지지 않았습니다. 왼쪽 위 → 오른쪽 위 → 오른쪽 아래 → 왼쪽 아래 순서로 다시 누릅니다. (0/4)"
            } else {
                "기준물의 네 모서리를 왼쪽 위 → 오른쪽 위 → 오른쪽 아래 → 왼쪽 아래 순서로 누릅니다. (${manualRef.size}/4)"
            }
            Phase.MEASURE -> {
                val count = measureView.measurementPoints().size
                when (count) {
                    0 -> "가로로 잴 두 점을 차례로 누릅니다."
                    1 -> "가로로 잴 두 번째 점을 누릅니다. 점은 끌어서 옮길 수 있습니다."
                    2 -> "가로가 계산되었습니다. 세로로 잴 두 점을 차례로 누릅니다."
                    3 -> "세로로 잴 두 번째 점을 누릅니다. 점은 끌어서 옮길 수 있습니다."
                    4 -> "세로가 계산되었습니다. 높이로 잴 두 점을 차례로 누릅니다."
                    5 -> "높이로 잴 두 번째 점을 누릅니다. 점은 끌어서 옮길 수 있습니다."
                    else -> "세 변의 측정이 끝났습니다. 점을 끌어 값을 조정할 수 있습니다."
                }
            }
        }

        val showStart = phase == Phase.REF_AUTO
        btnMeasureStart.visibility = if (showStart) View.VISIBLE else View.GONE
        val startEnabled = showStart && calibration != null
        btnMeasureStart.isEnabled = startEnabled
        btnMeasureStart.alpha = if (startEnabled) 1f else 0.45f

        val showSave = phase == Phase.MEASURE && hasAnyValue()
        btnSaveResult.visibility = if (showSave) View.VISIBLE else View.GONE
        val saveEnabled = showSave && !saving
        btnSaveResult.isEnabled = saveEnabled
        btnSaveResult.alpha = if (saveEnabled) 1f else 0.55f

        val canUndo = when (phase) {
            Phase.REF_MANUAL -> manualRef.isNotEmpty()
            Phase.MEASURE -> measureView.measurementPoints().isNotEmpty()
            else -> false
        }
        btnUndo.isEnabled = canUndo
        btnUndo.alpha = if (canUndo) 1f else 0.45f

        btnResetRef.text = when (phase) {
            Phase.DETECTING, Phase.REF_AUTO -> "네 모서리 지정"
            Phase.REF_MANUAL -> "자동 검출 다시"
            Phase.MEASURE -> "기준물 다시 지정"
        }
    }

    private fun showHelpDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(HelpCopy.TITLE)
            .setMessage(HelpCopy.BODY)
            .setPositiveButton("확인", null)
            .show()
    }
}
