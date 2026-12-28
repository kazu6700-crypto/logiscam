package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import com.brinworks.logiscam.core.RecordingState
import com.brinworks.logiscam.core.RecordingTimeline
import com.brinworks.logiscam.core.WatermarkTextureLayout
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * 동영상 타임스탬프 녹화 엔진입니다. (v0.5.0 — Camera2 + SurfaceTexture + EGL + MediaCodec)
 *
 * 흐름:
 * ```
 * 카메라(Camera2) ──▶ [SurfaceTexture(OES)] ──▶ GL(카메라 + 워터마크 합성) ──▶ [MediaCodec 입력 Surface]
 *                                                                             ├ H.264 인코더
 * 마이크(AudioRecord) ──▶ AAC 인코더 ───────────────────────────────────────────┴ MediaMuxer ──▶ mp4
 * ```
 * - 뷰파인더는 별도 TextureView로 카메라를 직접 받고, 워터마크는 기존 [com.brinworks.logiscam.ui.WatermarkPreviewView]를
 *   겹쳐 WYSIWYG로 보여 줍니다. 이 엔진은 **녹화되는 프레임**에만 워터마크를 굽는 일을 맡습니다.
 * - [WatermarkRenderer]를 비트맵([VideoWatermarkTexture])에 그린 것을 GL 텍스처로 올려 같은 GL 패스에서 합성합니다.
 *   메모·현장명·글자 크기는 녹화 시작 시점 값으로 고정되고, [updateWatermark]로 분이 바뀔 때만 텍스처를 갱신합니다.
 * - PTS는 [RecordingTimeline]의 일시정지 제외 경과 시간(ms)을 쓰므로, 일시정지/재개 때 타임스탬프가 건너뛰지 않습니다.
 *   일시정지 중에는 프레임을 그리지 않고 소리도 버립니다.
 * - 소리 권한이 없거나 AudioRecord를 못 열면 영상만(무음) 녹화합니다.
 *
 * 모든 GL 호출은 전용 HandlerThread("LincamVideoGl") 위에서 EGL 컨텍스트를 현재로 둔 채 실행합니다.
 */
class VideoRecorderEngine {

    data class StopResult(
        val file: File?,
        val durationMs: Long,
        val error: String?,
        val withAudio: Boolean
    )

    val timeline = RecordingTimeline()

    private val mainHandler = Handler(Looper.getMainLooper())
    private val controlLock = Any()

    // ---- GL 스레드 전용 상태 ----
    private var glThread: HandlerThread? = null
    private var glHandler: Handler? = null

    @Volatile
    private var released = false

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglConfig: EGLConfig? = null
    private var eglPbuffer: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglEncoderSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var oesTextureId = 0
    private var cameraTexture: SurfaceTexture? = null
    private var cameraSurface: Surface? = null
    private var cameraWidth = 0
    private var cameraHeight = 0

    private var cameraProgram = 0
    private var cameraPositionLoc = 0
    private var cameraTexCoordLoc = 0
    private var cameraMatrixLoc = 0
    private var cameraSamplerLoc = 0

    private var watermarkProgram = 0
    private var watermarkPositionLoc = 0
    private var watermarkTexCoordLoc = 0
    private var watermarkSamplerLoc = 0

    private var watermarkTextureId = 0
    private var watermarkTexWidth = 0
    private var watermarkTexHeight = 0

    private val stMatrix = FloatArray(16)
    private val cameraPositionBuffer: FloatBuffer = floatBufferOf(
        -1f, -1f,
        1f, -1f,
        -1f, 1f,
        1f, 1f
    )
    private val cameraTexCoordBuffer: FloatBuffer = floatBufferOf(
        0f, 0f,
        1f, 0f,
        0f, 1f,
        1f, 1f
    )
    private val watermarkPositionBuffer: FloatBuffer = floatBufferOf(
        -1f, -1f,
        1f, -1f,
        -1f, 0f,
        1f, 0f
    )
    private val watermarkTexCoordBuffer: FloatBuffer = floatBufferOf(
        0f, 1f,
        1f, 1f,
        0f, 0f,
        1f, 0f
    )

    // ---- 인코더·muxer·소리 (제어 스레드와 GL 스레드가 함께 씀) ----
    @Volatile
    private var frameWidth = 0

    @Volatile
    private var frameHeight = 0

    @Volatile
    private var videoEncoder: MediaCodec? = null
    private var encoderInputSurface: Surface? = null
    private var muxerSink: VideoMuxerSink? = null
    private var audioRecorder: VideoAudioRecorder? = null
    private var audioActive = false
    private var eosSeen = false

