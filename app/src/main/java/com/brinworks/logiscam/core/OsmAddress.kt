package com.brinworks.logiscam.core

import java.util.Locale

/**
 * v0.6.7: 중국어(zh-CN)·몽골어(mn) 스탬프 주소를 위한 **무료 OpenStreetMap Nominatim 역지오코딩 보조 조회**의
 * 순수 계산(파싱·문자 판별·URL·요청 간격)입니다. 네트워크 호출은 [com.brinworks.logiscam.util.NominatimReverseFallback]이 합니다.
 *
 * 왜 필요한가:
 * - Google `Geocoder`는 앱 언어를 `zh-CN`·`mn`으로 넘겨도 한국 주소를 **영문 로마자**로만 돌려줍니다
 *   (v0.6.6 실기기 zh-CN 화면: `Gyeonggi-do Icheon ...`). 그래서 중국어·몽골어 화면에서는
 *   해당 문자가 하나도 없으면(한자 없음 / 키릴 없음) **보조로** Nominatim을 한 번 더 부릅니다.
 * - `ko`·`en`은 기존 Google `Geocoder`만 씁니다(빠르고 정확). Nominatim을 부르지 않습니다.
 *
 * Nominatim 사용 정책(https://operations.osmfoundation.org/policies/nominatim/):
 * - 의미 있는 `User-Agent`를 붙입니다([USER_AGENT]). 다른 서비스·제품 브랜드 이름은 넣지 않고 앱 이름·버전·연락처만 씁니다.
 * - 과도한 호출을 막으려 최소 요청 간격([MIN_INTERVAL_MS] = 2초)을 지키고, 짧은 타임아웃(3.5초)을 씁니다.
 * - 결과가 목표 문자(한자 / 키릴)를 담지 못하면 실패로 보고 기존 Google 결과로 안전하게 돌아갑니다.
 */
object OsmAddress {

    /** Nominatim 역지오코딩 엔드포인트(https, 무료). */
    const val ENDPOINT = "https://nominatim.openstreetmap.org/reverse"

    /** 정책이 요구하는 의미 있는 User-Agent(앱 이름·버전·연락처). 다른 서비스 브랜드 이름은 쓰지 않습니다. */
    const val USER_AGENT = "LinCam-TimestampCamera/0.10.0 (Android; contact: brinworks.dev)"

    /** 시·도 / 시·군 / 읍·면·리 행정구역 수준 — zoom=14에서 도·시·읍·면·리까지 큰 순서로 돌려줍니다. */
    const val ZOOM = 14

    /** 같은 앱에서 Nominatim을 다시 부르기까지 최소 간격(밀리초). */
    const val MIN_INTERVAL_MS = 2_000L

    /** 연결 타임아웃(밀리초) — 정책상 짧게(3~4초). */
    const val CONNECT_TIMEOUT_MS = 3_500

    /** 읽기 타임아웃(밀리초) — 정책상 짧게(3~4초). */
    const val READ_TIMEOUT_MS = 3_500

    private val HAN = Regex("[\\u4E00-\\u9FFF]")
    private val CYRILLIC = Regex("[\\u0400-\\u04FF]")

    /**
     * v0.6.7: Nominatim `address` 객체에서 주소로 쓸 행정구역 키를 **큰 단위 → 작은 단위** 순으로 적은 목록입니다.
     * `country`·`country_code`·`postcode`·`road`는 스탬프 주소에 쓰지 않습니다.
     */
    private val ADMIN_KEYS = listOf(
        "province", "state", "region",
        "city", "county", "municipality",
        "city_district", "district", "borough", "town",
        "suburb", "quarter", "neighbourhood", "village", "hamlet"
    )

    /** 한자(중국어 간체·번체, U+4E00~U+9FFF)가 하나라도 들어 있는지. */
    fun hasHan(text: String?): Boolean = !text.isNullOrEmpty() && HAN.containsMatchIn(text)

