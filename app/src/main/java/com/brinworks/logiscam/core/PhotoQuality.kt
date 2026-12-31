package com.brinworks.logiscam.core

import kotlin.math.max
import kotlin.math.roundToInt

/** 사진의 픽셀 크기입니다(가로×세로). */
data class PhotoSize(val width: Int, val height: Int) {
    val longSide: Int get() = max(width, height)
}

/**
 * 사진 화질 3단계입니다. (v0.5.3 — 대표님 지시 "화질조정 기능도 넣어줘")
 *
 * - **고화질**: 해상도 상한 없음(카메라가 주는 가장 큰 4:3 원본) · JPEG 95
 * - **표준**(기본): 장축 최대 2560px · JPEG 85 — 일반 업무 기록용
 * - **절약**: 장축 최대 1920px · JPEG 72 — 카톡·드라이브에 대량으로 올릴 때 가벼운 용량
 *
 * 촬영 해상도는 ImageCapture에 [captureTargetWidth]×[captureTargetHeight](4:3, 가로 기준)를 요청해
 * 카메라가 가진 값 중 가장 가까운 해상도를 고르게 하고, 그래도 상한을 넘으면 저장 전에 비율을 유지하며 줄입니다.
 * 선택값은 SharedPreferences("logiscam")의 `photo_quality`에 이름(HIGH/STANDARD/ECONOMY)으로 저장합니다.
 */
enum class PhotoQuality(
    val labelKo: String,
    val labelEn: String,
    val labelZh: String,
    val labelMn: String,
    /** 저장 JPEG 압축 품질(0~100) */
    val jpegQuality: Int,
    /** 저장 사진 장축의 최대 픽셀. null이면 제한 없음(원본 해상도) */
    val maxLongSidePx: Int?,
    /** ImageCapture에 요청할 촬영 해상도(가로×세로, 4:3) */
    val captureTargetWidth: Int,
    val captureTargetHeight: Int
) {
    HIGH("고화질", "High", "高清", "Өндөр", jpegQuality = 95, maxLongSidePx = null, captureTargetWidth = 8000, captureTargetHeight = 6000),
    STANDARD("표준", "Standard", "标准", "Стандарт", jpegQuality = 85, maxLongSidePx = 2560, captureTargetWidth = 2560, captureTargetHeight = 1920),
    ECONOMY("절약", "Saver", "经济", "Хэмнэлттэй", jpegQuality = 72, maxLongSidePx = 1920, captureTargetWidth = 1600, captureTargetHeight = 1200);

    fun label(language: AppLanguage): String = when (language) {
        AppLanguage.KOREAN -> labelKo
        AppLanguage.ENGLISH -> labelEn
        AppLanguage.CHINESE -> labelZh
        AppLanguage.MONGOLIAN -> labelMn
    }

    /**
     * [width]×[height] 사진을 이 화질의 장축 상한에 맞춘 크기로 바꿉니다.
     * 비율은 그대로 두고, 이미 상한 이하이거나 상한이 없으면(고화질) 원래 크기를 돌려줍니다.
     */
    fun scaledSize(width: Int, height: Int): PhotoSize {
        if (width <= 0 || height <= 0) return PhotoSize(width.coerceAtLeast(0), height.coerceAtLeast(0))
        val cap = maxLongSidePx ?: return PhotoSize(width, height)
        val longSide = max(width, height)
        if (longSide <= cap) return PhotoSize(width, height)
        val factor = cap.toDouble() / longSide
        return PhotoSize(
            max(1, (width * factor).roundToInt()),
            max(1, (height * factor).roundToInt())
        )
    }

    companion object {
        const val PREFS_KEY = "photo_quality"
        val DEFAULT: PhotoQuality = STANDARD

        /** 저장된 이름을 복원합니다. 모르는 값·null이면 기본(표준)입니다. */
        fun fromName(name: String?): PhotoQuality =
            entries.firstOrNull { it.name == name } ?: DEFAULT

        /** 화질을 다음 단계로 돌 때의 순서: 고화질 → 표준 → 절약 → 고화질 */
        fun next(current: PhotoQuality): PhotoQuality =
            entries[(current.ordinal + 1) % entries.size]
    }
}
