package com.brinworks.logiscam.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * 위경도 값입니다. 범위를 벗어났거나 (0, 0)이면 찍지 않습니다(위치 오표기 방지).
 */
data class Coordinates(val latitude: Double, val longitude: Double) {
    val isValid: Boolean
        get() = latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0

    val isNullIsland: Boolean
        get() = abs(latitude) < 1e-4 && abs(longitude) < 1e-4

    /** 워터마크·CSV에 써도 되는 좌표인지. */
    val isUsable: Boolean
        get() = isValid && !isNullIsland
}

/**
 * 사진 왼쪽 아래에 찍히는 줄의 순서입니다.
 * 설정 목록과 사진 표시가 같은 이 순서를 쓰기 때문에 표기 순서가 어긋나지 않습니다.
 */
enum class WatermarkField(val labelKo: String, val labelEn: String) {
    DATE_TIME("날짜·시간", "Date and time"),
    SITE("현장명", "Site name"),
    MEMO("메모", "Memo"),
    COORDINATES("위치(위도, 경도)", "Location (lat, lng)"),
    TIME_SOURCE("시간 기준", "Time source");

    fun label(language: AppLanguage): String =
        if (language == AppLanguage.KOREAN) labelKo else labelEn
}

/**
 * 현장 워터마크 템플릿 3종입니다.
 * - 입고검수: 초까지 표시, 기본 메모 "이상 없음"
 * - 작업완료: 분 단위 표시
 * - 불량기록: 초까지 표시, 기본 메모 "파손 흠집 확인"
 */
enum class WatermarkTemplate(
    val id: String,
    val showsSeconds: Boolean,
    private val titleKo: String,
    private val titleEn: String,
    private val defaultMemoKo: String,
    private val defaultMemoEn: String
) {
    INBOUND_CHECK("inbound_check", true, "입고검수", "Inbound check", "이상 없음", "No issues"),
    WORK_DONE("work_done", false, "작업완료", "Work done", "", ""),
    DEFECT("defect", true, "불량기록", "Defect log", "파손 흠집 확인", "Damaged or scratched");

    fun title(language: AppLanguage): String =
        if (language == AppLanguage.KOREAN) titleKo else titleEn

    fun defaultMemo(language: AppLanguage): String =
        if (language == AppLanguage.KOREAN) defaultMemoKo else defaultMemoEn

    companion object {
        /** 모르는 id면 기본 템플릿(입고검수)으로 돌아갑니다. */
        fun fromId(id: String?): WatermarkTemplate =
            entries.firstOrNull { it.id == id } ?: INBOUND_CHECK
    }
}

/**
 * 워터마크 한 장에 들어가는 값입니다.
 * [timeSource]가 있으면 시간 출처를, 시계가 바뀌었거나 네트워크 시각과 다르면 그 경고도 함께 찍습니다.
 */
data class WatermarkData(
    val template: WatermarkTemplate,
    val capturedAtMillis: Long,
    val zone: ZoneId = ZoneId.systemDefault(),
    val siteName: String? = null,
    val memo: String? = null,
    val coordinates: Coordinates? = null,
    /**
     * v0.4.2 위치 줄 값(접두어 제외)입니다. 역지오코딩 주소("경기 이천시 백사면"),
     * 좌표 폴백("37.27, 127.49"), "위치 확인 중", "위치 권한 필요" 중 하나입니다.
     * null 이면 기존처럼 [coordinates] 로 `위도 … 경도 …` 줄을 만듭니다.
     */
    val locationText: String? = null,
    val hasLogo: Boolean = false,
    val timeSource: ClockSource? = null,
    val wallClockChanged: Boolean = false,
    val deviceClockDisagrees: Boolean = false
)

/** [WatermarkData]를 사진에 찍을 줄 목록으로 바꿉니다. 첫 줄은 제목입니다. */
object WatermarkComposer {

