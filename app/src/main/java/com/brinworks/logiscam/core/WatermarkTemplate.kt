package com.brinworks.logiscam.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * 사진 왼쪽 아래에 찍히는 줄의 순서입니다. (v0.4.4)
 * 메모(머리글)가 맨 위, 큰 시계와 날짜·요일이 그 아래, 현장명, 시간 신뢰 줄 순입니다.
 * 설정 목록과 사진 표시가 같은 이 순서를 쓰기 때문에 표기 순서가 어긋나지 않습니다.
 */
enum class WatermarkField(val labelKo: String, val labelEn: String) {
    MEMO("메모", "Memo"),
    DATE_TIME("날짜·시간", "Date and time"),
    SITE("현장명", "Site name"),
    TIME_SOURCE("시간 기준", "Time source");

    fun label(language: AppLanguage): String =
        if (language == AppLanguage.KOREAN) labelKo else labelEn
}

/**
 * 현장 워터마크 기록 종류입니다.
 * 화면의 스탬프 모양(메모·날짜·시간·요일)은 세 템플릿이 같은 형식을 쓰고,
 * 템플릿 이름은 PDF 설명 첫 줄(`01 · 입고검수`)과 ZIP 파일 이름에 쓰입니다.
 * v0.4.4부터 기본 메모(`이상 없음`)를 자동으로 채우지 않습니다(메모는 사용자가 직접 입력·수정).
 */
enum class WatermarkTemplate(
    val id: String,
    private val titleKo: String,
    private val titleEn: String
) {
    INBOUND_CHECK("inbound_check", "입고검수", "Inbound check"),
    WORK_DONE("work_done", "작업완료", "Work done"),
    DEFECT("defect", "불량기록", "Defect log");

    fun title(language: AppLanguage): String =
        if (language == AppLanguage.KOREAN) titleKo else titleEn

    companion object {
        /** 모르는 id면 기본 템플릿(입고검수)으로 돌아갑니다. */
        fun fromId(id: String?): WatermarkTemplate =
            entries.firstOrNull { it.id == id } ?: INBOUND_CHECK
    }
}

/**
 * 워터마크 한 장에 들어가는 값입니다. (v0.4.4: GPS 위치 줄은 없어졌습니다.)
 * [timeSource]가 있으면 시간 출처를, 시계가 바뀌었거나 네트워크 시각과 다르면 그 경고도 함께 찍습니다.
 */
data class WatermarkData(
    val template: WatermarkTemplate,
    val capturedAtMillis: Long,
    val zone: ZoneId = ZoneId.systemDefault(),
    val siteName: String? = null,
    val memo: String? = null,
    val hasLogo: Boolean = false,
    val timeSource: ClockSource? = null,
    val wallClockChanged: Boolean = false,
    val deviceClockDisagrees: Boolean = false,
    /** 스탬프 글자 크기 5단계입니다. v0.4.4 기본은 보통(MEDIUM)입니다. */
    val stampSize: StampSize = StampSize.DEFAULT
)

