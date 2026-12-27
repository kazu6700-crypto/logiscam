package com.brinworks.logiscam.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** 보고서에 넣을 사진 한 장의 정보입니다. */
data class ExportItem(
    val fileName: String,
    /** 워터마크 사진이면 템플릿, 사진 측정 결과 사진이면 null입니다. */
    val template: WatermarkTemplate?,
    val capturedAtMillis: Long,
    val siteName: String? = null,
    val memo: String? = null,
    val coordinates: Coordinates? = null,
    /** v0.4.2 위치 줄 값(역지오코딩 주소·좌표 패턴·위치 권한 필요). null 이면 위경도 줄을 씁니다. */
    val locationText: String? = null,
    /** 촬영 시각의 출처입니다. 모르면 null이며 보고서에는 빈 칸으로 남습니다. */
    val timeSource: TimeSource? = null,
    /** 촬영 결과 시트의 `01 · ` 번호와 같은 사진 번호입니다. */
    val number: Int = 1,
    /** 사진 측정 결과가 있으면 치수·기준물·고지 오차를 함께 싣습니다. */
    val measurement: PhotoMeasurement? = null,
    /** 워터마크 원본 사진을 기기에 함께 보관했는지입니다. */
    val hasOriginal: Boolean = true
)

/**
 * PDF·ZIP 보고서의 파일 이름, 압축 항목 이름, 목록 CSV, PDF 설명 줄을 정합니다.
 * 서버 없이 기기 안에서만 만들고, 같은 입력이면 항상 같은 결과가 나옵니다.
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

    /** ZIP 안에 넣을 사진 이름입니다. 예: 01_inbound_check_20261224_174312.jpg, 01_photo_measure_...jpg */
    fun entryName(index: Int, item: ExportItem, zone: ZoneId): String {
        val extension = item.fileName.substringAfterLast('.', "jpg").lowercase(Locale.ROOT)
        val safeExtension = if (extension.matches(Regex("[a-z0-9]{1,5}"))) extension else "jpg"
        return String.format(
            Locale.ROOT, "%02d_%s_%s.%s",
            index, kindId(item), timestamp(item.capturedAtMillis, zone), safeExtension
        )
    }

    /** ZIP 항목 이름에 쓰는 사진 종류 id입니다. */
    fun kindId(item: ExportItem): String = when {
        item.measurement != null -> PhotoMeasurement.KIND_ID
        else -> item.template?.id ?: "shot"
    }

    /** 보고서·CSV에 쓰는 사진 종류 제목입니다. 예: 입고검수, 사진 측정 */
    fun displayTitle(item: ExportItem, language: AppLanguage): String = when {
        item.measurement != null -> PhotoMeasurement.measureTitle(language)
        else -> item.template?.title(language) ?: ""
    }

    /** ZIP에 넣을 목록 파일 이름입니다. */
    const val MANIFEST_NAME = "manifest.csv"

    /**
     * PDF 페이지에 사진 아래로 넣는 설명 줄입니다.
     * 첫 줄은 `01 · 입고검수` 꼴의 번호 줄이고, 이어서 촬영 시각·현장·메모·위치·측정값·시간 출처를 적은 뒤
     * 마지막에 원본 사진 보관 여부를 남깁니다.
     */
    fun captionLines(item: ExportItem, zone: ZoneId, language: AppLanguage): List<String> {
        val lines = ArrayList<String>(10)
        lines += String.format(Locale.ROOT, "%02d · %s", item.number, displayTitle(item, language))
        lines += when (language) {
            AppLanguage.KOREAN -> "촬영 시각 ${dateTimeText(item.capturedAtMillis, zone)}"
            AppLanguage.ENGLISH -> "Captured at ${dateTimeText(item.capturedAtMillis, zone)}"
        }
        val site = item.siteName?.trim().orEmpty()
        if (site.isNotEmpty()) {
            lines += when (language) {
                AppLanguage.KOREAN -> "현장 $site"
                AppLanguage.ENGLISH -> "Site $site"
            }
        }
        val memo = item.memo?.trim().orEmpty()
        if (memo.isNotEmpty()) {
            lines += when (language) {
                AppLanguage.KOREAN -> "메모 $memo"
                AppLanguage.ENGLISH -> "Memo $memo"
            }
        }
        val location = item.locationText?.trim().orEmpty()
        if (location.isNotEmpty()) {
            lines += when (language) {
                AppLanguage.KOREAN -> "위치 $location"
                AppLanguage.ENGLISH -> "Location $location"
            }
        } else {
            WatermarkComposer.coordinatesLine(item.coordinates, language)?.let { lines += it }
        }
        item.measurement?.let { measurement ->
            if (measurement.hasAnyValue) lines += measurement.captionLines(language)
        }
        lines += timeSourceLine(item.timeSource, language)
        lines += originalLine(item.hasOriginal, item.measurement != null, language)
        return lines
    }

    /** PDF 마지막 줄에 남기는 원본 보관 안내입니다. */
    fun originalLine(hasOriginal: Boolean, isMeasureShot: Boolean, language: AppLanguage): String = when {
        hasOriginal -> if (language == AppLanguage.KOREAN) "원본 사진 함께 보관" else "Original photo kept"
        isMeasureShot -> if (language == AppLanguage.KOREAN) "측정 결과 이미지만 보관" else "Measured image only"
        else -> if (language == AppLanguage.KOREAN) "워터마크 사본만 보관" else "Watermarked copy only"
    }

    /** 시간 출처 한 줄입니다. 출처를 모르면 "시간 출처 미상"으로 남겨 빈칸과 구분합니다. */
    fun timeSourceLine(source: TimeSource?, language: AppLanguage): String {
        val label = source?.label(language) ?: when (language) {
            AppLanguage.KOREAN -> "미상"
            AppLanguage.ENGLISH -> "Unknown"
        }
        return when (language) {
            AppLanguage.KOREAN -> "시간 기준 $label"
            AppLanguage.ENGLISH -> "Time source: $label"
        }
    }

    /**
     * 목록 CSV입니다. 엑셀에서 한글이 깨지지 않게 BOM을 앞에 붙입니다.
     * 행 순서는 넘겨받은 [items] 순서 그대로입니다.
     */
    fun manifestCsv(items: List<ExportItem>, zone: ZoneId, language: AppLanguage): String {
        val builder = StringBuilder(BOM)
        builder.append(
            when (language) {
                AppLanguage.KOREAN -> "번호,템플릿,촬영시각,시간 출처,현장명,메모,위도,경도,가로(mm),세로(mm),높이(mm),기준물,오차"
                AppLanguage.ENGLISH -> "No,Template,Captured at,Time source,Site,Memo,Latitude,Longitude,Width (mm),Depth (mm),Height (mm),Reference,Tolerance"
            }
        )
        builder.append("\r\n")
        items.forEachIndexed { index, item ->
            val coords = item.coordinates
            val hasCoords = coords != null && coords.isValid && !coords.isNullIsland
            val cells = listOf(
                (index + 1).toString(),
                displayTitle(item, language),
                dateTimeText(item.capturedAtMillis, zone),
                item.timeSource?.label(language).orEmpty(),
                item.siteName.orEmpty().trim(),
                item.memo.orEmpty().trim(),
                if (hasCoords) String.format(Locale.ROOT, "%.5f", coords!!.latitude) else "",
                if (hasCoords) String.format(Locale.ROOT, "%.5f", coords!!.longitude) else ""
            ) + (item.measurement?.takeIf { it.hasAnyValue }?.csvCells(language) ?: List(5) { "" })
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
