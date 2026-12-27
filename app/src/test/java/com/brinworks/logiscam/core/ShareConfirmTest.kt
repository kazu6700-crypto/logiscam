package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** core/ShareConfirm.kt 단위 테스트(4케이스). */
class ShareConfirmTest {

    @Test
    fun koreanCopy_showsPhotoCountAndWatermarkedKind() {
        val copy = ShareConfirm.copy(photoCount = 3, watermarked = true, language = AppLanguage.KOREAN)
        assertEquals("카카오톡 공유 확인", copy.title)
        assertTrue(copy.message.contains("사진 3장"))
        assertTrue(copy.message.contains("워터마크 사본"))
        assertTrue(copy.message.contains("최근 업무방"))
        assertEquals("카카오톡으로 공유", copy.confirm)
        assertEquals("취소", copy.cancel)
    }

    @Test
    fun koreanCopy_showsOriginalKindWhenNotWatermarked() {
        val copy = ShareConfirm.copy(photoCount = 1, watermarked = false, language = AppLanguage.KOREAN)
        assertTrue(copy.message.contains("사진 1장(원본)"))
    }

    @Test
    fun englishCopy_followsLanguage() {
        val copy = ShareConfirm.copy(photoCount = 2, watermarked = true, language = AppLanguage.ENGLISH)
        assertEquals("Confirm KakaoTalk share", copy.title)
        assertTrue(copy.message.contains("2 photo(s)"))
        assertTrue(copy.message.contains("watermarked copies"))
        assertEquals("Share", copy.confirm)
        assertEquals("Cancel", copy.cancel)
    }

    @Test
    fun photoCountIsAlwaysIncluded() {
        listOf(1, 2, 10).forEach { count ->
            assertTrue(
                ShareConfirm.copy(count, watermarked = true, language = AppLanguage.KOREAN)
                    .message.contains("사진 ${count}장")
            )
        }
    }
}
