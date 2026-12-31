package com.brinworks.logiscam.core

import java.util.Locale

/**
 * 사진 측정 화면에서 계산한 가로·세로·높이(mm), 기준물, 고지 오차입니다.
 * 측정 사진의 세션 기록에 붙여 촬영 결과 시트·PDF 보고서·manifest.csv에 함께 기록합니다.
 *
 * v0.4.3: 내 손(검지 / 한 뼘) 빠른 측정이면 [handLengthCm]에 저장해 둔 기준 길이(cm)를 함께 담고,
 * 값 표기는 `약 24.3 cm`, 기준 라벨은 `내 검지 기준 (추정)`, 오차는 `±5~10%`로 정직하게 적습니다.
 */
data class PhotoMeasurement(
    val widthMm: Double? = null,
    val depthMm: Double? = null,
    val heightMm: Double? = null,
    val reference: ReferenceType = ReferenceType.SHIPPING_LABEL,
    val longHorizontal: Boolean = true,
    /** 내 손 기준이면 저장해 둔 손가락(한 뼘) 길이(cm), 아니면 null 입니다. */
    val handLengthCm: Double? = null,
    /** 고지 오차 범위(mm)입니다. 기본값은 ±1~2cm(10~20mm)입니다. */
    val toleranceMinMm: Double = DEFAULT_TOLERANCE_MIN_MM,
    val toleranceMaxMm: Double = DEFAULT_TOLERANCE_MAX_MM
) {
    val values: List<Double?> get() = listOf(widthMm, depthMm, heightMm)

    val hasAnyValue: Boolean get() = values.any { isValid(it) }

    /** 내 손 기준의 비례 추정인지 여부입니다. */
    val isHandEstimate: Boolean get() = reference.isHand || handLengthCm != null

    private fun isValid(mm: Double?): Boolean = mm != null && mm.isFinite() && mm >= 0.0

    /** CSV에 적는 mm 값입니다. 값이 없으면 빈 칸입니다. */
    fun mmCell(mm: Double?): String = if (isValid(mm)) String.format(Locale.ROOT, "%.0f", mm) else ""

    /** 표시용 거리 글자입니다. 10cm 미만은 mm, 그 이상은 cm로 보여 줍니다. 내 손 추정은 항상 `약 XX.X cm`입니다. */
    fun valueText(mm: Double?, language: AppLanguage = AppLanguage.KOREAN): String {
        if (mm == null) return "--"
        return if (isHandEstimate) {
            LinearScaleMeasure.formatApproxFromMm(mm, language)
        } else {
            formatDistance(mm)
        }
    }

    /** 표시용 거리 글자입니다(한국어 기본). */
    fun summaryText(language: AppLanguage): String? {
        val parts = ArrayList<String>(3)
        if (isValid(widthMm)) parts += sidePrefix(0, language) + valueText(widthMm, language)
        if (isValid(depthMm)) parts += sidePrefix(1, language) + valueText(depthMm, language)
        if (isValid(heightMm)) parts += sidePrefix(2, language) + valueText(heightMm, language)
        return if (parts.isEmpty()) null else parts.joinToString(" · ")
    }

    /** 요약 줄의 변 이름입니다. 한국어 `가로/세로/높이`, 영어 `W/D/H`, 중국어 `宽度/深度/高度`, 몽골어 `Өргөн/Гүн/Өндөр`. */
    private fun sidePrefix(pairIndex: Int, language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> listOf("가로 ", "세로 ", "높이 ")[pairIndex]
        AppLanguage.ENGLISH -> listOf("W ", "D ", "H ")[pairIndex]
        AppLanguage.CHINESE -> listOf("宽度 ", "深度 ", "高度 ")[pairIndex]
        AppLanguage.MONGOLIAN -> listOf("Өргөн ", "Гүн ", "Өндөр ")[pairIndex]
    }

    /** 기준물 이름과 규격입니다. 예: 운송장 100 × 150 mm / 내 검지 기준 (추정) 7.8 cm */
    fun referenceText(language: AppLanguage): String {
        val hand = reference.hand
        if (hand != null) {
            val base = hand.basisLabel(language)
            val cm = handLengthCm
            return if (cm != null && HandLengthInput.isValidCm(cm)) "$base ${HandLengthInput.formatWithCm(cm)}" else base
        }
        return "${reference.displayName(language)} ${reference.sizeText}"
    }

    /** 고지 오차 글자입니다. 예: ±1~2cm / 내 손 추정 ±5~10% */
    fun toleranceText(language: AppLanguage): String {
        if (isHandEstimate) {
            return if (language == AppLanguage.KOREAN) "±5~10%" else "±5–10%"
        }
        val lo = wholeNumber(toleranceMinMm / 10.0)
        val hi = wholeNumber(toleranceMaxMm / 10.0)
        return if (language == AppLanguage.KOREAN) "±${lo}~${hi}cm" else "±$lo–$hi cm"
    }

    /** 측정 화면 아래 안내와 같은 고지 문장입니다. */
    fun noticeText(language: AppLanguage): String = if (isHandEstimate) {
        when (language) {
            AppLanguage.KOREAN -> "추정치 · 비스듬히 찍으면 ±5~10% 오차 가능"
            AppLanguage.ENGLISH -> "Estimate · tilted shots may be off by ±5–10%"
            AppLanguage.CHINESE -> "推算值 · 斜着拍摄可能产生 ±5–10% 误差"
            AppLanguage.MONGOLIAN -> "Тооцоолол · хазайж авбал ±5~10% алдаа гарах боломжтой"
        }
    } else {
        when (language) {
            AppLanguage.KOREAN ->
                "기준물 1개로 추정한 값입니다. 오차 ${toleranceText(language)} 정도입니다. " +
                    "세 변은 모두 기준물과 같은 평면에 있을 때 정확합니다."
            AppLanguage.ENGLISH ->
                "Estimated from a single reference. Tolerance about ${toleranceText(language)}. " +
                    "All three sides are accurate only when they lie on the same plane as the reference."
            AppLanguage.CHINESE ->
                "这是用 1 个参照物推算的值。误差约为 ${toleranceText(language)}。" +
                    "三条边都与参照物处于同一平面时才准确。"
            AppLanguage.MONGOLIAN ->
                "Нэг жишигээр тооцоолсон утга. Алдаа ${toleranceText(language)} орчим. " +
                    "Гурван тал бүгд жишигтэй нэг хавтгайд байх үед л зөв болно."
        }
    }

    /** 촬영 결과 시트에 보여 주는 한 줄입니다. */
    fun sheetLine(language: AppLanguage): String? {
        if (!hasAnyValue) return null
        val summary = summaryText(language) ?: return null
        val referencePrefix = when (language) {
            AppLanguage.KOREAN -> if (isHandEstimate) "" else "기준물 "
            AppLanguage.ENGLISH -> "Reference "
            AppLanguage.CHINESE -> if (isHandEstimate) "" else "参照物 "
            AppLanguage.MONGOLIAN -> if (isHandEstimate) "" else "Жишиг "
        }
        val tolerancePrefix = when (language) {
            AppLanguage.KOREAN -> "오차 "
            AppLanguage.ENGLISH -> "Tolerance "
            AppLanguage.CHINESE -> "误差 "
            AppLanguage.MONGOLIAN -> "Алдаа "
        }
        return listOf(
            summary,
            referencePrefix + referenceText(language),
            tolerancePrefix + toleranceText(language)
        ).joinToString(" · ")
    }

    /** PDF 보고서 설명 줄에 넣는 측정 줄입니다. 값이 하나도 없으면 빈 목록입니다. */
    fun captionLines(language: AppLanguage): List<String> {
        if (!hasAnyValue) return emptyList()
        val summary = summaryText(language) ?: return emptyList()
        val out = ArrayList<String>(2)
        out += when (language) {
            AppLanguage.KOREAN -> "측정 "
            AppLanguage.ENGLISH -> "Measure "
            AppLanguage.CHINESE -> "测量 "
            AppLanguage.MONGOLIAN -> "Хэмжилт "
        } + summary
        out += when (language) {
            AppLanguage.KOREAN -> {
                val prefix = if (isHandEstimate) "측정 기준 " else "측정 기준물 "
                "$prefix${referenceText(language)} · 오차 ${toleranceText(language)}"
            }
            AppLanguage.ENGLISH -> "Reference ${referenceText(language)} · tolerance ${toleranceText(language)}"
            AppLanguage.CHINESE -> {
                val prefix = if (isHandEstimate) "测量基准 " else "测量基准物 "
                "$prefix${referenceText(language)} · 误差 ${toleranceText(language)}"
            }
            AppLanguage.MONGOLIAN -> {
                val prefix = if (isHandEstimate) "Хэмжилтийн жишиг " else "Хэмжилтийн жишиг зүйл "
                "$prefix${referenceText(language)} · алдаа ${toleranceText(language)}"
            }
        }
        return out
    }

    /** manifest.csv 뒤쪽 다섯 칸(가로·세로·높이·기준물·오차)입니다. */
    fun csvCells(language: AppLanguage): List<String> = listOf(
        mmCell(widthMm),
        mmCell(depthMm),
        mmCell(heightMm),
        referenceText(language),
        toleranceText(language)
    )

    private fun wholeNumber(value: Double): String {
        if (!value.isFinite()) return ""
        val rounded = kotlin.math.round(value)
        return if (kotlin.math.abs(value - rounded) < 0.05) rounded.toLong().toString()
        else String.format(Locale.ROOT, "%.1f", value)
    }

    companion object {
        const val DEFAULT_TOLERANCE_MIN_MM = 10.0
        const val DEFAULT_TOLERANCE_MAX_MM = 20.0

        /** 측정 사진의 템플릿 자리 제목입니다. */
        fun measureTitle(language: AppLanguage): String = when (language) {
            AppLanguage.KOREAN -> "사진 측정"
            AppLanguage.ENGLISH -> "Photo measure"
            AppLanguage.CHINESE -> "照片测量"
            AppLanguage.MONGOLIAN -> "Зураг хэмжилт"
        }

        /** ZIP 항목 이름에 쓰는 템플릿 id입니다. */
        const val KIND_ID = "photo_measure"
    }
}
