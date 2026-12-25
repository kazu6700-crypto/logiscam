package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkData
import kotlin.math.max
import kotlin.math.min

/**
 * 현장 워터마크(제목·날짜·시간·현장명·메모·위경도·회사 로고)를 사진 왼쪽 아래에 찍습니다.
 * 색은 앱 팔레트(#26324a 바탕, #5b7fae 강조선)만 씁니다.
 */
object WatermarkRenderer {

    private const val MIN_TEXT_SIZE = 14f
    private const val MAX_TEXT_WIDTH_RATIO = 0.74f

    fun render(
        source: Bitmap,
        data: WatermarkData,
        language: AppLanguage,
        logo: Bitmap? = null,
        scale: Float = 1f
    ): Bitmap {
        val lines = WatermarkComposer.lines(data, language)
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        if (lines.isEmpty()) return output

        val canvas = Canvas(output)
        val width = output.width.toFloat()
        val height = output.height.toFloat()
        val safeScale = scale.coerceIn(0.7f, 1.8f)

        var baseSize = max(MIN_TEXT_SIZE, width * 0.030f) * safeScale
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseSize * 1.25f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
            textSize = baseSize
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }

        // 긴 메모가 화면 밖으로 넘치지 않게 글자 크기를 함께 줄입니다.
        val availableWidth = width * MAX_TEXT_WIDTH_RATIO
        val bodyLines = lines.drop(1)
        val widest = max(
            bodyLines.maxOfOrNull { bodyPaint.measureText(it) } ?: 0f,
            titlePaint.measureText(lines.first())
        )
        if (widest > availableWidth && widest > 0f) {
            val factor = availableWidth / widest
            titlePaint.textSize *= factor
            bodyPaint.textSize *= factor
            baseSize *= factor
        }

        val pad = baseSize * 0.6f
        val gap = baseSize * 0.35f
        val logoSize = if (logo != null) baseSize * 2.6f else 0f
        val logoGap = if (logo != null) baseSize * 0.5f else 0f

        val titleMetrics = titlePaint.fontMetrics
        val bodyMetrics = bodyPaint.fontMetrics
        val titleHeight = titleMetrics.descent - titleMetrics.ascent
        val bodyLineHeight = bodyMetrics.descent - bodyMetrics.ascent + gap
        val textHeight = titleHeight + gap + bodyLineHeight * bodyLines.size
        val contentHeight = max(textHeight, logoSize)

        val textWidth = max(
            titlePaint.measureText(lines.first()),
            bodyLines.maxOfOrNull { bodyPaint.measureText(it) } ?: 0f
        )
        val panelWidth = min(pad * 2f + logoSize + logoGap + textWidth, width - pad * 2f)
        val panelHeight = contentHeight + pad * 2f
        val margin = width * 0.028f
        val panel = RectF(margin, height - margin - panelHeight, margin + panelWidth, height - margin)

        val radius = baseSize * 0.45f
        canvas.drawRoundRect(panel, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(179, 38, 50, 74)
        })
        // 왼쪽 강조선
        val barWidth = max(3f, baseSize * 0.14f)
        canvas.drawRoundRect(
            RectF(panel.left, panel.top + radius, panel.left + barWidth, panel.bottom - radius),
            barWidth / 2f, barWidth / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5b7fae") }
        )

        var textLeft = panel.left + pad
        if (logo != null && logoSize > 0f) {
            val logoRect = RectF(
                textLeft,
                panel.top + (panelHeight - logoSize) / 2f,
                textLeft + logoSize,
                panel.top + (panelHeight - logoSize) / 2f + logoSize
            )
            canvas.drawBitmap(logo, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            textLeft = logoRect.right + logoGap
        }

        var baseline = panel.top + pad - titleMetrics.ascent
        canvas.drawText(lines.first(), textLeft, baseline, titlePaint)
        baseline += titleHeight + gap - bodyMetrics.ascent
        for (line in bodyLines) {
            canvas.drawText(line, textLeft, baseline, bodyPaint)
            baseline += bodyLineHeight
        }
        return output
    }
}
