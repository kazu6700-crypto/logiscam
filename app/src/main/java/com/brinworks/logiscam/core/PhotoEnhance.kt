package com.brinworks.logiscam.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * v0.7.0: 온디바이스 `AI 스마트 보정` 모드 4종입니다.
 *
 * - 클라우드·서버·생성형 AI가 아니라 **기기 안에서만** 밝기·대비·화이트밸런스·채도·선명도를 계산하는
 *   자동 보정입니다(오프라인, 외부 전송 0, 유지비 0원).
 * - 고른 모드는 SharedPreferences("logiscam")의 `enhance_mode`에 이름으로 저장합니다(기본 OFF — v0.6.7 동작 유지).
 * - 촬영 시 **원본 사진을 먼저 보정한 뒤** [WatermarkRenderer]가 워터마크를 마지막에 얹습니다.
 *   그래야 글자 번짐·왜곡이 생기지 않습니다.
 */
enum class EnhanceMode(
    private val labelKo: String,
    private val labelEn: String,
    private val labelZh: String,
    private val labelMn: String
) {
    /** 보정 없음(기본) — v0.6.7과 같은 원본 그대로 저장합니다. */
    OFF("끄기", "Off", "关闭", "Унтраах"),
    /** 자연스럽게 — 어두운 사진을 밝히고 화이트밸런스를 살짝 다듬습니다. */
    NATURAL("자연스럽게", "Natural", "自然", "Байгалийн"),
    /** 선명하게 — 문서·라벨 사진에 맞춰 대비와 선명도를 올립니다. */
    CRISP_DOC("선명하게", "Crisp doc", "清晰文档", "Тод бичиг"),
    /** 화사하게 — 음식·일상 사진의 채도를 살립니다. */
    VIVID_FOOD("화사하게", "Vivid food", "鲜活色彩", "Гэрэлт хоол");

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> labelKo
        AppLanguage.ENGLISH -> labelEn
        AppLanguage.CHINESE -> labelZh
        AppLanguage.MONGOLIAN -> labelMn
    }

    companion object {
        const val PREFS_KEY = "enhance_mode"
        val DEFAULT: EnhanceMode = OFF

        /** 저장된 이름을 복원합니다. 모르는 값·null이면 기본(끄기)입니다. */
        fun fromName(name: String?): EnhanceMode =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * 한 장의 사진을 분석한 요약입니다. (순수 JVM 계산)
 *
 * - [meanLuma]·[darkRatio]·[brightRatio]는 [ShotQuality]와 같은 0~255 밝기 기준입니다.
 * - [backlit]은 가운데(50% 상자)가 가장자리보다 유난히 밝고 가장자리가 어두울 때 참입니다(역광 기운).
 * - [strength]는 이 사진에 권하는 보정 강도(0~1)입니다. 어둡거나 역광일수록 큽니다.
 */
data class EnhanceAnalysis(
    val meanLuma: Double,
    val darkRatio: Double,
    val brightRatio: Double,
    val centerLuma: Double,
    val borderLuma: Double,
    val backlit: Boolean,
    val strength: Float
) {
    val meanLumaInt: Int get() = meanLuma.roundToInt().coerceIn(0, 255)
    val strengthPercent: Int get() = (strength * 100f).roundToInt().coerceIn(0, 100)

    companion object {
        val EMPTY = EnhanceAnalysis(
            meanLuma = 0.0,
            darkRatio = 0.0,
            brightRatio = 0.0,
            centerLuma = 0.0,
            borderLuma = 0.0,
            backlit = false,
            strength = 0.35f
        )
    }
}

/** v0.7.0: [EnhanceMode]·분석 결과로 정해진 픽셀 보정 값입니다. 모두 1.0(또는 0)이면 아무것도 바꾸지 않습니다. */
data class EnhanceParams(
    val exposureGain: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val sharpen: Float = 0f,
    val wbR: Float = 1f,
    val wbG: Float = 1f,
    val wbB: Float = 1f
) {
    val isIdentity: Boolean
        get() = exposureGain == 1f && contrast == 1f && saturation == 1f && sharpen == 0f &&
            wbR == 1f && wbG == 1f && wbB == 1f
}

/**
 * v0.7.0 온디바이스 자동 보정의 순수 Kotlin 계산입니다(Android Bitmap 없이 단위 테스트 가능).
 *
 * 파이프라인(외부 전송 0):
 * 1) 분석([analyze]): 평균 밝기·어두운/밝은 픽셀 비율·가운데와 가장자리 밝기 차(역광)·권장 강도.
 * 2) 화이트밸런스 그레이월드([grayWorldGains]): R·G·B 평균을 같게 맞추는 이득(0.80~1.25로 제한).
 * 3) 모드별 보정값([params]): 노출·대비·채도·선명도·화이트밸런스.
 * 4) 픽셀 적용([apply]): 채널별 룩업(화이트밸런스→노출→대비) → 채도 → 3×3 언샤프(선명도).
 *    결과는 항상 0~255로 잘라(클램프) 검정·흰색·1×1 같은 극단 입력에서도 안전합니다.
 */
object PhotoEnhance {

    /** 분석 목표 밝기(0~255) */
    const val TARGET_MEAN = 128.0

    /** 문서 보정 목표 밝기 */
    const val TARGET_DOC_MEAN = 150.0

    private const val DARK_PIXEL = 60
    private const val BRIGHT_PIXEL = 240

    /** 역광 판정: 가운데가 가장자리보다 이만큼(0~255) 밝으면 역광 기운으로 봅니다. */
    const val BACKLIT_DIFF = 22.0

    private const val MIN_WB_GAIN = 0.80f
    private const val MAX_WB_GAIN = 1.25f

    // ---------------------------------------------------------------- 분석

    /** 0~255 회색조 배열로 사진을 분석합니다. 잘못된 크기·빈 배열이면 [EnhanceAnalysis.EMPTY]입니다. */
    fun analyze(luma: IntArray, width: Int, height: Int): EnhanceAnalysis {
        if (width <= 0 || height <= 0) return EnhanceAnalysis.EMPTY
        val count = width * height
        if (luma.size < count) return EnhanceAnalysis.EMPTY

        var sum = 0.0
        var dark = 0
        var bright = 0
        for (i in 0 until count) {
            val v = luma[i].coerceIn(0, 255)
            sum += v
            if (v < DARK_PIXEL) dark++
            if (v >= BRIGHT_PIXEL) bright++
        }
        val mean = sum / count

        // 가운데 50% 상자와 바깥 가장자리의 평균 밝기
        val x0 = width / 4
        val x1 = max(x0 + 1, width - width / 4).coerceAtMost(width)
        val y0 = height / 4
        val y1 = max(y0 + 1, height - height / 4).coerceAtMost(height)
        var centerSum = 0.0
        var centerCount = 0
        var borderSum = 0.0
        var borderCount = 0
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                val v = luma[row + x].coerceIn(0, 255)
                if (x in x0 until x1 && y in y0 until y1) {
                    centerSum += v
                    centerCount++
                } else {
                    borderSum += v
                    borderCount++
                }
            }
        }
        val center = if (centerCount > 0) centerSum / centerCount else mean
        val border = if (borderCount > 0) borderSum / borderCount else mean
        val backlit = center - border >= BACKLIT_DIFF && border <= 120.0 && center >= 90.0

        val strength = when {
            backlit -> 0.80f
            mean < 70.0 -> 0.75f
            mean < 100.0 -> 0.55f
            bright >= count * 0.30 || mean > 190.0 -> 0.55f
            else -> 0.35f
        }.coerceIn(0.20f, 0.90f)

        return EnhanceAnalysis(
            meanLuma = mean,
            darkRatio = dark.toDouble() / count,
            brightRatio = bright.toDouble() / count,
            centerLuma = center,
            borderLuma = border,
            backlit = backlit,
            strength = strength
        )
    }

    /** ARGB 픽셀 배열에서 밝기(Rec.601)를 뽑아 [analyze]로 넘깁니다. */
    fun analyzeRgba(pixels: IntArray, width: Int, height: Int): EnhanceAnalysis {
        if (width <= 0 || height <= 0) return EnhanceAnalysis.EMPTY
        val count = width * height
        if (pixels.size < count) return EnhanceAnalysis.EMPTY
        val luma = IntArray(count)
        for (i in 0 until count) {
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            luma[i] = (0.299 * r + 0.587 * g + 0.114 * b).roundToInt().coerceIn(0, 255)
        }
        return analyze(luma, width, height)
    }

    // ---------------------------------------------------------------- 화이트밸런스(그레이월드)

    /**
     * 그레이월드 화이트밸런스 이득입니다. R·G·B 평균을 전체 평균에 맞추도록 하고
     * [MIN_WB_GAIN]~[MAX_WB_GAIN]로 제한합니다(노란 조명처럼 한쪽 색이 치우친 사진을 중립으로).
     */
    fun grayWorldGains(sumR: Double, sumG: Double, sumB: Double, count: Int): FloatArray {
        if (count <= 0) return floatArrayOf(1f, 1f, 1f)
        val r = sumR / count
        val g = sumG / count
        val b = sumB / count
        val target = (r + g + b) / 3.0
        if (r < 1.0 || g < 1.0 || b < 1.0 || target < 1.0) return floatArrayOf(1f, 1f, 1f)
        fun gain(avg: Double): Float = (target / avg).toFloat().coerceIn(MIN_WB_GAIN, MAX_WB_GAIN)
        return floatArrayOf(gain(r), gain(g), gain(b))
    }

    /** ARGB 픽셀 배열의 채널 합으로 [grayWorldGains]를 계산합니다. */
    fun grayWorldGains(pixels: IntArray, count: Int = pixels.size): FloatArray {
        val n = min(count, pixels.size)
        if (n <= 0) return floatArrayOf(1f, 1f, 1f)
        var sr = 0L
        var sg = 0L
        var sb = 0L
        for (i in 0 until n) {
            val p = pixels[i]
            sr += (p shr 16) and 0xFF
            sg += (p shr 8) and 0xFF
            sb += p and 0xFF
        }
        return grayWorldGains(sr.toDouble(), sg.toDouble(), sb.toDouble(), n)
    }

    // ---------------------------------------------------------------- 모드별 보정값

    /**
     * [mode]와 [analysis], 화이트밸런스 이득([wb])으로 픽셀 보정 값을 정합니다.
     * OFF이거나 분석이 비어 있으면 아무것도 바꾸지 않는 값(항등)을 돌려줍니다.
     */
    fun params(
        mode: EnhanceMode,
        analysis: EnhanceAnalysis,
        wb: FloatArray = floatArrayOf(1f, 1f, 1f)
    ): EnhanceParams {
        if (mode == EnhanceMode.OFF) return EnhanceParams()
        val s = analysis.strength.coerceIn(0.20f, 0.90f)
        val mean = if (analysis.meanLuma.isFinite()) max(8.0, analysis.meanLuma) else TARGET_MEAN
        val brightGain = (TARGET_MEAN / mean).coerceIn(0.75, 1.60).toFloat()
        val docGain = (TARGET_DOC_MEAN / mean).coerceIn(0.80, 1.70).toFloat()
        val blend = when (mode) {
            EnhanceMode.OFF -> 0f
            EnhanceMode.NATURAL -> 0.55f
            EnhanceMode.CRISP_DOC -> 0.85f
            EnhanceMode.VIVID_FOOD -> 0.45f
        }
        val wbR = 1f + (wb.getOrElse(0) { 1f } - 1f) * blend
        val wbG = 1f + (wb.getOrElse(1) { 1f } - 1f) * blend
        val wbB = 1f + (wb.getOrElse(2) { 1f } - 1f) * blend
        return when (mode) {
            EnhanceMode.OFF -> EnhanceParams()
            EnhanceMode.NATURAL -> EnhanceParams(
                exposureGain = (1f + (brightGain - 1f) * 0.35f * s + 0.02f).coerceIn(0.92f, 1.28f),
                contrast = 1f + 0.10f * s,
                saturation = 1f + 0.08f * s,
                sharpen = 0.12f + 0.18f * s,
                wbR = wbR, wbG = wbG, wbB = wbB
            )
            EnhanceMode.CRISP_DOC -> EnhanceParams(
                exposureGain = (1f + (docGain - 1f) * 0.40f * s).coerceIn(0.95f, 1.32f),
                contrast = 1.08f + 0.16f * s,
                saturation = 0.92f,
                sharpen = 0.30f + 0.30f * s,
                wbR = wbR, wbG = wbG, wbB = wbB
            )
            EnhanceMode.VIVID_FOOD -> EnhanceParams(
                exposureGain = (1f + (brightGain - 1f) * 0.30f * s + 0.04f).coerceIn(0.95f, 1.30f),
                contrast = 1.05f + 0.12f * s,
                saturation = (1.12f + 0.28f * s).coerceAtMost(1.40f),
                sharpen = 0.15f + 0.20f * s,
                wbR = wbR, wbG = wbG, wbB = wbB
            )
        }
    }

    // ---------------------------------------------------------------- 픽셀 적용

    /**
     * ARGB 픽셀 배열에 [mode] 보정을 적용해 **새 배열**로 돌려줍니다(원본 배열은 그대로).
     * OFF·빈 배열·0 크기이면 원본을 복사한 배열을 그대로 돌려줍니다.
     */
    fun apply(
        pixels: IntArray,
        width: Int,
        height: Int,
        mode: EnhanceMode,
        analysis: EnhanceAnalysis? = null
    ): IntArray {
        val out = pixels.copyOf()
        if (mode == EnhanceMode.OFF || width <= 0 || height <= 0) return out
        val count = width * height
        if (count <= 0 || pixels.size < count) return out
        val resolved = analysis ?: analyzeRgba(pixels, width, height)
        val wb = grayWorldGains(pixels, count)
        val p = params(mode, resolved, wb)
        if (p.isIdentity) return out
        applyColors(out, count, p)
        if (p.sharpen > 0f && width >= 3 && height >= 3) {
            sharpen(out, width, height, p.sharpen.coerceIn(0f, 0.8f))
        }
        return out
    }

    private fun applyColors(pixels: IntArray, count: Int, p: EnhanceParams) {
        // 채널별 룩업: 화이트밸런스 → 노출 → 대비(중간점 128) 를 256칸 표로 미리 계산합니다.
        val lutR = IntArray(256)
        val lutG = IntArray(256)
        val lutB = IntArray(256)
        for (v in 0 until 256) {
            lutR[v] = adjustTone(v, p.wbR, p.exposureGain, p.contrast)
            lutG[v] = adjustTone(v, p.wbG, p.exposureGain, p.contrast)
            lutB[v] = adjustTone(v, p.wbB, p.exposureGain, p.contrast)
        }
        val sat = p.saturation
        for (i in 0 until count) {
            val px = pixels[i]
            val a = px and 0xFF000000.toInt()
            val r0 = lutR[(px shr 16) and 0xFF]
            val g0 = lutG[(px shr 8) and 0xFF]
            val b0 = lutB[px and 0xFF]
            var r = r0
            var g = g0
            var b = b0
            if (sat != 1f) {
                val luma = 0.299f * r0 + 0.587f * g0 + 0.114f * b0
                r = (luma + (r0 - luma) * sat).roundToInt().coerceIn(0, 255)
                g = (luma + (g0 - luma) * sat).roundToInt().coerceIn(0, 255)
                b = (luma + (b0 - luma) * sat).roundToInt().coerceIn(0, 255)
            }
            pixels[i] = a or (r shl 16) or (g shl 8) or b
        }
    }

    private fun adjustTone(v: Int, wb: Float, exposure: Float, contrast: Float): Int {
        var x = v * wb * exposure
        x = (x - 128f) * contrast + 128f
        return x.roundToInt().coerceIn(0, 255)
    }

    /**
     * 3×3 언샤프(가운데 + [amount]×(가운데 − 상하좌우 평균))를 제자리에서 적용합니다.
     * 위·아래 줄을 한 줄씩만 복사해 메모리를 아끼고, 가장자리는 안쪽 픽셀만 다듬습니다.
     */
    private fun sharpen(pixels: IntArray, width: Int, height: Int, amount: Float) {
        var above = IntArray(width) { pixels[it] }
        var center = IntArray(width)
        System.arraycopy(pixels, width, center, 0, width)
        for (y in 1 until height - 1) {
            val rowStart = y * width
            val belowStart = (y + 1) * width
            val outRow = IntArray(width)
            for (x in 0 until width) {
                val c = center[x]
                val left = center[if (x > 0) x - 1 else 0]
                val right = center[if (x < width - 1) x + 1 else width - 1]
                val up = above[x]
                val down = pixels[belowStart + x]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF
                val avgR = ((left shr 16 and 0xFF) + (right shr 16 and 0xFF) + (up shr 16 and 0xFF) + (down shr 16 and 0xFF)) / 4f
                val avgG = ((left shr 8 and 0xFF) + (right shr 8 and 0xFF) + (up shr 8 and 0xFF) + (down shr 8 and 0xFF)) / 4f
                val avgB = ((left and 0xFF) + (right and 0xFF) + (up and 0xFF) + (down and 0xFF)) / 4f
                val nr = (cr + amount * (cr - avgR)).roundToInt().coerceIn(0, 255)
                val ng = (cg + amount * (cg - avgG)).roundToInt().coerceIn(0, 255)
                val nb = (cb + amount * (cb - avgB)).roundToInt().coerceIn(0, 255)
                outRow[x] = (c and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
            }
            System.arraycopy(outRow, 0, pixels, rowStart, width)
            val newAbove = center
            val newCenter = IntArray(width)
            System.arraycopy(pixels, belowStart, newCenter, 0, width)
            above = newAbove
            center = newCenter
        }
    }
}
