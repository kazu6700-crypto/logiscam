package com.brinworks.logiscam.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** 보고서에 넣을 사진 한 장의 정보입니다. (v0.4.4: GPS 위치 항목 제거) */
data class ExportItem(
    val fileName: String,
    /** 워터마크 사진이면 템플릿, 사진 측정 결과 사진이면 null입니다. */
    val template: WatermarkTemplate?,
    val capturedAtMillis: Long,
    val siteName: String? = null,
    val memo: String? = null,
    /** 촬영 시각의 출처입니다. 모르면 null이며 보고서에는 빈 칸으로 남습니다. */
    val timeSource: TimeSource? = null,
    /** 촬영 결과 시트의 `01 · ` 번호와 같은 사진 번호입니다. */
    val number: Int = 1,
    /** 사진 측정 결과가 있으면 치수·기준물·고지 오차를 함께 싣습니다. */
    val measurement: PhotoMeasurement? = null,
    /** 워터마크 원본 사진을 기기에 함께 보관했는지입니다. */
    val hasOriginal: Boolean = true,
    /** v0.5.2: 촬영 순간의 짧은 주소입니다. 예: 경기도 이천시 백사면 도립리 */
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)

/**
 * PDF·ZIP 보고서의 파일 이름, 압축 항목 이름, 목록 CSV, PDF 설명 줄을 정합니다.
 * 서버 없이 기기 안에서만 만들고, 같은 입력이면 항상 같은 결과가 나옵니다.
 */
object ExportPlan {

    private const val BOM = "\uFEFF"

    /** "20261224_174312" 형식입니다. (파일 이름용, 기계 형식) */
    fun timestamp(millis: Long, zone: ZoneId): String {
        val moment = Instant.ofEpochMilli(millis).atZone(zone)
        return String.format(
            Locale.ROOT, "%04d%02d%02d_%02d%02d%02d",
            moment.year, moment.monthValue, moment.dayOfMonth,
            moment.hour, moment.minute, moment.second
        )
    }

    /** 기계용 ISO 형식입니다. 예: "2026-12-24 17:43:12" */
    fun dateTimeText(millis: Long, zone: ZoneId): String {
        val moment: ZonedDateTime = Instant.ofEpochMilli(millis).atZone(zone)
        return String.format(
            Locale.ROOT, "%04d-%02d-%02d %02d:%02d:%02d",
            moment.year, moment.monthValue, moment.dayOfMonth,
            moment.hour, moment.minute, moment.second
        )
    }

    /**
     * 화면·PDF·CSV에 쓰는 스탬프와 같은 날짜·시간·요일 문구입니다.
     * 예: `2026.12.28 (월) 10:28` / `2026.12.28 (Mon) 10:28` (초 없음, 요일 포함)
     */
    fun displayDateTime(millis: Long, zone: ZoneId, language: AppLanguage): String =
        WatermarkComposer.dateTimeText(millis, zone, language)

    fun zipName(millis: Long, zone: ZoneId): String = "LINCAM_${timestamp(millis, zone)}.zip"

    fun pdfName(millis: Long, zone: ZoneId): String = "LINCAM_${timestamp(millis, zone)}.pdf"

    /** v0.6.5: 촬영 목록 CSV를 따로 저장할 때의 파일 이름입니다. 예: LINCAM_20261231_162000.csv */
    fun csvName(millis: Long, zone: ZoneId): String = "LINCAM_${timestamp(millis, zone)}.csv"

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
     * 보고서·CSV에 남기는 위치 문구입니다. (v0.5.2)
     * 짧은 주소가 있으면 주소, 없으면 위경도 폴백, 둘 다 없으면 빈 칸입니다.
     */
    fun locationText(item: ExportItem, language: AppLanguage): String =
        AddressFormat.locationLine(item.address, item.latitude, item.longitude, language).orEmpty()

    /** PDF 설명 줄의 주소 줄입니다. 주소·좌표가 있으면 `주소 …` / `Address …`, 없으면 null입니다. */
    fun addressLine(item: ExportItem, language: AppLanguage): String? {
        val value = locationText(item, language)
        if (value.isBlank()) return null
        return when (language) {
            AppLanguage.KOREAN -> "주소 $value"
            AppLanguage.ENGLISH -> "Address $value"
            AppLanguage.CHINESE -> "地址 $value"
            AppLanguage.MONGOLIAN -> "Хаяг $value"
        }
    }

