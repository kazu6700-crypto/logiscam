package com.brinworks.logiscam.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 동영상 저장 규칙입니다. (v0.5.0)
 * - 파일 이름: `LINCAM_yyyyMMdd_HHmmss.mp4` (녹화를 시작한 시각 기준, 로컬 시간대)
 * - 저장 위치: `Movies/LogiScam` (Android 10+ MediaStore.Video, 9 이하 Movies/LogiScam 폴더)
 * - MIME: `video/mp4`
 */
object VideoExportPlan {
    const val ALBUM = "LogiScam"
    const val MIME_TYPE = "video/mp4"
    const val PREFIX = "LINCAM_"
    const val EXTENSION = ".mp4"

    /** MediaStore.Video.Media.RELATIVE_PATH 에 넣는 값입니다. */
    const val RELATIVE_PATH = "Movies/$ALBUM"

    private val stamp: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)

    /** 예: 2026.12.28 10:30:05 → `LINCAM_20261228_103005.mp4` */
    fun fileName(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        PREFIX + stamp.format(Instant.ofEpochMilli(timestampMs).atZone(zone)) + EXTENSION

    /** 저장 위치 표시용 1줄: `Movies/LogiScam` */
    fun locationText(): String = RELATIVE_PATH

    /** 카카오톡 등 공유 문구입니다. 예 `린캠 동영상 · 00:12` / `LIN CAM 视频 · 00:12` / `LIN CAM видео · 00:12` */
    fun shareCaption(durationText: String, language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> "린캠 동영상 · $durationText"
        AppLanguage.ENGLISH -> "LIN CAM video · $durationText"
        AppLanguage.CHINESE -> "LIN CAM 视频 · $durationText"
        AppLanguage.MONGOLIAN -> "LIN CAM видео · $durationText"
    }

    /**
     * 같은 이름의 파일이 이미 있을 때(같은 초에 두 번 녹화 등) 충돌을 피하려고 `_2`, `_3`을 붙입니다.
     * [exists]는 실제 파일 존재 여부를 묻는 함수입니다.
     */
    fun uniqueName(baseName: String, exists: (String) -> Boolean): String {
        if (!exists(baseName)) return baseName
        val stem = baseName.removeSuffix(EXTENSION)
        var index = 2
        while (index < 10_000) {
            val candidate = "${stem}_$index$EXTENSION"
            if (!exists(candidate)) return candidate
            index++
        }
        return baseName
    }
}
