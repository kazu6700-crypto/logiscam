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
import com.brinworks.logiscam.core.AiBox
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
 *
 * v0.5.1 개편:
 * - 핀치 줌(1×~6×)과 두 손가락 패닝(확대 상태에서는 한 손가락 패닝도)을 지원합니다.
 * - 3단계(물체 재기)에서는 [activeSideIndex] 한 변만 또렷하게(굵은 선·큰 핸들·제자리 라벨),
 *   나머지 변과 기준점([faintReferencePoints])은 옅고 작게 그립니다.
 * - 핸들 터치 영역을 넓게(지름 약 44dp) 잡고, 누르는 동안 손가락 위에 확대 돋보기(루페)를 띄웁니다.
 */
class MeasureView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private var photo: Bitmap? = null
    private val imageToView = Matrix()       // 사진 → 화면 맞춤(기본 배율)
    private val viewTransform = Matrix()     // 화면 맞춤 좌표 → 확대·이동된 화면 좌표
    private val displayMatrix = Matrix()     // 사진 → 지금 보이는 화면 좌표 (viewTransform ∘ imageToView)
    private val viewToImage = Matrix()       // 지금 보이는 화면 좌표 → 사진 픽셀
    private val drawRect = RectF()           // 확대 전 사진이 놓인 화면 사각형
    private val displayRect = RectF()        // 확대·이동 후 사진이 놓인 화면 사각형

    private val refPoints = ArrayList<Vec2>()
    private val measurePoints = ArrayList<Vec2>()
    private var measureLabels: List<String?> = emptyList()

    /**
     * v0.10.0: AI 자동 분석이 찾은 사물 박스(사진 원본 픽셀 좌표)입니다.
     * 파란 기준선과 구분되는 포인트색(초록 `ok #3DDC97`) 사각형으로 그립니다. null 이면 그리지 않습니다.
     */
    var aiObjectBox: AiBox? = null
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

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

    /** v0.5.1: 3단계에서 또렷하게 보여 줄 변(pairIndex 0=가로, 1=세로, 2=높이). -1 이면 강조 없음. */
    var activeSideIndex: Int = -1
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** v0.5.1: 3단계에서 나머지 변(비활성)을 옅고 작게 그릴지입니다. */
    var dimInactiveSides: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** v0.5.1: 3단계에서는 기준점(기준물 모서리·손가락 점)을 작고 옅게 그립니다. */
    var faintReferencePoints: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** v0.5.1: 핀치 줌·패닝을 켤지입니다. */
    var zoomEnabled: Boolean = true

    /** 배율이 바뀌면 알립니다(1× 리셋 버튼 표시용). */
    var onZoomChanged: ((Float) -> Unit)? = null

    /** 3단계에서 다른 변의 핸들을 잡으면 알립니다(그 변을 활성으로 전환). */
    var onActivateSide: ((Int) -> Unit)? = null

    private var touchActive = false
    private var touchX = 0f
    private var touchY = 0f

    // ---------------------------------------------------------------- 줌·패닝 상태
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var pinching = false
    private var pinchUsed = false
    private var lastPinchDistance = 0f
    private var lastPinchMidX = 0f
    private var lastPinchMidY = 0f
    private var panning = false
    private var lastPanX = 0f
    private var lastPanY = 0f
    private var multiTouchConsumed = false

    private val loupeBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = ACCENT
    }
    private val loupeShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f * density
        color = Color.argb(120, 0, 0, 0)
    }
    private val loupeCrossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.WHITE
        setShadowLayer(2f * density, 0f, 0f, Color.argb(160, 0, 0, 0))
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
    private val loupeCenterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = ACCENT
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
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(52, 47, 111, 235) // accent 20% — 활성 핸들 터치 영역 힌트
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
    private val labelTextPaintDim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 245, 248, 252)
        textSize = 10f * scaledDensity
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val labelBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCC0B1220.toInt()
        style = Paint.Style.FILL
    }
    private val labelBgPaintDim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x8C0B1220.toInt()
        style = Paint.Style.FILL
    }
    private val labelStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ACCENT
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val labelStrokePaintDim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(90, 140, 184, 255)
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val clipPath = Path()
    private val roundRect = RectF()

    // v0.10.0: AI 사물 박스 — 포인트색(ok #3DDC97) 테두리 + 옅은 채움 + 모서리 점
    private val pointGreen = 0xFF3DDC97.toInt()
    private val aiBoxFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(36, 61, 220, 151)
        style = Paint.Style.FILL
    }
    private val aiBoxShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 0, 0, 0)
        style = Paint.Style.STROKE
        strokeWidth = 4.5f * density
        strokeJoin = Paint.Join.ROUND
    }
    private val aiBoxStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = pointGreen
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        strokeJoin = Paint.Join.ROUND
    }
    private val aiBoxCornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = pointGreen
        style = Paint.Style.FILL
    }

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

    // ---------------------------------------------------------------- 줌·패닝 API (v0.5.1)

    /** 지금 배율입니다(1.0 = 사진 전체가 보이는 기본 크기). */
    fun zoomLevel(): Float = zoom

    /** 확대 상태인지입니다(1× 리셋 버튼 노출 기준). */
    fun isZoomed(): Boolean = zoom > 1.01f

    /** 화면의 [focusX], [focusY] 지점을 중심으로 [target] 배율로 맞춥니다(1~6배로 제한). */
    fun setZoom(target: Float, focusX: Float = width / 2f, focusY: Float = height / 2f) {
        if (!zoomEnabled) return
        val next = target.coerceIn(1f, MAX_ZOOM)
        if (next <= 1.001f) {
            zoom = 1f
            panX = 0f
            panY = 0f
        } else {
            val cx = width / 2f
            val cy = height / 2f
            val k = next / zoom
            panX = focusX - cx - (focusX - cx - panX) * k
            panY = focusY - cy - (focusY - cy - panY) * k
            zoom = next
            clampPan()
        }
        rebuildTransform()
        invalidate()
        onZoomChanged?.invoke(zoom)
    }

    /** 화면 기준으로 [dx], [dy] 만큼 사진을 옮깁니다(확대 상태에서만). */
    fun panBy(dx: Float, dy: Float) {
        if (!zoomEnabled || zoom <= 1.001f) return
        panX += dx
        panY += dy
        clampPan()
        rebuildTransform()
        invalidate()
    }

    /** 배율·이동을 기본(1×, 가운데)으로 되돌립니다. */
    fun resetZoom() {
        zoom = 1f
        panX = 0f
        panY = 0f
        rebuildTransform()
        invalidate()
        onZoomChanged?.invoke(zoom)
    }

    private fun clampPan() {
        val cx = width / 2f
        val cy = height / 2f
        // 확대된 사진이 화면 가운데를 항상 덮도록 이동 범위를 제한합니다(사진이 화면 밖으로 달아나지 않음).
        val halfW = drawRect.width() * zoom / 2f
        val halfH = drawRect.height() * zoom / 2f
        if (halfW > 0f) {
            panX = panX.coerceIn(cx - halfW - drawRect.centerX(), cx + halfW - drawRect.centerX())
        }
        if (halfH > 0f) {
            panY = panY.coerceIn(cy - halfH - drawRect.centerY(), cy + halfH - drawRect.centerY())
        }
    }

    /**
     * 지금 화면에 보이는 사진과 기준물 사각형·측정선·치수 칩을 그대로 담은 저장용 비트맵을 만듭니다.
     * 화면 크기 그대로 만들고, 확대·이동과 돋보기는 빼고 사진 전체가 보이게 그립니다.
     */
    fun renderResultBitmap(): Bitmap? {
        if (photo == null || width <= 0 || height <= 0) return null
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        exportRendering = true
        val savedZoom = zoom
        val savedPanX = panX
        val savedPanY = panY
        val savedTouch = touchActive
        zoom = 1f
        panX = 0f
        panY = 0f
        touchActive = false
        rebuildTransform()
        try {
            draw(canvas)
        } catch (_: Throwable) {
            output.recycle()
            return null
        } finally {
            exportRendering = false
            zoom = savedZoom
            panX = savedPanX
            panY = savedPanY
            touchActive = savedTouch
            rebuildTransform()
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
        rebuildTransform()
    }

    /** viewTransform(확대·이동)을 다시 계산하고 displayMatrix·역행렬을 갱신합니다. */
    private fun rebuildTransform() {
        val cx = width / 2f
        val cy = height / 2f
        viewTransform.setScale(zoom, zoom, cx, cy)
        viewTransform.postTranslate(panX, panY)
        displayMatrix.set(imageToView)
        displayMatrix.postConcat(viewTransform)
        if (!displayMatrix.invert(viewToImage)) viewToImage.reset()
        displayMatrix.mapRect(displayRect, drawRect)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateMatrices()
    }

    /** 사진 원본 픽셀 좌표 [point]가 지금 화면(확대·이동 포함)에서 놓인 위치입니다. 테스트·검증용으로도 씁니다. */
    fun imageToScreen(point: Vec2): Vec2 = imageToViewPoint(point)

    private fun imageToViewPoint(p: Vec2): Vec2 {
        val values = floatArrayOf(p.x.toFloat(), p.y.toFloat())
        displayMatrix.mapPoints(values)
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

    private fun isInsidePhoto(x: Float, y: Float): Boolean = displayRect.contains(x, y)

    private data class Handle(val isReference: Boolean, val index: Int)

    /** 3단계에서 이 측정 점이 지금 활성(또렷한) 변에 속하는지입니다. */
    private fun isActiveMeasurePoint(index: Int): Boolean =
        activeSideIndex >= 0 && index / 2 == activeSideIndex

    /**
     * 손가락 아래(또는 가까이)에 있는 핸들을 찾습니다. 터치 영역은 지름 약 44dp로 넓게 잡고,
     * 3단계에서는 활성 변의 핸들을 우선하고 기준점은 뒤로 미룹니다.
     */
    private fun findNearestHandle(x: Float, y: Float): Handle? {
        val hitRadius = 22f * density
        val activeBonus = 5f * density
        val refPenalty = if (faintReferencePoints) 10f * density else 0f
        var best: Handle? = null
        var bestDistance = Float.MAX_VALUE
        for (i in measurePoints.indices) {
            val v = imageToViewPoint(measurePoints[i])
            val d = hypot((v.x - x).toFloat(), (v.y - y).toFloat())
            val score = d - if (isActiveMeasurePoint(i)) activeBonus else 0f
            if (score <= hitRadius && score < bestDistance) {
                bestDistance = score
                best = Handle(false, i)
            }
        }
        for (i in refPoints.indices) {
            val v = imageToViewPoint(refPoints[i])
            val d = hypot((v.x - x).toFloat(), (v.y - y).toFloat()) + refPenalty
            if (d <= hitRadius && d < bestDistance) {
                bestDistance = d
                best = Handle(true, i)
            }
        }
        return best
    }

    private fun beginPinch(event: MotionEvent) {
        if (event.pointerCount < 2) return
        val d = hypot(
            (event.getX(0) - event.getX(1)).toDouble(),
            (event.getY(0) - event.getY(1)).toDouble()
        ).toFloat()
        if (d <= 1f) return
        pinching = true
        pinchUsed = true
        lastPinchDistance = d
        lastPinchMidX = (event.getX(0) + event.getX(1)) / 2f
        lastPinchMidY = (event.getY(0) + event.getY(1)) / 2f
        // 두 손가락으로 만지면 점 찍기·핸들 드래그는 취소합니다.
        dragHandle = null
        tapDownPoint = null
        panning = false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (photo == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchActive = true
                touchX = event.x
                touchY = event.y
                pinching = false
                pinchUsed = false
                multiTouchConsumed = false
                panning = false
                if (magnifierEnabled) invalidate()
                val handle = findNearestHandle(event.x, event.y)
                if (handle != null) {
                    dragHandle = handle
                    if (!handle.isReference && activeSideIndex >= 0) {
                        // 다른 변의 핸들을 잡았으면 그 변을 활성으로 바꿔 달라고 알립니다.
                        if (handle.index / 2 != activeSideIndex) onActivateSide?.invoke(handle.index / 2)
                    }
                    parent?.requestDisallowInterceptTouchEvent(true)
                } else if (zoom > 1.001f && zoomEnabled && isInsidePhoto(event.x, event.y)) {
                    // 확대 상태: 빈 곳을 끌면 사진을 옮깁니다(짧게 누르면 그대로 점 찍기).
                    panning = true
                    lastPanX = event.x
                    lastPanY = event.y
                    tapDownPoint = viewToImageClamped(event.x, event.y)
                    tapDownX = event.x
                    tapDownY = event.y
                    parent?.requestDisallowInterceptTouchEvent(true)
                } else if (isInsidePhoto(event.x, event.y)) {
                    tapDownPoint = viewToImageClamped(event.x, event.y)
                    tapDownX = event.x
                    tapDownY = event.y
                }
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (zoomEnabled) beginPinch(event)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                touchX = event.x
                touchY = event.y
                if (pinching && event.pointerCount >= 2 && zoomEnabled) {
                    val d = hypot(
                        (event.getX(0) - event.getX(1)).toDouble(),
                        (event.getY(0) - event.getY(1)).toDouble()
                    ).toFloat()
                    val midX = (event.getX(0) + event.getX(1)) / 2f
                    val midY = (event.getY(0) + event.getY(1)) / 2f
                    panX += midX - lastPinchMidX
                    panY += midY - lastPinchMidY
                    if (d > 1f && lastPinchDistance > 1f) {
                        val target = (zoom * (d / lastPinchDistance)).coerceIn(1f, MAX_ZOOM)
                        val cx = width / 2f
                        val cy = height / 2f
                        val k = target / zoom
                        if (target > 1.001f) {
                            panX = midX - cx - (midX - cx - panX) * k
                            panY = midY - cy - (midY - cy - panY) * k
                            zoom = target
                        } else {
                            zoom = 1f
                            panX = 0f
                            panY = 0f
                        }
                        clampPan()
                        rebuildTransform()
                        onZoomChanged?.invoke(zoom)
                    }
                    lastPinchDistance = d
                    lastPinchMidX = midX
                    lastPinchMidY = midY
                    if (magnifierEnabled) touchActive = false
                    invalidate()
                    return true
                }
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
                    return true
                }
                if (panning && zoom > 1.001f) {
                    panX += event.x - lastPanX
                    panY += event.y - lastPanY
                    lastPanX = event.x
                    lastPanY = event.y
                    clampPan()
                    rebuildTransform()
                    invalidate()
                    return true
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (pinching) {
                    // 두 손가락 중 하나가 떨어지면 남은 손가락 하나로 이어서 팬만 합니다.
                    pinching = false
                    multiTouchConsumed = true
                    dragHandle = null
                    tapDownPoint = null
                    panning = false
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
                val wasPanning = panning
                panning = false
                parent?.requestDisallowInterceptTouchEvent(false)
                val down = tapDownPoint
                tapDownPoint = null
                if (pinchUsed || multiTouchConsumed) return true
                val slop = (if (wasPanning) TAP_SLOP_DP else 16f) * density
                if (down != null && hypot(event.x - tapDownX, event.y - tapDownY) <= slop) {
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
                pinching = false
                panning = false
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
            canvas.drawBitmap(bmp, displayMatrix, bitmapPaint)
        }

        drawReference(canvas)
        drawAiBox(canvas)
        drawMeasurements(canvas)
        if (magnifierEnabled && touchActive && !exportRendering) {
            drawMagnifier(canvas, w, h)
        }

        canvas.restoreToCount(save)
    }

    /**
     * v0.4.2 손가락 확대경(돋보기) → v0.5.1 개선: 지름 100dp, 3배, 손가락 위 96dp.
     * 가운데 십자선의 빈 구멍이 실제로 찍히는 점이고, 이미 찍은 점도 함께 확대해 보여 줍니다.
     */
    private fun drawMagnifier(canvas: Canvas, w: Float, h: Float) {
        val bmp = photo ?: return
        val radius = 50f * density
        val zoomFactor = 3f
        val cx = touchX.coerceIn(radius + 4f * density, (w - radius - 4f * density).coerceAtLeast(radius + 4f * density))
        var cy = touchY - 96f * density
        if (cy - radius < 4f * density) cy = touchY + 96f * density
        cy = cy.coerceIn(radius + 4f * density, (h - radius - 4f * density).coerceAtLeast(radius + 4f * density))

        val loupeMatrix = Matrix(displayMatrix)
        loupeMatrix.postTranslate(-touchX, -touchY)
        loupeMatrix.postScale(zoomFactor, zoomFactor)
        loupeMatrix.postTranslate(cx, cy)

        val save = canvas.save()
        canvas.drawCircle(cx, cy, radius + 3f * density, loupeShadowPaint)
        val clip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        canvas.drawCircle(cx, cy, radius, loupeCenterShadePaint)
        canvas.drawBitmap(bmp, loupeMatrix, bitmapPaint)
        // 확대된 화면 안의 이미 찍은 점들
        val dotRadius = 4f * density
        for (p in refPoints + measurePoints) {
            val v = imageToViewPoint(p)
            val lx = cx + (v.x.toFloat() - touchX) * zoomFactor
            val ly = cy + (v.y.toFloat() - touchY) * zoomFactor
            if (hypot((lx - cx).toDouble(), (ly - cy).toDouble()) <= radius - dotRadius) {
                canvas.drawCircle(lx, ly, dotRadius, loupeDotPaint)
                canvas.drawCircle(lx, ly, dotRadius, loupeDotRingPaint)
            }
        }
        canvas.restoreToCount(save)

        canvas.drawCircle(cx, cy, radius, loupeBorderPaint)
        // 십자선: 가운데 4dp는 비워 정확히 찍히는 점을 보이게 합니다.
        val gap = 4f * density
        val half = 14f * density
        canvas.drawLine(cx - half, cy, cx - gap, cy, loupeCrossPaint)
        canvas.drawLine(cx + gap, cy, cx + half, cy, loupeCrossPaint)
        canvas.drawLine(cx, cy - half, cx, cy - gap, loupeCrossPaint)
        canvas.drawLine(cx, cy + gap, cx, cy + half, loupeCrossPaint)
        canvas.drawCircle(cx, cy, 1.5f * density, loupeCenterPaint)
    }

    private val loupeCenterShadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 11, 18, 32)
        style = Paint.Style.FILL
    }

    private fun drawReference(canvas: Canvas) {
        if (refPoints.isEmpty()) return
        val faint = faintReferencePoints
        val viewPoints = refPoints.map { imageToViewPoint(it) }
        val lineAlpha = if (faint) 90 else 255
        val fillAlpha = if (faint) 14 else 46
        shadowPaint.alpha = if (faint) 70 else 140
        refLinePaint.alpha = lineAlpha
        refLinePaint.strokeWidth = (if (faint) 1.5f else 2f) * density
        refFillPaint.alpha = fillAlpha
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
        // v0.5.1: 3단계에서는 작고 옅게(지름 16dp, alpha 40%) 그려 측정선·핸들과 겹침을 줄입니다.
        val cornerRadius = (if (faint) 8f else 14f) * density
        refIndexPaint.textSize = (if (faint) 10f else 12f) * scaledDensity
        refIndexPaint.alpha = if (faint) 150 else 255
        refLinePaint.alpha = if (faint) 110 else 255
        refLinePaint.strokeWidth = (if (faint) 1.5f else 2f) * density
        refFillPaint.alpha = if (faint) 20 else 46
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
        shadowPaint.alpha = 140
        refLinePaint.alpha = 255
        refLinePaint.strokeWidth = 2f * density
        refFillPaint.alpha = 46
        refIndexPaint.alpha = 255
        refIndexPaint.textSize = 12f * scaledDensity
    }

    /** v0.10.0: AI가 찾은 사물 박스를 포인트색 사각형으로 그립니다(기준선·측정선과 겹쳐도 구분되게). */
    private fun drawAiBox(canvas: Canvas) {
        val box = aiObjectBox ?: return
        if (!box.isValid) return
        val topLeft = imageToViewPoint(Vec2(box.left, box.top))
        val bottomRight = imageToViewPoint(Vec2(box.right, box.bottom))
        val rect = RectF(topLeft.x.toFloat(), topLeft.y.toFloat(), bottomRight.x.toFloat(), bottomRight.y.toFloat())
        if (rect.width() <= 1f || rect.height() <= 1f) return
        val radius = 6f * density
        canvas.drawRoundRect(rect, radius, radius, aiBoxFillPaint)
        canvas.drawRoundRect(rect, radius, radius, aiBoxShadowPaint)
        canvas.drawRoundRect(rect, radius, radius, aiBoxStrokePaint)
        val dot = 3.5f * density
        for (corner in listOf(
            Vec2(box.left, box.top), Vec2(box.right, box.top),
            Vec2(box.right, box.bottom), Vec2(box.left, box.bottom)
        )) {
            val v = imageToViewPoint(corner)
            canvas.drawCircle(v.x.toFloat(), v.y.toFloat(), dot, aiBoxCornerPaint)
        }
    }

    private data class LabelItem(val text: String, val ax: Float, val ay: Float, val bx: Float, val by: Float, val active: Boolean)

    private data class PairDraw(val pairIndex: Int, val a: Vec2, val b: Vec2, val active: Boolean)

    private fun drawMeasurements(canvas: Canvas) {
        val dim = dimInactiveSides && activeSideIndex >= 0
        val pairs = ArrayList<PairDraw>(3)
        var pending: Vec2? = null
        for (i in measurePoints.indices step 2) {
            val a = imageToViewPoint(measurePoints[i])
            if (i + 1 >= measurePoints.size) {
                pending = a
                continue
            }
            val pairIndex = i / 2
            pairs += PairDraw(pairIndex, a, imageToViewPoint(measurePoints[i + 1]), !dim || pairIndex == activeSideIndex)
        }

        // 1) 선: 비활성 변을 먼저 옅게, 활성 변을 나중에 또렷하게 그립니다.
        for (p in pairs) if (!p.active) drawMeasureLine(canvas, p)
        for (p in pairs) if (p.active) drawMeasureLine(canvas, p)

        // 2) 라벨: 활성 변 라벨이 제자리를 먼저 잡고, 비활성 라벨이 그 자리를 비켜 앉습니다.
        val activeLabels = ArrayList<LabelItem>(3)
        val dimLabels = ArrayList<LabelItem>(3)
        for (p in pairs) {
            val label = measureLabels.getOrNull(p.pairIndex)
            if (label.isNullOrBlank()) continue
            val item = LabelItem(
                label,
                p.a.x.toFloat(), p.a.y.toFloat(), p.b.x.toFloat(), p.b.y.toFloat(),
                p.active
            )
            if (p.active) activeLabels += item else dimLabels += item
        }
        drawLabels(canvas, activeLabels, dimLabels)

        // 3) 핸들·점: 라벨 위에 그려야 라벨과 겹쳐도 항상 잡고 끌 수 있습니다.
        for (p in pairs) if (!p.active) drawMeasureHandles(canvas, p)
        for (p in pairs) if (p.active) drawMeasureHandles(canvas, p)

        pending?.let { p ->
            val px = p.x.toFloat()
            val py = p.y.toFloat()
            // 두 번째 점을 기다리는 점: 활성 변이면 크게, 아니면 옅게
            val isActive = !dim || pendingIsActive()
            if (isActive) {
                canvas.drawCircle(px, py, 22f * density, haloPaint)
                canvas.drawCircle(px, py, 8f * density, activePointPaint)
                canvas.drawCircle(px, py, 8f * density, pointFillPaint)
                canvas.drawCircle(px, py, 4f * density, activePointPaint)
            } else {
                activePointPaint.alpha = 110
                canvas.drawCircle(px, py, 5f * density, activePointPaint)
                activePointPaint.alpha = 255
            }
        }
    }

    private fun drawMeasureLine(canvas: Canvas, p: PairDraw) {
        val ax = p.a.x.toFloat()
        val ay = p.a.y.toFloat()
        val bx = p.b.x.toFloat()
        val by = p.b.y.toFloat()
        shadowPaint.alpha = if (p.active) 140 else 60
        canvas.drawLine(ax, ay, bx, by, shadowPaint)
        measureLinePaint.alpha = if (p.active) 255 else 100
        measureLinePaint.strokeWidth = (if (p.active) 2.5f else 1.5f) * density
        canvas.drawLine(ax, ay, bx, by, measureLinePaint)
        measureLinePaint.alpha = 255
        measureLinePaint.strokeWidth = 2f * density
        shadowPaint.alpha = 140
    }

    private fun drawMeasureHandles(canvas: Canvas, p: PairDraw) {
        val ax = p.a.x.toFloat()
        val ay = p.a.y.toFloat()
        val bx = p.b.x.toFloat()
        val by = p.b.y.toFloat()
        if (p.active) {
            // 활성 변 핸들: 터치 영역 힌트(지름 44dp 반투명 원) + 흰 점 7dp + accent 테두리
            canvas.drawCircle(ax, ay, 22f * density, haloPaint)
            canvas.drawCircle(bx, by, 22f * density, haloPaint)
            canvas.drawCircle(ax, ay, 7f * density, pointFillPaint)
            canvas.drawCircle(ax, ay, 7f * density, pointRingPaint)
            canvas.drawCircle(bx, by, 7f * density, pointFillPaint)
            canvas.drawCircle(bx, by, 7f * density, pointRingPaint)
        } else {
            pointFillPaint.alpha = 130
            pointRingPaint.alpha = 70
            canvas.drawCircle(ax, ay, 4.5f * density, pointFillPaint)
            canvas.drawCircle(ax, ay, 4.5f * density, pointRingPaint)
            canvas.drawCircle(bx, by, 4.5f * density, pointFillPaint)
            canvas.drawCircle(bx, by, 4.5f * density, pointRingPaint)
            pointFillPaint.alpha = 255
            pointRingPaint.alpha = 255
        }
    }

    private fun pendingIsActive(): Boolean = activeSideIndex < 0 || (measurePoints.size / 2) == activeSideIndex

    private class LabelSpec(
        val item: LabelItem,
        val dim: Boolean,
        val paint: Paint,
        val padH: Float,
        val padV: Float,
        val fm: Paint.FontMetrics,
        val width: Float,
        val boxH: Float
    )

    /**
     * 치수 칩이 서로 겹치지 않도록 [LabelLayout]으로 한꺼번에 자리를 잡은 뒤 그립니다.
     * 활성 변 라벨을 먼저 놓아 제자리를 차지하고, 비활성 라벨이 그 자리를 비켜 앉습니다.
     */
    private fun drawLabels(canvas: Canvas, active: List<LabelItem>, dim: List<LabelItem>) {
        if (active.isEmpty() && dim.isEmpty()) return
        val specs = ArrayList<LabelSpec>(active.size + dim.size)
        for (item in active) specs += specFor(item, dim = false)
        for (item in dim) specs += specFor(item, dim = true)
        val gap = 6f * density
        val requests = specs.map { spec ->
            val item = spec.item
            val midX = (item.ax + item.bx) / 2f
            val midY = (item.ay + item.by) / 2f
            val dx = kotlin.math.abs(item.bx - item.ax)
            val dy = kotlin.math.abs(item.by - item.ay)
            // 세로로 긴 활성 변의 라벨은 선 오른쪽 옆에 두어 선·핸들을 가리지 않게 합니다.
            if (item.active && dy >= dx) {
                val anchorX = maxOf(item.ax, item.bx) + 10f * density + spec.width / 2f
                val anchorY = midY + spec.boxH / 2f + gap
                LabelRequest(item.text, anchorX, anchorY, spec.width, spec.boxH)
            } else {
                LabelRequest(item.text, midX, midY, spec.width, spec.boxH)
            }
        }
        val placements = LabelLayout.place(
            requests = requests,
            boundsWidth = width.toFloat(),
            boundsHeight = height.toFloat(),
            margin = 8f * density,
            gap = gap
        )
        specs.forEachIndexed { index, spec ->
            val placement = placements.getOrNull(index) ?: return@forEachIndexed
            drawLabelBox(canvas, spec.item.text, placement, spec.padH, spec.padV, spec.fm, spec.paint, spec.dim)
        }
    }

    private fun specFor(item: LabelItem, dim: Boolean): LabelSpec {
        val paint = if (dim) labelTextPaintDim else labelTextPaint
        val fm = paint.fontMetrics
        val padH = (if (dim) 6f else 8f) * density
        val padV = (if (dim) 3f else 5f) * density
        val boxH = (fm.descent - fm.ascent) + padV * 2f
        val w = paint.measureText(item.text) + padH * 2f
        return LabelSpec(item, dim, paint, padH, padV, fm, w, boxH)
    }

    private fun drawLabelBox(
        canvas: Canvas,
        text: String,
        placement: LabelPlacement,
        padH: Float,
        padV: Float,
        fm: Paint.FontMetrics,
        paint: Paint,
        dim: Boolean
    ) {
        val box = RectF(placement.left, placement.top, placement.right, placement.bottom)
        val radius = (if (dim) 6f else 8f) * density
        canvas.drawRoundRect(box, radius, radius, if (dim) labelBgPaintDim else labelBgPaint)
        canvas.drawRoundRect(box, radius, radius, if (dim) labelStrokePaintDim else labelStrokePaint)
        val baseline = box.top + padV - fm.ascent
        canvas.drawText(text, box.left + padH, baseline, paint)
    }

    companion object {
        const val MAX_ZOOM = 6f
        const val TAP_SLOP_DP = 8f
    }
}
