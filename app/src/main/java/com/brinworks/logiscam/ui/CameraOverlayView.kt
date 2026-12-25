package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View

/** 카메라 미리보기 위에 얇은 모서리 브래킷·십자선·눈금을 그리는 최소 장식입니다. */
class CameraOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(205, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1.6f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val faintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(34, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(115, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(210, 255, 255, 255)
        textSize = 9f * resources.displayMetrics.scaledDensity
        typeface = Typeface.MONOSPACE
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 16, 28, 45)
        style = Paint.Style.FILL
    }

    var modeLabel: String = "DATE"
        set(value) {
            field = value
            invalidate()
        }

    /** 오른쪽 아래 모드 배지의 둘째 줄입니다. */
    var badgeSubtitle: String = "0.5–1.0 m"
        set(value) {
            field = value
            invalidate()
        }

    /** 오른쪽 아래 모드 배지를 그릴지 정합니다(날짜 모드에서는 라이브 워터마크와 겹치지 않게 숨깁니다). */
    var showBadge: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    /** 아래쪽 기준 눈금을 그릴지 정합니다. */
    var showRuler: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val inset = 18f * density
        val length = 24f * density

        // 아주 옅은 3분할 안내선
        for (i in 1..2) {
            val x = w * i / 3f
            val y = h * i / 3f
            canvas.drawLine(x, inset, x, h - inset, faintPaint)
            canvas.drawLine(inset, y, w - inset, y, faintPaint)
        }

        // 네 모서리 브래킷
        val left = inset
        val top = inset
        val right = w - inset
        val bottom = h - inset
        canvas.drawLine(left, top, left + length, top, linePaint)
        canvas.drawLine(left, top, left, top + length, linePaint)
        canvas.drawLine(right - length, top, right, top, linePaint)
        canvas.drawLine(right, top, right, top + length, linePaint)
        canvas.drawLine(left, bottom - length, left, bottom, linePaint)
        canvas.drawLine(left, bottom, left + length, bottom, linePaint)
        canvas.drawLine(right - length, bottom, right, bottom, linePaint)
        canvas.drawLine(right, bottom - length, right, bottom, linePaint)

        // 중앙 십자선
        val cx = w / 2f
        val cy = h / 2f
        val half = 7f * density
        canvas.drawLine(cx - half, cy, cx + half, cy, tickPaint)
        canvas.drawLine(cx, cy - half, cx, cy + half, tickPaint)

        // 아래쪽 기준 눈금
        if (showRuler) {
            val tickStart = 24f * density
            val tickY = h - 20f * density
            var i = 0
            var x = tickStart
            while (x < w * 0.55f) {
                val tickHeight = if (i % 4 == 0) 7f * density else 4f * density
                canvas.drawLine(x, tickY - tickHeight, x, tickY, tickPaint)
                x += 8f * density
                i++
            }
        }

        if (!showBadge) return

        // 오른쪽 아래 모드 표시
        val badgeText = "MODE ${modeLabel} · ${badgeSubtitle}"
        val textWidth = textPaint.measureText(badgeText)
        val fm = textPaint.fontMetrics
        val padH = 7f * density
        val padV = 4f * density
        val badge = RectF(
            w - inset - padH * 2f - textWidth,
            bottom - padV * 2f - (fm.descent - fm.ascent),
            w - inset,
            bottom
        )
        canvas.drawRoundRect(badge, 7f * density, 7f * density, badgePaint)
        canvas.drawText(badgeText, badge.left + padH, badge.top + padV - fm.ascent, textPaint)
    }
}
