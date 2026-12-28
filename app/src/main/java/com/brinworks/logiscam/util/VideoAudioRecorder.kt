package com.brinworks.logiscam.util

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.SystemClock
import com.brinworks.logiscam.core.RecordingState
import com.brinworks.logiscam.core.RecordingTimeline

/**
 * 마이크 PCM을 AAC-LC(44.1kHz 모노, 128kbps)로 인코딩해 영상과 합칩니다. (v0.5.0)
 *
 * - RECORD_AUDIO 권한이 없거나 AudioRecord를 열지 못하면 [start]가 false를 돌려주고,
 *   영상은 무음으로 계속 녹화합니다.
 * - 일시정지 중(타임라인 상태가 RECORDING이 아닐 때)에는 읽은 소리를 버리고,
 *   PTS는 [RecordingTimeline.elapsedAt] 기준이라 재개할 때 소리 타임스탬프도 끊기지 않습니다.
 */
internal class VideoAudioRecorder(
    private val sink: VideoMuxerSink,
    private val timeline: RecordingTimeline
) {

    private var audioRecord: AudioRecord? = null
    private var encoder: MediaCodec? = null
    private var thread: Thread? = null

    @Volatile
    private var running = false

    @Volatile
    private var lastPtsUs: Long = 0L

    private var bufferSize = 0

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        return try {
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) return false

            val record = openRecord(minBuffer) ?: return false
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, MAX_INPUT_SIZE)
            }
            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()

            audioRecord = record
            encoder = codec
            bufferSize = maxOf(minBuffer * 2, (SAMPLE_RATE / 10) * 2)
            running = true
            lastPtsUs = 0L
            record.startRecording()
            val worker = Thread({ recordLoop(record, codec) }, "LincamVideoAudio")
            worker.start()
            thread = worker
            true
        } catch (_: Throwable) {
            release()
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun openRecord(minBuffer: Int): AudioRecord? {
        val size = maxOf(minBuffer * 2, (SAMPLE_RATE / 10) * 2)
        // 캠코더 소스를 먼저 시도하고, 기기가 거절하면 일반 마이크로 엽니다.
        for (source in listOf(MediaRecorder.AudioSource.CAMCORDER, MediaRecorder.AudioSource.MIC)) {
            val record = try {
                AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    size
                )
            } catch (_: Throwable) {
                null
            } ?: continue
            if (record.state == AudioRecord.STATE_INITIALIZED) return record
            runCatching { record.release() }
        }
        return null
    }

    private fun recordLoop(record: AudioRecord, codec: MediaCodec) {
        val pcm = ByteArray(bufferSize)
        val info = MediaCodec.BufferInfo()
        try {
            while (running) {
                val read = try {
                    record.read(pcm, 0, pcm.size)
                } catch (_: Throwable) {
                    -1
                }
                if (read <= 0) {
                    if (!running) break
                    continue
                }
                if (timeline.state != RecordingState.RECORDING) continue
                val now = SystemClock.elapsedRealtime()
                var ptsUs = timeline.elapsedAt(now) * 1000L
                var offset = 0
                while (offset < read) {
                    val inIndex = codec.dequeueInputBuffer(INPUT_TIMEOUT_US)
                    if (inIndex < 0) break
                    val input = codec.getInputBuffer(inIndex) ?: break
                    input.clear()
                    val chunk = minOf(input.remaining(), read - offset)
                    if (chunk <= 0) break
                    input.put(pcm, offset, chunk)
                    codec.queueInputBuffer(inIndex, 0, chunk, ptsUs, 0)
                    lastPtsUs = ptsUs
                    offset += chunk
                    // 모노 16비트(2바이트/샘플) 기준으로 다음 조각의 PTS를 올립니다.
                    ptsUs += chunk.toLong() * 1_000_000L / (SAMPLE_RATE.toLong() * 2L)
                }
                drain(codec, info, endOfStream = false)
            }
            sendEndOfStream(codec)
            drain(codec, info, endOfStream = true)
        } catch (_: Throwable) {
            // 녹화 정지 중 예외는 정리 단계에서 흡수합니다.
        }
    }

    private fun sendEndOfStream(codec: MediaCodec) {
        try {
            val inIndex = codec.dequeueInputBuffer(INPUT_TIMEOUT_US)
            if (inIndex >= 0) {
                codec.queueInputBuffer(inIndex, 0, 0, lastPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
        } catch (_: Throwable) {
        }
    }

    private fun drain(codec: MediaCodec, info: MediaCodec.BufferInfo, endOfStream: Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 1_500L
        var eos = false
        while (true) {
            val outIndex = try {
                codec.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)
            } catch (_: Throwable) {
                break
            }
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream || SystemClock.elapsedRealtime() > deadline) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    sink.addTrack(VideoMuxerSink.Track.AUDIO, codec.outputFormat)
                }
                outIndex >= 0 -> {
                    val size = if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) 0 else info.size
                    if (size > 0) {
                        val out = codec.getOutputBuffer(outIndex)
                        if (out != null) {
                            out.position(info.offset)
                            out.limit(info.offset + size)
                            val data = ByteArray(size)
                            out.get(data)
                            sink.write(VideoMuxerSink.Track.AUDIO, data, info.presentationTimeUs, info.flags)
                        }
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) eos = true
                    try {
                        codec.releaseOutputBuffer(outIndex, false)
                    } catch (_: Throwable) {
                    }
                    if (eos) break
                }
            }
        }
    }

    /** 녹화 정지: 읽기·인코딩 스레드를 멈추고 자원을 해제합니다. */
    fun stop() {
        running = false
        try {
            audioRecord?.stop()
        } catch (_: Throwable) {
        }
        val worker = thread
        if (worker != null) {
            try {
                worker.join(1_200L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        thread = null
        try {
            encoder?.stop()
        } catch (_: Throwable) {
        }
        release()
    }

    private fun release() {
        running = false
        try {
            thread?.join(200L)
        } catch (_: Throwable) {
        }
        thread = null
        try {
            encoder?.release()
        } catch (_: Throwable) {
        }
        encoder = null
        try {
            audioRecord?.release()
        } catch (_: Throwable) {
        }
        audioRecord = null
    }

    companion object {
        const val SAMPLE_RATE = 44_100
        const val BIT_RATE = 128_000
        private const val MAX_INPUT_SIZE = 16_384
        private const val INPUT_TIMEOUT_US = 10_000L
    }
}
