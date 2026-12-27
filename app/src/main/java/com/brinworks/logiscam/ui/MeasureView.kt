package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.brinworks.logiscam.core.LabelLayout
import com.brinworks.logiscam.core.LabelPlacement
import com.brinworks.logiscam.core.LabelRequest
import com.brinworks.logiscam.core.Vec2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 촬영한 사진 위에 기준물 네 모서리와 측정 점·선·값을 그립니다.
 * 터치 좌표는 사진 원본 픽셀 좌표로 변환해 보관하므로 화면 크기가 바뀌어도 값이 유지됩니다.
 */
class MeasureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private var photo: Bitmap? = null
    private val imageToView = Matrix()
    private val viewToImage = Matrix()
    private val drawRect = RectF()

    private val refPoints = ArrayList<Vec2>()
    private val measurePoints = ArrayList<Vec2>()
    private var measureLabels: List<String?> = emptyList()

    private var dragHandle: Handle? = null
    private var tapDownPoint: Vec2? = null
    private var tapDownX = 0f
    private var tapDownY = 0f

    /** 화면 캡처가 아니라 저장용 사진을 그리는 중이면 둥근 모서리·눈금 장식을 생략합니다. */
    private var exportRendering = false

    /** v0.4.2: 손가락으로 점을 찍는 동안 손가락 위에 돋보기(확대경)를 그립니다. */
    var magnifierEnabled: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                if (!value) touchActive = false
                invalidate()
            }
        }

    private var touchActive = false
    private var touchX = 0f
    private var touchY = 0f

    private val loupeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = ACCENT
    }
    private val loupeCrossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = Color.WHITE
    }
    private val loupeDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val loupeDotRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    var onTap: ((Vec2) -> Unit)? = null
    var onGeometryChanged: (() -> Unit)? = null

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    // v0.4.0 토큰(§4.1·§5.5): accent #2F6FEB · 선 2dp · 코너점 28dp(채움 18%) · 라벨 칩 #CC0B1220
    private val ACCENT = 0xFF2F6FEB.toInt()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 0, 0, 0)
        style = Paint.Style.STROKE
        strokeWidth = 4.2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val refLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val refFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(46, 47, 111, 235) // accent 18% 채움
        style = Paint.Style.FILL
    }
    private val measureLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val pointFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val pointRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val activePointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.FILL
    }
    private val refIndexPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * scaledDensity
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val labelTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 12f * scaledDensity
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC0B1220.toInt()
        style = Paint.Style.FILL
    }
    private val labelStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val clipPath = Path()
    private val roundRect = RectF()

    init {
        isClickable = true
        isFocusable = true
        setBackgroundColor(Color.TRANSPARENT)
    }

    fun setPhoto(bitmap: Bitmap) {
        photo = bitmap
        updateMatrices()
        invalidate()
    }

    fun setReferencePoints(points: List<Vec2>) {
        refPoints.clear()
        refPoints.addAll(points)
        invalidate()
    }

    fun referencePoints(): List<Vec2> = refPoints.toList()

    fun setMeasurePoints(points: List<Vec2>) {
        measurePoints.clear()
        measurePoints.addAll(points.take(6))
        invalidate()
    }

    fun addMeasurePoint(point: Vec2) {
        if (measurePoints.size < 6) {
            measurePoints.add(point)
            invalidate()
        }
    }

    fun removeLastMeasurePoint() {
        if (measurePoints.isNotEmpty()) {
            measurePoints.removeAt(measurePoints.lastIndex)
            invalidate()
        }
    }

    fun clearMeasurePoints() {
        measurePoints.clear()
        measureLabels = emptyList()
        invalidate()
    }

    fun measurementPoints(): List<Vec2> = measurePoints.toList()

    fun setMeasureLabels(labels: List<String?>) {
        measureLabels = labels
        invalidate()
    }

    /**
     * 지금 화면에 보이는 사진과 기준물 사각형·측정선·치수 칩을 그대로 담은 저장용 비트맵을 만듭니다.
     * 화면 크기 그대로 만들고, UI 스레드에서 호출합니다.
     */
    fun renderResultBitmap(): Bitmap? {
        if (photo == null || width <= 0 || height <= 0) return null
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        exportRendering = true
        try {
            draw(canvas)
        } catch (_: Throwable) {
            output.recycle()
            return null
        } finally {
            exportRendering = false
        }
        return output
    }

    private fun updateMatrices() {
        val bmp = photo ?: return
        if (width == 0 || height == 0) return
        val scale = min(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val left = (width - dw) / 2f
        val top = (height - dh) / 2f
        drawRect.set(left, top, left + dw, top + dh)
        val src = RectF(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
        imageToView.setRectToRect(src, drawRect, Matrix.ScaleToFit.CENTER)
        imageToView.invert(viewToImage)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateMatrices()
    }

    private fun imageToViewPoint(p: Vec2): Vec2 {
        val values = floatArrayOf(p.x.toFloat(), p.y.toFloat())
        imageToView.mapPoints(values)
        return Vec2(values[0].toDouble(), values[1].toDouble())
    }

    private fun viewToImageClamped(x: Float, y: Float): Vec2? {
        val bmp = photo ?: return null
        val values = floatArrayOf(x, y)
        viewToImage.mapPoints(values)
        val px = values[0].coerceIn(0f, (bmp.width - 1).toFloat())
        val py = values[1].coerceIn(0f, (bmp.height - 1).toFloat())
        return Vec2(px.toDouble(), py.toDouble())
    }

    private fun isInsidePhoto(x: Float, y: Float): Boolean {
        return x >= drawRect.left && x <= drawRect.right && y >= drawRect.top && y <= drawRect.bottom
    }

    private data class Handle(val isReference: Boolean, val index: Int)

    private fun findNearestHandle(x: Float, y: Float): Handle? {
        val threshold = 28f * density
        var best: Handle? = null
        var bestDistance = threshold
        for (i in measurePoints.indices) {
            val v = imageToViewPoint(measurePoints[i])
            val d = hypot((v.x - x).toFloat(), (v.y - y).toFloat())
            if (d <= bestDistance) {
                bestDistance = d
                best = Handle(false, i)
            }
        }
        for (i in refPoints.indices) {
            val v = imageToViewPoint(refPoints[i])
            val d = hypot((v.x - x).toFloat(), (v.y - y).toFloat())
            if (d <= bestDistance) {
                bestDistance = d
                best = Handle(true, i)
            }
        }
        return best
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (photo == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchActive = true
                touchX = event.x
                touchY = event.y
                if (magnifierEnabled) invalidate()
                val handle = findNearestHandle(event.x, event.y)
                if (handle != null) {
                    dragHandle = handle
                    parent?.requestDisallowInterceptTouchEvent(true)
                } else if (isInsidePhoto(event.x, event.y)) {
                    tapDownPoint = viewToImageClamped(event.x, event.y)
                    tapDownX = event.x
                    tapDownY = event.y
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                touchX = event.x
                touchY = event.y
                if (magnifierEnabled) invalidate()
                val handle = dragHandle
                if (handle != null) {
                    val point = viewToImageClamped(event.x, event.y) ?: return true
                    if (handle.isReference) {
                        if (handle.index in refPoints.indices) refPoints[handle.index] = point
                    } else {
                        if (handle.index in measurePoints.indices) measurePoints[handle.index] = point
                    }
                    invalidate()
                    onGeometryChanged?.invoke()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                touchActive = false
                if (magnifierEnabled) invalidate()
                val handle = dragHandle
                dragHandle = null
                if (handle != null) {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    onGeometryChanged?.invoke()
                    return true
                }
                val down = tapDownPoint
                tapDownPoint = null
                if (down != null && hypot(event.x - tapDownX, event.y - tapDownY) <= 16f * density) {
                    val p = viewToImageClamped(event.x, event.y)
                    if (p != null) onTap?.invoke(p)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                touchActive = false
                if (magnifierEnabled) invalidate()
                dragHandle = null
                tapDownPoint = null
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val save = canvas.save()
        if (!exportRendering) {
            val radius = 16f * density // 사진 캔버스 라운드 16dp
            roundRect.set(0f, 0f, w, h)
            clipPath.reset()
            clipPath.addRoundRect(roundRect, radius, radius, Path.Direction.CW)
            canvas.clipPath(clipPath)
        }

        canvas.drawColor(Color.BLACK) // 다크 통일: 캔버스 바탕 #000
        val bmp = photo
        if (bmp != null) {
            canvas.drawBitmap(bmp, imageToView, bitmapPaint)
        }

        drawReference(canvas)
        drawMeasurements(canvas)
        if (magnifierEnabled && touchActive && !exportRendering) {
            drawMagnifier(canvas, w, h)
        }

        canvas.restoreToCount(save)
    }

    /**
     * v0.4.2 손가락 확대경(돋보기): 지금 누른 자리 주변을 2.6배로 키워 손가락 위에 보여 줍니다.
     * 십자선 가운데가 실제로 찍히는 점이고, 이미 찍은 점도 함께 확대해 보여 줍니다.
     */
    private fun drawMagnifier(canvas: Canvas, w: Float, h: Float) {
        val bmp = photo ?: return
        val radius = 46f * density
        val zoom = 2.6f
        val cx = touchX.coerceIn(radius, (w - radius).coerceAtLeast(radius))
        var cy = touchY - 92f * density
        if (cy - radius < 0f) cy = touchY + 92f * density
        cy = cy.coerceIn(radius, (h - radius).coerceAtLeast(radius))

        val zoomMatrix = Matrix()
        zoomMatrix.setTranslate(-touchX, -touchY)
        zoomMatrix.postScale(zoom, zoom)
        zoomMatrix.postTranslate(cx, cy)
        zoomMatrix.postConcat(imageToView)

        val save = canvas.save()
        val clip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawColor(Color.BLACK)
        canvas.drawBitmap(bmp, zoomMatrix, bitmapPaint)
        // 확대된 화면 안의 이미 찍은 점들
        val dotRadius = 4f * density
        for (p in refPoints + measurePoints) {
            val v = imageToViewPoint(p)
            val lx = cx + (v.x.toFloat() - touchX) * zoom
            val ly = cy + (v.y.toFloat() - touchY) * zoom
            if (hypot((lx - cx).toDouble(), (ly - cy).toDouble()) <= radius - dotRadius) {
                canvas.drawCircle(lx, ly, dotRadius, loupeDotPaint)
                canvas.drawCircle(lx, ly, dotRadius, loupeDotRingPaint)
            }
        }
        canvas.restoreToCount(save)

        canvas.drawCircle(cx, cy, radius, loupeBorderPaint)
        val half = 12f * density
        canvas.drawLine(cx - half, cy, cx + half, cy, loupeCrossPaint)
        canvas.drawLine(cx, cy - half, cx, cy + half, loupeCrossPaint)
    }

    private fun drawReference(canvas: Canvas) {
        if (refPoints.isEmpty()) return
        val viewPoints = refPoints.map { imageToViewPoint(it) }
        if (viewPoints.size == 4) {
            val path = Path().apply {
                moveTo(viewPoints[0].x.toFloat(), viewPoints[0].y.toFloat())
                for (k in 1 until 4) lineTo(viewPoints[k].x.toFloat(), viewPoints[k].y.toFloat())
                close()
            }
            canvas.drawPath(path, refFillPaint)
            canvas.drawPath(path, shadowPaint)
            canvas.drawPath(path, refLinePaint)
        } else if (viewPoints.size >= 2) {
            val path = Path().apply {
                moveTo(viewPoints[0].x.toFloat(), viewPoints[0].y.toFloat())
                for (k in 1 until viewPoints.size) lineTo(viewPoints[k].x.toFloat(), viewPoints[k].y.toFloat())
            }
            canvas.drawPath(path, shadowPaint)
            canvas.drawPath(path, refLinePaint)
        }

        // 기준물 코너점: 지름 28dp 원, accent 18% 채움 + 2dp accent 테두리 + 흰 숫자 12sp Bold
        val cornerRadius = 14f * density
        for (index in viewPoints.indices) {
            val p = viewPoints[index]
            val px = p.x.toFloat()
            val py = p.y.toFloat()
            canvas.drawCircle(px, py, cornerRadius, refFillPaint)
            canvas.drawCircle(px, py, cornerRadius, refLinePaint)
            val fm = refIndexPaint.fontMetrics
            val baseline = py - (fm.ascent + fm.descent) / 2f
            canvas.drawText((index + 1).toString(), px, baseline, refIndexPaint)
        }
    }

    private fun drawMeasurements(canvas: Canvas) {
        val pendingLabels = ArrayList<Triple<String, Float, Float>>(3)
        for (i in measurePoints.indices step 2) {
            val a = imageToViewPoint(measurePoints[i])
            if (i + 1 >= measurePoints.size) {
                // 두 번째 점을 기다리는 점
                val px = a.x.toFloat()
                val py = a.y.toFloat()
                canvas.drawCircle(px, py, 7.5f * density, activePointPaint)
                canvas.drawCircle(px, py, 7.5f * density, pointFillPaint)
                canvas.drawCircle(px, py, 3.5f * density, activePointPaint)
                continue
            }
            val b = imageToViewPoint(measurePoints[i + 1])
            val ax = a.x.toFloat()
            val ay = a.y.toFloat()
            val bx = b.x.toFloat()
            val by = b.y.toFloat()
            canvas.drawLine(ax, ay, bx, by, shadowPaint)
            canvas.drawLine(ax, ay, bx, by, measureLinePaint)
            canvas.drawCircle(ax, ay, 5.5f * density, pointFillPaint)
            canvas.drawCircle(ax, ay, 5.5f * density, pointRingPaint)
            canvas.drawCircle(bx, by, 5.5f * density, pointFillPaint)
            canvas.drawCircle(bx, by, 5.5f * density, pointRingPaint)
            val pairIndex = i / 2
            val label = measureLabels.getOrNull(pairIndex)
            if (!label.isNullOrBlank()) {
                pendingLabels += Triple(label, (ax + bx) / 2f, (ay + by) / 2f)
            }
        }
        drawLabels(canvas, pendingLabels)
    }

    /** 치수 칩이 서로 겹치지 않도록 [LabelLayout]으로 자리를 잡은 뒤 그립니다. */
    private fun drawLabels(canvas: Canvas, labels: List<Triple<String, Float, Float>>) {
        if (labels.isEmpty()) return
        val fm = labelTextPaint.fontMetrics
        val padH = 8f * density
        val padV = 5f * density
        val boxH = (fm.descent - fm.ascent) + padV * 2f
        val requests = labels.map { (text, midX, midY) ->
            LabelRequest(text, midX, midY, labelTextPaint.measureText(text) + padH * 2f, boxH)
        }
        val placements = LabelLayout.place(
            requests = requests,
            boundsWidth = width.toFloat(),
            boundsHeight = height.toFloat(),
            margin = 8f * density,
            gap = 6f * density
        )
        labels.forEachIndexed { index, (text, _, _) ->
            val placement = placements.getOrNull(index) ?: return@forEachIndexed
            drawLabelBox(canvas, text, placement, padH, padV, fm)
        }
    }

    private fun drawLabelBox(
        canvas: Canvas,
        text: String,
        placement: LabelPlacement,
        padH: Float,
        padV: Float,
        fm: Paint.FontMetrics
    ) {
        val box = RectF(placement.left, placement.top, placement.right, placement.bottom)
        canvas.drawRoundRect(box, 8f * density, 8f * density, labelBgPaint)
        canvas.drawRoundRect(box, 8f * density, 8f * density, labelStrokePaint)
        val baseline = box.top + padV - fm.ascent
        canvas.drawText(text, box.left + padH, baseline, labelTextPaint)
    }
}
