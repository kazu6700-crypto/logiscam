package com.brinworks.logiscam.core

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 역지오코딩([android.location.Geocoder]) 결과를 스탬프에 찍을 짧은 주소로 다듬는 순수 계산입니다. (v0.5.2 → v0.5.3)
 *
 * - 대표님 요청: "정확한 주소는 아니더라도 경기도 이천시 … 도립리까지는 나와 달라" — 번지·도로명 없이
 *   **행정구역(시·군·구 + 읍·면·동·리)** 수준까지만 남깁니다.
 *   예: `경기도 이천시 백사면 도립리`, `서울특별시 강남구 역삼동`
 * - v0.5.3: Google Geocoder는 시골 지역에서 `subLocality`에 읍·면까지만 넣고 리를 `thoroughfare`(도로명) 자리에
 *   도로명으로 넣거나 `getAddressLine(0)` 한 줄에만 리까지 적기도 합니다. 그래서 [Parts.addressLine]에
 *   주소 한 줄 원문을 함께 받아, 거기서 읍·면·동·리 조각만 안전하게 보탭니다.
 *   (예: `대한민국 경기도 이천시 백사면 도립리 93` → `경기도 이천시 백사면 도립리`; 번지·도로명·우편번호·국가명 제외)
 * - v0.6.6: 영어(`Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri`)·중국어 간체(`京畿道 利川市 柏沙面 毛田里`)로
 *   역지오코딩한 주소도 같은 규칙으로 다듬습니다. 중국어 화면에서는 한자 조각을 쓰되, 이전 캐시의 한글·로마자 조각이
 *   와도 버리지 않습니다(기존 한글 동작 회귀 방지). 번호가 글자에 붙은 중국어 주소 한 줄(`毛田里93`)은 번호만 떼어 냅니다.
 * - v0.6.7: ① 영문 주소 한 줄(`getAddressLine(0)`)은 서양식이라 **작은 단위부터**(`Mojeon-ri, Baeksa-myeon, Icheon-si, Gyeonggi-do`)이지만,
 *   스탬프 주소는 **큰 단위부터**(도 → 시·군 → 구 → 읍·면 → 동·리)여야 합니다. 그래서 주소 한 줄에서 줍는 행정구역 조각을
 *   계층 순위([hierarchyRank])로 정렬해 끼워 넣습니다. (v0.6.6 실기기 zh-CN 화면에서 `Gyeonggi-do Icheon Mojeon-ri Baeksa-myeon`로
 *   리가 면보다 먼저 찍히던 문제를 고칩니다) ② 몽골어(`Монгол`) 분기 — 키릴 문자 행정구역 조각과 로마자 Geocoder 응답을 함께 받고 `, `로 잇습니다.
 * - 인터넷이 꺼져 있거나 역지오코딩이 실패하면 위경도(`위도 37.40712, 경도 127.53959` / `Өргөрөг 37.40712, Уртраг 127.53959`)로 안전하게 폴백합니다.
 * - 기기·언어가 바뀌어도 같은 규칙을 쓰도록 [WatermarkComposer]·[ExportPlan]가 이 객체를 함께 씁니다.
 */
object AddressFormat {

    /**
     * Geocoder 구성 요소 중 주소에 쓰는 조각입니다. (번지·우편번호는 쓰지 않습니다)
     * [addressLine]은 `getAddressLine(0)` 원문입니다(예: `대한민국 경기도 이천시 백사면 도립리 93`). (v0.5.3)
     */
    data class Parts(
        val adminArea: String? = null,
        val locality: String? = null,
        val subLocality: String? = null,
        val thoroughfare: String? = null,
        val addressLine: String? = null
    )

    /** 국가 이름처럼 주소 앞에 붙어 나오는 불필요한 조각 */
    private val DROPPED = setOf(
        "대한민국", "한국", "KR", "KOR", "South Korea", "Republic of Korea", "Korea",
        "韩国", "南韩", "大韩民国",
        // v0.6.7: 몽골어 표기 국가명
        "Өмнөд Солонгос", "Солонгос", "БНСУ"
    )

    /** 마지막 조각(통·리·동 등)으로 쓸 수 있는 한국어 행정구역 끝글자 */
    private val KOREAN_VILLAGE_ENDINGS = listOf("동", "리", "읍", "면", "가")

