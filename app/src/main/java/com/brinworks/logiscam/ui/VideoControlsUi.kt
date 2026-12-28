package com.brinworks.logiscam.ui

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.RecordingState
import com.brinworks.logiscam.core.RecordingTimeline

/**
 * 동영상 모드 컨트롤(녹화/정지 버튼·일시정지/재개·경과 시간 배지·화질 칩·스탬프 자리)의
 * 화면 상태를 한 곳에서 맞춥니다. (v0.5.0)
 *
 * - MainActivity의 `updateVideoControls()`와 Robolectric 레이아웃 테스트가 같은 함수를 써서
 *   화면과 검증이 어긋나지 않습니다.
 * - 녹화 중에는 스탬프 편집 버튼(`btnStamp`·`btnQuickStamp`)을 INVISIBLE로 숨기고
 *   같은 자리의 일시정지/재개 버튼(`btnVideoPause`)을 보여 줍니다(스탬프는 녹화 시작 시점 값 고정).
 */
object VideoControlsUi {

    data class State(
        val isVideo: Boolean,
        val hasCameraPermission: Boolean,
        val videoConnected: Boolean,
        val videoStarting: Boolean,
        val videoBusy: Boolean,
        val recordingState: RecordingState,
        val qualityLabel: String,
        val elapsedMs: Long,
        val isFinishing: Boolean = false
    )

    fun bind(
        state: State,
        btnVideoShutter: VideoShutterButton,
        btnVideoPause: View,
        ivVideoPauseIcon: ImageView,
        tvVideoPauseLabel: TextView,
        tvRecElapsed: TextView,
        btnVideoQuality: TextView,
        btnStamp: View,
        btnQuickStamp: View
    ) {
        val active = state.recordingState == RecordingState.RECORDING ||
            state.recordingState == RecordingState.PAUSED
        val paused = state.recordingState == RecordingState.PAUSED
        val ctx = btnVideoQuality.context

        btnVideoQuality.visibility =
            if (state.isVideo && state.hasCameraPermission) View.VISIBLE else View.GONE
        btnVideoQuality.text = state.qualityLabel
        btnVideoQuality.contentDescription = ctx.getString(R.string.video_quality_desc, state.qualityLabel)
        btnVideoQuality.isEnabled = !active && !state.videoBusy
        btnVideoQuality.alpha = if (active || state.videoBusy) 0.45f else 1f

        tvRecElapsed.visibility = if (state.isVideo && active) View.VISIBLE else View.GONE
        if (state.isVideo && active) {
            tvRecElapsed.text = RecordingTimeline.formatElapsed(state.elapsedMs)
        }

        btnVideoShutter.visibility = if (state.isVideo) View.VISIBLE else View.GONE
        btnVideoShutter.recording = active
        btnVideoShutter.paused = paused
        btnVideoShutter.busy = state.videoBusy
        btnVideoShutter.isEnabled = state.hasCameraPermission &&
            (state.videoConnected || state.videoStarting) &&
            !state.videoBusy && !state.isFinishing
        btnVideoShutter.alpha = if (btnVideoShutter.isEnabled || active) 1f else 0.4f
        btnVideoShutter.contentDescription =
            ctx.getString(if (active) R.string.video_stop_desc else R.string.video_record_desc)

        btnVideoPause.visibility = if (state.isVideo && active) View.VISIBLE else View.GONE
        ivVideoPauseIcon.setImageResource(if (paused) R.drawable.ic_play else R.drawable.ic_pause)
        tvVideoPauseLabel.text = ctx.getString(
            if (paused) R.string.video_resume_label else R.string.video_pause_label
        )
        btnVideoPause.contentDescription =
            ctx.getString(if (paused) R.string.video_resume_desc else R.string.video_pause_desc)
        btnVideoPause.isEnabled = !state.videoBusy
        btnVideoPause.alpha = if (state.videoBusy) 0.45f else 1f

        if (state.isVideo && active) {
            btnStamp.visibility = View.INVISIBLE
            btnQuickStamp.visibility = View.INVISIBLE
        } else {
            btnStamp.visibility = View.VISIBLE
            if (state.isVideo) btnQuickStamp.visibility = View.VISIBLE
        }
    }
}