    /**
     * PDF 페이지에 사진 아래로 넣는 설명 줄입니다.
     * 첫 줄은 `01 · 입고검수` 꼴의 번호 줄이고, 이어서 촬영 시각(요일 포함)·현장·주소(v0.5.2)·메모·측정값·시간 출처를 적은 뒤
     * 마지막에 원본 사진 보관 여부를 남깁니다. (촬영 시각은 스탬프와 같은 형식)
     */
    fun captionLines(item: ExportItem, zone: ZoneId, language: AppLanguage): List<String> {
        val lines = ArrayList<String>(9)
        lines += String.format(Locale.ROOT, "%02d · %s", item.number, displayTitle(item, language))
        val whenText = displayDateTime(item.capturedAtMillis, zone, language)
        lines += when (language) {
            AppLanguage.KOREAN -> "촬영 시각 $whenText"
            AppLanguage.ENGLISH -> "Captured at $whenText"
            AppLanguage.CHINESE -> "拍摄时间 $whenText"
            AppLanguage.MONGOLIAN -> "Авсан цаг $whenText"
        }
        val site = item.siteName?.trim().orEmpty()
        if (site.isNotEmpty()) {
            lines += when (language) {
                AppLanguage.KOREAN -> "현장 $site"
                AppLanguage.ENGLISH -> "Site $site"
                AppLanguage.CHINESE -> "现场 $site"
                AppLanguage.MONGOLIAN -> "Талбай $site"
            }
        }
        addressLine(item, language)?.let { lines += it }
        val memo = item.memo?.trim().orEmpty()
        if (memo.isNotEmpty()) {
            lines += when (language) {
                AppLanguage.KOREAN -> "메모 $memo"
                AppLanguage.ENGLISH -> "Memo $memo"
                AppLanguage.CHINESE -> "备注 $memo"
                AppLanguage.MONGOLIAN -> "Тэмдэглэл $memo"
            }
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
        hasOriginal -> when (language) {
            AppLanguage.KOREAN -> "원본 사진 함께 보관"
            AppLanguage.ENGLISH -> "Original photo kept"
            AppLanguage.CHINESE -> "原图一并保留"
            AppLanguage.MONGOLIAN -> "Эх зургийг хамт хадгалсан"
        }
        isMeasureShot -> when (language) {
            AppLanguage.KOREAN -> "측정 결과 이미지만 보관"
            AppLanguage.ENGLISH -> "Measured image only"
            AppLanguage.CHINESE -> "仅保留测量结果图"
            AppLanguage.MONGOLIAN -> "Зөвхөн хэмжилтийн үр дүнгийн зураг"
        }
        else -> when (language) {
            AppLanguage.KOREAN -> "워터마크 사본만 보관"
            AppLanguage.ENGLISH -> "Watermarked copy only"
            AppLanguage.CHINESE -> "仅保留水印副本"
            AppLanguage.MONGOLIAN -> "Зөвхөн усан тэмдэгтэй хуулбар"
        }
    }

    /** 시간 출처 한 줄입니다. 출처를 모르면 "시간 출처 미상"으로 남겨 빈칸과 구분합니다. */
    fun timeSourceLine(source: TimeSource?, language: AppLanguage): String {
        val label = source?.label(language) ?: when (language) {
            AppLanguage.KOREAN -> "미상"
            AppLanguage.ENGLISH -> "Unknown"
            AppLanguage.CHINESE -> "未知"
            AppLanguage.MONGOLIAN -> "Тодорхойгүй"
        }
        return when (language) {
            AppLanguage.KOREAN -> "시간 기준 $label"
            AppLanguage.ENGLISH -> "Time source: $label"
            AppLanguage.CHINESE -> "时间基准 $label"
            AppLanguage.MONGOLIAN -> "Цагийн эх сурвалж $label"
        }
    }

    /**
     * 목록 CSV입니다. 엑셀에서 한글이 깨지지 않게 BOM을 앞에 붙입니다.
     * 행 순서는 넘겨받은 [items] 순서 그대로입니다. (v0.4.4: 위도·경도 열 제거, 촬영시각은 스탬프와 같은 형식)
     * v0.5.2: 맨 끝에 `주소`(Address) 열을 더합니다. 주소가 없으면 위경도 폴백, 둘 다 없으면 빈 칸입니다.
     */
    fun manifestCsv(items: List<ExportItem>, zone: ZoneId, language: AppLanguage): String {
        val builder = StringBuilder(BOM)
        builder.append(
            when (language) {
                AppLanguage.KOREAN -> "번호,템플릿,촬영시각,시간 출처,현장명,메모,가로(mm),세로(mm),높이(mm),기준물,오차,주소"
                AppLanguage.ENGLISH -> "No,Template,Captured at,Time source,Site,Memo,Width (mm),Depth (mm),Height (mm),Reference,Tolerance,Address"
                AppLanguage.CHINESE -> "编号,类型,拍摄时间,时间基准,现场名称,备注,宽度(mm),深度(mm),高度(mm),参照物,误差,地址"
                AppLanguage.MONGOLIAN -> "Дугаар,Төрөл,Авсан цаг,Цагийн эх сурвалж,Талбайн нэр,Тэмдэглэл,Өргөн(mm),Гүн(mm),Өндөр(mm),Жишиг,Алдаа,Хаяг"
            }
        )
        builder.append("\r\n")
        items.forEachIndexed { index, item ->
            val cells = listOf(
                (index + 1).toString(),
                displayTitle(item, language),
                displayDateTime(item.capturedAtMillis, zone, language),
                item.timeSource?.label(language).orEmpty(),
                item.siteName.orEmpty().trim(),
                item.memo.orEmpty().trim()
            ) + (item.measurement?.takeIf { it.hasAnyValue }?.csvCells(language) ?: List(5) { "" }) +
                listOf(locationText(item, language))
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
