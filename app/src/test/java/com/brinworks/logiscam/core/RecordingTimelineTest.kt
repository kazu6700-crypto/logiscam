package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.0 녹화 상태 전이·일시정지 누적 오프셋·경과 시간 MM:SS 포맷 테스트. */
class RecordingTimelineTest {

    @Test
    fun initialState_isIdleAtZero() {
        val t = RecordingTimeline()
        assertEquals(RecordingState.IDLE, t.state)
        assertFalse(t.isActive)
        assertFalse(t.isPaused)
        assertEquals(0L, t.elapsedAt(123_456L))
        assertEquals("00:00", RecordingTimeline.formatElapsed(t.elapsedAt(123_456L)))
    }

    @Test
    fun recording_elapsedGrowsWithMonotonicClock() {
        val t = RecordingTimeline()
        assertTrue(t.start(1_000L))
        assertEquals(RecordingState.RECORDING, t.state)
        assertTrue(t.isActive)
        assertEquals(0L, t.elapsedAt(1_000L))
        assertEquals(3_500L, t.elapsedAt(4_500L))
        assertEquals("00:03", RecordingTimeline.formatElapsed(t.elapsedAt(4_500L)))
    }

    @Test
    fun pauseFreezesElapsedAndResumeOffsetsPausedDuration() {
        val t = RecordingTimeline()
        t.start(1_000L)
        assertEquals(4_000L, t.elapsedAt(5_000L))

        assertTrue(t.pause(5_000L))
        assertEquals(RecordingState.PAUSED, t.state)
        assertTrue(t.isPaused)
        // 일시정지 중에는 시간이 흘러도 녹화 길이가 늘지 않습니다.
        assertEquals(4_000L, t.elapsedAt(9_000L))
        assertEquals(4_000L, t.elapsedAt(20_000L))

        // 재개하면 멈춰 있던 4초(5_000~9_000)를 빼고 이어집니다.
        assertTrue(t.resume(9_000L))
        assertEquals(RecordingState.RECORDING, t.state)
        assertEquals(4_000L, t.pausedTotal())
        assertEquals(4_000L, t.elapsedAt(9_000L))
        assertEquals(5_000L, t.elapsedAt(10_000L))

        // 여러 번 일시정지해도 누적 오프셋이 합산됩니다.
        t.pause(10_000L) // elapsed 5_000
        t.resume(11_500L) // +1_500
        assertEquals(5_500L, t.pausedTotal())
        assertEquals(5_000L, t.elapsedAt(11_500L))
        assertEquals(5_250L, t.elapsedAt(11_750L))
    }

    @Test
    fun stopLocksDurationAndFinishResetsToIdle() {
        val t = RecordingTimeline()
        t.start(1_000L)
        t.pause(5_000L)
        t.resume(9_000L)
        assertTrue(t.stop(12_000L))
        assertEquals(RecordingState.FINISHING, t.state)
        assertFalse(t.isActive)
        assertEquals(7_000L, t.duration())
        assertEquals(7_000L, t.elapsedAt(99_000L))
        assertEquals("00:07", RecordingTimeline.formatElapsed(t.duration()))

        t.reset()
        assertEquals(RecordingState.IDLE, t.state)
        assertEquals(0L, t.duration())
        assertEquals(0L, t.elapsedAt(99_000L))
    }

    @Test
    fun stopWhilePaused_usesFrozenElapsed() {
        val t = RecordingTimeline()
        t.start(0L)
        t.pause(2_500L)
        assertTrue(t.stop(8_000L))
        assertEquals(2_500L, t.duration())
        assertEquals("00:02", RecordingTimeline.formatElapsed(t.duration()))
    }

    @Test
    fun invalidTransitions_areIgnored() {
        val t = RecordingTimeline()
        assertFalse(t.pause(100L))
        assertFalse(t.resume(200L))
        assertFalse(t.stop(300L))
        assertEquals(RecordingState.IDLE, t.state)

        assertTrue(t.start(1_000L))
        assertFalse(t.start(2_000L))
        assertFalse(t.resume(2_000L))
        assertTrue(t.pause(3_000L))
        assertFalse(t.pause(3_500L))
        assertTrue(t.resume(4_000L))
        assertTrue(t.stop(5_000L))
        assertFalse(t.stop(6_000L))
        assertFalse(t.pause(6_000L))
        assertFalse(t.start(7_000L))
    }

    @Test
    fun formatElapsed_isMmSsFlooredWithNegativeClamp() {
        assertEquals("00:00", RecordingTimeline.formatElapsed(0L))
        assertEquals("00:00", RecordingTimeline.formatElapsed(-5_000L))
        assertEquals("00:00", RecordingTimeline.formatElapsed(999L))
        assertEquals("00:01", RecordingTimeline.formatElapsed(1_000L))
        assertEquals("00:12", RecordingTimeline.formatElapsed(12_999L))
        assertEquals("00:59", RecordingTimeline.formatElapsed(59_999L))
        assertEquals("01:00", RecordingTimeline.formatElapsed(60_000L))
        assertEquals("59:59", RecordingTimeline.formatElapsed(3_599_000L))
        // 99분이 넘어도 두 자리 분으로 그대로 셉니다.
        assertEquals("62:05", RecordingTimeline.formatElapsed(3_725_000L))
        assertEquals("100:00", RecordingTimeline.formatElapsed(6_000_000L))
    }
}