    /** 키릴 문자(몽골어 Ө·Ү·Ё 포함 U+0400~U+04FF)가 하나라도 들어 있는지. */
    fun hasCyrillic(text: String?): Boolean = !text.isNullOrEmpty() && CYRILLIC.containsMatchIn(text)

    /** 보조 조회(Nominatim)를 쓰는 언어인지 — 중국어·몽골어만 해당합니다. */
    fun usesSecondaryLookup(language: AppLanguage): Boolean =
        language == AppLanguage.CHINESE || language == AppLanguage.MONGOLIAN

    /** Nominatim `accept-language` 값입니다. zh-CN / mn, 나머지 언어는 null입니다. */
    fun acceptLanguage(language: AppLanguage): String? = when (language) {
        AppLanguage.CHINESE -> "zh-CN"
        AppLanguage.MONGOLIAN -> "mn"
        else -> null
    }

    /**
     * Google `Geocoder` 결과가 목표 문자로 오지 않았을 때만(중국어: 한자 없음, 몽골어: 키릴 없음)
     * Nominatim을 보조로 부릅니다. 결과가 없거나(null) 다른 문자뿐일 때도 포함입니다.
     */
    fun needsSecondaryLookup(language: AppLanguage, googleAddress: String?): Boolean = when (language) {
        AppLanguage.CHINESE -> !hasHan(googleAddress)
        AppLanguage.MONGOLIAN -> !hasCyrillic(googleAddress)
        else -> false
    }

    /** [address]가 [language]가 원하는 문자를 담고 있는지(중국어: 한자, 몽골어: 키릴). */
    fun matchesLanguage(language: AppLanguage, address: String?): Boolean {
        if (address.isNullOrBlank()) return false
        return when (language) {
            AppLanguage.CHINESE -> hasHan(address)
            AppLanguage.MONGOLIAN -> hasCyrillic(address)
            else -> true
        }
    }

    /**
     * 최종으로 스탬프에 찍을 주소를 고릅니다.
     * - 보조 조회 대상 언어가 아니면(ko/en) 언제나 Google 결과 그대로입니다.
     * - Google 결과가 이미 목표 문자면 Google 결과를 그대로 씁니다(Nominatim을 부르지 않은 것과 같음).
     * - Google 결과가 목표 문자가 아니고 Nominatim 결과가 목표 문자를 담고 있으면 Nominatim 결과를 씁니다.
     * - 그 밖에는(타임아웃·오프라인·비해당 문자) 기존 Google 결과로 안전하게 돌아갑니다.
     *   둘 다 없으면 null이며, 스탬프는 위경도 폴백을 그립니다.
     */
    fun chooseAddress(language: AppLanguage, googleAddress: String?, nominatimAddress: String?): String? {
        if (!usesSecondaryLookup(language)) return googleAddress
        if (!needsSecondaryLookup(language, googleAddress)) return googleAddress
        val osm = nominatimAddress?.trim()?.takeIf { it.isNotEmpty() }
        return if (matchesLanguage(language, osm)) osm else googleAddress
    }

