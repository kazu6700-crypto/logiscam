package com.brinworks.logiscam.core


/** 물류센터에서 기준물로 쓸 수 있는 규격 세 가지와, v0.4.3 내 손 빠른 측정 두 가지입니다. */
enum class ReferenceType(
    val label: String,
    val shortMm: Double,
    val longMm: Double,
    val labelEn: String,
    val labelZh: String,
    /** v0.6.7: 몽골어(키릴) 기준물 이름 */
    val labelMn: String,
    /** 내 손 빠른 측정 기준이면 [HandReference], 카드·A4·운송장이면 null 입니다. */
    val hand: HandReference? = null
) {
    SHIPPING_LABEL("운송장", 100.0, 150.0, "Waybill", "运单", "Хүргэлтийн хуудас"),
    A4("A4 용지", 210.0, 297.0, "A4 sheet", "A4纸", "A4 цаас"),
    CARD("신용카드", 53.98, 85.6, "Card", "银行卡", "Банкны карт"),

    // v0.4.3: 카드·A4 없이 몸에 있는 검지(또는 한 뼘) 길이를 한 번 저장해 두고 2탭+2탭으로 빠르게 추정합니다.
    MY_INDEX_FINGER("내 손 (검지)", 0.0, 0.0, "My hand (index)", "我的手（食指）", "Миний гар (долоовор хуруу)", HandReference.INDEX_FINGER),
    MY_HAND_SPAN("내 손 (한 뼘)", 0.0, 0.0, "My hand (span)", "我的手（一拃）", "Миний гар (алд)", HandReference.HAND_SPAN);

    /** 내 손 빠른 측정 기준인지 여부입니다. true면 네 모서리 대신 손가락 2탭 + 물체 2탭 흐름을 씁니다. */
    val isHand: Boolean get() = hand != null

    /** 목록·보고서에 쓰는 언어별 기준물 이름입니다. */
    fun displayName(language: AppLanguage): String = when {
        hand != null -> hand.displayName(language)
        language == AppLanguage.KOREAN -> label
        language == AppLanguage.CHINESE -> labelZh
        language == AppLanguage.MONGOLIAN -> labelMn
        else -> labelEn
    }

    /** 고정 규격 글자입니다. 내 손 기준은 길이를 입력하지 않을 때 안내 문구를 둡니다. */
    val sizeText: String
        get() = when {
            this == CARD -> "85.6 × 53.98 mm"
            isHand -> missingLengthText(AppLanguage.KOREAN)
            else -> "${shortMm.toInt()} × ${longMm.toInt()} mm"
        }

    /** 목록·안내에 쓰는 규격 글자입니다. 내 손 기준이면 저장된 길이(cm)를 보여 줍니다. */
    fun sizeTextFor(handLengthCm: Double?, language: AppLanguage = AppLanguage.KOREAN): String =
        if (isHand) {
            if (HandLengthInput.isValidCm(handLengthCm)) HandLengthInput.formatWithCm(handLengthCm!!)
            else missingLengthText(language)
        } else sizeText

    val aspect: Double
        get() = if (isHand) Double.NaN else longMm / shortMm
}

data class ReferenceSize(val widthMm: Double, val heightMm: Double)

/** 내 손 기준 길이가 아직 없을 때의 길이별 안내 문구입니다. */
fun missingLengthText(language: AppLanguage): String = when (language) {
    AppLanguage.KOREAN -> "길이 입력 필요"
    AppLanguage.ENGLISH -> "Length needed"
    AppLanguage.CHINESE -> "需要输入长度"
    AppLanguage.MONGOLIAN -> "Урт оруулах шаардлагатай"
}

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
 * 내 손 기준은 네 모서리 원근 보정을 하지 않으므로([LinearScaleMeasure] 사용) null을 돌려줍니다.
 */
fun calibratePlane(
    type: ReferenceType,
    corners: List<Vec2>,
    longHorizontal: Boolean
): PlaneCalibration? {
    if (type.isHand) return null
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
