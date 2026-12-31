package com.brinworks.logiscam.core

import java.time.ZoneId

/**
 * 작업 전/후 비교 사진 한 장을 만드는 순수 계획입니다.
 * 선택한 사진이 2장 이상이면 촬영 순서대로 첫 장을 '전', 마지막 장을 '후'로 씁니다.
 */
object BeforeAfterPlan {

    data class Pairing(val before: SessionShot, val after: SessionShot)

    fun pick(shots: List<SessionShot>): Pairing? {
        if (shots.size < 2) return null
        return Pairing(shots.first(), shots.last())
    }

    /** 저장 파일 이름입니다. 예: LOGISCAM_BEFORE_AFTER_20261225_143507.jpg */
    fun fileName(pairing: Pairing, zone: ZoneId = ZoneId.systemDefault()): String =
        "LOGISCAM_BEFORE_AFTER_${ExportPlan.timestamp(pairing.before.capturedAtMillis, zone)}.jpg"

    /**
     * 전/후 비교 제목입니다. 앱 이름은 화면에서 strings.xml의 app_name을 넘겨받아 씁니다(이름 변경 시 한 곳만 고침).
     */
    fun title(language: AppLanguage, appName: String): String = when (language) {
        AppLanguage.KOREAN -> "$appName 전/후 비교"
        AppLanguage.ENGLISH -> "$appName Before / After"
        AppLanguage.CHINESE -> "$appName 前后对比"
        AppLanguage.MONGOLIAN -> "$appName Өмнө / дараа"
    }

    fun labels(language: AppLanguage): Pair<String, String> = when (language) {
        AppLanguage.KOREAN -> "전" to "후"
        AppLanguage.ENGLISH -> "Before" to "After"
        AppLanguage.CHINESE -> "前" to "后"
        AppLanguage.MONGOLIAN -> "Өмнө" to "Дараа"
    }

    /** 비교 사진 아래에 찍는 설명 줄입니다. 예: 전 14:35 (입고검수) → 후 14:36 (작업완료). v0.4.4부터 초 없음. */
    fun caption(pairing: Pairing, language: AppLanguage): String {
        val beforeTime = WatermarkComposer.timeText(pairing.before.capturedAtMillis, pairing.before.zone)
        val afterTime = WatermarkComposer.timeText(pairing.after.capturedAtMillis, pairing.after.zone)
        val beforeTitle = pairing.before.title(language)
        val afterTitle = pairing.after.title(language)
        return when (language) {
            AppLanguage.KOREAN -> "전 $beforeTime ($beforeTitle) → 후 $afterTime ($afterTitle)"
            AppLanguage.ENGLISH -> "Before $beforeTime ($beforeTitle) → After $afterTime ($afterTitle)"
            AppLanguage.CHINESE -> "前 $beforeTime ($beforeTitle) → 后 $afterTime ($afterTitle)"
            AppLanguage.MONGOLIAN -> "Өмнө $beforeTime ($beforeTitle) → Дараа $afterTime ($afterTitle)"
        }
    }
}
