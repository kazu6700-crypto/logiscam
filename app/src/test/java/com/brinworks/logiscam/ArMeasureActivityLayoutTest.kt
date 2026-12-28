package com.brinworks.logiscam

import android.view.View
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * AR 줄자 화면 레이아웃 인플레이션·뷰 바인딩 안전성 회귀 테스트입니다.
 * v0.4.0에서 이 화면에 들어가자마자 앱이 강제 종료되던 문제를 잡기 위해 추가했습니다.
 * v0.4.3에서는 오류 카드의 원인 코드(tvArStateCode·tvArUnsupportedCode)와 `다시 시도`(btnArRetry) 계약을 함께 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArMeasureActivityLayoutTest {

    @Test
    fun arMeasureActivityCreatesAndBindsAllViews() {
        val controller = Robolectric.buildActivity(ARMeasureActivity::class.java).create()
        val activity = controller.get()
        assertNotNull(activity)
        val ids = listOf(
            R.id.arSurface, R.id.arOverlay, R.id.tvArLiveLength, R.id.tvArLiveSub,
            R.id.tvArStatus, R.id.btnArFallbackPhoto, R.id.btnArUndo, R.id.btnArClear,
            R.id.btnArSnapshot, R.id.btnArBack, R.id.btnArHelp, R.id.arStateCard,
            R.id.tvArStateTitle, R.id.tvArStateDesc, R.id.tvArStateCode, R.id.btnArStateRetry, R.id.arUnsupportedPanel,
            R.id.tvArUnsupportedTitle, R.id.tvArUnsupportedBody, R.id.tvArUnsupportedCode,
            R.id.btnArToPhoto, R.id.btnArUnsupportedClose, R.id.btnArRetry
        )
        for (id in ids) {
            assertNotNull("view $id missing", activity.findViewById<View>(id))
        }
    }

    @Test
    fun transientErrorCardShowsTechnicalCodeAndRetryButton() {
        val activity = Robolectric.buildActivity(ARMeasureActivity::class.java).create().get()
        activity.showUnsupported(
            title = "카메라를 열지 못했어요",
            body = "다시 시도해 주세요.",
            code = "CameraNotAvailableException",
            transient = true
        )
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.arUnsupportedPanel).visibility)
        val code = activity.findViewById<TextView>(R.id.tvArUnsupportedCode)
        assertEquals(View.VISIBLE, code.visibility)
        assertTrue("code line must contain the raw exception name: ${code.text}", code.text.contains("CameraNotAvailableException"))
        val versionName = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: ""
        assertTrue("code line must contain the app version: ${code.text}", code.text.contains(versionName))
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.btnArRetry).visibility)
    }

    @Test
    fun permanentUnsupportedCardHidesRetryButton() {
        val activity = Robolectric.buildActivity(ARMeasureActivity::class.java).create().get()
        activity.showUnsupported(
            title = "이 기기에서 AR 측정을 열 수 없어요",
            body = "지원하지 않습니다.",
            code = "ArCoreApk:UNSUPPORTED_DEVICE_NOT_CAPABLE",
            transient = false
        )
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.arUnsupportedPanel).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.btnArRetry).visibility)
        val code = activity.findViewById<TextView>(R.id.tvArUnsupportedCode)
        assertTrue(code.text.contains("UNSUPPORTED_DEVICE_NOT_CAPABLE"))
    }

    @Test
    fun stateCardHasHiddenTechnicalCodeView() {
        val activity = Robolectric.buildActivity(ARMeasureActivity::class.java).create().get()
        val stateCard = activity.findViewById<View>(R.id.arStateCard)
        val code = activity.findViewById<TextView>(R.id.tvArStateCode)
        assertNotNull(stateCard)
        assertNotNull(code)
        // v0.4.2에서는 곧바로 카드를 띄워 오류처럼 보였지만, v0.4.3은 유예 시간 전까지 숨겨 둡니다.
        assertEquals(View.GONE, stateCard.visibility)
        assertEquals(View.GONE, code.visibility)
    }
}
