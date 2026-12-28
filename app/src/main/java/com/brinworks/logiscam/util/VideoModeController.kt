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
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import com.brinworks.logiscam.core.RecordingTimeline
import com.brinworks.logiscam.core.VideoQuality
import com.brinworks.logiscam.core.VideoSize
import com.brinworks.logiscam.core.VideoSizeChooser
import com.brinworks.logiscam.core.ZoomControl
import java.io.File
import kotlin.math.roundToInt

/**
 * 동영상 모드의 카메라(Camera2) 연결과 녹화 시작/정지/일시정지를 맡습니다. (v0.5.0)
 *
 * - 미리보기는 [TextureView]가 카메라 SurfaceTexture를 직접 받고(카메라 기본 변환),
 *   녹화는 같은 카메라의 두 번째 출력인 [VideoRecorderEngine]의 SurfaceTexture로 보내
 *   GL에서 워터마크를 구워 [VideoRecorderEngine]이 H.264/AAC mp4로 만듭니다.
 * - 화질([VideoQuality])이 바뀌거나 전/후면을 바꾸면 세션을 닫고 새 화질/렌즈로 다시 엽니다.
 * - 줌은 Camera2 `SCALER_CROP_REGION`(가운데 크롭), 손전등은 반복 요청의 `FLASH_MODE_TORCH`로 적용합니다.
 *   (Camera2 크롭은 1x 미만으로 넓힐 수 없으므로 동영상 모드 줌 범위는 1x~maxDigitalZoom입니다.)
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
    private var characteristics: CameraCharacteristics? = null
    private var cameraDevice: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var repeatingRequest: CaptureRequest.Builder? = null
    private var previewSurface: Surface? = null
    private var activeArray: Rect? = null
    private var cameraSize: VideoSize? = null

    /** 세대 번호: close() 뒤에 늦게 오는 카메라 콜백을 무시합니다. */
    private var generation: Int = 0

    var isConnected: Boolean = false
        private set

    var hasFlash: Boolean = false
        private set

    var zoomRatio: Float = 1f
        private set

    var zoomRange: Pair<Float, Float>? = null
        private set

    private var torchOn = false

    /** TextureView의 SurfaceTexture가 준비된 상태에서 카메라를 엽니다. */
    fun open(view: TextureView, facing: Int, videoQuality: VideoQuality) {
        close()
        textureView = view
        lensFacing = facing
        quality = videoQuality
        val gen = ++generation

        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        if (manager == null) {
            listener.onVideoCameraError("no_camera_service")
            return
        }
        val id = findCameraId(manager, facing)
        if (id == null) {
            listener.onVideoCameraError("no_camera")
            return
        }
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
            val maxZoom = if (maxDigital.isFinite() && maxDigital >= 1f) maxDigital else 1f
            zoomRange = 1f to maxZoom
            zoomRatio = 1f
            torchOn = false
            hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                facing == CameraCharacteristics.LENS_FACING_BACK
            activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)

            val previewTexture = view.surfaceTexture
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
            val range = zoomRange ?: (1f to 1f)
            val presets = ZoomControl.supportedRatios(range.first, range.second).ifEmpty { listOf(1f) }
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
        val full = activeArray
        if (full != null) {
            builder.set(CaptureRequest.SCALER_CROP_REGION, cropFor(full, zoomRatio))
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

    /** 손전등을 켜거나 끕니다. 지원하지 않는 카메라(전면 등)면 false입니다. */
    fun setTorch(on: Boolean): Boolean {
        if (!hasFlash) return false
        if (torchOn == on) return true
        torchOn = on
        val ok = updateRepeating()
        if (!ok) torchOn = !on
        return ok
    }

    /** 줌 배율을 적용합니다(1x~maxDigitalZoom의 가운데 크롭). */
    fun setZoom(ratio: Float): Float {
        val range = zoomRange ?: return zoomRatio
        val clamped = ZoomControl.clamp(ratio, range.first, range.second)
        zoomRatio = clamped
        updateRepeating()
        return clamped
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
        zoomRange = null
        zoomRatio = 1f
        torchOn = false
        hasFlash = false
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

    private fun cropFor(full: Rect, ratio: Float): Rect {
        val safeRatio = if (!ratio.isFinite() || ratio < 1f) 1f else ratio
        val w = (full.width() / safeRatio).roundToInt().coerceIn(1, full.width())
        val h = (full.height() / safeRatio).roundToInt().coerceIn(1, full.height())
        val left = full.left + (full.width() - w) / 2
        val top = full.top + (full.height() - h) / 2
        return Rect(left, top, left + w, top + h)
    }
}
