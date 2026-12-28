package com.brinworks.logiscam

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.Image
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.ArFailureHint
import com.brinworks.logiscam.core.ArMeasure
import com.brinworks.logiscam.core.ArTrackStatus
import com.brinworks.logiscam.core.ArTrackingPhase
import com.brinworks.logiscam.core.ArTrackingPolicy
import com.brinworks.logiscam.core.ClockReading
import com.brinworks.logiscam.core.ExportPlan
import com.brinworks.logiscam.core.Vec3
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.ui.ArMeasureView
import com.brinworks.logiscam.ui.ArOverlayPainter
import com.brinworks.logiscam.util.AndroidCaptureClock
import com.brinworks.logiscam.util.ArBackgroundRenderer
import com.brinworks.logiscam.util.ArSnapshot
import com.brinworks.logiscam.util.LocaleHelper
import com.brinworks.logiscam.util.PhotoStore
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.NotYetAvailableException
import com.google.ar.core.exceptions.UnavailableApkTooOldException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import com.google.ar.core.exceptions.UnavailableSdkTooOldException
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * ARCore로 실시간 AR 줄자를 재는 화면입니다.
 *
 * - 지원 기기: 카메라 영상 위에 평면 점·조준점을 띄우고, 화면을 누르면 A점을, 다시 누르면 B점을 찍어
 *   cm/mm 길이를 고정합니다. 여러 구간·되돌리기·지우기·측정 사진 저장(측정선 굽기)을 지원합니다.
 * - 미지원 기기(또는 ARCore 설치를 거절한 경우): 안내를 띄우고 한 번에 `사진 측정` 모드로 돌아갑니다.
 *
 * v0.4.3 AR 오류 원인 점검에서 고친 것:
 * 1. 세션이 살아 있는 채로 화면을 벗어났다 돌아오면 `glView.onResume()`이 빠져 프레임이 멈추던 문제
 * 2. 세션 직후의 정상 초기화(PAUSED)에도 곧바로 `추적이 잠시 끊겼습니다` 카드를 띄우던 문제 →
 *    유예 시간([ArTrackingPolicy.WARMUP_GRACE_MS] / [ArTrackingPolicy.LOST_GRACE_MS]) + 추적 실패 사유별 안내
 * 3. `Session.update()` 예외를 조용히 삼키던 문제 → 원인 코드와 함께 카드로 안내
 * 4. `setDisplayGeometry`에 회전값 0~3을 그대로 넘기던 문제 → 0/90/180/270 각도로 변환
 * 5. ARCore 설치를 취소하고 돌아오면 "확인 중"에서 멈추던 문제 → 안내 카드 + `다시 시도`
 * 6. 일시 오류 한 번으로 영구히 재시도가 막히던 문제 → 일시 오류는 `다시 시도` 버튼으로 재시도
 * 7. 오류 카드에 기술 코드(+앱 버전)를 표시해 캡처 한 장으로 원인이 특정되게 함
 *
 * ARCore 호출은 GL 스레드에서만 하고, 화면 갱신은 runOnUiThread로 넘깁니다.
 */
class ARMeasureActivity : AppCompatActivity() {

    companion object {
        /** ARCore를 쓸 수 없어 사진 측정 모드로 전환해 달라는 결과 코드입니다. */
        const val RESULT_SWITCH_TO_PHOTO = RESULT_FIRST_USER + 1

        private const val TAG = "ARMeasureActivity"

        /** 카메라를 다른 앱(CameraX)이 놓아줄 때까지 세션 resume을 다시 시도하는 횟수와 간격입니다. */
        private const val MAX_RESUME_RETRIES = 6
        private const val RESUME_RETRY_DELAY_MS = 250L
    }

    private lateinit var glView: GLSurfaceView
    private lateinit var overlay: ArMeasureView
    private lateinit var tvArLiveLength: TextView
    private lateinit var tvArLiveSub: TextView
    private lateinit var tvArStatus: TextView
    private lateinit var btnArFallbackPhoto: TextView
    // v0.4.0 레이아웃부터 되돌리기·지우기·측정 사진 저장은 TextView가 아니라 FrameLayout(아이콘 + 라벨)입니다.
    // TextView로 findViewById하면 ClassCastException으로 앱이 죽습니다(v0.4.0 AR 진입 크래시의 원인).
    private lateinit var btnArUndo: View
    private lateinit var btnArClear: View
    private lateinit var btnArSnapshot: View
    private lateinit var btnArBack: View
    private lateinit var btnArHelp: View
    private lateinit var arStateCard: View
    private lateinit var tvArStateTitle: TextView
    private lateinit var tvArStateDesc: TextView
    private lateinit var tvArStateCode: TextView
    private lateinit var btnArStateRetry: TextView
    private lateinit var arUnsupportedPanel: View
    private lateinit var tvArUnsupportedTitle: TextView
    private lateinit var tvArUnsupportedBody: TextView
    private lateinit var tvArUnsupportedCode: TextView
    private lateinit var btnArToPhoto: TextView
    private lateinit var btnArUnsupportedClose: TextView
    private lateinit var btnArRetry: TextView

    private val language: AppLanguage
        get() = AppLanguage.fromTag(resources.configuration.locales[0].language) ?: AppLanguage.KOREAN

    // --- ARCore 상태 ---
    private var session: Session? = null
    private var renderer: ArBackgroundRenderer? = null
    private val availabilityHandler = Handler(Looper.getMainLooper())
    private var availabilityChecks = 0
    private var arInstallRequested = false
    /** 영구 미지원·거절 등으로 onResume 자동 재시도를 멈춥니다. `다시 시도` 버튼은 이 값을 풉니다. */
    private var autoRetryBlocked = false
    private var unsupportedShown = false
    private var resumeRetryAttempts = 0

