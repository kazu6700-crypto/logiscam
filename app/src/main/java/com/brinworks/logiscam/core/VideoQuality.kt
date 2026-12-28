package com.brinworks.logiscam.core

/** 가로·세로 픽셀 크기입니다. 순수 Kotlin이라 단위 테스트에서 씁니다. */
data class VideoSize(val width: Int, val height: Int) {
    val longSide: Int get() = maxOf(width, height)
    val shortSide: Int get() = minOf(width, height)
    val area: Long get() = width.toLong() * height.toLong()
    val aspectRatio: Float get() = if (shortSide <= 0) 0f else longSide.toFloat() / shortSide
}

/**
 * 동영상 화질 3단계입니다. (v0.5.0 — 동영상 타임스탬프 녹화)
 *
 * - 녹화 영상은 세로(Portrait) 프레임입니다: 540P = 540×960, 720P = 720×1280, 1080P = 1080×1920.
 * - 카메라 센서에서 찾는 버퍼 크기는 같은 비율의 가로 크기입니다: 960×540, 1280×720, 1920×1080.
 * - 기본은 720P이며 SharedPreferences("logiscam")의 `video_quality`에 이름(P540/P720/P1080)으로 저장합니다.
 */
enum class VideoQuality(
    val label: String,
    val shortSide: Int,
    val longSide: Int,
    val bitrate: Int
) {
    P540("540P", 540, 960, 4_000_000),
    P720("720P", 720, 1280, 8_000_000),
    P1080("1080P", 1080, 1920, 16_000_000);

    /** 인코더에 넣는 세로 프레임 크기입니다. 예 720P → 720×1280 */
    fun portraitSize(): VideoSize = VideoSize(shortSide, longSide)

    /** 카메라에서 고를 가로 버퍼 크기입니다. 예 720P → 1280×720 */
    fun landscapeSize(): VideoSize = VideoSize(longSide, shortSide)

    fun size(portrait: Boolean): VideoSize = if (portrait) portraitSize() else landscapeSize()

    companion object {
        const val PREFS_KEY = "video_quality"
        const val FPS = 30
        const val I_FRAME_INTERVAL_SEC = 1
        val DEFAULT: VideoQuality = P720

        /** 저장된 이름을 복원합니다. 모르는 값·null이면 기본(720P)입니다. */
        fun fromName(name: String?): VideoQuality =
            entries.firstOrNull { it.name == name } ?: DEFAULT

        /** 표시 라벨(540P/720P/1080P)을 대소문자 구분 없이 복원합니다. */
        fun fromLabel(label: String?): VideoQuality =
            entries.firstOrNull { it.label.equals(label?.trim(), ignoreCase = true) } ?: DEFAULT

        /** 화질 칩을 누를 때 다음 화질: 540P → 720P → 1080P → 540P */
        fun next(current: VideoQuality): VideoQuality =
            entries[(current.ordinal + 1) % entries.size]
    }
}
