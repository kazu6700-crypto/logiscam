package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguageTest {

    @Test
    fun fromTag_acceptsRegionAndScriptSuffixes() {
        assertEquals(AppLanguage.KOREAN, AppLanguage.fromTag("ko"))
        assertEquals(AppLanguage.KOREAN, AppLanguage.fromTag("ko-KR"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en_US"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag(" EN-gb "))
    }

    @Test
    fun fromTag_mapsSimplifiedChineseTagsToChinese() {
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh-CN"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh_CN"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh-Hans"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh-Hans-CN"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag("zh-SG"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.fromTag(" ZH "))
    }

    @Test
    fun fromTag_unknownOrBlankReturnsNull() {
        assertNull(AppLanguage.fromTag(null))
        assertNull(AppLanguage.fromTag(""))
        assertNull(AppLanguage.fromTag("   "))
        assertNull(AppLanguage.fromTag("fr"))
        assertNull(AppLanguage.fromTag("ja-JP"))
        assertNull(AppLanguage.fromTag("zt"))
    }

    @Test
    fun resolve_savedChoiceWinsOverSystemLanguage() {
        assertEquals(AppLanguage.KOREAN, AppLanguage.resolve("ko", "en-US"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolve("en", "ko-KR"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.resolve("zh", "ko-KR"))
    }

    @Test
    fun resolve_fallsBackToSystemThenDefault() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolve(null, "en-GB"))
        assertEquals(AppLanguage.CHINESE, AppLanguage.resolve(null, "zh-CN"))
        assertEquals(AppLanguage.DEFAULT, AppLanguage.resolve(null, "fr-FR"))
        assertEquals(AppLanguage.DEFAULT, AppLanguage.resolve("de", "fr-FR"))
        assertEquals(AppLanguage.DEFAULT, AppLanguage.resolve(null, null))
    }

    @Test
    fun toggle_cyclesKoreanEnglishAndChinese() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.toggle(AppLanguage.KOREAN))
        assertEquals(AppLanguage.CHINESE, AppLanguage.toggle(AppLanguage.ENGLISH))
        assertEquals(AppLanguage.KOREAN, AppLanguage.toggle(AppLanguage.CHINESE))
    }

    @Test
    fun tagsNamesAndChipLabelsAreStable() {
        assertEquals("ko", AppLanguage.KOREAN.tag)
        assertEquals("en", AppLanguage.ENGLISH.tag)
        assertEquals("zh", AppLanguage.CHINESE.tag)
        assertEquals("한국어", AppLanguage.KOREAN.displayName)
        assertEquals("English", AppLanguage.ENGLISH.displayName)
        assertEquals("中文 (简体)", AppLanguage.CHINESE.displayName)
        // 상단바 칩은 좁은 화면(384dp)에서 겹치지 않게 짧게: 한국어 / EN / 中文
        assertEquals("한국어", AppLanguage.KOREAN.chipLabel)
        assertEquals("EN", AppLanguage.ENGLISH.chipLabel)
        assertEquals("中文", AppLanguage.CHINESE.chipLabel)
    }
}