    @Volatile private var sessionResumed = false
    @Volatile private var surfaceWidth = 0
    @Volatile private var surfaceHeight = 0

    // --- 추적 상태 카드 정책(UI 스레드에서만 갱신) ---
    private var hasTrackedOnce = false
    private var resumeAtMs = 0L
    private var lastTrackingAtMs = 0L

    // --- 측정 모델(전부 GL 스레드에서만 고칩니다) ---
    private val viewMatrix = FloatArray(16)
    private val projectionMatrix = FloatArray(16)
    private val viewProjection = FloatArray(16)
    private val segments = ArrayList<Pair<Anchor, Anchor>>()
    private var pendingAnchor: Anchor? = null
    private var centerHitWorld: Vec3? = null
    private var dots: List<Vec3> = emptyList()
    private var lastLockedMm: Double? = null
    private var frameCounter = 0

    // --- UI 스레드 → GL 스레드 요청 ---
    @Volatile private var tapX = Float.NaN
    @Volatile private var tapY = Float.NaN
    @Volatile private var undoRequested = false
    @Volatile private var clearRequested = false
    @Volatile private var snapshotRequested = false
    @Volatile private var snapshotInFlight = false
    @Volatile private var snapshotClock: ClockReading? = null
    @Volatile private var frameFailureReported = false
    @Volatile private var frameErrorCode: String? = null

    // --- 최신 화면 상태(UI 스레드가 버튼 활성화에 씀) ---
    private var hasPending = false
    private var segmentCount = 0
    private var lastReadoutLength: Double? = null

