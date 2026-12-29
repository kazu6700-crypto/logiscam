package com.brinworks.logiscam.util

import android.graphics.Bitmap
import com.brinworks.logiscam.core.PhotoQuality

/**
 * 사진 화질 설정(v0.5.3)을 실제 저장 파일에 반영하는 도우미입니다.
 *
 * - 해상도 상한([PhotoQuality.maxLongSidePx])을 넘을 때만 비율을 유지하며 줄입니다(고화질은 상한 없음).
 * - JPEG 압축 품질은 [PhotoQuality.jpegQuality]를 씁니다(고화질 95 / 표준 85 / 절약 72).
 * - 워터마크 없는 원본은 고화질일 때 카메라가 준 JPEG 바이트를 그대로 보존하고,
 *   표준·절약은 같은 해상도에 JPEG 품질만 맞춰 다시 묶습니다.
 */
object PhotoEncoder {

    /** 화질 상한에 맞춰 줄인 비트맵을 돌려줍니다. 줄일 필요가 없으면 [source] 자체를 그대로 돌려줍니다(복사 없음). */
    fun scaleIfNeeded(source: Bitmap, quality: PhotoQuality): Bitmap {
        val target = quality.scaledSize(source.width, source.height)
        if (target.width == source.width && target.height == source.height) return source
        return Bitmap.createScaledBitmap(source, target.width, target.height, true)
    }

    /** 비트맵을 이 화질의 JPEG 품질로 묶습니다. */
    fun encodeJpeg(bitmap: Bitmap, quality: PhotoQuality): ByteArray =
        ZipReportWriter.jpegBytes(bitmap, quality.jpegQuality)

    /**
     * 워터마크 없는 원본 JPEG 바이트입니다.
     * [scaledFromCamera]가 참이면(카메라가 준 프레임을 그대로 씀) 고화질일 때만 카메라 바이트를 보존하고,
     * 표준·절약은 같은 해상도에 JPEG 품질만 맞춰 다시 묶습니다.
     */
    fun originalJpegBytes(
        cameraBytes: ByteArray,
        scaled: Bitmap,
        scaledFromCamera: Boolean,
        quality: PhotoQuality
    ): ByteArray = if (quality == PhotoQuality.HIGH && scaledFromCamera) cameraBytes else encodeJpeg(scaled, quality)
}
