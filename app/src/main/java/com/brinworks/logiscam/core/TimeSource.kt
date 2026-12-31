package com.brinworks.logiscam.core

/**
 * 촬영 시각이 어디서 왔는지입니다. 보고서와 목록 CSV에 그대로 적어 감사용 근거를 남깁니다.
 * 화면의 시간 신뢰 색 구분과 같은 세 가지 상태를 씁니다.
 */
enum class TimeSource(
    val id: String,
    val labelKo: String,
    val labelEn: String,
    val labelZh: String,
    val labelMn: String
) {
    /** OS 네트워크 시간으로 확인된 시각입니다. */
    NETWORK_VERIFIED("network_verified", "네트워크 확인", "Network verified", "网络已验证", "Сүлжээгээр баталгаажсан"),

    /** 네트워크로 확인하지 못한 기기 시계 시각입니다. */
    DEVICE_UNVERIFIED("device_unverified", "미확인 기기 시간", "Unverified device time", "未确认的设备时间", "Баталгаажаагүй төхөөрөмжийн цаг"),

    /** 촬영 중 기기 시계가 바뀐 것이 감지된 시각입니다. */
    CLOCK_CHANGED("clock_changed", "기기 시계 변경 경고", "Device clock changed warning", "设备时钟变更警告", "Төхөөрөмжийн цаг өөрчлөгдсөн анхааруулга");

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> labelKo
        AppLanguage.ENGLISH -> labelEn
        AppLanguage.CHINESE -> labelZh
        AppLanguage.MONGOLIAN -> labelMn
    }

    companion object {
        /** 저장해 둔 id로 찾습니다. 모르는 id면 null입니다. */
        fun fromId(id: String?): TimeSource? = entries.firstOrNull { it.id == id }
    }
}
