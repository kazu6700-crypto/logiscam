package com.brinworks.logiscam.core

import java.util.Locale

/** 기준물 네 모서리로 만든 단일 평면 축척입니다. */
data class PlaneCalibration(
    val type: ReferenceType,
    val orderedCorners: List<Vec2>,
    val longHorizontal: Boolean,
    val target: ReferenceSize,
    val homography: Homography
) {
    /** 사진 픽셀의 두 점을 같은 평면의 mm 좌표로 옮겨 거리를 구합니다. */
    fun distanceMm(a: Vec2, b: Vec2): Double? {
        val pa = homography.map(a) ?: return null
        val pb = homography.map(b) ?: return null
        val value = pa.distanceTo(pb)
        return if (value.isFinite()) value else null
    }
}

/** 측정 거리 표시용 문자열입니다. 10cm 미만은 mm로, 그 이상은 cm로 보여 줍니다. */
fun formatDistance(mm: Double?): String {
    if (mm == null || !mm.isFinite() || mm < 0.0) return "--"
    return if (mm < 100.0) {
        String.format(Locale.ROOT, "%.0f mm", mm)
    } else {
        String.format(Locale.ROOT, "%.1f cm", mm / 10.0)
    }
}

/** 가로·세로·높이 세 변이 모두 나왔을 때 한 줄 요약을 만듭니다. */
fun formatSummary(widthMm: Double?, depthMm: Double?, heightMm: Double?): String? {
    if (widthMm == null || depthMm == null || heightMm == null) return null
    return "가로 ${formatDistance(widthMm)} · 세로 ${formatDistance(depthMm)} · 높이 ${formatDistance(heightMm)}"
}
