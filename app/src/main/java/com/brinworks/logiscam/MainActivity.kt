package com.brinworks.logiscam

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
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
import android.os.SystemClock
import android.util.Size
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.TextView
import android.widget.Toast
import android.widget.CompoundButton
import android.widget.VideoView
import androidx.activity.OnBackPressedCallback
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
import androidx.camera.core.resolutionselector.AspectRatioStrategy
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
import com.brinworks.logiscam.core.BackAction
import com.brinworks.logiscam.core.BackResetPolicy
import com.brinworks.logiscam.core.BeforeAfterPlan
import com.brinworks.logiscam.core.ClockReading
import com.brinworks.logiscam.core.ClockSource
import com.brinworks.logiscam.core.EnhanceAnalysis
import com.brinworks.logiscam.core.EnhanceMode
import com.brinworks.logiscam.core.ExifGpsSanitizer
import com.brinworks.logiscam.core.ExportPlan
import com.brinworks.logiscam.core.FieldCounter
import com.brinworks.logiscam.core.FieldNaming
import com.brinworks.logiscam.core.FieldSettings
import com.brinworks.logiscam.core.FieldSettingsStore
import com.brinworks.logiscam.core.DriveConfig
import com.brinworks.logiscam.core.DriveConnection
import com.brinworks.logiscam.core.DriveConnectionStore
import com.brinworks.logiscam.core.DriveFolder
import com.brinworks.logiscam.core.DriveFolderPolicy
import com.brinworks.logiscam.core.DriveSettings
import com.brinworks.logiscam.core.DriveSettingsStore
import com.brinworks.logiscam.core.DriveSubfolderCache
import com.brinworks.logiscam.core.DriveSyncQueue
import com.brinworks.logiscam.core.ShareBatch
import com.brinworks.logiscam.core.ShareSplit
import com.brinworks.logiscam.core.LevelGuide
import com.brinworks.logiscam.core.LevelIndicator
import com.brinworks.logiscam.core.LevelReading
import com.brinworks.logiscam.core.LocalProEntitlement
import com.brinworks.logiscam.core.PhotoFrame
import com.brinworks.logiscam.core.PhotoMeasurement
import com.brinworks.logiscam.core.PhotoQuality
import com.brinworks.logiscam.core.ProFeature
import com.brinworks.logiscam.core.ProFolderPolicy
import com.brinworks.logiscam.core.ProGate
import com.brinworks.logiscam.core.RecordingState
import com.brinworks.logiscam.core.RecordingTimeline
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.SessionExportPlan
import com.brinworks.logiscam.core.SessionShot
import com.brinworks.logiscam.core.ShotAdvice
import com.brinworks.logiscam.core.ShotQuality
import com.brinworks.logiscam.core.ShotIssueKind
import com.brinworks.logiscam.core.ShareConfirm
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.StampSize
import com.brinworks.logiscam.core.SwipeNavigator
import com.brinworks.logiscam.core.VideoExportPlan
import com.brinworks.logiscam.core.VideoPreviewTransform
import com.brinworks.logiscam.core.VideoQuality
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkConfig
import com.brinworks.logiscam.core.WatermarkConfigStore
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.core.ZoomControl
import com.brinworks.logiscam.ui.CameraOverlayView
import com.brinworks.logiscam.ui.EnhanceSheetUi
import com.brinworks.logiscam.ui.FieldSheetUi
import com.brinworks.logiscam.ui.DriveSheetState
import com.brinworks.logiscam.ui.DriveSheetUi
import com.brinworks.logiscam.ui.HandLengthSheet
import com.brinworks.logiscam.ui.LanguageSheetUi
import com.brinworks.logiscam.ui.PhotoQualitySheetUi
import com.brinworks.logiscam.ui.ProSheetUi
import com.brinworks.logiscam.ui.ShutterButton
import com.brinworks.logiscam.ui.VideoControlsUi
import com.brinworks.logiscam.ui.VideoShutterButton
import com.brinworks.logiscam.ui.WatermarkEditSheetUi
import com.brinworks.logiscam.ui.WatermarkPreviewView
import com.brinworks.logiscam.util.AndroidCaptureClock
import com.brinworks.logiscam.util.BeforeAfterComposer
import com.brinworks.logiscam.util.CapturedJpeg
import com.brinworks.logiscam.util.ExportStore
import com.brinworks.logiscam.util.FieldTts
import com.brinworks.logiscam.util.DriveApiException
import com.brinworks.logiscam.util.DriveSyncCoordinator
import com.brinworks.logiscam.util.DriveSyncOutcome
import com.brinworks.logiscam.util.DriveSyncSkip
import com.brinworks.logiscam.util.GoogleAuthManager
import com.brinworks.logiscam.util.GoogleDriveRestClient
import com.brinworks.logiscam.util.GoogleSignInFlow
import com.brinworks.logiscam.util.HandReferenceStore
import com.brinworks.logiscam.util.LocationAddressProvider
import com.brinworks.logiscam.util.LocaleHelper
import com.brinworks.logiscam.util.PdfReportWriter
import com.brinworks.logiscam.util.PhotoEncoder
import com.brinworks.logiscam.util.PhotoEnhancer
import com.brinworks.logiscam.util.PhotoStore
import com.brinworks.logiscam.util.SavedPhotoPair
import com.brinworks.logiscam.util.ShareHelper
import com.brinworks.logiscam.util.SavedVideo
import com.brinworks.logiscam.util.ShotQualityAnalyzer
import com.brinworks.logiscam.util.VideoModeController
import com.brinworks.logiscam.util.VideoRecorderEngine
import com.brinworks.logiscam.util.VideoStore
import com.brinworks.logiscam.util.VideoWatermarkTexture
import com.brinworks.logiscam.util.WatermarkRenderer
import com.brinworks.logiscam.util.ZipReportWriter
import com.brinworks.logiscam.util.imageProxyToJpeg
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.ZoneId
import java.util.Locale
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
 * - 수익화 자리: v0.6.5부터 상단 `PRO` 배지·PRO 안내 시트(sheet_pro)·내보내기 잠금 게이트를 씁니다.
 *   결제(Google Play Billing) SDK·광고 SDK·서버 호출은 아직 없습니다.
 * - adSlot 은 지금도 숨김입니다.
 */
class MainActivity : AppCompatActivity() {

    private enum class Mode { VIDEO, DATE, PHOTO }

    private data class ShotAssets(
        val originalBytes: ByteArray?,
        val stampedBytes: ByteArray,
        val originalUri: Uri?,
        val stampedUri: Uri?,
        /** v0.7.0: 촬영 직후 분석한 밝기·역광 요약(결과 시트 안내용) */
        val analysis: EnhanceAnalysis? = null,
        /** v0.7.0: 이 사진을 저장할 때 적용한 보정 모드(끄기 포함) */
        val enhanceMode: EnhanceMode = EnhanceMode.OFF
    )

    /** v0.7.0: 날짜 촬영 저장 결과 묶음(보정 요약·모드 포함) */
    private data class DateCaptureOutcome(
        val stampedBytes: ByteArray,
        val saved: SavedPhotoPair?,
        val originalBytes: ByteArray,
        val analysis: EnhanceAnalysis,
        val enhanceMode: EnhanceMode
    )

    /**
     * v0.6.4: 언어를 바꿀 때 Activity를 다시 만들면서 촬영 목록·미리보기 캐시·모드를 이어 가는 임시 보관함입니다.
     * [recreate]로 새 Activity가 만들어질 때 한 번만 꺼내 쓰고 비웁니다.
     */
    private data class LanguageRetainedState(
        val session: ShotSession,
        val assets: HashMap<Int, ShotAssets>,
        val thumbs: HashMap<Int, Bitmap>,
        val mode: Mode
    )

    companion object {
        /** 경고 pill 표시 시간과 재판정 간격 (§5.1) */
        private const val WARN_SHOW_MS = 4_000L
        private const val WARN_EVERY_MS = 8_000L

        /** v0.6.4: 언어 전환으로 recreate하는 동안만 옮겨 두는 상태입니다. */
        private var retainedForLanguage: LanguageRetainedState? = null
    }

    // 상단바
    private lateinit var mainRoot: FrameLayout
    private lateinit var topBar: View
    private lateinit var viewfinderFrame: FrameLayout
    private lateinit var btnTorch: View
    private lateinit var btnTorchIcon: ImageView
    private lateinit var btnFlip: View
    private lateinit var btnMore: View
    private lateinit var btnPhotoQuality: TextView
    private lateinit var btnLanguage: TextView
    // v0.6.5: 상단바 PRO 배지(sheet_pro 안내 시트 진입점)
    private lateinit var proBadgeSlot: View
    private lateinit var tvProBadge: TextView
    // 뷰파인더
    private lateinit var previewView: PreviewView
    private lateinit var videoPreviewView: TextureView
    private lateinit var cameraOverlay: CameraOverlayView
    private lateinit var watermarkPreview: WatermarkPreviewView
    private lateinit var tvWarnPill: TextView
    private lateinit var btnCountBadge: TextView
    private lateinit var permCard: LinearLayout
    private lateinit var btnGrantPerm: TextView
    // v0.8.0 현장 카메라: 현장 필(현장명·촬영 번호) · 터치 잠금 버튼/오버레이
    private lateinit var tvFieldPill: TextView
    private lateinit var btnQuickLock: View
    private lateinit var touchLockOverlay: FrameLayout
    private lateinit var tvTouchLockHint: TextView
    // 하단 독
    private lateinit var btnModeVideo: TextView
    private lateinit var btnModeDate: TextView
    private lateinit var btnModePhoto: TextView
    private lateinit var tvPhotoHint: TextView
    private lateinit var btnThumb: View
    private lateinit var ivThumb: ImageView
    private lateinit var ivThumbEmpty: ImageView
    private lateinit var tvThumbCount: TextView
    private lateinit var btnShutter: ShutterButton
    // v0.5.0 동영상 모드: 녹화/정지 버튼 · 일시정지/재개 · 경과 시간 배지 · 화질 칩
    private lateinit var btnVideoShutter: VideoShutterButton
    private lateinit var btnVideoPause: View
    private lateinit var ivVideoPauseIcon: ImageView
    private lateinit var tvVideoPauseLabel: TextView
    private lateinit var tvRecElapsed: TextView
    private lateinit var btnVideoQuality: TextView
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

    // v0.5.0 동영상 타임스탬프 녹화 상태
    private var videoController: VideoModeController? = null
    private var videoQuality: VideoQuality = VideoQuality.DEFAULT
    private var videoConnected = false
    private var videoStarting = false
    private var videoBusy = false
    /** 권한 대화상자 뒤에 이어서 시작할 녹화의 마이크 사용 여부(null이면 대기 없음) */
    private var pendingVideoStartWithAudio: Boolean? = null
    private var pendingVideoNotifyMuted = false
    private var pendingStartAfterPermission = false
    /** 녹화 시작 시점에 고정한 스탬프 값(메모·현장명·글자 크기·언어·시간 기준) */
    private var recordingStartedEpochMs = 0L
    private var recordingStartedMonoMs = 0L
    private var recTemplate: WatermarkTemplate = WatermarkTemplate.INBOUND_CHECK
    private var recSite: String? = null
    private var recMemo: String? = null
    private var recStampSize: StampSize = StampSize.DEFAULT
    /** v0.7.0: 녹화 시작 시점에 고정한 워터마크 항목 토글 */
    private var recConfig: WatermarkConfig = WatermarkConfig.DEFAULT
    private var recZone: ZoneId = ZoneId.systemDefault()
    private var recLanguage: AppLanguage = AppLanguage.KOREAN
    private var recClockSource: ClockSource? = null
    private var recWallChanged = false
    private var recDeviceDisagrees = false
    // v0.5.2: 녹화 시작 시점에 고정한 주소·좌표(스탬프 주소 줄)
    private var recAddress: String? = null
    private var recLatitude: Double? = null
    private var recLongitude: Double? = null
    private var lastStampKey: String? = null
    private val recHandler = Handler(Looper.getMainLooper())
    private val videoScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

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
    /** v0.7.0: 워터마크 항목별 표시 토글(로고·메모·날짜·시간·현장명·주소·좌표). 기본값은 v0.6.7 동작과 같습니다. */
    private var watermarkConfig: WatermarkConfig = WatermarkConfig.DEFAULT
    /** v0.7.0: 온디바이스 AI 스마트 보정 모드(기본 끄기 — v0.6.7 동작 유지) */
    private var enhanceMode: EnhanceMode = EnhanceMode.DEFAULT

    // 현장·메모 데이터 (v0.4.0: 입력칸 대신 시트에서 편집)
    private var template: WatermarkTemplate = WatermarkTemplate.INBOUND_CHECK
    private var siteName: String = ""
    private var memo: String = ""
    private var gridOn = false

    // v0.8.0 현장 카메라 설정(점검자·저장 분류·번호 규칙·볼륨키 촬영·TTS·공유 GPS 제거)
    private var fieldSettings: FieldSettings = FieldSettings.DEFAULT
    // v0.9.0: 구글 드라이브 연동 — 로그인 계정의 폴더 목록 캐시, 동기화 진행 여부, 열린 드라이브 시트 새로고침
    private var driveFolders: List<DriveFolder> = emptyList()
    private var driveSyncing = false
    private var driveSheetRefresh: (() -> Unit)? = null
    /** v0.8.0: 터치 잠금 상태(화면이 잠겼을 때 true). 앱을 다시 열면 풀립니다. */
    private var touchLocked = false
    /** v0.8.0: 촬영 번호 TTS(설정을 켰을 때만 만듭니다) */
    private var fieldTts: FieldTts? = null
    /** v0.8.0: 열려 있는 바텀시트 수(볼륨키 촬영이 시트 조작을 방해하지 않게 판단) */
    private var openSheetCount = 0
    /** v0.8.0: 100장 초과 분할 공유에서 다음에 보낼 묶음의 시작 위치(0부터) */
    private var splitShareCursor = 0

