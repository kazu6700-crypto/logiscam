package com.brinworks.logiscam

import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 메인 화면이 최소 생성 경로(onCreate)에서 예외 없이 뜨고, 시트(스탬프·더보기)와 오른쪽 스택 버튼이 있는지 확인합니다. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivitySmokeTest {
    @Test
    fun mainActivityCreates() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        assertNotNull(activity.findViewById<View>(R.id.bottomDock))
        assertNotNull(activity.findViewById<View>(R.id.rightStack))
    }

    @Test
    fun stampAndMoreSheetsOpenWithoutCrash() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        activity.findViewById<View>(R.id.btnStamp).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        activity.findViewById<View>(R.id.btnMore).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun quickGridAndQuickStampButtonsClickWithoutCrash() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        activity.findViewById<View>(R.id.btnQuickStamp).performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** v0.4.5 (P3): 날짜 모드에서 비활성 세그먼트(`사진 측정`·`AR 줄자`)도 하단 스크림 위에서 밝게 보입니다. */
    @Test
    fun inactiveModeSegmentsUseBrightDockLabelColor() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        val bright = ContextCompat.getColor(activity, R.color.dock_label)
        assertEquals(bright, activity.findViewById<TextView>(R.id.btnModePhoto).currentTextColor)
        assertEquals(bright, activity.findViewById<TextView>(R.id.btnModeAr).currentTextColor)
        assertEquals(bright, activity.findViewById<TextView>(R.id.btnModeVideo).currentTextColor)
        // 선택된 `날짜` 세그먼트는 흰 글자 그대로입니다.
        assertEquals(ContextCompat.getColor(activity, R.color.white), activity.findViewById<TextView>(R.id.btnModeDate).currentTextColor)
    }

    /** v0.5.0: 하단 세그먼트에서 `동영상` 탭을 누르면 뷰파인더와 빨간 녹화 버튼으로 바뀌고, `날짜`로 돌아오면 원래대로 돌아옵니다. */
    @Test
    fun videoModeTabSwitchesPreviewerAndShutterWithoutCrash() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        activity.findViewById<View>(R.id.btnModeVideo).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.videoPreviewView).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.previewView).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.btnShutter).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.btnVideoShutter).visibility)
        assertEquals(
            ContextCompat.getColor(activity, R.color.white),
            activity.findViewById<TextView>(R.id.btnModeVideo).currentTextColor
        )
        // 카메라 권한이 없으면 녹화 버튼은 비활성・화질 칩/배지는 숨김
        assertFalse(activity.findViewById<View>(R.id.btnVideoShutter).isEnabled)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.btnVideoQuality).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.tvRecElapsed).visibility)

        // 날짜 탭으로 돌아오기
        activity.findViewById<View>(R.id.btnModeDate).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.previewView).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.videoPreviewView).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.btnShutter).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.btnVideoShutter).visibility)
    }
}
