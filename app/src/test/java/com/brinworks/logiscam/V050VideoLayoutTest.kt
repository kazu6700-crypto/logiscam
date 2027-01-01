package com.brinworks.logiscam

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.RecordingState
import com.brinworks.logiscam.ui.VideoControlsUi
import com.brinworks.logiscam.ui.VideoShutterButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v0.5.0 동영상 타임스탬프 녹화 — 레이아웃 계약·컨트롤 상태·권한 테스트(Robolectric).
 *
 * - 모드 세그먼트(`동영상 | 날짜 | 사진 측정`, v0.6.0 AR 줄자 제거로 3탭)와 384dp 폭에서 글자 잘림 없음
 * - 동영상 모드 UI(TextureView 미리보기·빨간 녹화 버튼·일시정지/재개·경과 시간 배지·화질 칩)와 기본 숨김
 * - `VideoControlsUi.bind` 상태 전이(IDLE → RECORDING → PAUSED → FINISHING → 비동영상 모드)
 * - 동영상 저장 완료 시트 레이아웃(VideoView 미리보기·이름/메타·공유/닫기)
 * - 권한: RECORD_AUDIO 추가(v0.5.0) → v0.5.2에서 INTERNET·위치 권한 추가, 검증 당시 버전 0.5.2(14)
 * - v0.6.0: AR 줄자 제거 → 3탭, versionCode 17 / 0.6.0
 * - v0.6.1: 뒤로가기 시 촬영 목록 즉시 초기화, versionCode 18 / 0.6.1
 * - v0.6.2: 날짜(워터마크) 사진은 갤러리에 1장만 저장, versionCode 19 / 0.6.2
 * - v0.6.3: 날짜 촬영 직후 촬영 결과 시트 자동 열림 제거(저장 스낵만), versionCode 20 / 0.6.3
 * - v0.6.4: 중국어(간체) 지원·상단바 언어 선택 칩, versionCode 21 / 0.6.4
 * - v0.6.5: PRO 구독 게이트(상단 PRO 배지·안내 시트·일괄 보고서/자동 폴더 잠금), versionCode 22 / 0.6.5
 * - v0.6.6: 주소 언어 불일치 수정(Geocoder가 앱 언어 로캘로 요청·캐시 언어 태그), versionCode 23 / 0.6.6
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
class V050VideoLayoutTest {

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun inflate(layout: Int): View = LayoutInflater.from(themed()).inflate(layout, null)

    private fun px(ctx: Context, dp: Int): Int =
        (dp * ctx.resources.displayMetrics.density).toInt()

    private fun layoutAt(root: View, widthDp: Int, heightDp: Int, ctx: Context) {
        val w = px(ctx, widthDp)
        val h = px(ctx, heightDp)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
    }

    @Test
    fun modeSegmentHasThreeTabsInVideoDatePhotoOrder() {
        val root = inflate(R.layout.activity_main)
        val video = root.findViewById<TextView>(R.id.btnModeVideo)
        val date = root.findViewById<TextView>(R.id.btnModeDate)
        val photo = root.findViewById<TextView>(R.id.btnModePhoto)
        assertEquals("동영상", video.text.toString())
        assertEquals("날짜", date.text.toString())
        assertEquals("사진 측정", photo.text.toString())

        val segment = video.parent as LinearLayout
        assertNotNull(segment)
        val order = (0 until segment.childCount).map { segment.getChildAt(it).id }
        // v0.6.0: AR 줄자 탭을 지워 3탭만 남습니다.
        assertEquals(3, segment.childCount)
        assertEquals(listOf(R.id.btnModeVideo, R.id.btnModeDate, R.id.btnModePhoto), order)
        // 3탭 모두 같은 가중치(1)로 폭을 나눕니다.
        for (id in order) {
            val btn = root.findViewById<View>(id)
            val lp = btn.layoutParams as LinearLayout.LayoutParams
            assertEquals("${root.resources.getResourceEntryName(id)} weight", 1f, lp.weight, 0.001f)
        }
    }