    private var stopCallback: ((StopResult) -> Unit)? = null

    // ------------------------------------------------------------------ 파이프라인 생성·해제

    /**
     * 카메라 출력을 받을 SurfaceTexture를 만들고 그 Surface를 돌려줍니다.
     * 반환된 Surface는 Camera2 세션의 출력 대상으로 넣습니다. 실패하면 null입니다.
     * (호출한 스레드에서 최대 2초 기다립니다.)
     */
    fun createCameraInput(bufferWidth: Int, bufferHeight: Int): Surface? {
        release()
        if (bufferWidth <= 0 || bufferHeight <= 0) return null

        val thread = HandlerThread("LincamVideoGl").also { it.start() }
        val handler = Handler(thread.looper)
        glThread = thread
        glHandler = handler

        val latch = CountDownLatch(1)
        val result = AtomicReference<Surface?>()
        handler.post {
            try {
                released = false
                if (initEglLocked()) {
                    val texture = createExternalTextureLocked()
                    oesTextureId = texture
                    val textureSurface = SurfaceTexture(texture)
                    textureSurface.setDefaultBufferSize(bufferWidth, bufferHeight)
                    cameraTexture = textureSurface
                    cameraSurface = Surface(textureSurface)
                    cameraWidth = bufferWidth
                    cameraHeight = bufferHeight
                    textureSurface.setOnFrameAvailableListener({ onCameraFrameAvailable() }, handler)
                    result.set(cameraSurface)
                }
            } catch (_: Throwable) {
                result.set(null)
            } finally {
                latch.countDown()
            }
        }
        val ready = try {
            latch.await(2, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        }
        if (!ready) return null
        return result.get()
    }

    /** 파이프라인(GL·카메라 입력·인코더·소리)을 모두 정리합니다. 녹화 중이면 결과를 버립니다. */
    fun release() {
        synchronized(controlLock) {
            val handler = glHandler
            val thread = glThread
            if (handler != null && thread != null && thread.isAlive) {
                val latch = CountDownLatch(1)
                handler.post {
                    try {
                        if (timeline.isActive) timeline.stop(SystemClock.elapsedRealtime())
                        val audio = audioRecorder
                        audioRecorder = null
                        try {
                            audio?.stop()
                        } catch (_: Throwable) {
                        }
                        audioActive = false
                        val sink = muxerSink
                        muxerSink = null
                        try {
                            sink?.abort()
                            sink?.file?.let { file -> runCatching { if (file.exists()) file.delete() } }
                        } catch (_: Throwable) {
                        }
                        releaseVideoEncoderLocked()
                        releaseGlLocked()
                    } catch (_: Throwable) {
                    } finally {
                        latch.countDown()
                    }
                }
                try {
                    latch.await(1_500, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
                thread.quitSafely()
                try {
                    thread.join(500)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                }
            } else {
                audioRecorder?.stop()
                audioRecorder = null
                val sink = muxerSink
                muxerSink = null
                try {
                    sink?.abort()
                    sink?.file?.let { file -> runCatching { if (file.exists()) file.delete() } }
                } catch (_: Throwable) {
                }
                releaseVideoEncoderLocked()
            }
            glHandler = null
            glThread = null
            stopCallback = null
            if (timeline.state != RecordingState.IDLE) timeline.reset()
        }
    }

    // ------------------------------------------------------------------ 워터마크 텍스처

    /** 새 스탬프 비트맵을 GL 텍스처로 올립니다. 업로드 뒤 비트맵은 엔진이 재활용합니다. */
    fun updateWatermark(bitmap: Bitmap?) {
        if (bitmap == null) return
        val handler = glHandler
        if (handler == null || released) {
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        val posted = handler.post { uploadWatermarkLocked(bitmap) }
        if (!posted && !bitmap.isRecycled) bitmap.recycle()
    }

    private fun uploadWatermarkLocked(bitmap: Bitmap) {
        try {
            if (released || watermarkTextureId == 0) return
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, watermarkTextureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            watermarkTexWidth = bitmap.width
            watermarkTexHeight = bitmap.height
        } catch (_: Throwable) {
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    // ------------------------------------------------------------------ 녹화 시작·일시정지·정지

    /**
     * 녹화를 시작합니다. 성공하면 true를 돌려주고 [timeline]이 RECORDING이 됩니다.
     * [initialWatermark]는 첫 프레임 전에 올릴 스탬프 텍스처입니다.
     */
    fun startRecording(
        frameWidth: Int,
        frameHeight: Int,
        bitrate: Int,
        fps: Int,
        iFrameIntervalSec: Int,
        withAudio: Boolean,
        initialWatermark: Bitmap?,
        tempFile: File
    ): Boolean = synchronized(controlLock) {
        if (timeline.state != RecordingState.IDLE) return false
        val handler = glHandler ?: return false
        if (cameraTexture == null || released) return false
        if (frameWidth <= 0 || frameHeight <= 0) return false
        try {
            val format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC, frameWidth, frameHeight
            ).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, iFrameIntervalSec)
            }
            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            val sink = VideoMuxerSink(tempFile, expectAudio = withAudio)
            this.frameWidth = frameWidth
            this.frameHeight = frameHeight
            videoEncoder = encoder
            encoderInputSurface = inputSurface
            muxerSink = sink
            eosSeen = false
            audioActive = false

            if (initialWatermark != null) {
                handler.post { uploadWatermarkLocked(initialWatermark) }
            }

            timeline.start(SystemClock.elapsedRealtime())

            if (withAudio) {
                val audio = VideoAudioRecorder(sink, timeline)
                if (audio.start()) {
                    audioRecorder = audio
                    audioActive = true
                } else {
                    sink.setExpectAudio(false)
                }
            }

            val latch = CountDownLatch(1)
            val attached = AtomicBoolean(false)
            handler.post {
                try {
                    attached.set(attachEncoderSurfaceLocked(inputSurface))
                } catch (_: Throwable) {
                    attached.set(false)
                } finally {
                    latch.countDown()
                }
            }
            val done = try {
                latch.await(1, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            }
            if (!done || !attached.get()) {
                abortStartLocked(handler, tempFile)
                return false
            }
            return true
        } catch (_: Throwable) {
            abortStartLocked(handler, tempFile)
            return false
        }
    }

    private fun abortStartLocked(handler: Handler, tempFile: File) {
        val audio = audioRecorder
        audioRecorder = null
        audioActive = false
        try {
            audio?.stop()
        } catch (_: Throwable) {
        }
        val sink = muxerSink
        muxerSink = null
        val latch = CountDownLatch(1)
        handler.post {
            try {
                detachEncoderSurfaceLocked()
                releaseVideoEncoderLocked()
                sink?.abort()
            } catch (_: Throwable) {
            } finally {
                latch.countDown()
            }
        }
        try {
            latch.await(500, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        runCatching { if (tempFile.exists()) tempFile.delete() }
        if (timeline.state != RecordingState.IDLE) timeline.reset()
    }

    /** 일시정지: 프레임·소리를 더 넣지 않고 경과 시간을 멈춥니다. */
    fun pause(): Boolean = timeline.pause(SystemClock.elapsedRealtime())

    /** 재개: 멈춘 시간을 건너뛰고 이어서 녹화합니다(PTS 연속). */
    fun resume(): Boolean = timeline.resume(SystemClock.elapsedRealtime())

    /**
     * 녹화를 멈추고 mp4를 마무리합니다. [onResult]는 메인 스레드에서 불립니다.
     * 실패하거나 샘플이 없으면 file이 null이고 error에 이유가 옵니다.
     */
    fun stopRecording(onResult: (StopResult) -> Unit) {
        synchronized(controlLock) {
            val now = SystemClock.elapsedRealtime()
            if (!timeline.stop(now)) {
                mainHandler.post { onResult(StopResult(null, 0L, "not_recording", false)) }
                return
            }
            stopCallback = onResult
            val handler = glHandler
            if (handler == null) {
                val duration = timeline.duration()
                val sink = muxerSink
                muxerSink = null
                sink?.abort()
                releaseVideoEncoderLocked()
                val cb = stopCallback
                stopCallback = null
                audioActive = false
                timeline.reset()
                mainHandler.post { cb?.invoke(StopResult(null, duration, "no_engine", false)) }
                return
            }
            handler.post { performStopLocked() }
        }
    }

    // ------------------------------------------------------------------ GL 스레드 작업

    private fun onCameraFrameAvailable() {
        if (released) return
        val texture = cameraTexture ?: return
        try {
            texture.updateTexImage()
        } catch (_: Throwable) {
            return
        }
        val surface = eglEncoderSurface
        if (surface === EGL14.EGL_NO_SURFACE) return
        if (timeline.state != RecordingState.RECORDING) return
        val now = SystemClock.elapsedRealtime()
        val elapsedMs = timeline.elapsedAt(now)
        try {
            texture.getTransformMatrix(stMatrix)
            drawFrameLocked()
            // PTS(ns) = 경과 ms × 1,000,000 — 일시정지 시간이 빠져 있어 재개해도 이어집니다.
            EGLExt.eglPresentationTimeANDROID(eglDisplay, surface, elapsedMs * 1_000_000L)
            EGL14.eglSwapBuffers(eglDisplay, surface)
            drainVideoEncoderLocked(endOfStream = false)
        } catch (_: Throwable) {
        }
    }

    private fun performStopLocked() {
        val duration = timeline.duration()
        val withAudio = audioActive
        var error: String? = null
        val encoder = videoEncoder
        val sink = muxerSink

        // 1) 그리기를 먼저 멈추고 인코더 입력 Surface를 뗍니다.
        detachEncoderSurfaceLocked()

        // 2) 영상 인코더에 입력 끝을 알리고 남은 출력을 모두 씁니다.
        try {
            encoder?.signalEndOfInputStream()
            drainVideoEncoderLocked(endOfStream = true)
        } catch (t: Throwable) {
            error = t.message ?: "video_eos"
        }

        // 3) 소리 스레드를 멈추고 합칩니다.
        val audio = audioRecorder
        audioRecorder = null
        try {
            audio?.stop()
        } catch (_: Throwable) {
        }

        // 4) muxer를 닫습니다.
        muxerSink = null
        var muxerOk = false
        try {
            muxerOk = sink?.finish() ?: false
        } catch (_: Throwable) {
            muxerOk = false
        }
        if (!muxerOk && error == null) error = "muxer_finish"

        // 5) 영상 인코더를 정리합니다.
        releaseVideoEncoderLocked()

        val file = sink?.file
        val resultFile = if (muxerOk && error == null && file != null && file.exists() && file.length() > 0L) {
            file
        } else {
            runCatching { if (file != null && file.exists()) file.delete() }
            null
        }
        if (resultFile == null && error == null) error = "empty"

        audioActive = false
        timeline.reset()
        val cb = stopCallback
        stopCallback = null
        val result = StopResult(
            file = resultFile,
            durationMs = duration,
            error = if (resultFile == null) (error ?: "stop_failed") else null,
            withAudio = withAudio
        )
        mainHandler.post { cb?.invoke(result) }
    }

    private fun drainVideoEncoderLocked(endOfStream: Boolean) {
        val encoder = videoEncoder ?: return
        val sink = muxerSink ?: return
        val info = MediaCodec.BufferInfo()
        val deadline = SystemClock.elapsedRealtime() + 2_000L
        var timeoutUs = if (endOfStream) 10_000L else 0L
        while (true) {
            val outIndex = try {
                encoder.dequeueOutputBuffer(info, timeoutUs)
            } catch (_: Throwable) {
                break
            }
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    if (SystemClock.elapsedRealtime() > deadline) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    sink.addTrack(VideoMuxerSink.Track.VIDEO, encoder.outputFormat)
                }
                outIndex >= 0 -> {
                    val size = if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) 0 else info.size
                    if (size > 0) {
                        val out = encoder.getOutputBuffer(outIndex)
                        if (out != null) {
                            out.position(info.offset)
                            out.limit(info.offset + size)
                            val data = ByteArray(size)
                            out.get(data)
                            sink.write(VideoMuxerSink.Track.VIDEO, data, info.presentationTimeUs, info.flags)
                        }
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) eosSeen = true
                    try {
                        encoder.releaseOutputBuffer(outIndex, false)
                    } catch (_: Throwable) {
                    }
                    if (eosSeen && endOfStream) break
                    if (!endOfStream) timeoutUs = 0L
                }
            }
        }
    }

    private fun releaseVideoEncoderLocked() {
        val encoder = videoEncoder ?: return
        videoEncoder = null
        try {
            encoder.stop()
        } catch (_: Throwable) {
        }
        try {
            encoder.release()
        } catch (_: Throwable) {
        }
        try {
            encoderInputSurface?.release()
        } catch (_: Throwable) {
        }
        encoderInputSurface = null
    }

    // ------------------------------------------------------------------ EGL·GL

    private fun initEglLocked(): Boolean {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay === EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

        val configAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] <= 0 || configs[0] == null
        ) {
            return false
        }
        eglConfig = configs[0]

        val contextAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(
            eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0
        )
        if (eglContext === EGL14.EGL_NO_CONTEXT) return false

        val pbufferAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        eglPbuffer = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufferAttribs, 0)
        if (eglPbuffer === EGL14.EGL_NO_SURFACE) return false
        if (!EGL14.eglMakeCurrent(eglDisplay, eglPbuffer, eglPbuffer, eglContext)) return false

        createProgramsLocked()
        watermarkTextureId = createTexture2DLocked()
        return cameraProgram != 0 && watermarkProgram != 0 && watermarkTextureId != 0
    }

