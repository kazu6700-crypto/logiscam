package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.brinworks.logiscam.core.WatermarkConfig
import kotlin.math.max

/**
 * 날짜 모드 사진의 오른쪽 아래 모서리에 날짜·시간을 고정 서식으로 박습니다.
 * v0.7.0: [WatermarkConfig] 항목 토글을 따릅니다 — 날짜·시간을 끄면 이 상자를 아예 그리지 않고,
 * 로고를 켜면 상자 맨 위에 `LIN CAM` 한 줄을 함께 찍습니다. 기본값은 v0.6.7과 같습니다.
 */
object DateStampRenderer {

    fun render(
        source: Bitmap,
        stamp: String,
        provenance: String,
        config: WatermarkConfig = WatermarkConfig.DEFAULT
    ): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val lines = ArrayList<String>(3)
        if (config.showLogo) lines += WatermarkRenderer.LOGO_TEXT
        if (config.showDateTime) {
            lines += stamp
            lines += provenance
        }
        if (lines.isEmpty()) return output

        val canvas = Canvas(output)
        val width = output.width.toFloat()
        val height = output.height.toFloat()

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = max(18f, width * 0.038f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val maxTextWidth = width * 0.55f
        val measured = lines.maxOf { textPaint.measureText(it) }
        if (measured > maxTextWidth) {
            textPaint.textSize = textPaint.textSize * (maxTextWidth / measured)
        }

        val textWidth = lines.maxOf { textPaint.measureText(it) }
        val fontMetrics = textPaint.fontMetrics
        val lineHeight = fontMetrics.descent - fontMetrics.ascent
        val textHeight = lineHeight * lines.size
        val padX = textPaint.textSize * 0.55f
        val padY = textPaint.textSize * 0.32f
        val margin = width * 0.032f

        val box = RectF(
            width - margin - textWidth - padX * 2f,
            height - margin - textHeight - padY * 2f,
            width - margin,
            height - margin
        )
        val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(160, 18, 34, 51)
        }
        val radius = textPaint.textSize * 0.35f
        canvas.drawRoundRect(box, radius, radius, backgroundPaint)

        val baseline = box.top + padY - fontMetrics.ascent
        lines.forEachIndexed { index, line ->
            canvas.drawText(line, box.left + padX, baseline + index * lineHeight, textPaint)
        }
        return output
    }
}
