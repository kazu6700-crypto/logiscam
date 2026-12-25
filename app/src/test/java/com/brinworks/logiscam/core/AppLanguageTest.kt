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
    fun fromTag_unknownOrBlankReturnsNull() {
        assertNull(AppLanguage.fromTag(null))
        assertNull(AppLanguage.fromTag(""))
        assertNull(AppLanguage.fromTag("   "))
        assertNull(AppLanguage.fromTag("fr"))
        assertNull(AppLanguage.fromTag("ja-JP"))
    }

    @Test
    fun resolve_savedChoiceWinsOverSystemLanguage() {
        assertEquals(AppLanguage.KOREAN, AppLanguage.resolve("ko", "en-US"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolve("en", "ko-KR"))
    }

    @Test
    fun resolve_fallsBackToSystemThenDefault() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.resolve(null, "en-GB"))
        assertEquals(AppLanguage.DEFAULT, AppLanguage.resolve(null, "fr-FR"))
        assertEquals(AppLanguage.DEFAULT, AppLanguage.resolve("de", "fr-FR"))
        assertEquals(AppLanguage.DEFAULT, AppLanguage.resolve(null, null))
    }

    @Test
    fun toggle_switchesBetweenKoreanAndEnglish() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.toggle(AppLanguage.KOREAN))
        assertEquals(AppLanguage.KOREAN, AppLanguage.toggle(AppLanguage.ENGLISH))
    }
}
