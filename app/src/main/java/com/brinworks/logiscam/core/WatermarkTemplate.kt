package com.brinworks.logiscam.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * 사진 왼쪽 아래에 찍히는 줄의 순서입니다. (v0.4.4 → v0.5.2)
 * 메모(머리글)가 맨 위, 큰 시계와 날짜·요일이 그 아래, 현장명, 주소 순입니다.
 * 설정 목록과 사진 표시가 같은 이 순서를 쓰기 때문에 표기 순서가 어긋나지 않습니다.
 * v0.5.2: 초록색 `● 시간 기준 · …` 줄을 빼고 그 자리에 주소([ADDRESS])를 찍습니다.
 */
enum class WatermarkField(
    val labelKo: String,
    val labelEn: String,
    val labelZh: String,
    val labelMn: String
) {
    MEMO("메모", "Memo", "备注", "Тэмдэглэл"),
    DATE_TIME("날짜·시간", "Date and time", "日期·时间", "Огноо·цаг"),
    SITE("현장명", "Site name", "现场名称", "Талбайн нэр"),
    ADDRESS("주소", "Address", "地址", "Хаяг");

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> labelKo
        AppLanguage.ENGLISH -> labelEn
        AppLanguage.CHINESE -> labelZh
        AppLanguage.MONGOLIAN -> labelMn
    }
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
    private val titleEn: String,
    private val titleZh: String,
    private val titleMn: String
) {
    INBOUND_CHECK("inbound_check", "입고검수", "Inbound check", "入库检验", "Орлогын шалгалт"),
    WORK_DONE("work_done", "작업완료", "Work done", "作业完成", "Ажил дууссан"),
    DEFECT("defect", "불량기록", "Defect log", "不良记录", "Гэмтлийн бүртгэл"),
    // v0.7.0: 라이프스타일 템플릿 3종 추가 (출퇴근·학습기록·일상·식단)
    COMMUTE("commute", "출퇴근", "Clock in-out", "上下班", "Ирсэн·явсан"),
    STUDY("study", "학습기록", "Study log", "学习记录", "Суралцсан бүртгэл"),
    DAILY_MEAL("daily_meal", "일상·식단", "Daily & meal", "日常·饮食", "Өдөр тутам·хоол");

    fun title(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> titleKo
        AppLanguage.ENGLISH -> titleEn
        AppLanguage.CHINESE -> titleZh
        AppLanguage.MONGOLIAN -> titleMn
    }

    companion object {
        /** 모르는 id면 기본 템플릿(입고검수)으로 돌아갑니다. */
        fun fromId(id: String?): WatermarkTemplate =
            entries.firstOrNull { it.id == id } ?: INBOUND_CHECK
    }
}

/**
 * 워터마크 한 장에 들어가는 값입니다. (v0.5.2: 스탬프에 주소를 찍습니다.)
 * - [address]는 역지오코딩으로 다듬은 짧은 행정구역 주소입니다(예: `경기도 이천시 백사면 도립리`).
 *   주소를 못 얻으면 [latitude]·[longitude]로 위경도 폴백을 찍고, 그것도 없으면 주소 줄을 비웁니다.
 * - [timeSource]·[wallClockChanged]·[deviceClockDisagrees]는 화면의 초록색 시간 기준 줄에는 더 이상 찍지 않고
 *   PDF·CSV 보고서의 시간 출처와 내부 데이터로만 남깁니다.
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
    val stampSize: StampSize = StampSize.DEFAULT,
    /** 역지오코딩으로 다듬은 짧은 주소입니다. 예: 경기도 이천시 백사면 도립리 */
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** v0.7.0: 항목별 표시 토글(로고·메모·날짜·시간·현장명·주소·좌표). 기본값은 v0.6.7 동작과 같습니다. */
    val config: WatermarkConfig = WatermarkConfig.DEFAULT
)

