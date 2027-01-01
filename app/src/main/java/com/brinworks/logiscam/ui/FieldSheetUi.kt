package com.brinworks.logiscam.ui

import android.graphics.Typeface
import android.view.View
import android.widget.CompoundButton
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.FieldNaming
import com.brinworks.logiscam.core.FieldSettings
import com.brinworks.logiscam.core.FieldSortMode

/**
 * v0.8.0 현장 촬영 설정 시트(sheet_field)의 분류 칩 4개·번호 표시·편의 스위치 4개를 칠하고 클릭을 연결합니다.
 * 현장명·점검자 입력칸과 '현재 주소로 현장명 채우기'·번호 수정 대화상자는 MainActivity가 맡습니다.
 *
 * - 분류 칩: 현장별 · 날짜별 · 점검자별 · 기본 앨범
 * - 스위치 4개: 현장마다 번호 새로 시작 · 볼륨키로 촬영 · 촬영 번호 소리 안내(TTS) · 공유 시 GPS 제거
 */
object FieldSheetUi {

    private val SORTS: List<Pair<Int, FieldSortMode>> = listOf(
        R.id.btnSortSite to FieldSortMode.SITE,
        R.id.btnSortDate to FieldSortMode.DATE,
        R.id.btnSortInspector to FieldSortMode.INSPECTOR,
        R.id.btnSortAlbum to FieldSortMode.ALBUM
    )

    private data class SwitchSpec(val key: String, val rowId: Int, val switchId: Int)

    private val SWITCHES: List<SwitchSpec> = listOf(
        SwitchSpec("numberPerSite", R.id.rowNumberPerSite, R.id.swNumberPerSite),
        SwitchSpec("volKeyShutter", R.id.rowVolShutter, R.id.swVolShutter),
        SwitchSpec("ttsOnSave", R.id.rowTtsNumber, R.id.swTtsNumber),
        SwitchSpec("stripGpsOnShare", R.id.rowStripGps, R.id.swStripGps)
    )

    private fun isOn(settings: FieldSettings, key: String): Boolean = when (key) {
        "numberPerSite" -> settings.numberPerSite
        "volKeyShutter" -> settings.volKeyShutter
        "ttsOnSave" -> settings.ttsOnSave
        "stripGpsOnShare" -> settings.stripGpsOnShare
        else -> false
    }

    private fun with(settings: FieldSettings, key: String, on: Boolean): FieldSettings = when (key) {
        "numberPerSite" -> settings.copy(numberPerSite = on)
        "volKeyShutter" -> settings.copy(volKeyShutter = on)
        "ttsOnSave" -> settings.copy(ttsOnSave = on)
        "stripGpsOnShare" -> settings.copy(stripGpsOnShare = on)
        else -> settings
    }

    /**
     * 분류 칩·스위치·번호 표시·닫기 버튼을 연결합니다. 현장명·점검자 입력칸은 MainActivity가 따로 붙입니다.
     * [settingsProvider]는 항상 최신 설정을 돌려주어야 합니다(입력칸에서 점검자를 고친 뒤 스위치를 눌러도 덮어쓰지 않게).
     * 설정이 바뀌면 [onSettings]만 부르고, 화면 다시 그리기는 호출자가 [render]로 합니다.
     */
    fun bind(
        view: View,
        language: AppLanguage,
        settingsProvider: () -> FieldSettings,
        nextNumber: Int,
        onSettings: (FieldSettings) -> Unit,
        onEditNumber: () -> Unit,
        onFillAddress: () -> Unit,
        onClose: () -> Unit
    ) {
        view.findViewById<View>(R.id.btnFieldClose).setOnClickListener { onClose() }
        view.findViewById<View>(R.id.btnFieldFillAddress).setOnClickListener { onFillAddress() }
        view.findViewById<View>(R.id.rowFieldNumber).setOnClickListener { onEditNumber() }

        for ((id, mode) in SORTS) {
            val chip = view.findViewById<TextView>(id)
            chip.setOnClickListener {
                val current = settingsProvider()
                if (current.sortMode == mode) return@setOnClickListener
                onSettings(current.copy(sortMode = mode))
            }
        }
        for (spec in SWITCHES) {
            val sw = view.findViewById<SwitchCompat>(spec.switchId)
            val row = view.findViewById<View>(spec.rowId)
            val listener = CompoundButton.OnCheckedChangeListener { _, checked ->
                val current = settingsProvider()
                if (isOn(current, spec.key) == checked) return@OnCheckedChangeListener
                onSettings(with(current, spec.key, checked))
            }
            @Suppress("UNCHECKED_CAST")
            sw.tag = listener
            sw.setOnCheckedChangeListener(listener)
            row.setOnClickListener { sw.toggle() }
        }
        render(view, settingsProvider(), nextNumber, language)
    }

