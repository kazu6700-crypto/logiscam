package com.brinworks.logiscam.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Range
import android.view.Surface
import android.view.TextureView
import com.brinworks.logiscam.core.RecordingTimeline
import com.brinworks.logiscam.core.VideoQuality
import com.brinworks.logiscam.core.VideoSize
import com.brinworks.logiscam.core.VideoSizeChooser
import com.brinworks.logiscam.core.VideoZoomModel
import com.brinworks.logiscam.core.ZoomControl
import java.io.File
import kotlin.math.atan
import kotlin.math.roundToInt

/**
 * 동영상 모드의 카메라(Camera2) 연결과 녹화 시작/정지/일시정지를 맡습니다. (v0.5.0 → v0.5.2)
 *
 * - 미리보기는 [TextureView]가 카메라 SurfaceTexture를 직접 받고(카메라 기본 변환),
 *   녹화는 같은 카메라의 두 번째 출력인 [VideoRecorderEngine]의 SurfaceTexture로 보내
 *   GL에서 워터마크를 구워 [VideoRecorderEngine]이 H.264/AAC mp4로 만듭니다.
 * - 화질([VideoQuality])이 바뀌거나 전/후면을 바꾸면 세션을 닫고 새 화질/렌즈로 다시 엽니다.
 * - 손전등은 반복 요청의 `FLASH_MODE_TORCH`로 적용합니다.
 * - **줌(v0.5.2)**: [VideoZoomModel]이 정한 세 갈래로 0.6× 초광각을 엽니다.
 *   ① 논리 카메라가 `CONTROL_ZOOM_RATIO_RANGE`(Android 11+) 0.6~을 지원하면 `CONTROL_ZOOM_RATIO`로 그대로 요청(녹화 중에도 전환),
 *   ② 1× 이상만 지원하지만 후면에 화각이 더 넓은 초광각 물리 카메라가 따로 있으면 그 카메라로 전환(대기 중에만),
 *   ③ 둘 다 없으면 1× 이상만 `SCALER_CROP_REGION` 크롭(또는 `CONTROL_ZOOM_RATIO`)으로 적용합니다.
 */
