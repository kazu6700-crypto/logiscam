package com.brinworks.logiscam.core

import android.content.SharedPreferences

/**
 * v0.7.0: 워터마크(스탬프)에 표시할 항목 6가지입니다.
 *
 * - 기존 v0.6.7 표시 순서(메모 → 날짜·시간 → 현장명 → 주소)는 그대로 두고,
 *   새 항목으로 **로고**(맨 위 브랜드 표식)와 **좌표**(주소 아래 위경도 줄)를 더했습니다.
 * - [defaultOn]은 v0.6.7 동작과 같은 회귀 방지 기본값입니다.
 *   메모·날짜·시간·현장명·주소는 켜짐, 로고·좌표는 꺼짐입니다.
 * - 선택값은 SharedPreferences("logiscam")의 `wm_show_<항목>` 불리언으로 저장합니다.
 *   ([WatermarkConfigStore] 참고)
 */
enum class WatermarkItem(
    val key: String,
    private val labelKo: String,
    private val labelEn: String,
    private val labelZh: String,
    private val labelMn: String,
    val defaultOn: Boolean
) {
    LOGO("logo", "로고", "Logo", "标志", "Лого", false),
    MEMO("memo", "메모/제목", "Memo / title", "备注/标题", "Тэмдэглэл/гарчиг", true),
    DATE_TIME("datetime", "날짜·시간", "Date and time", "日期·时间", "Огноо·цаг", true),
    SITE("site", "현장명", "Site name", "现场名称", "Талбайн нэр", true),
    ADDRESS("address", "주소", "Address", "地址", "Хаяг", true),
    COORDINATES("coords", "좌표", "Coordinates", "坐标", "Координат", false);

    /** SharedPreferences 저장 키입니다. 예: `wm_show_logo` */
    val prefsKey: String get() = "wm_show_$key"

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> labelKo
        AppLanguage.ENGLISH -> labelEn
        AppLanguage.CHINESE -> labelZh
        AppLanguage.MONGOLIAN -> labelMn
    }
}

/**
 * v0.7.0: 워터마크 항목별 표시 토글 묶음입니다. 순수 Kotlin 데이터라 단위 테스트로 검증합니다.
 *
 * v0.8.0: [showFieldBoard] — 사진 위에 `현장명 · 위치 · 내용 · 일자` 표(현장보드)를 얹는 ON/OFF를 더했습니다.
 * 기본값은 꺼짐이라 v0.7.0 동작(기존 스탬프만)이 그대로 유지됩니다.
 *
 * 기본값([DEFAULT])은 v0.6.7과 똑같이 메모·날짜·시간·현장명·주소가 켜지고 로고·좌표가 꺼져 있습니다.
 * 이 값이 [WatermarkData.config]로 넘어가면 [WatermarkComposer], [WatermarkRenderer],
 * 미리보기([com.brinworks.logiscam.ui.WatermarkPreviewView])가 모두 같은 규칙으로 그립니다.
 */
