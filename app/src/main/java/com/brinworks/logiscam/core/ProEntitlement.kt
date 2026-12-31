package com.brinworks.logiscam.core

import android.content.SharedPreferences
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * v0.6.5: PRO(구독형)로 묶는 기능 목록입니다.
 *
 * 무료로 남는 것 — 날짜·시간·주소 스탬프 촬영, 언어 칩(한/영/중), 화질 3단계, 동영상 녹화,
 * 기본 사진 1장 치수 측정, 촬영 결과 시트 열기·방금 찍은 목록 보기·개별 사진 공유.
 * PRO로 묶는 것 — PDF 보고서, ZIP 일괄 저장, CSV 내보내기, 전·후 비교 합성, 자동 폴더 정리.
 */
enum class ProFeature(val requiresPro: Boolean = true) {
    PDF_REPORT,
    ZIP_BUNDLE,
    CSV_EXPORT,
    BEFORE_AFTER,
    AUTO_FOLDER
}

/**
 * v0.6.5: 기능별 PRO 잠금 판정입니다. 화면·테스트가 같은 규칙을 씁니다.
 * 실제 결제 연동(Google Play Billing) 전까지는 [ProEntitlement.isPro] 값만 봅니다.
 */
object ProGate {

    /** 이 상태에서 [feature]를 쓸 수 있는지입니다. */
    fun allows(feature: ProFeature, isPro: Boolean): Boolean = !feature.requiresPro || isPro

    /** 이 상태에서 [feature]가 잠겨 있는지입니다. */
    fun isLocked(feature: ProFeature, isPro: Boolean): Boolean = !allows(feature, isPro)

    /**
     * 쓸 수 있으면 true를 돌려주고, 잠겨 있으면 [onLocked](PRO 안내 시트 열기)를 부른 뒤 false를 돌려줍니다.
     * 버튼 클릭 처리에서 `if (ProGate.guard(...)) 실행()` 꼴로 씁니다.
     */
    inline fun guard(feature: ProFeature, isPro: Boolean, onLocked: () -> Unit): Boolean {
        if (allows(feature, isPro)) return true
        onLocked()
        return false
    }
}

/**
 * v0.6.5: PRO 권한 상태의 추상화입니다.
 * 지금은 [LocalProEntitlement](SharedPreferences + 검수용 미리보기 스위치)만 있고,
 * 나중에 Google Play Billing을 붙일 때 이 인터페이스 구현만 바꿔 끼웁니다.
 */
interface ProEntitlement {
    /** 현재 PRO 권한이 있는지입니다. 기본값은 false(무료)입니다. */
    val isPro: Boolean

    /** PRO 자동 폴더 정리(날짜·현장명 하위 폴더 저장)를 켰는지입니다. PRO일 때만 저장 경로에 쓰입니다. */
    var autoFolderEnabled: Boolean

    /** 검수·실기기 테스트용 PRO 상태 전환입니다(실제 결제가 아닙니다). */
    fun setTestPro(enabled: Boolean)
}

/**
 * v0.6.5: 결제 SDK 없이 SharedPreferences에만 저장하는 로컬 PRO 상태입니다.
 * - `pro_preview`(기본 false) — 더보기·PRO 안내 시트의 "PRO 상태 미리보기" 스위치가 바꿉니다.
 * - `pro_auto_folder`(기본 true) — PRO일 때 날짜·현장명 하위 폴더로 저장할지입니다.
 * 앱을 다시 열어도 유지되지만 결제·계정·서버 호출은 전혀 하지 않습니다.
 */
class LocalProEntitlement(private val prefs: SharedPreferences) : ProEntitlement {

    override val isPro: Boolean
        get() = prefs.getBoolean(PREFS_KEY_PRO, false)

    override var autoFolderEnabled: Boolean
        get() = prefs.getBoolean(PREFS_KEY_AUTO_FOLDER, true)
        set(value) {
            prefs.edit().putBoolean(PREFS_KEY_AUTO_FOLDER, value).apply()
        }

