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
    fun toggle_cyclesKoreanEnglishChineseAndMongolian() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.toggle(AppLanguage.KOREAN))
        assertEquals(AppLanguage.CHINESE, AppLanguage.toggle(AppLanguage.ENGLISH))
        // v0.6.7: 몽골어(Монгол)가 4번째 언어로 들어와 중국어 다음은 몽골어, 몽골어 다음은 한국어입니다.
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.toggle(AppLanguage.CHINESE))
        assertEquals(AppLanguage.KOREAN, AppLanguage.toggle(AppLanguage.MONGOLIAN))
    }

    @Test
    fun fromTag_mapsMongolianTagsToMongolian() {
        // v0.6.7: 몽골어(mn) — mn, mn-MN, mn_Cyrl 등 지역·문자 표기가 달라도 모두 MONGOLIAN입니다.
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.fromTag("mn"))
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.fromTag("mn-MN"))
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.fromTag("mn_MN"))
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.fromTag(" MN "))
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.resolve(null, "mn-MN"))
        assertEquals(AppLanguage.MONGOLIAN, AppLanguage.resolve("mn", "ko-KR"))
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
        // v0.6.7: 몽골어 — 자기 이름 `Монгол`, 상단바 칩은 짧게 `MN`
        assertEquals("mn", AppLanguage.MONGOLIAN.tag)
        assertEquals("Монгол", AppLanguage.MONGOLIAN.displayName)
        assertEquals("MN", AppLanguage.MONGOLIAN.chipLabel)
    }
}
