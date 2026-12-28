package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.R

/**
 * 동영상 녹화 버튼입니다. (v0.5.0)
 *
 * - 크기는 사진 셔터와 같은 72dp 원입니다.
 * - **대기**: 흰 링(3dp) + 빨간 원(지름 56dp) = 녹화 시작
 * - **녹화 중·일시정지**: 흰 링 + 빨간 둥근 사각형(44dp, 모서리 8dp) = 정지
 * - **[busy]** (시작/마무리 처리 중): 링 대신 `#2F6FEB` 270° 아크
 * - 비활성([isEnabled] = false): 40% 불투명
 */
class VideoShutterButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val ringStroke = 3f * density
    private val outerRadius = 36f * density - ringStroke / 2f
    private val idleRadius = 28f * density
    private val stopHalf = 22f * density
    private val stopCorner = 8f * density

    private val recordColor = ContextCompat.getColor(context, R.color.record_red)
    private val accentColor = ContextCompat.getColor(context, R.color.accent)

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
        color = accentColor
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = recordColor
    }
    private val arcRect = RectF()
    private val stopRect = RectF()

    /** 녹화 중(정지 버튼)이면 true. */
    var recording: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** 일시정지 상태는 녹화 중과 같은 정지 사각형을 그립니다(일시정지/재개는 별도 버튼). */
    var paused: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** 시작·마무리 처리 중이면 링 대신 270° 아크를 그립니다. */
    var busy: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** 손가락으로 누르고 있는 동안 true (안쪽 도형이 살짝 줄어듭니다). */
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
        val alpha = if (isEnabled) 255 else 102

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
        if (recording) {
            val half = if (holding && isEnabled) stopHalf - 2f * density else stopHalf
            stopRect.set(cx - half, cy - half, cx + half, cy + half)
            canvas.drawRoundRect(stopRect, stopCorner, stopCorner, innerPaint)
        } else {
            val radius = if (holding && isEnabled) idleRadius - 2f * density else idleRadius
            canvas.drawCircle(cx, cy, radius, innerPaint)
        }
    }
}
