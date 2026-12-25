package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.brinworks.logiscam.core.ArMeasure
import com.brinworks.logiscam.core.ArProjection
import com.brinworks.logiscam.core.ScreenPoint
import com.brinworks.logiscam.core.Vec3
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * AR 줄자 화면에 겹쳐 그리는 그림입니다.
 * 화면(ArMeasureView)과 측정 사진 스냅샷이 같은 그림 함수를 써서 선·라벨·점이 똑같이 찍히게 합니다.
 * 크기는 모두 캔버스 너비 / 360으로 맞춰 화면 폭이 달라도 비율이 같습니다.
 */
object ArOverlayPainter {

    private const val COLOR_ACCENT = 0xFF93B7E6.toInt()
    private const val COLOR_ACCENT_DEEP = 0xFF5B7FAE.toInt()
    private const val COLOR_NAVY = 0xCC162233.toInt()
    private const val COLOR_WHITE = 0xFFFFFFFF.toInt()
    private const val COLOR_DIM = 0x73FFFFFF

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        matrix: FloatArray,
        segments: List<Pair<Vec3, Vec3>>,
        pendingA: Vec3?,
        previewB: Vec3?,
        hitPoint: Vec3?,
        dots: List<Vec3>,
        showReticle: Boolean,
        footerLines: List<String> = emptyList(),
        previewLabel: String? = null
    ) {
        if (width <= 0f || height <= 0f || matrix.size != 16) return
        val unit = width / 360f
        val w = width.roundToInt()
        val h = height.roundToInt()

        val lineOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x990C1420.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 5.5f * unit
            strokeCap = Paint.Cap.ROUND
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ACCENT
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * unit
            strokeCap = Paint.Cap.ROUND
        }
        val liveLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * unit
            strokeCap = Paint.Cap.ROUND
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(7f * unit, 5f * unit), 0f)
        }
        val dotFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WHITE }
        val dotStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ACCENT_DEEP
            style = Paint.Style.STROKE
            strokeWidth = 2f * unit
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_DIM }

        // 바닥·벽에 잡힌 평면 점(옅게)
        for (dot in dots) {
            val p = ArProjection.project(matrix, dot, w, h) ?: continue
            if (!p.visible) continue
            canvas.drawCircle(p.x, p.y, 1.6f * unit, dotPaint)
        }

        // 고정된 구간들
        for ((a, b) in segments) {
            val pa = ArProjection.project(matrix, a, w, h) ?: continue
            val pb = ArProjection.project(matrix, b, w, h) ?: continue
            if (!pa.visible && !pb.visible) continue
            canvas.drawLine(pa.x, pa.y, pb.x, pb.y, lineOutline)
            canvas.drawLine(pa.x, pa.y, pb.x, pb.y, linePaint)
            drawEndpoint(canvas, pa, unit, dotFill, dotStroke)
            drawEndpoint(canvas, pb, unit, dotFill, dotStroke)
            val mid = ArProjection.project(matrix, ArMeasure.midpoint(a, b), w, h)
            if (mid != null && mid.visible) {
                drawPill(canvas, ArMeasure.formatLength(ArMeasure.distanceMm(a, b)), mid.x, mid.y, unit, COLOR_NAVY, COLOR_WHITE, bold = true)
            }
        }

        // A점을 찍고 B점을 옮기는 중: 실시간 미리보기 선
        if (pendingA != null) {
            val pa = ArProjection.project(matrix, pendingA, w, h)
            val pb = previewB?.let { ArProjection.project(matrix, it, w, h) }
            if (pa != null && pa.visible) {
                if (pb != null && pb.visible) {
                    canvas.drawLine(pa.x, pa.y, pb.x, pb.y, lineOutline)
                    canvas.drawLine(pa.x, pa.y, pb.x, pb.y, liveLinePaint)
                    drawEndpoint(canvas, pb, unit, dotFill, dotStroke)
                    val label = previewLabel ?: previewB?.let { ArMeasure.formatLength(ArMeasure.distanceMm(pendingA, it)) }
                    val midX = (pa.x + pb.x) / 2f
                    val midY = (pa.y + pb.y) / 2f
                    if (label != null) drawPill(canvas, label, midX, midY, unit, COLOR_ACCENT_DEEP, COLOR_WHITE, bold = true)
                }
                drawEndpoint(canvas, pa, unit, dotFill, dotStroke)
                drawTag(canvas, "A", pa.x, pa.y - 15f * unit, unit, COLOR_ACCENT_DEEP)
            }
        }

        // 화면 중앙 조준점
        if (showReticle) {
            val cx = width / 2f
            val cy = height / 2f
            val hasHit = hitPoint != null
            val reticle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (hasHit) COLOR_ACCENT else COLOR_DIM
                style = Paint.Style.STROKE
                strokeWidth = (if (hasHit) 2.4f else 1.5f) * unit
            }
            canvas.drawCircle(cx, cy, (if (hasHit) 15f else 13f) * unit, reticle)
            val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (hasHit) COLOR_WHITE else COLOR_DIM
                style = Paint.Style.STROKE
                strokeWidth = 1.6f * unit
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawLine(cx - 24f * unit, cy, cx - 8f * unit, cy, tick)
            canvas.drawLine(cx + 8f * unit, cy, cx + 24f * unit, cy, tick)
            canvas.drawLine(cx, cy - 24f * unit, cx, cy - 8f * unit, tick)
            canvas.drawLine(cx, cy + 8f * unit, cx, cy + 24f * unit, tick)
            if (hasHit) {
                canvas.drawCircle(cx, cy, 3.2f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ACCENT })
            }
        }

        // 스냅샷 아래 설명 줄
        if (footerLines.isNotEmpty()) {
            drawFooter(canvas, width, height, footerLines, unit)
        }
    }

    private fun drawEndpoint(canvas: Canvas, p: ScreenPoint, unit: Float, fill: Paint, stroke: Paint) {
        val r = 6.5f * unit
        canvas.drawCircle(p.x, p.y, r, fill)
        canvas.drawCircle(p.x, p.y, r, stroke)
    }

    private fun drawPill(
        canvas: Canvas,
        text: String,
        cx: Float,
        cy: Float,
        unit: Float,
        background: Int,
        foreground: Int,
        bold: Boolean
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = foreground
            textSize = 13f * unit
            typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val fm = paint.fontMetrics
        val textWidth = paint.measureText(text)
        val padX = 8f * unit
        val padY = 4f * unit
        val boxWidth = textWidth + padX * 2f
        val boxHeight = (fm.descent - fm.ascent) + padY * 2f
        val rect = RectF(cx - boxWidth / 2f, cy - boxHeight / 2f, cx + boxWidth / 2f, cy + boxHeight / 2f)
        canvas.drawRoundRect(rect, 7f * unit, 7f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background })
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, cx, baseline, paint)
    }

    private fun drawTag(canvas: Canvas, text: String, cx: Float, cy: Float, unit: Float, background: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            textSize = 10f * unit
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val fm = paint.fontMetrics
        val r = 9f * unit
        canvas.drawRoundRect(RectF(cx - r, cy - r, cx + r, cy + r), 5f * unit, 5f * unit,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = background })
        canvas.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2f, paint)
    }

    private fun drawFooter(canvas: Canvas, width: Float, height: Float, lines: List<String>, unit: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            textSize = 12f * unit
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val titlePaint = Paint(paint).apply {
            textSize = 14f * unit
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val fm = titlePaint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent) * 1.25f
        val margin = 14f * unit
        val pad = 12f * unit
        val widest = max(
            titlePaint.measureText(lines.firstOrNull().orEmpty()),
            lines.drop(1).maxOfOrNull { paint.measureText(it) } ?: 0f
        )
        val box = RectF(
            margin,
            height - margin - (lineHeight * lines.size + pad * 2f),
            margin + widest + pad * 2f,
            height - margin
        )
        canvas.drawRoundRect(box, 10f * unit, 10f * unit, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_NAVY })
        val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ACCENT_DEEP }
        val radius = 10f * unit
        canvas.drawRoundRect(RectF(box.left, box.top + radius, box.left + 4f * unit, box.bottom - radius),
            2f * unit, 2f * unit, bar)
        var baseline = box.top + pad - fm.ascent
        lines.forEachIndexed { index, line ->
            val p = if (index == 0) titlePaint else paint
            canvas.drawText(line, box.left + pad + 4f * unit, baseline, p)
            baseline += lineHeight
        }
    }
}

