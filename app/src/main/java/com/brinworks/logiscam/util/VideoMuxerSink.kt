package com.brinworks.logiscam.util

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer

/**
 * 영상(H.264)·소리(AAC) 인코더 출력을 하나의 mp4 파일로 합칩니다. (v0.5.0)
 *
 * - MediaMuxer는 모든 트랙의 포맷이 추가된 뒤에만 start할 수 있습니다.
 *   그래서 늦게 오는 트랙(보통 소리)의 포맷이 준비될 때까지 샘플을 잠시 모아 두었다가,
 *   준비되면 PTS 순으로 flush하고 그 뒤로는 바로 씁니다.
 * - 영상 스레드(GL)와 소리 스레드가 함께 부르므로 모든 공개 메서드는 synchronized입니다.
 */
internal class VideoMuxerSink(val file: File, expectAudio: Boolean) {

    enum class Track { VIDEO, AUDIO }

    private data class Sample(val track: Track, val data: ByteArray, val ptsUs: Long, val flags: Int)

    private val muxer: MediaMuxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private var expectAudio = expectAudio
    private var videoTrack = -1
    private var audioTrack = -1
    private var started = false
    private var finished = false
    private var samplesWritten = 0L
    private val pending = ArrayList<Sample>()

    val wroteSamples: Boolean
        @Synchronized get() = samplesWritten > 0L

    @Synchronized
    fun setExpectAudio(value: Boolean) {
        expectAudio = value
        maybeStartLocked()
    }

    @Synchronized
    fun addTrack(track: Track, format: MediaFormat) {
        if (finished) return
        try {
            if (track == Track.VIDEO && videoTrack < 0) videoTrack = muxer.addTrack(format)
            if (track == Track.AUDIO && audioTrack < 0) audioTrack = muxer.addTrack(format)
        } catch (_: Throwable) {
            return
        }
        maybeStartLocked()
    }

    private fun maybeStartLocked() {
        if (started || finished) return
        if (videoTrack < 0) return
        if (expectAudio && audioTrack < 0) return
        try {
            muxer.start()
            started = true
            val ordered = pending.sortedBy { it.ptsUs }
            pending.clear()
            for (sample in ordered) writeLocked(sample)
        } catch (_: Throwable) {
            finished = true
            pending.clear()
        }
    }

    @Synchronized
    fun write(track: Track, data: ByteArray, ptsUs: Long, flags: Int) {
        if (finished || data.isEmpty()) return
        val sample = Sample(track, data, ptsUs, flags)
        if (!started) {
            pending.add(sample)
            if (pending.size > MAX_PENDING) pending.removeAt(0)
            return
        }
        writeLocked(sample)
    }

    private fun writeLocked(sample: Sample) {
        val trackIndex = if (sample.track == Track.VIDEO) videoTrack else audioTrack
        if (trackIndex < 0) return
        try {
            val info = MediaCodec.BufferInfo().apply {
                set(0, sample.data.size, sample.ptsUs, sample.flags)
            }
            muxer.writeSampleData(trackIndex, ByteBuffer.wrap(sample.data), info)
            samplesWritten++
        } catch (_: Throwable) {
            // 샘플 하나가 거절돼도 녹화 전체를 멈추지 않습니다.
        }
    }

    /** 모든 샘플을 쓰고 mp4를 닫습니다. 한 샘플도 쓰지 못했으면 false입니다. */
    @Synchronized
    fun finish(): Boolean {
        if (finished) return false
        // 오디오가 기대됐지만 끝내 포맷이 오지 않았으면(오디오 시작 실패) 영상만으로 시작합니다.
        if (!started && videoTrack >= 0) {
            expectAudio = false
            maybeStartLocked()
        }
        finished = true
        var stopped = false
        try {
            if (started) {
                muxer.stop()
                stopped = true
            }
        } catch (_: Throwable) {
            stopped = false
        }
        try {
            muxer.release()
        } catch (_: Throwable) {
        }
        pending.clear()
        return stopped && samplesWritten > 0L
    }

    /** 녹화를 버리고 muxer를 정리합니다. */
    @Synchronized
    fun abort() {
        if (finished) return
        finished = true
        try {
            if (started) muxer.stop()
        } catch (_: Throwable) {
        }
        try {
            muxer.release()
        } catch (_: Throwable) {
        }
        pending.clear()
    }

    companion object {
        private const val MAX_PENDING = 300
    }
}
