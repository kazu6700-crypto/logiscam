package com.brinworks.logiscam.core

import java.util.Locale

/**
 * 앱에서 지원하는 표시 언어입니다. (v0.6.4: 중국어 간체 `中文` 추가, v0.6.7: 몽골어 `Монгол` 추가)
 * - [displayName]은 언어 선택 시트에 쓰는 이름(각 언어의 자기 이름)입니다.
 * - [chipLabel]은 상단바 언어 칩에 들어가는 짧은 표기입니다. 좁은 화면(384dp)에서도
 *   제목·화질 칩·오른쪽 아이콘 3개와 겹치지 않도록 영어는 `EN`, 중국어는 `中文`, 몽골어는 `MN`으로 줄입니다.
 */
enum class AppLanguage(val tag: String, val displayName: String, val chipLabel: String) {
    KOREAN("ko", "한국어", "한국어"),
    ENGLISH("en", "English", "EN"),
    /** 중국어 간체(zh-CN, zh-Hans, zh-SG)입니다. 리소스는 values-zh-rCN을 씁니다. */
    CHINESE("zh", "中文 (简体)", "中文"),
    /** v0.6.7: 몽골어(키릴 문자, mn-MN)입니다. 리소스는 values-mn을 씁니다. */
    MONGOLIAN("mn", "Монгол", "MN");

    companion object {
        /** 저장값도 시스템 언어도 지원 목록에 없을 때 쓰는 언어입니다. */
        val DEFAULT = KOREAN

        /**
         * "ko", "ko-KR", "en_US", "zh-CN", "zh-Hans", "zh-SG" 같은 태그를 지원 언어로 바꿉니다. 모르면 null입니다.
         * 중국어는 간체 하나만 지원하므로 지역·문자 표기가 달라도 모두 [CHINESE]로 묶습니다.
         */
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

        /** 한국어 → 영어 → 중국어 → 몽골어 → 한국어 순으로 다음 언어를 돌려줍니다. */
        fun toggle(current: AppLanguage): AppLanguage = entries[(current.ordinal + 1) % entries.size]
    }
}
