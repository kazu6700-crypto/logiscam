package com.brinworks.logiscam.core

/**
 * 카카오톡 공유 버튼을 누르면 카카오톡 최근 대화 목록으로 바로 넘어가 업무방에 잘못 보낼 수 있으므로,
 * 보내기 전에 한 번 보여 주는 확인 문구입니다. 공유 대상 사진 수와 워터마크 사본/원본 여부를 적습니다.
 */
object ShareConfirm {

    data class Copy(val title: String, val message: String, val confirm: String, val cancel: String)

    fun copy(photoCount: Int, watermarked: Boolean, language: AppLanguage): Copy {
        val ko = language == AppLanguage.KOREAN
        val kind = when {
            watermarked && ko -> "워터마크 사본"
            watermarked -> "watermarked copies"
            ko -> "원본"
            else -> "originals"
        }
        val message = if (ko) {
            "선택한 사진 ${photoCount}장($kind)을 카카오톡으로 보냅니다.\n" +
                "최근 업무방이 아닌지 받을 친구·채팅방을 카카오톡 화면에서 꼭 확인해 주십시오."
        } else {
            "Sharing $photoCount photo(s) ($kind) to KakaoTalk.\n" +
                "Check the friend or chat room on the KakaoTalk screen before sending."
        }
        return Copy(
            title = if (ko) "카카오톡 공유 확인" else "Confirm KakaoTalk share",
            message = message,
            confirm = if (ko) "카카오톡으로 공유" else "Share",
            cancel = if (ko) "취소" else "Cancel"
        )
    }
}
