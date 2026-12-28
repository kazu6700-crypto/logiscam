package com.brinworks.logiscam.core

/**
 * 동영상 모드의 TextureView 미리보기를 화면에 가득 채우면서 비율을 유지하는(가운데 크롭) 배율입니다. (v0.5.0)
 * 버퍼 크기는 회전 뒤의 세로 방향(예: 720×1280)을 넣습니다.
 */
object VideoPreviewTransform {

    fun centerCropScale(viewWidth: Int, viewHeight: Int, bufferWidth: Int, bufferHeight: Int): Float {
        if (viewWidth <= 0 || viewHeight <= 0 || bufferWidth <= 0 || bufferHeight <= 0) return 1f
        val scaleX = viewWidth.toFloat() / bufferWidth.toFloat()
        val scaleY = viewHeight.toFloat() / bufferHeight.toFloat()
        return maxOf(scaleX, scaleY)
    }

    /** 카메라 버퍼(가로 센서 크기)를 세로로 볼 때의 회전 뒤 버퍼 크기입니다. */
    fun portraitBuffer(cameraWidth: Int, cameraHeight: Int): VideoSize {
        val w = maxOf(cameraWidth, cameraHeight)
        val h = minOf(cameraWidth, cameraHeight)
        return VideoSize(h, w)
    }
}