    /** 현재 설정에 맞춰 칩·스위치·번호 표시를 다시 칠합니다(콜백은 부르지 않습니다). */
    fun render(view: View, settings: FieldSettings, nextNumber: Int, language: AppLanguage) {
        for ((id, mode) in SORTS) {
            styleChip(view.findViewById<TextView>(id), selected = mode == settings.sortMode)
        }
        for (spec in SWITCHES) {
            val sw = view.findViewById<SwitchCompat>(spec.switchId)
            val on = isOn(settings, spec.key)
            if (sw.isChecked != on) {
                val listener = sw.tag as? CompoundButton.OnCheckedChangeListener
                sw.setOnCheckedChangeListener(null)
                sw.isChecked = on
                sw.setOnCheckedChangeListener(listener)
            }
        }
        view.findViewById<TextView>(R.id.tvFieldNumber).text = FieldNaming.badge(nextNumber)
        view.findViewById<TextView>(R.id.tvFieldSortPath).text = samplePath(settings, language)
    }

    /** 현재 분류 기준으로 저장될 위치를 짧게 보여 줍니다. 예: `DCIM/LINCAM/현장별` */
    fun samplePath(settings: FieldSettings, language: AppLanguage): String = when (settings.sortMode) {
        FieldSortMode.ALBUM -> FieldNaming.ALBUM_DIR
        else -> FieldNaming.ROOT_DIR + "/" + folderLabel(settings.sortMode, language)
    }

    private fun folderLabel(mode: FieldSortMode, language: AppLanguage): String = when (mode) {
        FieldSortMode.SITE -> when (language) {
            AppLanguage.KOREAN -> "현장명"
            AppLanguage.ENGLISH -> "site"
            AppLanguage.CHINESE -> "现场名称"
            AppLanguage.MONGOLIAN -> "талбайн_нэр"
        }
        FieldSortMode.DATE -> when (language) {
            AppLanguage.KOREAN -> "날짜(YYYYMMDD)"
            AppLanguage.ENGLISH -> "date(YYYYMMDD)"
            AppLanguage.CHINESE -> "日期(YYYYMMDD)"
            AppLanguage.MONGOLIAN -> "огноо(YYYYMMDD)"
        }
        FieldSortMode.INSPECTOR -> when (language) {
            AppLanguage.KOREAN -> "점검자"
            AppLanguage.ENGLISH -> "inspector"
            AppLanguage.CHINESE -> "检查人"
            AppLanguage.MONGOLIAN -> "шалгагч"
        }
        FieldSortMode.ALBUM -> FieldNaming.ALBUM_DIR
    }

    private fun styleChip(button: TextView, selected: Boolean) {
        if (selected) {
            button.setBackgroundResource(R.drawable.bg_chip_active)
            button.setTextColor(ContextCompat.getColor(button.context, R.color.white))
            button.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        } else {
            button.setBackgroundResource(R.drawable.bg_chip)
            button.setTextColor(ContextCompat.getColor(button.context, R.color.text2))
            button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
        }
    }
}
