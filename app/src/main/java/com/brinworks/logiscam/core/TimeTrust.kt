package com.brinworks.logiscam.core

/**
 * 사진에 찍히는 시각을 얼마나 믿을 수 있는지 3단계로 나눈 표시용 등급입니다.
 * 화면(라이브 워터마크)에서 색으로 보여 주고, 시각 출처 문구 자체는 [WatermarkComposer]가 만듭니다.
 * 보고서(PDF 설명 줄·manifest.csv)에는 [toTimeSource]로 바꾼 [TimeSource]를 적습니다.
 */
enum class TimeTrust {
    /** OS 네트워크 시각을 받았고 시계 변경·차이 경고가 없습니다. */
    VERIFIED,
    /** 네트워크 확인이 안 되는 기기 시간입니다(오프라인 등). */
    UNVERIFIED,
    /** 기기 시계가 바뀌었거나 네트워크 시각과 차이가 납니다. */
    WARNING;

    companion object {
        fun of(source: ClockSource, wallClockChanged: Boolean, deviceClockDisagrees: Boolean): TimeTrust = when {
            wallClockChanged || deviceClockDisagrees -> WARNING
            source == ClockSource.ANDROID_NETWORK -> VERIFIED
            else -> UNVERIFIED
        }

        /**
         * 보고서·CSV에 적는 시간 출처입니다.
         * 출처를 읽지 못했으면(null) 경고 플래그가 있을 때만 경고로 적고, 아니면 null(미상)로 둡니다.
         */
        fun reportSource(
            source: ClockSource?,
            wallClockChanged: Boolean,
            deviceClockDisagrees: Boolean
        ): TimeSource? = when {
            source != null -> of(source, wallClockChanged, deviceClockDisagrees).toTimeSource()
            wallClockChanged || deviceClockDisagrees -> TimeSource.CLOCK_CHANGED
            else -> null
        }
    }

    /** 화면의 신뢰 3색과 같은 3단계 시간 출처(네트워크 확인 / 미확인 기기 시간 / 기기 시계 변경 경고)로 바꿉니다. */
    fun toTimeSource(): TimeSource = when (this) {
        VERIFIED -> TimeSource.NETWORK_VERIFIED
        UNVERIFIED -> TimeSource.DEVICE_UNVERIFIED
        WARNING -> TimeSource.CLOCK_CHANGED
    }
}
