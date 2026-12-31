package com.brinworks.logiscam.util

import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.OsmAddress
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

/**
 * v0.6.7: 중국어(zh-CN)·몽골어(mn) 주소를 위한 보조 역지오코딩(Nominatim)을
 * **실제 네트워크 없이 바꿔 끼울 수 있도록** 인터페이스로 분리했습니다.
 * [LocationAddressProvider]는 이 인터페이스만 알고, 테스트는 가짜 구현을 주입합니다.
 */
fun interface OsmReverseFallback {
    /**
     * [lat]·[lon]의 짧은 행정구역 주소를 [language] 문자로 돌려줍니다.
     * 보조 조회 대상이 아니거나, 실패·타임아웃·비해당 문자면 null입니다.
     */
    fun reverse(lat: Double, lon: Double, language: AppLanguage): String?
}

/**
 * 무료 OpenStreetMap Nominatim 역지오코딩 클라이언트입니다. (v0.6.7)
 *
 * - **정책 준수**: 의미 있는 `User-Agent`([OsmAddress.USER_AGENT]) · 최소 요청 간격 2초([NominatimReverseFallback] 공유 카운터) ·
 *   짧은 타임아웃(연결 3.5초 · 읽기 3.5초) · 실패해도 예외를 밖으로 던지지 않고 null.
 * - 응답(JSON) 파싱·문자 판별은 순수 계산 [OsmAddress]가 합니다.
 * - 결과가 목표 문자(중국어 한자 / 몽골어 키릴)를 담지 못하면 null을 돌려주어, 공급자가 기존 Google 결과를 유지합니다.
 */
class NominatimReverseFallback(
    private val fetcher: Fetcher = UrlConnectionFetcher,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : OsmReverseFallback {

    /** 실제 HTTP GET을 대신하는 함수입니다(테스트에서 가짜 구현 주입). */
    fun interface Fetcher {
        /** [url]을 [userAgent] 헤더로 GET해서 본문을 돌려줍니다. 실패하면 null. */
        fun get(url: String, userAgent: String): String?
    }

    override fun reverse(lat: Double, lon: Double, language: AppLanguage): String? {
        val url = OsmAddress.reverseUrl(lat, lon, language) ?: return null
        if (!tryAcquire(clock())) return null
        val body = try {
            fetcher.get(url, OsmAddress.USER_AGENT)
        } catch (_: Throwable) {
            null
        }
        val formatted = OsmAddress.formatResponse(body, language) ?: return null
        return formatted.takeIf { OsmAddress.matchesLanguage(language, it) }
    }

    /** 실제 `HttpURLConnection`으로 GET합니다. 리다이렉트는 따르지 않고 2xx만 성공으로 봅니다. */
    object UrlConnectionFetcher : Fetcher {
        override fun get(url: String, userAgent: String): String? {
            var connection: HttpURLConnection? = null
            return try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = OsmAddress.CONNECT_TIMEOUT_MS
                    readTimeout = OsmAddress.READ_TIMEOUT_MS
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Accept", "application/json")
                }
                if (connection.responseCode !in 200..299) return null
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (_: Throwable) {
                null
            } finally {
                try {
                    connection?.disconnect()
                } catch (_: Throwable) {
                }
            }
        }
    }

    companion object {
        /** 앱 전체에서 공유하는 마지막 요청 시각(ms). 2초에 1회만 Nominatim을 부릅니다. */
        private val lastRequestAt = AtomicLong(0L)

        /** 테스트에서 요청 간격 제한을 초기화합니다. */
        fun resetThrottleForTests() {
            lastRequestAt.set(0L)
        }

        /** 지금 요청해도 되는지 확인하고, 되면 시각을 기록합니다(원자적 compare-and-set). */
        private fun tryAcquire(now: Long): Boolean {
            while (true) {
                val last = lastRequestAt.get()
                if (!OsmAddress.throttleAllows(last, now)) return false
                if (lastRequestAt.compareAndSet(last, now)) return true
            }
        }
    }
}
