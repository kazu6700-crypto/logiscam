package com.brinworks.logiscam.core

import java.util.Locale

/**
 * v0.8.0: 촬영 번호 TTS 안내 문구입니다(순수 계산 — 실제 발음은 [com.brinworks.logiscam.util.FieldTts]).
 *
 * 앱 언어에 맞춰 `촬영 번호 1` / `Photo number 1` / `拍摄编号 1` / `Зураг 1` 처럼 읽습니다.
 * 휴대폰 TTS 엔진이 그 언어를 지원하지 않으면(특히 몽골어) [digits]처럼 숫자만 읽도록 안전하게 대체합니다.
 */
object FieldTtsScript {

    /** TTS 가 읽을 숫자 문자열입니다. 예: 1 → `1` */
    fun digits(number: Int): String = number.coerceIn(1, FieldNaming.MAX_NUMBER).toString()

    /** 앱 언어에 맞는 TTS 로캘입니다. */
    fun localeFor(language: AppLanguage): Locale = when (language) {
        AppLanguage.KOREAN -> Locale.KOREAN
        AppLanguage.ENGLISH -> Locale.ENGLISH
        AppLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE
        AppLanguage.MONGOLIAN -> Locale.forLanguageTag("mn-MN")
    }

    /** TTS 엔진이 언어를 지원할 때 읽을 문구입니다. 예: `촬영 번호 12` */
    fun utterance(number: Int, language: AppLanguage): String {
        val n = digits(number)
        return when (language) {
            AppLanguage.KOREAN -> "촬영 번호 $n"
            AppLanguage.ENGLISH -> "Photo number $n"
            AppLanguage.CHINESE -> "拍摄编号 $n"
            AppLanguage.MONGOLIAN -> "Зураг $n"
        }
    }

    /**
     * TTS 엔진이 앱 언어를 지원하지 않을 때 읽을 문구입니다.
     * 숫자만 읽거나(영어 기본 로캘) 아무것도 읽지 않도록 null 을 돌려줄 수 있습니다.
     * 지금은 숫자만 읽습니다.
     */
    fun fallbackUtterance(number: Int, language: AppLanguage): String? {
        // 지원 언어가 없어도 숫자는 어느 로캘에서나 읽을 수 있어 숫자만 돌려줍니다(언어별 분기는 추후 확장).
        return digits(number).takeIf { language in AppLanguage.entries }
    }
}