    /**
     * Nominatim 역지오코딩 요청 URL입니다.
     * 예: `https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=37.40712&lon=127.53959&accept-language=zh-CN&zoom=14`
     * 보조 조회 대상이 아닌 언어(ko/en)는 null입니다.
     */
    fun reverseUrl(lat: Double, lon: Double, language: AppLanguage): String? {
        if (!lat.isFinite() || !lon.isFinite()) return null
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) return null
        val accept = acceptLanguage(language) ?: return null
        return String.format(
            Locale.ROOT,
            "%s?format=jsonv2&lat=%.5f&lon=%.5f&accept-language=%s&zoom=%d",
            ENDPOINT, lat, lon, accept, ZOOM
        )
    }

    /**
     * 최소 요청 간격([MIN_INTERVAL_MS])을 지켰는지 판단합니다.
     * [lastRequestAtMillis]가 0 이하이면(아직 한 번도 요청 안 함) 언제나 true입니다.
     * 기기 시계가 뒤로 간 경우(now < last)에는 막지 않습니다.
     */
    fun throttleAllows(
        lastRequestAtMillis: Long,
        nowMillis: Long,
        minIntervalMs: Long = MIN_INTERVAL_MS
    ): Boolean {
        if (lastRequestAtMillis <= 0L) return true
        if (nowMillis < lastRequestAtMillis) return true
        return nowMillis - lastRequestAtMillis >= minIntervalMs
    }

    /**
     * Nominatim `address` 조각(예: `province`=京畿道, `city`=利川市, `town`=栢沙面, `village`=모전리)을
     * 짧은 행정구역 주소로 만듭니다. 큰 단위 → 작은 단위 순이며, 비었거나 숫자가 들어간 조각·서로 겹치는 조각은 뺍니다.
     * 중국어는 공백으로, 몽골어는 `, `로 잇습니다. 만들 수 없으면 null입니다.
     */
    fun formatAddress(
        addressFields: Map<String, String>,
        language: AppLanguage = AppLanguage.CHINESE
    ): String? {
        val out = ArrayList<String>(4)
        for (key in ADMIN_KEYS) {
            val part = addressFields[key]?.trim().orEmpty()
            if (part.isEmpty()) continue
            if (part.any { it.isDigit() }) continue
            // `韩国 / 南韓`처럼 두 이름을 슬래시로 묶은 값은 행정구역 조각이 아닙니다.
            if (part.contains("/")) continue
            if (out.any { it == part || it.contains(part) || part.contains(it) }) continue
            out += part
        }
        if (out.isEmpty()) return null
        return out.joinToString(if (language == AppLanguage.MONGOLIAN) ", " else " ")
    }

    /**
     * Nominatim jsonv2 응답 전체에서 `address` 객체를 뽑아 [formatAddress]로 짧은 주소를 만듭니다.
     * 잘못된 JSON·`address` 없음·빈 값이면 null입니다.
     */
    fun formatResponse(json: String?, language: AppLanguage = AppLanguage.CHINESE): String? {
        val fields = parseAddressFields(json) ?: return null
        return formatAddress(fields, language)
    }

    /**
     * Nominatim jsonv2 응답에서 `address` 객체의 문자열 쌍만 읽습니다.
     * 외부 JSON 라이브러리 없이 순수 Kotlin으로 동작해 JVM 단위 테스트로 그대로 검증할 수 있습니다.
     * `address`가 없거나 비어 있으면 null입니다.
     */
    fun parseAddressFields(json: String?): Map<String, String>? {
        val obj = extractObject(json, "address") ?: return null
        val map = LinkedHashMap<String, String>()
        for (match in PAIR.findAll(obj)) {
            val key = unescape(match.groupValues[1])
            val value = unescape(match.groupValues[2])
            map[key] = value
        }
        return map.ifEmpty { null }
    }

    // ------------------------------------------------------------------ 내부 JSON 도우미

    private val PAIR = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

    /** JSON 문자열에서 `"key": { ... }` 객체 원문을 괄호 균형·문자열 이스케이프를 지키며 찾습니다. */
    private fun extractObject(json: String?, key: String): String? {
        if (json.isNullOrBlank()) return null
        val marker = "\"$key\""
        var from = 0
        while (true) {
            val idx = json.indexOf(marker, from)
            if (idx < 0) return null
            var i = idx + marker.length
            while (i < json.length && json[i].isWhitespace()) i++
            if (i < json.length && json[i] == ':') {
                i++
                while (i < json.length && json[i].isWhitespace()) i++
                if (i < json.length && json[i] == '{') return matchObject(json, i)
                return null
            }
            from = idx + marker.length
        }
    }

    private fun matchObject(text: String, start: Int): String? {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return text.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun unescape(raw: String): String {
        if (!raw.contains('\\')) return raw
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    '"', '\\', '/' -> { sb.append(next); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    'u' -> {
                        val hex = raw.substring(i + 2, minOf(i + 6, raw.length))
                        val code = hex.toIntOrNull(16)
                        if (hex.length == 4 && code != null) {
                            sb.append(code.toChar())
                            i += 6
                        } else {
                            sb.append(next); i += 2
                        }
                    }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
