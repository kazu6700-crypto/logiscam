package com.brinworks.logiscam.ui

import android.graphics.Typeface
import android.view.View
import android.widget.CompoundButton
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.StampSize
import com.brinworks.logiscam.core.WatermarkConfig
import com.brinworks.logiscam.core.WatermarkItem
import com.brinworks.logiscam.core.WatermarkTemplate

/**
 * v0.7.0 워터마크 편집 시트(sheet_stamp)의 6칸 템플릿 격자·항목별 표시 토글 6개·스탬프 크기 5단계를
 * 칠하고 클릭을 연결합니다. 미리보기·메모·현장명 입력칸은 MainActivity가 그대로 맡습니다.
 *
 * - 템플릿 6칸: 입고검수 · 작업완료 · 불량기록 · 출퇴근 · 학습기록 · 일상·식단
 * - 토글 6개: 로고 · 메모/제목 · 날짜·시간 · 현장명 · 주소 · 좌표 (행 아무 곳이나 누르면 스위치가 바뀝니다)
 * - 스탬프 크기 5단계(아주 작게 ~ 아주 크게)
 * - v0.8.0: 현장보드(표 오버레이) 토글 1개 추가(현장명·위치·내용·일자 표를 사진 위에 얹음)
 * - [bind]로 한 번 연결한 뒤 상태가 바뀌면 [render]만 다시 불러 칩·스위치 모양을 맞춥니다.
 *   (화면 렌더 미리보기 테스트에서도 같은 함수를 써서 실제 시트와 같은 모습을 확인합니다)
 */
object WatermarkEditSheetUi {

    private val TEMPLATES: List<Pair<Int, WatermarkTemplate>> = listOf(
        R.id.btnTplInbound to WatermarkTemplate.INBOUND_CHECK,
        R.id.btnTplWork to WatermarkTemplate.WORK_DONE,
        R.id.btnTplDefect to WatermarkTemplate.DEFECT,
        R.id.btnTplCommute to WatermarkTemplate.COMMUTE,
        R.id.btnTplStudy to WatermarkTemplate.STUDY,
        R.id.btnTplDaily to WatermarkTemplate.DAILY_MEAL
    )

    private val SIZES: List<Pair<Int, StampSize>> = listOf(
        R.id.btnSize0 to StampSize.XSMALL,
        R.id.btnSize1 to StampSize.SMALL,
        R.id.btnSize2 to StampSize.MEDIUM,
        R.id.btnSize3 to StampSize.LARGE,
        R.id.btnSize4 to StampSize.XLARGE
    )

    private data class ToggleSpec(
        val item: WatermarkItem,
        val rowId: Int,
        val labelId: Int,
        val switchId: Int
    )

    private val TOGGLES: List<ToggleSpec> = listOf(
        ToggleSpec(WatermarkItem.LOGO, R.id.rowWmLogo, R.id.tvWmLogoLabel, R.id.swWmLogo),
        ToggleSpec(WatermarkItem.MEMO, R.id.rowWmMemo, R.id.tvWmMemoLabel, R.id.swWmMemo),
        ToggleSpec(WatermarkItem.DATE_TIME, R.id.rowWmDateTime, R.id.tvWmDateTimeLabel, R.id.swWmDateTime),
        ToggleSpec(WatermarkItem.SITE, R.id.rowWmSite, R.id.tvWmSiteLabel, R.id.swWmSite),
        ToggleSpec(WatermarkItem.ADDRESS, R.id.rowWmAddress, R.id.tvWmAddressLabel, R.id.swWmAddress),
        ToggleSpec(WatermarkItem.COORDINATES, R.id.rowWmCoords, R.id.tvWmCoordsLabel, R.id.swWmCoords)
    )

    /** 템플릿 6칸·크기 5단계·토글 6개를 칠하고 클릭을 연결합니다. */
    fun bind(
        view: View,
        language: AppLanguage,
        template: WatermarkTemplate,
        config: WatermarkConfig,
        stampSize: StampSize,
        onTemplate: (WatermarkTemplate) -> Unit,
        onConfig: (WatermarkConfig) -> Unit,
        onSize: (StampSize) -> Unit
    ) {
        for ((id, tpl) in TEMPLATES) {
            val chip = view.findViewById<TextView>(id)
            chip.text = tpl.title(language)
            chip.setOnClickListener { onTemplate(tpl) }
        }
        for ((id, size) in SIZES) {
            val chip = view.findViewById<TextView>(id)
            chip.text = size.label(language)
            chip.setOnClickListener { onSize(size) }
        }
        var current = config
        for (spec in TOGGLES) {
            val label = view.findViewById<TextView>(spec.labelId)
            label.text = spec.item.label(language)
            val sw = view.findViewById<SwitchCompat>(spec.switchId)
            val row = view.findViewById<View>(spec.rowId)
            val listener = CompoundButton.OnCheckedChangeListener { _, checked ->
                if (current.isOn(spec.item) == checked) return@OnCheckedChangeListener
                current = current.with(spec.item, checked)
                onConfig(current)
            }
            @Suppress("UNCHECKED_CAST")
            sw.tag = listener
            sw.setOnCheckedChangeListener(listener)
            // 행 아무 곳이나 누르면 스위치를 토글합니다(스위치 자체는 clickable=false).
            row.setOnClickListener { sw.toggle() }
        }
        // v0.8.0 현장보드(표 오버레이) 토글 — WatermarkItem 6개와 별도로 showFieldBoard 를 켜고 끕니다.
        val swBoard = view.findViewById<SwitchCompat>(R.id.swWmBoard)
        val rowBoard = view.findViewById<View>(R.id.rowWmBoard)
        val boardListener = CompoundButton.OnCheckedChangeListener { _, checked ->
            if (current.showFieldBoard == checked) return@OnCheckedChangeListener
            current = current.withFieldBoard(checked)
            onConfig(current)
        }
        @Suppress("UNCHECKED_CAST")
        swBoard.tag = boardListener
        swBoard.setOnCheckedChangeListener(boardListener)
        rowBoard.setOnClickListener { swBoard.toggle() }
        render(view, template, config, stampSize)
    }

    /** 현재 상태에 맞춰 선택된 템플릿·크기 칩과 토글 스위치 모양을 다시 칠합니다(콜백은 부르지 않습니다). */
    fun render(
        view: View,
        template: WatermarkTemplate,
        config: WatermarkConfig,
        stampSize: StampSize
    ) {
        for ((id, tpl) in TEMPLATES) {
            styleChip(view.findViewById<TextView>(id), selected = tpl == template)
        }
        for ((id, size) in SIZES) {
            styleChip(view.findViewById<TextView>(id), selected = size == stampSize)
        }
        for (spec in TOGGLES) {
            val sw = view.findViewById<SwitchCompat>(spec.switchId)
            val on = config.isOn(spec.item)
            if (sw.isChecked != on) {
                val listener = sw.tag as? CompoundButton.OnCheckedChangeListener
                sw.setOnCheckedChangeListener(null)
                sw.isChecked = on
                sw.setOnCheckedChangeListener(listener)
            }
        }
        // v0.8.0 현장보드 토글 상태
        val swBoard = view.findViewById<SwitchCompat>(R.id.swWmBoard)
        if (swBoard.isChecked != config.showFieldBoard) {
            val listener = swBoard.tag as? CompoundButton.OnCheckedChangeListener
            swBoard.setOnCheckedChangeListener(null)
            swBoard.isChecked = config.showFieldBoard
            swBoard.setOnCheckedChangeListener(listener)
        }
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
