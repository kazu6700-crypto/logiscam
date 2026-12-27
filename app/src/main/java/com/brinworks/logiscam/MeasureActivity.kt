package com.brinworks.logiscam

import android.content.Context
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
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.DetectionConfidence
import com.brinworks.logiscam.core.HandLengthInput
import com.brinworks.logiscam.core.LinearScaleMeasure
import com.brinworks.logiscam.core.MeasureFlow
import com.brinworks.logiscam.core.MeasureFlowError
import com.brinworks.logiscam.core.MeasureFlowState
import com.brinworks.logiscam.core.MeasureStep
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.Vec2
import com.brinworks.logiscam.core.formatDistance
import com.brinworks.logiscam.core.orderQuad
import com.brinworks.logiscam.core.splitMeasureValue
import com.brinworks.logiscam.detect.ReferenceDetector
import com.brinworks.logiscam.ui.HandLengthSheet
import com.brinworks.logiscam.ui.MeasureView
import com.brinworks.logiscam.ui.ReferenceGuideView
import com.brinworks.logiscam.util.HandReferenceStore
import com.brinworks.logiscam.util.LocaleHelper
import com.brinworks.logiscam.util.rotateCapture
import com.google.android.material.bottomsheet.BottomSheetDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 사진 측정 화면 v0.4.3 — 3단계 흐름(기준물 선택 → 2단계 → 물체 재기)에 `내 손(검지 / 한 뼘)` 빠른 측정을 더했습니다.
 *
 * - 카드/A4/운송장: 기존 4모서리 원근 보정(호모그래피) 흐름을 그대로 보존합니다.
 * - 내 손(검지/한 뼘): 길이(cm)를 1회 저장해 두고 ① 기준물 선택 → ② 사진 속 손가락 시작점 → 끝점 2탭 →
 *   (유효하면 바로) ③ 물체 시작점 → 끝점 2탭 → 즉시 `약 24.3 cm` + `추정치 · 비스듬히 찍으면 ±5~10% 오차 가능` 안내.
 *   계산은 전부 [LinearScaleMeasure] 순수 Kotlin이 담당합니다(단위 테스트로 검증).
 *
 * 상태 전이는 [MeasureFlow] 순수 Kotlin 상태머신이 담당합니다.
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
        /** v0.4.3: 내 손 기준이면 저장해 둔 길이(cm)입니다. */
        const val RESULT_HAND_CM = "result_hand_cm"
    }

    private lateinit var measureView: MeasureView
    private lateinit var btnRetakeTop: TextView
    private lateinit var btnMeasureHelp: View
    private lateinit var tvStep1: TextView
    private lateinit var tvStep2: TextView
    private lateinit var tvStep3: TextView
    private lateinit var tvStepHeadline: TextView
    private lateinit var tvCenterResult: TextView
    private lateinit var stepGuideCard: View
    private lateinit var tvGuideTitle: TextView
    private lateinit var tvGuideBody: TextView
    private lateinit var tvGuideChecklist: TextView
    private lateinit var tvGuideMissing: TextView
    private lateinit var guideIllustration: ReferenceGuideView
    private lateinit var btnRefLabel: TextView
    private lateinit var btnRefA4: TextView
    private lateinit var btnRefCard: TextView
    private lateinit var btnRefFinger: TextView
    private lateinit var btnRefSpan: TextView
    private lateinit var btnHandEdit: TextView
    private lateinit var tvHandInfo: TextView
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
    private lateinit var tvDisclaimer: TextView

    private var bitmap: Bitmap? = null
    private lateinit var flow: MeasureFlowState
    private lateinit var handStore: HandReferenceStore
    private var detectJob: Job? = null
    private var saving = false

    private val language: AppLanguage
        get() = AppLanguage.fromTag(resources.configuration.locales[0].language) ?: AppLanguage.KOREAN

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_measure)
        handStore = HandReferenceStore(getSharedPreferences("logiscam", MODE_PRIVATE))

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
        tvStep1 = findViewById(R.id.tvStep1)
        tvStep2 = findViewById(R.id.tvStep2)
        tvStep3 = findViewById(R.id.tvStep3)
        tvStepHeadline = findViewById(R.id.tvStepHeadline)
        tvCenterResult = findViewById(R.id.tvCenterResult)
        stepGuideCard = findViewById(R.id.stepGuideCard)
        tvGuideTitle = findViewById(R.id.tvGuideTitle)
        tvGuideBody = findViewById(R.id.tvGuideBody)
        tvGuideChecklist = findViewById(R.id.tvGuideChecklist)
        tvGuideMissing = findViewById(R.id.tvGuideMissing)
        guideIllustration = findViewById(R.id.guideIllustration)
        btnRefLabel = findViewById(R.id.btnRefLabel)
        btnRefA4 = findViewById(R.id.btnRefA4)
        btnRefCard = findViewById(R.id.btnRefCard)
        btnRefFinger = findViewById(R.id.btnRefFinger)
        btnRefSpan = findViewById(R.id.btnRefSpan)
        btnHandEdit = findViewById(R.id.btnHandEdit)
        tvHandInfo = findViewById(R.id.tvHandInfo)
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
        tvDisclaimer = findViewById(R.id.tvDisclaimer)

        // 메인 화면에서 고른 기준물과 긴 변 방향을 이어받아 3단계 상태머신을 시작합니다.
        // 내 손 기준이면 저장해 둔 길이(cm)도 함께 불러옵니다.
        val refType = intent.getStringExtra(EXTRA_REF_TYPE)?.let { name ->
            ReferenceType.entries.firstOrNull { it.name == name }
        } ?: ReferenceType.SHIPPING_LABEL
        val orientationUserSet = intent.hasExtra(EXTRA_LONG_HORIZONTAL)
        val longHorizontal = if (orientationUserSet) intent.getBooleanExtra(EXTRA_LONG_HORIZONTAL, true) else true
        flow = MeasureFlow.start(refType, longHorizontal, orientationUserSet, handLengthCm = handStore.lengthCm(refType))

        measureView.setPhoto(decoded)
        measureView.onTap = { point -> handleTap(point) }
        measureView.onGeometryChanged = { syncFromView() }

        btnRetakeTop.setOnClickListener { finish() }
        btnMeasureHelp.setOnClickListener { showHelpSheet() }
        btnRefLabel.setOnClickListener { selectReference(ReferenceType.SHIPPING_LABEL) }
        btnRefA4.setOnClickListener { selectReference(ReferenceType.A4) }
        btnRefCard.setOnClickListener { selectReference(ReferenceType.CARD) }
        btnRefFinger.setOnClickListener { selectReference(ReferenceType.MY_INDEX_FINGER) }
        btnRefSpan.setOnClickListener { selectReference(ReferenceType.MY_HAND_SPAN) }
        btnHandEdit.setOnClickListener {
            if (flow.refType.isHand) showHandLengthSheet(flow.refType)
        }
        btnOrientation.setOnClickListener {
            flow = MeasureFlow.toggleOrientation(flow)
            render()
        }
        btnMeasureStart.setOnClickListener { onPrimary() }
        btnSaveResult.setOnClickListener { saveResult() }
        btnUndo.setOnClickListener { onUndo() }
        btnResetRef.setOnClickListener { onSecondary() }

        render()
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

    // ------------------------------------------------------------------ 단계 조작

    private fun selectReference(type: ReferenceType) {
        detectJob?.cancel()
        if (type.isHand) {
            val saved = handStore.lengthCm(type)
            flow = MeasureFlow.setHandLength(MeasureFlow.selectReference(flow, type), saved)
            if (saved == null) showHandLengthSheet(type)
        } else {
            flow = MeasureFlow.selectReference(flow, type)
        }
        measureView.setReferencePoints(emptyList())
        measureView.setMeasurePoints(emptyList())
        render()
    }

    /** 내 손 길이(cm) 입력 시트를 엽니다. 저장하면 저장소에 영구 저장하고 흐름에 반영합니다. */
    private fun showHandLengthSheet(type: ReferenceType) {
        val hand = type.hand ?: return
        HandLengthSheet.show(this, type, flow.handLengthCm ?: handStore.lengthCm(type)) { cm ->
            handStore.save(hand, cm)
            val current = flow
            flow = if (current.refType != type) {
                MeasureFlow.setHandLength(MeasureFlow.selectReference(current, type), cm)
            } else {
                MeasureFlow.setHandLength(current, cm)
            }
            render()
        }
    }

    /** 주 버튼 1개: 1단계면 2단계로, 2단계(모서리 유효)면 3단계로. */
    private fun onPrimary() {
        when (flow.step) {
            MeasureStep.REFERENCE -> {
                if (flow.refType.isHand && !HandLengthInput.isValidCm(flow.handLengthCm)) {
                    showHandLengthSheet(flow.refType)
                    return
                }
                flow = MeasureFlow.confirmReference(flow)
                if (flow.step == MeasureStep.CORNERS) startCornerDetection()
                render()
            }
            MeasureStep.CORNERS -> {
                if (!flow.cornersValid) return
                flow = MeasureFlow.confirmCorners(flow)
                render()
            }
            MeasureStep.HAND_REF -> Unit
            MeasureStep.MEASURE -> saveResult()
        }
    }

    private fun onUndo() {
        when (flow.step) {
            MeasureStep.CORNERS -> {
                detectJob?.cancel()
                flow = MeasureFlow.undoCorner(flow)
                render()
            }
            MeasureStep.HAND_REF -> {
                flow = MeasureFlow.undoHandRefPoint(flow)
                render()
            }
            MeasureStep.MEASURE -> {
                flow = MeasureFlow.undoMeasure(flow)
                render()
            }
            MeasureStep.REFERENCE -> Unit
        }
    }

    /** 보조 버튼: 2단계 = 자동으로 찾기 ↔ 직접 찍기, 3단계 = 높이 건너뛰기. */
    private fun onSecondary() {
        when (flow.step) {
            MeasureStep.CORNERS -> {
                detectJob?.cancel()
                if (flow.cornersDetecting || flow.cornersAuto) {
                    flow = MeasureFlow.resetCorners(flow)
                    render()
                } else {
                    startCornerDetection()
                }
            }
            MeasureStep.MEASURE -> {
                if (flow.canSkipHeight) {
                    flow = MeasureFlow.skipHeight(flow)
                    render()
                }
            }
            MeasureStep.REFERENCE, MeasureStep.HAND_REF -> Unit
        }
    }

    private fun handleTap(point: Vec2) {
        when (flow.step) {
            MeasureStep.REFERENCE -> Unit
            MeasureStep.CORNERS -> {
                if (flow.cornersAuto || flow.cornersValid || flow.corners.size >= 4) return
                flow = MeasureFlow.addManualCorner(flow, point)
                if (flow.error == MeasureFlowError.CORNERS_INVALID) {
                    Toast.makeText(this, R.string.measure_error_corners, Toast.LENGTH_SHORT).show()
                }
                render()
            }
            MeasureStep.HAND_REF -> {
                flow = MeasureFlow.addHandRefPoint(flow, point)
                if (flow.error == MeasureFlowError.HAND_REF_TOO_SHORT) {
                    Toast.makeText(this, R.string.measure_error_hand_ref_short, Toast.LENGTH_SHORT).show()
                }
                render()
            }
            MeasureStep.MEASURE -> {
                flow = MeasureFlow.addMeasurePoint(flow, point)
                if (flow.error == MeasureFlowError.MEASURE_TOO_SHORT) {
                    Toast.makeText(this, R.string.measure_error_measure_short, Toast.LENGTH_SHORT).show()
                }
                render()
            }
        }
    }

    /** 사진 위의 점을 손가락으로 끌었을 때 MeasureView의 점 목록을 상태머신에 다시 반영합니다. */
    private fun syncFromView() {
        when (flow.step) {
            MeasureStep.CORNERS -> {
                val points = measureView.referencePoints()
                flow = if (points.size == 4) MeasureFlow.updateCorners(flow, points) else flow.copy(corners = points)
            }
            MeasureStep.HAND_REF -> flow = MeasureFlow.updateHandRefPoints(flow, measureView.referencePoints())
            MeasureStep.MEASURE -> {
                flow = if (flow.isHandMode) {
                    // 내 손 모드에서는 손가락 기준 두 점과 물체 점 모두 끌어 옮길 수 있습니다.
                    val withRef = MeasureFlow.updateHandRefPoints(flow, measureView.referencePoints())
                    MeasureFlow.updateMeasurePoints(withRef, measureView.measurementPoints())
                } else {
                    MeasureFlow.updateMeasurePoints(flow, measureView.measurementPoints())
                }
            }
            MeasureStep.REFERENCE -> Unit
        }
        render()
    }

    // ------------------------------------------------------------------ 모서리 자동 감지 (카드·A4·운송장 전용)

    private fun startCornerDetection() {
        detectJob?.cancel()
        if (flow.isHandMode) return
        val bmp = bitmap ?: return
        val type = flow.refType
        flow = MeasureFlow.setDetecting(flow)
        measureView.setReferencePoints(emptyList())
        measureView.setMeasurePoints(emptyList())
        render()

        detectJob = lifecycleScope.launch {
            val detection = withContext(Dispatchers.Default) {
                ReferenceDetector.detect(bmp, type)
            }
            if (isFinishing || isDestroyed) return@launch
            if (flow.step != MeasureStep.CORNERS || flow.refType != type) return@launch
            // 확실한 후보(DetectionConfidence 문턱 이상)일 때만 자동으로 잡습니다.
            val ordered: List<Vec2>? = if (DetectionConfidence.accept(detection?.score)) {
                detection?.corners?.let { orderQuad(it) }
            } else null
            flow = MeasureFlow.onAutoDetected(flow, ordered)
            render()
        }
    }

    // ------------------------------------------------------------------ 화면 그리기

    private fun render() {
        // 오버레이는 항상 상태머신의 점 목록과 같게 맞춥니다(내 손 모드면 손가락 두 점).
        measureView.setReferencePoints(flow.referencePoints)
        measureView.setMeasurePoints(flow.measurePoints)

        applyReferenceCopy()
        styleStepBar()
        styleChips()
        btnOrientation.text = getString(
            if (flow.longHorizontal) R.string.measure_orientation_h else R.string.measure_orientation_v
        )
        btnOrientation.visibility = if (flow.isHandMode) View.GONE else View.VISIBLE

        tvStepHeadline.text = when (flow.step) {
            MeasureStep.REFERENCE -> getString(R.string.measure_step1_headline)
            MeasureStep.CORNERS -> getString(R.string.measure_step2_headline, flow.cornersCount)
            MeasureStep.HAND_REF -> getString(R.string.measure_step2_headline_hand, flow.handRefPoints.size)
            MeasureStep.MEASURE -> getString(R.string.measure_step3_headline)
        }
        tvStatus.text = statusText()
        stepGuideCard.visibility = if (flow.step == MeasureStep.REFERENCE) View.VISIBLE else View.GONE
        tvDisclaimer.text = getString(
            if (flow.isHandMode) R.string.measure_disclaimer_hand else R.string.measure_disclaimer_short
        )

        // 손가락 돋보기: 수동 모서리(2단계)·손가락 2탭·물체 끝점 2탭에서 켭니다.
        measureView.magnifierEnabled =
            (flow.step == MeasureStep.CORNERS && !flow.cornersAuto && !flow.cornersValid && flow.corners.size < 4) ||
                (flow.step == MeasureStep.HAND_REF && flow.handRefPoints.size < 2) ||
                flow.step == MeasureStep.MEASURE

        updateMeasurementValues()
        updateCenterResult()
        updateButtons()
    }

    /** 1단계 안내 카드·내 손 정보 줄·수정 버튼을 기준물 종류(내 손 / 카드·A4·운송장)에 맞춥니다. */
    private fun applyReferenceCopy() {
        val hand = flow.refType.hand
        if (hand != null) {
            val cm = flow.handLengthCm
            val saved = HandLengthInput.isValidCm(cm)
            tvHandInfo.text = if (saved) {
                getString(R.string.hand_info_saved, hand.shortName(language), HandLengthInput.formatWithCm(cm!!))
            } else {
                getString(R.string.hand_info_missing, hand.shortName(language))
            }
            tvHandInfo.visibility = View.VISIBLE
            btnHandEdit.text = getString(if (saved) R.string.hand_length_edit else R.string.hand_length_enter)
            btnHandEdit.visibility = View.VISIBLE

            tvGuideTitle.setText(R.string.measure_guide_title_hand)
            tvGuideBody.setText(R.string.measure_guide_body_hand)
            tvGuideChecklist.setText(R.string.measure_guide_checklist_hand)
            tvGuideMissing.setText(R.string.measure_guide_missing_hand)
            guideIllustration.handMode = true
            guideIllustration.contentDescription = getString(R.string.measure_guide_illustration_desc_hand)
        } else {
            tvHandInfo.visibility = View.GONE
            btnHandEdit.visibility = View.GONE
            tvGuideTitle.setText(R.string.measure_guide_title)
            tvGuideBody.setText(R.string.measure_guide_body)
            tvGuideChecklist.setText(R.string.measure_guide_checklist)
            tvGuideMissing.setText(R.string.measure_guide_missing)
            guideIllustration.handMode = false
            guideIllustration.contentDescription = getString(R.string.measure_guide_illustration_desc)
        }
    }

    private fun styleStepBar() {
        tvStep2.text = if (flow.isHandMode) {
            getString(R.string.measure_step2_chip_hand, flow.handRefPoints.size)
        } else {
            getString(R.string.measure_step2_chip, flow.cornersCount)
        }
        styleStepChip(tvStep1, 1)
        styleStepChip(tvStep2, 2)
        styleStepChip(tvStep3, 3)
    }

    private fun styleStepChip(view: TextView, index: Int) {
        val current = flow.step.number
        when {
            index == current -> {
                view.setBackgroundResource(R.drawable.bg_step_active)
                view.setTextColor(ContextCompat.getColor(this, R.color.white))
                view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            }
            index < current -> {
                view.setBackgroundResource(R.drawable.bg_step_done)
                view.setTextColor(ContextCompat.getColor(this, R.color.accent_soft))
                view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
            else -> {
                view.setBackgroundResource(R.drawable.bg_step_pending)
                view.setTextColor(ContextCompat.getColor(this, R.color.text2))
                view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
        }
    }

    private fun styleChips() {
        styleChip(btnRefLabel, flow.refType == ReferenceType.SHIPPING_LABEL)
        styleChip(btnRefA4, flow.refType == ReferenceType.A4)
        styleChip(btnRefCard, flow.refType == ReferenceType.CARD)
        styleChip(btnRefFinger, flow.refType == ReferenceType.MY_INDEX_FINGER)
        styleChip(btnRefSpan, flow.refType == ReferenceType.MY_HAND_SPAN)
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

    private fun statusText(): String = when (flow.step) {
        MeasureStep.REFERENCE -> if (flow.isHandMode) {
            if (HandLengthInput.isValidCm(flow.handLengthCm)) getString(R.string.measure_status_reference_hand)
            else getString(R.string.measure_status_reference_hand_missing)
        } else {
            getString(R.string.measure_status_reference)
        }
        MeasureStep.CORNERS -> when {
            flow.cornersDetecting -> getString(R.string.measure_status_detecting)
            flow.error == MeasureFlowError.CORNERS_INVALID -> getString(R.string.measure_error_corners)
            flow.cornersAuto && flow.cornersValid -> getString(R.string.measure_status_auto_found_v2)
            flow.cornersValid -> getString(R.string.measure_status_corners_ready)
            flow.nextCorner != null -> {
                val slot = flow.nextCorner!!
                getString(R.string.measure_corner_prompt, slot.marker(), slot.label(language), flow.cornersCount)
            }
            else -> getString(R.string.measure_status_manual_v2)
        }
        MeasureStep.HAND_REF -> when {
            flow.error == MeasureFlowError.HAND_REF_TOO_SHORT -> getString(R.string.measure_error_hand_ref_short)
            flow.handRefPoints.isEmpty() -> getString(
                R.string.measure_hand_ref_start,
                flow.hand?.shortName(language) ?: ""
            )
            flow.handRefPoints.size == 1 -> getString(R.string.measure_hand_ref_end)
            else -> getString(R.string.measure_hand_ref_end)
        }
        MeasureStep.MEASURE -> when {
            flow.error == MeasureFlowError.MEASURE_TOO_SHORT -> getString(R.string.measure_error_measure_short)
            flow.error == MeasureFlowError.HAND_REF_TOO_SHORT -> getString(R.string.measure_error_hand_ref_short)
            flow.measurePoints.size >= 6 -> getString(R.string.measure_status_all_done)
            flow.heightSkipped && flow.measurePoints.size >= 4 -> getString(R.string.measure_status_height_skipped_v2)
            else -> {
                val side = flow.activeSide
                if (side == null) {
                    getString(R.string.measure_status_all_done)
                } else {
                    val prompt = getString(
                        if (flow.waitingForFirstPoint) R.string.measure_prompt_start else R.string.measure_prompt_end,
                        side.label(language)
                    )
                    val previous = flow.values.getOrNull(side.pairIndex - 1)
                    if (previous != null) valueText(previous) + " · " + prompt else prompt
                }
            }
        }
    }

    /** 화면에 보여 주는 거리 글자: 내 손 추정은 `약 24.3 cm`, 카드/A4는 기존 [formatDistance]. */
    private fun valueText(mm: Double): String =
        if (flow.isHandMode) LinearScaleMeasure.formatApproxFromMm(mm, language) else formatDistance(mm)

    private fun updateMeasurementValues() {
        // v0.4.1: 숫자(28sp, 자동 축소)와 단위(mm·cm, 12sp)를 따로 그려 단위가 줄바꿈으로 잘리지 않게 합니다.
        // v0.4.3: 내 손 추정은 숫자에 `약`을 붙이고 단위는 항상 cm입니다.
        val cells = listOf(
            tvWidth to tvWidthUnit,
            tvDepth to tvDepthUnit,
            tvHeight to tvHeightUnit
        )
        cells.forEachIndexed { index, (cell, unitView) ->
            val value = flow.values.getOrNull(index)
            val split = if (flow.isHandMode) LinearScaleMeasure.splitApproxCell(value) else splitMeasureValue(value)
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
        measureView.setMeasureLabels(flow.values.map { value ->
            if (value == null) null else if (flow.isHandMode) LinearScaleMeasure.formatApproxFromMm(value, language) else formatDistance(value)
        })
    }

    /** 두 점을 찍어 한 변이 끝나면 화면 중앙에 `가로 약 24.3 cm`(또는 `가로 24.5 cm`)처럼 크게 띄웁니다. */
    private fun updateCenterResult() {
        val side = flow.latestCompletedSide
        val value = side?.let { flow.values.getOrNull(it.pairIndex) }
        if (flow.step == MeasureStep.MEASURE && side != null && value != null) {
            tvCenterResult.text = getString(R.string.measure_center_result, side.label(language), valueText(value))
            tvCenterResult.visibility = View.VISIBLE
        } else {
            tvCenterResult.visibility = View.GONE
        }
    }

    private fun updateButtons() {
        val step = flow.step
        val handMissing = flow.refType.isHand && !HandLengthInput.isValidCm(flow.handLengthCm)

        // 주 버튼 1개: 1단계 `다음: 네 모서리 찍기`(내 손은 `다음: 내 손 2탭 찍기`), 2단계 `다음: 물체 가로 재기`
        val showStart = step == MeasureStep.REFERENCE || step == MeasureStep.CORNERS
        btnMeasureStart.visibility = if (showStart) View.VISIBLE else View.GONE
        if (showStart) {
            btnMeasureStart.text = getString(
                when {
                    step == MeasureStep.REFERENCE && flow.refType.isHand && handMissing -> R.string.measure_enter_hand_length
                    step == MeasureStep.REFERENCE && flow.refType.isHand -> R.string.measure_next_hand_ref
                    step == MeasureStep.REFERENCE -> R.string.measure_next_corners
                    else -> R.string.measure_next_measure
                }
            )
            val enabled = if (step == MeasureStep.REFERENCE) true else flow.cornersValid
            btnMeasureStart.isEnabled = enabled
            btnMeasureStart.alpha = if (enabled) 1f else 0.45f
        }

        // 3단계 주 버튼: `치수 확정 · 저장` (가로·세로가 계산되면 활성)
        val showSave = step == MeasureStep.MEASURE
        btnSaveResult.visibility = if (showSave) View.VISIBLE else View.GONE
        if (showSave) {
            val enabled = flow.canSave && !saving
            btnSaveResult.isEnabled = enabled
            btnSaveResult.alpha = if (enabled) 1f else 0.45f
        }

        // 보조 1: 되돌리기 (내 손 모드 3단계에서는 물체 점이 없을 때 손가락 2탭으로 돌아갑니다)
        val canUndo = when (step) {
            MeasureStep.CORNERS -> flow.corners.isNotEmpty() && !flow.cornersDetecting
            MeasureStep.HAND_REF -> flow.handRefPoints.isNotEmpty()
            MeasureStep.MEASURE -> flow.measurePoints.isNotEmpty() || flow.isHandMode
            MeasureStep.REFERENCE -> false
        }
        btnUndo.isEnabled = canUndo
        btnUndo.alpha = if (canUndo) 1f else 0.45f

        // 보조 2: 단계별 라벨
        when (step) {
            MeasureStep.REFERENCE, MeasureStep.HAND_REF -> {
                btnResetRef.visibility = View.GONE
            }
            MeasureStep.CORNERS -> {
                btnResetRef.visibility = View.VISIBLE
                btnResetRef.text = getString(
                    if (flow.cornersDetecting || flow.cornersAuto) R.string.measure_manual else R.string.measure_auto
                )
                btnResetRef.isEnabled = true
                btnResetRef.alpha = 1f
            }
            MeasureStep.MEASURE -> {
                btnResetRef.visibility = View.VISIBLE
                btnResetRef.text = getString(R.string.measure_skip_height)
                val enabled = flow.canSkipHeight && !saving
                btnResetRef.isEnabled = enabled
                btnResetRef.alpha = if (enabled) 1f else 0.45f
            }
        }
    }

    // ------------------------------------------------------------------ 저장

    /**
     * 지금 화면의 측정값(가로·세로·높이)과 기준물·고지 오차를 사진 기록으로 저장해
     * MainActivity로 돌려보냅니다. 최소 조건: 가로·세로 두 값(MeasureSavePolicy).
     * 내 손 기준이면 저장해 둔 길이(cm)도 함께 넘겨 PDF·CSV 라벨(`내 검지 기준 (추정)`)을 만듭니다.
     */
    private fun saveResult() {
        if (saving || flow.step != MeasureStep.MEASURE || !flow.canSave) return
        val resultBitmap = measureView.renderResultBitmap()
        if (resultBitmap == null) {
            Toast.makeText(this, R.string.measure_save_failed, Toast.LENGTH_SHORT).show()
            return
        }
        saving = true
        updateButtons()
        val values = flow.values
        val specName = flow.refType.name
        val longHorizontalValue = flow.longHorizontal
        val heightSkipped = flow.heightSkipped
        val handCm = flow.handLengthCm
        val echoCapturedAt = intent.getLongExtra(EXTRA_CAPTURED_AT, System.currentTimeMillis())
        val echoSource = intent.getStringExtra(EXTRA_CLOCK_SOURCE)
        val echoWallChanged = intent.getBooleanExtra(EXTRA_WALL_CHANGED, false)
        val echoDisagrees = intent.getBooleanExtra(EXTRA_DEVICE_DISAGREES, false)

        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val out = File.createTempFile("measure_result_", ".jpg", cacheDir)
                    val ok = out.outputStream().use { resultBitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    if (ok) out else { out.delete(); null }
                } catch (_: Throwable) {
                    null
                }
            }
            resultBitmap.recycle()
            if (file == null) {
                saving = false
                render()
                Toast.makeText(this@MeasureActivity, R.string.measure_save_failed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val data = Intent().apply {
                putExtra(RESULT_IMAGE_PATH, file.absolutePath)
                values[0]?.let { putExtra(RESULT_WIDTH_MM, it) }
                values[1]?.let { putExtra(RESULT_DEPTH_MM, it) }
                if (!heightSkipped) values[2]?.let { putExtra(RESULT_HEIGHT_MM, it) }
                putExtra(RESULT_REFERENCE, specName)
                putExtra(RESULT_LONG_HORIZONTAL, longHorizontalValue)
                if (flow.isHandMode && HandLengthInput.isValidCm(handCm)) {
                    handCm?.let { putExtra(RESULT_HAND_CM, it) }
                }
                putExtra(EXTRA_CAPTURED_AT, echoCapturedAt)
                if (echoSource != null) putExtra(EXTRA_CLOCK_SOURCE, echoSource)
                putExtra(EXTRA_WALL_CHANGED, echoWallChanged)
                putExtra(EXTRA_DEVICE_DISAGREES, echoDisagrees)
            }
            setResult(RESULT_OK, data)
            finish()
        }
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
