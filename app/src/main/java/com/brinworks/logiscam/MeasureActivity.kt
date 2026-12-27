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
import com.brinworks.logiscam.core.DetectionConfidence
import com.brinworks.logiscam.core.MeasureSavePolicy
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.Vec2
import com.brinworks.logiscam.core.calibratePlane
import com.brinworks.logiscam.core.formatDistance
import com.brinworks.logiscam.core.splitMeasureValue
import com.brinworks.logiscam.core.inferLongHorizontal
import com.brinworks.logiscam.core.orderQuad
import com.brinworks.logiscam.detect.ReferenceDetector
import com.brinworks.logiscam.ui.MeasureView
import com.brinworks.logiscam.util.rotateCapture
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 사진 측정 화면 v0.4.0 (ui_benchmark_v1.md §5.5) — 다크 테마로 통일.
 *
 * - 상단바: ‹ 다시 찍기 · 사이즈 측정 · ?(도움말)
 * - 사진 캔버스(라운드 16) + 하단 카드(기준물 칩 40dp · 상태 14sp · 값 3칸 28sp · 면책 1줄 · 주 버튼 52dp · 보조 2개 48dp)
 * - 자동 기준물 검출은 [DetectionConfidence] 문턱을 넘을 때만 "찾았습니다"로 표시하고, 아니면 바로 수동 네 모서리 지정으로 갑니다.
 * - 기준물 칩을 한 번 더 누르면 수동 `네 모서리 지정`, 수동 상태에서 다시 누르면 자동 검출로 돌아갑니다.
 * - 저장 최소 조건: 가로·세로 두 값(MeasureSavePolicy). 높이는 `높이 건너뛰기`로 건너뛸 수 있습니다.
 */
class MeasureActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_PHOTO_PATH = "photo_path"
        const val EXTRA_PHOTO_ROTATION = "photo_rotation"

        // MainActivity가 촬영 순간에 읽은 시각·시간 출처를 함께 넘겨받아, 저장할 때 그대로 돌려줍니다.
        const val EXTRA_CAPTURED_AT = "captured_at"
        const val EXTRA_CLOCK_SOURCE = "clock_source"
        const val EXTRA_WALL_CHANGED = "wall_changed"
        const val EXTRA_DEVICE_DISAGREES = "device_disagrees"

        // 메인 화면 기준물 시트에서 고른 기준물 종류와 `긴 변 가로 ↔ 세로` 설정입니다.
        const val EXTRA_REF_TYPE = "ref_type"
        const val EXTRA_LONG_HORIZONTAL = "long_horizontal"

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
    private lateinit var btnMeasureHelp: View
    private lateinit var btnRefLabel: TextView
    private lateinit var btnRefA4: TextView
    private lateinit var btnRefCard: TextView
    private lateinit var btnOrientation: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvWidth: TextView
    private lateinit var tvWidthUnit: TextView
    private lateinit var tvDepth: TextView
    private lateinit var tvDepthUnit: TextView
    private lateinit var tvHeight: TextView
    private lateinit var tvHeightUnit: TextView
    private lateinit var btnMeasureStart: TextView
    private lateinit var btnUndo: TextView
    private lateinit var btnResetRef: TextView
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

    /** 사용자가 `높이 건너뛰기`를 눌러 높이 측정(5·6번째 점)을 건너뛴 상태입니다. */
    private var skipHeight = false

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
            Toast.makeText(this, R.string.measure_no_photo, Toast.LENGTH_SHORT).show()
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
        btnOrientation = findViewById(R.id.btnOrientation)
        tvStatus = findViewById(R.id.tvStatus)
        tvWidth = findViewById(R.id.tvWidth)
        tvWidthUnit = findViewById(R.id.tvWidthUnit)
        tvDepth = findViewById(R.id.tvDepth)
        tvDepthUnit = findViewById(R.id.tvDepthUnit)
        tvHeight = findViewById(R.id.tvHeight)
        tvHeightUnit = findViewById(R.id.tvHeightUnit)
        btnMeasureStart = findViewById(R.id.btnMeasureStart)
        btnUndo = findViewById(R.id.btnUndo)
        btnResetRef = findViewById(R.id.btnResetRef)
        btnSaveResult = findViewById(R.id.btnSaveResult)

        measureView.setPhoto(decoded)
        measureView.onTap = { point -> handleTap(point) }
        measureView.onGeometryChanged = { refresh() }

        btnRetakeTop.setOnClickListener { finish() }
        btnMeasureHelp.setOnClickListener { showHelpSheet() }

        // 메인 화면에서 고른 기준물과 긴 변 방향을 이어받습니다.
        intent.getStringExtra(EXTRA_REF_TYPE)?.let { name ->
            ReferenceType.entries.firstOrNull { it.name == name }?.let { spec = it }
        }
        if (intent.hasExtra(EXTRA_LONG_HORIZONTAL)) {
            longHorizontal = intent.getBooleanExtra(EXTRA_LONG_HORIZONTAL, true)
            orientationUserSet = true
        }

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
        btnResetRef.setOnClickListener { onSecondaryAction() }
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

    // ------------------------------------------------------------------ 기준물 칩

    /**
     * 기준물 칩을 누르면 그 기준물로 4점을 초기화하고 자동 검출을 다시 합니다.
     * 이미 선택된 칩을 한 번 더 누르면 수동 `네 모서리 지정`으로 전환합니다(수동 상태에서는 자동 검출로 복귀).
     */
    private fun selectReference(type: ReferenceType) {
        if (spec == type) {
            when (phase) {
                Phase.REF_MANUAL -> runAutoDetect()
                Phase.MEASURE -> startManualReference()
                else -> startManualReference()
            }
            return
        }
        spec = type
        updateRefChips()
        runAutoDetect()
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
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD))
        } else {
            button.setBackgroundResource(R.drawable.bg_chip)
            button.setTextColor(ContextCompat.getColor(this, R.color.text2))
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        }
    }

    // ------------------------------------------------------------------ 자동 검출·수동 지정

    private fun runAutoDetect() {
        detectJob?.cancel()
        val bmp = bitmap ?: return
        // 사용자가 고른 긴 변 방향(또는 기준물 시트 설정)이 있으면 자동 검출이 이를 덮어쓰지 않습니다.
        val keepOrientation = orientationUserSet
        val keepLongHorizontal = longHorizontal
        phase = Phase.DETECTING
        manualError = false
        skipHeight = false
        manualRef.clear()
        measureView.setReferencePoints(emptyList())
        measureView.clearMeasurePoints()
        refresh()

        detectJob = lifecycleScope.launch {
            val detection = withContext(Dispatchers.Default) {
                ReferenceDetector.detect(bmp, spec)
            }
            if (isFinishing || isDestroyed) return@launch
            // 확실한 후보(DetectionConfidence 문턱 이상)일 때만 자동으로 잡습니다.
            // 그 아래 점수는 어두운 면 빛 번짐 같은 오검출이므로 버리고 수동 지정으로 넘어갑니다.
            val ordered = if (DetectionConfidence.accept(detection?.score)) {
                detection?.corners?.let { orderQuad(it) }
            } else null
            if (ordered != null) {
                phase = Phase.REF_AUTO
                longHorizontal = if (keepOrientation) keepLongHorizontal else inferLongHorizontal(ordered)
                orientationUserSet = keepOrientation
                measureView.setReferencePoints(ordered)
            } else {
                phase = Phase.REF_MANUAL
                orientationUserSet = keepOrientation
                longHorizontal = keepLongHorizontal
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
        skipHeight = false
        manualRef.clear()
        measureView.setReferencePoints(emptyList())
        measureView.clearMeasurePoints()
        refresh()
    }

    /** 보조 버튼 2번째 자리의 동작: 단계마다 라벨과 동작이 다릅니다. */
    private fun onSecondaryAction() {
        when (phase) {
            Phase.MEASURE -> {
                val width = lastValues.getOrNull(0)
                val depth = lastValues.getOrNull(1)
                if (!skipHeight && MeasureSavePolicy.canSkipHeight(width, depth)) {
                    skipHeight = true
                    refresh()
                }
            }
            Phase.REF_MANUAL -> runAutoDetect()
            Phase.DETECTING, Phase.REF_AUTO -> startManualReference()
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
                val count = measureView.measurementPoints().size
                // 높이를 건너뛰었으면 4점(가로·세로)에서 더 찍지 않습니다.
                if (skipHeight && count >= 4) return
                if (count < 6) {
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
                if (skipHeight && measureView.measurementPoints().size < 4) skipHeight = false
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
        btnOrientation.text = getString(
            if (longHorizontal) R.string.measure_orientation_h else R.string.measure_orientation_v
        )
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
        // v0.4.1: 숫자(28sp, 자동 축소)와 단위(mm·cm, 12sp)를 따로 그려 `39 mm`의 단위가 줄바꿈으로 잘리지 않게 합니다.
        val cells = listOf(
            tvWidth to tvWidthUnit,
            tvDepth to tvDepthUnit,
            tvHeight to tvHeightUnit
        )
        cells.forEachIndexed { index, (cell, unitView) ->
            val split = splitMeasureValue(values[index])
            if (split.hasValue) {
                cell.text = split.number
                cell.setTextColor(ContextCompat.getColor(this, R.color.text))
                unitView.text = split.unit
                unitView.setTextColor(ContextCompat.getColor(this, R.color.text2))
            } else {
                cell.setText(getString(R.string.measure_empty_value))
                cell.setTextColor(ContextCompat.getColor(this, R.color.text3))
                unitView.text = ""
            }
        }
        measureView.setMeasureLabels(labels)
        lastValues = values
    }

    // ------------------------------------------------------------------ 저장

    /**
     * 지금 화면의 측정값(가로·세로·높이)과 기준물·고지 오차를 사진 기록으로 저장해
     * MainActivity로 돌려보냅니다. 저장되면 촬영 결과 시트→PDF·ZIP·manifest.csv에 이어집니다.
     * 최소 조건: 가로·세로 두 값(MeasureSavePolicy). 높이는 `높이 건너뛰기`면 비어 있어도 저장합니다.
     */
    private fun saveResult() {
        if (saving || phase != Phase.MEASURE || !canSaveNow()) return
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
                if (!skipHeight) values[2]?.let { putExtra(RESULT_HEIGHT_MM, it) }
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

    private fun canSaveNow(): Boolean =
        MeasureSavePolicy.canSave(lastValues.getOrNull(0), lastValues.getOrNull(1))

    // ------------------------------------------------------------------ 상태 문구·버튼

    private fun statusText(): String = when (phase) {
        Phase.DETECTING -> getString(R.string.measure_status_detecting)
        Phase.REF_AUTO -> if (calibration == null) {
            getString(R.string.measure_status_auto_calib_failed)
        } else {
            getString(R.string.measure_status_auto_found)
        }
        Phase.REF_MANUAL -> if (manualError) {
            getString(R.string.measure_status_manual_error)
        } else {
            getString(R.string.measure_status_manual, manualRef.size)
        }
        Phase.MEASURE -> {
            val count = measureView.measurementPoints().size
            when {
                count == 6 -> getString(R.string.measure_guide_done)
                skipHeight && count >= 4 -> getString(R.string.measure_guide_skipped)
                else -> when (count) {
                    0 -> getString(R.string.measure_guide_start)
                    1 -> getString(R.string.measure_guide_1)
                    2 -> getString(R.string.measure_guide_2)
                    3 -> getString(R.string.measure_guide_3)
                    4 -> getString(R.string.measure_guide_4)
                    else -> getString(R.string.measure_guide_5)
                }
            }
        }
    }

    private fun updateStatusAndButtons() {
        tvStatus.text = statusText()

        // 주 버튼 1개: 자동 검출 확인 단계면 `측정 시작`, 측정이 끝났으면 `결과 저장 · PDF에 추가`
        val showStart = phase == Phase.REF_AUTO
        val startEnabled = showStart && calibration != null
        btnMeasureStart.visibility = if (showStart) View.VISIBLE else View.GONE
        btnMeasureStart.isEnabled = startEnabled
        btnMeasureStart.alpha = if (startEnabled) 1f else 0.45f

        val showSave = phase == Phase.MEASURE && canSaveNow()
        btnSaveResult.visibility = if (showSave) View.VISIBLE else View.GONE
        val saveEnabled = showSave && !saving
        btnSaveResult.isEnabled = saveEnabled
        btnSaveResult.alpha = if (saveEnabled) 1f else 0.55f

        // 보조 버튼 1: 되돌리기
        val canUndo = when (phase) {
            Phase.REF_MANUAL -> manualRef.isNotEmpty()
            Phase.MEASURE -> measureView.measurementPoints().isNotEmpty()
            else -> false
        }
        btnUndo.isEnabled = canUndo
        btnUndo.alpha = if (canUndo) 1f else 0.45f

        // 보조 버튼 2: 단계별 라벨 — 높이 건너뛰기 / 네 모서리 지정 / 자동으로 찾기
        val width = lastValues.getOrNull(0)
        val depth = lastValues.getOrNull(1)
        val second = when (phase) {
            Phase.MEASURE -> Pair(
                getString(R.string.measure_skip_height),
                !skipHeight && MeasureSavePolicy.canSkipHeight(width, depth) && !saving
            )
            Phase.REF_MANUAL -> Pair(getString(R.string.measure_auto), true)
            Phase.DETECTING, Phase.REF_AUTO -> Pair(getString(R.string.measure_manual), true)
        }
        btnResetRef.text = second.first
        btnResetRef.isEnabled = second.second
        btnResetRef.alpha = if (second.second) 1f else 0.45f
    }

    // ------------------------------------------------------------------ 도움말 시트

    private fun showHelpSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_help, null)
        dialog.setContentView(view)
        view.findViewById<TextView>(R.id.tvHelpSheetTitle).setText(R.string.help_photo_title)
        view.findViewById<TextView>(R.id.tvHelpSheetBody).setText(R.string.help_photo_body)
        view.findViewById<View>(R.id.btnHelpSheetOk).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btnHelpSheetClose).setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        dialog.show()
    }
}