    /** 영어권 역지오코딩의 행정구역 끝글자 */
    private val ENGLISH_VILLAGE_ENDINGS = listOf("-dong", "-ri", "-eup", "-myeon", "-ga")

    /** 시·도·시·군·구 조각의 한국어 끝글자 — addressLine만 있을 때 앞부분을 살리기 위해 */
    private val KOREAN_ADMIN_ENDINGS = listOf("도", "시", "군", "구")

    /** 영어 시·도·시·군·구 조각의 끝글자 */
    private val ENGLISH_ADMIN_ENDINGS = listOf("-do", "-si", "-gun", "-gu")

    /** v0.6.6: 중국어 간체 역지오코딩의 읍·면·동·리 끝글자 (예: 柏沙面·毛田里) */
    private val CHINESE_VILLAGE_ENDINGS = listOf("面", "邑", "洞", "里", "街", "村")

    /** v0.6.6: 중국어 간체 시·도·시·군·구 끝글자 (예: 京畿道·利川市) */
    private val CHINESE_ADMIN_ENDINGS = listOf("道", "市", "郡", "区", "省")

    /** v0.6.7: 몽골어(키릴) 읍·면·동·리 조각 끝말 — баг·хороо·тосгон (예: 1-р баг, 5-р хороо) */
    private val MONGOLIAN_VILLAGE_ENDINGS = listOf("баг", "хороо", "тосгон", "хүрээ")

    /** v0.6.7: 몽골어(키릴) 시·도·시·군·구 조각 끝말 — аймаг(도)·хот(시)·сум(군)·дүүрэг(구) */
    private val MONGOLIAN_ADMIN_ENDINGS = listOf("аймаг", "хот", "сум", "дүүрэг")

    /** 계층 순위를 모르는 조각(예: 접미사가 없는 로마자 `Icheon`)입니다. */
    const val UNKNOWN_RANK = 99

    /** 번호 묶음(93, 93-1)을 떼어 낸 뒤의 조각으로 주소 한 줄을 나눕니다. (v0.6.6: `毛田里93` 같은 붙임 표기 대비) */
    private val DIGIT_RUN = Regex("\\d+")

    /** 숫자가 들어 있으면 번지·도로명이므로 행정구역이 아닌 조각으로 봅니다. */
    private fun hasDigit(text: String): Boolean = text.any { it.isDigit() }

    /** 한국어 행정구역 조각은 한글로만 된 낱말이어야 합니다(예: `A동` 같은 동·호수 조각을 거르기 위해). */
    private fun isHangulWord(text: String): Boolean =
        text.isNotEmpty() && text.all { it in '\uAC00'..'\uD7A3' }

    /** v0.6.6: 중국어 행정구역 조각은 한자(간체)로만 된 낱말이어야 합니다. */
    private fun isChineseWord(text: String): Boolean =
        text.isNotEmpty() && text.all { it in '\u4E00'..'\u9FFF' }

    /** 영어 행정구역 조각은 영문 소문자와 하이픈으로만 된 낱말이어야 합니다. */
    private fun isLatinWord(text: String): Boolean =
        text.isNotEmpty() && text.all { it in 'a'..'z' || it == '-' }

    /**
     * v0.6.7: 몽골어(키릴) 행정구역 조각은 키릴 문자(Ө·Ү·Ё 포함 U+0400~U+04FF)와 띄어쓰기·하이픈으로만 된 낱말이어야 합니다.
     * (예: `Кёнги аймаг`, `Улаанбаатар хот`) 로마자·한글·숫자가 섞이면 버립니다.
     */
    private fun isCyrillicWord(text: String): Boolean =
        text.isNotEmpty() && text.all { it in '\u0400'..'\u04FF' || it == ' ' || it == '-' }