    @Test
    fun threeSegmentTabsFitOnA33WidthWithoutClippingText() {
        val root = inflate(R.layout.activity_main)
        val ctx = root.context
        layoutAt(root, 384, 780, ctx)
        val segment = root.findViewById<View>(R.id.btnModeVideo).parent as LinearLayout
        val tabIds = listOf(R.id.btnModeVideo, R.id.btnModeDate, R.id.btnModePhoto)
        val widths = tabIds.map { root.findViewById<TextView>(it).width }
        assertTrue("all tabs must be laid out: $widths", widths.all { it > 0 })
        // 같은 가중치라 폭이 1px 이내로 같습니다.
        assertTrue(widths.all { kotlin.math.abs(it - widths[0]) <= 1 })
        for (id in tabIds) {
            val tab = root.findViewById<TextView>(id)
            val textWidth = tab.paint.measureText(tab.text.toString())
            val name = root.resources.getResourceEntryName(id)
            assertTrue(
                "$name text '${tab.text}' ($textWidth px) must fit in ${tab.width} px",
                textWidth <= tab.width + 1f
            )
            assertTrue("$name must be single line", tab.lineCount <= 1)
        }
        assertTrue("segment row must fit inside dock width", segment.width <= root.width)
    }

    @Test
    fun videoUiElementsExistAndStartHiddenInDefaultDateMode() {
        val root = inflate(R.layout.activity_main)
        val videoPreview = root.findViewById<View>(R.id.videoPreviewView)
        assertTrue(videoPreview is android.view.TextureView)
        assertEquals(View.GONE, videoPreview.visibility)

        val shutter = root.findViewById<VideoShutterButton>(R.id.btnVideoShutter)
        assertNotNull(shutter)
        assertEquals(View.GONE, shutter.visibility)
        assertFalse(shutter.recording)
        assertFalse(shutter.busy)
        assertTrue(shutter.isClickable)

        val pause = root.findViewById<View>(R.id.btnVideoPause)
        assertNotNull(pause)
        assertEquals(View.GONE, pause.visibility)
        assertNotNull(root.findViewById<View>(R.id.ivVideoPauseIcon))
        val pauseLabel = root.findViewById<TextView>(R.id.tvVideoPauseLabel)
        assertEquals("일시정지", pauseLabel.text.toString())

        val recBadge = root.findViewById<TextView>(R.id.tvRecElapsed)
        assertEquals(View.GONE, recBadge.visibility)
        assertTrue("badge text must be MM:SS", recBadge.text.toString().matches(Regex("\\d{2}:\\d{2}")))
        assertNotNull("recording badge needs the red dot", recBadge.compoundDrawablesRelative[0])

        val quality = root.findViewById<TextView>(R.id.btnVideoQuality)
        assertEquals(View.GONE, quality.visibility)
        assertEquals("720P", quality.text.toString())
        assertTrue(quality.isClickable)
        assertEquals(ContextCompat.getDrawable(root.context, R.drawable.bg_glass_pill)?.javaClass, quality.background?.javaClass)

        // 기존 사진 셔터·스탬프·모드 버튼은 그대로 있습니다.
        assertNotNull(root.findViewById<View>(R.id.btnShutter))
        assertNotNull(root.findViewById<View>(R.id.btnStamp))
        assertNotNull(root.findViewById<View>(R.id.rightStack))
        assertNotNull(root.findViewById<View>(R.id.zoomBar))
    }

    private fun bind(root: View, state: VideoControlsUi.State) {
        VideoControlsUi.bind(
            state = state,
            btnVideoShutter = root.findViewById(R.id.btnVideoShutter),
            btnVideoPause = root.findViewById(R.id.btnVideoPause),
            ivVideoPauseIcon = root.findViewById<ImageView>(R.id.ivVideoPauseIcon),
            tvVideoPauseLabel = root.findViewById(R.id.tvVideoPauseLabel),
            tvRecElapsed = root.findViewById(R.id.tvRecElapsed),
            btnVideoQuality = root.findViewById(R.id.btnVideoQuality),
            btnStamp = root.findViewById(R.id.btnStamp),
            btnQuickStamp = root.findViewById(R.id.btnQuickStamp)
        )
    }

    private fun state(
        isVideo: Boolean = true,
        permission: Boolean = true,
        connected: Boolean = true,
        starting: Boolean = false,
        busy: Boolean = false,
        recording: RecordingState = RecordingState.IDLE,
        quality: String = "720P",
        elapsedMs: Long = 0L,
        finishing: Boolean = false
    ) = VideoControlsUi.State(
        isVideo = isVideo,
        hasCameraPermission = permission,
        videoConnected = connected,
        videoStarting = starting,
        videoBusy = busy,
        recordingState = recording,
        qualityLabel = quality,
        elapsedMs = elapsedMs,
        isFinishing = finishing
    )

