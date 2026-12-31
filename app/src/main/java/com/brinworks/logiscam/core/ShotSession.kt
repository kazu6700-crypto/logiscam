package com.brinworks.logiscam.core

import java.time.ZoneId
import java.util.Locale

/**
 * 한 번 찍은 사진의 기록입니다.
 * 워터마크 사진이면 촬영 순간의 템플릿·메모·현장명·시간 기준을, 사진 측정 결과 사진이면
 * 치수·기준물·고지 오차([measurement])를 그대로 붙잡아 두고 세션 동안만 앱 메모리에 보관합니다.
 */
data class SessionShot(
    val id: Int,
    /** 워터마크 사진이면 템플릿, 사진 측정 결과 사진이면 null입니다. */
    val template: WatermarkTemplate?,
    val capturedAtMillis: Long,
    val zone: ZoneId = ZoneId.systemDefault(),
    val siteName: String? = null,
    val memo: String? = null,
    /** 찍을 때 고른 스탬프 글자 크기 단계입니다. (v0.4.4) */
    val stampSize: StampSize = StampSize.DEFAULT,
    val timeSource: ClockSource? = null,
    val wallClockChanged: Boolean = false,
    val deviceClockDisagrees: Boolean = false,
    val hasOriginal: Boolean = true,
    /** 사진 측정 결과가 있으면 치수·기준물·고지 오차입니다. */
    val measurement: PhotoMeasurement? = null,
    val selected: Boolean = true,
    /** v0.5.2: 촬영 순간의 짧은 주소입니다. 예: 경기도 이천시 백사면 도립리 */
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
) {

    val isMeasureShot: Boolean get() = measurement != null

    /** 시트·보고서에 쓰는 사진 종류 제목입니다. 측정 사진은 `사진 측정`입니다. */
    fun title(language: AppLanguage): String = when {
        measurement != null -> PhotoMeasurement.measureTitle(language)
        else -> template?.title(language) ?: ""
    }

    /** 사진에 찍은 워터마크 값입니다. [WatermarkRenderer]·[WatermarkComposer]와 같은 값을 씁니다. */
    fun watermarkData(): WatermarkData = WatermarkData(
        template = template ?: WatermarkTemplate.INBOUND_CHECK,
        capturedAtMillis = capturedAtMillis,
        zone = zone,
        siteName = siteName,
        memo = memo,
        hasLogo = false,
        timeSource = timeSource,
        wallClockChanged = wallClockChanged,
        deviceClockDisagrees = deviceClockDisagrees,
        stampSize = stampSize,
        address = address,
        latitude = latitude,
        longitude = longitude
    )

    /** 워터마크 사본 파일 이름입니다. 예: LOGISCAM_0001_stamp.jpg (측정 결과는 LINCAM_0002_measure.jpg) */
    fun stampedName(): String = if (isMeasureShot) {
        String.format(Locale.ROOT, "LINCAM_%04d_measure.jpg", id)
    } else {
        String.format(Locale.ROOT, "LOGISCAM_%04d_stamp.jpg", id)
    }

    /** 원본 파일 이름입니다. 예: LOGISCAM_0001_original.jpg */
    fun originalName(): String = String.format(Locale.ROOT, "LOGISCAM_%04d_original.jpg", id)

    /**
     * PDF·ZIP 보고서에 넣을 항목입니다. 확장자는 사본 파일 이름에서 가져옵니다.
     * 시간 출처는 화면의 신뢰 3색과 같은 3단계([TimeSource])로 매핑해 싣습니다.
     */
    fun exportItem(): ExportItem = ExportItem(
        fileName = stampedName(),
        template = template,
        capturedAtMillis = capturedAtMillis,
        siteName = siteName,
        memo = memo,
        timeSource = TimeTrust.reportSource(timeSource, wallClockChanged, deviceClockDisagrees),
        number = id,
        measurement = measurement,
        hasOriginal = hasOriginal,
        address = address,
        latitude = latitude,
        longitude = longitude
    )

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
        template: WatermarkTemplate?,
        capturedAtMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        siteName: String? = null,
        memo: String? = null,
        stampSize: StampSize = StampSize.DEFAULT,
        timeSource: ClockSource? = null,
        wallClockChanged: Boolean = false,
        deviceClockDisagrees: Boolean = false,
        hasOriginal: Boolean = true,
        measurement: PhotoMeasurement? = null,
        address: String? = null,
        latitude: Double? = null,
        longitude: Double? = null
    ): SessionShot {
        val shot = SessionShot(
            id = nextId++,
            template = template,
            capturedAtMillis = capturedAtMillis,
            zone = zone,
            siteName = siteName,
            memo = memo,
            stampSize = stampSize,
            timeSource = timeSource,
            wallClockChanged = wallClockChanged,
            deviceClockDisagrees = deviceClockDisagrees,
            hasOriginal = hasOriginal,
            measurement = measurement,
            selected = true,
            address = address,
            latitude = latitude,
            longitude = longitude
        )
        items += shot
        return shot
    }

    /** 사진 측정 화면에서 저장한 치수·기준물·고지 오차를 사진 기록으로 추가합니다. */
    fun addMeasure(
        capturedAtMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        measurement: PhotoMeasurement,
        siteName: String? = null,
        memo: String? = null,
        timeSource: ClockSource? = null,
        wallClockChanged: Boolean = false,
        deviceClockDisagrees: Boolean = false,
        hasOriginal: Boolean = false,
        address: String? = null,
        latitude: Double? = null,
        longitude: Double? = null
    ): SessionShot = add(
        template = null,
        capturedAtMillis = capturedAtMillis,
        zone = zone,
        siteName = siteName,
        memo = memo,
        timeSource = timeSource,
        wallClockChanged = wallClockChanged,
        deviceClockDisagrees = deviceClockDisagrees,
        hasOriginal = hasOriginal,
        measurement = measurement,
        address = address,
        latitude = latitude,
        longitude = longitude
    )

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

    /**
     * 현재 묶음(촬영 목록)을 통째로 비웁니다. (v0.5.2 `목록 초기화`)
     * 번호는 재사용하지 않으므로(다음에 찍는 사진은 이어지는 번호) 기기에 이미 저장된 파일과 섞이지 않습니다.
     * 이 목록은 앱 메모리 안에만 있어서 기기 갤러리(Pictures/LogiScam)의 사진 파일은 건드리지 않습니다.
     */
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

    /**
     * PDF 보고서 제목입니다. 앱 이름은 화면에서 strings.xml의 app_name을 넘겨받아 씁니다(이름 변경 시 한 곳만 고침).
     */
    fun pdfTitle(language: AppLanguage, appName: String): String = when (language) {
        AppLanguage.KOREAN -> "$appName 현장 보고서"
        AppLanguage.ENGLISH -> "$appName field report"
        AppLanguage.CHINESE -> "$appName 现场报告"
        AppLanguage.MONGOLIAN -> "$appName талбайн тайлан"
    }

    /** 카카오톡 공유에 붙이는 한 줄 설명입니다. 예: 입고검수 · 2026.12.25 (금) 14:35 · 경기도 이천시 백사면 도립리 */
    fun shareCaption(shot: SessionShot, language: AppLanguage): String {
        val base = "${shot.title(language)} · ${ExportPlan.displayDateTime(shot.capturedAtMillis, shot.zone, language)}"
        val place = AddressFormat.locationLine(shot.address, shot.latitude, shot.longitude, language)
        return if (place != null) "$base · $place" else base
    }

    /** 여러 장을 묶어 보낼 때의 설명입니다. 앱 이름은 strings.xml의 app_name을 넘겨받아 씁니다. */
    fun shareBundleCaption(shots: List<SessionShot>, language: AppLanguage, appName: String): String {
        val first = shots.firstOrNull()?.let {
            ExportPlan.displayDateTime(it.capturedAtMillis, it.zone, language)
        }.orEmpty()
        return when (language) {
            AppLanguage.KOREAN -> "$appName 사진 ${shots.size}장 · $first"
            AppLanguage.ENGLISH -> "$appName · ${shots.size} photos · $first"
            AppLanguage.CHINESE -> "$appName 照片 ${shots.size}张 · $first"
            AppLanguage.MONGOLIAN -> "$appName · ${shots.size} зураг · $first"
        }
    }
}
