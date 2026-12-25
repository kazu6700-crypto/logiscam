package com.brinworks.logiscam.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** 보고서에 넣을 사진 한 장의 정보입니다. */
data class ExportItem(
    val fileName: String,
    val template: WatermarkTemplate,
    val capturedAtMillis: Long,
    val siteName: String? = null,
    val memo: String? = null,
    val coordinates: Coordinates? = null
)

/**
 * PDF·ZIP 보고서의 파일 이름, 압축 항목 이름, 목록 CSV를 정합니다.
 * 서버 없이 기기 안에서만 만들고, 같은 입력이면 항상 같은 이름이 나옵니다.
 */
object ExportPlan {

    private const val BOM = "\uFEFF"

    /** "20261224_174312" 형식입니다. */
    fun timestamp(millis: Long, zone: ZoneId): String {
        val moment = Instant.ofEpochMilli(millis).atZone(zone)
        return String.format(
            Locale.ROOT, "%04d%02d%02d_%02d%02d%02d",
            moment.year, moment.monthValue, moment.dayOfMonth,
            moment.hour, moment.minute, moment.second
        )
    }

    /** "2026-12-24 17:43:12" 형식입니다. */
    fun dateTimeText(millis: Long, zone: ZoneId): String {
        val moment: ZonedDateTime = Instant.ofEpochMilli(millis).atZone(zone)
        return String.format(
            Locale.ROOT, "%04d-%02d-%02d %02d:%02d:%02d",
            moment.year, moment.monthValue, moment.dayOfMonth,
            moment.hour, moment.minute, moment.second
        )
    }

    fun zipName(millis: Long, zone: ZoneId): String = "LINCAM_${timestamp(millis, zone)}.zip"

    fun pdfName(millis: Long, zone: ZoneId): String = "LINCAM_${timestamp(millis, zone)}.pdf"

    /** ZIP 안에 넣을 사진 이름입니다. 예: 01_inbound_check_20261224_174312.jpg */
    fun entryName(index: Int, item: ExportItem, zone: ZoneId): String {
        val extension = item.fileName.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
        val safeExtension = if (extension.matches(Regex("[a-z0-9]{1,5}"))) extension else "jpg"
        return String.format(
            Locale.ROOT, "%02d_%s_%s.%s",
            index, item.template.id, timestamp(item.capturedAtMillis, zone), safeExtension
        )
    }

    /** ZIP에 넣을 목록 파일 이름입니다. */
    const val MANIFEST_NAME = "manifest.csv"

    /**
     * 목록 CSV입니다. 엑셀에서 한글이 깨지지 않게 BOM을 앞에 붙입니다.
     * 행 순서는 넘겨받은 [items] 순서 그대로입니다.
     */
    fun manifestCsv(items: List<ExportItem>, zone: ZoneId, language: AppLanguage): String {
        val builder = StringBuilder(BOM)
        builder.append(
            when (language) {
                AppLanguage.KOREAN -> "번호,템플릿,촬영시각,현장명,메모,위도,경도"
                AppLanguage.ENGLISH -> "No,Template,Captured at,Site,Memo,Latitude,Longitude"
            }
        )
        builder.append("\r\n")
        items.forEachIndexed { index, item ->
            val coords = item.coordinates
            val hasCoords = coords != null && coords.isValid && !coords.isNullIsland
            val cells = listOf(
                (index + 1).toString(),
                item.template.title(language),
                dateTimeText(item.capturedAtMillis, zone),
                item.siteName.orEmpty().trim(),
                item.memo.orEmpty().trim(),
                if (hasCoords) String.format(Locale.ROOT, "%.5f", coords!!.latitude) else "",
                if (hasCoords) String.format(Locale.ROOT, "%.5f", coords!!.longitude) else ""
            )
            builder.append(cells.joinToString(",") { csvCell(it) })
            builder.append("\r\n")
        }
        return builder.toString()
    }

    /** 쉼표·따옴표·줄바꿈이 들어 있으면 큰따옴표로 감싸고 따옴표를 두 번씩 씁니다. */
    fun csvCell(value: String): String {
        val needsQuote = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuote) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }
}
