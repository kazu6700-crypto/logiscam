package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** core/TimeTrust.kt 단위 테스트(5케이스). */
class TimeTrustTest {

    @Test
    fun networkTimeWithoutWarnings_isVerified() {
        assertEquals(
            TimeTrust.VERIFIED,
            TimeTrust.of(TimeSource.ANDROID_NETWORK, wallClockChanged = false, deviceClockDisagrees = false)
        )
    }

    @Test
    fun offlineDeviceTime_isUnverified() {
        assertEquals(
            TimeTrust.UNVERIFIED,
            TimeTrust.of(TimeSource.DEVICE_OFFLINE, wallClockChanged = false, deviceClockDisagrees = false)
        )
    }

    @Test
    fun networkUnavailableDeviceTime_isUnverified() {
        assertEquals(
            TimeTrust.UNVERIFIED,
            TimeTrust.of(TimeSource.DEVICE_NETWORK_UNAVAILABLE, wallClockChanged = false, deviceClockDisagrees = false)
        )
    }

    @Test
    fun clockChanged_isAlwaysWarning() {
        assertEquals(
            TimeTrust.WARNING,
            TimeTrust.of(TimeSource.ANDROID_NETWORK, wallClockChanged = true, deviceClockDisagrees = false)
        )
        assertEquals(
            TimeTrust.WARNING,
            TimeTrust.of(TimeSource.DEVICE_OFFLINE, wallClockChanged = true, deviceClockDisagrees = false)
        )
    }

    @Test
    fun deviceClockDisagrees_isAlwaysWarning() {
        assertEquals(
            TimeTrust.WARNING,
            TimeTrust.of(TimeSource.ANDROID_NETWORK, wallClockChanged = false, deviceClockDisagrees = true)
        )
        assertEquals(
            TimeTrust.WARNING,
            TimeTrust.of(TimeSource.DEVICE_NETWORK_UNAVAILABLE, wallClockChanged = false, deviceClockDisagrees = true)
        )
    }
}
