package com.brinworks.logiscam.core

import java.util.Locale
import kotlin.math.hypot

/**
 * v0.4.3 `내 손(검지 / 한 뼘)` 빠른 측정에 쓰는 순수 Kotlin 계산기입니다.
 *
 * 신용카드·A4·운송장이 없어도 몸에 있는 검지(또는 한 뼘) 길이를 한 번 자로 재서 저장해 두면,
 * 사진 속 `손가락 시작점 → 끝점` 2탭과 `물체 시작점 → 끝점` 2탭으로 비례 추정(`약 XX.X cm`)을 합니다.
 * 카드/A4의 네 모서리 원근 보정(호모그래피)과 달리 평면 원근 보정이 없으므로 정밀 측정이 아니라
 * `빠른 추정`으로 표시하고, 비스듬히 찍으면 ±5~10% 오차가 날 수 있음을 함께 알립니다.
 */
enum class HandReference(
    val key: String,
    private val koShort: String,
    private val enShort: String,
    private val enFull: String,
    private val zhShort: String,
    private val zhFull: String,
    /** v0.6.7: 몽골어(키릴) 짧은 이름·긴 이름 — долоовор хуруу(검지)·алд(한 뼘) */
    private val mnShort: String,
    private val mnFull: String
) {
    INDEX_FINGER("index_finger", "검지", "index finger", "My index finger", "食指", "我的食指", "долоовор хуруу", "Миний долоовор хуруу"),
    HAND_SPAN("hand_span", "한 뼘", "hand span", "My hand span", "一拃", "我的一拃", "алд", "Миний алд");

    /** 기준물 목록·칩 표기: `내 손 (검지)` / `My hand (index finger)` / `我的手（食指）` / `Миний гар (долоовор хуруу)` */
    fun displayName(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> "내 손 ($koShort)"
        AppLanguage.ENGLISH -> "My hand ($enShort)"
        AppLanguage.CHINESE -> "我的手（$zhShort）"
        AppLanguage.MONGOLIAN -> "Миний гар ($mnShort)"
    }

    /** 안내 문구에 쓰는 짧은 이름: `검지` / `index finger` / `食指` / `долоовор хуруу` */
    fun shortName(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> koShort
        AppLanguage.ENGLISH -> enShort
        AppLanguage.CHINESE -> zhShort
        AppLanguage.MONGOLIAN -> mnShort
    }

    /** 세션·PDF·CSV 라벨: `내 검지 기준 (추정)` / `My index finger reference (estimate)` / `以我的食指为基准（估算）` / `Жишиг: Миний долоовор хуруу (тооцоолол)` */
    fun basisLabel(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> "내 $koShort 기준 (추정)"
        AppLanguage.ENGLISH -> "$enFull reference (estimate)"
        AppLanguage.CHINESE -> "以${zhFull}为基准（估算）"
        AppLanguage.MONGOLIAN -> "Жишиг: $mnFull (тооцоолол)"
    }

    companion object {
        fun fromKey(key: String?): HandReference? = entries.firstOrNull { it.key == key }
    }
}

/** 내 손 길이(cm) 입력 검증 결과입니다. */
enum class HandLengthError { EMPTY, NOT_A_NUMBER, OUT_OF_RANGE }

data class HandLengthParseResult(val cm: Double?, val error: HandLengthError?) {
    val ok: Boolean get() = cm != null && error == null
}

/**
 * 내 손 길이(cm) 입력값 검증입니다.
 * - 허용 범위: [MIN_CM] ~ [MAX_CM] cm (`3.0 ~ 30.0`)
 * - 소수점은 `.` 또는 `,`, 뒤에 `cm`이 붙어도 받습니다. (예: `7.8`, `7,8`, `7.8 cm`)
 * - 빈 값·문자·범위 밖은 각각 다른 오류로 돌려줍니다.
 */
object HandLengthInput {
    const val MIN_CM = 3.0
    const val MAX_CM = 30.0

    private val NUMBER_PATTERN = Regex("^[+-]?\\d+(\\.\\d+)?$")

    fun isValidCm(cm: Double?): Boolean =
        cm != null && cm.isFinite() && cm >= MIN_CM && cm <= MAX_CM

    fun parse(raw: String?): HandLengthParseResult {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return HandLengthParseResult(null, HandLengthError.EMPTY)
        var cleaned = text.replace(',', '.')
        if (cleaned.endsWith("cm", ignoreCase = true)) cleaned = cleaned.dropLast(2).trim()
        if (cleaned.isEmpty()) return HandLengthParseResult(null, HandLengthError.EMPTY)
        if (!NUMBER_PATTERN.matches(cleaned)) {
            return HandLengthParseResult(null, HandLengthError.NOT_A_NUMBER)
        }
        val value = cleaned.toDoubleOrNull()
        if (value == null || !value.isFinite()) {
            return HandLengthParseResult(null, HandLengthError.NOT_A_NUMBER)
        }
        if (!isValidCm(value)) return HandLengthParseResult(null, HandLengthError.OUT_OF_RANGE)
        return HandLengthParseResult(value, null)
    }

    /** 0.1 cm 단위로 반올림합니다(자로 읽는 현실적인 정밀도). */
    fun roundToOneDecimal(cm: Double): Double = Math.round(cm * 10.0) / 10.0

    /** 숫자만: `7.8` */
    fun formatNumber(cm: Double): String = String.format(Locale.ROOT, "%.1f", cm)

