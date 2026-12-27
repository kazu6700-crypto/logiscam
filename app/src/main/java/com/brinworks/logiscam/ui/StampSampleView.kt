package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/**
 * 스탬프 시트의 미니 워터마크 샘플(72×44dp): 배경 #0B1220 라운드 8dp + 왼쪽 2dp accent 바 + 시각 14sp Bold.
 * 시각 글자(예: 17:42:14)가 72dp 폭을 넘으면 글자 크기를 줄여 한 줄에 맞춥니다.
 */
class StampSampleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B1220.toInt() }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2F6FEB.toInt() }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val rect = RectF()

    var sampleTime: String = "17:42:14"
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val radius = 8f * density
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val barLeft = 8f * density
        val barW = 2f * density
        val barInset = 10f * density
        canvas.drawRoundRect(
            RectF(barLeft, barInset, barLeft + barW, h - barInset),
            barW / 2f, barW / 2f, barPaint
        )

        val textLeft = barLeft + barW + 4f * density
        val available = w - textLeft - 4f * density
        textPaint.textSize = 14f * scaledDensity
        val measured = textPaint.measureText(sampleTime)
        if (measured > available && measured > 0f) {
            textPaint.textSize = textPaint.textSize * (available / measured)
        }
        val fm = textPaint.fontMetrics
        val baseline = h / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(sampleTime, textLeft, baseline, textPaint)
    }
}
