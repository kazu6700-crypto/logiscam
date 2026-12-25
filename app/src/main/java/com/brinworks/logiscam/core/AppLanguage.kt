package com.brinworks.logiscam.core

import java.util.Locale

/** 앱에서 지원하는 표시 언어입니다. */
enum class AppLanguage(val tag: String, val displayName: String) {
    KOREAN("ko", "한국어"),
    ENGLISH("en", "English");

    companion object {
        /** 저장값도 시스템 언어도 지원 목록에 없을 때 쓰는 언어입니다. */
        val DEFAULT = KOREAN

        /** "ko", "ko-KR", "en_US" 같은 태그를 지원 언어로 바꿉니다. 모르면 null입니다. */
        fun fromTag(tag: String?): AppLanguage? {
            if (tag.isNullOrBlank()) return null
            val primary = tag.trim().lowercase(Locale.ROOT)
                .substringBefore('-')
                .substringBefore('_')
            return entries.firstOrNull { it.tag == primary }
        }

        /**
         * 사용자가 고른 언어([savedTag]) → 시스템 언어([systemTag]) → [DEFAULT] 순으로 고릅니다.
         * 사용자가 고른 적이 있으면 시스템 언어를 바꿔도 그 언어를 유지합니다.
         */
        fun resolve(savedTag: String?, systemTag: String?): AppLanguage =
            fromTag(savedTag) ?: fromTag(systemTag) ?: DEFAULT

        /** 한국어 ↔ 영어를 번갈아 돌려줍니다. */
        fun toggle(current: AppLanguage): AppLanguage = when (current) {
            KOREAN -> ENGLISH
            ENGLISH -> KOREAN
        }
    }
}