    /** 단위 포함: `7.8 cm` */
    fun formatWithCm(cm: Double): String = formatNumber(cm) + " cm"
}

/**
 * 두 점 사이 픽셀 거리로 길이를 비례 추정합니다.
 * `물체 길이(cm) = 손가락 길이(cm) × 물체 픽셀 거리 ÷ 손가락 픽셀 거리`
 */
object LinearScaleMeasure {

    /** 손가락 시작점·끝점이 이보다 가까우면(픽셀) 두 점을 잘못 찍은 것으로 보고 다시 찍게 합니다. */
    const val MIN_REFERENCE_PX = 24.0

    /** 물체 시작점·끝점이 이보다 가까우면(픽셀) 너무 짧은 구간으로 보고 값을 만들지 않습니다. */
    const val MIN_OBJECT_PX = 8.0

    /** 이보다 긴 추정값(픽셀 비율이 크게 어긋난 경우)은 값을 내지 않고 다시 찍게 합니다. 60 m */
    const val MAX_ESTIMATE_CM = 6000.0

    fun pixelDistance(a: Vec2, b: Vec2): Double = hypot(b.x - a.x, b.y - a.y)

    fun isReferencePxValid(px: Double): Boolean = px.isFinite() && px >= MIN_REFERENCE_PX

    fun isObjectPxValid(px: Double): Boolean = px.isFinite() && px >= MIN_OBJECT_PX

    /** 비례 추정(cm)입니다. cm·픽셀 거리가 유효하지 않으면 null입니다. */
    fun estimateCm(handLengthCm: Double?, referencePx: Double, objectPx: Double): Double? {
        if (!HandLengthInput.isValidCm(handLengthCm)) return null
        if (!isReferencePxValid(referencePx) || !isObjectPxValid(objectPx)) return null
        val cm = handLengthCm!! * objectPx / referencePx
        if (!cm.isFinite() || cm <= 0.0 || cm > MAX_ESTIMATE_CM) return null
        return cm
    }

    /** 비례 추정(mm)입니다. 화면의 값 칸(가로·세로·높이)과 저장 기록은 mm를 씁니다. */
    fun estimateMm(handLengthCm: Double?, referencePx: Double, objectPx: Double): Double? =
        estimateCm(handLengthCm, referencePx, objectPx)?.times(10.0)

    /** 큰 결과 칩 표기: `약 24.3 cm` (유효하지 않으면 `--`) */
    fun formatApproxCm(cm: Double?): String {
        if (cm == null || !cm.isFinite() || cm <= 0.0 || cm > MAX_ESTIMATE_CM) return "--"
        return String.format(Locale.ROOT, "약 %.1f cm", cm)
    }

    /** mm 값을 `약 24.3 cm` 로 표기합니다. */
    fun formatApproxCmFromMm(mm: Double?): String {
        if (mm == null || !mm.isFinite() || mm <= 0.0) return "--"
        return formatApproxCm(mm / 10.0)
    }

    /** 언어별 대략 표기: 한국어 `약 24.3 cm`, 영어 `about 24.3 cm`, 중국어 `约 24.3 cm` */
    fun formatApprox(cm: Double?, language: AppLanguage): String {
        if (cm == null || !cm.isFinite() || cm <= 0.0 || cm > MAX_ESTIMATE_CM) return "--"
        return when (language) {
            AppLanguage.KOREAN -> String.format(Locale.ROOT, "약 %.1f cm", cm)
            AppLanguage.ENGLISH -> String.format(Locale.ROOT, "about %.1f cm", cm)
            AppLanguage.CHINESE -> String.format(Locale.ROOT, "约 %.1f cm", cm)
            AppLanguage.MONGOLIAN -> String.format(Locale.ROOT, "ойролцоогоор %.1f cm", cm)
        }
    }

    /** mm 값을 언어별 대략 표기로 바꿉니다. */
    fun formatApproxFromMm(mm: Double?, language: AppLanguage): String {
        if (mm == null || !mm.isFinite() || mm <= 0.0) return "--"
        return formatApprox(mm / 10.0, language)
    }

    /**
     * 값 칸(가로·세로·높이)용 숫자·단위 분리입니다. 내 손 추정은 항상 cm와 `약`을 붙입니다.
     * 예: 243.0 mm → ("약 24.3", "cm"), null → ("", "")
     */
    fun splitApproxCell(mm: Double?): MeasureCellText {
        val digits = splitApproxNumber(mm)
        return if (digits.hasValue) MeasureCellText("약 ${digits.number}", digits.unit) else MeasureCellText("", "")
    }

    /**
     * v0.5.1 값 칸용 숫자만(접두 `약` 제외)입니다. `약`은 글자 옆의 작은 글씨로 따로 그려
     * 좌은 칸(360dp)에서도 숫자가 잘리지 않게 합니다.
     * 예: 243.0 mm → ("24.3", "cm"), 1234.0 mm → ("123.4", "cm"), null → ("", "")
     */
    fun splitApproxNumber(mm: Double?): MeasureCellText {
        if (mm == null || !mm.isFinite() || mm <= 0.0) return MeasureCellText("", "")
        val cm = mm / 10.0
        if (cm > MAX_ESTIMATE_CM) return MeasureCellText("", "")
        return MeasureCellText(String.format(Locale.ROOT, "%.1f", cm), "cm")
    }
}
