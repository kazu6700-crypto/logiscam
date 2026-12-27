package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.TimeTrust
import com.brinworks.logiscam.core.WatermarkComposer
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.core.WatermarkLayout
import kotlin.math.max

/**
 * 현장 워터마크를 사진 왼쪽 아래에 "인쇄된 글자"로 그립니다 (ui_benchmark_v1.md §5.9).
 *
 * - 배경 박스·테두리·스크림 없음. 박스 대신 모든 글자에 약한 그림자(0 1px 3px #66000000)를 넣습니다.
 * - 왼쪽에 파란 세로바(폭 0.37% W, 1080px 사진에서 4px) 하나, 그 오른쪽에 글자 블록.
 * - 크기는 전부 사진 폭 W에 비례합니다: 시각 5.2% W Bold, 날짜 2.6% W Medium, 라벨 2.4% W Bold,
 *   현장·메모 2.5% W Regular, 시간 신뢰 줄 2.2% W Medium(색은 신뢰 등급).
 * - 위치: 좌측 3.5% W, 하단 3.5% H, 최대 폭 62% W. 현장·메모는 각 1줄(넘치면 …).
 *
 * [render]는 비트맵에 굽고, [draw]는 뷰파인더 미리보기(WatermarkPreviewView)가 그대로 호출해 WYSIWYG 로 보여 줍니다.
 */
object WatermarkRenderer {

    // 비율 토큰은 core/WatermarkLayout에 있고 단위 테스트로 검증합니다.

    private const val COLOR_TITLE = 0xFF8CB8FF.toInt()
    private const val COLOR_TIME = 0xFFFFFFFF.toInt()
    private const val COLOR_BODY = 0xFFE8EEF7.toInt()
    private const val COLOR_BAR = 0xFF4D9BFF.toInt()
    private const val COLOR_OK = 0xFF3DDC97.toInt()
    private const val COLOR_WARN = 0xFFFFB547.toInt()
    private const val COLOR_DANGER = 0xFFFF6B6B.toInt()
    private const val SHADOW = 0x66000000

    /** 시간 신뢰 등급의 색입니다(검증 #3DDC97 / 미검증 #FFB547 / 시계 변경 #FF6B6B). */
    fun trustColor(trust: TimeTrust): Int = when (trust) {
        TimeTrust.VERIFIED -> COLOR_OK
        TimeTrust.UNVERIFIED -> COLOR_WARN
        TimeTrust.WARNING -> COLOR_DANGER
    }