data class WatermarkConfig(
    val showLogo: Boolean = false,
    val showMemo: Boolean = true,
    val showDateTime: Boolean = true,
    val showSite: Boolean = true,
    val showAddress: Boolean = true,
    val showCoordinates: Boolean = false,
    /** v0.8.0: 현장보드(현장명·위치·내용·일자 표 오버레이) ON/OFF. 기본 꺼짐(v0.7.0 동작 유지). */
    val showFieldBoard: Boolean = false
) {

    /** [item] 항목이 표시되는지입니다. */
    fun isOn(item: WatermarkItem): Boolean = when (item) {
        WatermarkItem.LOGO -> showLogo
        WatermarkItem.MEMO -> showMemo
        WatermarkItem.DATE_TIME -> showDateTime
        WatermarkItem.SITE -> showSite
        WatermarkItem.ADDRESS -> showAddress
        WatermarkItem.COORDINATES -> showCoordinates
    }

    /** [item] 항목만 [on]으로 바꾼 새 설정입니다(원래 값은 그대로). */
    fun with(item: WatermarkItem, on: Boolean): WatermarkConfig = when (item) {
        WatermarkItem.LOGO -> copy(showLogo = on)
        WatermarkItem.MEMO -> copy(showMemo = on)
        WatermarkItem.DATE_TIME -> copy(showDateTime = on)
        WatermarkItem.SITE -> copy(showSite = on)
        WatermarkItem.ADDRESS -> copy(showAddress = on)
        WatermarkItem.COORDINATES -> copy(showCoordinates = on)
    }

    /** v0.8.0: 현장보드(표) ON/OFF만 바꾼 새 설정입니다. */
    fun withFieldBoard(on: Boolean): WatermarkConfig = copy(showFieldBoard = on)

    /** 글자 줄이 하나라도 남는지입니다. 로고만 켜도 스탬프 블록은 그려집니다. */
    val hasAnyText: Boolean
        get() = showMemo || showDateTime || showSite || showAddress || showCoordinates

    /** 아무것도 표시하지 않는 설정인지입니다(현장보드도 꺼져 있어야 빈 설정). */
    val isBlank: Boolean
        get() = !showLogo && !hasAnyText && !showFieldBoard

    /** 동영상 스탬프 텍스처 캐시 키에 넣는 짧은 표시입니다. 예: `101110` */
    fun keyCode(): String = buildString(6) {
        append(if (showLogo) '1' else '0')
        append(if (showMemo) '1' else '0')
        append(if (showDateTime) '1' else '0')
        append(if (showSite) '1' else '0')
        append(if (showAddress) '1' else '0')
        append(if (showCoordinates) '1' else '0')
    }

    companion object {
        /** v0.6.7 동작과 같은 기본값: 메모·날짜·시간·현장명·주소 ON, 로고·좌표 OFF */
        val DEFAULT: WatermarkConfig = WatermarkConfig()
    }
}

/**
 * v0.7.0: [WatermarkConfig]를 SharedPreferences("logiscam")에 읽고 쓰는 도우미입니다.
 * 저장된 값이 없으면 [WatermarkItem.defaultOn]을 써서 v0.6.7 사용자 동작이 바뀌지 않게 합니다.
 */
object WatermarkConfigStore {

    fun load(prefs: SharedPreferences): WatermarkConfig = WatermarkConfig(
        showLogo = prefs.getBoolean(WatermarkItem.LOGO.prefsKey, WatermarkItem.LOGO.defaultOn),
        showMemo = prefs.getBoolean(WatermarkItem.MEMO.prefsKey, WatermarkItem.MEMO.defaultOn),
        showDateTime = prefs.getBoolean(WatermarkItem.DATE_TIME.prefsKey, WatermarkItem.DATE_TIME.defaultOn),
        showSite = prefs.getBoolean(WatermarkItem.SITE.prefsKey, WatermarkItem.SITE.defaultOn),
        showAddress = prefs.getBoolean(WatermarkItem.ADDRESS.prefsKey, WatermarkItem.ADDRESS.defaultOn),
        showCoordinates = prefs.getBoolean(WatermarkItem.COORDINATES.prefsKey, WatermarkItem.COORDINATES.defaultOn),
        showFieldBoard = prefs.getBoolean(BOARD_PREFS_KEY, false)
    )

    fun save(prefs: SharedPreferences, config: WatermarkConfig) {
        prefs.edit()
            .putBoolean(WatermarkItem.LOGO.prefsKey, config.showLogo)
            .putBoolean(WatermarkItem.MEMO.prefsKey, config.showMemo)
            .putBoolean(WatermarkItem.DATE_TIME.prefsKey, config.showDateTime)
            .putBoolean(WatermarkItem.SITE.prefsKey, config.showSite)
            .putBoolean(WatermarkItem.ADDRESS.prefsKey, config.showAddress)
            .putBoolean(WatermarkItem.COORDINATES.prefsKey, config.showCoordinates)
            .putBoolean(BOARD_PREFS_KEY, config.showFieldBoard)
            .apply()
    }

    /** v0.8.0: 현장보드(표 오버레이) 토글 저장 키입니다. */
    const val BOARD_PREFS_KEY = "wm_show_board"
}
