package com.brinworks.logiscam.core

/**
 * 스탬프(워터마크) 글자 크기 5단계입니다. (v0.4.4)
 *
 * - 기본은 보통(MEDIUM)이며, 사진 폭 W에 비례한 기본 비율에 [scale]을 곱해 그립니다.
 * - 선택값은 SharedPreferences("logiscam")의 `wm_text_size`에 단계(0~4)로 로컬 저장합니다.
 * - 5단계 모두 미리보기·저장 사진·PDF(워터마크가 구워진 사진)에 같은 배율로 반영됩니다.
 */
enum class StampSize(
    val step: Int,
    private val labelKo: String,
    private val labelEn: String,
    private val labelZh: String,
    private val labelMn: String,
    val scale: Float
) {
    XSMALL(0, "아주 작게", "Tiny", "极小", "Хэт жижиг", 0.72f),
    SMALL(1, "작게", "Small", "小", "Жижиг", 0.86f),
    MEDIUM(2, "보통", "Normal", "普通", "Хэвийн", 1.0f),
    LARGE(3, "크게", "Large", "大", "Том", 1.15f),
    XLARGE(4, "아주 크게", "Extra large", "特大", "Хэт том", 1.32f);

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> labelKo
        AppLanguage.ENGLISH -> labelEn
        AppLanguage.CHINESE -> labelZh
        AppLanguage.MONGOLIAN -> labelMn
    }

    companion object {
        const val PREFS_KEY = "wm_text_size"

        val DEFAULT: StampSize = MEDIUM

        /** 저장된 단계(0~4)를 읽습니다. null·범위 밖이면 기본(보통)으로 돌아갑니다. */
        fun fromStep(step: Int?): StampSize = entries.firstOrNull { it.step == step } ?: DEFAULT
    }
}
