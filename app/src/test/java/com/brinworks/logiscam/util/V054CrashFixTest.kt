package com.brinworks.logiscam.util

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * v0.5.4 크래시 회귀 테스트 — `LocationManager.getCurrentLocation(...)` 콜백이 null로 불려도 앱이 종료되지 않습니다.
 *
 * v0.5.3 브린폰 실기기 스택:
 * `java.lang.NullPointerException: Parameter specified as non-null is null: method
 *  LocationAddressProvider$requestSingleUpdate$1.accept, parameter location`
 * → 위치 서비스가 켜진 기기에서 `getCurrentLocation`이 위치를 못 받으면 `accept(null)`을 불러 메인 스레드가 종료됐습니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V054CrashFixTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("logiscam", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Suppress("UNCHECKED_CAST")
    private fun nullableConsumerOf(provider: LocationAddressProvider): java.util.function.Consumer<Location?> =
        provider.currentLocationConsumer as java.util.function.Consumer<Location?>

    @Test
    fun getCurrentLocationCallback_withNull_doesNotCrash() {
        val provider = LocationAddressProvider(context) {}
        val consumer = nullableConsumerOf(provider)

        // v0.5.3에서는 이 호출이 Kotlin 널 검사 NPE를 던져 앱이 종료됐습니다. 예외 없이 돌아와야 합니다.
        consumer.accept(null)

        assertFalse(provider.current().hasCoordinates)
        provider.shutdown()
    }

    @Test
    fun onCurrentLocation_withNull_isIgnored() {
        val provider = LocationAddressProvider(context) {}

        provider.onCurrentLocation(null)

        assertFalse(provider.current().hasCoordinates)
        provider.shutdown()
    }

    @Test
    fun getCurrentLocationCallback_withLocation_updatesSnapshot() {
        val provider = LocationAddressProvider(context) {}
        val consumer = nullableConsumerOf(provider)
        val now = System.currentTimeMillis()
        val location = Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 37.40712
            longitude = 127.53959
            time = now
        }

        consumer.accept(location)
        shadowOf(Looper.getMainLooper()).idle()

        val snapshot = provider.current()
        assertTrue(snapshot.hasCoordinates)
        assertEquals(37.40712, snapshot.latitude!!, 1e-6)
        assertEquals(127.53959, snapshot.longitude!!, 1e-6)
        assertNotNull(snapshot)
        provider.shutdown()
    }
}
