package com.brinworks.logiscam.core

import org.junit.Assert.*
import org.junit.Test

class CaptureClockTest {
    private val wall = 1_795_000_000_000L

    @Test fun networkPreferredAndOffsetRetained() {
        val reading = CaptureClock().record(wall, 100, true, wall + 400)
        assertEquals(wall + 400, reading.epochMs)
        assertEquals(ClockSource.ANDROID_NETWORK, reading.source)
        assertEquals(400L, reading.networkOffsetMs)
        assertFalse(reading.deviceClockDisagrees)
    }

    @Test fun offlineUsesCurrentWallClockNotPreviouslySeenNetworkTime() {
        val clock = CaptureClock()
        clock.record(wall, 100, true, wall + 400)
        val reading = clock.record(wall + 5_000, 5_100, false, null)
        assertEquals(wall + 5_000, reading.epochMs)
        assertEquals(ClockSource.DEVICE_OFFLINE, reading.source)
        assertNull(reading.networkOffsetMs)
    }

    @Test fun offlineIgnoresOsCachedNetworkTimeEvenIfPassed() {
        val reading = CaptureClock().record(wall, 100, false, wall + 400)
        assertEquals(wall, reading.epochMs)
        assertEquals(ClockSource.DEVICE_OFFLINE, reading.source)
    }

    @Test fun connectedWithoutClockUsesDistinctUnverifiedFallback() {
        val reading = CaptureClock().record(wall, 100, true, null)
        assertEquals(ClockSource.DEVICE_NETWORK_UNAVAILABLE, reading.source)
        assertEquals(wall, reading.epochMs)
        assertNull(reading.networkOffsetMs)
    }

    @Test fun normalPassageIncludingSleepDoesNotFlagChange() {
        val clock = CaptureClock()
        clock.record(wall, 100, false, null)
        assertFalse(clock.record(wall + 3_600_000, 3_600_100, false, null).wallClockChanged)
    }

    @Test fun forwardSetAtBoundaryFlagsEvenOffline() {
        val clock = CaptureClock()
        clock.record(wall, 100, false, null)
        assertTrue(clock.record(wall + 3_000, 1_100, false, null).wallClockChanged)
    }

    @Test fun backwardSetFlagsAndWarningRemainsForSession() {
        val clock = CaptureClock()
        clock.record(wall, 100, false, null)
        assertTrue(clock.record(wall - 3_000, 1_100, false, null).wallClockChanged)
        assertTrue(clock.record(wall - 2_000, 2_100, false, null).wallClockChanged)
    }

    @Test fun offsetFlagsDisagreementWithoutClaimingClockChange() {
        val reading = CaptureClock().record(wall, 100, true, wall - 2_000)
        assertTrue(reading.deviceClockDisagrees)
        assertFalse(reading.wallClockChanged)
        assertEquals(-2_000L, reading.networkOffsetMs)
    }

    @Test fun networkOffsetChangeAloneIsNotDeviceClockChange() {
        val clock = CaptureClock()
        clock.record(wall, 100, true, wall)
        val reading = clock.record(wall + 1_000, 1_100, true, wall + 61_000)
        assertFalse(reading.wallClockChanged)
        assertTrue(reading.deviceClockDisagrees)
    }

    @Test fun rebootResetsAnchorWarningAndNeverReusesOldNetworkSample() {
        val clock = CaptureClock()
        clock.record(wall, 120_000, true, wall + 400)
        assertTrue(clock.record(wall + 8_000, 121_000, false, null).wallClockChanged)
        val afterBoot = clock.record(wall + 60_000, 20, false, null)
        assertFalse(afterBoot.wallClockChanged)
        assertNull(afterBoot.networkOffsetMs)
        assertEquals(wall + 60_000, afterBoot.epochMs)
        assertTrue(clock.record(wall + 66_000, 1_020, false, null).wallClockChanged)
    }

    @Test fun subThresholdSkewAndTimezoneDisplayDoNotFlagJump() {
        val clock = CaptureClock()
        clock.record(wall, 100, false, null)
        assertFalse(clock.record(wall + 2_999, 1_100, true, wall + 1_000).wallClockChanged)
    }
}
