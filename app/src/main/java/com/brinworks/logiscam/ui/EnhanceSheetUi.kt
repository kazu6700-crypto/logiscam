package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.EnhanceAnalysis
import com.brinworks.logiscam.core.EnhanceMode

/**
 * v0.7.0 촬영 결과 시트(sheet_export)의 `AI 스마트 보정` 모드 칩 4개와 분석 안내 한 줄을 칠합니다.
 *
 * - 칩 4개: 끄기 / 자연스럽게 / 선명하게 / 화사하게 ([EnhanceMode])
 * - 표기 원칙: 클라우드·생성형 AI가 아니라 **기기 안 자동 보정(온디바이스·오프라인)**임을 숨기지 않습니다
 *   (`enhance_section_label`·`enhance_caption`).
 * - [hint]는 촬영 직후 분석한 평균 밝기·역광 여부·권장 강도를 쉬운 말 한 줄로 보여 줍니다.
 */
object EnhanceSheetUi {

    private val CHIPS: List<Pair<Int, EnhanceMode>> = listOf(
        R.id.btnEnhanceOff to EnhanceMode.OFF,
        R.id.btnEnhanceNatural to EnhanceMode.NATURAL,
        R.id.btnEnhanceCrisp to EnhanceMode.CRISP_DOC,
        R.id.btnEnhanceVivid to EnhanceMode.VIVID_FOOD
    )

    /** 모드 칩 4개를 칠하고 누르면 [onSelect]를 부릅니다. */
    fun bindModes(
        view: View,
        language: AppLanguage,
        selected: EnhanceMode,
        onSelect: (EnhanceMode) -> Unit
    ) {
        val context = view.context
        for ((id, mode) in CHIPS) {
            val chip = view.findViewById<TextView>(id)
            val label = mode.label(language)
            chip.text = label
            chip.contentDescription = context.getString(R.string.enhance_chip_desc, label)
            chip.setOnClickListener { onSelect(mode) }
        }
        renderModes(view, selected)
    }

    /** 선택된 모드 칩만 액센트로 강조합니다(콜백 없음). */
    fun renderModes(view: View, selected: EnhanceMode) {
        for ((id, mode) in CHIPS) {
            val chip = view.findViewById<TextView>(id)
            if (mode == selected) {
                chip.setBackgroundResource(R.drawable.bg_chip_active)
                chip.setTextColor(ContextCompat.getColor(chip.context, R.color.white))
                chip.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
            } else {
                chip.setBackgroundResource(R.drawable.bg_chip)
                chip.setTextColor(ContextCompat.getColor(chip.context, R.color.text2))
                chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
            }
        }
    }

    /** 분석 결과를 안내 한 줄(2줄)로 만듭니다. 분석이 없으면 null입니다. */
    fun hint(context: Context, analysis: EnhanceAnalysis?): String? {
        if (analysis == null) return null
        val hintRes = when {
            analysis.backlit -> R.string.enhance_hint_backlit
            analysis.meanLuma < 70.0 -> R.string.enhance_hint_dark
            analysis.brightRatio > 0.30 || analysis.meanLuma > 190.0 -> R.string.enhance_hint_bright
            else -> R.string.enhance_hint_ok
        }
        return context.getString(hintRes) + "\n" +
            context.getString(R.string.enhance_hint_detail, analysis.meanLumaInt, analysis.strengthPercent)
    }

    /** [R.id.tvEnhanceHint]에 안내를 넣고, 없으면 숨깁니다. */
    fun showHint(view: View, text: String?) {
        val hint = view.findViewById<TextView>(R.id.tvEnhanceHint)
        hint.text = text.orEmpty()
        hint.visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
    }
}
