package com.brinworks.logiscam

import android.os.Looper
import android.view.View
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
}
