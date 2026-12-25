package com.brinworks.logiscam.core

/**
 * 촬영 순간 시각을 어디서 읽었는지 구분합니다(OS 네트워크 시각 / 오프라인 기기 시계 / 네트워크 확인 불가 기기 시계).
 * Sampled together at CameraX delivery, not an exposure-time or security proof.
 * 보고서에 적는 3단계 시간 출처([TimeSource])는 [TimeTrust]를 거쳐 매핑합니다.
 */
enum class ClockSource { ANDROID_NETWORK, DEVICE_OFFLINE, DEVICE_NETWORK_UNAVAILABLE }

data class ClockReading(
    val epochMs: Long,
    val source: ClockSource,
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
            currentNetworkMs != null -> ClockSource.ANDROID_NETWORK
            !validatedNetwork -> ClockSource.DEVICE_OFFLINE
            else -> ClockSource.DEVICE_NETWORK_UNAVAILABLE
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
