package com.brinworks.logiscam.ui

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.PhotoQuality

/**
 * v0.5.3 사진 화질 선택 시트(sheet_photo_quality)의 행 3개(고화질·표준·절약)를 칠하고 클릭을 연결합니다.
 * 화면 렌더 미리보기 테스트에서도 같은 함수를 써서 실제 시트와 같은 모습을 확인합니다.
 */
object PhotoQualitySheetUi {

    private data class Row(
        val quality: PhotoQuality,
        val rowId: Int,
        val titleId: Int,
        val descId: Int,
        val checkId: Int,
        val descRes: Int
    )

    private val ROWS = listOf(
        Row(
            PhotoQuality.HIGH, R.id.rowQualityHigh, R.id.tvQualityHighTitle,
            R.id.tvQualityHighDesc, R.id.ivQualityHighCheck, R.string.photo_quality_high_desc
        ),
        Row(
            PhotoQuality.STANDARD, R.id.rowQualityStandard, R.id.tvQualityStandardTitle,
            R.id.tvQualityStandardDesc, R.id.ivQualityStandardCheck, R.string.photo_quality_standard_desc
        ),
        Row(
            PhotoQuality.ECONOMY, R.id.rowQualityEconomy, R.id.tvQualityEconomyTitle,
            R.id.tvQualityEconomyDesc, R.id.ivQualityEconomyCheck, R.string.photo_quality_economy_desc
        )
    )

    /** [selected] 행을 강조(2dp 액센트 테두리 + 체크 원)하고, 행을 누르면 [onSelect]를 부릅니다. */
    fun bind(view: View, selected: PhotoQuality, language: AppLanguage, onSelect: (PhotoQuality) -> Unit) {
        for (row in ROWS) {
            val rowView = view.findViewById<View>(row.rowId)
            val title = view.findViewById<TextView>(row.titleId)
            val desc = view.findViewById<TextView>(row.descId)
            val check = view.findViewById<ImageView>(row.checkId)
            val isSelected = row.quality == selected
            title.text = row.quality.label(language)
            desc.text = view.context.getString(row.descRes)
            rowView.setBackgroundResource(
                if (isSelected) R.drawable.bg_stamp_row_sel else R.drawable.bg_stamp_row
            )
            check.visibility = if (isSelected) View.VISIBLE else View.GONE
            rowView.setOnClickListener { onSelect(row.quality) }
        }
    }
}
