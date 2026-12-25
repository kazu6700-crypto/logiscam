package com.brinworks.logiscam.core

import java.time.ZoneId
import java.util.Locale

/**
 * 날짜(워터마크) 모드에서 한 번 찍은 사진의 기록입니다.
 * 촬영 순간의 템플릿·메모·현장명·시간 기준을 그대로 붙잡아 두고, 세션 동안만 앱 메모리에 보관합니다.
 */
data class SessionShot(
    val id: Int,
    val template: WatermarkTemplate,
    val capturedAtMillis: Long,
    val zone: ZoneId = ZoneId.systemDefault(),
    val siteName: String? = null,
    val memo: String? = null,
    val coordinates: Coordinates? = null,
    val timeSource: TimeSource? = null,
    val wallClockChanged: Boolean = false,
    val deviceClockDisagrees: Boolean = false,
    val hasOriginal: Boolean = true,
    val selected: Boolean = true
) {

    /** 사진에 찍은 워터마크 값입니다. [WatermarkRenderer]·[WatermarkComposer]와 같은 값을 씁니다. */
    fun watermarkData(): WatermarkData = WatermarkData(
        template = template,
        capturedAtMillis = capturedAtMillis,
        zone = zone,
        siteName = siteName,
        memo = memo,
        coordinates = coordinates,
        hasLogo = false,
        timeSource = timeSource,
        wallClockChanged = wallClockChanged,
        deviceClockDisagrees = deviceClockDisagrees
    )

    /** 워터마크 사본 파일 이름입니다. 예: LOGISCAM_0001_stamp.jpg */
    fun stampedName(): String = String.format(Locale.ROOT, "LOGISCAM_%04d_stamp.jpg", id)

    /** 원본 파일 이름입니다. 예: LOGISCAM_0001_original.jpg */
    fun originalName(): String = String.format(Locale.ROOT, "LOGISCAM_%04d_original.jpg", id)

    /** PDF·ZIP 보고서에 넣을 항목입니다. 확장자는 사본 파일 이름에서 가져옵니다. */
    fun exportItem(): ExportItem = ExportItem(
        fileName = stampedName(),
        template = template,
        capturedAtMillis = capturedAtMillis,
        siteName = siteName,
        memo = memo,
        coordinates = coordinates
    )

    /** PDF 한 쪽 사진 아래에 넣는 설명 줄입니다. 첫 줄은 번호·템플릿·촬영 시각입니다. */
    fun captionLines(language: AppLanguage): List<String> {
        val ko = language == AppLanguage.KOREAN
        val out = ArrayList<String>(6)
        out += String.format(
            Locale.ROOT, "%02d · %s · %s",
            id, template.title(language), ExportPlan.dateTimeText(capturedAtMillis, zone)
        )
        siteName?.trim()?.takeIf { it.isNotEmpty() }?.let {
            out += (if (ko) "현장: " else "Site: ") + it
        }
        memo?.trim()?.takeIf { it.isNotEmpty() }?.let {
            out += (if (ko) "메모: " else "Memo: ") + it
        }
        WatermarkComposer.coordinatesLine(coordinates, language)?.let { out += it }
        WatermarkComposer.timeSourceLine(watermarkData(), language)?.let { out += it }
        out += if (hasOriginal) {
            if (ko) "원본 사진 함께 보관" else "Original photo kept"
        } else {
            if (ko) "워터마크 사본만 보관" else "Watermarked copy only"
        }
        return out
    }

    fun withSelected(value: Boolean): SessionShot = copy(selected = value)
}

/**
 * 촬영 세션의 사진 목록입니다. 화면·저장소와 떨어진 순수 Kotlin이라 단위 테스트로 검증합니다.
 * 새로 찍은 사진은 번호가 1씩 늘고, 기본값은 선택 상태입니다. 지운 번호는 다시 쓰지 않습니다.
 */
class ShotSession {

    private val items = ArrayList<SessionShot>()
    private var nextId = 1

    val size: Int get() = items.size
    val isEmpty: Boolean get() = items.isEmpty()
    val selectedCount: Int get() = items.count { it.selected }
    val allSelected: Boolean get() = items.isNotEmpty() && items.all { it.selected }