    // 기준물(사진 측정 모드 시트에서 고름)
    private var refType: ReferenceType = ReferenceType.SHIPPING_LABEL
    private var longHorizontal: Boolean = true

    /** v0.5.2: 스탬프 주소 공급자(위치 권한이 있을 때만 만듭니다) */
    private var locationProvider: LocationAddressProvider? = null

    // v0.5.3: 사진 화질(고화질·표준·절약) — 저장 사진의 해상도 상한과 JPEG 품질
    private var photoQuality: PhotoQuality = PhotoQuality.DEFAULT
    /** 화질 변경으로 카메라를 다시 붙일 때 직전 줌 배율을 이어 가기 위한 값 */
    private var pendingApplyZoom: Float? = null

    /** 이번 실행(세션)에서 찍은 사진 목록과 실제 바이트입니다. 앱을 끄면 사라집니다. (v0.6.4: 언어 전환 recreate 때 이어감) */
    private var session = ShotSession()
    private val assets = HashMap<Int, ShotAssets>()
    private val thumbCache = HashMap<Int, Bitmap>()

    private val language: AppLanguage
        get() = AppLanguage.fromTag(resources.configuration.locales[0].language) ?: AppLanguage.KOREAN

    private val prefs by lazy { getSharedPreferences("logiscam", MODE_PRIVATE) }

    /** v0.6.5: PRO 권한 상태(기본 FREE). 지금은 SharedPreferences + 검수용 미리보기 스위치만 있습니다. */
    private val proEntitlement by lazy { LocalProEntitlement(prefs) }

    /** v0.6.5: PRO 안내 시트에서 미리보기를 켜고 끄면, 열려 있는 촬영 결과 시트의 PRO 배지를 다시 칠합니다. */
    private var exportSheetRefresh: (() -> Unit)? = null

    /** v0.4.3: 내 손(검지 / 한 뼘) 길이(cm) 로컬 저장소입니다. */
    private val handStore by lazy { HandReferenceStore(prefs) }

