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
 * 사진 한 장을 A4 한 쪽에 담는 현장 보고서 PDF를 만듭니다 (ui_benchmark_v1.md §5.10).
 * 안드로이드 기본 PdfDocument만 써서 추가 라이브러리도 서버도 없습니다.
 *
 * - 제목 22pt Bold + 상단 강조선 2pt #2F6FEB
 * - 메타 줄 9pt 회색: `생성 … · 사진 N장 · LIN CAM v0.4.0`
 * - 사진 아래 설명 줄 5~7줄(각 줄 앞 `01 ·` 번호 줄 복원)
 * - 푸터 8pt 회색: `린캠 · LIN CAM · 1/1`
 */
object PdfReportWriter {

    const val PAGE_WIDTH = 595
    const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f
    private const val HEADER_HEIGHT = 58f
    private const val FOOTER_HEIGHT = 24f
    private const val CAPTION_LINE_HEIGHT = 15f

    /** 한 쪽에 들어갈 사진과 그 아래 설명 줄입니다. */
    data class Page(val image: Bitmap, val captionLines: List<String>)

    /**
     * @param footerFor 쪽 번호와 전체 쪽 수(1부터)를 받아 푸터 문구를 돌려줍니다. 예: `린캠 · LIN CAM · 1/1`
     */
    fun write(
        out: OutputStream,
        title: String,
        generatedAt: String,
        pages: List<Page>,
        footerFor: (page: Int, total: Int) -> String
    ) {
        val document = PdfDocument()
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B1220")
            textSize = 22f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#70839B")
            textSize = 9f
        }
        val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B1220")
            textSize = 11f
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#70839B")
            textSize = 8f
            textAlign = Paint.Align.CENTER
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2F6FEB") }
        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val total = maxOf(pages.size, 1)
        for (index in 0 until total) {
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()
            val pdfPage = document.startPage(info)
            val canvas = pdfPage.canvas
            canvas.drawColor(Color.WHITE)

            // 상단 강조선 2pt + 제목 22pt + 메타 9pt
            canvas.drawRect(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + 2f, accentPaint)
            canvas.drawText(title, MARGIN, MARGIN + 30f, headerPaint)
            canvas.drawText(generatedAt, MARGIN, MARGIN + 46f, metaPaint)

            val footerText = footerFor(index + 1, total)
            canvas.drawText(footerText, PAGE_WIDTH / 2f, PAGE_HEIGHT - MARGIN + 4f, footerPaint)

            val page = pages.getOrNull(index)
            if (page != null) {
                val top = MARGIN + HEADER_HEIGHT + 10f
                val captionHeight = page.captionLines.size * CAPTION_LINE_HEIGHT + 8f
                val bottom = PAGE_HEIGHT - MARGIN - FOOTER_HEIGHT - captionHeight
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
