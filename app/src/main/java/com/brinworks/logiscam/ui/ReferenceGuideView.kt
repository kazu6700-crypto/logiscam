package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.brinworks.logiscam.core.AppLanguage

/**
 * 사진 측정 1단계 안내 카드의 예시 그림입니다. (v0.4.2)
 * 바닥에 상자와 기준물(A4·카드·운송장)을 나란히 놓고, 기준물의 네 모서리에 ①②③④ 번호를 단 모습을 벡터로 그립니다.
 */
class ReferenceGuideView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val accent = 0xFF2F6FEB.toInt()
    private val accentSoft = 0xFF8CB8FF.toInt()
    private val boxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = accentSoft
    }
    private val boxFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x334D9BFF
    }
    private val guideStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = 0xFFFFFFFF.toInt()
    }
    private val guideFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x552F6FEB
    }
    private val floorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = 0xFF4A5B73.toInt()
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = accent
    }
    private val dotRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = 0xFFFFFFFF.toInt()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF5F8FC.toInt()
        textSize = 10f * resources.displayMetrics.scaledDensity
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 7.5f * resources.displayMetrics.scaledDensity
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()

    /** v0.4.3: true면 카드/A4 네 모서리가 아니라 `상자 + 내 손가락(끝~끝)` 예시를 그립니다. */
    var handMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** v0.6.4: 예시 그림의 글자(상자·기준물·내 검지)도 화면 언어를 따라갑니다. */
    private fun language(): AppLanguage =
        AppLanguage.fromTag(resources.configuration.locales[0].language) ?: AppLanguage.KOREAN

    private fun labelBox(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> "상자"
        AppLanguage.ENGLISH -> "Box"
        AppLanguage.CHINESE -> "箱子"
        AppLanguage.MONGOLIAN -> "Хайрцаг"
    }

    private fun labelReference(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> "기준물"
        AppLanguage.ENGLISH -> "Reference"
        AppLanguage.CHINESE -> "参照物"
        AppLanguage.MONGOLIAN -> "Жишиг"
    }

    private fun labelMyFinger(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> "내 검지"
        AppLanguage.ENGLISH -> "My index"
        AppLanguage.CHINESE -> "我的食指"
        AppLanguage.MONGOLIAN -> "Миний долоовор"
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (handMode) {
            drawHand(canvas, w, h)
            return
        }

        val floorY = h * 0.80f
        canvas.drawLine(w * 0.04f, floorY, w * 0.96f, floorY, floorPaint)

        // 상자(잴 물건)
        val box = RectF(w * 0.13f, h * 0.20f, w * 0.52f, floorY)
        canvas.drawRoundRect(box, 4f * density, 4f * density, boxFill)
        canvas.drawRoundRect(box, 4f * density, 4f * density, boxStroke)
        // 상자 윗면 접힘선·테이프
        val tapeTop = box.top + box.height() * 0.20f
        canvas.drawLine(box.left, tapeTop, box.right, tapeTop, boxStroke)
        canvas.drawLine(box.centerX(), box.top, box.centerX(), tapeTop, boxStroke)
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(labelBox(language()), box.centerX(), box.centerY() + textPaint.textSize * 0.35f, textPaint)

        // 기준물(A4·카드·운송장)
        val card = RectF(w * 0.60f, h * 0.46f, w * 0.88f, floorY)
        canvas.drawRoundRect(card, 4f * density, 4f * density, guideFill)
        canvas.drawRoundRect(card, 4f * density, 4f * density, guideStroke)
        textPaint.color = 0xFFFFFFFF.toInt()
        canvas.drawText(labelReference(language()), card.centerX(), card.centerY() + textPaint.textSize * 0.35f, textPaint)

        // 네 모서리 번호 ① 왼쪽 위 → ② 오른쪽 위 → ③ 오른쪽 아래 → ④ 왼쪽 아래
        val corners = listOf(
            card.left to card.top,
            card.right to card.top,
            card.right to card.bottom,
            card.left to card.bottom
        )
        val r = 7f * density
        corners.forEachIndexed { index, (x, y) ->
            canvas.drawCircle(x, y, r, dotPaint)
            canvas.drawCircle(x, y, r, dotRingPaint)
            val fm = numberPaint.fontMetrics
            val baseline = y - (fm.ascent + fm.descent) / 2f
            canvas.drawText((index + 1).toString(), x, baseline, numberPaint)
        }

        // 상자와 기준물 사이 화살표(나란히)
        val arrowY = h * 0.88f
        val ax1 = w * 0.56f
        val ax2 = w * 0.60f
        val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentSoft
            strokeWidth = 1.5f * density
            style = Paint.Style.STROKE
        }
        canvas.drawLine(w * 0.54f, arrowY, w * 0.59f, arrowY, arrowPaint)
        path.reset()
        path.moveTo(ax1, arrowY)
        path.lineTo(ax2, arrowY)
        canvas.drawPath(path, arrowPaint)
    }

    /** v0.4.3 내 손 예시: 상자 옆에 검지를 나란히 두고 손가락 양 끝(① 시작 → ② 끝)을 표시합니다. */
    private fun drawHand(canvas: Canvas, w: Float, h: Float) {
        val floorY = h * 0.80f
        canvas.drawLine(w * 0.04f, floorY, w * 0.96f, floorY, floorPaint)

        // 상자(잴 물건)
        val box = RectF(w * 0.10f, h * 0.26f, w * 0.44f, floorY)
        canvas.drawRoundRect(box, 4f * density, 4f * density, boxFill)
        canvas.drawRoundRect(box, 4f * density, 4f * density, boxStroke)
        val tapeTop = box.top + box.height() * 0.20f
        canvas.drawLine(box.left, tapeTop, box.right, tapeTop, boxStroke)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.color = 0xFFF5F8FC.toInt()
        canvas.drawText(labelBox(language()), box.centerX(), box.centerY() + textPaint.textSize * 0.35f, textPaint)

        // 검지: 둥근 막대 + 양 끝 점
        val fingerTop = h * 0.30f
        val fingerBottom = floorY
        val fingerCx = w * 0.70f
        val fingerHalf = w * 0.045f
        val finger = RectF(fingerCx - fingerHalf, fingerTop, fingerCx + fingerHalf, fingerBottom)
        canvas.drawRoundRect(finger, fingerHalf, fingerHalf, guideFill)
        canvas.drawRoundRect(finger, fingerHalf, fingerHalf, guideStroke)
        canvas.drawLine(fingerCx, fingerTop + h * 0.12f, fingerCx, fingerTop + h * 0.16f, guideStroke)

        val start = fingerCx to fingerBottom
        val end = fingerCx to fingerTop
        val r = 7f * density
        listOf(start, end).forEachIndexed { index, (x, y) ->
            canvas.drawCircle(x, y, r, dotPaint)
            canvas.drawCircle(x, y, r, dotRingPaint)
            val fm = numberPaint.fontMetrics
            val baseline = y - (fm.ascent + fm.descent) / 2f
            canvas.drawText((index + 1).toString(), x, baseline, numberPaint)
        }
        // ① → ② 방향 표시 점선
        val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentSoft
            strokeWidth = 1.5f * density
            style = Paint.Style.STROKE
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f * density, 4f * density), 0f)
        }
        canvas.drawLine(fingerCx + fingerHalf + 8f * density, fingerBottom, fingerCx + fingerHalf + 8f * density, fingerTop, dash)
        textPaint.color = 0xFF8CB8FF.toInt()
        canvas.drawText(labelMyFinger(language()), w * 0.84f, h * 0.50f, textPaint)
    }
}
