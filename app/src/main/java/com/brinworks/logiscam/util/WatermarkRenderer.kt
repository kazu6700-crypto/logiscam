package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.FieldBoard
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkLayout
import kotlin.math.max

/**
 * 현장 워터마크를 사진 왼쪽 아래에 "인쇄된 글자"로 그립니다. (v0.4.4 — 타임마크 벤치마크 개편, v0.7.0 항목 토글)
 *
 * 모양(위 → 아래, 배경 박스·테두리 없음, 모든 글자에 약한 그림자):
 * ```
 * ● LIN CAM                        ← 로고(v0.7.0, 토글을 켰을 때만)
 * 입구 검수                         ← 메모(머리글, 선택). 비우면 이 줄이 아예 없습니다.
 * 10:30  ▐  2026.12.28            ← 큰 시계(초 없음) · 파란 세로바 · 날짜
 *        ▐  월요일                  ← 요일(두 번째 줄, 요일이 또렷하게)
 * 현장 이천 보세창고 A동             ← 현장명(선택)
 * 경기도 이천시 백사면 도립리         ← 주소(선택) — v0.5.2: 예전 초록색 시간 기준 줄 자리
 * 위도 37.40712, 경도 127.53959     ← 좌표(v0.7.0, 토글을 켰을 때만)
 * ```
 * - v0.5.2: 초록·주황·회색 점이 있던 `● 시간 기준 · …` 줄은 스탬프에서 빼고 그 자리에 주소를 찍습니다.
 *   주소·위경도가 없으면(권한 거부·오프라인 첫 촬영) 이 줄만 비웁니다(점·색 없음).
 * - v0.7.0: [WatermarkData.config]의 항목별 토글(로고·메모·날짜·시간·현장명·주소·좌표)을 그대로 따릅니다.
 *   기본값은 v0.6.7과 똑같이 메모·날짜·시간·현장명·주소만 그립니다. 미리보기([com.brinworks.logiscam.ui.WatermarkPreviewView])도
 *   이 [draw]를 그대로 불러 WYSIWYG로 같게 보입니다.
 * - 글자 크기: 전부 사진 폭 W에 비례하고 [WatermarkData.stampSize]의 5단계 배율을 곱합니다.
 *   기본(보통)은 시계 11.5% W(1080px 사진에서 124px, 400dpi 기기에서 약 50sp), 날짜·요일 4.8% W, 메모 6.0% W입니다.
 * - 너무 크게 해도 사진 밖으로 넘치지 않게: 시계·날짜 줄은 최대 폭(90% W)에 맞춰 자동 축소,
 *   메모는 최대 2줄 줄바꿈 후 그래도 넘치면 축소, 블록 전체가 사진 높이를 넘으면 전체 배율을 줄입니다.
 * - [render]는 비트맵에 굽고, [draw]는 뷰파인더 미리보기(WatermarkPreviewView)가 그대로 호출해 WYSIWYG로 보여 줍니다.
 * - v0.8.0: [WatermarkConfig.showFieldBoard]가 켜져 있으면 사진 위쪽에 `현장명 · 위치 · 내용 · 일자` 현장보드(표)를 함께 그립니다.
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

    /** v0.7.0: 로고 토글을 켰을 때 스탬프 맨 위에 찍는 브랜드 표식 문구입니다(언어와 관계없이 LIN CAM). */
    const val LOGO_TEXT = "LIN CAM"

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
        val config = data.config
        // v0.8.0: 현장보드(표 오버레이) — 사진 위쪽 가운데에 현장명·위치·내용·일자 표를 먼저 그립니다.
        if (config.showFieldBoard) drawFieldBoard(canvas, width, height, data, language)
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

        val logoPaint = paint(
            WatermarkLayout.logoSize(width, scale),
            Typeface.create("sans-serif", Typeface.BOLD),
            COLOR_TIME
        ).apply { letterSpacing = 0.03f }
        val logoDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BAR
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

        val showLogo = config.showLogo
        val memoText = if (config.showMemo) WatermarkComposer.memoLine(data) else null
        val showTime = config.showDateTime
        val timeText = WatermarkComposer.timeText(data.capturedAtMillis, data.zone)
        val dateText = WatermarkComposer.dateText(data.capturedAtMillis, data.zone)
        val weekdayText = WatermarkComposer.weekdayText(data.capturedAtMillis, data.zone, language)
        val siteLine = if (config.showSite) WatermarkComposer.siteLine(data, language) else null
        val addressLine = WatermarkComposer.visibleAddressLine(data, language)
        // v0.7.0: 좌표 줄은 따로 켰을 때만, 주소 폴백과 같은 문구면 한 번만 찍습니다.
        val coordLine = WatermarkComposer.coordinateLine(data, language)?.takeIf { it != addressLine }

        val logoSize = logoPaint.textSize
        val logoDotRadius = logoSize * 0.26f
        val logoTextInset = logoDotRadius * 2f + logoSize * 0.30f

        // 0) 로고 줄: 최대 폭을 넘으면 로고 글자와 점을 함께 줄입니다.
        if (showLogo) {
            val availableForLogo = (maxTextWidth - logoTextInset).coerceAtLeast(1f)
            val logoWidth = logoPaint.measureText(LOGO_TEXT)
            if (logoWidth > availableForLogo && logoWidth > 0f) {
                val f = (availableForLogo / logoWidth).coerceIn(MIN_FIT_FACTOR, 1f)
                logoPaint.textSize *= f
            }
        }

        // 1) 시계 + 세로바 + 날짜·요일 줄이 최대 폭을 넘으면 시계·날짜 글자를 함께 줄입니다.
        val fixedRow = gap + barWidth + gap
        if (showTime) {
            val timeWidth = timePaint.measureText(timeText)
            val dateColWidth = max(datePaint.measureText(dateText), datePaint.measureText(weekdayText))
            if (timeWidth + dateColWidth + fixedRow > maxTextWidth && maxTextWidth > fixedRow) {
                val f = ((maxTextWidth - fixedRow) / (timeWidth + dateColWidth))
                    .coerceIn(MIN_FIT_FACTOR, 1f)
                timePaint.textSize *= f
                datePaint.textSize *= f
            }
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

        // 2b) 주소 줄·좌표 줄: 한 줄을 넘으면 각 줄 글자만 최대 폭에 맞춰 줄입니다.
        if (addressLine != null) {
            val widest = addressPaint.measureText(addressLine)
            if (widest > maxTextWidth && widest > 0f) {
                addressPaint.textSize *= (maxTextWidth / widest).coerceIn(0.55f, 1f)
            }
        }
        if (coordLine != null) {
            val widest = addressPaint.measureText(coordLine)
            if (widest > maxTextWidth && widest > 0f) {
                addressPaint.textSize *= (maxTextWidth / widest).coerceIn(0.55f, 1f)
            }
        }

        // 3) 높이 계산 (베어스라인 계산에도 같은 값 사용). 블록이 사진 높이를 넘으면 전체를 축소합니다.
        fun blockHeight(): Float {
            val lm = logoPaint.fontMetrics
            val tm = memoPaint.fontMetrics
            val tim = timePaint.fontMetrics
            val dm = datePaint.fontMetrics
            val bm = bodyPaint.fontMetrics
            val trm = addressPaint.fontMetrics
            val lineFactor = WatermarkLayout.LINE_FACTOR
            val logoLineH = if (showLogo) lm.descent - lm.ascent else 0f
            val memoLineH = if (memoLines.isNotEmpty()) (tm.descent - tm.ascent) * lineFactor else 0f
            val timeLineH = tim.descent - tim.ascent
            val dateLineH = (dm.descent - dm.ascent) * WatermarkLayout.DATE_LINE_FACTOR
            val rowH = if (showTime) max(timeLineH * 1.06f, dateLineH * 2f) else 0f
            val bodyH = if (siteLine != null) (bm.descent - bm.ascent) * lineFactor else 0f
            val addressH = if (addressLine != null) (trm.descent - trm.ascent) * lineFactor else 0f
            val coordH = if (coordLine != null) (trm.descent - trm.ascent) * lineFactor else 0f
            val hasBelowLogo = memoLines.isNotEmpty() || showTime || siteLine != null ||
                addressLine != null || coordLine != null
            var h = 0f
            if (showLogo) h += logoLineH + if (hasBelowLogo) memoGap else 0f
            if (memoLines.isNotEmpty()) h += memoLineH * memoLines.size + memoGap
            h += rowH + bodyH + addressH + coordH
            return h
        }

        val available = bottom - WatermarkLayout.marginY(height)
        var totalH = blockHeight()
        if (available > 0f && totalH > available) {
            val f = (available / totalH).coerceIn(0.35f, 1f)
            logoPaint.textSize *= f
            memoPaint.textSize *= f
            timePaint.textSize *= f
            datePaint.textSize *= f
            bodyPaint.textSize *= f
            addressPaint.textSize *= f
            totalH = blockHeight()
        }

        val logoMetrics = logoPaint.fontMetrics
        val titleMetrics = memoPaint.fontMetrics
        val timeMetrics = timePaint.fontMetrics
        val dateMetrics = datePaint.fontMetrics
        val bodyMetrics = bodyPaint.fontMetrics
        val addressMetrics = addressPaint.fontMetrics
        val lineFactor = WatermarkLayout.LINE_FACTOR
        val logoLineH = logoMetrics.descent - logoMetrics.ascent
        val memoLineH = (titleMetrics.descent - titleMetrics.ascent) * lineFactor
        val timeLineH = timeMetrics.descent - timeMetrics.ascent
        val dateLineH = (dateMetrics.descent - dateMetrics.ascent) * WatermarkLayout.DATE_LINE_FACTOR
        val rightColH = dateLineH * 2f
        val rowH = max(timeLineH * 1.06f, rightColH)
        val bodyH = (bodyMetrics.descent - bodyMetrics.ascent) * lineFactor
        val addressH = (addressMetrics.descent - addressMetrics.ascent) * lineFactor

        val top = bottom - totalH
        var cursor = top

        // 3b) 로고 (v0.7.0, 맨 위). 켰을 때만 그립니다.
        if (showLogo) {
            val dotRadius = logoPaint.textSize * 0.26f
            val dotCx = left + dotRadius
            val centerY = cursor + logoLineH / 2f
            canvas.drawCircle(dotCx, centerY, dotRadius, logoDotPaint)
            val textLeft = left + dotRadius * 2f + logoPaint.textSize * 0.30f
            val baseline = cursor - logoMetrics.ascent
            canvas.drawText(
                ellipsize(LOGO_TEXT, logoPaint, (left + maxTextWidth - textLeft).coerceAtLeast(1f)),
                textLeft,
                baseline,
                logoPaint
            )
            cursor += logoLineH
            val hasBelowLogo = memoLines.isNotEmpty() || showTime || siteLine != null ||
                addressLine != null || coordLine != null
            if (hasBelowLogo) cursor += memoGap
        }

        // 4) 메모 (맨 위). 비어 있으면 그리지 않아 시계 줄이 맨 위/맨 아래가 됩니다.
        for (line in memoLines) {
            canvas.drawText(line, left, cursor - titleMetrics.ascent, memoPaint)
            cursor += memoLineH
        }
        if (memoLines.isNotEmpty()) cursor += memoGap

        // 5) 큰 시계 · 파란 세로바 · 날짜/요일 두 줄 (날짜·시간 토글이 켜졌을 때만)
        if (showTime) {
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
        }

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
            cursor += addressH
        }

        // 8) 좌표 줄 (v0.7.0 — 좌표 토글을 켰을 때만 맨 아래에 한 줄 더)
        if (coordLine != null) {
            canvas.drawText(
                ellipsize(coordLine, addressPaint, maxTextWidth),
                left,
                cursor - addressMetrics.ascent,
                addressPaint
            )
        }
    }


    /**
     * v0.8.0: 현장보드(표 오버레이)입니다. 사진 위쪽 가운데에 반투명 다크 카드 + 얇은 흰 테두리로
     * `현장명 · 위치 · 내용 · 일자` 4줄 표를 그립니다. 값은 [FieldBoard.rows]가 자동으로 채웁니다.
     * 글자 크기는 사진 폭에 비례하고, 사진이 아주 작으면 표 전체를 줄여 사진 밖으로 넘치지 않게 합니다.
     */
    private fun drawFieldBoard(
        canvas: Canvas,
        width: Float,
        height: Float,
        data: WatermarkData,
        language: AppLanguage
    ) {
        val rows = FieldBoard.rows(data, language)
        if (rows.isEmpty()) return
        val boardWidth = width * 0.88f
        val left = (width - boardWidth) / 2f
        val top = height * 0.045f
        val labelColWidth = boardWidth * 0.27f
        val padX = width * 0.022f
        var padY = width * 0.016f

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = width * 0.030f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            color = 0xFF9CC4FF.toInt()
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = width * 0.034f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            color = 0xFFFFFFFF.toInt()
        }

        fun rowHeight(): Float {
            val fm1 = labelPaint.fontMetrics
            val fm2 = valuePaint.fontMetrics
            return max(fm1.descent - fm1.ascent, fm2.descent - fm2.ascent) + padY * 2f
        }

        val maxBoardHeight = height * 0.52f
        val rawHeight = rowHeight() * rows.size
        if (rawHeight > maxBoardHeight && maxBoardHeight > 0f) {
            val f = (maxBoardHeight / rawHeight).coerceIn(0.30f, 1f)
            labelPaint.textSize *= f
            valuePaint.textSize *= f
            padY *= f
        }
        val labelMetrics = labelPaint.fontMetrics
        val valueMetrics = valuePaint.fontMetrics
        val labelHeight = labelMetrics.descent - labelMetrics.ascent
        val valueHeight = valueMetrics.descent - valueMetrics.ascent
        val rowH = max(labelHeight, valueHeight) + padY * 2f
        val totalH = rowH * rows.size
        val radius = width * 0.018f

        val cardRect = RectF(left, top, left + boardWidth, top + totalH)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCC0E1726.toInt()
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x59FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = max(1f, width * 0.0018f)
        }
        canvas.drawRoundRect(cardRect, radius, radius, bgPaint)
        canvas.drawRoundRect(cardRect, radius, radius, borderPaint)

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x40FFFFFF
            strokeWidth = max(1f, width * 0.0012f)
        }
        val colX = left + labelColWidth
        canvas.drawLine(colX, top + padY * 0.4f, colX, top + totalH - padY * 0.4f, dividerPaint)

        val labelMaxWidth = (labelColWidth - padX * 2f).coerceAtLeast(1f)
        val valueMaxWidth = (boardWidth - labelColWidth - padX * 2f).coerceAtLeast(1f)
        for ((index, row) in rows.withIndex()) {
            val rowTop = top + index * rowH
            if (index > 0) {
                canvas.drawLine(
                    left + radius * 0.5f, rowTop, left + boardWidth - radius * 0.5f, rowTop, dividerPaint
                )
            }
            val labelBaseline = rowTop + (rowH - labelHeight) / 2f - labelMetrics.ascent
            canvas.drawText(
                ellipsize(row.label, labelPaint, labelMaxWidth), left + padX, labelBaseline, labelPaint
            )
            val valueBaseline = rowTop + (rowH - valueHeight) / 2f - valueMetrics.ascent
            canvas.drawText(
                ellipsize(row.value, valuePaint, valueMaxWidth), colX + padX, valueBaseline, valuePaint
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
