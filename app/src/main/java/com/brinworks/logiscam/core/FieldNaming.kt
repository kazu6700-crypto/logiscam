package com.brinworks.logiscam.core

import android.content.SharedPreferences
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * v0.8.0: 현장 카메라 벤치마킹 — 현장 분류 저장 위치 모드입니다.
 *
 * - [SITE] 현장별 폴더 `DCIM/LINCAM/{현장명}` (기본값)
 * - [DATE] 날짜별 폴더 `DCIM/LINCAM/{yyyyMMdd}`
 * - [INSPECTOR] 점검자별 폴더 `DCIM/LINCAM/{점검자}`
 * - [ALBUM] 기존 앨범 `Pictures/LogiScam` 그대로(개인 사진과 같은 앨범, PRO 자동 폴더 정리와 함께 동작)
 *
 * 분류 폴더는 기존 갤러리 앨범(`Pictures/LogiScam`)과 분리된 `DCIM/LINCAM` 아래에 만듭니다.
 * 현장명·점검자 값이 비어 있으면 그 자리는 날짜(`yyyyMMdd`) 폴더로 대신합니다.
 */
enum class FieldSortMode(val prefsValue: String) {
    SITE("site"),
    DATE("date"),
    INSPECTOR("inspector"),
    ALBUM("album");

    companion object {
        /** 저장값을 읽습니다. 모르는 값·null이면 기본([SITE])입니다. */
        fun fromValue(value: String?): FieldSortMode =
            entries.firstOrNull { it.prefsValue == value } ?: SITE
    }
}

/**
 * v0.8.0: 현장 저장 파일 이름·폴더 계산입니다. 순수 Kotlin이라 단위 테스트로 검증합니다.
 *
 * 파일 이름 규칙(오토코인 `현장카메라`·삼일기술공사 `필드스냅` 벤치마킹):
 * ```
 * 현장명_001_점검자.jpg
 * ```
 * - 현장명·점검자 중 비어 있는 값은 깔끔하게 뺍니다. 예: 현장명만 있으면 `이천창고A동_001.jpg`,
 *   둘 다 없으면 `001.jpg`입니다.
 * - 촬영 번호는 `001`, `002` … 3자리로 채우고 999를 넘으면 자리 수가 늘어납니다(최대 [MAX_NUMBER]).
 * - 파일 이름에 쓸 수 없는 문자(`/ \ : * ? " < > |` 와 제어 문자)는 `_`로 바꾸고, 공백은 `_` 하나로 합칩니다.
 * - 앞뒤의 `_`·`.`·공백은 지우고 길이를 제한합니다(현장명 24자, 점검자 16자, 파일 이름 96자).
 */
object FieldNaming {

    /** 분류 폴더 뿌리(MediaStore RELATIVE_PATH 기준)입니다. */
    const val ROOT_DIR = "DCIM/LINCAM"

    /** 기존 갤러리 앨범 경로(분류 모드 [FieldSortMode.ALBUM]에서 씁니다). */
    const val ALBUM_DIR = "Pictures/LogiScam"

    const val MAX_SITE_LENGTH = 24
    const val MAX_INSPECTOR_LENGTH = 16
    const val MAX_FILE_NAME_LENGTH = 96
    const val MAX_NUMBER = 999_999
    const val DEFAULT_NUMBER = 1

    private val INVALID_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val SPACE_RUN = Regex("[\\s_]+")
    private val UNDERSCORE_RUN = Regex("_+")

    /**
     * 현장명·점검자 같은 이름 조각을 파일 이름·폴더 이름에 안전한 한 토막으로 정리합니다.
     * 비었거나 정리 뒤 아무것도 남지 않으면 빈 문자열입니다.
     */
    fun sanitizePart(raw: String?, maxLen: Int = MAX_SITE_LENGTH): String {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return ""
        val cleaned = value
            .replace(INVALID_CHARS, "_")
            .replace(SPACE_RUN, "_")
            .replace(UNDERSCORE_RUN, "_")
            .trim('_', '.', ' ')
        if (cleaned.isEmpty()) return ""
        if (cleaned == "." || cleaned == "..") return ""
        return cleaned.take(maxLen.coerceAtLeast(1)).trim('_', '.', ' ')
    }

    /** 촬영 번호를 3자리로 채웁니다. 예: 1 → `001`, 1200 → `1200` */
    fun formatNumber(number: Int): String =
        String.format(Locale.ROOT, "%03d", number.coerceIn(1, MAX_NUMBER))

    /** 화면에 짧게 보여 주는 번호 표기입니다. 예: `No.001` */
    fun badge(number: Int): String = "No." + formatNumber(number)

    /**
     * 저장 파일 이름을 만듭니다. 예: `도립리_001_김점검.jpg`
     * [extension]은 기본 `jpg`입니다.
     */
    fun fileName(
        site: String?,
        number: Int,
        inspector: String?,
        extension: String = "jpg"
    ): String {
        val parts = ArrayList<String>(3)
        sanitizePart(site, MAX_SITE_LENGTH).takeIf { it.isNotEmpty() }?.let { parts += it }
        parts += formatNumber(number)
        sanitizePart(inspector, MAX_INSPECTOR_LENGTH).takeIf { it.isNotEmpty() }?.let { parts += it }
        var base = parts.joinToString("_")
        val ext = sanitizePart(extension, 8).ifEmpty { "jpg" }
        val maxBase = (MAX_FILE_NAME_LENGTH - ext.length - 1).coerceAtLeast(1)
        if (base.length > maxBase) base = base.take(maxBase).trim('_', '.', ' ')
        return "$base.$ext"
    }

