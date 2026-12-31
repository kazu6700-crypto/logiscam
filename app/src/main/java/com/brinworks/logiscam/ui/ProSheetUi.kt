package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.style.ReplacementSpan
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.R
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * v0.6.5 PRO 안내 바텀시트(sheet_pro)를 칠하고 스위치·버튼 클릭을 연결합니다.
 *
 * - `PRO 상태 미리보기` 스위치([R.id.swProPreview])는 검수·실기기 테스트용으로 PRO 권한을 켜고 끕니다
 *   (실제 결제·계정·서버 호출 없음). 켜고 끌 때마다 [onTogglePro]를 부릅니다.
 * - `Google Play 결제 연동 준비 중` 버튼([R.id.btnProSubscribe])은 [onPendingClick]으로 준비 중 안내만 합니다.
 * - 내보내기 버튼용 작은 `PRO` 배지([label])도 이 파일에서 만듭니다(앰버 알약 + 어두운 글자).
 */
object ProSheetUi {

    /**
     * 버튼 글자에 작은 `PRO` 알약 배지를 붙입니다. [showBadge]가 false(PRO 활성)이면 원래 글자만 돌려줍니다.
     * 예: 무료 → `PDF 저장  PRO`, PRO → `PDF 저장`
     */
    fun label(context: Context, labelRes: Int, showBadge: Boolean): CharSequence {
        val base = context.getString(labelRes)
        if (!showBadge) return base
        val badge = context.getString(R.string.pro_badge)
        val text = "$base  $badge"
        val spanned = SpannableString(text)
        val start = base.length + 2
        spanned.setSpan(
            ProPillSpan(
                density = context.resources.displayMetrics.density,
                bgColor = ContextCompat.getColor(context, R.color.pro_badge_bg),
                textColor = ContextCompat.getColor(context, R.color.pro_badge_text)
            ),
            start,
            text.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        return spanned
    }

    /** 시트 안의 스위치·상태 문구를 [isPro]에 맞추고 클릭을 연결합니다. */
    fun bind(
        view: View,
        isPro: Boolean,
        onTogglePro: (Boolean) -> Unit,
        onPendingClick: () -> Unit,
        onClose: () -> Unit
    ) {
        val context = view.context
        val sw = view.findViewById<SwitchCompat>(R.id.swProPreview)
        val state = view.findViewById<TextView>(R.id.tvProState)
        val row = view.findViewById<View>(R.id.rowProPreview)

        fun render(pro: Boolean) {
            if (sw.isChecked != pro) sw.isChecked = pro
            state.text = context.getString(
                if (pro) R.string.pro_state_pro else R.string.pro_state_free
            )
        }

        render(isPro)
        sw.setOnCheckedChangeListener { _, checked ->
            render(checked)
            onTogglePro(checked)
        }
        // 스위치를 직접 눌러도 되고, 행 아무 곳이나 눌러도 같은 스위치를 토글합니다.
        row.setOnClickListener { sw.toggle() }
        view.findViewById<View>(R.id.btnProClose).setOnClickListener { onClose() }
        view.findViewById<View>(R.id.btnProSubscribe).setOnClickListener { onPendingClick() }
    }

    /**
     * 버튼 글자 끝에 붙는 작은 `PRO` 알약입니다. 주변 글자보다 조금 작게(0.72배) 그리되 같은 기준선을 씁니다.
     * 배경 알약은 [ReplacementSpan]이 직접 그립니다.
     */
    class ProPillSpan(
        private val density: Float,
        private val bgColor: Int,
        private val textColor: Int
    ) : ReplacementSpan() {

        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        private fun badgePaint(paint: Paint): TextPaint = TextPaint(paint).apply {
            textSize = paint.textSize * BADGE_SCALE
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            color = textColor
        }

        override fun getSize(
            paint: Paint,
            text: CharSequence?,
            start: Int,
            end: Int,
            fm: Paint.FontMetricsInt?
        ): Int {
            val tp = badgePaint(paint)
            val width = tp.measureText(text, start, end)
            val padH = density * PAD_H_DP
            val padV = density * PAD_V_DP
            if (fm != null) {
                val original = paint.fontMetrics
                val badge = tp.fontMetrics
                fm.ascent = min(original.ascent.toInt(), (badge.ascent - padV).toInt())
                fm.top = min(original.top.toInt(), (badge.top - padV).toInt())
                fm.descent = max(original.descent.toInt(), (badge.descent + padV).toInt())
                fm.bottom = max(original.bottom.toInt(), (badge.bottom + padV).toInt())
                fm.leading = original.leading.toInt()
            }
            return ceil(width + padH * 2f).toInt().coerceAtLeast(0)
        }

        override fun draw(
            canvas: Canvas,
            text: CharSequence?,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint
        ) {
            if (text == null) return
            val tp = badgePaint(paint)
            val width = tp.measureText(text, start, end)
            val padH = density * PAD_H_DP
            val padV = density * PAD_V_DP
            val metrics = tp.fontMetrics
            val baseline = y.toFloat()
            val rect = RectF(
                x,
                baseline + metrics.ascent - padV,
                x + width + padH * 2f,
                baseline + metrics.descent + padV
            )
            bgPaint.color = bgColor
            val radius = rect.height() / 2f
            canvas.drawRoundRect(rect, radius, radius, bgPaint)
            canvas.drawText(text, start, end, x + padH, baseline, tp)
        }

        private companion object {
            const val BADGE_SCALE = 0.72f
            const val PAD_H_DP = 4f
            const val PAD_V_DP = 1.5f
        }
    }
}
