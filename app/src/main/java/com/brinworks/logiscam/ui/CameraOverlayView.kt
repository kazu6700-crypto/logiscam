package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.brinworks.logiscam.core.PhotoFrame
import kotlin.math.min

/**
 * 뷰파인더 오버레이 (ui_benchmark_v1.md §5.1·§5.2).
 *
 * - 날짜 모드: 3×3 격자(옵션, 기본 꺼짐, 1dp #26FFFFFF)와 수평계 선(기울기 > 2°일 때만, 2dp·폭 96dp,
 *   허용 범위 안이면 accent, 밖이면 warn)만 그립니다. 십자선·모서리 브래킷·눈금·모드 배지는 없앴습니다.
 * - 사진 측정 모드: 네 모서리 L 브래킷 4개(여백 12%, 선 2dp #E6FFFFFF, 길이 28dp).
 */
class CameraOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x26FFFFFF
        strokeWidth = 1f * density
    }
    private val levelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xE6FFFFFF.toInt()
    }

    /** 3×3 격자 (더보기 시트에서 켜고 끔). */
    var showGrid: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** 사진 측정 모드면 네 모서리 브래킷을 그립니다. */
    var photoMode: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** 수평계 선을 그릴지(기울기 > 2°일 때만 true). */
    var levelVisible: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /** 수평계 선 색: ±1° 안이면 accent(#2F6FEB), 그 밖은 warn(#FFB547). */
    var levelAccent: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    /**
     * v0.5.3: 격자·수평계·모서리 브래킷을 그릴 사진 프레임 영역(화면 좌표)입니다.
     * null이면 이 뷰 전체(동영상 모드의 전체 화면 등)를 씁니다.
     */
    var frameRect: PhotoFrame.Rect? = null
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val frame = frameRect
        val originX = frame?.left?.toFloat() ?: 0f
        val originY = frame?.top?.toFloat() ?: 0f
        val w = if (frame != null) frame.width.toFloat() else width.toFloat()
        val h = if (frame != null) frame.height.toFloat() else height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (photoMode) {
            drawPhotoCorners(canvas, originX, originY, w, h)
            return
        }

        if (showGrid) {
            for (i in 1..2) {
                val x = originX + w * i / 3f
                val y = originY + h * i / 3f
                canvas.drawLine(x, originY, x, originY + h, gridPaint)
                canvas.drawLine(originX, y, originX + w, y, gridPaint)
            }
        }

        if (levelVisible) {
            levelPaint.color = if (levelAccent) 0xFF2F6FEB.toInt() else 0xFFFFB547.toInt()
            val half = 48f * density // 폭 96dp
            val cy = originY + h / 2f
            val cx = originX + w / 2f
            canvas.drawLine(cx - half, cy, cx + half, cy, levelPaint)
        }
    }

    private fun drawPhotoCorners(canvas: Canvas, originX: Float, originY: Float, w: Float, h: Float) {
        val inset = min(w, h) * 0.12f
        val length = 28f * density
        val left = originX + inset
        val top = originY + inset
        val right = originX + w - inset
        val bottom = originY + h - inset

        canvas.drawLine(left, top, left + length, top, cornerPaint)
        canvas.drawLine(left, top, left, top + length, cornerPaint)
        canvas.drawLine(right - length, top, right, top, cornerPaint)
        canvas.drawLine(right, top, right, top + length, cornerPaint)
        canvas.drawLine(left, bottom - length, left, bottom, cornerPaint)
        canvas.drawLine(left, bottom, left + length, bottom, cornerPaint)
        canvas.drawLine(right - length, bottom, right, bottom, cornerPaint)
        canvas.drawLine(right, bottom, right, bottom - length, cornerPaint)
    }
}