    // v0.4.2 핀치 줌: 두 손가락으로 벌리면 배율을 바꿉니다. (v0.5.0: 동영상 모드에서는 Camera2 크롭 줌)
    private val scaleDetector by lazy {
        ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (!hasCameraPermission()) return false
                if (mode == Mode.VIDEO) {
                    val controller = videoController ?: return false
                    if (!videoConnected) return false
                    val range = controller.zoomRange ?: return false
                    val next = currentZoomRatio * detector.scaleFactor
                    applyZoomRatio(ZoomControl.clamp(next, range.first, range.second))
                    return true
                }
                if (!cameraReady) return false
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
            if (mode == Mode.DATE) {
                refreshLiveWatermark()
            } else if (mode == Mode.VIDEO && videoController?.timeline?.isActive != true) {
                refreshLiveWatermark()
            }
            if ((mode == Mode.DATE || mode == Mode.VIDEO) && !isFinishing) {
                val delay = 1000L - (System.currentTimeMillis() % 1000L)
                clockHandler.postDelayed(this, delay.coerceAtLeast(50L))
            }
        }
    }

    // v0.5.0 녹화 경과 시간 배지·스탬프 텍스처 갱신(250ms 마다 배지, 분이 바뀔 때만 텍스처를 다시 그립니다)
    private val recTick = object : Runnable {
        override fun run() {
            val controller = videoController ?: return
            val timeline = controller.timeline
            if (!timeline.isActive || mode != Mode.VIDEO) return
            val nowMono = SystemClock.elapsedRealtime()
            tvRecElapsed.text = RecordingTimeline.formatElapsed(timeline.elapsedAt(nowMono))
            val nowEpoch = recordingStartedEpochMs + (nowMono - recordingStartedMonoMs)
            val data = recordingWatermarkData(nowEpoch)
            val key = WatermarkComposer.stampKey(data, recLanguage)
            if (key != lastStampKey) {
                lastStampKey = key
                val frame = videoQuality.portraitSize()
                val bitmap = VideoWatermarkTexture.render(frame.width, frame.height, data, recLanguage)
                if (bitmap != null) controller.updateWatermark(bitmap)
                watermarkPreview.show(data, recLanguage)
            }
            recHandler.postDelayed(this, 250L)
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
            if (mode == Mode.VIDEO) ensureVideoStarted() else startCamera()
            maybeRequestLocationPermission()
        } else {
            cameraReady = false
            updatePermissionUi()
        }
    }

    // v0.5.2: 스탬프 주소를 위한 위치 권한(정밀·대략) 요청 결과. 허용하면 위치 갱신을 시작합니다.
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) ensureLocationStarted()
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

    // v0.5.0: 동영상 녹화 전 권한 요청(마이크·Android 9 이하 저장). 거부해도 무음 녹화는 계속합니다.
    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingStartAfterPermission
        pendingStartAfterPermission = false
        if (pending && mode == Mode.VIDEO) {
            if (granted) {
                startVideoRecordingInternal(withAudio = true)
            } else {
                if (!prefs.getBoolean("video_mic_notice_v1", false)) {
                    prefs.edit().putBoolean("video_mic_notice_v1", true).apply()
                    showSnack(getString(R.string.video_mic_denied))
                }
                startVideoRecordingInternal(withAudio = false)
            }
        }
    }

    private val videoStoragePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingStartAfterPermission
        pendingStartAfterPermission = false
        if (pending && mode == Mode.VIDEO) {
            if (granted) requestStartVideoRecording()
            else showSnack(getString(R.string.video_storage_needed))
        }
    }

    // v0.5.0: 동영상 카메라(Camera2) 세션·녹화 결과 콜백(모두 메인 스레드)
    private val videoListener = object : VideoModeController.Listener {
        override fun onVideoCameraReady(supportedZooms: List<Float>, hasFlash: Boolean) {
            if (mode != Mode.VIDEO) return
            videoConnected = true
            videoStarting = false
            supportedZoomRatios = supportedZooms
            currentZoomRatio = videoController?.zoomRatio ?: ZoomControl.DEFAULT_RATIO
            updateZoomUi()
            updateVideoControls()
            styleTorchButton()
            applyVideoPreviewTransform()
            val pending = pendingVideoStartWithAudio
            pendingVideoStartWithAudio = null
            if (pending != null) {
                val notifyMuted = pendingVideoNotifyMuted
                pendingVideoNotifyMuted = false
                startVideoRecordingInternal(withAudio = pending, notifyMuted = notifyMuted)
            }
        }

        override fun onVideoCameraError(message: String) {
            videoConnected = false
            videoStarting = false
            pendingVideoStartWithAudio = null
            pendingVideoNotifyMuted = false
            supportedZoomRatios = emptyList()
            updateZoomUi()
            updateVideoControls()
            if (mode == Mode.VIDEO && hasCameraPermission() && !isFinishing) {
                showSnack(getString(R.string.video_camera_failed))
            }
        }

        override fun onVideoRecordingFinished(result: VideoRecorderEngine.StopResult) {
            handleVideoRecordingFinished(result)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // v0.6.4: 언어를 바꿔 Activity가 다시 만들어지면 직전 촬영 목록·모드를 이어 받습니다.
        var restoreMode = Mode.DATE
        retainedForLanguage?.let { retained ->
            session = retained.session
            assets.putAll(retained.assets)
            thumbCache.putAll(retained.thumbs)
            restoreMode = retained.mode
        }
        retainedForLanguage = null
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        mainRoot = findViewById(R.id.mainRoot)
        topBar = findViewById(R.id.topBar)
        viewfinderFrame = findViewById(R.id.viewfinderFrame)
        previewView = findViewById(R.id.previewView)
        videoPreviewView = findViewById(R.id.videoPreviewView)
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
        btnPhotoQuality = findViewById(R.id.btnPhotoQuality)
        btnLanguage = findViewById(R.id.btnLanguage)
        proBadgeSlot = findViewById(R.id.proBadgeSlot)
        tvProBadge = findViewById(R.id.tvProBadge)
        btnModeVideo = findViewById(R.id.btnModeVideo)
        btnModeDate = findViewById(R.id.btnModeDate)
        btnModePhoto = findViewById(R.id.btnModePhoto)
        tvPhotoHint = findViewById(R.id.tvPhotoHint)
        btnThumb = findViewById(R.id.btnThumb)
        ivThumb = findViewById(R.id.ivThumb)
        ivThumbEmpty = findViewById(R.id.ivThumbEmpty)
        tvThumbCount = findViewById(R.id.tvThumbCount)
        btnShutter = findViewById(R.id.btnShutter)
        btnVideoShutter = findViewById(R.id.btnVideoShutter)
        btnVideoPause = findViewById(R.id.btnVideoPause)
        ivVideoPauseIcon = findViewById(R.id.ivVideoPauseIcon)
        tvVideoPauseLabel = findViewById(R.id.tvVideoPauseLabel)
        tvRecElapsed = findViewById(R.id.tvRecElapsed)
        btnVideoQuality = findViewById(R.id.btnVideoQuality)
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
        // v0.8.0 현장 카메라 뷰
        tvFieldPill = findViewById(R.id.tvFieldPill)
        btnQuickLock = findViewById(R.id.btnQuickLock)
        touchLockOverlay = findViewById(R.id.touchLockOverlay)
        tvTouchLockHint = findViewById(R.id.tvTouchLockHint)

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
        // v0.7.0: 워터마크 항목 토글·스마트 보정 모드 복원(저장값이 없으면 v0.6.7 기본값)
        watermarkConfig = WatermarkConfigStore.load(prefs)
        // v0.8.0: 현장 촬영 설정(점검자·분류·번호 규칙·볼륨키·TTS·GPS 제거) 복원
        fieldSettings = FieldSettingsStore.load(prefs)
        enhanceMode = EnhanceMode.fromName(prefs.getString(EnhanceMode.PREFS_KEY, null))
        gridOn = prefs.getBoolean("grid_on", false)
        refType = ReferenceType.entries.firstOrNull { it.name == prefs.getString("ref_type", null) }
            ?: ReferenceType.SHIPPING_LABEL
        longHorizontal = prefs.getBoolean("ref_long_horizontal", true)
        videoQuality = VideoQuality.fromName(prefs.getString(VideoQuality.PREFS_KEY, null))
        btnVideoQuality.text = videoQuality.label
        btnVideoQuality.contentDescription = getString(R.string.video_quality_desc, videoQuality.label)
        // v0.5.3: 사진 화질(고화질·표준·절약) 복원 — 저장된 값이 없으면 기본(표준)입니다.
        photoQuality = PhotoQuality.fromName(prefs.getString(PhotoQuality.PREFS_KEY, null))

        styleTorchButton()
        updateLanguageUi()
        updateProUi()
        updatePermissionUi()

        btnTorch.setOnClickListener { toggleTorch() }
        btnFlip.setOnClickListener { flipCamera() }
        btnMore.setOnClickListener { openMoreSheet() }
        btnPhotoQuality.setOnClickListener { openPhotoQualitySheet() }
        btnLanguage.setOnClickListener { onLanguageChipClicked() }
        // v0.6.5: 상단 PRO 배지를 누르면 PRO 안내 시트를 엽니다(무료·PRO 모두).
        proBadgeSlot.setOnClickListener { openProSheet() }
        btnGrantPerm.setOnClickListener { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) }
        btnModeVideo.setOnClickListener { setMode(Mode.VIDEO) }
        btnModeDate.setOnClickListener { setMode(Mode.DATE) }
        btnModePhoto.setOnClickListener { setMode(Mode.PHOTO) }
        btnQuickGrid.setOnClickListener {
            setGridEnabled(!gridOn)
            styleQuickGrid()
        }
        btnQuickStamp.setOnClickListener {
            if (mode == Mode.PHOTO) openReferenceSheet() else tryOpenStampSheet()
        }
        // v0.8.0 현장 필을 누르면 다음 촬영 번호를 숫자 키패드로 바로 고칩니다.
        tvFieldPill.setOnClickListener { openFieldNumberDialog() }
        // v0.8.0 터치 잠금: 버튼을 누르면 잠기고, 오버레이를 길게 누르면 풀립니다.
        btnQuickLock.setOnClickListener { lockTouch() }
        touchLockOverlay.setOnLongClickListener {
            unlockTouch()
            true
        }
        btnThumb.setOnClickListener { openExportSheet(null) }
        btnCountBadge.setOnClickListener { openExportSheet(null) }
        btnShutter.setOnClickListener { onShutterClicked() }
        btnVideoShutter.setOnClickListener { onVideoShutterClicked() }
        btnVideoPause.setOnClickListener { onVideoPauseClicked() }
        btnVideoQuality.setOnClickListener { onVideoQualityClicked() }
        btnStamp.setOnClickListener {
            if (mode == Mode.PHOTO) openReferenceSheet() else tryOpenStampSheet()
        }
        // v0.4.2 줌 버튼: 눌린 즉시 CameraControl.setZoomRatio로 적용합니다.
        btnZoom06.setOnClickListener { applyZoomRatio(0.6f) }
        btnZoom1.setOnClickListener { applyZoomRatio(1f) }
        btnZoom2.setOnClickListener { applyZoomRatio(2f) }
        btnZoom3.setOnClickListener { applyZoomRatio(3f) }
        bottomDock.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyViewfinderFrame() }
        // v0.5.3: 상단바·화면 크기가 정해지면 그 사이에 저장 사진과 같은 비율(3:4)의 뷰파인더 프레임을 맞춥니다.
        topBar.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyViewfinderFrame() }
        mainRoot.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyViewfinderFrame() }
        videoPreviewView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: android.graphics.SurfaceTexture, width: Int, height: Int) {
                if (mode == Mode.VIDEO && hasCameraPermission()) startVideoMode()
            }

            override fun onSurfaceTextureSizeChanged(surface: android.graphics.SurfaceTexture, width: Int, height: Int) {
                applyVideoPreviewTransform()
            }

            override fun onSurfaceTextureDestroyed(surface: android.graphics.SurfaceTexture): Boolean {
                videoController?.close()
                videoConnected = false
                videoStarting = false
                return true
            }

            override fun onSurfaceTextureUpdated(surface: android.graphics.SurfaceTexture) = Unit
        }
        videoPreviewView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (mode == Mode.VIDEO && videoConnected) applyVideoPreviewTransform()
        }

        updateSessionUi()
        registerBackToResetCallback()
        AndroidCaptureClock.read(this) // Establish a session wall/monotonic anchor.
        setMode(restoreMode)

        // 첫 실행(날짜 모드): 코치마크 시트 1회 → 확인 후 카메라 권한 요청.
        if (!prefs.getBoolean("coach_date_v1", false)) {
            prefs.edit().putBoolean("coach_date_v1", true).apply()
            showCoachSheet { ensureCameraPermission() }
        } else {
            ensureCameraPermission()
        }
        // v0.9.0: 로그인·자동 백업이 준비돼 있고 대기열이 남아 있으면 조용히 한 번 동기화합니다.
        maybeAutoSyncDrive()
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
        if (mode == Mode.DATE || mode == Mode.VIDEO) {
            clockHandler.removeCallbacks(clockTicker)
            clockHandler.post(clockTicker)
        }
        if (mode == Mode.VIDEO) ensureVideoStarted()
        if (hasLocationPermission()) ensureLocationStarted()
        updateFieldPill()
        warnHandler.removeCallbacks(warnEvaluator)
        warnHandler.postDelayed(warnEvaluator, 400L)
        // v0.9.0: 브라우저 구글 로그인에서 돌아오면 열린 드라이브 시트를 새 상태로 다시 그리고, 대기열이 있으면 동기화합니다.
        driveSheetRefresh?.invoke()
        maybeAutoSyncDrive()
    }

    override fun onPause() {
        // v0.5.0: 동영상 녹화 중 앱을 벗어나면 백그라운드 녹화 없이 안전하게 마무리하고 저장합니다.
        val controller = videoController
        if (mode == Mode.VIDEO && controller != null && controller.timeline.isActive) {
            stopVideoRecordingAndPublish()
        }
        clockHandler.removeCallbacks(clockTicker)
        warnHandler.removeCallbacks(warnEvaluator)
        warnHandler.removeCallbacks(warnHide)
        warnVisible = false
        tvWarnPill.visibility = View.GONE
        unregisterLevelSensor()
        locationProvider?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        recHandler.removeCallbacksAndMessages(null)
        clockHandler.removeCallbacksAndMessages(null)
        warnHandler.removeCallbacksAndMessages(null)
        videoController?.close()
        videoController = null
        locationProvider?.shutdown()
        locationProvider = null
        videoScope.cancel()
        analysisExecutor.shutdown()
        // v0.8.0: 촬영 번호 TTS 엔진 정리
        fieldTts?.shutdown()
        fieldTts = null
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // v0.4.2 핀치 줌: 카메라가 준비됐을 때만 두 손가락 제스처를 배율에 반영합니다.
        if ((cameraReady || (mode == Mode.VIDEO && videoConnected)) && hasCameraPermission()) {
            try { scaleDetector.onTouchEvent(ev) } catch (_: Throwable) { }
        }
        return super.dispatchTouchEvent(ev)
    }

    /**
     * v0.8.0 볼륨키 촬영: 날짜 모드에서 시트가 닫혀 있고 잠금 상태가 아닐 때만 볼륨 위/아래 키로 사진을 찍습니다.
     * 그 밖의 경우(동영상 모드·시트 열림·터치 잠금·설정 꺼짐)는 키를 소비하지 않고 기본 동작(볼륨 조절 등)에 맡깁니다.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isVolumeShutterKey(event.keyCode) && volumeShutterActive()) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
                !isCapturing && hasCameraPermission()
            ) {
                onShutterClicked()
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isVolumeShutterKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN

    /** 볼륨키 촬영을 지금 받을 수 있는 상태인지입니다(날짜 모드·설정 켬·시트 없음·터치 잠금 아님). */
    private fun volumeShutterActive(): Boolean =
        fieldSettings.volKeyShutter && mode == Mode.DATE && !touchLocked && openSheetCount == 0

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
        if (newMode == Mode.VIDEO && mode == Mode.VIDEO) return
        if (videoController?.timeline?.isActive == true) {
            showSnack(getString(R.string.video_stop_before_mode))
            return
        }
        val previous = mode
        mode = newMode
        shotState.reset()
        shotAdvice = null
        warnHandler.removeCallbacks(warnHide)
        tvWarnPill.visibility = View.GONE
        warnVisible = false

        if (newMode == Mode.VIDEO) {
            // CameraX를 잠시 놓고 Camera2 동영상 파이프라인으로 전환합니다.
            pendingVideoStartWithAudio = null
            pendingStartAfterPermission = false
            stopCameraXForVideo()
            applyModeStyle()
            refreshLiveWatermark()
            clockHandler.removeCallbacks(clockTicker)
            clockHandler.post(clockTicker)
            if (hasCameraPermission()) startVideoMode()
            return
        }

        if (previous == Mode.VIDEO) stopVideoMode()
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
        val isVideo = mode == Mode.VIDEO
        val isPhoto = mode == Mode.PHOTO
        styleSegmentButton(btnModeVideo, isVideo)
        styleSegmentButton(btnModeDate, isDate)
        styleSegmentButton(btnModePhoto, isPhoto)

        previewView.visibility = if (isVideo) View.GONE else View.VISIBLE
        videoPreviewView.visibility = if (isVideo) View.VISIBLE else View.GONE

        cameraOverlay.photoMode = isPhoto
        cameraOverlay.showGrid = (isDate || isVideo) && gridOn
        if (!isDate && !isVideo) cameraOverlay.levelVisible = false

        btnQuickGrid.visibility = if (isDate || isVideo) View.VISIBLE else View.GONE
        tvPhotoHint.visibility = if (isPhoto) View.VISIBLE else View.GONE
        tvPhotoHint.text = photoHintText()
        updatePhotoGuidePill()

        ivStampIcon.setImageResource(if (isPhoto) R.drawable.ic_straighten else R.drawable.ic_style)
        btnStamp.contentDescription = getString(if (isPhoto) R.string.ref_desc else R.string.stamp_desc)
        btnShutter.visibility = if (isVideo) View.GONE else View.VISIBLE
        btnShutter.contentDescription = getString(if (isDate) R.string.shutter_desc_date else R.string.shutter_desc_photo)

        styleQuickGrid()
        if (isDate || isVideo) {
            refreshLiveWatermark()
        } else {
            watermarkPreview.show(null, language)
        }
        updatePermissionUi()
        updateVideoControls()
        updateLevelOverlay()
        // v0.5.3: 모드마다 뷰파인더 프레임(사진은 3:4, 동영상은 전체 화면)과 화질 칩을 다시 맞춥니다.
        applyViewfinderFrame()
        updatePhotoQualityUi()
        // v0.8.0: 날짜 모드에서만 현장 필(현장명·촬영 번호)을 보여 줍니다.
        updateFieldPill()
    }

    // ------------------------------------------------------------------ 동영상 모드 (v0.5.0)

    /** 동영상 모드로 들어가기 전, CameraX 미리보기·촬영·분석을 모두 놓아 카메라를 비웁니다. */
    private fun stopCameraXForVideo() {
        cameraReady = false
        imageCapture = null
        camera = null
        torchOn = false
        supportedZoomRatios = emptyList()
        currentZoomRatio = ZoomControl.DEFAULT_RATIO
        cameraOverlay.levelVisible = false
        try {
            val future = ProcessCameraProvider.getInstance(this)
            if (future.isDone) {
                future.get().unbindAll()
            } else {
                future.addListener(
                    { runCatching { future.get().unbindAll() } },
                    ContextCompat.getMainExecutor(this)
                )
            }
        } catch (_: Throwable) {
        }
        updateZoomUi()
        styleTorchButton()
    }

    /** 동영상 모드에서 나오기: Camera2 세션·엔진을 닫고 CameraX를 다시 붙입니다. */
    private fun stopVideoMode() {
        recHandler.removeCallbacks(recTick)
        pendingVideoStartWithAudio = null
        pendingVideoNotifyMuted = false
        pendingStartAfterPermission = false
        videoController?.close()
        videoConnected = false
        videoStarting = false
        videoBusy = false
        lastStampKey = null
        supportedZoomRatios = emptyList()
        currentZoomRatio = ZoomControl.DEFAULT_RATIO
        torchOn = false
        updateZoomUi()
        styleTorchButton()
        updateVideoControls()
        if (hasCameraPermission()) {
            try { startCamera() } catch (_: Throwable) { }
        }
    }

    /** 동영상 모드에 들어가거나 돌아올 때 Camera2 세션을 엽니다. */
    private fun startVideoMode() {
        if (mode != Mode.VIDEO) return
        if (!hasCameraPermission()) {
            updatePermissionUi()
            return
        }
        val controller = videoController
            ?: VideoModeController(this, videoListener).also { videoController = it }
        if (!videoPreviewView.isAvailable) {
            // TextureView가 아직 SurfaceTexture를 만들기 전: onSurfaceTextureAvailable에서 다시 부릅니다.
            videoStarting = true
            updateVideoControls()
            return
        }
        videoStarting = true
        videoConnected = false
        updateVideoControls()
        controller.open(videoPreviewView, lensFacing, videoQuality)
    }

    /** 아직 안 열렸고 여는 중도 아닐 때만 엽니다(중복 열기 방지). */
    private fun ensureVideoStarted() {
        if (mode != Mode.VIDEO || !hasCameraPermission()) return
        if (videoConnected || videoStarting) return
        startVideoMode()
    }

    private fun applyVideoPreviewTransform() {
        val controller = videoController ?: return
        val size = controller.currentCameraSize() ?: return
        val vw = videoPreviewView.width
        val vh = videoPreviewView.height
        if (vw <= 0 || vh <= 0) return
        val portrait = VideoPreviewTransform.portraitBuffer(size.width, size.height)
        val scale = VideoPreviewTransform.centerCropScale(vw, vh, portrait.width, portrait.height)
        val matrix = Matrix()
        matrix.setScale(scale, scale, vw / 2f, vh / 2f)
        videoPreviewView.setTransform(matrix)
    }

    private fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** 뷰파인더 위 동영상 버튼(녹화/정지·일시정지·경과 시간·화질 칩)의 상태를 한 곳에서 맞춥니다. */
    private fun updateVideoControls() {
        if (!::tvRecElapsed.isInitialized) return
        val state = VideoControlsUi.State(
            isVideo = mode == Mode.VIDEO,
            hasCameraPermission = hasCameraPermission(),
            videoConnected = videoConnected,
            videoStarting = videoStarting,
            videoBusy = videoBusy,
            recordingState = videoController?.timeline?.state ?: RecordingState.IDLE,
            qualityLabel = videoQuality.label,
            elapsedMs = videoController?.timeline?.elapsedAt(SystemClock.elapsedRealtime()) ?: 0L,
            isFinishing = isFinishing
        )
        VideoControlsUi.bind(
            state = state,
            btnVideoShutter = btnVideoShutter,
            btnVideoPause = btnVideoPause,
            ivVideoPauseIcon = ivVideoPauseIcon,
            tvVideoPauseLabel = tvVideoPauseLabel,
            tvRecElapsed = tvRecElapsed,
            btnVideoQuality = btnVideoQuality,
            btnStamp = btnStamp,
            btnQuickStamp = btnQuickStamp
        )
    }

    private fun tryOpenStampSheet() {
        if (mode == Mode.VIDEO && videoController?.timeline?.isActive == true) {
            showSnack(getString(R.string.video_stamp_locked))
            return
        }
        openStampSheet()
    }

    private fun onVideoShutterClicked() {
        if (mode != Mode.VIDEO) return
        if (!hasCameraPermission()) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        val controller = videoController ?: return
        if (videoBusy) return
        when (controller.timeline.state) {
            RecordingState.IDLE -> requestStartVideoRecording()
            RecordingState.RECORDING, RecordingState.PAUSED -> stopVideoRecordingAndPublish()
            RecordingState.FINISHING -> Unit
        }
    }

    private fun requestStartVideoRecording() {
        if (mode != Mode.VIDEO) return
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingStartAfterPermission = true
            videoStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }
        if (hasAudioPermission()) {
            startVideoRecordingInternal(withAudio = true)
            return
        }
        if (!prefs.getBoolean("rec_audio_asked_v1", false)) {
            prefs.edit().putBoolean("rec_audio_asked_v1", true).apply()
            pendingStartAfterPermission = true
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        // 한 번 거절한 뒤에는 묻지 않고 무음으로 녹화합니다.
        startVideoRecordingInternal(withAudio = false, notifyMuted = true)
    }

    private fun recordingWatermarkData(epochMs: Long): WatermarkData = WatermarkData(
        template = recTemplate,
        capturedAtMillis = epochMs,
        zone = recZone,
        siteName = recSite,
        memo = recMemo,
        hasLogo = false,
        timeSource = recClockSource,
        wallClockChanged = recWallChanged,
        deviceClockDisagrees = recDeviceDisagrees,
        stampSize = recStampSize,
        address = recAddress,
        latitude = recLatitude,
        longitude = recLongitude,
        // v0.7.0: 녹화 시작 시점에 고정한 항목 토글
        config = recConfig
    )

    private fun startVideoRecordingInternal(withAudio: Boolean, notifyMuted: Boolean = false) {
        val controller = videoController ?: return
        if (mode != Mode.VIDEO || videoBusy) return
        if (controller.timeline.state != RecordingState.IDLE) return
        if (!videoConnected) {
            pendingVideoStartWithAudio = withAudio
            pendingVideoNotifyMuted = notifyMuted
            ensureVideoStarted()
            return
        }

        // 녹화 시작 시점 값 고정: 메모·현장명·글자 크기·언어·시간 기준
        val clock = try {
            AndroidCaptureClock.read(this)
        } catch (_: RuntimeException) {
            null
        }
        val startEpoch = clock?.epochMs ?: System.currentTimeMillis()
        recordingStartedEpochMs = startEpoch
        recordingStartedMonoMs = SystemClock.elapsedRealtime()
        recTemplate = template
        recSite = siteName.trim().takeIf { it.isNotEmpty() }
        recMemo = memo.trim().takeIf { it.isNotEmpty() }
        recStampSize = stampSize
        recConfig = watermarkConfig
        recZone = ZoneId.systemDefault()
        recLanguage = language
        recClockSource = clock?.source
        recWallChanged = clock?.wallClockChanged ?: false
        recDeviceDisagrees = clock?.deviceClockDisagrees ?: false
        // v0.5.2: 녹화 시작 시점의 위치·주소를 고정합니다(없으면 주소 줄만 비움).
        val loc = locationSnapshot()
        recAddress = loc?.address
        recLatitude = loc?.latitude
        recLongitude = loc?.longitude
        locationProvider?.refreshNow()

        val frame = videoQuality.portraitSize()
        val data = recordingWatermarkData(startEpoch)
        val bitmap = VideoWatermarkTexture.render(frame.width, frame.height, data, recLanguage)
        if (bitmap == null) {
            showSnack(getString(R.string.video_record_failed))
            return
        }
        val tempFile = File(cacheDir, "capture_video_${startEpoch}.mp4")
        lastStampKey = WatermarkComposer.stampKey(data, recLanguage)
        videoBusy = true
        val started = controller.startRecording(withAudio, bitmap, tempFile)
        videoBusy = false
        if (!started) {
            updateVideoControls()
            showSnack(getString(R.string.video_record_failed))
            return
        }
        if (!withAudio && (notifyMuted || !hasAudioPermission()) &&
            !prefs.getBoolean("video_mic_notice_v1", false)
        ) {
            prefs.edit().putBoolean("video_mic_notice_v1", true).apply()
            showSnack(getString(R.string.video_mic_denied))
        }
        watermarkPreview.show(data, recLanguage)
        updateVideoControls()
        recHandler.removeCallbacks(recTick)
        recHandler.post(recTick)
    }

    private fun onVideoPauseClicked() {
        val controller = videoController ?: return
        if (videoBusy) return
        when (controller.timeline.state) {
            RecordingState.RECORDING -> if (controller.pause()) updateVideoControls()
            RecordingState.PAUSED -> if (controller.resume()) updateVideoControls()
            else -> Unit
        }
    }

    private fun onVideoQualityClicked() {
        if (mode != Mode.VIDEO) return
        if (videoController?.timeline?.isActive == true) {
            showSnack(getString(R.string.video_quality_needs_stop))
            return
        }
        if (videoBusy) return
        videoQuality = VideoQuality.next(videoQuality)
        prefs.edit().putString(VideoQuality.PREFS_KEY, videoQuality.name).apply()
        updateVideoControls()
        showSnack(getString(R.string.video_quality_changed, videoQuality.label))
        if (videoConnected || videoStarting) {
            videoConnected = false
            videoStarting = true
            supportedZoomRatios = emptyList()
            currentZoomRatio = ZoomControl.DEFAULT_RATIO
            updateZoomUi()
            updateVideoControls()
            val controller = videoController ?: return
            if (videoPreviewView.isAvailable) {
                controller.changeQuality(videoQuality)
            }
        }
    }

    private fun stopVideoRecordingAndPublish() {
        val controller = videoController ?: return
        if (!controller.timeline.isActive || videoBusy) return
        videoBusy = true
        recHandler.removeCallbacks(recTick)
        controller.stopRecording { result -> handleVideoRecordingFinished(result) }
        updateVideoControls()
    }

    private fun handleVideoRecordingFinished(result: VideoRecorderEngine.StopResult) {
        videoBusy = false
        val startEpoch = recordingStartedEpochMs
        lastStampKey = null
        updateVideoControls()
        val tempFile = result.file
        if (tempFile == null) {
            if (!isFinishing) {
                val msg = if (result.durationMs in 1L until 500L) {
                    getString(R.string.video_too_short)
                } else {
                    getString(R.string.video_save_failed)
                }
                showSnack(msg)
            }
            return
        }
        val durationMs = result.durationMs
        videoScope.launch {
            val saved = withContext(Dispatchers.IO) {
                VideoStore.publish(this@MainActivity, tempFile, startEpoch, durationMs)
            }
            if (isFinishing || isDestroyed) return@launch
            if (saved == null) {
                showSnack(getString(R.string.video_save_failed))
                return@launch
            }
            showSnack(getString(R.string.video_saved, saved.displayName))
            // v0.9.0: 동영상도 저장 직후 업로드 대기열에 기록합니다(Android 10+ MediaStore 주소가 있을 때).
            saved.uri?.let { uri ->
                DriveSyncCoordinator.enqueueVideo(prefs, uri.toString(), saved.displayName, saved.sizeBytes, startEpoch)
                maybeAutoSyncDrive()
            }
            if (mode == Mode.VIDEO) showVideoResultSheet(saved)
        }
    }

    /** 녹화 완료 시트: 미리보기(VideoView) · 파일 이름/길이/크기 · 공유/닫기 */
    private fun showVideoResultSheet(saved: SavedVideo) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_video_result, null)
        dialog.setContentView(view)
        val uri = saved.uri ?: saved.filePath?.let { VideoStore.shareUri(this, File(it)) }
        val videoView = view.findViewById<VideoView>(R.id.vvVideoResult)
        view.findViewById<TextView>(R.id.tvVideoResultName).text = saved.displayName
        val sizeMb = String.format(Locale.ROOT, "%.1f MB", saved.sizeBytes / (1024f * 1024f))
        view.findViewById<TextView>(R.id.tvVideoResultMeta).text =
            getString(R.string.video_result_meta, RecordingTimeline.formatElapsed(saved.durationMs), sizeMb)
        if (uri != null) {
            try {
                videoView.setVideoURI(uri)
                val controller = MediaController(this)
                controller.setAnchorView(videoView)
                videoView.setMediaController(controller)
            } catch (_: Throwable) {
            }
        }
        view.findViewById<View>(R.id.btnVideoResultClose).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btnVideoClose).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btnVideoShare).setOnClickListener {
            val shareUri = uri
            if (shareUri == null) {
                showSnack(getString(R.string.export_no_app))
                return@setOnClickListener
            }
            val caption = VideoExportPlan.shareCaption(
                RecordingTimeline.formatElapsed(saved.durationMs), language
            )
            if (!ShareHelper.share(this, shareUri, VideoExportPlan.MIME_TYPE, caption, preferKakao = false)) {
                showSnack(getString(R.string.export_no_app))
            }
        }
        showSheet(dialog, expand = true) { runCatching { videoView.stopPlayback() } }
    }

    /** 사진 측정 모드 슬롯의 1줄 안내: 선택한 기준물 이름과 규격(예: 기준물 운송장 100 × 150 mm · 0.5–1.0 m에서 촬영).
     *  v0.4.3: 내 손 기준이면 저장해 둔 길이(cm)를 보여 줍니다. */
    private fun photoHintText(): String {
        val size = refType.sizeTextFor(handStore.lengthCm(refType), language)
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

    // ------------------------------------------------------------------ 현장·메모·템플릿 (시트)

    private fun persistWatermarkSettings() {
        prefs.edit()
            .putString("wm_template", template.id)
            .putString("wm_site", siteName)
            .putString("wm_memo", memo)
            .putInt(StampSize.PREFS_KEY, stampSize.step)
            .apply()
        // v0.7.0: 항목별 표시 토글도 함께 저장합니다.
        WatermarkConfigStore.save(prefs, watermarkConfig)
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

        fun freshPreviewData(): WatermarkData {
            val clock = try {
                AndroidCaptureClock.read(this)
            } catch (_: RuntimeException) {
                null
            }
            val loc = locationSnapshot()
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
                stampSize = stampSize,
                address = loc?.address,
                latitude = loc?.latitude,
                longitude = loc?.longitude,
                // v0.7.0: 항목별 표시 토글을 미리보기에도 그대로 반영합니다(저장 사진과 WYSIWYG).
                config = watermarkConfig
            )
        }

        fun refreshSheetPreview() {
            preview.show(freshPreviewData(), language)
        }

        fun refreshSheet() {
            // v0.7.0: 6칸 템플릿 격자·항목 토글 6개·글자 크기 5단계를 상태에 맞춰 다시 칠합니다.
            WatermarkEditSheetUi.render(view, template, watermarkConfig, stampSize)
            refreshSheetPreview()
        }

        // v0.7.0: 스탬프 편집 시트의 템플릿 6칸·항목 토글 6개·글자 크기 5단계를 한 곳(WatermarkEditSheetUi)에서 연결합니다.
        WatermarkEditSheetUi.bind(
            view = view,
            language = language,
            template = template,
            config = watermarkConfig,
            stampSize = stampSize,
            onTemplate = { tpl ->
                selectTemplate(tpl)
                refreshSheet()
            },
            onConfig = { cfg ->
                watermarkConfig = cfg
                persistWatermarkSettings()
                refreshLiveWatermark()
                refreshSheet()
            },
            onSize = { size ->
                stampSize = size
                persistWatermarkSettings()
                refreshLiveWatermark()
                refreshSheet()
            }
        )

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
            // v0.8.0: 현장명이 바뀌면 파일 이름·저장 폴더·현장 필 표기도 함께 바뀝니다.
            updateFieldPill()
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
        // v0.8.0: 직접 여는 시트도 열린 시트 수에 넣어 볼륨키 촬영이 시트 조작을 가로채지 않게 합니다.
        openSheetCount++
        dialog.setOnDismissListener { openSheetCount = (openSheetCount - 1).coerceAtLeast(0) }
        dialog.show()
        refreshSheet()
    }

    /**
     * v0.5.3: 사진 뷰파인더 프레임(3:4)을 화면의 상단바와 하단 독 사이에 맞춥니다.
     * 사진(날짜·사진 측정) 모드에서는 미리보기·격자·스탬프 미리보기가 모두 이 프레임을 쓰므로
     * 보이는 구도와 스탬프 위치·비율이 저장 사진과 1:1로 같습니다.
     * 동영상 모드에서는 전체 화면 TextureView 위에 스탬프 미리보기를 하단 독 높이만큼 위로 띄우는 이전 방식을 그대로 씁니다.
     */
    private fun applyViewfinderFrame() {
        if (!::mainRoot.isInitialized || !::viewfinderFrame.isInitialized) return
        val rootW = mainRoot.width
        val rootH = mainRoot.height
        if (rootW <= 0 || rootH <= 0) return
        val dockHeight = if (::bottomDock.isInitialized) bottomDock.height else 0

        if (mode == Mode.VIDEO) {
            if (::cameraOverlay.isInitialized) cameraOverlay.frameRect = null
            if (::watermarkPreview.isInitialized && dockHeight > 0) {
                val lp = watermarkPreview.layoutParams
                if (lp is FrameLayout.LayoutParams && (lp.width != FrameLayout.LayoutParams.MATCH_PARENT ||
                        lp.height != FrameLayout.LayoutParams.MATCH_PARENT || lp.leftMargin != 0 ||
                        lp.topMargin != 0 || lp.bottomMargin != dockHeight)
                ) {
                    lp.width = FrameLayout.LayoutParams.MATCH_PARENT
                    lp.height = FrameLayout.LayoutParams.MATCH_PARENT
                    lp.leftMargin = 0
                    lp.topMargin = 0
                    lp.bottomMargin = dockHeight
                    watermarkPreview.layoutParams = lp
                }
            }
            return
        }

        val topInset = if (::topBar.isInitialized) topBar.bottom else 0
        val bottomInset = if (::bottomDock.isInitialized && dockHeight > 0) rootH - bottomDock.top else 0
        val frame = PhotoFrame.fit(rootW, rootH, topInset, bottomInset)
        if (frame.isEmpty) return

        val frameLp = viewfinderFrame.layoutParams
        if (frameLp is FrameLayout.LayoutParams && (frameLp.width != frame.width || frameLp.height != frame.height ||
                frameLp.leftMargin != frame.left || frameLp.topMargin != frame.top)
        ) {
            frameLp.width = frame.width
            frameLp.height = frame.height
            frameLp.leftMargin = frame.left
            frameLp.topMargin = frame.top
            frameLp.gravity = Gravity.TOP or Gravity.START
            viewfinderFrame.layoutParams = frameLp
        }
        if (::cameraOverlay.isInitialized && cameraOverlay.frameRect != frame) {
            cameraOverlay.frameRect = frame
        }
        if (::watermarkPreview.isInitialized) {
            val lp = watermarkPreview.layoutParams
            if (lp is FrameLayout.LayoutParams && (lp.width != frame.width || lp.height != frame.height ||
                    lp.leftMargin != frame.left || lp.topMargin != frame.top || lp.bottomMargin != 0)
            ) {
                lp.width = frame.width
                lp.height = frame.height
                lp.leftMargin = frame.left
                lp.topMargin = frame.top
                lp.bottomMargin = 0
                lp.gravity = Gravity.TOP or Gravity.START
                watermarkPreview.layoutParams = lp
            }
        }
    }

    /** v0.6.4: 상단바 언어 칩 — 현재 언어를 짧게(한국어 / EN / 中文) 보여 줍니다. */
    private fun updateLanguageUi() {
        if (!::btnLanguage.isInitialized) return
        btnLanguage.text = language.chipLabel
        btnLanguage.contentDescription = getString(R.string.language_chip_desc, language.displayName)
    }

    /** v0.6.4: 언어 칩을 누르면 녹화·촬영 중일 때는 안내만 하고, 아니면 언어 선택 시트를 엽니다. */
    private fun onLanguageChipClicked() {
        if (isCaptureBusy()) {
            showSnack(getString(R.string.language_change_busy))
            return
        }
        openLanguageSheet()
    }

    /** v0.6.4: 언어 선택 시트(한국어·English·中文 (简体)). 고르면 바로 저장하고 화면·워터마크·내보내기 언어를 바꿉니다. */
    private fun openLanguageSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_language, null)
        dialog.setContentView(view)
        view.findViewById<View>(R.id.btnLanguageClose).setOnClickListener { dialog.dismiss() }
        LanguageSheetUi.bind(view, language) { picked ->
            dialog.dismiss()
            setAppLanguage(picked)
        }
        showSheet(dialog)
    }

    /** v0.6.4: 고른 언어를 저장하고, 같은 촬영 목록·모드를 유지한 채 Activity를 다시 만들어 적용합니다. */
    private fun setAppLanguage(picked: AppLanguage) {
        if (picked == language) return
        LocaleHelper.save(this, picked)
        retainedForLanguage = LanguageRetainedState(
            session = session,
            assets = HashMap(assets),
            thumbs = HashMap(thumbCache),
            mode = mode
        )
        recreate()
    }

    // ------------------------------------------------------------------ v0.6.5 PRO 구독 게이트

    /** 상단 PRO 배지를 현재 PRO 상태에 맞춰 칠합니다. 배지는 무료에서는 안내 시트 진입점, PRO에서는 상태 표시입니다. */
    private fun updateProUi() {
        if (!::proBadgeSlot.isInitialized) return
        val pro = proEntitlement.isPro
        proBadgeSlot.visibility = View.VISIBLE
        proBadgeSlot.contentDescription = getString(
            if (pro) R.string.pro_state_pro else R.string.pro_badge_desc
        )
        tvProBadge.setTextColor(
            ContextCompat.getColor(this, R.color.pro_badge_text)
        )
    }

    /**
     * 기능을 쓰기 전에 PRO 잠금을 확인합니다.
     * 잠겨 있으면 실행하지 않고 [reasonRes]를 띄운 PRO 안내 시트를 연 뒤 false를 돌려줍니다.
     */
    private fun proAllowed(feature: ProFeature, reasonRes: Int): Boolean =
        ProGate.guard(feature, proEntitlement.isPro) { openProSheet(reasonRes) }

    /**
     * v0.6.5 PRO 안내 바텀시트(sheet_pro): 무료 vs PRO 비교, 월 2,900원 / 연 19,000원(7일 무료체험),
     * "Google Play 결제 연동 준비 중" 표기, 검수/실기기 테스트용 "PRO 상태 미리보기" 스위치.
     * [reasonRes]가 있으면 어느 버튼 때문에 열렸는지 한 줄로 보여 줍니다.
     */
    private fun openProSheet(reasonRes: Int? = null) {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_pro, null)
        dialog.setContentView(view)
        if (reasonRes != null) {
            view.findViewById<TextView>(R.id.tvProGateReason).apply {
                text = getString(reasonRes)
                visibility = View.VISIBLE
            }
        }
        ProSheetUi.bind(
            view = view,
            isPro = proEntitlement.isPro,
            onTogglePro = { enabled ->
                proEntitlement.setTestPro(enabled)
                updateProUi()
                // 열려 있는 촬영 결과 시트의 버튼 배지(ZIP·PDF·CSV·전·후 비교)를 바로 다시 칠합니다.
                exportSheetRefresh?.invoke()
                showSnack(getString(if (enabled) R.string.pro_preview_on else R.string.pro_preview_off))
            },
            onPendingClick = { showSnack(getString(R.string.pro_pending_snack)) },
            onClose = { dialog.dismiss() }
        )
        showSheet(dialog, expand = true)
    }

    /** v0.5.3: 상단바 화질 칩(현재 화질 표시)을 모드·권한에 맞춰 보여 줍니다. */
    private fun updatePhotoQualityUi() {
        if (!::btnPhotoQuality.isInitialized) return
        val label = photoQuality.label(language)
        btnPhotoQuality.text = getString(R.string.photo_quality_chip_compact, label)
        btnPhotoQuality.contentDescription = getString(R.string.photo_quality_desc, label)
        val show = (mode == Mode.DATE || mode == Mode.PHOTO) && hasCameraPermission()
        btnPhotoQuality.visibility = if (show) View.VISIBLE else View.GONE
    }

    /** v0.5.3: 사진 화질 선택 시트(고화질·표준·절약). 행을 누르면 바로 적용하고 닫힙니다. */
    private fun openPhotoQualitySheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_photo_quality, null)
        dialog.setContentView(view)
        view.findViewById<View>(R.id.btnPhotoQualityClose).setOnClickListener { dialog.dismiss() }
        PhotoQualitySheetUi.bind(view, photoQuality, language) { picked ->
            dialog.dismiss()
            setPhotoQuality(picked)
        }
        showSheet(dialog)
    }

    /** 화질을 바꿔 저장하고, 카메라가 열려 있으면 새 해상도로 ImageCapture를 다시 붙입니다(줌 배율 유지). */
    private fun setPhotoQuality(newQuality: PhotoQuality) {
        if (newQuality == photoQuality) return
        photoQuality = newQuality
        prefs.edit().putString(PhotoQuality.PREFS_KEY, newQuality.name).apply()
        updatePhotoQualityUi()
        showSnack(getString(R.string.photo_quality_changed, newQuality.label(language)))
        if (mode != Mode.VIDEO && hasCameraPermission()) {
            pendingApplyZoom = currentZoomRatio
            try { startCamera() } catch (_: Throwable) { }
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
            row.findViewById<TextView>(R.id.tvRefSize).text = type.sizeTextFor(savedCm, language)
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

        // v0.8.0: 현장 촬영 설정 시트(현장명·점검자·분류·번호·볼륨키·TTS·GPS 제거)
        view.findViewById<View>(R.id.rowMoreField).setOnClickListener {
            dialog.dismiss()
            openFieldSheet()
        }
        // v0.9.0: 구글 드라이브 연동 시트 · 인트로 다시 보기
        view.findViewById<View>(R.id.rowMoreDrive).setOnClickListener {
            dialog.dismiss()
            openDriveSheet()
        }
        view.findViewById<View>(R.id.rowMoreIntro).setOnClickListener {
            dialog.dismiss()
            startActivity(IntroActivity.replayIntent(this))
        }
        val swGrid = view.findViewById<SwitchCompat>(R.id.swGrid)
        swGrid.isChecked = gridOn
        // v0.5.3: 더보기 시트의 사진 화질 행 — 현재 화질을 보여 주고 누르면 화질 선택 시트를 엽니다.
        view.findViewById<TextView>(R.id.tvMorePhotoQuality).text = photoQuality.label(language)
        view.findViewById<View>(R.id.rowMorePhotoQuality).setOnClickListener {
            dialog.dismiss()
            openPhotoQualitySheet()
        }
        // v0.6.5: 자동 폴더 정리(PRO 전용). 무료에서는 누르면 PRO 안내 시트를 열고, PRO에서는 켜고 끕니다.
        val swAutoFolder = view.findViewById<SwitchCompat>(R.id.swAutoFolder)
        val tvAutoFolderPro = view.findViewById<TextView>(R.id.tvMoreAutoFolderPro)
        fun renderAutoFolder() {
            val pro = proEntitlement.isPro
            swAutoFolder.isChecked = pro && proEntitlement.autoFolderEnabled
            tvAutoFolderPro.visibility = if (pro) View.GONE else View.VISIBLE
        }
        renderAutoFolder()
        view.findViewById<View>(R.id.rowMoreAutoFolder).setOnClickListener {
            if (!proEntitlement.isPro) {
                dialog.dismiss()
                openProSheet(R.string.pro_gate_auto_folder)
            } else {
                proEntitlement.autoFolderEnabled = !proEntitlement.autoFolderEnabled
                renderAutoFolder()
            }
        }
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
        // v0.6.5: PRO 진입점 — PRO 안내 시트(sheet_pro)를 엽니다. 결제·계정·서버 호출은 없습니다.
        view.findViewById<View>(R.id.rowMorePro).setOnClickListener {
            dialog.dismiss()
            openProSheet()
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
    private fun showSheet(dialog: BottomSheetDialog, expand: Boolean = false, onDismiss: (() -> Unit)? = null) {
        // v0.8.0: 시트가 열려 있는 동안에는 볼륨키 촬영을 받지 않습니다(시트 조작을 방해하지 않게).
        openSheetCount++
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
        dialog.setOnDismissListener {
            openSheetCount = (openSheetCount - 1).coerceAtLeast(0)
            onDismiss?.invoke()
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
        dialog.setCancelable(false)
        showSheet(dialog) { if (!handled) { handled = true; onDismiss() } }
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
        if (!::watermarkPreview.isInitialized || (mode != Mode.DATE && mode != Mode.VIDEO)) return
        val clock = try {
            AndroidCaptureClock.read(this)
        } catch (_: RuntimeException) {
            null
        } ?: return
        val loc = locationSnapshot()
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
            stampSize = stampSize,
            address = loc?.address,
            latitude = loc?.latitude,
            longitude = loc?.longitude,
            // v0.7.0: 항목 토글(로고·메모·날짜·시간·현장명·주소·좌표)을 뷰파인더 미리보기에 실시간 반영합니다.
            config = watermarkConfig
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
        if (mode == Mode.VIDEO) {
            val controller = videoController ?: return
            if (!videoConnected) return
            val next = !torchOn
            if (controller.setTorch(next)) {
                torchOn = next
                styleTorchButton()
            } else if (next) {
                showSnack(getString(R.string.torch_unavailable))
            }
            return
        }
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
        if (videoController?.timeline?.isActive == true) {
            showSnack(getString(R.string.video_stop_before_mode))
            return
        }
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
        if (!hasCameraPermission()) return
        if (mode == Mode.VIDEO) {
            // Camera2 세션을 반대 렌즈로 다시 엽니다.
            pendingVideoStartWithAudio = null
            videoConnected = false
            videoStarting = true
            supportedZoomRatios = emptyList()
            updateZoomUi()
            updateVideoControls()
            videoController?.changeLens(lensFacing)
        } else {
            startCamera()
        }
    }

    // ------------------------------------------------------------------ 카메라 · 권한

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------------ 위치·주소 (v0.5.2)

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    /** 지금까지 모아 둔 위치·주소 스냅샷입니다(즉시 반환, 블로킹 없음). 권한이 없으면 null입니다. */
    private fun locationSnapshot(): LocationAddressProvider.Snapshot? {
        if (!hasLocationPermission()) return null
        val snap = locationProvider?.current() ?: return null
        return snap.takeIf { it.hasCoordinates || it.address != null }
    }

    /** 위치 갱신을 시작합니다. 위치·주소가 바뀌면 라이브 스탬프를 다시 그립니다. */
    private fun ensureLocationStarted() {
        if (!hasLocationPermission()) return
        // v0.6.6: 앱 언어를 바꾸면 이전 언어 공급자를 정리하고, 현재 앱 언어(ko/en/zh-CN)로
        // 새 공급자를 만들어 바로 다시 역지오코딩합니다.
        locationProvider?.takeIf { it.language != language }?.let { stale ->
            stale.shutdown()
            locationProvider = null
        }
        val provider = locationProvider ?: LocationAddressProvider(applicationContext, language) {
            runOnUiThread { refreshLiveWatermark() }
        }.also { locationProvider = it }
        provider.start()
    }

    /** 카메라 권한을 받은 뒤 위치 권한을 한 번만 자연스럽게 묻습니다(거부하면 다시 묻지 않음). */
    private fun maybeRequestLocationPermission() {
        if (hasLocationPermission()) {
            ensureLocationStarted()
            return
        }
        if (!hasCameraPermission()) return
        if (prefs.getBoolean("loc_perm_asked_v1", false)) return
        prefs.edit().putBoolean("loc_perm_asked_v1", true).apply()
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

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
            btnShutter.isEnabled = cameraReady && !isCapturing && mode != Mode.VIDEO
            watermarkPreview.visibility =
                if (mode == Mode.DATE || mode == Mode.VIDEO) View.VISIBLE else View.INVISIBLE
            refreshSessionBadge()
        }
        updateZoomUi()
        updatePhotoGuidePill()
        updateVideoControls()
        updatePhotoQualityUi()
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
            if (mode == Mode.VIDEO) ensureVideoStarted() else startCamera()
            maybeRequestLocationPermission()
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
                // v0.5.3: 미리보기와 촬영 모두 4:3 센서 프레임으로 맞춥니다. 뷰파인더 프레임(3:4)이 저장 사진과 같은 비율이라
                //        FILL_CENTER 크롭 없이 보이는 그대로 저장됩니다.
                val previewSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 960),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val preview = Preview.Builder()
                    .setResolutionSelector(previewSelector)
                    .build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                // v0.5.3: 사진 화질(고화질·표준·절약)에 맞춰 ImageCapture 해상도를 요청합니다.
                val captureSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(photoQuality.captureTargetWidth, photoQuality.captureTargetHeight),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setResolutionSelector(captureSelector)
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
                    // v0.5.3: 화질을 바꿔 카메라를 다시 붙일 때는 직전 줌 배율을 한 번 이어 줍니다.
                    val keep = pendingApplyZoom
                    if (keep != null) {
                        pendingApplyZoom = null
                        val clamped = ZoomControl.clamp(keep, state.minZoomRatio, state.maxZoomRatio)
                        try { cam.cameraControl.setZoomRatio(clamped) } catch (_: Throwable) { }
                        currentZoomRatio = clamped
                    } else {
                        currentZoomRatio = state.zoomRatio
                    }
                }
                updateZoomUi()
            }
        } catch (_: Throwable) {
            supportedZoomRatios = emptyList()
            updateZoomUi()
        }
    }

    /** 지금 배율을 즉시 적용합니다(CameraX는 CameraControl.setZoomRatio, 동영상은 Camera2 크롭). */
    private fun applyZoomRatio(target: Float) {
        if (mode == Mode.VIDEO) {
            val controller = videoController ?: return
            val range = controller.zoomRange ?: return
            if (!ZoomControl.isValidRange(range.first, range.second)) return
            val wanted = ZoomControl.clamp(target, range.first, range.second)
            val wasRecording = controller.timeline.isActive
            val clamped = controller.setZoom(wanted)
            currentZoomRatio = clamped
            updateZoomUi()
            // v0.5.2: 초광각 물리 카메라 전환이 필요한데 녹화 중이라 바꾸지 못한 경우 안내합니다.
            if (wasRecording && abs(clamped - wanted) > 0.05f) {
                showSnack(getString(R.string.video_zoom_locked))
            }
            return
        }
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
        val ready = if (mode == Mode.VIDEO) videoConnected else cameraReady
        val show = hasCameraPermission() && ready && supportedZoomRatios.isNotEmpty()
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
        locationProvider?.refreshNow()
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
        val shotQuality = photoQuality
        // v0.7.0: 촬영 시점의 워터마크 항목 토글·스마트 보정 모드를 고정합니다.
        val shotConfig = watermarkConfig
        val shotEnhance = enhanceMode
        // v0.8.0: 촬영 시점의 현장 설정(점검자·저장 분류·번호)을 고정합니다.
        // 파일 이름은 `현장명_001_점검자.jpg`, 저장 폴더는 `DCIM/LINCAM/{분류}`(기본 앨범이면 기존 경로)입니다.
        val shotField = fieldSettings
        val numberScope = FieldNaming.counterScope(shotField.numberPerSite, shotSite)
        val shotNumber = FieldCounter.peekNext(prefs, numberScope)
        val fieldFileName = FieldNaming.fileName(shotSite, shotNumber, shotField.inspector)
        val fieldRelativeDir = FieldNaming.relativeDir(
            shotField.sortMode, clock.epochMs, zone, shotSite, shotField.inspector
        )
        // v0.6.5: 자동 폴더 정리(PRO 전용). 무료이거나 스위치를 끈 경우 null → 기존 Pictures/LogiScam 평면 저장입니다.
        // (v0.8.0: 현장 분류가 '기본 앨범'이거나 잘못된 값이면 이 경로가 쓰입니다.)
        val autoFolder = ProFolderPolicy.subFolder(
            isPro = proEntitlement.isPro,
            epochMs = clock.epochMs,
            zone = zone,
            siteName = shotSite,
            autoFolderOn = proEntitlement.autoFolderEnabled
        )
        val loc = locationSnapshot()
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
            stampSize = shotStampSize,
            address = loc?.address,
            latitude = loc?.latitude,
            longitude = loc?.longitude,
            config = shotConfig
        )
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val bitmap = jpeg.decode() ?: return@withContext null
                // v0.5.3: 사진 화질 상한(고화질은 없음)에 맞춰 비율을 유지하며 줄인 뒤 그 위에 스탬프를 굽습니다.
                val scaled = PhotoEncoder.scaleIfNeeded(bitmap, shotQuality)
                if (scaled !== bitmap) bitmap.recycle()
                val originalBytes = PhotoEncoder.originalJpegBytes(jpeg.bytes, scaled, scaled === bitmap, shotQuality)
                // v0.7.0: ① 원본 사진을 먼저 분석·보정하고 ② 워터마크(날짜·시간·주소)는 마지막에 얹습니다.
                // 보정을 먼저 하면 글자 위에 필터가 걸려 번지거나 왜곡되는 일이 없습니다.
                val analysis = PhotoEnhancer.analyze(scaled)
                val enhanced = PhotoEnhancer.enhance(scaled, shotEnhance, analysis)
                if (enhanced !== scaled) scaled.recycle()
                val stamped = WatermarkRenderer.render(enhanced, data, lang)
                if (enhanced !== stamped) enhanced.recycle()
                val bytes = PhotoEncoder.encodeJpeg(stamped, shotQuality)
                // v0.6.2: 갤러리에는 워터마크 사진 1장만 저장합니다(원본 파일은 만들지 않음).
                // v0.6.5: PRO 자동 폴더 정리이면 Pictures/LogiScam/{yyyyMMdd}_{현장명} 하위 폴더에 저장합니다.
                // v0.8.0: 자동 파일 이름(현장명_001_점검자.jpg)과 분류 폴더(DCIM/LINCAM/{분류})를 함께 넘깁니다.
                val saved = PhotoStore.saveDateStamp(this@MainActivity, stamped, shotQuality.jpegQuality, autoFolder, fileName = fieldFileName, relativeDir = fieldRelativeDir)
                stamped.recycle()
                DateCaptureOutcome(bytes, saved, originalBytes, analysis, shotEnhance)
            }
            resetShutter()
            if (outcome == null) {
                showSnack(getString(R.string.time_save_failed))
                return@launch
            }
            val (stampedBytes, saved, originalBytes, analysis, appliedEnhance) = outcome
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
                // v0.6.2: 원본은 갤러리에 저장하지 않습니다(앱 메모리 미리보기용 originalBytes만 유지).
                hasOriginal = false,
                address = loc?.address,
                latitude = loc?.latitude,
                longitude = loc?.longitude
            )
            assets[shot.id] = ShotAssets(
                originalBytes = originalBytes,
                stampedBytes = stampedBytes,
                originalUri = saved?.originalUri,
                stampedUri = saved?.stampUri,
                analysis = analysis,
                enhanceMode = appliedEnhance
            )
            updateSessionUi()
            // v0.6.3: 촬영 직후 촬영 결과 시트를 자동으로 열지 않습니다. 저장 안내만 짧게 띄우고,
            // 결과 시트는 썸네일(btnThumb)·장수 배지(btnCountBadge)를 눌렀을 때만 엽니다.
            if (saved != null) showSnack(getString(R.string.date_saved))
            if (saved != null) {
                // v0.8.0: 저장에 성공하면 촬영 번호를 1 늘리고 현장 필을 갱신합니다.
                // TTS 설정이 켜져 있으면 방금 찍은 번호를 앱 언어로 짧게 읽어 줍니다.
                FieldCounter.advanceAfterShot(prefs, numberScope, shotNumber)
                updateFieldPill()
                if (shotField.ttsOnSave) speakShotNumber(shotNumber, lang)
                // v0.9.0: 로컬 저장 성공 직후 구글 드라이브 업로드 대기열에 기록합니다(자동 백업 ON일 때).
                saved.stampUri?.let { uri ->
                    DriveSyncCoordinator.enqueuePhoto(
                        prefs = prefs,
                        uri = uri.toString(),
                        fileName = fieldFileName,
                        sizeBytes = stampedBytes.size.toLong(),
                        createdAtMs = clock.epochMs,
                        siteName = shotSite
                    )
                    maybeAutoSyncDrive()
                }
            }
        }
    }

    // ------------------------------------------------------------------ v0.8.0 현장 카메라 (설정·번호·터치 잠금·TTS)

    /** v0.8.0 현장 촬영 설정 시트: 현장명·점검자·저장 분류(DCIM/LINCAM)·촬영 번호·볼륨키/TTS·GPS 제거. */
    private fun openFieldSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_field, null)
        dialog.setContentView(view)

        val etSite = view.findViewById<EditText>(R.id.etFieldSite)
        val etInspector = view.findViewById<EditText>(R.id.etFieldInspector)

        fun currentScope(): String = FieldNaming.counterScope(fieldSettings.numberPerSite, siteName.trim())

        fun refreshFieldSheet() {
            FieldSheetUi.render(view, fieldSettings, FieldCounter.peekNext(prefs, currentScope()), language)
        }

        FieldSheetUi.bind(
            view = view,
            language = language,
            settingsProvider = { fieldSettings },
            nextNumber = FieldCounter.peekNext(prefs, currentScope()),
            onSettings = { updated ->
                fieldSettings = updated
                FieldSettingsStore.save(prefs, fieldSettings)
                updateFieldPill()
                refreshFieldSheet()
            },
            onEditNumber = { openFieldNumberDialog() },
            onFillAddress = {
                val address = locationSnapshot()?.address
                val filled = FieldNaming.siteFromAddress(address)
                if (filled == null) {
                    // 주소를 아직 못 받았거나(권한 거부·오프라인) 주소가 비어 있으면 안내만 합니다.
                    showSnack(getString(R.string.field_address_unavailable))
                } else {
                    siteName = filled
                    persistWatermarkSettings()
                    refreshLiveWatermark()
                    if (etSite.text?.toString() != filled) etSite.setText(filled)
                    updateFieldPill()
                    refreshFieldSheet()
                    showSnack(getString(R.string.field_address_filled, filled))
                }
            },
            onClose = { dialog.dismiss() }
        )

        etSite.setText(siteName)
        etSite.doAfterTextChanged { text ->
            val next = text?.toString().orEmpty()
            if (next != siteName) {
                siteName = next
                persistWatermarkSettings()
                refreshLiveWatermark()
                updateFieldPill()
                refreshFieldSheet()
            }
        }
        etInspector.setText(fieldSettings.inspector)
        etInspector.doAfterTextChanged { text ->
            val next = text?.toString().orEmpty()
            if (next != fieldSettings.inspector) {
                fieldSettings = fieldSettings.copy(inspector = next)
                FieldSettingsStore.save(prefs, fieldSettings)
                updateFieldPill()
                refreshFieldSheet()
            }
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
            ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
                val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                v.updatePadding(bottom = imeBottom)
                insets
            }
            ViewCompat.requestApplyInsets(view)
        }
        openSheetCount++
        dialog.setOnDismissListener { openSheetCount = (openSheetCount - 1).coerceAtLeast(0) }
        dialog.show()
        refreshFieldSheet()
    }

    /**
     * v0.8.0 촬영 번호 1초 수정: 현장 필(또는 설정 시트의 번호 행)을 누르면 열리는 숫자 키패드 대화상자입니다.
     * 고른 번호는 '다음 촬영 번호'가 되고, 그 번호부터 이어서 1씩 증가합니다.
     */
    private fun openFieldNumberDialog() {
        val scope = FieldNaming.counterScope(fieldSettings.numberPerSite, siteName.trim())
        val current = FieldCounter.peekNext(prefs, scope)
        val view = layoutInflater.inflate(R.layout.dialog_field_number, null)
        val et = view.findViewById<EditText>(R.id.etFieldNumber)
        et.setText(current.toString())
        et.setSelection(et.text.length)
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.field_number_dialog_title)
            .setView(view)
            .setNegativeButton(R.string.field_number_cancel, null)
            .setPositiveButton(R.string.field_number_ok) { _, _ ->
                val parsed = FieldNaming.parseNumber(et.text?.toString())
                if (parsed == null) {
                    showSnack(getString(R.string.field_number_invalid))
                } else {
                    FieldCounter.setNext(prefs, scope, parsed)
                    updateFieldPill()
                    showSnack(getString(R.string.field_number_changed, FieldNaming.badge(parsed)))
                }
            }
            .create()
        dialog.show()
        et.requestFocus()
    }

    /** v0.8.0 현장 필(현장명 · No.001)을 현재 모드·설정에 맞춰 갱신합니다. 날짜 모드에서만 보입니다. */
    private fun updateFieldPill() {
        if (!::tvFieldPill.isInitialized) return
        if (mode != Mode.DATE) {
            tvFieldPill.visibility = View.GONE
            return
        }
        val site = siteName.trim()
        val scope = FieldNaming.counterScope(fieldSettings.numberPerSite, site)
        val number = FieldNaming.badge(FieldCounter.peekNext(prefs, scope))
        // 좁은 알약(최대 168dp)에 맞게 긴 현장명은 앞부분만 짧게 줄여 보여 줍니다.
        val shortSite = if (site.length > 7) site.take(6) + "…" else site
        tvFieldPill.text = if (shortSite.isEmpty()) number else "$shortSite · $number"
        tvFieldPill.contentDescription = getString(R.string.field_pill_desc, tvFieldPill.text)
        tvFieldPill.visibility = View.VISIBLE
    }

    /** v0.8.0 터치 잠금: 화면 전체를 덮어 장갑·빗방울로 인한 오작동을 막습니다. 길게 눌러야 풀립니다. */
    private fun lockTouch() {
        if (touchLocked) return
        touchLocked = true
        if (::touchLockOverlay.isInitialized) touchLockOverlay.visibility = View.VISIBLE
    }

    /** v0.8.0 터치 잠금 해제: 잠금 오버레이를 길게 눌렀을 때만 풀립니다. */
    private fun unlockTouch() {
        if (!touchLocked) return
        touchLocked = false
        if (::touchLockOverlay.isInitialized) touchLockOverlay.visibility = View.GONE
        showSnack(getString(R.string.touch_lock_unlocked))
    }

    /** v0.8.0 촬영 번호 TTS: 설정을 켰을 때만 엔진을 만들고, 실패해도 촬영·저장을 막지 않습니다. */
    private fun speakShotNumber(number: Int, language: AppLanguage) {
        try {
            val tts = fieldTts ?: FieldTts(this).also { fieldTts = it }
            tts.speakNumber(number, language)
        } catch (_: Throwable) {
            // TTS 는 부가 기능입니다.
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
        if (!hasCameraPermission() || mode == Mode.VIDEO) {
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

    // ------------------------------------------------------------------ 뒤로가기 = 촬영 목록 초기화 (v0.6.1)

    /**
     * v0.6.1: 뒤로가기를 누르면 지금까지 찍은 촬영 목록(세션 묶음)을 확인 팝업 없이 즉시 초기화합니다.
     * 앱을 껐다 켜야만 목록이 비워지던 것을, 뒤로가기 한 번으로 비울 수 있게 합니다.
     * 기기에 이미 저장된 사진 파일(Pictures/LogiScam)은 그대로 두고, 앱도 종료하지 않습니다.
     * - 촬영·저장·녹화가 진행 중이면 그 작업을 보호하려고 뒤로가기를 무시하고 안내만 합니다.
     * - 촬영 목록이 비어 있을 때는 기본 뒤로가기(앱 종료)로 넘깁니다.
     */
    private fun registerBackToResetCallback() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // v0.8.0: 터치 잠금 중에는 뒤로가기도 막습니다(길게 눌러야 풀림).
                if (touchLocked) return
                when (BackResetPolicy.decide(busy = isCaptureBusy(), sessionEmpty = session.isEmpty)) {
                    BackAction.IGNORE_BUSY -> showSnack(getString(R.string.back_reset_busy))
                    BackAction.CLEAR_SESSION -> {
                        clearCurrentSession()
                        showSnack(getString(R.string.back_reset_cleared))
                    }
                    BackAction.EXIT -> {
                        // 이 콜백을 잠시 끄고 기본 뒤로가기(앱 종료)를 다시 보냅니다. 끝나면 다시 켜 둡니다.
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    /** 촬영·저장·녹화처럼 화면을 벗어나면 곤란한 작업이 진행 중인지 알려 줍니다. */
    private fun isCaptureBusy(): Boolean =
        isCapturing || videoBusy || videoStarting ||
            (mode == Mode.VIDEO && videoController?.timeline?.isActive == true)

    /**
     * 지금 촬영 목록(세션 묶음)만 통째로 비웁니다. (v0.5.2 `목록 초기화` 버튼·v0.6.1 뒤로가기에서 함께 씀)
     * 앱 메모리에만 있는 목록·미리보기 캐시만 비우고 기기에 저장된 사진 파일은 건드리지 않습니다.
     */
    private fun clearCurrentSession() {
        session.clear()
        assets.clear()
        thumbCache.values.forEach { runCatching { it.recycle() } }
        thumbCache.clear()
        updateSessionUi()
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
        val btnSheetClear = view.findViewById<TextView>(R.id.btnSheetClear)
        val btnSelectToggle = view.findViewById<TextView>(R.id.btnSelectToggle)
        val btnSheetClose = view.findViewById<View>(R.id.btnSheetClose)
        val exportScroll = view.findViewById<View>(R.id.exportSheetScroll)
        val previewFrame = view.findViewById<FrameLayout>(R.id.previewFrame)
        val ivSheetPreview = view.findViewById<ImageView>(R.id.ivSheetPreview)
        val tvSheetPreviewTag = view.findViewById<TextView>(R.id.tvSheetPreviewTag)
        val tvSheetPosition = view.findViewById<TextView>(R.id.tvSheetPosition)
        val tvSheetMeasure = view.findViewById<TextView>(R.id.tvSheetMeasure)
        val btnPreviewStamped = view.findViewById<TextView>(R.id.btnPreviewStamped)
        val btnPreviewOriginal = view.findViewById<TextView>(R.id.btnPreviewOriginal)
        val btnBeforeAfter = view.findViewById<TextView>(R.id.btnBeforeAfter)
        val shotStrip = view.findViewById<LinearLayout>(R.id.shotStrip)
        val btnSheetPdf = view.findViewById<TextView>(R.id.btnSheetPdf)
        val btnSheetZip = view.findViewById<TextView>(R.id.btnSheetZip)
        val btnSheetCsv = view.findViewById<TextView>(R.id.btnSheetCsv)
        val btnSheetKakao = view.findViewById<TextView>(R.id.btnSheetKakao)
        // v0.7.0: AI 스마트 보정 모드 칩 4개 + 원본↔보정 비교 스위치 + 촬영 직후 분석 안내
        val rowEnhanceCompare = view.findViewById<View>(R.id.rowEnhanceCompare)
        val swEnhanceCompare = view.findViewById<SwitchCompat>(R.id.swEnhanceCompare)

        var previewId = focusShotId ?: session.all().last().id
        var showOriginal = false
        var busy = false
        var compareListener: CompoundButton.OnCheckedChangeListener? = null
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

        // v0.7.0: 보정 모드 칩 — 고르면 바로 저장되고 다음 촬영부터 적용됩니다(온디바이스·오프라인).
        EnhanceSheetUi.bindModes(view, language, enhanceMode) { picked ->
            enhanceMode = picked
            prefs.edit().putString(EnhanceMode.PREFS_KEY, picked.name).apply()
            EnhanceSheetUi.renderModes(view, enhanceMode)
            showSnack(getString(R.string.enhance_changed, picked.label(language)))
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

            // v0.9.2: 사진이 2장 이상일 때만 우상단에 현재 위치(예: 3 / 3)를 보여 줍니다. 1장이면 숨깁니다.
            val previewIndex = all.indexOfFirst { it.id == previewId }
            val showPosition = all.size >= 2 && previewIndex >= 0
            tvSheetPosition.visibility = if (showPosition) View.VISIBLE else View.GONE
            if (showPosition) {
                tvSheetPosition.text = getString(
                    R.string.sheet_preview_position,
                    SwipeNavigator.oneBasedPosition(previewIndex, all.size),
                    all.size
                )
            }
            fitMiddleToScreen()

            styleSegment(btnPreviewStamped, active = !showOriginal)
            styleSegment(btnPreviewOriginal, active = showOriginal, enabled = canOriginal)

            // v0.7.0: 원본(보정 전) ↔ 보정 후 비교 스위치를 현재 상태에 맞추고, 촬영 직후 분석 안내를 보여 줍니다.
            val compareOn = showOriginal && !isMeasurePreview
            if (swEnhanceCompare.isChecked != compareOn) {
                val listener = compareListener
                swEnhanceCompare.setOnCheckedChangeListener(null)
                swEnhanceCompare.isChecked = compareOn
                swEnhanceCompare.setOnCheckedChangeListener(listener)
            }
            rowEnhanceCompare.visibility = if (isMeasurePreview) View.GONE else View.VISIBLE
            EnhanceSheetUi.showHint(view, if (isMeasurePreview) null else EnhanceSheetUi.hint(this, shotAssets?.analysis))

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
                    // v0.8.0: 선택이 바뀌면 100장 분할 공유는 처음 묶음부터 다시 셉니다.
                    splitShareCursor = 0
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
            listOf(btnSheetPdf, btnSheetZip, btnSheetCsv, btnSheetKakao).forEach {
                it.isEnabled = active
                it.alpha = if (active) 1f else 0.5f
            }
            // v0.6.5: 무료(FREE)일 때 일괄 보고서·전후 비교 버튼에 작은 `PRO` 배지를 붙입니다. PRO이면 원래 글자만 보입니다.
            val locked = !proEntitlement.isPro
            btnSheetPdf.text = ProSheetUi.label(this@MainActivity, R.string.sheet_pdf, locked)
            btnSheetZip.text = ProSheetUi.label(this@MainActivity, R.string.sheet_zip, locked)
            btnSheetCsv.text = ProSheetUi.label(this@MainActivity, R.string.sheet_csv, locked)
            btnBeforeAfter.text = ProSheetUi.label(this@MainActivity, R.string.before_after_button, locked)
            // v0.8.0 안심 공유: 공유 사본에서 위치정보(GPS)를 지우는지 현재 설정대로 보여 줍니다.
            view.findViewById<TextView>(R.id.tvShareSafeNote).text = getString(
                if (fieldSettings.stripGpsOnShare) R.string.share_safe_note_on else R.string.share_safe_note_off
            )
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

        fun exportCsv() {
            val shots = session.selected()
            if (shots.isEmpty()) {
                showSnack(getString(R.string.sheet_nothing_selected))
                return
            }
            val zone = ZoneId.systemDefault()
            val lang = language
            val name = SessionExportPlan.baseTime(shots)?.let { ExportPlan.csvName(it, zone) } ?: return
            setBusy(true)
            lifecycleScope.launch {
                val uri = withContext(Dispatchers.IO) {
                    val bytes = SessionExportPlan.manifestCsv(shots, zone, lang).toByteArray(Charsets.UTF_8)
                    ExportStore.writeReport(this@MainActivity, name, "text/csv") { out -> out.write(bytes) }
                }
                finishExport(uri, "CSV", shots.size)
            }
        }

        /**
         * 선택한 사진을 카톡(없으면 다른 앱)으로 공유합니다.
         * v0.8.0: [batch]가 있으면 100장 초과 분할 공유의 한 묶음입니다. 성공하면 다음 묶음 위치로 넘깁니다.
         * 공유 사본은 설정(기본 켬)대로 위치정보(GPS EXIF)를 지워서 보내고 원본 저장 사진은 그대로 둡니다.
         */
        fun shareShots(shots: List<SessionShot>, batch: ShareBatch?) {
            if (shots.isEmpty()) {
                showSnack(getString(R.string.sheet_nothing_selected))
                return
            }
            val lang = language
            val appName = getString(R.string.app_name)
            val stripGps = fieldSettings.stripGpsOnShare
            setBusy(true)
            lifecycleScope.launch {
                val payload = withContext(Dispatchers.IO) { prepareShare(shots, stripGps) }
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
                } else if (batch != null) {
                    if (batch.index + 1 >= batch.totalBatches) {
                        splitShareCursor = 0
                        showSnack(getString(R.string.share_split_done, batch.totalBatches))
                    } else {
                        splitShareCursor = batch.endExclusive
                        showSnack(
                            getString(
                                R.string.share_split_next_hint,
                                batch.index + 2, batch.totalBatches, batch.endExclusive + 1
                            )
                        )
                    }
                }
            }
        }

        fun shareSelection() {
            shareShots(session.selected(), null)
        }

        /**
         * 카카오톡이 바로 최근 대화 목록을 띄우므로, 잘못 보내지 않도록 사진 수·워터마크 여부를 보여 주고 한 번 묻습니다.
         * v0.8.0: 선택한 사진이 100장을 넘으면 100장씩 나누어 보내도록 묶음을 안내합니다.
         */
        fun confirmShareSelection() {
            val shots = session.selected()
            if (shots.isEmpty()) {
                showSnack(getString(R.string.sheet_nothing_selected))
                return
            }
            val copy = ShareConfirm.copy(shots.size, watermarked = true, language = language)
            if (ShareSplit.needsSplit(shots.size)) {
                val batch = ShareSplit.batchAt(shots.size, splitShareCursor)
                    ?: ShareSplit.batches(shots.size).first()
                MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.share_split_title)
                    .setMessage(
                        getString(
                            R.string.share_split_message,
                            shots.size, batch.totalBatches, batch.index + 1,
                            batch.firstOneBased, batch.lastOneBased
                        )
                    )
                    .setNegativeButton(copy.cancel, null)
                    .setPositiveButton(R.string.share_split_confirm) { _, _ ->
                        if (!busy) shareShots(ShareSplit.slice(shots, batch), batch)
                    }
                    .show()
                return
            }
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

        // v0.7.0: 원본 ↔ 보정 비교 스위치(또는 행 클릭) — 원본은 보정 전 사진입니다.
        compareListener = CompoundButton.OnCheckedChangeListener { _, checked ->
            if (checked && assets[previewId]?.originalBytes == null) {
                showSnack(getString(R.string.shot_original_missing))
                showOriginal = false
                refresh()
            } else {
                showOriginal = checked
                refresh()
            }
        }
        swEnhanceCompare.setOnCheckedChangeListener(compareListener)
        rowEnhanceCompare.setOnClickListener { swEnhanceCompare.toggle() }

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
            // v0.6.5: 전·후 비교 합성은 PRO 전용입니다. 무료이면 실행 대신 PRO 안내 시트를 엽니다.
            if (!proAllowed(ProFeature.BEFORE_AFTER, R.string.pro_gate_before_after)) return@setOnClickListener
            if (session.selected().size < 2) {
                showSnack(getString(R.string.before_after_need_two))
            } else {
                showBeforeAfter()
            }
        }
        btnSelectToggle.setOnClickListener {
            session.toggleAllSelection()
            splitShareCursor = 0
            refresh()
        }
        // v0.5.2: 현재 묶음(촬영 목록)을 통째로 비웁니다. 확인을 한 번 받고, 기기에 이미 저장된 사진 파일은 지우지 않습니다.
        btnSheetClear.setOnClickListener {
            if (busy) return@setOnClickListener
            val count = session.size
            if (count == 0) {
                dialog.dismiss()
                return@setOnClickListener
            }
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.sheet_clear_title)
                .setMessage(getString(R.string.sheet_clear_message, count))
                .setNegativeButton(R.string.sheet_clear_cancel, null)
                .setPositiveButton(R.string.sheet_clear_confirm) { _, _ ->
                    clearCurrentSession()
                    dialog.dismiss()
                    showSnack(getString(R.string.sheet_cleared))
                }
                .show()
        }
        // v0.6.5: PDF·ZIP·CSV 일괄 내보내기는 PRO 전용입니다. 무료이면 실행 대신 PRO 안내 시트를 엽니다.
        btnSheetPdf.setOnClickListener {
            if (!busy && proAllowed(ProFeature.PDF_REPORT, R.string.pro_gate_pdf)) exportPdf()
        }
        btnSheetZip.setOnClickListener {
            if (!busy && proAllowed(ProFeature.ZIP_BUNDLE, R.string.pro_gate_zip)) exportZip()
        }
        btnSheetCsv.setOnClickListener {
            if (!busy && proAllowed(ProFeature.CSV_EXPORT, R.string.pro_gate_csv)) exportCsv()
        }
        btnSheetKakao.setOnClickListener { if (!busy) confirmShareSelection() }
        btnSheetClose.setOnClickListener { dialog.dismiss() }
        // PRO 안내 시트에서 미리보기 스위치를 켜고 끄면 이 시트의 버튼 배지를 바로 다시 칠합니다.
        exportSheetRefresh = { refresh() }

        // v0.9.2: 미리보기 사진을 왼쪽으로 드래그하면 직전(이전) 사진, 오른쪽으로 드래그하면 다음(더 최근) 사진으로 이동합니다.
        // 세로로 더 움직이면 시트 스크롤에 맡기고(가로채기 허용), 가로 이동이 확인됐을 때만 부모(NestedScrollView)가 가로채지 못하게 합니다.
        val swipeThresholdPx = SwipeNavigator.THRESHOLD_DP * density
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var swipeDownX = 0f
        var swipeDownY = 0f
        var swipeDownAt = 0L
        previewFrame.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    swipeDownX = event.x
                    swipeDownY = event.y
                    swipeDownAt = event.eventTime
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - swipeDownX
                    val dy = event.y - swipeDownY
                    if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    val dx = event.x - swipeDownX
                    val dy = event.y - swipeDownY
                    val elapsedMs = (event.eventTime - swipeDownAt).coerceAtLeast(1L)
                    val velocityX = dx * 1000f / elapsedMs
                    val all = session.all()
                    val index = all.indexOfFirst { it.id == previewId }
                    if (!busy && all.size >= 2 && index >= 0) {
                        val target = SwipeNavigator.targetIndex(index, all.size, dx, dy, swipeThresholdPx, velocityX)
                        if (target != index) {
                            previewId = all[target].id
                            refresh()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                else -> false
            }
        }

        // v0.4.0에서는 기본 위치(접힘)로 열려 하단 PDF·ZIP·카톡 버튼이 화면 밖으로 잘렸습니다.
        showSheet(dialog, expand = true) { exportSheetRefresh = null }
        refresh()
    }

    private data class SharePayload(val uris: ArrayList<Uri>, val isZip: Boolean)

    /**
     * 선택한 사진을 카카오톡 공유에 쓸 수 있게 주소 목록으로 준비합니다.
     * 사진이 모두 MediaStore 주소를 가지면 사진 여러 장으로, 하나라도 없으면 ZIP 하나로 묶어 보냅니다.
     */
    private fun prepareShare(shots: List<SessionShot>, stripGps: Boolean = true): SharePayload? {
        val uris = ArrayList<Uri>()
        for (shot in shots) {
            val shotAssets = assets[shot.id] ?: return null
            val uri = if (stripGps) {
                // v0.8.0 안심 공유: 위치정보(GPS EXIF)를 지운 사본을 만들어 공유합니다(원본 저장 사진은 그대로).
                val clean = ShareHelper.prepareShareBytes(shotAssets.stampedBytes, stripGps = true)
                ExportStore.writeShareFile(this, "LINCAM_share_${shot.id}.jpg") { out -> out.write(clean) }
            } else {
                shotAssets.stampedUri
                    ?: ExportStore.writeShareFile(this, "LINCAM_share_${shot.id}.jpg") { out ->
                        out.write(shotAssets.stampedBytes)
                    }
            }
            uris.add(uri ?: return buildZipSharePayload(shots, stripGps))
        }
        return SharePayload(uris, isZip = false)
    }

    private fun buildZipSharePayload(shots: List<SessionShot>, stripGps: Boolean = true): SharePayload? {
        val zone = ZoneId.systemDefault()
        val names = SessionExportPlan.zipPhotoNames(shots, zone)
        val entries = ArrayList<Pair<String, ByteArray>>()
        shots.forEachIndexed { index, shot ->
            val stamped = assets[shot.id]?.stampedBytes ?: return@forEachIndexed
            entries += names[index] to ShareHelper.prepareShareBytes(stamped, stripGps)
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

    // ------------------------------------------------------------------ v0.9.0 구글 로그인 · 드라이브 연동

    /** 자동 백업이 켜져 있고 로그인·대기열이 준비됐을 때만 조용히 동기화합니다(조건이 안 되면 아무 것도 안 함). */
    private fun maybeAutoSyncDrive() {
        if (driveSyncing) return
        val settings = DriveSettingsStore.load(prefs)
        if (!settings.autoBackup) return
        if (!DriveConfig.isConfigured()) return
        if (DriveConnectionStore.load(prefs) == null) return
        if (DriveSyncQueue.load(prefs).isEmpty()) return
        runDriveSync(manual = false) { outcome -> showDriveSyncOutcome(outcome, manual = false) }
    }

    /** 동기화를 작업 스레드에서 한 번 돌립니다. 끝나면 메인 스레드에서 [onDone]을 부릅니다. */
    private fun runDriveSync(manual: Boolean, onDone: ((DriveSyncOutcome) -> Unit)? = null) {
        if (driveSyncing) return
        driveSyncing = true
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                try {
                    DriveSyncCoordinator.sync(this@MainActivity, manual)
                } catch (_: Throwable) {
                    DriveSyncOutcome(remaining = DriveSyncQueue.totalCount(DriveSyncQueue.load(prefs)))
                }
            }
            driveSyncing = false
            onDone?.invoke(outcome)
        }
    }

    private fun showDriveSyncOutcome(outcome: DriveSyncOutcome, manual: Boolean) {
        val message: String? = when {
            outcome.skipped == DriveSyncSkip.NOT_CONFIGURED -> getString(R.string.drive_config_needed)
            outcome.skipped == DriveSyncSkip.DISCONNECTED -> getString(R.string.drive_sync_skipped_disconnected)
            outcome.skipped == DriveSyncSkip.OFFLINE -> getString(R.string.drive_sync_skipped_offline)
            outcome.skipped == DriveSyncSkip.WIFI_ONLY -> getString(R.string.drive_sync_skipped_wifi)
            outcome.skipped == DriveSyncSkip.AUTH_EXPIRED || outcome.authExpired -> getString(R.string.drive_sync_auth_expired)
            outcome.uploaded > 0 || outcome.failed > 0 -> getString(R.string.drive_sync_done, outcome.uploaded, outcome.failed)
            else -> null
        }
        if (message == null) return
        // 자동 동기화 때는 조용히 지나가고, 실제로 올라간 게 있을 때만 알립니다.
        if (manual || outcome.uploaded > 0) showSnack(message)
    }

    /** v0.9.0 구글 드라이브 연동 시트: 연결 상태·로그인/해제·저장 폴더·하위 정리·Wi-Fi 전용·자동 백업·대기열·지금 동기화. */
    private fun openDriveSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_drive, null)
        dialog.setContentView(view)

        val stateProvider: () -> DriveSheetState = {
            val settings = DriveSettingsStore.load(prefs)
            val queue = DriveSyncQueue.load(prefs)
            val connection = DriveConnectionStore.load(prefs)
            val lastFailed = queue.filter { !it.lastError.isNullOrBlank() }.maxByOrNull { it.attempts }
            DriveSheetState(
                configured = DriveConfig.isConfigured(),
                connected = connection != null,
                accountEmail = connection?.accountEmail,
                settings = settings,
                waitingCount = DriveSyncQueue.waitingCount(queue),
                failedCount = DriveSyncQueue.failedCount(queue),
                folders = driveFolders,
                syncing = driveSyncing,
                lastError = lastFailed?.lastError
            )
        }

        lateinit var pickFolder: (DriveFolder) -> Unit
        fun refreshSheet() {
            DriveSheetUi.render(view, stateProvider(), language, System.currentTimeMillis(), pickFolder)
        }
        pickFolder = { folder ->
            val current = DriveSettingsStore.load(prefs)
            DriveSettingsStore.save(prefs, current.withFolder(folder))
            refreshSheet()
            showSnack(getString(R.string.drive_folder_selected, folder.name))
        }
        driveSheetRefresh = { refreshSheet() }

        DriveSheetUi.bind(
            view = view,
            language = language,
            stateProvider = stateProvider,
            onSignIn = {
                if (!DriveConfig.isConfigured()) {
                    showSnack(getString(R.string.drive_config_needed))
                } else if (!GoogleSignInFlow.start(this)) {
                    showSnack(getString(R.string.intro_sign_in_launch_failed))
                }
            },
            onDisconnect = {
                DriveConnectionStore.clear(prefs)
                DriveSubfolderCache.clear(prefs)
                driveFolders = emptyList()
                refreshSheet()
                showSnack(getString(R.string.drive_disconnected_snack))
            },
            onPickFolder = pickFolder,
            onRequestNewFolder = { promptNewDriveFolder(dialog) { refreshSheet() } },
            onRefreshFolders = { fetchDriveFolders { refreshSheet() } },
            onSettings = { updated ->
                DriveSettingsStore.save(prefs, updated)
                refreshSheet()
            },
            onSyncNow = {
                when {
                    !DriveConfig.isConfigured() -> showSnack(getString(R.string.drive_config_needed))
                    DriveConnectionStore.load(prefs) == null -> showSnack(getString(R.string.drive_sync_skipped_disconnected))
                    driveSyncing -> Unit
                    else -> {
                        driveSyncing = true
                        refreshSheet()
                        runDriveSync(manual = true) { outcome ->
                            refreshSheet()
                            showDriveSyncOutcome(outcome, manual = true)
                        }
                    }
                }
            },
            onClose = { dialog.dismiss() }
        )
        dialog.setOnDismissListener {
            if (driveSheetRefresh != null) driveSheetRefresh = null
        }
        showSheet(dialog)
        // 로그인이 되어 있으면 앱이 만든 드라이브 폴더 목록을 불러옵니다.
        if (DriveConfig.isConfigured() && DriveConnectionStore.load(prefs) != null) {
            fetchDriveFolders { refreshSheet() }
        }
    }

    /** 앱이 만든 드라이브 폴더 목록을 불러와 [driveFolders]에 담습니다(실패하면 조용히 기존 목록 유지). */
    private fun fetchDriveFolders(onDone: () -> Unit) {
        val stored = DriveConnectionStore.load(prefs) ?: return
        lifecycleScope.launch {
            val folders = withContext(Dispatchers.IO) {
                try {
                    val connection = GoogleAuthManager().refreshIfNeeded(prefs, stored) ?: return@withContext null
                    GoogleDriveRestClient().listFolders(connection.accessToken)
                } catch (_: Throwable) {
                    null
                }
            }
            if (folders != null) {
                driveFolders = folders
                onDone()
            }
        }
    }

    /** 새 드라이브 폴더 이름을 입력받아 바로 만듭니다(drive.file 범위 — 앱이 만든 폴더만 보입니다). */
    private fun promptNewDriveFolder(sheetDialog: BottomSheetDialog, onCreated: () -> Unit) {
        if (DriveConnectionStore.load(prefs) == null) {
            showSnack(getString(R.string.drive_sync_skipped_disconnected))
            return
        }
        val input = EditText(this).apply {
            hint = getString(R.string.drive_folder_new_hint)
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            maxLines = 1
            setSingleLine(true)
            setPadding(48, 36, 48, 36)
        }
        val container = FrameLayout(this).apply { addView(input) }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.drive_folder_new_title)
            .setMessage(R.string.drive_folder_new_caption)
            .setView(container)
            .setPositiveButton(R.string.drive_folder_new_ok) { _, _ ->
                val name = DriveFolderPolicy.sanitizeFolderName(input.text?.toString())
                if (name == null) {
                    showSnack(getString(R.string.drive_folder_new_invalid))
                    return@setPositiveButton
                }
                createDriveFolder(name, sheetDialog, onCreated)
            }
            .setNegativeButton(R.string.drive_folder_new_cancel, null)
            .show()
    }

    private fun createDriveFolder(name: String, sheetDialog: BottomSheetDialog, onCreated: () -> Unit) {
        val stored = DriveConnectionStore.load(prefs) ?: return
        val settings = DriveSettingsStore.load(prefs)
        lifecycleScope.launch {
            val created = withContext(Dispatchers.IO) {
                try {
                    val connection = GoogleAuthManager().refreshIfNeeded(prefs, stored) ?: return@withContext null
                    val client = GoogleDriveRestClient()
                    val id = client.createFolder(connection.accessToken, name, settings.folderId) ?: return@withContext null
                    id
                } catch (_: DriveApiException) {
                    null
                } catch (_: Throwable) {
                    null
                }
            }
            if (created == null) {
                showSnack(getString(R.string.drive_folder_create_failed))
                return@launch
            }
            val folder = DriveFolder(created, name)
            driveFolders = driveFolders.filterNot { it.id == created } + folder
            DriveSettingsStore.save(prefs, DriveSettingsStore.load(prefs).withFolder(folder))
            if (sheetDialog.isShowing) onCreated()
            showSnack(getString(R.string.drive_folder_created, name))
        }
    }
}
