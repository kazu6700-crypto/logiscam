package com.brinworks.logiscam.core

import android.content.SharedPreferences

/**
 * v0.8.0: 현장 촬영 설정 묶음입니다(순수 데이터 — SharedPreferences 저장은 [FieldSettingsStore]).
 *
 * - [inspector] 점검자 이름(파일 이름 `현장명_번호_점검자`의 마지막 토막)
 * - [sortMode] 저장 폴더 분류 기준(현장별 기본 · 날짜별 · 점검자별 · 기본 앨범)
 * - [numberPerSite] 촬영 번호를 현장마다 새로 시작할지(기본 켬), 끄면 전체 하나로 셉니다
 * - [volKeyShutter] 볼륨 위/아래 키로 사진 촬영(기본 켬)
 * - [ttsOnSave] 저장 직후 촬영 번호를 소리로 안내(기본 끔)
 * - [stripGpsOnShare] 공유할 때 위치정보(GPS EXIF)를 지운 사본으로 보냄(기본 켬)
 */
data class FieldSettings(
    val inspector: String = "",
    val sortMode: FieldSortMode = FieldSortMode.SITE,
    val numberPerSite: Boolean = true,
    val volKeyShutter: Boolean = true,
    val ttsOnSave: Boolean = false,
    val stripGpsOnShare: Boolean = true
) {
    companion object {
        val DEFAULT: FieldSettings = FieldSettings()
    }
}

/**
 * v0.8.0: [FieldSettings]를 SharedPreferences("logiscam")에 읽고 쓰는 도우미입니다.
 * 저장된 값이 없으면 v0.8.0 기본값(현장별 분류·현장별 번호·볼륨키 촬영·GPS 제거 ON, TTS OFF)을 씁니다.
 */
object FieldSettingsStore {

    const val KEY_INSPECTOR = "field_inspector"
    const val KEY_SORT_MODE = "field_sort_mode"
    const val KEY_NUMBER_PER_SITE = "field_number_per_site"
    const val KEY_VOL_SHUTTER = "field_vol_shutter"
    const val KEY_TTS_ON_SAVE = "field_tts_on_save"
    const val KEY_STRIP_GPS = "field_strip_gps"

    fun load(prefs: SharedPreferences): FieldSettings {
        val d = FieldSettings.DEFAULT
        return FieldSettings(
            inspector = prefs.getString(KEY_INSPECTOR, d.inspector) ?: d.inspector,
            sortMode = FieldSortMode.fromValue(prefs.getString(KEY_SORT_MODE, d.sortMode.prefsValue)),
            numberPerSite = prefs.getBoolean(KEY_NUMBER_PER_SITE, d.numberPerSite),
            volKeyShutter = prefs.getBoolean(KEY_VOL_SHUTTER, d.volKeyShutter),
            ttsOnSave = prefs.getBoolean(KEY_TTS_ON_SAVE, d.ttsOnSave),
            stripGpsOnShare = prefs.getBoolean(KEY_STRIP_GPS, d.stripGpsOnShare)
        )
    }

    fun save(prefs: SharedPreferences, settings: FieldSettings) {
        prefs.edit()
            .putString(KEY_INSPECTOR, settings.inspector)
            .putString(KEY_SORT_MODE, settings.sortMode.prefsValue)
            .putBoolean(KEY_NUMBER_PER_SITE, settings.numberPerSite)
            .putBoolean(KEY_VOL_SHUTTER, settings.volKeyShutter)
            .putBoolean(KEY_TTS_ON_SAVE, settings.ttsOnSave)
            .putBoolean(KEY_STRIP_GPS, settings.stripGpsOnShare)
            .apply()
    }
}