    private fun isVillagePart(text: String, language: AppLanguage): Boolean {
        val t = text.trim()
        if (t.length < 2) return false
        val lower = t.lowercase(Locale.ROOT)
        return when (language) {
            AppLanguage.KOREAN -> isHangulWord(t) && KOREAN_VILLAGE_ENDINGS.any { t.endsWith(it) }
            AppLanguage.ENGLISH -> isLatinWord(lower) && ENGLISH_VILLAGE_ENDINGS.any { lower.endsWith(it) }
            // v0.6.6: 중국어 화면에서는 중국어(한자) Geocoder 응답을 쓰되,
            // 이전 캐시의 한글 조각이나 로마자 조각이 와도 버리지 않습니다.
            AppLanguage.CHINESE ->
                (isHangulWord(t) && KOREAN_VILLAGE_ENDINGS.any { t.endsWith(it) }) ||
                    (isChineseWord(t) && CHINESE_VILLAGE_ENDINGS.any { t.endsWith(it) }) ||
                    (isLatinWord(lower) && ENGLISH_VILLAGE_ENDINGS.any { lower.endsWith(it) })
            // v0.6.7: 몽골어 화면 — Google Geocoder가 로마자로 답하면 로마자 조각을, 키릴 응답이면 키릴 조각을 씁니다.
            AppLanguage.MONGOLIAN ->
                (isLatinWord(lower) && ENGLISH_VILLAGE_ENDINGS.any { lower.endsWith(it) }) ||
                    (isCyrillicWord(t) && MONGOLIAN_VILLAGE_ENDINGS.any { lower.endsWith(it) })
        }
    }

    private fun isAdminPart(text: String, language: AppLanguage): Boolean {
        val t = text.trim()
        if (t.length < 2) return false
        val lower = t.lowercase(Locale.ROOT)
        return when (language) {
            AppLanguage.KOREAN -> isHangulWord(t) && KOREAN_ADMIN_ENDINGS.any { t.endsWith(it) }
            AppLanguage.ENGLISH -> isLatinWord(lower) && ENGLISH_ADMIN_ENDINGS.any { lower.endsWith(it) }
            AppLanguage.CHINESE ->
                (isHangulWord(t) && KOREAN_ADMIN_ENDINGS.any { t.endsWith(it) }) ||
                    (isChineseWord(t) && CHINESE_ADMIN_ENDINGS.any { t.endsWith(it) }) ||
                    (isLatinWord(lower) && ENGLISH_ADMIN_ENDINGS.any { lower.endsWith(it) })
            AppLanguage.MONGOLIAN ->
                (isLatinWord(lower) && ENGLISH_ADMIN_ENDINGS.any { lower.endsWith(it) }) ||
                    (isCyrillicWord(t) && MONGOLIAN_ADMIN_ENDINGS.any { lower.endsWith(it) })
        }
    }

    /**
     * v0.6.7: 행정구역 조각의 계층 순위입니다(작을수록 큰 단위).
     * 0 도·성(道/省) · 1 시·군(市) · 2 구(区/郡) · 3 읍·면(邑/面) · 4 동·리(洞/里/村) · 5 가(街).
     * 접미사가 없어 순위를 모르면 [UNKNOWN_RANK]입니다. 영문 주소 한 줄(작은 단위 → 큰 단위)을 큰 단위부터로
     * 다시 세울 때 씁니다.
     */
    fun hierarchyRank(text: String): Int {
        val t = text.trim()
        if (t.isEmpty()) return UNKNOWN_RANK
        val lower = t.lowercase(Locale.ROOT)
        return when {
            t.endsWith("도") || t.endsWith("道") || t.endsWith("省") || lower.endsWith("-do") -> 0
            t.endsWith("시") || t.endsWith("군") || t.endsWith("市") ||
                lower.endsWith("-si") || lower.endsWith("-gun") -> 1
            t.endsWith("구") || t.endsWith("郡") || t.endsWith("区") || lower.endsWith("-gu") -> 2
            t.endsWith("읍") || t.endsWith("면") || t.endsWith("邑") || t.endsWith("面") ||
                lower.endsWith("-eup") || lower.endsWith("-myeon") -> 3
            t.endsWith("동") || t.endsWith("리") || t.endsWith("洞") || t.endsWith("里") ||
                t.endsWith("街") || t.endsWith("村") || lower.endsWith("-dong") || lower.endsWith("-ri") -> 4
            t.endsWith("가") || lower.endsWith("-ga") -> 5
            else -> UNKNOWN_RANK
        }
    }

