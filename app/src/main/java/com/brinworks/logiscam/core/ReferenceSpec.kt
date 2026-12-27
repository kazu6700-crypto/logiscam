package com.brinworks.logiscam.core


/** 물류센터에서 기준물로 쓸 수 있는 규격 세 가지입니다. */
enum class ReferenceType(
    val label: String,
    val shortMm: Double,
    val longMm: Double,
    val labelEn: String
) {
    SHIPPING_LABEL("운송장", 100.0, 150.0, "Waybill"),
    A4("A4 용지", 210.0, 297.0, "A4 sheet"),
    CARD("신용카드", 53.98, 85.6, "Card");

    /** 보고서·CSV에 쓰는 언어별 기준물 이름입니다. */
    fun displayName(language: AppLanguage): String =
        if (language == AppLanguage.KOREAN) label else labelEn

    val sizeText: String
        get() = if (this == CARD) "85.6 × 53.98 mm" else "${shortMm.toInt()} × ${longMm.toInt()} mm"

    val aspect: Double
        get() = longMm / shortMm
}

data class ReferenceSize(val widthMm: Double, val heightMm: Double)

/** 사진에서 기준물의 긴 변이 가로 방향으로 보이는지 추정합니다. */
fun inferLongHorizontal(orderedCorners: List<Vec2>): Boolean {
    return horizontalEdgeAverage(orderedCorners) >= verticalEdgeAverage(orderedCorners)
}

/** 기준 평면의 목표 사각형 크기(mm)입니다. 긴 변 방향에 따라 가로·세로를 바꿉니다. */
fun targetSize(type: ReferenceType, longHorizontal: Boolean): ReferenceSize {
    return if (longHorizontal) {
        ReferenceSize(type.longMm, type.shortMm)
    } else {
        ReferenceSize(type.shortMm, type.longMm)
    }
}

/**
 * 네 모서리와 기준물 종류로 평면 축척을 만듭니다.
 * 모서리 순서가 뒤섞여 들어와도 orderQuad로 다시 정렬합니다.
 */
fun calibratePlane(
    type: ReferenceType,
    corners: List<Vec2>,
    longHorizontal: Boolean
): PlaneCalibration? {
    val ordered = orderQuad(corners) ?: return null
    val target = targetSize(type, longHorizontal)
    val destination = listOf(
        Vec2(0.0, 0.0),
        Vec2(target.widthMm, 0.0),
        Vec2(target.widthMm, target.heightMm),
        Vec2(0.0, target.heightMm)
    )
    val homography = Homography.fromPoints(ordered, destination) ?: return null
    return PlaneCalibration(type, ordered, longHorizontal, target, homography)
}
