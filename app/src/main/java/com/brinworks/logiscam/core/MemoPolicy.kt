package com.brinworks.logiscam.core

/**
 * 템플릿을 바꿀 때 메모 입력칸 값을 정합니다.
 * 사용자가 직접 입력·수정한 메모(비어 있지 않고 이전 템플릿 기본값과 다른 값)는 그대로 보존하고,
 * 비어 있거나 이전 템플릿 기본값 그대로일 때만 새 템플릿 기본값으로 바꿉니다.
 */
object MemoPolicy {

    fun afterTemplateSwitch(
        currentMemo: String?,
        previous: WatermarkTemplate,
        next: WatermarkTemplate,
        language: AppLanguage
    ): String {
        val current = currentMemo.orEmpty()
        val previousDefault = previous.defaultMemo(language)
        val isUserMemo = current.isNotBlank() && current != previousDefault
        return if (isUserMemo) current else next.defaultMemo(language)
    }
}