/** [WatermarkData]를 사진에 찍을 줄 목록으로 바꿉니다. 순서는 [WatermarkField]와 같습니다. */
object WatermarkComposer {

    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.ROOT)
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    private val WEEKDAY_KO = arrayOf("월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일")
    private val WEEKDAY_KO_SHORT = arrayOf("월", "화", "수", "목", "금", "토", "일")

    /** 날짜 부분입니다. 예: 2026.12.28 */
    fun dateText(millis: Long, zone: ZoneId): String =
        dateFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** 시각 부분입니다. 초 없이 시:분까지만 찍습니다. 예: 10:28 */
    fun timeText(millis: Long, zone: ZoneId): String =
        timeFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** 요일 전체 이름입니다. 한국어 `월요일`, 영어 `Monday`. */
    fun weekdayText(millis: Long, zone: ZoneId, language: AppLanguage): String {
        val day = Instant.ofEpochMilli(millis).atZone(zone).dayOfWeek
        return when (language) {
            AppLanguage.KOREAN -> WEEKDAY_KO[day.value - 1]
            AppLanguage.ENGLISH -> day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        }
    }

    /** 요일 짧은 이름입니다. 한국어 `월`, 영어 `Mon`. */
    fun weekdayShortText(millis: Long, zone: ZoneId, language: AppLanguage): String {
        val day = Instant.ofEpochMilli(millis).atZone(zone).dayOfWeek
        return when (language) {
            AppLanguage.KOREAN -> WEEKDAY_KO_SHORT[day.value - 1]
            AppLanguage.ENGLISH -> day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        }
    }

    /**
     * 한 줄 날짜·시간·요일입니다. 예: `2026.12.28 (월) 10:28`
     * 영어 로케일은 `2026.12.28 (Mon) 10:28`입니다. 요일은 절대 빠지지 않습니다.
     */
    fun dateTimeText(millis: Long, zone: ZoneId, language: AppLanguage): String =
        "${dateText(millis, zone)} (${weekdayShortText(millis, zone, language)}) ${timeText(millis, zone)}"

    /** 워터마크 맨 위 메모 줄입니다. 접두어 없이 사용자가 입력한 문구 그대로이고, 비었으면 null입니다. */
    fun memoLine(data: WatermarkData): String? =
        data.memo?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * v0.4.3 이하에서 자동으로 채워졌을 수 있는 기본 메모(수정 없이 저장된 값)입니다.
     * v0.4.4부터는 기본 메모를 자동으로 넣지 않으므로, 저장된 값이 이 중 하나면 빈 값으로 시작합니다.
     */
    private val LEGACY_DEFAULT_MEMOS = setOf(
        "이상 없음", "No issues", "파손 흠집 확인", "Damaged or scratched"
    )

    fun migrateStoredMemo(saved: String?): String {
        val value = saved.orEmpty()
        return if (value.trim() in LEGACY_DEFAULT_MEMOS) "" else value
    }

    /** 워터마크의 현장 줄입니다. 값이 없으면 null입니다. */
    fun siteLine(data: WatermarkData, language: AppLanguage): String? {
        val site = data.siteName?.trim().orEmpty()
        if (site.isEmpty()) return null
        return (if (language == AppLanguage.KOREAN) "현장 " else "Site ") + site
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

    /**
     * 동영상 스탬프 텍스처를 다시 그려야 하는지 비교하는 키입니다. (v0.5.0)
     * 스탬프에는 초가 없으므로 같은 분 안에서는 시각이 바뀌어도 키가 같습니다.
     * 메모·현장명·시간 기준·글자 크기·언어 중 하나라도 달라지면 키가 달라집니다.
     */
    fun stampKey(data: WatermarkData, language: AppLanguage): String {
        val trust = trustLine(data, language)?.let { it.text + ":" + it.trust.name } ?: "-"
        return listOf(
            timeText(data.capturedAtMillis, data.zone),
            dateText(data.capturedAtMillis, data.zone),
            weekdayText(data.capturedAtMillis, data.zone, language),
            memoLine(data) ?: "-",
            siteLine(data, language) ?: "-",
            trust,
            data.stampSize.step.toString(),
            language.tag
        ).joinToString("\u001F")
    }

    /** 사진에 찍히는 줄 목록입니다. 위에서 아래 순서: 메모 → 날짜·시간·요일 → 현장 → 시간 기준. */
    fun lines(data: WatermarkData, language: AppLanguage): List<String> {
        val out = ArrayList<String>(4)
        for (field in WatermarkField.entries) {
            when (field) {
                WatermarkField.MEMO -> memoLine(data)?.let { out += it }
                WatermarkField.DATE_TIME -> out += dateTimeText(
                    data.capturedAtMillis, data.zone, language
                )
                WatermarkField.SITE -> siteLine(data, language)?.let { out += it }
                WatermarkField.TIME_SOURCE -> timeSourceLine(data, language)?.let { out += it }
            }
        }
        return out
    }
}
