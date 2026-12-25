package com.brinworks.logiscam.core

/**
 * 사진에 찍히는 시각을 얼마나 믿을 수 있는지 3단계로 나눈 표시용 등급입니다.
 * 화면(라이브 워터마크)에서 색으로 보여 주고, 시각 출처 문구 자체는 [WatermarkComposer]가 만듭니다.
 */
enum class TimeTrust {
    /** OS 네트워크 시각을 받았고 시계 변경·차이 경고가 없습니다. */
    VERIFIED,
    /** 네트워크 확인이 안 되는 기기 시간입니다(오프라인 등). */
    UNVERIFIED,
    /** 기기 시계가 바뀌었거나 네트워크 시각과 차이가 납니다. */
    WARNING;

    companion object {
        fun of(source: TimeSource, wallClockChanged: Boolean, deviceClockDisagrees: Boolean): TimeTrust = when {
            wallClockChanged || deviceClockDisagrees -> WARNING
            source == TimeSource.ANDROID_NETWORK -> VERIFIED
            else -> UNVERIFIED
        }
    }
}
