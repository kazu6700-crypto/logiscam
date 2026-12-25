package com.brinworks.logiscam.util

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import kotlin.math.min

/**
 * 사진 한 장을 A4 한 쪽에 담는 보고서 PDF를 만듭니다. 안드로이드 기본 PdfDocument만 써서
 * 추가 라이브러리도 서버도 없습니다.
 */
object PdfReportWriter {

    const val PAGE_WIDTH = 595
    const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f
    private const val HEADER_HEIGHT = 46f
    private const val CAPTION_LINE_HEIGHT = 15f

    /** 한 쪽에 들어갈 사진과 그 아래 설명 줄입니다. */
    data class Page(val image: Bitmap, val captionLines: List<String>)

    fun write(out: OutputStream, title: String, generatedAt: String, pages: List<Page>) {
        val document = PdfDocument()
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#26324a")
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6b7a90")
            textSize = 10f
        }
        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#26324a")
            textSize = 11f
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#5b7fae") }
        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val total = maxOf(pages.size, 1)
        for (index in 0 until total) {
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()
            val pdfPage = document.startPage(info)
            val canvas = pdfPage.canvas
            canvas.drawColor(Color.WHITE)

            // 머리글: 왼쪽 강조선, 제목, 만든 시각, 쪽 번호
            canvas.drawRect(MARGIN, MARGIN, MARGIN + 4f, MARGIN + 24f, accentPaint)
            canvas.drawText(title, MARGIN + 12f, MARGIN + 17f, headerPaint)
            canvas.drawText(generatedAt, MARGIN + 12f, MARGIN + 34f, metaPaint)
            canvas.drawText("${index + 1} / $total", PAGE_WIDTH - MARGIN - 34f, MARGIN + 17f, metaPaint)
            canvas.drawLine(MARGIN, MARGIN + HEADER_HEIGHT, PAGE_WIDTH - MARGIN, MARGIN + HEADER_HEIGHT, accentPaint)

            val page = pages.getOrNull(index)
            if (page != null) {
                val top = MARGIN + HEADER_HEIGHT + 14f
                val captionHeight = page.captionLines.size * CAPTION_LINE_HEIGHT + 8f
                val bottom = PAGE_HEIGHT - MARGIN - captionHeight
                val availableWidth = PAGE_WIDTH - MARGIN * 2
                val availableHeight = maxOf(1f, bottom - top)
                val image = page.image
                val scale = min(availableWidth / image.width, availableHeight / image.height)
                val drawWidth = image.width * scale
                val drawHeight = image.height * scale
                val left = (PAGE_WIDTH - drawWidth) / 2f
                val dest = RectF(left, top, left + drawWidth, top + drawHeight)
                canvas.drawBitmap(image, null, dest, imagePaint)

                var baseline = top + drawHeight + 16f
                for (line in page.captionLines) {
                    canvas.drawText(line, MARGIN, baseline, captionPaint)
                    baseline += CAPTION_LINE_HEIGHT
                }
            }
            document.finishPage(pdfPage)
        }
        document.writeTo(out)
        document.close()
    }
}
