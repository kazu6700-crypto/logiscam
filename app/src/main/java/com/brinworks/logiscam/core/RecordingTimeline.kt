package com.brinworks.logiscam.core

import java.util.Locale

/** 동영상 녹화 상태입니다. (v0.5.0) */
enum class RecordingState { IDLE, RECORDING, PAUSED, FINISHING }

/**
 * 동영상 녹화 상태 전이와 경과 시간(일시정지 제외) 계산입니다. (v0.5.0)
 *
 * - 시각은 `SystemClock.elapsedRealtime()` 같은 단조 시계(ms)를 넣습니다.
 * - 일시정지 동안 흐른 시간은 `pausedTotalMs`에 누적해 빼므로, 재개할 때 영상 타임스탬프(PTS)가
 *   건너뛰지 않고 멈춘 지점부터 이어집니다.
 * - 상태 전이가 맞지 않는 호출(예: IDLE에서 pause)은 아무것도 바꾸지 않고 false를 돌려줍니다.
 *
 * 전이: IDLE → RECORDING → PAUSED ⇄ RECORDING → FINISHING → IDLE(reset)
 */
class RecordingTimeline {

    @Volatile
    var state: RecordingState = RecordingState.IDLE
        private set

    private var startedAtMs: Long = 0L
    private var pausedAtMs: Long = 0L
    private var pausedTotalMs: Long = 0L
    private var durationMs: Long = 0L

    val isActive: Boolean
        get() = state == RecordingState.RECORDING || state == RecordingState.PAUSED

    val isPaused: Boolean
        get() = state == RecordingState.PAUSED

    /** 녹화를 시작합니다. IDLE일 때만 성공합니다. */
    @Synchronized
    fun start(nowMs: Long): Boolean {
        if (state != RecordingState.IDLE) return false
        startedAtMs = nowMs
        pausedAtMs = 0L
        pausedTotalMs = 0L
        durationMs = 0L
        state = RecordingState.RECORDING
        return true
    }

    /** 일시정지합니다. RECORDING일 때만 성공합니다. */
    @Synchronized
    fun pause(nowMs: Long): Boolean {
        if (state != RecordingState.RECORDING) return false
        pausedAtMs = nowMs
        state = RecordingState.PAUSED
        return true
    }

    /** 재개합니다. PAUSED일 때만 성공하며, 멈춰 있던 시간을 누적 오프셋에 더합니다. */
    @Synchronized
    fun resume(nowMs: Long): Boolean {
        if (state != RecordingState.PAUSED) return false
        pausedTotalMs += (nowMs - pausedAtMs).coerceAtLeast(0L)
        pausedAtMs = 0L
        state = RecordingState.RECORDING
        return true
    }

    /** 녹화를 끝냅니다. 최종 길이를 고정하고 FINISHING으로 바꿉니다. */
    @Synchronized
    fun stop(nowMs: Long): Boolean {
        if (state != RecordingState.RECORDING && state != RecordingState.PAUSED) return false
        durationMs = elapsedAtLocked(nowMs)
        state = RecordingState.FINISHING
        return true
    }

    /** 다음 녹화를 위해 IDLE로 되돌립니다. */
    @Synchronized
    fun reset() {
        state = RecordingState.IDLE
        startedAtMs = 0L
        pausedAtMs = 0L
        pausedTotalMs = 0L
        durationMs = 0L
    }

    /** 지금까지 녹화된 길이(ms). 일시정지 중이면 멈춘 시점의 길이를 유지합니다. */
    @Synchronized
    fun elapsedAt(nowMs: Long): Long = elapsedAtLocked(nowMs)

    private fun elapsedAtLocked(nowMs: Long): Long = when (state) {
        RecordingState.IDLE -> 0L
        RecordingState.RECORDING -> (nowMs - startedAtMs - pausedTotalMs).coerceAtLeast(0L)
        RecordingState.PAUSED -> (pausedAtMs - startedAtMs - pausedTotalMs).coerceAtLeast(0L)
        RecordingState.FINISHING -> durationMs
    }

    @Synchronized
    fun pausedTotal(): Long = pausedTotalMs

    @Synchronized
    fun duration(): Long = durationMs

    companion object {
        /**
         * 경과 시간 배지용 `MM:SS` 문자열입니다. 예 0 → `00:00`, 12_900 → `00:12`, 3_725_000 → `62:05`.
         * 음수는 0으로 보고, 1초 미만은 버립니다. 분은 99를 넘어도 두 자리 그대로 셉니다.
         */
        fun formatElapsed(elapsedMs: Long): String {
            val totalSeconds = (if (elapsedMs <= 0L) 0L else elapsedMs) / 1000L
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }
}
