package com.brinworks.logiscam.core

/** Sampled together at CameraX delivery, not an exposure-time or security proof. */
enum class TimeSource { ANDROID_NETWORK, DEVICE_OFFLINE, DEVICE_NETWORK_UNAVAILABLE }

data class ClockReading(
    val epochMs: Long,
    val source: TimeSource,
    val networkOffsetMs: Long?,
    val wallClockChanged: Boolean,
    val deviceClockDisagrees: Boolean,
)

/** Session-local, main-thread tracker. Never persists or advances an old network sample. */
class CaptureClock(private val warningThresholdMs: Long = 2_000) {
    init { require(warningThresholdMs > 0) }

    private data class Anchor(val wallMs: Long, val elapsedMs: Long)
    private var anchor: Anchor? = null
    private var changedThisSession = false

    fun record(wallMs: Long, elapsedMs: Long, validatedNetwork: Boolean, networkMs: Long?): ClockReading {
        val prior = anchor
        if (prior == null || elapsedMs < prior.elapsedMs) {
            changedThisSession = false
        } else {
            val deltaMs = (wallMs - prior.wallMs) - (elapsedMs - prior.elapsedMs)
            if (outsideTolerance(deltaMs)) changedThisSession = true
        }
        anchor = Anchor(wallMs, elapsedMs)

        // Ignore even a present OS network clock when there is no validated connection.
        val currentNetworkMs = networkMs.takeIf { validatedNetwork }
        val networkOffsetMs = currentNetworkMs?.minus(wallMs)
        val source = when {
            currentNetworkMs != null -> TimeSource.ANDROID_NETWORK
            !validatedNetwork -> TimeSource.DEVICE_OFFLINE
            else -> TimeSource.DEVICE_NETWORK_UNAVAILABLE
        }
        return ClockReading(
            currentNetworkMs ?: wallMs,
            source,
            networkOffsetMs,
            changedThisSession,
            networkOffsetMs?.let(::outsideTolerance) == true,
        )
    }

    private fun outsideTolerance(deltaMs: Long): Boolean =
        deltaMs >= warningThresholdMs || deltaMs <= -warningThresholdMs
}