    @Test
    fun controlsBinder_idleShowsRedRecordButtonQualityChipAndStamp() {
        val root = inflate(R.layout.activity_main)
        bind(root, state())
        val shutter = root.findViewById<VideoShutterButton>(R.id.btnVideoShutter)
        val pause = root.findViewById<View>(R.id.btnVideoPause)
        val recBadge = root.findViewById<TextView>(R.id.tvRecElapsed)
        val quality = root.findViewById<TextView>(R.id.btnVideoQuality)

        assertEquals(View.VISIBLE, shutter.visibility)
        assertFalse(shutter.recording)
        assertFalse(shutter.paused)
        assertFalse(shutter.busy)
        assertTrue(shutter.isEnabled)
        assertEquals("동영상 녹화 시작", shutter.contentDescription.toString())

        assertEquals(View.VISIBLE, quality.visibility)
        assertEquals("720P", quality.text.toString())
        assertTrue(quality.isEnabled)
        assertEquals(1f, quality.alpha, 0.001f)
        assertEquals("동영상 화질 · 720P", quality.contentDescription.toString())

        assertEquals(View.GONE, pause.visibility)
        assertEquals(View.GONE, recBadge.visibility)
        // 녹화 전에는 스탬프 편집 버튼이 보입니다.
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.btnStamp).visibility)
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.btnQuickStamp).visibility)
    }

    @Test
    fun controlsBinder_recordingShowsSquareStopPauseBadgeAndLocksStampQuality() {
        val root = inflate(R.layout.activity_main)
        bind(root, state(recording = RecordingState.RECORDING, elapsedMs = 12_900L))
        val shutter = root.findViewById<VideoShutterButton>(R.id.btnVideoShutter)
        val pause = root.findViewById<View>(R.id.btnVideoPause)
        val pauseLabel = root.findViewById<TextView>(R.id.tvVideoPauseLabel)
        val recBadge = root.findViewById<TextView>(R.id.tvRecElapsed)
        val quality = root.findViewById<TextView>(R.id.btnVideoQuality)

        assertEquals(View.VISIBLE, shutter.visibility)
        assertTrue("recording turns the red circle into a stop square", shutter.recording)
        assertFalse(shutter.paused)
        assertTrue(shutter.isEnabled)
        assertEquals("녹화 정지", shutter.contentDescription.toString())

        assertEquals(View.VISIBLE, pause.visibility)
        assertEquals("일시정지", pauseLabel.text.toString())
        assertEquals("일시정지", pause.contentDescription.toString())
        assertEquals(View.VISIBLE, recBadge.visibility)
        assertEquals("00:12", recBadge.text.toString())

        assertFalse("quality cannot change while recording", quality.isEnabled)
        assertEquals(0.45f, quality.alpha, 0.001f)
        // 녹화 중에는 스탬프 편집 자리가 숨고 그 자리에 일시정지 버튼이 뜹니다.
        assertEquals(View.INVISIBLE, root.findViewById<View>(R.id.btnStamp).visibility)
        assertEquals(View.INVISIBLE, root.findViewById<View>(R.id.btnQuickStamp).visibility)
    }

    @Test
    fun controlsBinder_pausedShowsResumeAndFinishingShowsBusyArc() {
        val root = inflate(R.layout.activity_main)
        bind(root, state(recording = RecordingState.PAUSED, elapsedMs = 65_000L))
        val shutter = root.findViewById<VideoShutterButton>(R.id.btnVideoShutter)
        val pause = root.findViewById<View>(R.id.btnVideoPause)
        val pauseLabel = root.findViewById<TextView>(R.id.tvVideoPauseLabel)
        val recBadge = root.findViewById<TextView>(R.id.tvRecElapsed)
        assertEquals(View.VISIBLE, pause.visibility)
        assertEquals("계속", pauseLabel.text.toString())
        assertEquals("계속 녹화", pause.contentDescription.toString())
        assertTrue(shutter.recording)
        assertTrue(shutter.paused)
        assertEquals("01:05", recBadge.text.toString())

        bind(root, state(recording = RecordingState.FINISHING, busy = true, elapsedMs = 65_000L))
        assertTrue(shutter.busy)
        assertFalse(shutter.recording)
        assertEquals(View.GONE, pause.visibility)
        assertEquals(View.GONE, recBadge.visibility)
        assertFalse(root.findViewById<View>(R.id.btnVideoQuality).isEnabled)

        bind(root, state(recording = RecordingState.IDLE, elapsedMs = 0L))
        assertFalse(shutter.busy)
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.btnStamp).visibility)
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.btnQuickStamp).visibility)
    }

    @Test
    fun controlsBinder_nonVideoModeHidesAllVideoControlsAndDisabledWithoutPermission() {
        val root = inflate(R.layout.activity_main)
        bind(root, state(isVideo = false))
        assertEquals(View.GONE, root.findViewById<View>(R.id.btnVideoShutter).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.btnVideoQuality).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.btnVideoPause).visibility)
        assertEquals(View.GONE, root.findViewById<View>(R.id.tvRecElapsed).visibility)
        assertEquals(View.VISIBLE, root.findViewById<View>(R.id.btnStamp).visibility)

        // 카메라 권한이 없으면 녹화 버튼은 비활성(40%)이고 화질 칩은 숨습니다.
        bind(root, state(permission = false, connected = false))
        val shutter = root.findViewById<VideoShutterButton>(R.id.btnVideoShutter)
        assertFalse(shutter.isEnabled)
        assertEquals(0.4f, shutter.alpha, 0.001f)
        assertEquals(View.GONE, root.findViewById<View>(R.id.btnVideoQuality).visibility)

        // 세션 연결 전(여는 중)에도 비활성입니다.
        bind(root, state(connected = false, starting = true))
        assertTrue(shutter.isEnabled)
        bind(root, state(connected = false, starting = false))
        assertFalse(shutter.isEnabled)
    }

    @Test
    fun videoResultSheetHasVideoPreviewMetaShareAndClose() {
        val view = inflate(R.layout.sheet_video_result)
        val video = view.findViewById<VideoView>(R.id.vvVideoResult)
        assertNotNull(video)
        assertNotNull(view.findViewById<View>(R.id.videoResultRoot))
        for (id in listOf(
            R.id.tvVideoResultTitle, R.id.tvVideoResultName, R.id.tvVideoResultMeta,
            R.id.tvVideoResultLocation, R.id.btnVideoShare, R.id.btnVideoClose, R.id.btnVideoResultClose
        )) {
            assertNotNull("view ${view.resources.getResourceEntryName(id)} missing", view.findViewById<View>(id))
        }
        val share = view.findViewById<TextView>(R.id.btnVideoShare)
        assertEquals("공유", share.text.toString())
        val close = view.findViewById<TextView>(R.id.btnVideoClose)
        assertEquals("닫기", close.text.toString())
        val title = view.findViewById<TextView>(R.id.tvVideoResultTitle)
        assertEquals("동영상 저장 완료", title.text.toString())
        val location = view.findViewById<TextView>(R.id.tvVideoResultLocation)
        assertTrue(location.text.contains("Movies/LogiScam"))
    }

    @Test
    fun manifestAddsInternetAndLocationForAddressStamp_versionsAreV052() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getPackageInfo(
            context.packageName, PackageManager.GET_PERMISSIONS
        )
        val permissions = info.requestedPermissions?.toSet() ?: emptySet()
        assertTrue("CAMERA required", "android.permission.CAMERA" in permissions)
        assertTrue("v0.5.0 needs RECORD_AUDIO for video audio", "android.permission.RECORD_AUDIO" in permissions)
        // v0.5.2: 역지오코딩(Geocoder)용 인터넷과 스탬프 주소용 위치 권한을 엽니다(광고 SDK는 없음).
        assertTrue("v0.5.2 needs INTERNET for reverse geocoding", "android.permission.INTERNET" in permissions)
        assertTrue("v0.5.2 needs COARSE location for address stamp", "android.permission.ACCESS_COARSE_LOCATION" in permissions)
        assertTrue("v0.5.2 needs FINE location for address stamp", "android.permission.ACCESS_FINE_LOCATION" in permissions)
        // v0.9.2: Google OAuth 맞춤 URI 스킴 설정 + AndroidManifest 리다이렉트 path 수정 + 촬영 결과 시트 사진 스와이프 — 앞 버전 기능 모두 포함.
        assertEquals("0.9.2", info.versionName)
        @Suppress("DEPRECATION")
        assertEquals(29, info.versionCode)
    }

    @Test
    fun recordRedToken_andVideoChipBackgroundsAreAvailable() {
        val root = inflate(R.layout.activity_main)
        val ctx = root.context
        assertEquals(0xFFFF453A.toInt(), ContextCompat.getColor(ctx, R.color.record_red))
        val quality = root.findViewById<TextView>(R.id.btnVideoQuality)
        assertNotNull(quality.background)
        assertNotNull(root.findViewById<TextView>(R.id.tvRecElapsed).background)
        // 화질 칩 글자는 흰색 불드입니다.
        assertEquals(ContextCompat.getColor(ctx, R.color.white), quality.currentTextColor)
    }
}