/** ARCore 프레임을 받아 조준점·평면 점·측정선을 화면에 그리는 오버레이 뷰입니다. */
class ArMeasureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var matrix = FloatArray(16)
    private var segments: List<Pair<Vec3, Vec3>> = emptyList()
    private var pendingA: Vec3? = null
    private var previewB: Vec3? = null
    private var hitPoint: Vec3? = null
    private var dots: List<Vec3> = emptyList()
    private var showReticle = true
    private var previewLabel: String? = null

    fun update(
        viewProjection: FloatArray,
        segments: List<Pair<Vec3, Vec3>>,
        pendingA: Vec3?,
        previewB: Vec3?,
        hitPoint: Vec3?,
        dots: List<Vec3>,
        showReticle: Boolean,
        previewLabel: String? = null
    ) {
        if (viewProjection.size == 16) viewProjection.copyInto(matrix)
        this.segments = segments
        this.pendingA = pendingA
        this.previewB = previewB
        this.hitPoint = hitPoint
        this.dots = dots
        this.showReticle = showReticle
        this.previewLabel = previewLabel
        invalidate()
    }

    fun clear() {
        segments = emptyList()
        pendingA = null
        previewB = null
        hitPoint = null
        dots = emptyList()
        previewLabel = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ArOverlayPainter.draw(
            canvas = canvas,
            width = width.toFloat(),
            height = height.toFloat(),
            matrix = matrix,
            segments = segments,
            pendingA = pendingA,
            previewB = previewB,
            hitPoint = hitPoint,
            dots = dots,
            showReticle = showReticle,
            previewLabel = previewLabel
        )
    }
}
