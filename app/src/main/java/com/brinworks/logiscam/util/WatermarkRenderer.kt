package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkLayout
import kotlin.math.max

/**
 * 현장 워터마크를 사진 왼쪽 아래에 "인쇄된 글자"로 그립니다. (v0.4.4 — 타임마크 벤치마크 개편)
 *
 * 모양(위 → 아래, 배경 박스·테두리 없음, 모든 글자에 약한 그림자):
 * ```
 * 입구 검수                         ← 메모(머리글, 선택). 비우면 이 줄이 아예 없습니다.
 * 10:30  ▐  2026.12.28            ← 큰 시계(초 없음) · 파란 세로바 · 날짜
 *        ▐  월요일                  ← 요일(두 번째 줄, 요일이 또렷하게)
 * 현장 이천 보세창고 A동             ← 현장명(선택)
 * 경기도 이천시 백사면 도림리         ← 주소(선택) — v0.5.2: 예전 초록색 시간 기준 줄 자리
 * ```
 * - v0.5.2: 초록·주황·회색 점이 있던 `● 시간 기준 · …` 줄은 스탬프에서 빼고 그 자리에 주소를 찍습니다.
 *   주소·위경도가 없으면(권한 거부·오프라인 첫 촬영) 이 줄만 비웁니다(점·색 없음).
 * - 글자 크기: 전부 사진 폭 W에 비례하고 [WatermarkData.stampSize]의 5단계 배율을 곱합니다.
 *   기본(보통)은 시계 11.5% W(1080px 사진에서 124px, 400dpi 기기에서 약 50sp), 날짜·요일 4.8% W, 메모 6.0% W입니다.
 * - 너무 크게 해도 사진 밖으로 넘치지 않게: 시계·날짜 줄은 최대 폭(90% W)에 맞춰 자동 축소,
 *   메모는 최대 2줄 줄바꿈 후 그래도 넘치면 축소, 블록 전체가 사진 높이를 넘으면 전체 배율을 줄입니다.
 * - [render]는 비트맵에 굽고, [draw]는 뷰파인더 미리보기(WatermarkPreviewView)가 그대로 호출해 WYSIWYG로 보여 줍니다.
 */
object WatermarkRenderer {

    private const val COLOR_MEMO = 0xFF8CB8FF.toInt()
    private const val COLOR_TIME = 0xFFFFFFFF.toInt()
    private const val COLOR_DATE = 0xFFF5F8FC.toInt()
    private const val COLOR_BODY = 0xFFE8EEF7.toInt()
    private const val COLOR_BAR = 0xFF4D9BFF.toInt()
    /** 주소 줄 색 — 흰빛(예전 초록색 시간 기준 줄의 의미색 없음) */
    private const val COLOR_ADDRESS = 0xFFE8EEF7.toInt()
    private const val SHADOW = 0x66000000

    private const val MAX_MEMO_LINES = 2
    private const val MIN_FIT_FACTOR = 0.45f