class VideoModeController(
    private val context: Context,
    private val listener: Listener
) {

    interface Listener {
        /** 카메라 세션 준비 완료. 지원 줌 배율 목록과 손전등 유무를 알립니다. */
        fun onVideoCameraReady(supportedZooms: List<Float>, hasFlash: Boolean)

        /** 카메라 연결 실패. 영상이 무엇이든 화면 안내만 띄우면 됩니다. */
        fun onVideoCameraError(message: String)

        /** 녹화 정지 후 mp4 마무리 결과(메인 스레드). */
        fun onVideoRecordingFinished(result: VideoRecorderEngine.StopResult)
    }

    val engine = VideoRecorderEngine()

    val timeline: RecordingTimeline
        get() = engine.timeline

    private val mainHandler = Handler(Looper.getMainLooper())

    private var textureView: TextureView? = null
    private var lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK
    private var quality: VideoQuality = VideoQuality.DEFAULT

    private var cameraId: String? = null
    private var mainCameraId: String? = null
    private var ultraWideCameraId: String? = null
    private var usingUltraWide: Boolean = false
    private var characteristics: CameraCharacteristics? = null
    private var cameraDevice: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var repeatingRequest: CaptureRequest.Builder? = null
    private var previewSurface: Surface? = null
    private var activeArray: Rect? = null
    private var cameraSize: VideoSize? = null

    /** 지금 연 카메라의 줌 능력(논리 배율/크롭, 초광각 전환 여부) */
    private var activeCapability: VideoZoomModel.Capability? = null

    /** 주 카메라 기준으로 화면에 보여 줄 줌 범위(0.6× 포함) */
    private var mainDisplayRange: Pair<Float, Float>? = null

    /** 세대 번호: close() 뒤에 늦게 오는 카메라 콜백을 무시합니다. */
    private var generation: Int = 0

    var isConnected: Boolean = false
        private set

    var hasFlash: Boolean = false
        private set

    /** 화면에 보여 주는 배율입니다(초광각 카메라를 쓰는 중이면 0.6×). */
    var zoomRatio: Float = 1f
        private set

    /** 카메라에 실제로 요청하는 배율입니다(초광각 카메라에서는 1× = 표시 0.6×). */
    private var cameraRatio: Float = 1f

    /** 화면에 보여 줄 배율 범위입니다(예: 0.6f to 10f). */
    var zoomRange: Pair<Float, Float>? = null
        private set

    private var torchOn = false

    /** TextureView의 SurfaceTexture가 준비된 상태에서 카메라를 엽니다. */
    fun open(view: TextureView, facing: Int, videoQuality: VideoQuality) {
        close()
        textureView = view
        lensFacing = facing
        quality = videoQuality
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (manager == null) {
            listener.onVideoCameraError("no_camera_service")
            return
        }
        mainCameraId = findCameraId(manager, facing)
        val mainId = mainCameraId
        if (mainId == null) {
            listener.onVideoCameraError("no_camera")
            return
        }
        // 후면일 때만 초광각 물리 카메라가 따로 있는지 살펴봅니다(있으면 0.6×를 그 카메라로 냅니다).
        ultraWideCameraId = if (facing == CameraCharacteristics.LENS_FACING_BACK) {
            findUltraWideCameraId(manager, mainId)
        } else null
        usingUltraWide = false
        val gen = ++generation
        openCameraById(manager, mainId, facing, videoQuality, isUltraWideCamera = false, initialCameraRatio = 1f, gen = gen)
    }

    private fun openCameraById(
        manager: CameraManager,
        id: String,
        facing: Int,
        videoQuality: VideoQuality,
        isUltraWideCamera: Boolean,
        initialCameraRatio: Float,
        gen: Int
    ) {
        cameraId = id
        try {
            val chars = manager.getCameraCharacteristics(id)
            characteristics = chars
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val rawSizes = map?.getOutputSizes(android.graphics.SurfaceTexture::class.java)
                ?.map { VideoSize(it.width, it.height) }
                ?: emptyList()
            val chosen = VideoSizeChooser.choose(rawSizes, videoQuality)
            cameraSize = chosen

            val maxDigital = chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: 1f
            var logicalMin: Float? = null
            var logicalMax: Float? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val range: Range<Float>? = chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                if (range != null) {
                    logicalMin = range.lower
                    logicalMax = range.upper
                }
            }
            val canSwitchToUltra = !isUltraWideCamera && ultraWideCameraId != null
            val cap = VideoZoomModel.capability(
                VideoZoomModel.CameraInfo(
                    logicalMinRatio = logicalMin,
                    logicalMaxRatio = logicalMax,
                    maxDigitalZoom = maxDigital,
                    isUltraWideCamera = isUltraWideCamera,
                    hasUltraWideSwitch = canSwitchToUltra
                )
            )
            activeCapability = cap
            if (!isUltraWideCamera) {
                mainDisplayRange = cap.minDisplayRatio to cap.maxDisplayRatio
            }
            zoomRange = mainDisplayRange ?: (cap.minDisplayRatio to cap.maxDisplayRatio)
            cameraRatio = ZoomControl.clamp(initialCameraRatio, cap.minCameraRatio, cap.maxCameraRatio)
            zoomRatio = if (isUltraWideCamera) cap.toDisplayRatio(cameraRatio) else cameraRatio
            torchOn = false
            hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                facing == CameraCharacteristics.LENS_FACING_BACK
            activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)

            val previewTexture = textureView?.surfaceTexture
            if (previewTexture == null) {
                listener.onVideoCameraError("no_preview_surface")
                return
            }
            // 엔진(GL)이 카메라 프레임을 받을 SurfaceTexture/Surface를 만듭니다.
            val engineSurface = engine.createCameraInput(chosen.width, chosen.height)
            if (engineSurface == null) {
                listener.onVideoCameraError("engine_init_failed")
                return
            }
            previewSurface = Surface(previewTexture)

            @Suppress("DEPRECATION")
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (gen != generation) {
                        camera.close()
                        return
                    }
                    cameraDevice = camera
                    startSession(gen, camera, engineSurface)
                }

                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    if (gen == generation) {
                        isConnected = false
                        cameraDevice = null
                        listener.onVideoCameraError("disconnected")
                    }
                }

                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    if (gen == generation) {
                        isConnected = false
                        cameraDevice = null
                        listener.onVideoCameraError("camera_error_$error")
                    }
                }
            }, mainHandler)
        } catch (t: Throwable) {
            listener.onVideoCameraError(t.message ?: "open_failed")
        }
    }

    @Suppress("DEPRECATION")
    private fun startSession(gen: Int, camera: CameraDevice, engineSurface: Surface) {
        val preview = previewSurface ?: return
        try {
            camera.createCaptureSession(
                listOf(preview, engineSurface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        if (gen != generation) {
                            s.close()
                            return
                        }
                        session = s
                        configureRepeatingRequest(gen, camera, s, preview, engineSurface)
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        if (gen == generation) {
                            isConnected = false
                            listener.onVideoCameraError("session_config_failed")
                        }
                    }
                },
                mainHandler
            )
        } catch (t: Throwable) {
            isConnected = false
            listener.onVideoCameraError(t.message ?: "session_failed")
        }
    }

    private fun configureRepeatingRequest(
        gen: Int,
        camera: CameraDevice,
        s: CameraCaptureSession,
        preview: Surface,
        engineSurface: Surface
    ) {
        try {
            val builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
            builder.addTarget(preview)
            builder.addTarget(engineSurface)
            val chars = characteristics
            builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
            val afModes = chars?.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
            if (afModes?.contains(CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO) == true) {
                builder.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                )
            } else if (afModes?.contains(CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE) == true) {
                builder.set(
                    CaptureRequest.CONTROL_AF_MODE,
                    CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
            }
            val fpsRanges = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            val targetRange = fpsRanges
                ?.filter { it.upper == VideoQuality.FPS }
                ?.minByOrNull { it.upper - it.lower }
            if (targetRange != null) {
                builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, targetRange)
            }
            applyRequestSettings(builder)
            repeatingRequest = builder
            if (gen != generation) return
            s.setRepeatingRequest(builder.build(), null, mainHandler)
            isConnected = true
            val presets = VideoZoomModel.supportedPresets(zoomRange).ifEmpty { listOf(1f) }
            listener.onVideoCameraReady(presets, hasFlash)
        } catch (t: Throwable) {
            isConnected = false
            listener.onVideoCameraError(t.message ?: "repeating_failed")
        }
    }

    private fun applyRequestSettings(builder: CaptureRequest.Builder) {
        builder.set(
            CaptureRequest.FLASH_MODE,
            if (torchOn) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
        )
        val cap = activeCapability
        if (cap != null && cap.usesZoomRatioApi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // 논리 멀티카메라 배율(0.6× 포함). CONTROL_ZOOM_RATIO 를 쓰면 SCALER_CROP_REGION 은 함께 넣지 않습니다.
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, cameraRatio)
        } else {
            val full = activeArray
            if (full != null) {
                builder.set(CaptureRequest.SCALER_CROP_REGION, cropFor(full, cameraRatio))
            }
        }
    }

    private fun updateRepeating(): Boolean {
        val s = session ?: return false
        val builder = repeatingRequest ?: return false
        return try {
            applyRequestSettings(builder)
            s.setRepeatingRequest(builder.build(), null, mainHandler)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** 손전등을 켜거나 끕니다. 지원하지 않는 카메라(전면·초광각 등)면 false입니다. */
    fun setTorch(on: Boolean): Boolean {
        if (!hasFlash) return false
        if (torchOn == on) return true
        torchOn = on
        val ok = updateRepeating()
        if (!ok) torchOn = !on
        return ok
    }

    /**
     * 표시 배율 [ratio]를 적용합니다(0.6× 초광각 포함).
     * - 논리 배율을 지원하면 지금 카메라에서 바로 바꿉니다(녹화 중에도 가능).
     * - 초광각 물리 카메라 전환이 필요하면 대기 중일 때만 카메라를 다시 엽니다(녹화 중이면 그대로 둡니다).
     * @return 실제로 표시될 배율
     */
    fun setZoom(ratio: Float): Float {
        val cap = activeCapability ?: return zoomRatio
        val (minD, maxD) = zoomRange ?: (1f to 1f)
        val display = ZoomControl.clamp(ratio, minD, maxD)
        val recording = timeline.isActive
        return when (val target = VideoZoomModel.target(display, cap, recording)) {
            is VideoZoomModel.ZoomTarget.Apply -> {
                cameraRatio = target.cameraRatio
                zoomRatio = target.displayRatio
                updateRepeating()
                zoomRatio
            }
            is VideoZoomModel.ZoomTarget.Switch -> {
                if (switchCamera(target.toUltraWide, target.cameraRatio)) {
                    zoomRatio = target.displayRatio
                }
                zoomRatio
            }
            VideoZoomModel.ZoomTarget.Unsupported -> zoomRatio
        }
    }

    /** 초광각 물리 카메라 ↔ 주 카메라 전환입니다. 녹화 중에는 하지 않습니다. */
    private fun switchCamera(toUltraWide: Boolean, initialCameraRatio: Float): Boolean {
        if (timeline.isActive) return false
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        val targetId = if (toUltraWide) ultraWideCameraId else mainCameraId
        if (targetId == null) return false
        if (usingUltraWide == toUltraWide && cameraId == targetId) return true
        closeCameraPipeline()
        usingUltraWide = toUltraWide
        torchOn = false
        val gen = ++generation
        openCameraById(
            manager = manager,
            id = targetId,
            facing = lensFacing,
            videoQuality = quality,
            isUltraWideCamera = toUltraWide,
            initialCameraRatio = initialCameraRatio,
            gen = gen
        )
        return true
    }

    /** 같은 TextureView에서 렌즈를 바꿔 다시 엽니다. */
    fun changeLens(facing: Int) {
        val view = textureView ?: return
        open(view, facing, quality)
    }

    /** 화질을 바꿔 다시 엽니다(세션 재구성). */
    fun changeQuality(videoQuality: VideoQuality) {
        quality = videoQuality
        val view = textureView ?: return
        open(view, lensFacing, videoQuality)
    }

    fun currentQuality(): VideoQuality = quality

    fun currentCameraSize(): VideoSize? = cameraSize

    /** 지금 초광각 물리 카메라를 쓰는 중인지(테스트·안내용) */
    fun isUsingUltraWideCamera(): Boolean = usingUltraWide

    /**
     * 녹화를 시작합니다. [initialWatermark]는 첫 프레임부터 구울 스탬프 텍스처입니다.
     * 실패하면 false를 돌려줍니다(엔진이 만든 비트맵은 엔진이 정리합니다).
     */
    fun startRecording(withAudio: Boolean, initialWatermark: Bitmap, tempFile: File): Boolean {
        if (!isConnected) {
            if (!initialWatermark.isRecycled) initialWatermark.recycle()
            return false
        }
        val frame = quality.portraitSize()
        val started = engine.startRecording(
            frameWidth = frame.width,
            frameHeight = frame.height,
            bitrate = quality.bitrate,
            fps = VideoQuality.FPS,
            iFrameIntervalSec = VideoQuality.I_FRAME_INTERVAL_SEC,
            withAudio = withAudio,
            initialWatermark = initialWatermark,
            tempFile = tempFile
        )
        return started
    }

    fun pause(): Boolean = engine.pause()

    fun resume(): Boolean = engine.resume()

    fun stopRecording(onResult: (VideoRecorderEngine.StopResult) -> Unit) {
        engine.stopRecording(onResult)
    }

    fun updateWatermark(bitmap: Bitmap?) {
        engine.updateWatermark(bitmap)
    }

    /** 카메라 세션과 엔진을 모두 닫습니다. */
    fun close() {
        generation++
        closeCameraPipeline()
        textureView = null
        mainCameraId = null
        ultraWideCameraId = null
        usingUltraWide = false
        activeCapability = null
        mainDisplayRange = null
        zoomRange = null
        zoomRatio = 1f
        cameraRatio = 1f
        hasFlash = false
    }

    /** 지금 열려 있는 카메라 세션·엔진만 닫습니다(TextureView·화질·렌즈 방향은 유지). */
    private fun closeCameraPipeline() {
        isConnected = false
        try {
            session?.close()
        } catch (_: Throwable) {
        }
        session = null
        try {
            cameraDevice?.close()
        } catch (_: Throwable) {
        }
        cameraDevice = null
        try {
            previewSurface?.release()
        } catch (_: Throwable) {
        }
        previewSurface = null
        repeatingRequest = null
        characteristics = null
        cameraId = null
        activeArray = null
        torchOn = false
        engine.release()
    }

    private fun findCameraId(manager: CameraManager, facing: Int): String? {
        return try {
            val ids = manager.cameraIdList
            val match = ids.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == facing
            }
            match
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * 후면 카메라 중 주 카메라보다 화각이 분명히 넓은(수평 화각 +15° 이상) 물리 초광각 카메라 id를 찾습니다.
     * 없으면 null입니다(논리 카메라가 0.6×를 이미 지원하거나, 초광각이 따로 열리지 않는 기기).
     */
    private fun findUltraWideCameraId(manager: CameraManager, mainId: String): String? {
        return try {
            val mainChars = manager.getCameraCharacteristics(mainId)
            if (mainChars.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK) return null
            val mainFov = horizontalFov(mainChars)
            val ids = manager.cameraIdList
            val candidates = ids.filter { it != mainId }.mapNotNull { id ->
                try {
                    val c = manager.getCameraCharacteristics(id)
                    if (c.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK) return@mapNotNull null
                    val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                    if (caps?.contains(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE) != true) return@mapNotNull null
                    val sizes = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                        ?.getOutputSizes(android.graphics.SurfaceTexture::class.java)
                    if (sizes.isNullOrEmpty()) return@mapNotNull null
                    val fov = horizontalFov(c) ?: return@mapNotNull null
                    id to fov
                } catch (_: Throwable) {
                    null
                }
            }
            candidates
                .filter { (_, fov) -> mainFov == null || fov > mainFov + 15.0 }
                .maxByOrNull { it.second }
                ?.first
        } catch (_: Throwable) {
            null
        }
    }

    /** 렌즈 초점거리와 센서 폭으로 가로 화각(도)을 계산합니다. */
    private fun horizontalFov(chars: CameraCharacteristics): Double? {
        return try {
            val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: return null
            val size = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return null
            if (!focal.isFinite() || focal <= 0f || size.width <= 0f) return null
            2.0 * Math.toDegrees(atan(size.width / (2.0 * focal)))
        } catch (_: Throwable) {
            null
        }
    }

    private fun cropFor(full: Rect, ratio: Float): Rect {
        val safeRatio = if (!ratio.isFinite() || ratio < 1f) 1f else ratio
        val w = (full.width() / safeRatio).roundToInt().coerceIn(1, full.width())
        val h = (full.height() / safeRatio).roundToInt().coerceIn(1, full.height())
        val left = full.left + (full.width() - w) / 2
        val top = full.top + (full.height() - h) / 2
        return Rect(left, top, left + w, top + h)
    }
}