    private val dateTimeWithSeconds: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
    private val dateTimeWithoutSeconds: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
    private val timeWithSeconds: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)
    private val timeWithoutSeconds: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val dateOnlyFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

    fun dateTime(millis: Long, zone: ZoneId, withSeconds: Boolean): String {
        val local = Instant.ofEpochMilli(millis).atZone(zone)
        return (if (withSeconds) dateTimeWithSeconds else dateTimeWithoutSeconds).format(local)
    }

    /** 사진 워터마크 v1(§5.9)의 시각 부분만입니다. 입고검수·불량기록은 초까지, 작업완료는 분까지입니다. */
    fun timeText(millis: Long, zone: ZoneId, withSeconds: Boolean): String {
        val local = Instant.ofEpochMilli(millis).atZone(zone)
        return (if (withSeconds) timeWithSeconds else timeWithoutSeconds).format(local)
    }

    /** 사진 워터마크 v1(§5.9)의 날짜 부분입니다. 예: 2026-12-27 */
    fun dateText(millis: Long, zone: ZoneId): String =
        dateOnlyFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** 워터마크의 현장 줄입니다. 값이 없으면 null입니다. */
    fun siteLine(data: WatermarkData, language: AppLanguage): String? {
        val site = data.siteName?.trim().orEmpty()
        if (site.isEmpty()) return null
        return (if (language == AppLanguage.KOREAN) "현장 " else "Site ") + site
    }

    /** 워터마크의 메모 줄입니다. 값이 없으면 null입니다. */
    fun memoLine(data: WatermarkData, language: AppLanguage): String? {
        val memo = data.memo?.trim().orEmpty()
        if (memo.isEmpty()) return null
        return (if (language == AppLanguage.KOREAN) "메모 " else "Memo ") + memo
    }

    /** 시간 신뢰 줄(● 시간 기준 · …)과 색 등급입니다. 출처가 없으면 null입니다. */
    data class TrustLine(val text: String, val trust: TimeTrust)

    /**
     * 워터마크 아래 `● 시간 기준 · …` 줄입니다. 문구는 신뢰 등급 3단계 그대로이고,
     * 색은 [TimeTrust]로 정합니다(검증 #3DDC97 / 미검증 #FFB547 / 시계 변경 #FF6B6B).
     */
    fun trustLine(data: WatermarkData, language: AppLanguage): TrustLine? {
        val source = data.timeSource ?: return null
        val trust = TimeTrust.of(source, data.wallClockChanged, data.deviceClockDisagrees)
        val ko = language == AppLanguage.KOREAN
        val text = when (trust) {
            TimeTrust.VERIFIED -> if (ko) "● 시간 기준 · 네트워크 확인" else "● Time · network verified"
            TimeTrust.UNVERIFIED -> if (ko) "● 시간 기준 · 기기 시계" else "● Time · device clock"
            TimeTrust.WARNING -> if (ko) "● 시간 기준 · 시계 변경 감지" else "● Time · clock changed"
        }
        return TrustLine(text, trust)
    }

    /** 좌표가 없거나 범위를 벗어났거나 (0, 0)이면 null입니다. 순서는 항상 위도 → 경도입니다. */
    fun coordinatesLine(coordinates: Coordinates?, language: AppLanguage): String? {
        if (coordinates == null || !coordinates.isUsable) return null
        return if (language == AppLanguage.KOREAN) {
            String.format(Locale.ROOT, "위도 %.5f, 경도 %.5f", coordinates.latitude, coordinates.longitude)
        } else {
            String.format(Locale.ROOT, "Lat %.5f, Lng %.5f", coordinates.latitude, coordinates.longitude)
        }
    }

    /**
     * v0.4.2 스탬프 기본 위치 줄입니다. [WatermarkData.locationText] 가 있으면 `위치 경기 이천시 백사면`
     * (영문 `Location …`) 꼴로 쓰고, 없으면 기존 위경도 줄로 대신합니다.
     */
    fun locationLine(data: WatermarkData, language: AppLanguage): String? {
        val text = data.locationText?.trim().orEmpty()
        if (text.isNotEmpty()) {
            // 이미 "위치 권한 필요"·"위치 확인 중" 처럼 접두어가 붙은 상태 문구는 그대로 둡니다.
            if (text.startsWith("위치 ") || text.startsWith("Location ")) return text
            return (if (language == AppLanguage.KOREAN) "위치 " else "Location ") + text
        }
        return coordinatesLine(data.coordinates, language)
    }

    /** 시간 출처와 시계 경고 줄입니다. [WatermarkData.timeSource]가 없으면 null입니다. */
    fun timeSourceLine(data: WatermarkData, language: AppLanguage): String? {
        val source = data.timeSource ?: return null
        val ko = language == AppLanguage.KOREAN
        val base = when (source) {
            ClockSource.ANDROID_NETWORK ->
                if (ko) "네트워크 기준(OS)" else "Network time (OS)"
            ClockSource.DEVICE_OFFLINE ->
                if (ko) "오프라인 · 기기 시간(미확인)" else "Offline · device time (unverified)"
            ClockSource.DEVICE_NETWORK_UNAVAILABLE ->
                if (ko) "기기 시간(네트워크 확인 불가)" else "Device time (network unavailable)"
        }
        val flag = when {
            data.wallClockChanged -> if (ko) "기기 시계 변경 감지" else "Device clock changed"
            data.deviceClockDisagrees -> if (ko) "기기 시계와 차이 있음" else "Differs from device clock"
            else -> null
        }
        val prefix = if (ko) "시간 기준: " else "Time: "
        return prefix + listOfNotNull(base, flag).joinToString(" · ")
    }

    fun lines(data: WatermarkData, language: AppLanguage): List<String> {
        val ko = language == AppLanguage.KOREAN
        val out = ArrayList<String>(1 + WatermarkField.entries.size)
        out += data.template.title(language)
        for (field in WatermarkField.entries) {
            when (field) {
                WatermarkField.DATE_TIME -> out += dateTime(
                    data.capturedAtMillis, data.zone, data.template.showsSeconds
                )
                WatermarkField.SITE -> data.siteName?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    out += (if (ko) "현장: " else "Site: ") + it
                }
                WatermarkField.MEMO -> data.memo?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    out += (if (ko) "메모: " else "Memo: ") + it
                }
                WatermarkField.COORDINATES -> {
                    val text = data.locationText?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        val prefixed = text.startsWith("위치 ") || text.startsWith("Location ")
                        out += if (prefixed) text else (if (ko) "위치: " else "Location: ") + text
                    } else {
                        coordinatesLine(data.coordinates, language)?.let { out += it }
                    }
                }
                WatermarkField.TIME_SOURCE -> timeSourceLine(data, language)?.let { out += it }
            }
        }
        return out
    }
}
