package com.brinworks.logiscam.ui

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.AppLanguage

/**
 * v0.6.4 언어 선택 시트(sheet_language)의 행을 칠하고 클릭을 연결합니다.
 * v0.6.7: 4번째 행 `Монгол`(몽골어)을 더해 한국어·English·中文 (简体)·Монгол 4개 언어를 보여 줍니다.
 * 선택된 언어 행은 2dp 액센트 테두리 + 체크 원으로 강조합니다(화질 선택 시트와 같은 모양).
 */
object LanguageSheetUi {

    private data class Row(
        val language: AppLanguage,
        val rowId: Int,
        val titleId: Int,
        val checkId: Int,
        val titleRes: Int
    )

    private val ROWS = listOf(
        Row(AppLanguage.KOREAN, R.id.rowLanguageKo, R.id.tvLanguageKo, R.id.ivLanguageKoCheck, R.string.language_option_ko),
        Row(AppLanguage.ENGLISH, R.id.rowLanguageEn, R.id.tvLanguageEn, R.id.ivLanguageEnCheck, R.string.language_option_en),
        Row(AppLanguage.CHINESE, R.id.rowLanguageZh, R.id.tvLanguageZh, R.id.ivLanguageZhCheck, R.string.language_option_zh),
        Row(AppLanguage.MONGOLIAN, R.id.rowLanguageMn, R.id.tvLanguageMn, R.id.ivLanguageMnCheck, R.string.language_option_mn)
    )

    /** [selected] 언어 행을 강조하고, 행을 누르면 [onSelect]를 부릅니다. */
    fun bind(view: View, selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
        for (row in ROWS) {
            val rowView = view.findViewById<View>(row.rowId)
            val title = view.findViewById<TextView>(row.titleId)
            val check = view.findViewById<ImageView>(row.checkId)
            val isSelected = row.language == selected
            // 언어 이름은 어느 화면에서도 그 언어의 원래 이름(한국어·English·中文 (简体)·Монгол)으로 보여 줍니다.
            title.text = view.context.getString(row.titleRes)
            rowView.setBackgroundResource(
                if (isSelected) R.drawable.bg_stamp_row_sel else R.drawable.bg_stamp_row
            )
            check.visibility = if (isSelected) View.VISIBLE else View.GONE
            rowView.setOnClickListener { onSelect(row.language) }
        }
    }
}