    /**
     * 주소 한 줄을 공백·쉼표(전각 포함)로 나눕니다. 번호 묶음과 괄호·마침표 같은 끝 기호는 뗍니다.
     * v0.6.7: 몽골어(키릴) 행정구역 이름은 띄어쓰기를 포함하므로(`Кёнги аймаг`, `Ичонь хот`)
     * 쉼표로 구분된 덩어리 단위로 읽습니다. 쉼표가 없는 한 줄(로마자 응답)은 공백으로 나눕니다.
     */
    private fun tokens(line: String, language: AppLanguage = AppLanguage.KOREAN): List<String> {
        if (language == AppLanguage.MONGOLIAN && (line.contains(',') || line.contains('，'))) {
            return line.split(',', '，', ';', '\t', '\n')
                .map { raw -> raw.replace(DIGIT_RUN, " ").trim().trim('.', ',', '，', '、', '。') }
                .filter { it.isNotEmpty() }
        }
        return line.replace(DIGIT_RUN, " ")
            .split(' ', ',', '\t', '\n', '，', '、', '·')
            .map { raw -> raw.trim().trim('.', ',', '(', ')', '，', '、', '。', '-') }
            .filter { it.isNotEmpty() }
    }

    /**
     * Geocoder 조각을 행정구역 수준의 짧은 주소로 만듭니다. 만들 수 없으면 null입니다.
     *
     * 규칙:
     * 1. 비어 있거나 국가 이름이면 버립니다.
     * 2. 앞의 조각(시·도 → 시·군·구)과 겹치거나 포함되면 버립니다.
     * 3. 번지·도로명(숫자 포함)은 버립니다.
     * 4. `addressLine`이 있으면 그 안의 행정구역 조각(읍·면·동·리)을 겹치지 않게 보탭니다. (v0.5.3)
     *    구성 요소가 모두 비었다면 `addressLine` 앞쪽의 시·도·시·군·구·읍·면·동·리만 차례로 줍습니다.
     *    v0.6.7: 영문 주소 한 줄은 작은 단위부터 오므로(`Mojeon-ri, Baeksa-myeon, Icheon-si, Gyeonggi-do`)
     *    주소 한 줄에서 줍는 조각을 [hierarchyRank] 순으로 정렬하고, 구성 요소에서 온 조각 사이에도
     *    제 계층 자리에 끼워 넣어 언제나 큰 단위부터(도 → 시·군 → 구 → 읍·면 → 동·리) 찍습니다.
     * 5. 마지막 `thoroughfare`는 동·리·읍·면·가로 끝날 때만 남깁니다(도로명은 버림).
     * 6. 한국어·중국어는 공백으로, 영어·몽골어는 `, `로 이어 붙입니다.
     */
    fun shortAddress(parts: Parts, language: AppLanguage = AppLanguage.KOREAN): String? {
        val out = ArrayList<String>(5)

        fun addIfNew(raw: String?) {
            val part = raw?.trim().orEmpty()
            if (part.isEmpty() || part in DROPPED) return
            if (hasDigit(part)) return
            if (out.any { it == part || it.contains(part) || part.contains(it) }) return
            // v0.6.7: 계층 순위를 아는 조각은 제 자리에 끼워 넣습니다(큰 단위가 앞).
            val rank = hierarchyRank(part)
            var insertAt = out.size
            if (rank != UNKNOWN_RANK) {
                for (i in out.indices) {
                    val existing = hierarchyRank(out[i])
                    if (existing != UNKNOWN_RANK && existing > rank) {
                        insertAt = i
                        break
                    }
                }
            }
            out.add(insertAt, part)
        }

        val heads = listOf(parts.adminArea, parts.locality, parts.subLocality)
        for (raw in heads) addIfNew(raw)

        val lineTokens = parts.addressLine?.let { tokens(it, language) } ?: emptyList()
        if (out.isEmpty()) {
            // 구성 요소가 비었다면 getAddressLine(0)의 앞쪽 행정구역 조각만 이어 붙입니다.
            // (국가명 `South Korea`처럼 두 낱말로 나뉜 앞머리는 행정구역이 시작되기 전까지 건너뜁니다)
            var started = false
            val collected = ArrayList<String>()
            for (token in lineTokens) {
                if (token in DROPPED) continue
                if (hasDigit(token)) {
                    if (started) break else continue
                }
                if (isAdminPart(token, language) || isVillagePart(token, language)) {
                    collected += token
                    started = true
                } else if (started) {
                    break
                }
            }
            // v0.6.7: 영문 주소 한 줄(작은 단위 → 큰 단위)도 큰 단위부터 다시 세워 찍습니다.
            for (token in collected.sortedBy { hierarchyRank(it) }) addIfNew(token)
        } else {
            // 구성 요소에 리·동이 빠졌을 때를 대비해 주소 한 줄에서 행정구역 조각만 보탭니다(겹치면 건너뜀).
            // v0.6.7: 영문 주소 한 줄은 작은 단위부터 오므로 계층 순위로 정렬한 뒤 끼워 넣습니다.
            val extras = lineTokens
                .filter { it !in DROPPED && !hasDigit(it) && (isAdminPart(it, language) || isVillagePart(it, language)) }
                .sortedBy { hierarchyRank(it) }
            for (token in extras) addIfNew(token)
        }

        val tail = parts.thoroughfare?.trim().orEmpty()
        if (tail.isNotEmpty() && tail !in DROPPED && !hasDigit(tail) && isVillagePart(tail, language)) {
            addIfNew(tail)
        }
        if (out.isEmpty()) return null
        return out.joinToString(
            if (language == AppLanguage.ENGLISH || language == AppLanguage.MONGOLIAN) ", " else " "
        )
    }

