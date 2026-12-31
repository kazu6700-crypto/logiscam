package com.brinworks.logiscam.core

/**
 * 카카오톡 공유 버튼을 누르면 카카오톡 최근 대화 목록으로 바로 넘어가 업무방에 잘못 보낼 수 있으므로,
 * 보내기 전에 한 번 보여 주는 확인 문구입니다. 공유 대상 사진 수와 워터마크 사본/원본 여부를 적습니다.
 * v0.6.4: 중국어 간체 문구를 추가했습니다.
 */
object ShareConfirm {

    data class Copy(val title: String, val message: String, val confirm: String, val cancel: String)

    fun copy(photoCount: Int, watermarked: Boolean, language: AppLanguage): Copy = when (language) {
        AppLanguage.KOREAN -> {
            val kind = if (watermarked) "워터마크 사본" else "원본"
            Copy(
                title = "카카오톡 공유 확인",
                message = "선택한 사진 ${photoCount}장($kind)을 카카오톡으로 보냅니다.\n" +
                    "최근 업무방이 아닌지 받을 친구·채팅방을 카카오톡 화면에서 꼭 확인해 주십시오.",
                confirm = "카카오톡으로 공유",
                cancel = "취소"
            )
        }
        AppLanguage.ENGLISH -> {
            val kind = if (watermarked) "watermarked copies" else "originals"
            Copy(
                title = "Confirm KakaoTalk share",
                message = "Sharing $photoCount photo(s) ($kind) to KakaoTalk.\n" +
                    "Check the friend or chat room on the KakaoTalk screen before sending.",
                confirm = "Share",
                cancel = "Cancel"
            )
        }
        AppLanguage.CHINESE -> {
            val kind = if (watermarked) "水印副本" else "原图"
            Copy(
                title = "确认分享到 KakaoTalk",
                message = "将选中的照片 ${photoCount}张（$kind）发送到 KakaoTalk。\n" +
                    "请在 KakaoTalk 画面中确认接收的好友或聊天室，以免发错到最近的聊天室。",
                confirm = "分享到 KakaoTalk",
                cancel = "取消"
            )
        }
        // v0.6.7: 몽골어(키릴)
        AppLanguage.MONGOLIAN -> {
            val kind = if (watermarked) "усан тэмдэгтэй хуулбар" else "эх хувь"
            Copy(
                title = "KakaoTalk-аар хуваалцахыг баталгаажуулах",
                message = "Сонгосон $photoCount зураг ($kind)-ыг KakaoTalk руу илгээнэ.\n" +
                    "Сүүлийн ажлын чат биш эсэхээ KakaoTalk дэлгэц дээр заавал шалгана уу.",
                confirm = "KakaoTalk-аар хуваалцах",
                cancel = "Цуцлах"
            )
        }
    }
}