    private fun createProgramsLocked() {
        cameraProgram = loadProgramLocked(CAMERA_VERTEX_SHADER, CAMERA_FRAGMENT_SHADER)
        if (cameraProgram != 0) {
            cameraPositionLoc = GLES20.glGetAttribLocation(cameraProgram, "aPosition")
            cameraTexCoordLoc = GLES20.glGetAttribLocation(cameraProgram, "aTexCoord")
            cameraMatrixLoc = GLES20.glGetUniformLocation(cameraProgram, "uTexMatrix")
            cameraSamplerLoc = GLES20.glGetUniformLocation(cameraProgram, "sTexture")
        }
        watermarkProgram = loadProgramLocked(WATERMARK_VERTEX_SHADER, WATERMARK_FRAGMENT_SHADER)
        if (watermarkProgram != 0) {
            watermarkPositionLoc = GLES20.glGetAttribLocation(watermarkProgram, "aPosition")
            watermarkTexCoordLoc = GLES20.glGetAttribLocation(watermarkProgram, "aTexCoord")
            watermarkSamplerLoc = GLES20.glGetUniformLocation(watermarkProgram, "sTexture")
        }
    }

    private fun attachEncoderSurfaceLocked(inputSurface: Surface): Boolean {
        val config = eglConfig ?: return false
        val surface = EGL14.eglCreateWindowSurface(
            eglDisplay, config, inputSurface, intArrayOf(EGL14.EGL_NONE), 0
        )
        if (surface == null || surface === EGL14.EGL_NO_SURFACE) return false
        if (!EGL14.eglMakeCurrent(eglDisplay, surface, surface, eglContext)) {
            try {
                EGL14.eglDestroySurface(eglDisplay, surface)
            } catch (_: Throwable) {
            }
            return false
        }
        eglEncoderSurface = surface
        GLES20.glViewport(0, 0, frameWidth, frameHeight)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        return true
    }