    fun add(
        template: WatermarkTemplate,
        capturedAtMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        siteName: String? = null,
        memo: String? = null,
        coordinates: Coordinates? = null,
        timeSource: TimeSource? = null,
        wallClockChanged: Boolean = false,
        deviceClockDisagrees: Boolean = false,
        hasOriginal: Boolean = true
    ): SessionShot {
        val shot = SessionShot(
            id = nextId++,
            template = template,
            capturedAtMillis = capturedAtMillis,
            zone = zone,
            siteName = siteName,
            memo = memo,
            coordinates = coordinates,
            timeSource = timeSource,
            wallClockChanged = wallClockChanged,
            deviceClockDisagrees = deviceClockDisagrees,
            hasOriginal = hasOriginal,
            selected = true
        )
        items += shot
        return shot
    }

    /** 촬영 순서대로 전체 목록을 돌려줍니다. */
    fun all(): List<SessionShot> = items.toList()

    /** 내보내기 대상으로 선택된 사진만 촬영 순서대로 돌려줍니다. */
    fun selected(): List<SessionShot> = items.filter { it.selected }

    fun find(id: Int): SessionShot? = items.firstOrNull { it.id == id }

    fun setSelected(id: Int, selected: Boolean): Boolean {
        val index = items.indexOfFirst { it.id == id }
        if (index < 0) return false
        items[index] = items[index].withSelected(selected)
        return true
    }

    fun setAllSelected(selected: Boolean) {
        for (index in items.indices) items[index] = items[index].withSelected(selected)
    }

    /** 하나라도 빠져 있으면 전체 선택, 모두 선택돼 있으면 전체 해제입니다. */
    fun toggleAllSelection(): Boolean {
        val next = !allSelected
        setAllSelected(next)
        return next
    }

    fun remove(id: Int): Boolean = items.removeAll { it.id == id }

    fun clear() = items.clear()
}

/**
 * 세션 사진을 PDF·ZIP·카카오톡 공유로 내보낼 때 쓰는 순수 계획입니다.
 * 파일 이름·ZIP 항목·목록 CSV·공유 문구를 한곳에서 정해 화면과 테스트가 같은 규칙을 씁니다.
 */
object SessionExportPlan {

    fun exportItems(shots: List<SessionShot>): List<ExportItem> = shots.map { it.exportItem() }

    /** ZIP에 넣을 사진 이름입니다. 촬영 순서대로 01_, 02_… 번호를 붙입니다. */
    fun zipPhotoNames(shots: List<SessionShot>, zone: ZoneId): List<String> =
        shots.mapIndexed { index, shot -> ExportPlan.entryName(index + 1, shot.exportItem(), zone) }

    /** ZIP 전체 차례입니다. 사진 다음에 목록 CSV(manifest.csv)가 옵니다. */
    fun zipEntryNames(shots: List<SessionShot>, zone: ZoneId): List<String> =
        zipPhotoNames(shots, zone) + ExportPlan.MANIFEST_NAME

    /** ZIP 안에 넣는 목록 CSV입니다. 엑셀에서 한글이 깨지지 않게 BOM을 앞에 붙입니다. */
    fun manifestCsv(shots: List<SessionShot>, zone: ZoneId, language: AppLanguage): String =
        ExportPlan.manifestCsv(exportItems(shots), zone, language)

    /** 선택한 사진 중 가장 이른 촬영 시각을 파일 이름 기준 시각으로 씁니다. 비어 있으면 null입니다. */
    fun baseTime(shots: List<SessionShot>): Long? = shots.minOfOrNull { it.capturedAtMillis }

    fun zipName(shots: List<SessionShot>, zone: ZoneId): String? =
        baseTime(shots)?.let { ExportPlan.zipName(it, zone) }

    fun pdfName(shots: List<SessionShot>, zone: ZoneId): String? =
        baseTime(shots)?.let { ExportPlan.pdfName(it, zone) }

    fun pdfTitle(language: AppLanguage): String =
        if (language == AppLanguage.KOREAN) "로지스캠 현장 보고서" else "LogiScam field report"

    /** 카카오톡 공유에 붙이는 한 줄 설명입니다. 예: 입고검수 · 2026-12-25 14:35:07 */
    fun shareCaption(shot: SessionShot, language: AppLanguage): String =
        "${shot.template.title(language)} · ${ExportPlan.dateTimeText(shot.capturedAtMillis, shot.zone)}"

    /** 여러 장을 묶어 보낼 때의 설명입니다. */
    fun shareBundleCaption(shots: List<SessionShot>, language: AppLanguage): String {
        val first = shots.firstOrNull()?.let { ExportPlan.dateTimeText(it.capturedAtMillis, it.zone) }.orEmpty()
        return if (language == AppLanguage.KOREAN) {
            "로지스캠 사진 ${shots.size}장 · $first"
        } else {
            "LogiScam · ${shots.size} photos · $first"
        }
    }
}
