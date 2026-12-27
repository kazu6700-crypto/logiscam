package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** core/MemoPolicy.kt 단위 테스트(6케이스). */
class MemoPolicyTest {

    @Test
    fun blankMemo_takesNewTemplateDefault() {
        assertEquals(
            "파손 흠집 확인",
            MemoPolicy.afterTemplateSwitch("", WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.DEFECT, AppLanguage.KOREAN)
        )
        assertEquals(
            "파손 흠집 확인",
            MemoPolicy.afterTemplateSwitch("   ", WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.DEFECT, AppLanguage.KOREAN)
        )
    }

    @Test
    fun untouchedTemplateDefault_isReplacedByNewDefault() {
        assertEquals(
            "파손 흠집 확인",
            MemoPolicy.afterTemplateSwitch("이상 없음", WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.DEFECT, AppLanguage.KOREAN)
        )
        assertEquals(
            "No issues",
            MemoPolicy.afterTemplateSwitch("Damaged or scratched", WatermarkTemplate.DEFECT, WatermarkTemplate.INBOUND_CHECK, AppLanguage.ENGLISH)
        )
    }

    @Test
    fun userEditedMemo_isPreservedOnTemplateSwitch() {
        assertEquals(
            "박스 3개 적재 완료",
            MemoPolicy.afterTemplateSwitch("박스 3개 적재 완료", WatermarkTemplate.INBOUND_CHECK, WatermarkTemplate.WORK_DONE, AppLanguage.KOREAN)
        )
        assertEquals(
            "박스 3개 적재 완료",
            MemoPolicy.afterTemplateSwitch("박스 3개 적재 완료", WatermarkTemplate.WORK_DONE, WatermarkTemplate.DEFECT, AppLanguage.KOREAN)
        )
    }

    @Test
    fun userMemoSurvivesWorkDoneWithEmptyDefault() {
        // 작업완료의 기본 메모는 빈 칸이므로, 비어 있지 않은 메모는 사용자가 쓴 값입니다.
        assertEquals(
            "문의 2건 확인",
            MemoPolicy.afterTemplateSwitch("문의 2건 확인", WatermarkTemplate.WORK_DONE, WatermarkTemplate.INBOUND_CHECK, AppLanguage.KOREAN)
        )
    }

    @Test
    fun emptyMemoFromWorkDone_takesNextDefault() {
        assertEquals(
            "이상 없음",
            MemoPolicy.afterTemplateSwitch("", WatermarkTemplate.WORK_DONE, WatermarkTemplate.INBOUND_CHECK, AppLanguage.KOREAN)
        )
    }

    @Test
    fun nullMemoIsTreatedAsBlank() {
        assertEquals(
            "No issues",
            MemoPolicy.afterTemplateSwitch(null, WatermarkTemplate.WORK_DONE, WatermarkTemplate.INBOUND_CHECK, AppLanguage.ENGLISH)
        )
    }
}