    /**
     * 사용자가 직접 입력한 번호 문자열을 촬영 번호로 바꿉니다.
     * 숫자가 아니거나 1보다 작으면 null, [MAX_NUMBER]보다 크면 [MAX_NUMBER]로 맞춥니다.
     */
    fun parseNumber(text: String?): Int? {
        val digits = text?.trim().orEmpty()
        if (digits.isEmpty() || !digits.all { it.isDigit() }) return null
        val parsed = digits.toLongOrNull() ?: return null
        if (parsed < 1L) return null
        return parsed.coerceAtMost(MAX_NUMBER.toLong()).toInt()
    }

    /** 날짜 부분입니다. 예: `20270101` */
    fun datePart(epochMs: Long, zone: ZoneId): String {
        val moment = Instant.ofEpochMilli(epochMs).atZone(zone)
        return String.format(
            Locale.ROOT, "%04d%02d%02d",
            moment.year, moment.monthValue, moment.dayOfMonth
        )
    }

    /**
     * 분류 폴더 이름 한 토막입니다(경로 구분자 없음).
     * [FieldSortMode.ALBUM]이면 null(기존 앨범 사용)입니다.
     * 현장별·점검자별인데 값이 비어 있으면 날짜 폴더로 대신합니다.
     */
    fun folderName(
        mode: FieldSortMode,
        epochMs: Long,
        zone: ZoneId,
        site: String?,
        inspector: String?
    ): String? {
        val date = datePart(epochMs, zone)
        return when (mode) {
            FieldSortMode.ALBUM -> null
            FieldSortMode.DATE -> date
            FieldSortMode.SITE -> sanitizePart(site, MAX_SITE_LENGTH).ifEmpty { date }
            FieldSortMode.INSPECTOR -> sanitizePart(inspector, MAX_INSPECTOR_LENGTH).ifEmpty { date }
        }
    }

    /**
     * MediaStore RELATIVE_PATH에 넣는 전체 저장 경로입니다.
     * 예: `DCIM/LINCAM/도립리`. [FieldSortMode.ALBUM]이면 null(기존 경로 유지)입니다.
     */
    fun relativeDir(
        mode: FieldSortMode,
        epochMs: Long,
        zone: ZoneId,
        site: String?,
        inspector: String?
    ): String? {
        val folder = folderName(mode, epochMs, zone, site, inspector) ?: return null
        return "$ROOT_DIR/$folder"
    }

    /**
     * 현재 주소(역지오코딩 짧은 주소)에서 현장명으로 쓸 짧은 토막을 뽑습니다.
     * 예: `경기도 이천시 백사면 도립리` → `도립리`. 주소가 없으면 null입니다.
     */
    fun siteFromAddress(address: String?): String? {
        val trimmed = address?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val tokens = trimmed.split(Regex("[\\s,]+")).filter { it.isNotBlank() }
        val last = tokens.lastOrNull() ?: return null
        // 번지·층수처럼 숫자만 있는 끝 토막이면 그 앞 토막을 씁니다.
        val candidate = if (last.all { it.isDigit() || it == '-' } && tokens.size >= 2) {
            tokens[tokens.size - 2]
        } else {
            last
        }
        return sanitizePart(candidate, MAX_SITE_LENGTH).takeIf { it.isNotEmpty() }
    }

    /**
     * 번호를 현장별로 따로 셀지([numberPerSite] = true) 전체 하나로 셀지 정하는 카운터 이름입니다.
     * SharedPreferences 키에 안전한 글자만 남깁니다.
     */
    fun counterScope(numberPerSite: Boolean, site: String?): String {
        if (!numberPerSite) return "all"
        val part = sanitizePart(site, MAX_SITE_LENGTH)
        return if (part.isEmpty()) "site_none" else "site_$part"
    }
}

/**
 * v0.8.0: 촬영 번호 카운터입니다. SharedPreferences("logiscam")에 "다음에 찍을 번호"를 저장합니다.
 *
 * - 처음 쓰는 현장은 1(=`001`)부터 시작합니다.
 * - 사진을 저장하면 [advanceAfterShot]로 1 늘립니다. 그 사이 사용자가 번호를 직접 바꿨으면 덮어쓰지 않습니다.
 * - 사용자가 번호를 직접 고치면 [setNext]로 "다음 촬영 번호"를 바꿉니다(그 번호부터 이어서 증가).
 */
object FieldCounter {

    fun prefsKey(scope: String): String = "field_counter_$scope"

    /** [scope]에서 다음에 찍을 번호입니다(기본 1). */
    fun peekNext(prefs: SharedPreferences, scope: String): Int {
        val saved = prefs.getInt(prefsKey(scope), FieldNaming.DEFAULT_NUMBER)
        return saved.coerceIn(1, FieldNaming.MAX_NUMBER)
    }

    /** 다음 촬영 번호를 [number]로 맞춥니다. */
    fun setNext(prefs: SharedPreferences, scope: String, number: Int) {
        prefs.edit().putInt(prefsKey(scope), number.coerceIn(1, FieldNaming.MAX_NUMBER)).apply()
    }

    /**
     * [usedNumber]로 사진을 저장한 뒤 다음 번호로 넘깁니다.
     * 저장돼 있던 값이 [usedNumber]와 같으면(= 그 사이 사용자가 번호를 바꾸지 않았으면) 다음 번호로 올리고,
     * 아니면 사용자가 고친 번호를 그대로 둡니다.
     */
    fun advanceAfterShot(prefs: SharedPreferences, scope: String, usedNumber: Int): Int {
        val key = prefsKey(scope)
        val current = prefs.getInt(key, usedNumber)
        if (current != usedNumber) return current.coerceIn(1, FieldNaming.MAX_NUMBER)
        val next = (usedNumber + 1).coerceAtMost(FieldNaming.MAX_NUMBER)
        prefs.edit().putInt(key, next).apply()
        return next
    }
}
