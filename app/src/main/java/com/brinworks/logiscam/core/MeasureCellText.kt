package com.brinworks.logiscam.core

import java.util.Locale

/**
 * 측정값 칸(가로·세로·높이)에 넣을 숫자와 단위를 따로 나눈 값입니다.
 *
 * v0.4.0에서는 `39 mm` 전체를 28sp 한 TextView에 넣어 좁은 칸에서 `mm`가 다음 줄로 넘어가 잘렸습니다.
 * v0.4.1부터는 숫자([number])는 큰 글씨(자동 축소)로, 단위([unit])는 작은 글씨로 옆에 따로 그립니다.
 * 값이 없으면 [number]가 빈 문자열입니다.
 */
data class MeasureCellText(val number: String, val unit: String) {
    val hasValue: Boolean get() = number.isNotEmpty()
}

/**
 * mm 값을 [formatDistance]와 같은 기준(10cm 미만은 mm, 그 이상은 cm)으로 숫자와 단위로 나눕니다.
 * 예: 39.4 → ("39", "mm"), 421.0 → ("42.1", "cm"), null·NaN·음수 → ("", "")
 */
fun splitMeasureValue(mm: Double?): MeasureCellText {
    if (mm == null || !mm.isFinite() || mm < 0.0) return MeasureCellText("", "")
    return if (mm < 100.0) {
        MeasureCellText(String.format(Locale.ROOT, "%.0f", mm), "mm")
    } else {
        MeasureCellText(String.format(Locale.ROOT, "%.1f", mm / 10.0), "cm")
    }
}
