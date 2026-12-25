package com.brinworks.logiscam.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import com.brinworks.logiscam.core.CaptureClock
import com.brinworks.logiscam.core.ClockReading
import java.time.DateTimeException

/** Uses Android's public OS network clock on API 33+, without any app NTP or internet traffic. */
object AndroidCaptureClock {
    private val tracker = CaptureClock()

    /** Call only on the main thread. No claim of a fresh NTP query for this photo. */
    fun read(context: Context): ClockReading {
        val validated = try {
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            val network = connectivity?.activeNetwork
            network != null && connectivity.getNetworkCapabilities(network)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        } catch (_: SecurityException) {
            false
        }
        val wall = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        val network = if (validated && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                SystemClock.currentNetworkTimeClock().millis()
            } catch (_: DateTimeException) {
                null  // No OS network time signal yet.
            }
        } else null
        return tracker.record(wall, elapsed, validated, network)
    }
}
