package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** core/TimeTrust.kt 단위 테스트(5케이스). */
class TimeTrustTest {

    @Test
    fun networkTimeWithoutWarnings_isVerified() {
        assertEquals(
            TimeTrust.VERIFIED,
            TimeTrust.of(ClockSource.ANDROID_NETWORK, wallClockChanged = false, deviceClockDisagrees = false)
        )
    }

    @Test
    fun offlineDeviceTime_isUnverified() {
        assertEquals(
            TimeTrust.UNVERIFIED,
            TimeTrust.of(ClockSource.DEVICE_OFFLINE, wallClockChanged = false, deviceClockDisagrees = false)
        )
    }

    @Test
    fun networkUnavailableDeviceTime_isUnverified() {
        assertEquals(
            TimeTrust.UNVERIFIED,
            TimeTrust.of(ClockSource.DEVICE_NETWORK_UNAVAILABLE, wallClockChanged = false, deviceClockDisagrees = false)
        )
    }

    @Test
    fun clockChanged_isAlwaysWarning() {
        assertEquals(
            TimeTrust.WARNING,
            TimeTrust.of(ClockSource.ANDROID_NETWORK, wallClockChanged = true, deviceClockDisagrees = false)
        )
        assertEquals(
            TimeTrust.WARNING,
            TimeTrust.of(ClockSource.DEVICE_OFFLINE, wallClockChanged = true, deviceClockDisagrees = false)
        )
    }

    @Test
    fun deviceClockDisagrees_isAlwaysWarning() {
        assertEquals(
            TimeTrust.WARNING,
            TimeTrust.of(ClockSource.ANDROID_NETWORK, wallClockChanged = false, deviceClockDisagrees = true)
        )
        assertEquals(
            TimeTrust.WARNING,
            TimeTrust.of(ClockSource.DEVICE_NETWORK_UNAVAILABLE, wallClockChanged = false, deviceClockDisagrees = true)
        )
    }

    @Test
    fun toTimeSource_mapsTrustLevelsToReportLabels() {
        assertEquals(TimeSource.NETWORK_VERIFIED, TimeTrust.VERIFIED.toTimeSource())
        assertEquals(TimeSource.DEVICE_UNVERIFIED, TimeTrust.UNVERIFIED.toTimeSource())
        assertEquals(TimeSource.CLOCK_CHANGED, TimeTrust.WARNING.toTimeSource())
    }

    @Test
    fun reportSource_mapsClockReadingAndTreatsMissingSourceAsUnknown() {
        assertEquals(
            TimeSource.NETWORK_VERIFIED,
            TimeTrust.reportSource(ClockSource.ANDROID_NETWORK, wallClockChanged = false, deviceClockDisagrees = false)
        )
        assertEquals(
            TimeSource.DEVICE_UNVERIFIED,
            TimeTrust.reportSource(ClockSource.DEVICE_OFFLINE, wallClockChanged = false, deviceClockDisagrees = false)
        )
        assertEquals(
            TimeSource.CLOCK_CHANGED,
            TimeTrust.reportSource(ClockSource.ANDROID_NETWORK, wallClockChanged = true, deviceClockDisagrees = false)
        )
        assertEquals(null, TimeTrust.reportSource(null, wallClockChanged = false, deviceClockDisagrees = false))
        assertEquals(
            TimeSource.CLOCK_CHANGED,
            TimeTrust.reportSource(null, wallClockChanged = false, deviceClockDisagrees = true)
        )
    }
}
