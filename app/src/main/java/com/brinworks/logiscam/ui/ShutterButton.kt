package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * 셔터 버튼 (ui_benchmark_v1.md §5.1): 72dp 원 — 바깥 링 3dp 흰색 + 안쪽 원 56dp 흰색.
 * - 누르면 안쪽 원이 48dp로 줄어듭니다.
 * - 처리 중([busy])이면 링을 대신해 #2F6FEB 270° 아크를 그립니다.
 * - 카메라 준비 전/권한 없음([isEnabled] = false)이면 40% 불투명으로 그립니다.
 */
class ShutterButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density

    private val ringStroke = 3f * density
    private val outerRadius = 36f * density - ringStroke / 2f
    private val innerRadiusNormal = 28f * density // 지름 56dp
    private val innerRadiusPressed = 24f * density // 지름 48dp

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringStroke
        color = 0xFFFFFFFF.toInt()
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringStroke
        color = 0x33FFFFFF
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = ringStroke
        strokeCap = Paint.Cap.ROUND
        color = 0xFF2F6FEB.toInt()
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
    }
    private val arcRect = RectF()

    /** 촬영 처리 중이면 링 대신 270° 아크를 그립니다. */
    var busy: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** 손가락으로 누르고 있는 동안 true (안쪽 원이 48dp로 줄어듭니다). */
    var holding: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> if (isEnabled) holding = true
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> holding = false
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val alpha = if (isEnabled) 255 else 102 // 비활성 40%

        if (busy) {
            trackPaint.alpha = alpha
            canvas.drawCircle(cx, cy, outerRadius, trackPaint)
            arcRect.set(cx - outerRadius, cy - outerRadius, cx + outerRadius, cy + outerRadius)
            canvas.drawArc(arcRect, -90f, 270f, false, arcPaint)
        } else {
            ringPaint.alpha = alpha
            canvas.drawCircle(cx, cy, outerRadius, ringPaint)
        }

        innerPaint.alpha = alpha
        val innerRadius = if (holding && isEnabled) innerRadiusPressed else innerRadiusNormal
        canvas.drawCircle(cx, cy, innerRadius, innerPaint)
    }
}