    /** 위경도 폴백 문구입니다. 예: `위도 37.40712, 경도 127.53959` / `Lat 37.40712, Lon 127.53959` / `纬度 37.40712, 经度 127.53959` / `Өргөрөг 37.40712, Уртраг 127.53959` */
    fun coordinateText(latitude: Double?, longitude: Double?, language: AppLanguage): String? {
        if (latitude == null || longitude == null) return null
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) return null
        if (latitude == 0.0 && longitude == 0.0) return null // 위치 없음의 기본값
        val lat = String.format(Locale.ROOT, "%.5f", latitude)
        val lon = String.format(Locale.ROOT, "%.5f", longitude)
        return when (language) {
            AppLanguage.KOREAN -> "위도 $lat, 경도 $lon"
            AppLanguage.ENGLISH -> "Lat $lat, Lon $lon"
            AppLanguage.CHINESE -> "纬度 $lat, 经度 $lon"
            AppLanguage.MONGOLIAN -> "Өргөрөг $lat, Уртраг $lon"
        }
    }

    /**
     * 스탬프·보고서에 찍는 위치 한 줄입니다. 주소가 있으면 주소를, 없으면 위경도 폴백을,
     * 둘 다 없으면 null(줄을 그리지 않음)입니다.
     */
    fun locationLine(
        address: String?,
        latitude: Double?,
        longitude: Double?,
        language: AppLanguage
    ): String? {
        val trimmed = address?.trim().orEmpty()
        if (trimmed.isNotEmpty()) return trimmed
        return coordinateText(latitude, longitude, language)
    }

    /** 두 좌표 사이의 거리(미터, 하버사인). 역지오코딩 캐시 재사용 판단에 씁니다. */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadius * c
    }

    /**
     * 직전에 역지오코딩한 주소를 다시 써도 되는지 판단합니다.
     * 같은 동네(기본 100m 이내)이고 오래되지 않았으면(기본 10분) 네트워크 호출을 건너뜁니다.
     * v0.6.6: [languageTag]를 넘기면 캐시를 받은 언어([cachedLanguageTag])와 같을 때만 재사용합니다.
     * 언어가 바뀌었거나 캐시에 언어 태그가 없으면(옛 버전 캐시) 다시 역지오코딩합니다.
     */
    fun canReuseCachedAddress(
        cachedLat: Double?,
        cachedLon: Double?,
        cachedAtMillis: Long,
        newLat: Double,
        newLon: Double,
        nowMillis: Long,
        radiusMeters: Double = 100.0,
        maxAgeMillis: Long = 10 * 60 * 1000L,
        cachedLanguageTag: String? = null,
        languageTag: String? = null
    ): Boolean {
        if (languageTag != null && cachedLanguageTag != languageTag) return false
        if (cachedLat == null || cachedLon == null) return false
        if (!cachedLat.isFinite() || !cachedLon.isFinite()) return false
        val age = nowMillis - cachedAtMillis
        if (age < 0L || age > maxAgeMillis) return false
        return distanceMeters(cachedLat, cachedLon, newLat, newLon) <= radiusMeters
    }
}