    private fun detachEncoderSurfaceLocked() {
        val surface = eglEncoderSurface
        if (surface === EGL14.EGL_NO_SURFACE || eglDisplay === EGL14.EGL_NO_DISPLAY) return
        eglEncoderSurface = EGL14.EGL_NO_SURFACE
        try {
            EGL14.eglMakeCurrent(eglDisplay, eglPbuffer, eglPbuffer, eglContext)
            EGL14.eglDestroySurface(eglDisplay, surface)
        } catch (_: Throwable) {
        }
    }

    private fun drawFrameLocked() {
        GLES20.glViewport(0, 0, frameWidth, frameHeight)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        // 1) 카메라 프레임: SurfaceTexture의 변환 행렬(회전·뒤집힘)을 그대로 적용해 세로 프레임에 꽉 채웁니다.
        GLES20.glUseProgram(cameraProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
        GLES20.glUniform1i(cameraSamplerLoc, 0)
        GLES20.glUniformMatrix4fv(cameraMatrixLoc, 1, false, stMatrix, 0)
        cameraPositionBuffer.position(0)
        GLES20.glVertexAttribPointer(cameraPositionLoc, 2, GLES20.GL_FLOAT, false, 0, cameraPositionBuffer)
        GLES20.glEnableVertexAttribArray(cameraPositionLoc)
        cameraTexCoordBuffer.position(0)
        GLES20.glVertexAttribPointer(cameraTexCoordLoc, 2, GLES20.GL_FLOAT, false, 0, cameraTexCoordBuffer)
        GLES20.glEnableVertexAttribArray(cameraTexCoordLoc)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        // 2) 워터마크: 프레임 맨 아래에 텍스처를 반투명 합성합니다(비트맵은 미리 곱해진 알파).
        if (watermarkTexHeight > 0 && watermarkTexWidth > 0) {
            val yTop = WatermarkTextureLayout.ndcTop(frameHeight, watermarkTexHeight)
            watermarkPositionBuffer.position(0)
            watermarkPositionBuffer.put(-1f).put(-1f)
            watermarkPositionBuffer.put(1f).put(-1f)
            watermarkPositionBuffer.put(-1f).put(yTop)
            watermarkPositionBuffer.put(1f).put(yTop)
            watermarkPositionBuffer.position(0)

            GLES20.glUseProgram(watermarkProgram)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, watermarkTextureId)
            GLES20.glUniform1i(watermarkSamplerLoc, 0)
            GLES20.glVertexAttribPointer(
                watermarkPositionLoc, 2, GLES20.GL_FLOAT, false, 0, watermarkPositionBuffer
            )
            GLES20.glEnableVertexAttribArray(watermarkPositionLoc)
            watermarkTexCoordBuffer.position(0)
            GLES20.glVertexAttribPointer(
                watermarkTexCoordLoc, 2, GLES20.GL_FLOAT, false, 0, watermarkTexCoordBuffer
            )
            GLES20.glEnableVertexAttribArray(watermarkTexCoordLoc)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GLES20.glDisable(GLES20.GL_BLEND)
        }
    }