    fun render(
        source: Bitmap,
        data: WatermarkData,
        language: AppLanguage,
        logo: Bitmap? = null,
        scale: Float = 1f
    ): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        draw(canvas, output.width.toFloat(), output.height.toFloat(), data, language, logo, scale)
        return output
    }

    /** [width]×[height] 캔버스(사진 또는 미리보기)에 워터마크를 그립니다. */
    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        data: WatermarkData,
        language: AppLanguage,
        logo: Bitmap? = null,
        scale: Float = 1f
    ) {
        if (width <= 0f || height <= 0f) return
        val s = scale.coerceIn(0.7f, 1.8f)
        val left = WatermarkLayout.marginX(width)
        val bottom = height - WatermarkLayout.marginY(height)
        val barWidth = WatermarkLayout.barWidth(width, s)
        val gap = width * WatermarkLayout.GAP_RATIO * s
        val textLeft = left + barWidth + gap
        val maxTextWidth = WatermarkLayout.maxTextWidth(width, s)

        val shadowRadius = max(2f, width * 0.0028f * s)
        val shadowDy = max(1f, width * 0.00093f * s)

        fun paint(size: Float, typeface: Typeface, color: Int): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.typeface = typeface
            this.color = color
            letterSpacing = 0f
            setShadowLayer(shadowRadius, 0f, shadowDy, SHADOW)
        }

        val titlePaint = paint(WatermarkLayout.titleSize(width, s), Typeface.create("sans-serif", Typeface.BOLD), COLOR_TITLE)
        val timePaint = paint(WatermarkLayout.timeSize(width, s), Typeface.create(Typeface.MONOSPACE, Typeface.BOLD), COLOR_TIME)
        val datePaint = paint(WatermarkLayout.dateSize(width, s), Typeface.create("sans-serif-medium", Typeface.NORMAL), COLOR_TIME)
        val bodyPaint = paint(WatermarkLayout.bodySize(width, s), Typeface.create("sans-serif", Typeface.NORMAL), COLOR_BODY)
        val trustPaint = paint(WatermarkLayout.trustSize(width, s), Typeface.create("sans-serif-medium", Typeface.NORMAL), COLOR_BODY)

        val title = data.template.title(language)
        val timeText = WatermarkComposer.timeText(data.capturedAtMillis, data.zone, data.template.showsSeconds)
        val dateText = WatermarkComposer.dateText(data.capturedAtMillis, data.zone)
        val siteLine = WatermarkComposer.siteLine(data, language)
        val memoLine = WatermarkComposer.memoLine(data, language)
        // v0.4.2: 위치 줄은 짧은 주소(경기 이천시 백사면) 우선, 없으면 좌표 → 위치 권한 필요/확인 중 순서입니다.
        val locationLine = WatermarkComposer.locationLine(data, language)
        val trustLine = WatermarkComposer.trustLine(data, language)

        // 글자 줄 간격(줄 높이 = 글자 높이 × 1.22)
        val lineFactor = WatermarkLayout.LINE_FACTOR
        val titleMetrics = titlePaint.fontMetrics
        val timeMetrics = timePaint.fontMetrics
        val dateMetrics = datePaint.fontMetrics
        val bodyMetrics = bodyPaint.fontMetrics
        val trustMetrics = trustPaint.fontMetrics

        val titleH = (titleMetrics.descent - titleMetrics.ascent) * lineFactor
        val timeH = (timeMetrics.descent - timeMetrics.ascent) * lineFactor
        val bodyH = (bodyMetrics.descent - bodyMetrics.ascent) * lineFactor
        val trustH = (trustMetrics.descent - trustMetrics.ascent) * lineFactor

        // 아래에서 위로 쌓아 블록의 맨 윗선(top)을 구합니다.
        val bodyLines = ArrayList<String>()
        siteLine?.let { bodyLines += it }
        memoLine?.let { bodyLines += it }
        locationLine?.let { bodyLines += it }
        val blockHeight =
            titleH + timeH + bodyH * bodyLines.size + (if (trustLine != null) trustH else 0f)
        val top = bottom - blockHeight

        // 왼쪽 세로바: 글자 블록 높이만큼, 색 #4D9BFF, 모서리 2px
        val barRadius = max(1f, width * 0.0018f * s)
        canvas.drawRoundRect(
            RectF(left, top, left + barWidth, bottom),
            barRadius, barRadius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BAR }
        )

        // 위에서 아래로 줄을 쌓습니다(cursor는 각 줄 칸의 윗선).
        var cursor = top

        // 1) 템플릿 라벨
        canvas.drawText(ellipsize(title, titlePaint, maxTextWidth), textLeft, cursor - titleMetrics.ascent, titlePaint)
        cursor += titleH

        // 2) 시각 + (같은 줄 오른쪽에) 날짜 — 아래선 맞춤
        val timeBaseline = cursor - timeMetrics.ascent
        val timeShown = ellipsize(timeText, timePaint, maxTextWidth)
        canvas.drawText(timeShown, textLeft, timeBaseline, timePaint)
        val timeWidth = timePaint.measureText(timeShown)
        val dateGap = width * WatermarkLayout.DATE_GAP_RATIO * s
        val dateBaseline = (timeBaseline + timeMetrics.descent) - dateMetrics.descent
        val dateLeft = textLeft + timeWidth + dateGap
        val dateAvailable = (textLeft + maxTextWidth - dateLeft).coerceAtLeast(0f)
        if (dateAvailable > datePaint.textSize) {
            canvas.drawText(ellipsize(dateText, datePaint, dateAvailable), dateLeft, dateBaseline, datePaint)
        }
        cursor += timeH

        // 3) 현장·메모·위치
        for (line in bodyLines) {
            canvas.drawText(ellipsize(line, bodyPaint, maxTextWidth), textLeft, cursor - bodyMetrics.ascent, bodyPaint)
            cursor += bodyH
        }

        // 4) 시간 신뢰 줄 (색으로 등급 구분)
        if (trustLine != null) {
            trustPaint.color = trustColor(trustLine.trust)
            canvas.drawText(ellipsize(trustLine.text, trustPaint, maxTextWidth), textLeft, cursor - trustMetrics.ascent, trustPaint)
        }

        // 로고 자리는 기존 시그니처 호환용으로 남겨 둡니다(현재 화면에서는 쓰지 않음).
        if (logo != null) {
            val size = titlePaint.textSize * 1.4f
            canvas.drawBitmap(logo, null, RectF(left, top - size - gap * 0.4f, left + size, top - gap * 0.4f), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
    }

    private fun ellipsize(text: String, paint: TextPaint, maxWidth: Float): String {
        if (maxWidth <= 0f) return text
        return TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
    }
}
