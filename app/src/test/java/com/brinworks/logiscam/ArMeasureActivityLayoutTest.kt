package com.brinworks.logiscam

import android.view.View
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
            R.id.tvArStateTitle, R.id.tvArStateDesc, R.id.arUnsupportedPanel,
            R.id.tvArUnsupportedTitle, R.id.tvArUnsupportedBody, R.id.btnArToPhoto,
            R.id.btnArUnsupportedClose
        )
        for (id in ids) {
            assertNotNull("view $id missing", activity.findViewById<View>(id))
        }
    }
}