    private val cameraPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            autoRetryBlocked = false
            hideUnsupported()
            checkArCoreAvailability()
        } else {
            tvArStatus.text = getString(R.string.ar_permission_needed)
            showUnsupported(
                getString(R.string.camera_perm_title),
                getString(R.string.ar_permission_needed),
                code = "Permission:CAMERA",
                transient = true
            )
        }
    }

    private val storagePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            requestSnapshot()
        } else {
            Toast.makeText(this, R.string.ar_snapshot_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestSnapshot() {
        if (snapshotInFlight) return
        snapshotClock = try { AndroidCaptureClock.read(this) } catch (_: RuntimeException) { null }
        snapshotRequested = true
        Toast.makeText(this, R.string.sheet_exporting, Toast.LENGTH_SHORT).show()
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 화면을 준비하다 실패해도 앱 프로세스가 죽지 않게, 사진 측정 모드로 돌려보냅니다.
        try {
            initArScreen()
        } catch (error: Throwable) {
            Log.e(TAG, "AR 화면 초기화 실패 — 사진 측정으로 전환", error)
            switchToPhotoMeasure()
        }
    }

    private fun initArScreen() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_ar_measure)

        glView = findViewById(R.id.arSurface)
        overlay = findViewById(R.id.arOverlay)
        tvArLiveLength = findViewById(R.id.tvArLiveLength)
        tvArLiveSub = findViewById(R.id.tvArLiveSub)
        tvArStatus = findViewById(R.id.tvArStatus)
        btnArFallbackPhoto = findViewById(R.id.btnArFallbackPhoto)
        btnArUndo = findViewById(R.id.btnArUndo)
        btnArClear = findViewById(R.id.btnArClear)
        btnArSnapshot = findViewById(R.id.btnArSnapshot)
        btnArBack = findViewById(R.id.btnArBack)
        btnArHelp = findViewById(R.id.btnArHelp)
        arStateCard = findViewById(R.id.arStateCard)
        tvArStateTitle = findViewById(R.id.tvArStateTitle)
        tvArStateDesc = findViewById(R.id.tvArStateDesc)
        tvArStateCode = findViewById(R.id.tvArStateCode)
        btnArStateRetry = findViewById(R.id.btnArStateRetry)
        arUnsupportedPanel = findViewById(R.id.arUnsupportedPanel)
        tvArUnsupportedTitle = findViewById(R.id.tvArUnsupportedTitle)
        tvArUnsupportedBody = findViewById(R.id.tvArUnsupportedBody)
        tvArUnsupportedCode = findViewById(R.id.tvArUnsupportedCode)
        btnArToPhoto = findViewById(R.id.btnArToPhoto)
        btnArUnsupportedClose = findViewById(R.id.btnArUnsupportedClose)
        btnArRetry = findViewById(R.id.btnArRetry)

        btnArBack.setOnClickListener { finish() }
        btnArHelp.setOnClickListener { showHelpSheet() }
        btnArUndo.setOnClickListener {
            if (!hasPending && segmentCount == 0) {
                Toast.makeText(this, R.string.ar_undo_empty, Toast.LENGTH_SHORT).show()
            } else {
                undoRequested = true
            }
        }
        btnArClear.setOnClickListener { clearRequested = true }
        btnArSnapshot.setOnClickListener {
            if (segmentCount == 0 && !hasPending) {
                Toast.makeText(this, R.string.ar_hint_idle, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (snapshotInFlight) return@setOnClickListener
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
            ) {
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                return@setOnClickListener
            }
            requestSnapshot()
        }
        btnArToPhoto.setOnClickListener { switchToPhotoMeasure() }
        btnArFallbackPhoto.setOnClickListener { switchToPhotoMeasure() }
        btnArUnsupportedClose.setOnClickListener { finish() }
        btnArRetry.setOnClickListener { retryAr() }
        btnArStateRetry.setOnClickListener { retryAr() }

        overlay.setOnTouchListener(object : View.OnTouchListener {
            private var downX = 0f
            private var downY = 0f
            override fun onTouch(v: View?, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.x
                        downY = event.y
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        val dx = event.x - downX
                        val dy = event.y - downY
                        if (dx * dx + dy * dy < 24f * 24f * resources.displayMetrics.density * resources.displayMetrics.density) {
                            tapX = event.x
                            tapY = event.y
                        }
                        return true
                    }
                }
                return false
            }
        })
        setButtonsEnabled(false)
    }

    override fun onResume() {
        super.onResume()
        if (autoRetryBlocked) return
        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                hideUnsupported()
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                return
            }
            hideUnsupported()
            if (session != null) {
                resumeSession()
            } else {
                availabilityChecks = 0
                checkArCoreAvailability()
            }
        } catch (error: Throwable) {
            // ARCore 확인·세션 시작에서 예기치 못한 예외가 나도 앱이 죽지 않게 안내 카드를 띄웁니다.
            Log.e(TAG, "AR 세션 시작 실패", error)
            showUnsupported(
                getString(R.string.ar_session_error_title),
                getString(R.string.ar_session_failed),
                code = ArTrackingPolicy.errorCode(error),
                transient = true
            )
        }
    }

    override fun onPause() {
        availabilityHandler.removeCallbacksAndMessages(null)
        sessionResumed = false
        if (::glView.isInitialized && renderer != null) {
            try { glView.onPause() } catch (_: Throwable) { }
        }
        try { session?.pause() } catch (_: Throwable) { }
        super.onPause()
    }

    override fun onDestroy() {
        detachAll()
        try { session?.close() } catch (_: Throwable) { }
        session = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ ARCore 준비

    private fun checkArCoreAvailability() {
        val availability = try {
            ArCoreApk.getInstance().checkAvailability(this)
        } catch (error: Throwable) {
            showUnsupported(
                getString(R.string.ar_session_error_title),
                getString(R.string.ar_session_failed),
                code = "ArCoreApk.checkAvailability:" + ArTrackingPolicy.errorCode(error),
                transient = true
            )
            return
        }
        when (availability) {
            ArCoreApk.Availability.SUPPORTED_INSTALLED -> openSession()
            ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED,
            ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD -> {
                if (arInstallRequested) {
                    // 설치 안내 화면(Play 스토어)에 갔다가 설치 없이 돌아온 경우입니다.
                    // 예전에는 requestInstall(this, false)가 INSTALL_REQUESTED만 돌려주고 "확인 중"에서 멈췄습니다.
                    showUnsupported(
                        getString(R.string.ar_install_needed_title),
                        getString(R.string.ar_install_needed_body),
                        code = "ArCoreApk:$availability",
                        transient = true
                    )
                } else {
                    requestArInstall()
                }
            }
            ArCoreApk.Availability.UNKNOWN_CHECKING -> {
                tvArStatus.text = getString(R.string.ar_checking)
                if (availabilityChecks++ < 12) {
                    availabilityHandler.postDelayed({ checkArCoreAvailability() }, 250)
                } else {
                    showUnsupported(
                        getString(R.string.ar_check_timeout_title),
                        getString(R.string.ar_check_timeout_body),
                        code = "ArCoreApk:UNKNOWN_CHECKING(timeout)",
                        transient = true
                    )
                }
            }
            ArCoreApk.Availability.UNKNOWN_TIMED_OUT,
            ArCoreApk.Availability.UNKNOWN_ERROR -> showUnsupported(
                getString(R.string.ar_check_timeout_title),
                getString(R.string.ar_check_timeout_body),
                code = "ArCoreApk:$availability",
                transient = true
            )
            ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE -> showUnsupported(
                getString(R.string.ar_unsupported_title),
                getString(R.string.ar_unsupported_body),
                code = "ArCoreApk:UNSUPPORTED_DEVICE_NOT_CAPABLE",
                transient = false
            )
            else -> showUnsupported(
                getString(R.string.ar_unsupported_title),
                getString(R.string.ar_unsupported_body),
                code = "ArCoreApk:$availability",
                transient = false
            )
        }
    }

    private fun requestArInstall() {
        try {
            when (ArCoreApk.getInstance().requestInstall(this, true)) {
                ArCoreApk.InstallStatus.INSTALLED -> {
                    arInstallRequested = true
                    openSession()
                }
                ArCoreApk.InstallStatus.INSTALL_REQUESTED -> {
                    arInstallRequested = true
                    tvArStatus.text = getString(R.string.ar_install_guide)
                }
            }
        } catch (error: UnavailableUserDeclinedInstallationException) {
            showUnsupported(
                getString(R.string.ar_install_needed_title),
                getString(R.string.ar_install_declined),
                code = ArTrackingPolicy.errorCode(error),
                transient = true
            )
        } catch (error: UnavailableDeviceNotCompatibleException) {
            showUnsupported(
                getString(R.string.ar_unsupported_title),
                getString(R.string.ar_unsupported_body),
                code = ArTrackingPolicy.errorCode(error),
                transient = false
            )
        } catch (error: Throwable) {
            showUnsupported(
                getString(R.string.ar_install_needed_title),
                getString(R.string.ar_unsupported_body),
                code = ArTrackingPolicy.errorCode(error),
                transient = true
            )
        }
    }

    private fun openSession() {
        if (session != null) {
            resumeSession()
            return
        }
        val created = try {
            Session(this)
        } catch (error: Throwable) {
            handleSessionFailure(error)
            return
        }
        try {
            created.configure(Config(created).apply {
                planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                focusMode = Config.FocusMode.AUTO
                lightEstimationMode = Config.LightEstimationMode.AMBIENT_INTENSITY
            })
        } catch (_: Throwable) {
            // 세로 평면(VERTICAL)을 지원하지 않는 기기는 가로 평면만으로 다시 설정합니다.
            try {
                created.configure(Config(created).apply {
                    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL
                    focusMode = Config.FocusMode.AUTO
                    lightEstimationMode = Config.LightEstimationMode.AMBIENT_INTENSITY
                })
            } catch (_: Throwable) {
                // 기본 설정으로도 계속 진행합니다.
            }
        }
        session = created
        val existing = renderer
        if (existing == null) {
            val bg = ArBackgroundRenderer { onFrameForBackground() }
            bg.onTextureReady = { textureId ->
                try { session?.setCameraTextureName(textureId) } catch (_: Throwable) { }
            }
            renderer = bg
            glView.setEGLContextClientVersion(2)
            glView.setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            glView.preserveEGLContextOnPause = true
            glView.setRenderer(bg)
            glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        } else {
            // `다시 시도`로 세션만 새로 만들면 GLSurfaceView.setRenderer를 다시 부를 수 없어(GLSurfaceView가 예외)
            // 이미 만든 텍스처 번호를 새 세션에 다시 붙입니다.
            val textureId = existing.currentTextureId()
            if (textureId >= 0) {
                try { created.setCameraTextureName(textureId) } catch (_: Throwable) { }
            }
        }
        if (::glView.isInitialized) glView.onResume()
        resumeSession()
    }

    private fun resumeSession() {
        val s = session ?: return
        try {
            s.resume()
            sessionResumed = true
            availabilityChecks = 0
            resumeRetryAttempts = 0
            autoRetryBlocked = false
            unsupportedShown = false
            arUnsupportedPanel.visibility = View.GONE
            hasTrackedOnce = false
            resumeAtMs = SystemClock.elapsedRealtime()
            lastTrackingAtMs = resumeAtMs
            frameFailureReported = false
            frameErrorCode = null
            // v0.4.3: onPause에서 glView.onPause()를 불렀으므로 여기서 반드시 다시 켜야 프레임이 흐릅니다.
            if (::glView.isInitialized && renderer != null) glView.onResume()
            tvArStatus.text = getString(R.string.ar_status_warmup)
            tvArStatus.visibility = View.VISIBLE
        } catch (_: CameraNotAvailableException) {
            sessionResumed = false
            // MainActivity의 CameraX가 카메라를 놓아주는 데 잠깐 걸릴 수 있어 조금 기다렸다가 다시 시도합니다.
            if (resumeRetryAttempts < MAX_RESUME_RETRIES && !isFinishing) {
                resumeRetryAttempts++
                tvArStatus.text = getString(R.string.ar_checking)
                availabilityHandler.postDelayed({
                    if (!isFinishing && !sessionResumed) resumeSession()
                }, RESUME_RETRY_DELAY_MS)
            } else {
                resumeRetryAttempts = 0
                showUnsupported(
                    getString(R.string.ar_camera_busy_title),
                    getString(R.string.ar_camera_unavailable),
                    code = "CameraNotAvailableException",
                    transient = true
                )
            }
        } catch (error: Throwable) {
            sessionResumed = false
            Log.e(TAG, "AR 세션 resume 실패", error)
            showUnsupported(
                getString(R.string.ar_session_error_title),
                getString(R.string.ar_session_failed),
                code = ArTrackingPolicy.errorCode(error),
                transient = true
            )
        }
    }

    private fun handleSessionFailure(error: Throwable) {
        Log.e(TAG, "AR 세션 생성 실패", error)
        val code = ArTrackingPolicy.errorCode(error)
        when (error) {
            is UnavailableArcoreNotInstalledException -> showUnsupported(
                getString(R.string.ar_install_needed_title),
                getString(R.string.ar_install_needed_body),
                code = code,
                transient = true
            )
            is UnavailableApkTooOldException,
            is UnavailableSdkTooOldException -> showUnsupported(
                getString(R.string.ar_update_needed_title),
                getString(R.string.ar_update_needed_body),
                code = code,
                transient = true
            )
            is UnavailableDeviceNotCompatibleException -> showUnsupported(
                getString(R.string.ar_unsupported_title),
                getString(R.string.ar_unsupported_body),
                code = code,
                transient = false
            )
            else -> showUnsupported(
                getString(R.string.ar_session_error_title),
                getString(R.string.ar_session_failed),
                code = code,
                transient = true
            )
        }
    }

    /**
     * 오류·미지원 안내 카드를 띄웁니다.
     * - [transient]가 true면 일시 오류로 보고 `다시 시도` 버튼을 함께 보여 줍니다(자동 재시도는 멈춤).
     * - [code]는 카드 맨 아래 작은 기술 코드로 표시됩니다(앱 버전 포함).
     */
    internal fun showUnsupported(title: String, body: String, code: String, transient: Boolean) {
        unsupportedShown = true
        sessionResumed = false
        // 카드가 떠 있는 동안은 onResume 자동 재시도로 같은 실패를 반복하지 않습니다.
        // 사용자가 `다시 시도`(btnArRetry)를 누르면 이 값이 풀립니다.
        autoRetryBlocked = true
        tvArUnsupportedTitle.text = title
        tvArUnsupportedBody.text = body
        tvArUnsupportedCode.text = errorCodeLine(code)
        tvArUnsupportedCode.visibility = if (code.isBlank()) View.GONE else View.VISIBLE
        btnArRetry.visibility = if (transient) View.VISIBLE else View.GONE
        arUnsupportedPanel.visibility = View.VISIBLE
    }

    private fun hideUnsupported() {
        unsupportedShown = false
        if (::arUnsupportedPanel.isInitialized) arUnsupportedPanel.visibility = View.GONE
    }

    /** `다시 시도` 버튼: 일시 오류 상태를 풀고 처음부터 다시 세션을 준비합니다. */
    private fun retryAr() {
        availabilityHandler.removeCallbacksAndMessages(null)
        autoRetryBlocked = false
        arInstallRequested = false
        resumeRetryAttempts = 0
        unsupportedShown = false
        frameFailureReported = false
        frameErrorCode = null
        hasTrackedOnce = false
        if (::arUnsupportedPanel.isInitialized) arUnsupportedPanel.visibility = View.GONE
        if (::arStateCard.isInitialized) {
            arStateCard.visibility = View.GONE
            btnArStateRetry.visibility = View.GONE
        }
        if (!hasCameraPermission()) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        if (session != null) {
            if (sessionResumed) {
                // 프레임 오류로 멈춘 세션은 닫고 새 세션을 엽니다(GLSurfaceView.setRenderer 재호출 금지 → renderer 재사용).
                sessionResumed = false
                try { glView.onPause() } catch (_: Throwable) { }
                try { session?.pause() } catch (_: Throwable) { }
                try { session?.close() } catch (_: Throwable) { }
                session = null
            }
        }
        if (session != null) {
            resumeSession()
        } else {
            availabilityChecks = 0
            checkArCoreAvailability()
        }
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** `원인 코드: XxxException · v0.4.3(9)` — 캡처 한 장으로 원인과 설치 버전을 함께 확인합니다. */
    private fun errorCodeLine(code: String): String {
        if (code.isBlank()) return ""
        var versionName = "?"
        var versionCode = 0L
        try {
            val info = packageManager.getPackageInfo(packageName, 0)
            versionName = info.versionName ?: "?"
            versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION") info.versionCode.toLong()
            }
        } catch (_: Throwable) {
        }
        return getString(R.string.ar_error_code, code, versionName, versionCode)
    }

    private fun switchToPhotoMeasure() {
        setResult(RESULT_SWITCH_TO_PHOTO)
        finish()
    }

    // ------------------------------------------------------------------ GL 스레드: 프레임 처리

    /** GL 스레드에서 불립니다. 프레임 처리 중 예외가 나도 앱이 죽지 않게 감싸고, 원인 코드와 함께 상태 카드에 안내합니다. */
    private fun onFrameForBackground(): Frame? = try {
        frameForBackground()
    } catch (error: Throwable) {
        reportFrameFailure(error)
        null
    }

    private fun reportFrameFailure(error: Throwable) {
        val code = "update():" + ArTrackingPolicy.errorCode(error)
        if (frameFailureReported && frameErrorCode == code) return
        frameFailureReported = true
        frameErrorCode = code
        Log.e(TAG, "AR 프레임 처리 실패 ($code)", error)
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            try {
                // 추적을 이어 갈 수 없을 때: 중앙 상태 카드(원인 코드 + 사진 측정으로 전환 버튼)를 띄웁니다.
                tvArStateTitle.setText(R.string.ar_state_error_title)
                tvArStateDesc.setText(R.string.ar_session_failed)
                tvArStateCode.text = errorCodeLine(code)
                tvArStateCode.visibility = View.VISIBLE
                btnArStateRetry.visibility = View.VISIBLE
                arStateCard.visibility = View.VISIBLE
                tvArStatus.visibility = View.GONE
            } catch (_: Throwable) {
            }
        }
    }

    private fun frameForBackground(): Frame? {
        val s = session ?: return null
        if (!sessionResumed) return null
        val w = overlay.width
        val h = overlay.height
        // 화면 크기를 알기 전(첫 레이아웃 전)에는 ARCore update()를 부르지 않습니다(display geometry 미설정 예외 방지).
        if (w <= 0 || h <= 0) return null
        if (w != surfaceWidth || h != surfaceHeight) {
            surfaceWidth = w
            surfaceHeight = h
            // ARCore setDisplayGeometry는 회전 "각도"(0/90/180/270)를 요구합니다. Surface.ROTATION_*(0~3)을 그대로
            // 넘기면 90° 이상에서 IllegalArgumentException이 나고(여기서 조용히 무시됨) 화면 비율이 어긋납니다.
            try { s.setDisplayGeometry(ArTrackingPolicy.rotationDegrees(displayRotation()), w, h) } catch (_: Throwable) { }
        }
        // Session.update() 예외(예: CameraNotAvailableException)를 예전에는 조용히 삼켰습니다.
        // 이제 onFrameForBackground의 catch로 올려 원인 코드와 함께 안내 카드를 띄웁니다.
        val frame = s.update()
        val camera = frame.camera
        val tracking = camera.trackingState
        val failureReason = try { camera.trackingFailureReason?.name } catch (_: Throwable) { null }
        if (tracking != TrackingState.TRACKING) {
            centerHitWorld = null
            publishState(tracking, false, failureReason)
            return frame
        }
        camera.getViewMatrix(viewMatrix, 0)
        camera.getProjectionMatrix(projectionMatrix, 0, 0.1f, 100f)
        Matrix.multiplyMM(viewProjection, 0, projectionMatrix, 0, viewMatrix, 0)

        val cx = w / 2f
        val cy = h / 2f
        val centerHit = if (w > 0 && h > 0) hitTestPlane(frame, cx, cy) else null
        centerHitWorld = centerHit?.let { poseVec(it.hitPose) }

        processRequests(frame)
        refreshDots(frame)

        publishState(tracking, centerHitWorld != null, failureReason)
        return frame
    }

    private fun processRequests(frame: Frame) {
        if (clearRequested) {
            clearRequested = false
            detachAll()
        }
        if (undoRequested) {
            undoRequested = false
            undoLast()
        }
        val tx = tapX
        val ty = tapY
        if (!tx.isNaN() && !ty.isNaN()) {
            tapX = Float.NaN
            tapY = Float.NaN
            val hit = hitTestPlane(frame, tx, ty) ?: hitTestPlane(frame, surfaceWidth / 2f, surfaceHeight / 2f)
            if (hit != null) placePoint(hit.hitPose)
        }
        if (snapshotRequested && !snapshotInFlight) trySnapshot(frame)
    }

    private fun placePoint(pose: Pose) {
        val anchor = try { session?.createAnchor(pose) ?: poseAnchorFallback(pose) } catch (_: Throwable) { poseAnchorFallback(pose) }
        if (anchor == null) return
        val pending = pendingAnchor
        if (pending == null) {
            pendingAnchor = anchor
            return
        }
        val mm = ArMeasure.distanceMm(poseVec(pending.pose), poseVec(anchor.pose))
        if (ArMeasure.isValidSegment(mm)) {
            segments.add(pending to anchor)
            pendingAnchor = null
            lastLockedMm = mm
        } else {
            // 너무 가까운 두 번째 점은 무시하고 A점을 그대로 둡니다.
            try { anchor.detach() } catch (_: Throwable) { }
        }
    }

    /** anchor를 만들지 못한 예외 상황에서만 쓰는 안전한 대체입니다. */
    private fun poseAnchorFallback(pose: Pose): Anchor? = try {
        session?.createAnchor(pose)
    } catch (_: Throwable) {
        null
    }

    private fun undoLast() {
        val pending = pendingAnchor
        if (pending != null) {
            try { pending.detach() } catch (_: Throwable) { }
            pendingAnchor = null
            return
        }
        if (segments.isNotEmpty()) {
            val last = segments.removeAt(segments.lastIndex)
            try { last.first.detach() } catch (_: Throwable) { }
            try { last.second.detach() } catch (_: Throwable) { }
            lastLockedMm = segments.lastOrNull()?.let { safeLength(it) }
        }
    }

    private fun detachAll() {
        segments.forEach {
            try { it.first.detach() } catch (_: Throwable) { }
            try { it.second.detach() } catch (_: Throwable) { }
        }
        segments.clear()
        try { pendingAnchor?.detach() } catch (_: Throwable) { }
        pendingAnchor = null
        lastLockedMm = null
    }

    private fun refreshDots(frame: Frame) {
        frameCounter++
        if (frameCounter % 4 != 0 || surfaceWidth <= 0 || surfaceHeight <= 0) return
        val found = ArrayList<Vec3>(16)
        for (gy in 1..4) {
            for (gx in 1..4) {
                val x = surfaceWidth * gx / 5f
                val y = surfaceHeight * gy / 5f
                val hit = hitTestPlane(frame, x, y) ?: continue
                found += poseVec(hit.hitPose)
            }
        }
        dots = found
    }

    private fun hitTestPlane(frame: Frame, x: Float, y: Float): HitResult? {
        val hits = try { frame.hitTest(x, y) } catch (_: Throwable) { return null }
        for (hit in hits) {
            val trackable = hit.trackable
            if (trackable is Plane && trackable.isPoseInPolygon(hit.hitPose)) return hit
        }
        return hits.firstOrNull { it.trackable is Plane }
    }

    private fun safeLength(pair: Pair<Anchor, Anchor>): Double? = try {
        ArMeasure.distanceMm(poseVec(pair.first.pose), poseVec(pair.second.pose))
    } catch (_: Throwable) {
        null
    }

    private fun poseVec(pose: Pose): Vec3 = Vec3(pose.tx(), pose.ty(), pose.tz())

    private fun segmentWorlds(): List<Pair<Vec3, Vec3>> {
        val out = ArrayList<Pair<Vec3, Vec3>>(segments.size)
        for (pair in segments) {
            try {
                out += poseVec(pair.first.pose) to poseVec(pair.second.pose)
            } catch (_: Throwable) {
                // 추적이 잃어진 앵커는 잠시 그리지 않습니다.
            }
        }
        return out
    }

    private fun publishState(tracking: TrackingState, hasHit: Boolean, failureReason: String?) {
        val matrixCopy = viewProjection.copyOf()
        val segmentWorlds = segmentWorlds()
        val pendingWorld = try { pendingAnchor?.let { poseVec(it.pose) } } catch (_: Throwable) { null }
        val previewWorld = if (pendingWorld != null && hasHit) centerHitWorld else null
        val hitWorld = centerHitWorld
        val dotsCopy = dots
        val lengths = segmentWorlds.map { ArMeasure.distanceMm(it.first, it.second) }
        val total = ArMeasure.totalMm(lengths)
        val liveMm = if (pendingWorld != null && previewWorld != null) {
            ArMeasure.distanceMm(pendingWorld, previewWorld)
        } else null
        val lastLength = lengths.lastOrNull() ?: lastLockedMm

        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            try {
                overlay.update(
                    viewProjection = matrixCopy,
                    segments = segmentWorlds,
                    pendingA = pendingWorld,
                    previewB = previewWorld,
                    hitPoint = hitWorld,
                    dots = dotsCopy,
                    showReticle = tracking == TrackingState.TRACKING,
                    previewLabel = null
                )
                applyReadout(tracking, hasHit, pendingWorld != null, segmentWorlds.size, lengths, total, liveMm, lastLength, failureReason)
            } catch (error: Throwable) {
                // 화면 갱신 중 예외가 나도 앱이 죽지 않게 상태 카드로 안내합니다.
                Log.e(TAG, "AR 화면 갱신 실패", error)
                try {
                    tvArStateTitle.setText(R.string.ar_state_error_title)
                    tvArStateDesc.setText(R.string.ar_session_failed)
                    tvArStateCode.text = errorCodeLine("ui:" + ArTrackingPolicy.errorCode(error))
                    tvArStateCode.visibility = View.VISIBLE
                    btnArStateRetry.visibility = View.VISIBLE
                    arStateCard.visibility = View.VISIBLE
                    tvArStatus.visibility = View.GONE
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun applyReadout(
        tracking: TrackingState,
        hasHit: Boolean,
        pending: Boolean,
        count: Int,
        lengths: List<Double>,
        totalMm: Double,
        liveMm: Double?,
        lastLength: Double?,
        failureReason: String?
    ) {
        hasPending = pending
        segmentCount = count
        lastReadoutLength = liveMm ?: lastLength

        val lengthText = when {
            liveMm != null -> ArMeasure.formatLength(liveMm)
            count > 0 -> ArMeasure.formatLength(lastLength)
            else -> null
        }
        tvArLiveLength.text = lengthText ?: getString(R.string.measure_empty_value)
        tvArLiveLength.setTextColor(
            if (lengthText != null) 0xFFF5F8FC.toInt() else 0xFF70839B.toInt()
        )
        tvArLiveSub.text = if (count > 0) {
            getString(R.string.ar_segment_count, count) + " · " + getString(R.string.ar_total_label, ArMeasure.formatTotalLength(totalMm))
        } else {
            ""
        }

        // v0.4.3: 정상 초기화(PAUSED)를 곧바로 오류 카드로 띄우지 않고, 유예 시간이 지난 뒤에만
        // 추적 실패 사유별 안내 + 원인 코드를 보여 줍니다.
        val now = SystemClock.elapsedRealtime()
        val status = when (tracking) {
            TrackingState.TRACKING -> ArTrackStatus.TRACKING
            TrackingState.PAUSED -> ArTrackStatus.PAUSED
            TrackingState.STOPPED -> ArTrackStatus.STOPPED
        }
        if (status == ArTrackStatus.TRACKING) {
            if (!hasTrackedOnce) hasTrackedOnce = true
            lastTrackingAtMs = now
        }
        if (resumeAtMs == 0L) resumeAtMs = now
        val phase = ArTrackingPolicy.phase(status, hasTrackedOnce, now - resumeAtMs, now - lastTrackingAtMs)

        tvArStatus.text = when {
            phase == ArTrackingPhase.WARMUP && !hasTrackedOnce -> getString(R.string.ar_status_warmup)
            status == ArTrackStatus.PAUSED -> getString(R.string.ar_status_paused)
            status != ArTrackStatus.TRACKING -> getString(R.string.ar_status_stopped)
            pending && !hasHit -> getString(R.string.ar_hint_no_hit)
            pending -> getString(R.string.ar_status_point_a)
            count > 0 -> getString(R.string.ar_status_locked, ArMeasure.formatLength(lastLength))
            hasHit -> getString(R.string.ar_status_ready)
            else -> getString(R.string.ar_status_searching)
        }

        when (phase) {
            ArTrackingPhase.TRACKING, ArTrackingPhase.WARMUP -> {
                arStateCard.visibility = View.GONE
                tvArStatus.visibility = View.VISIBLE
            }
            ArTrackingPhase.PAUSED_CARD -> {
                val hint = ArTrackingPolicy.hintFor(failureReason)
                tvArStateTitle.setText(hintTitleRes(hint))
                tvArStateDesc.setText(hintDescRes(hint))
                tvArStateCode.text = errorCodeLine(ArTrackingPolicy.trackingCode(status, failureReason))
                tvArStateCode.visibility = View.VISIBLE
                btnArStateRetry.visibility = View.GONE
                arStateCard.visibility = View.VISIBLE
                tvArStatus.visibility = View.GONE
            }
            ArTrackingPhase.STOPPED_CARD -> {
                tvArStateTitle.setText(R.string.ar_state_stopped_title)
                tvArStateDesc.setText(R.string.ar_state_stopped_desc)
                tvArStateCode.text = errorCodeLine(ArTrackingPolicy.trackingCode(status, failureReason))
                tvArStateCode.visibility = View.VISIBLE
                btnArStateRetry.visibility = View.GONE
                arStateCard.visibility = View.VISIBLE
                tvArStatus.visibility = View.GONE
            }
        }
        setButtonsEnabled(pending || count > 0)
    }

    private fun hintTitleRes(hint: ArFailureHint): Int = when (hint) {
        ArFailureHint.DARK -> R.string.ar_hint_dark_title
        ArFailureHint.PLAIN_SURFACE -> R.string.ar_hint_plain_title
        ArFailureHint.MOVING_FAST -> R.string.ar_hint_moving_title
        ArFailureHint.CAMERA_BUSY -> R.string.ar_camera_busy_title
        ArFailureHint.INTERNAL -> R.string.ar_hint_internal_title
        ArFailureHint.UNKNOWN -> R.string.ar_hint_unknown_title
    }

    private fun hintDescRes(hint: ArFailureHint): Int = when (hint) {
        ArFailureHint.DARK -> R.string.ar_hint_dark_desc
        ArFailureHint.PLAIN_SURFACE -> R.string.ar_hint_plain_desc
        ArFailureHint.MOVING_FAST -> R.string.ar_hint_moving_desc
        ArFailureHint.CAMERA_BUSY -> R.string.ar_camera_unavailable
        ArFailureHint.INTERNAL -> R.string.ar_hint_internal_desc
        ArFailureHint.UNKNOWN -> R.string.ar_hint_unknown_desc
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        // 점이 없으면 저장 버튼은 40% 비활성, 되돌리기·지우기도 함께 비활성
        val alpha = if (enabled) 1f else 0.4f
        btnArUndo.isEnabled = enabled
        btnArUndo.alpha = alpha
        btnArClear.isEnabled = enabled
        btnArClear.alpha = alpha
        btnArSnapshot.isEnabled = enabled
        btnArSnapshot.alpha = alpha
    }

    private fun showHelpSheet() {
        val dialog = BottomSheetDialog(this)
        val view = layoutInflater.inflate(R.layout.sheet_help, null)
        dialog.setContentView(view)
        view.findViewById<TextView>(R.id.tvHelpSheetTitle).setText(R.string.ar_help_title)
        view.findViewById<TextView>(R.id.tvHelpSheetBody).setText(R.string.ar_help_body)
        view.findViewById<View>(R.id.btnHelpSheetOk).setOnClickListener { dialog.dismiss() }
        view.findViewById<View>(R.id.btnHelpSheetClose).setOnClickListener { dialog.dismiss() }
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        dialog.show()
    }

    // ------------------------------------------------------------------ 측정 사진(스냅샷)

    private data class SnapshotData(
        val nv21: ByteArray,
        val imageWidth: Int,
        val imageHeight: Int,
        val matrix: FloatArray,
        val segments: List<Pair<Vec3, Vec3>>,
        val pendingA: Vec3?,
        val previewB: Vec3?,
        val viewWidth: Int,
        val viewHeight: Int,
        val displayRotation: Int,
        val footerLines: List<String>
    )

    private fun trySnapshot(frame: Frame) {
        val image: Image = try {
            frame.acquireCameraImage()
        } catch (_: NotYetAvailableException) {
            return  // 다음 프레임에 다시 시도합니다.
        } catch (_: Throwable) {
            snapshotRequested = false
            runOnUiThread { Toast.makeText(this, R.string.ar_snapshot_failed, Toast.LENGTH_SHORT).show() }
            return
        }
        val width = image.width
        val height = image.height
        val nv21 = try {
            ArSnapshot.yuv420ToNv21(image)
        } catch (_: Throwable) {
            null
        } finally {
            try { image.close() } catch (_: Throwable) { }
        }
        snapshotRequested = false
        if (nv21 == null) {
            runOnUiThread { Toast.makeText(this, R.string.ar_snapshot_failed, Toast.LENGTH_SHORT).show() }
            return
        }
        snapshotInFlight = true
        val data = SnapshotData(
            nv21 = nv21,
            imageWidth = width,
            imageHeight = height,
            matrix = viewProjection.copyOf(),
            segments = segmentWorlds(),
            pendingA = try { pendingAnchor?.let { poseVec(it.pose) } } catch (_: Throwable) { null },
            previewB = if (pendingAnchor != null) centerHitWorld else null,
            viewWidth = surfaceWidth,
            viewHeight = surfaceHeight,
            displayRotation = displayRotation(),
            footerLines = buildFooterLines()
        )
        val clock = snapshotClock
        val name = "LOGISCAM_AR_" + ExportPlan.timestamp(
            clock?.epochMs ?: System.currentTimeMillis(),
            ZoneId.systemDefault()
        ) + ".jpg"
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.Default) {
                val bitmap = buildSnapshotBitmap(data) ?: return@withContext false
                try {
                    PhotoStore.saveSingleImage(applicationContext, bitmap, name)
                } finally {
                    bitmap.recycle()
                }
            }
            snapshotInFlight = false
            Toast.makeText(
                this@ARMeasureActivity,
                if (ok) R.string.ar_snapshot_saved else R.string.ar_snapshot_failed,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun buildFooterLines(): List<String> {
        val clock = snapshotClock
        val zone = ZoneId.systemDefault()
        val out = ArrayList<String>(3)
        out += getString(R.string.ar_snapshot_footer, getString(R.string.app_name_en))
        val lengths = segments.mapNotNull { safeLength(it) }
        if (lengths.isNotEmpty()) {
            val total = ArMeasure.totalMm(lengths)
            out += getString(R.string.ar_segment_count, lengths.size) + " · " +
                getString(R.string.ar_total_label, ArMeasure.formatTotalLength(total))
        }
        if (clock != null) {
            val data = WatermarkData(
                template = WatermarkTemplate.WORK_DONE,
                capturedAtMillis = clock.epochMs,
                zone = zone,
                timeSource = clock.source,
                wallClockChanged = clock.wallClockChanged,
                deviceClockDisagrees = clock.deviceClockDisagrees
            )
            val timeText = ExportPlan.displayDateTime(clock.epochMs, zone, language)
            val source = WatermarkComposer.timeSourceLine(data, language)
            out += if (source != null) "$timeText · $source" else timeText
        }
        return out
    }

    private fun buildSnapshotBitmap(data: SnapshotData): Bitmap? {
        val raw = ArSnapshot.nv21ToBitmap(data.nv21, data.imageWidth, data.imageHeight) ?: return null
        val rotated = ArSnapshot.rotate(raw, ArSnapshot.rotateDegrees(data.displayRotation))
        val viewAspect = if (data.viewHeight > 0) data.viewWidth.toFloat() / data.viewHeight else 0.5f
        val outHeight = 1280
        val outWidth = (outHeight * viewAspect).roundToInt().coerceIn(64, 2000)
        val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        ArSnapshot.drawCenterCropped(canvas, rotated)
        ArOverlayPainter.draw(
            canvas = canvas,
            width = outWidth.toFloat(),
            height = outHeight.toFloat(),
            matrix = data.matrix,
            segments = data.segments,
            pendingA = data.pendingA,
            previewB = data.previewB,
            hitPoint = null,
            dots = emptyList(),
            showReticle = false,
            footerLines = data.footerLines
        )
        if (rotated !== raw) rotated.recycle()
        raw.recycle()
        return output
    }

    @Suppress("DEPRECATION")
    private fun displayRotation(): Int {
        val rotation = try {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay?.rotation
        } catch (_: Throwable) {
            null
        }
        return rotation ?: Surface.ROTATION_0
    }
}