    private fun createExternalTextureLocked(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val id = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id)
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE
        )
        GLES20.glTexParameteri(
            GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE
        )
        return id
    }

    private fun createTexture2DLocked(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        return textures[0]
    }

    private fun deleteTextureLocked(id: Int) {
        if (id == 0) return
        try {
            GLES20.glDeleteTextures(1, intArrayOf(id), 0)
        } catch (_: Throwable) {
        }
    }

    private fun deleteProgramLocked(id: Int) {
        if (id == 0) return
        try {
            GLES20.glDeleteProgram(id)
        } catch (_: Throwable) {
        }
    }

    private fun releaseGlLocked() {
        released = true
        try {
            cameraTexture?.setOnFrameAvailableListener(null)
        } catch (_: Throwable) {
        }
        detachEncoderSurfaceLocked()
        try {
            cameraSurface?.release()
        } catch (_: Throwable) {
        }
        try {
            cameraTexture?.release()
        } catch (_: Throwable) {
        }
        cameraSurface = null
        cameraTexture = null
        deleteTextureLocked(oesTextureId)
        oesTextureId = 0
        deleteTextureLocked(watermarkTextureId)
        watermarkTextureId = 0
        watermarkTexWidth = 0
        watermarkTexHeight = 0
        deleteProgramLocked(cameraProgram)
        cameraProgram = 0
        deleteProgramLocked(watermarkProgram)
        watermarkProgram = 0
        cameraWidth = 0
        cameraHeight = 0

        if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
            try {
                EGL14.eglMakeCurrent(
                    eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT
                )
            } catch (_: Throwable) {
            }
            if (eglPbuffer !== EGL14.EGL_NO_SURFACE) {
                try {
                    EGL14.eglDestroySurface(eglDisplay, eglPbuffer)
                } catch (_: Throwable) {
                }
            }
            if (eglContext !== EGL14.EGL_NO_CONTEXT) {
                try {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                } catch (_: Throwable) {
                }
            }
            try {
                EGL14.eglReleaseThread()
            } catch (_: Throwable) {
            }
            try {
                EGL14.eglTerminate(eglDisplay)
            } catch (_: Throwable) {
            }
        }
        eglPbuffer = EGL14.EGL_NO_SURFACE
        eglContext = EGL14.EGL_NO_CONTEXT
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglConfig = null
    }

    private fun loadProgramLocked(vertexSource: String, fragmentSource: String): Int {
        val vs = compileShaderLocked(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fs = compileShaderLocked(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES20.glDeleteShader(vs)
            if (fs != 0) GLES20.glDeleteShader(fs)
            return 0
        }
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (status[0] == 0) {
            GLES20.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShaderLocked(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private fun floatBufferOf(vararg values: Float): FloatBuffer {
            val buffer = ByteBuffer.allocateDirect(values.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
            buffer.put(values)
            buffer.position(0)
            return buffer
        }

        private const val CAMERA_VERTEX_SHADER = """
            uniform mat4 uTexMatrix;
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = (uTexMatrix * aTexCoord).xy;
            }
        """

        private const val CAMERA_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vTexCoord);
            }
        """

        private const val WATERMARK_VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = aTexCoord.xy;
            }
        """

        private const val WATERMARK_FRAGMENT_SHADER = """
            precision mediump float;
            varying vec2 vTexCoord;
            uniform sampler2D sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vTexCoord);
            }
        """
    }
}
