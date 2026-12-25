package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 작업 전/후 사진 두 장을 좌우로 붙여 비교 사진 한 장으로 만듭니다.
 * 서버 없이 기기 안에서만 그리며, 사진은 비율을 지켜 칸 안에 가운데로 맞춥니다.
 */
object BeforeAfterComposer {

    private const val HALF_WIDTH = 720
    private const val MAX_IMAGE_HEIGHT = 960
    private const val HEADER_HEIGHT = 72
    private const val FOOTER_HEIGHT = 84
    private const val LABEL_PADDING = 18f

    fun compose(
        before: Bitmap,
        after: Bitmap,
        title: String,
        beforeLabel: String,
        afterLabel: String,
        caption: String
    ): Bitmap {
        val beforeSize = fitSize(before)
        val afterSize = fitSize(after)
        val imageArea = max(beforeSize.second, afterSize.second)
        val width = HALF_WIDTH * 2
        val height = HEADER_HEIGHT + imageArea + FOOTER_HEIGHT
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.parseColor("#0c1420"))

        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#14202f") }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5b7fae") }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2a3a52") }

        // 위쪽 띠: 제목
        canvas.drawRect(0f, 0f, width.toFloat(), HEADER_HEIGHT.toFloat(), barPaint)
        canvas.drawRect(0f, 0f, 6f, HEADER_HEIGHT.toFloat(), accentPaint)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        canvas.drawText(title, 24f, HEADER_HEIGHT / 2f + 10f, titlePaint)

        // 좌우 사진과 라벨 칩
        drawHalf(canvas, before, 0, beforeSize, imageArea, beforeLabel)
        drawHalf(canvas, after, HALF_WIDTH, afterSize, imageArea, afterLabel)
        canvas.drawRect(
            (HALF_WIDTH - 2).toFloat(), HEADER_HEIGHT.toFloat(),
            (HALF_WIDTH + 2).toFloat(), (HEADER_HEIGHT + imageArea).toFloat(), dividerPaint
        )

        // 아래쪽 띠: 설명 줄
        val footerTop = HEADER_HEIGHT + imageArea
        canvas.drawRect(0f, footerTop.toFloat(), width.toFloat(), height.toFloat(), barPaint)
        canvas.drawRect(0f, footerTop.toFloat(), width.toFloat(), footerTop + 2f, accentPaint)
        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#dbe6f5")
            textSize = 24f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        // 긴 설명은 폭에 맞게 줄입니다.
        val maxWidth = width - 48f
        val measured = captionPaint.measureText(caption)
        if (measured > maxWidth && measured > 0f) captionPaint.textSize *= maxWidth / measured
        canvas.drawText(caption, 24f, footerTop + FOOTER_HEIGHT / 2f + 9f, captionPaint)
        return output
    }

    private fun fitSize(bitmap: Bitmap): Pair<Int, Int> {
        if (bitmap.width <= 0 || bitmap.height <= 0) return 1 to 1
        val scale = min(HALF_WIDTH.toFloat() / bitmap.width, MAX_IMAGE_HEIGHT.toFloat() / bitmap.height)
        return (bitmap.width * scale).roundToInt().coerceAtLeast(1) to
            (bitmap.height * scale).roundToInt().coerceAtLeast(1)
    }

    private fun drawHalf(
        canvas: Canvas,
        bitmap: Bitmap,
        offsetX: Int,
        size: Pair<Int, Int>,
        imageArea: Int,
        label: String
    ) {
        val (w, h) = size
        val left = offsetX + (HALF_WIDTH - w) / 2f
        val top = HEADER_HEIGHT + (imageArea - h) / 2f
        val dest = RectF(left, top, left + w, top + h)
        canvas.drawBitmap(bitmap, null, dest, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val fm = textPaint.fontMetrics
        val textWidth = textPaint.measureText(label)
        val padX = 16f
        val padY = 8f
        val boxLeft = offsetX + LABEL_PADDING
        val boxTop = HEADER_HEIGHT + LABEL_PADDING
        val boxWidth = textWidth + padX * 2f
        val boxHeight = (fm.descent - fm.ascent) + padY * 2f
        canvas.drawRoundRect(
            RectF(boxLeft, boxTop, boxLeft + boxWidth, boxTop + boxHeight),
            10f, 10f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5b7fae") }
        )
        canvas.drawText(
            label,
            boxLeft + boxWidth / 2f,
            boxTop + padY - (fm.ascent + fm.descent) / 2f,
            textPaint
        )
    }
}
