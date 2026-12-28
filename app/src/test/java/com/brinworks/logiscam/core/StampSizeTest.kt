package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.4.4 스탬프 글자 크기 5단계(StampSize) 테스트. */
class StampSizeTest {

    @Test
    fun hasFiveOrderedStepsWithMediumAsDefault() {
        assertEquals(5, StampSize.entries.size)
        assertEquals(listOf(0, 1, 2, 3, 4), StampSize.entries.map { it.step })
        assertEquals(StampSize.MEDIUM, StampSize.DEFAULT)
        assertEquals(1f, StampSize.DEFAULT.scale, 0f)
        // 단계가 올라갈수록 배율도 커집니다.
        StampSize.entries.zipWithNext().forEach { (a, b) -> assertTrue(b.scale > a.scale) }
        // 보통은 v0.4.0보다 훨씬 큰 기본 비율(시계 11.5% W · 날짜 4.8% W)에 곱해집니다.
        assertTrue(WatermarkLayout.timeSize(1080f, StampSize.DEFAULT.scale) >= 1080f * 0.10f)
        assertTrue(WatermarkLayout.dateSize(1080f, StampSize.DEFAULT.scale) >= 1080f * 0.04f)
    }

    @Test
    fun fromStep_restoresSavedStepAndFallsBackToDefault() {
        StampSize.entries.forEach { assertEquals(it, StampSize.fromStep(it.step)) }
        assertEquals(StampSize.DEFAULT, StampSize.fromStep(null))
        assertEquals(StampSize.DEFAULT, StampSize.fromStep(-1))
        assertEquals(StampSize.DEFAULT, StampSize.fromStep(99))
    }

    @Test
    fun labels_followLanguage() {
        assertEquals("아주 작게", StampSize.XSMALL.label(AppLanguage.KOREAN))
        assertEquals("보통", StampSize.MEDIUM.label(AppLanguage.KOREAN))
        assertEquals("아주 크게", StampSize.XLARGE.label(AppLanguage.KOREAN))
        assertEquals("Tiny", StampSize.XSMALL.label(AppLanguage.ENGLISH))
        assertEquals("Extra large", StampSize.XLARGE.label(AppLanguage.ENGLISH))
        assertEquals("wm_text_size", StampSize.PREFS_KEY)
    }

    @Test
    fun legacyDefaultMemo_isClearedButUserMemoIsKept() {
        // v0.4.3 이하에서 자동으로 박혔던 기본 메모는 빈 값으로 시작합니다.
        assertEquals("", WatermarkComposer.migrateStoredMemo("이상 없음"))
        assertEquals("", WatermarkComposer.migrateStoredMemo("No issues"))
        assertEquals("", WatermarkComposer.migrateStoredMemo("파손 흠집 확인"))
        assertEquals("", WatermarkComposer.migrateStoredMemo("Damaged or scratched"))
        assertEquals("", WatermarkComposer.migrateStoredMemo(null))
        // 사용자가 직접 쓴 메모는 그대로 유지합니다.
        assertEquals("입구 검수 완료", WatermarkComposer.migrateStoredMemo("입구 검수 완료"))
        assertEquals("이상 없음 확인함", WatermarkComposer.migrateStoredMemo("이상 없음 확인함"))
    }
}