    override fun setTestPro(enabled: Boolean) {
        prefs.edit().putBoolean(PREFS_KEY_PRO, enabled).apply()
    }

    companion object {
        const val PREFS_KEY_PRO = "pro_preview"
        const val PREFS_KEY_AUTO_FOLDER = "pro_auto_folder"
    }
}

/**
 * v0.6.5: 자동 폴더 정리(현장명·날짜별 하위 폴더 저장) 정책입니다.
 *
 * - 무료(FREE): 기존과 같이 `Pictures/LogiScam` 평면 저장입니다.
 * - PRO: `Pictures/LogiScam/{yyyyMMdd}_{현장명}` 하위 폴더에 저장합니다.
 *   현장명이 없거나 정리 뒤 비면 `Pictures/LogiScam/{yyyyMMdd}`입니다.
 * - 폴더 이름에는 경로 구분자(`/`, `\`)·예약 문자(`: * ? " < > |`)·제어 문자를 남기지 않고,
 *   공백은 `_` 하나로 합칩니다. 앞뒤의 `_`·`.`·공백은 지우고 최대 [MAX_SITE_LENGTH]자만 씁니다.
 *   (그래서 `..`, `.` 같은 이름이나 `a/b` 같은 경로가 폴더 이름이 될 수 없습니다.)
 */
object ProFolderPolicy {

    /** 기존 평면 저장 경로(무료와 동일)입니다. */
    const val ALBUM_PATH = "Pictures/LogiScam"

    /** 폴더 이름에 붙이는 현장명 최대 길이(글자 수)입니다. */
    const val MAX_SITE_LENGTH = 24

    private val INVALID_CHARS = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")
    private val SPACE_RUN = Regex("[\\s_]+")

    /** 현장명을 폴더 이름에 안전한 한 토막으로 정리합니다. 비면 빈 문자열입니다. */
    fun sanitizeSite(siteName: String?): String {
        val raw = siteName?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val cleaned = raw
            .replace(INVALID_CHARS, "")
            .replace(SPACE_RUN, "_")
            .trim('_', '.', ' ')
        if (cleaned.isEmpty()) return ""
        return cleaned.take(MAX_SITE_LENGTH).trim('_', '.', ' ')
    }

    /** 촬영 날짜 부분입니다. 예: `20261231` */
    fun datePart(epochMs: Long, zone: ZoneId): String {
        val moment = Instant.ofEpochMilli(epochMs).atZone(zone)
        return String.format(
            Locale.ROOT, "%04d%02d%02d",
            moment.year, moment.monthValue, moment.dayOfMonth
        )
    }

    /** 하위 폴더 이름입니다. 예: `20261231_이천_보세창고_A동`, 현장명이 없으면 `20261231` */
    fun folderName(epochMs: Long, zone: ZoneId, siteName: String?): String {
        val date = datePart(epochMs, zone)
        val site = sanitizeSite(siteName)
        return if (site.isEmpty()) date else "${date}_$site"
    }

    /**
     * `Pictures/LogiScam` 뒤에 붙일 하위 폴더 이름입니다.
     * FREE이거나 자동 폴더 정리를 끈 경우 null(평면 저장)입니다.
     */
    fun subFolder(
        isPro: Boolean,
        epochMs: Long,
        zone: ZoneId,
        siteName: String?,
        autoFolderOn: Boolean = true
    ): String? {
        if (!isPro || !autoFolderOn) return null
        return folderName(epochMs, zone, siteName)
    }

    /** MediaStore RELATIVE_PATH에 넣는 저장 경로입니다. */
    fun relativePath(
        isPro: Boolean,
        epochMs: Long,
        zone: ZoneId,
        siteName: String?,
        autoFolderOn: Boolean = true
    ): String {
        val sub = subFolder(isPro, epochMs, zone, siteName, autoFolderOn) ?: return ALBUM_PATH
        return "$ALBUM_PATH/$sub"
    }
}
