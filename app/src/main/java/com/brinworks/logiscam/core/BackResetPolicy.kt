package com.brinworks.logiscam.core

/**
 * 뒤로가기를 눌렀을 때 메인 화면이 할 일입니다. (v0.6.1)
 */
enum class BackAction {
    /** 촬영·저장·녹화가 진행 중이라 뒤로가기를 무시하고 안내만 합니다. */
    IGNORE_BUSY,
    /** 찍던 사진 목록(세션 묶음)을 확인 팝업 없이 즉시 초기화합니다. 앱은 그대로 둡니다. */
    CLEAR_SESSION,
    /** 비울 목록이 없으므로 기본 뒤로가기(앱 종료)로 넘깁니다. */
    EXIT
}

/**
 * 뒤로가기 동작을 정하는 순수 정책입니다. 화면·안드로이드 상태와 떨어져 있어 단위 테스트로 검증합니다.
 *
 * - 진행 중인 작업이 있으면 언제나 그 작업을 먼저 보호합니다(초기화·종료 모두 하지 않음).
 * - 찍은 사진이 한 장이라도 있으면 촬영 목록만 초기화합니다. 기기에 저장된 사진 파일은 건드리지 않습니다.
 * - 목록이 비어 있을 때만 앱을 종료합니다.
 */
object BackResetPolicy {

    fun decide(busy: Boolean, sessionEmpty: Boolean): BackAction = when {
        busy -> BackAction.IGNORE_BUSY
        !sessionEmpty -> BackAction.CLEAR_SESSION
        else -> BackAction.EXIT
    }
}