    fun render(
        source: Bitmap,
        data: WatermarkData,
        language: AppLanguage
    ): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        draw(canvas, output.width.toFloat(), output.height.toFloat(), data, language)
        return output
    }

    /** [width]×[height] 캔버스(사진 또는 미리보기)에 워터마크를 그립니다. */
    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        data: WatermarkData,
        language: AppLanguage
    ) {
        if (width <= 0f || height <= 0f) return
        val scale = data.stampSize.scale
        val left = WatermarkLayout.marginX(width)
        val bottom = height - WatermarkLayout.marginY(height)
        val maxTextWidth = WatermarkLayout.maxTextWidth(width, scale)
        val gap = WatermarkLayout.gap(width, scale)
        val barWidth = WatermarkLayout.barWidth(width, scale)
        val memoGap = width * WatermarkLayout.MEMO_GAP_RATIO * scale

        val shadowRadius = max(2f, width * 0.0028f * scale)
        val shadowDy = max(1f, width * 0.00093f * scale)

        fun paint(size: Float, typeface: Typeface, color: Int): TextPaint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size
                this.typeface = typeface
                this.color = color
                letterSpacing = 0f
                setShadowLayer(shadowRadius, 0f, shadowDy, SHADOW)
            }

        val memoPaint = paint(
            WatermarkLayout.memoSize(width, scale),
            Typeface.create("sans-serif", Typeface.BOLD),
            COLOR_MEMO
        )
        val timePaint = paint(
            WatermarkLayout.timeSize(width, scale),
            Typeface.create("sans-serif-condensed", Typeface.BOLD),
            COLOR_TIME
        )
        val datePaint = paint(
            WatermarkLayout.dateSize(width, scale),
            Typeface.create("sans-serif-medium", Typeface.NORMAL),
            COLOR_DATE
        )
        val bodyPaint = paint(
            WatermarkLayout.bodySize(width, scale),
            Typeface.create("sans-serif", Typeface.NORMAL),
            COLOR_BODY
        )
        val addressPaint = paint(
            WatermarkLayout.addressSize(width, scale),
            Typeface.create("sans-serif-medium", Typeface.NORMAL),
            COLOR_ADDRESS
        )

        val memoText = WatermarkComposer.memoLine(data)
        val timeText = WatermarkComposer.timeText(data.capturedAtMillis, data.zone)
        val dateText = WatermarkComposer.dateText(data.capturedAtMillis, data.zone)
        val weekdayText = WatermarkComposer.weekdayText(data.capturedAtMillis, data.zone, language)
        val siteLine = WatermarkComposer.siteLine(data, language)
        val addressLine = WatermarkComposer.locationLine(data, language)

        // 1) 시계 + 세로바 + 날짜·요일 줄이 최대 폭을 넘으면 시계·날짜 글자를 함께 줄입니다.
        val fixedRow = gap + barWidth + gap
        val timeWidth = timePaint.measureText(timeText)
        val dateColWidth = max(datePaint.measureText(dateText), datePaint.measureText(weekdayText))
        if (timeWidth + dateColWidth + fixedRow > maxTextWidth && maxTextWidth > fixedRow) {
            val f = ((maxTextWidth - fixedRow) / (timeWidth + dateColWidth))
                .coerceIn(MIN_FIT_FACTOR, 1f)
            timePaint.textSize *= f
            datePaint.textSize *= f
        }

        // 2) 메모 줄: 최대 2줄로 줄바꿈하고, 그래도 넘치면 메모 글자만 줄입니다.
        var memoLines: List<String> = emptyList()
        if (memoText != null) {
            var lines = wrapText(memoText, memoPaint, maxTextWidth, MAX_MEMO_LINES)
            val widest = lines.maxOfOrNull { memoPaint.measureText(it) } ?: 0f
            if (widest > maxTextWidth && widest > 0f) {
                val f = (maxTextWidth / widest).coerceIn(MIN_FIT_FACTOR, 1f)
                memoPaint.textSize *= f
                lines = wrapText(memoText, memoPaint, maxTextWidth, MAX_MEMO_LINES)
            }
            memoLines = lines
        }

        // 2b) 주소 줄: 한 줄을 넘으면 주소 글자만 최대 폭에 맞춰 줄입니다.
        if (addressLine != null) {
            val widest = addressPaint.measureText(addressLine)
            if (widest > maxTextWidth && widest > 0f) {
                addressPaint.textSize *= (maxTextWidth / widest).coerceIn(0.55f, 1f)
            }
        }

        // 3) 높이 계산 (베어스라인 계산에도 같은 값 사용). 블록이 사진 높이를 넘으면 전체를 축소합니다.
        fun blockHeight(): Float {
            val tm = memoPaint.fontMetrics
            val tim = timePaint.fontMetrics
            val dm = datePaint.fontMetrics
            val bm = bodyPaint.fontMetrics
            val trm = addressPaint.fontMetrics
            val lineFactor = WatermarkLayout.LINE_FACTOR
            val memoLineH = if (memoLines.isNotEmpty()) (tm.descent - tm.ascent) * lineFactor else 0f
            val timeLineH = tim.descent - tim.ascent
            val dateLineH = (dm.descent - dm.ascent) * WatermarkLayout.DATE_LINE_FACTOR
            val rowH = max(timeLineH * 1.06f, dateLineH * 2f)
            val bodyH = if (siteLine != null) (bm.descent - bm.ascent) * lineFactor else 0f
            val trustH = if (addressLine != null) (trm.descent - trm.ascent) * lineFactor else 0f
            return memoLineH * memoLines.size + (if (memoLines.isNotEmpty()) memoGap else 0f) +
                rowH + bodyH + trustH
        }

        val available = bottom - WatermarkLayout.marginY(height)
        var totalH = blockHeight()
        if (available > 0f && totalH > available) {
            val f = (available / totalH).coerceIn(0.35f, 1f)
            memoPaint.textSize *= f
            timePaint.textSize *= f
            datePaint.textSize *= f
            bodyPaint.textSize *= f
            addressPaint.textSize *= f
            totalH = blockHeight()
        }

        val titleMetrics = memoPaint.fontMetrics
        val timeMetrics = timePaint.fontMetrics
        val dateMetrics = datePaint.fontMetrics
        val bodyMetrics = bodyPaint.fontMetrics
        val addressMetrics = addressPaint.fontMetrics
        val lineFactor = WatermarkLayout.LINE_FACTOR
        val memoLineH = (titleMetrics.descent - titleMetrics.ascent) * lineFactor
        val timeLineH = timeMetrics.descent - timeMetrics.ascent
        val dateLineH = (dateMetrics.descent - dateMetrics.ascent) * WatermarkLayout.DATE_LINE_FACTOR
        val rightColH = dateLineH * 2f
        val rowH = max(timeLineH * 1.06f, rightColH)
        val bodyH = (bodyMetrics.descent - bodyMetrics.ascent) * lineFactor

        val top = bottom - totalH
        var cursor = top

        // 4) 메모 (맨 위). 비어 있으면 그리지 않아 시계 줄이 맨 위/맨 아래가 됩니다.
        for (line in memoLines) {
            canvas.drawText(line, left, cursor - titleMetrics.ascent, memoPaint)
            cursor += memoLineH
        }
        if (memoLines.isNotEmpty()) cursor += memoGap

        // 5) 큰 시계 · 파란 세로바 · 날짜/요일 두 줄
        val rowTop = cursor
        val timeBaseline = rowTop + (rowH - timeLineH) / 2f - timeMetrics.ascent
        canvas.drawText(timeText, left, timeBaseline, timePaint)
        val drawnTimeWidth = timePaint.measureText(timeText)
        val barLeft = left + drawnTimeWidth + gap
        val barInset = rowH * 0.04f
        canvas.drawRoundRect(
            RectF(barLeft, rowTop + barInset, barLeft + barWidth, rowTop + rowH - barInset),
            barWidth / 2f,
            barWidth / 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BAR }
        )
        val dateLeft = barLeft + barWidth + gap
        val dateAvailable = (left + maxTextWidth - dateLeft).coerceAtLeast(0f)
        val rightTop = rowTop + (rowH - rightColH) / 2f
        if (dateAvailable > 0f) {
            canvas.drawText(
                ellipsize(dateText, datePaint, dateAvailable),
                dateLeft,
                rightTop - dateMetrics.ascent,
                datePaint
            )
            canvas.drawText(
                ellipsize(weekdayText, datePaint, dateAvailable),
                dateLeft,
                rightTop + dateLineH - dateMetrics.ascent,
                datePaint
            )
        }
        cursor = rowTop + rowH

        // 6) 현장명 (선택)
        if (siteLine != null) {
            canvas.drawText(
                ellipsize(siteLine, bodyPaint, maxTextWidth),
                left,
                cursor - bodyMetrics.ascent,
                bodyPaint
            )
            cursor += bodyH
        }

        // 7) 주소 줄 (v0.5.2 — 예전 초록색 시간 기준 줄 자리). 주소·위경도가 없으면 이 줄을 그리지 않습니다.
        if (addressLine != null) {
            canvas.drawText(
                ellipsize(addressLine, addressPaint, maxTextWidth),
                left,
                cursor - addressMetrics.ascent,
                addressPaint
            )
        }
    }

    /** 글자를 [maxWidth] 안에 맞게 [maxLines]줄까지 줄바꿈합니다(공백 우선, 긴 낱말은 글자 단위). */
    private fun wrapText(text: String, paint: TextPaint, maxWidth: Float, maxLines: Int): List<String> {
        if (maxWidth <= 0f || text.isEmpty()) return listOf(text)
        if (paint.measureText(text) <= maxWidth) return listOf(text)
        val out = ArrayList<String>(maxLines)
        var index = 0
        val n = text.length
        while (index < n && out.size < maxLines) {
            while (index < n && text[index] == ' ') index++
            if (index >= n) break
            var end = index + 1
            while (end <= n && paint.measureText(text.substring(index, end)) <= maxWidth) end++
            var fitEnd = (end - 1).coerceAtLeast(index + 1)
            val space = text.lastIndexOf(' ', fitEnd - 1)
            if (space > index && end < n) fitEnd = space
            if (out.size == maxLines - 1 && fitEnd < n) {
                out += ellipsize(text.substring(index).trim(), paint, maxWidth)
                index = n
            } else {
                out += text.substring(index, fitEnd).trimEnd()
                index = fitEnd
            }
        }
        return if (out.isEmpty()) listOf(text) else out
    }

    private fun ellipsize(text: String, paint: TextPaint, maxWidth: Float): String {
        if (maxWidth <= 0f) return text
        return TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
    }
}