/** [WatermarkData]를 사진에 찍을 줄 목록으로 바꿉니다. 순서는 [WatermarkField]와 같습니다. */
object WatermarkComposer {

    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.ROOT)
    private val timeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    private val WEEKDAY_KO = arrayOf("월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일")
    private val WEEKDAY_KO_SHORT = arrayOf("월", "화", "수", "목", "금", "토", "일")
    private val WEEKDAY_ZH = arrayOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")
    private val WEEKDAY_ZH_SHORT = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    /** v0.6.7: 몽골어 요일 — Даваа(월) … Ням(일) */
    private val WEEKDAY_MN = arrayOf("Даваа", "Мягмар", "Лхагва", "Пүрэв", "Баасан", "Бямба", "Ням")
    private val WEEKDAY_MN_SHORT = arrayOf("Да", "Мя", "Лх", "Пү", "Ба", "Бя", "Ня")

    /** 날짜 부분입니다. 예: 2026.12.28 */
    fun dateText(millis: Long, zone: ZoneId): String =
        dateFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** 시각 부분입니다. 초 없이 시:분까지만 찍습니다. 예: 10:28 */
    fun timeText(millis: Long, zone: ZoneId): String =
        timeFormatter.format(Instant.ofEpochMilli(millis).atZone(zone))

    /** 요일 전체 이름입니다. 한국어 `월요일`, 영어 `Monday`, 중국어 `星期一`, 몽골어 `Даваа`. */
    fun weekdayText(millis: Long, zone: ZoneId, language: AppLanguage): String {
        val day = Instant.ofEpochMilli(millis).atZone(zone).dayOfWeek
        return when (language) {
            AppLanguage.KOREAN -> WEEKDAY_KO[day.value - 1]
            AppLanguage.ENGLISH -> day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            AppLanguage.CHINESE -> WEEKDAY_ZH[day.value - 1]
            AppLanguage.MONGOLIAN -> WEEKDAY_MN[day.value - 1]
        }
    }

    /** 요일 짧은 이름입니다. 한국어 `월`, 영어 `Mon`, 중국어 `周一`, 몽골어 `Да`. */
    fun weekdayShortText(millis: Long, zone: ZoneId, language: AppLanguage): String {
        val day = Instant.ofEpochMilli(millis).atZone(zone).dayOfWeek
        return when (language) {
            AppLanguage.KOREAN -> WEEKDAY_KO_SHORT[day.value - 1]
            AppLanguage.ENGLISH -> day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            AppLanguage.CHINESE -> WEEKDAY_ZH_SHORT[day.value - 1]
            AppLanguage.MONGOLIAN -> WEEKDAY_MN_SHORT[day.value - 1]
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
        val prefix = when (language) {
            AppLanguage.KOREAN -> "현장 "
            AppLanguage.ENGLISH -> "Site "
            AppLanguage.CHINESE -> "现场 "
            AppLanguage.MONGOLIAN -> "Талбай "
        }
        return prefix + site
    }

    /**
     * 워터마크 맨 아래 주소 줄입니다. (v0.5.2 — 예전 초록색 `● 시간 기준 · …` 줄 자리)
     * 짧은 주소가 있으면 주소를, 없으면 위경도 폴백(`위도 37.40712, 경도 127.53959`)을,
     * 둘 다 없으면 null(줄을 그리지 않음)입니다. 시간 기준 색·점은 찍지 않습니다.
     */
    fun locationLine(data: WatermarkData, language: AppLanguage): String? =
        AddressFormat.locationLine(data.address, data.latitude, data.longitude, language)

    /**
     * 보고서용 시간 출처·시계 경고 문구입니다. (내부 기록용)
     * v0.5.2부터 사진·동영상 스탬프 줄에는 찍지 않습니다.
     */
    fun timeSourceLine(data: WatermarkData, language: AppLanguage): String? {
        val source = data.timeSource ?: return null
        val base = when (source) {
            ClockSource.ANDROID_NETWORK -> when (language) {
                AppLanguage.KOREAN -> "네트워크 기준(OS)"
                AppLanguage.ENGLISH -> "Network time (OS)"
                AppLanguage.CHINESE -> "网络标准时间（系统）"
                AppLanguage.MONGOLIAN -> "Сүлжээний цаг (OS)"
            }
            ClockSource.DEVICE_OFFLINE -> when (language) {
                AppLanguage.KOREAN -> "오프라인 · 기기 시간(미확인)"
                AppLanguage.ENGLISH -> "Offline · device time (unverified)"
                AppLanguage.CHINESE -> "离线 · 设备时间（未确认）"
                AppLanguage.MONGOLIAN -> "Офлайн · төхөөрөмжийн цаг (баталгаажаагүй)"
            }
            ClockSource.DEVICE_NETWORK_UNAVAILABLE -> when (language) {
                AppLanguage.KOREAN -> "기기 시간(네트워크 확인 불가)"
                AppLanguage.ENGLISH -> "Device time (network unavailable)"
                AppLanguage.CHINESE -> "设备时间（无法联网确认）"
                AppLanguage.MONGOLIAN -> "Төхөөрөмжийн цаг (сүлжээгээр шалгах боломжгүй)"
            }
        }
        val flag = when {
            data.wallClockChanged -> when (language) {
                AppLanguage.KOREAN -> "기기 시계 변경 감지"
                AppLanguage.ENGLISH -> "Device clock changed"
                AppLanguage.CHINESE -> "检测到设备时钟已更改"
                AppLanguage.MONGOLIAN -> "Төхөөрөмжийн цаг өөрчлөгдсөнийг илрүүлсэн"
            }
            data.deviceClockDisagrees -> when (language) {
                AppLanguage.KOREAN -> "기기 시계와 차이 있음"
                AppLanguage.ENGLISH -> "Differs from device clock"
                AppLanguage.CHINESE -> "与设备时钟不一致"
                AppLanguage.MONGOLIAN -> "Төхөөрөмжийн цагаас зөрүүтэй"
            }
            else -> null
        }
        val prefix = when (language) {
            AppLanguage.KOREAN -> "시간 기준: "
            AppLanguage.ENGLISH -> "Time: "
            AppLanguage.CHINESE -> "时间基准："
            AppLanguage.MONGOLIAN -> "Цагийн эх сурвалж: "
        }
        return prefix + listOfNotNull(base, flag).joinToString(" · ")
    }

    /**
     * 동영상 스탬프 텍스처를 다시 그려야 하는지 비교하는 키입니다. (v0.5.0 → v0.5.2)
     * 스탬프에는 초가 없으므로 같은 분 안에서는 시각이 바뀌어도 키가 같습니다.
     * 메모·현장명·주소·글자 크기·언어·항목 토글·현장보드 중 하나라도 달라지면 키가 달라집니다.
     */
    fun stampKey(data: WatermarkData, language: AppLanguage): String {
        val location = locationLine(data, language) ?: "-"
        return listOf(
            timeText(data.capturedAtMillis, data.zone),
            dateText(data.capturedAtMillis, data.zone),
            weekdayText(data.capturedAtMillis, data.zone, language),
            memoLine(data) ?: "-",
            siteLine(data, language) ?: "-",
            location,
            data.stampSize.step.toString(),
            language.tag,
            // v0.7.0: 항목 표시 토글이 바뀌면 동영상 스탬프 텍스처도 다시 그립니다.
            data.config.keyCode(),
            // v0.8.0: 현장보드(표) ON/OFF도 캐시 키에 넣어 켜고 끄면 다시 그립니다.
            if (data.config.showFieldBoard) "B" else "-"
        ).joinToString("\u001F")
    }

    /**
     * v0.7.0: 좌표 줄입니다. `좌표` 토글을 켰을 때만 위경도를 한 줄 더 찍습니다.
     * 주소가 없을 때 주소 자리에 위경도가 대신 찍히는 기존 폴백([locationLine])과 다릅니다.
     */
    fun coordinateLine(data: WatermarkData, language: AppLanguage): String? {
        if (!data.config.showCoordinates) return null
        return AddressFormat.coordinateText(data.latitude, data.longitude, language)
    }

    /** v0.7.0: 주소 줄입니다. `주소` 토글이 꺼져 있으면 null입니다(없으면 위경도 폴백은 기존 그대로). */
    fun visibleAddressLine(data: WatermarkData, language: AppLanguage): String? {
        if (!data.config.showAddress) return null
        return locationLine(data, language)
    }

    /**
     * 사진에 찍히는 줄 목록입니다. 위에서 아래 순서: 메모 → 날짜·시간·요일 → 현장 → 주소 → (좌표).
     * v0.7.0: [WatermarkData.config]의 항목 토글을 따릅니다. 기본값은 v0.6.7과 같은 목록입니다.
     */
    fun lines(data: WatermarkData, language: AppLanguage): List<String> {
        val out = ArrayList<String>(5)
        val config = data.config
        for (field in WatermarkField.entries) {
            when (field) {
                WatermarkField.MEMO -> if (config.showMemo) memoLine(data)?.let { out += it }
                WatermarkField.DATE_TIME -> if (config.showDateTime) out += dateTimeText(
                    data.capturedAtMillis, data.zone, language
                )
                WatermarkField.SITE -> if (config.showSite) siteLine(data, language)?.let { out += it }
                WatermarkField.ADDRESS -> if (config.showAddress) locationLine(data, language)?.let { out += it }
            }
        }
        // 좌표 줄은 따로 켰을 때만 맨 아래에 더합니다(주소 폴백으로 이미 같은 문구가 있으면 겹치지 않게).
        coordinateLine(data, language)?.let { coord ->
            if (out.lastOrNull() != coord) out += coord
        }
        return out
    }
}
