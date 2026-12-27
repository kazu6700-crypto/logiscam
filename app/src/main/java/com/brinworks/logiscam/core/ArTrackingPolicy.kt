package com.brinworks.logiscam.core

import android.view.Surface

/** ARCore 카메라 추적 상태를 화면 로직에서 쓰기 쉽게 옮긴 값입니다. */
enum class ArTrackStatus { TRACKING, PAUSED, STOPPED }

/**
 * AR 화면이 지금 무엇을 보여 줄지 정하는 단계입니다.
 * - [TRACKING]     : 추적 정상 — 중앙 오류 카드를 숨깁니다.
 * - [WARMUP]       : 세션 시작 직후(또는 추적이 잠깐 끊긴 직후)의 준비 시간 — 카드 없이 상태 줄만 안내합니다.
 * - [PAUSED_CARD]  : 추적이 끊긴 채 유예 시간이 지남 — 추적 실패 사유별 안내 카드(+원인 코드)를 띄웁니다.
 * - [STOPPED_CARD] : 추적이 멈춤 — 중앙 상태 카드(+원인 코드, 사진 측정 전환)를 띄웁니다.
 */
enum class ArTrackingPhase { TRACKING, WARMUP, PAUSED_CARD, STOPPED_CARD }

/** 추적 실패 사유를 사용자가 할 수 있는 행동으로 묶은 것입니다. */
enum class ArFailureHint { DARK, PLAIN_SURFACE, MOVING_FAST, CAMERA_BUSY, INTERNAL, UNKNOWN }

/**
 * ARCore 추적 상태 해석 정책(v0.4.3)입니다.
 *
 * v0.3.1~v0.4.2는 ARCore가 세션을 막 열었을 때(정상적인 초기화 구간)에도 곧바로
 * `추적이 잠시 끊겼습니다` 카드를 띄워 사용자가 "AR이 에러난다"고 느꼈습니다.
 * - 세션을 연 직후에는 [WARMUP_GRACE_MS] 동안 카드를 띄우지 않고 준비 중 안내만 합니다.
 * - 한 번 추적이 됐다가 끊긴 경우에는 [LOST_GRACE_MS] 뒤에만 카드를 띄웁니다.
 * - 카드에는 ARCore의 `TrackingFailureReason`을 그대로 기술 코드로 적어 캡처만으로 원인이 특정되게 합니다.
 */
object ArTrackingPolicy {

    /** 세션을 연 뒤 첫 추적이 잡히기까지 카드를 띄우지 않는 유예 시간입니다. */
    const val WARMUP_GRACE_MS = 4000L

    /** 추적이 됐다가 잠깐 끊긴 경우, 카드를 띄우기 전에 기다리는 시간입니다. */
    const val LOST_GRACE_MS = 1500L

    /** ARCore `Camera.getTrackingState()` 와 `Camera.getTrackingFailureReason()` 이름으로 단계를 정합니다. */
    fun phase(
        status: ArTrackStatus,
        hasTrackedOnce: Boolean,
        msSinceResume: Long,
        msSinceLastTracking: Long
    ): ArTrackingPhase = when (status) {
        ArTrackStatus.TRACKING -> ArTrackingPhase.TRACKING
        ArTrackStatus.STOPPED -> if (hasTrackedOnce || msSinceResume >= WARMUP_GRACE_MS) {
            ArTrackingPhase.STOPPED_CARD
        } else {
            ArTrackingPhase.WARMUP
        }
        ArTrackStatus.PAUSED -> if (!hasTrackedOnce) {
            if (msSinceResume >= WARMUP_GRACE_MS) ArTrackingPhase.PAUSED_CARD else ArTrackingPhase.WARMUP
        } else {
            if (msSinceLastTracking >= LOST_GRACE_MS) ArTrackingPhase.PAUSED_CARD else ArTrackingPhase.WARMUP
        }
    }

    /** ARCore `TrackingFailureReason` 이름 → 사용자 행동 안내 묶음. */
    fun hintFor(failureReason: String?): ArFailureHint = when (failureReason?.uppercase()) {
        "INSUFFICIENT_LIGHT" -> ArFailureHint.DARK
        "INSUFFICIENT_FEATURES" -> ArFailureHint.PLAIN_SURFACE
        "EXCESSIVE_MOTION" -> ArFailureHint.MOVING_FAST
        "CAMERA_UNAVAILABLE" -> ArFailureHint.CAMERA_BUSY
        "BAD_STATE" -> ArFailureHint.INTERNAL
        else -> ArFailureHint.UNKNOWN
    }

    /** 카드 하단에 적는 추적 코드입니다. 예: `TrackingState=PAUSED · INSUFFICIENT_FEATURES` */
    fun trackingCode(status: ArTrackStatus, failureReason: String?): String {
        val reason = failureReason?.takeIf { it.isNotBlank() && it.uppercase() != "NONE" } ?: "NONE"
        return "TrackingState=$status · $reason"
    }

    /** 예외 클래스의 간단한 이름을 그대로 기술 코드로 씁니다(난독화 없음). */
    fun errorCode(error: Throwable?): String = error?.javaClass?.simpleName ?: "UnknownError"

    /**
     * `Surface.ROTATION_*`(0~3)을 ARCore `Session.setDisplayGeometry`가 요구하는 각도(0/90/180/270)로 바꿉니다.
     * v0.4.2까지는 0~3을 그대로 넘겨 90° 이상이면 IllegalArgumentException이 나고(조용히 무시됨) 화면 비율이 어긋났습니다.
     */
    fun rotationDegrees(surfaceRotation: Int): Int = when (surfaceRotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }
}
