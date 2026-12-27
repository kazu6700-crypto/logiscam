package com.brinworks.logiscam

import android.view.LayoutInflater
import android.view.View
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.widget.NestedScrollView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v0.4.1 회귀 테스트: 화면·시트 레이아웃과 코드의 findViewById 계약(뷰 존재·타입·구조)을 Robolectric으로 확인합니다.
 * v0.4.0에서 AR 하단 도구 3개가 TextView → FrameLayout으로 바뀌었는데 코드는 TextView 캐스팅을 그대로 둬
 * AR 진입 시 ClassCastException으로 앱이 죽었습니다(ArMeasureActivityLayoutTest가 이 회귀를 잡습니다).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiLayoutContractTest {

    private fun inflate(layout: Int): View {
        val context = ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)
        return LayoutInflater.from(context).inflate(layout, null)
    }

    private fun assertViews(view: View, vararg ids: Int) {
        for (id in ids) {
            assertNotNull("view ${view.resources.getResourceEntryName(id)} missing", view.findViewById<View>(id))
        }
    }

    @Test
    fun mainLayoutHasBottomDockSnackbarAnchor() {
        val view = inflate(R.layout.activity_main)
        assertViews(
            view, R.id.mainRoot, R.id.bottomDock, R.id.btnShutter, R.id.btnShutter, R.id.btnModeAr,
            R.id.btnSiteMemo, R.id.btnMore
        )
    }

    @Test
    fun mainLayoutHasZoomBarAndPhotoGuidePill() {
        val view = inflate(R.layout.activity_main)
        assertViews(
            view, R.id.zoomBar, R.id.tvZoomReadout, R.id.btnZoom06, R.id.btnZoom1,
            R.id.btnZoom2, R.id.btnZoom3, R.id.tvPhotoGuidePill
        )
    }

    @Test
    fun measureLayoutHasThreeStepBannerGuideCardAndCenterResult() {
        val view = inflate(R.layout.activity_measure)
        assertViews(
            view, R.id.stepBar, R.id.tvStep1, R.id.tvStep2, R.id.tvStep3,
            R.id.tvStepHeadline, R.id.stepGuideCard, R.id.tvGuideTitle, R.id.guideIllustration,
            R.id.tvCenterResult, R.id.tvStatus, R.id.btnMeasureStart
        )
    }

    @Test
    fun exportSheetKeepsActionsPinnedOutsideScrollArea() {
        val view = inflate(R.layout.sheet_export)
        assertViews(
            view, R.id.exportSheetRoot, R.id.exportSheetScroll, R.id.previewFrame, R.id.tvSheetMeasure,
            R.id.btnPreviewStamped, R.id.btnPreviewOriginal, R.id.btnBeforeAfter, R.id.shotStrip,
            R.id.btnSheetPdf, R.id.btnSheetZip, R.id.btnSheetKakao, R.id.tvSheetNote
        )
        val scroll = view.findViewById<View>(R.id.exportSheetScroll)
        assertTrue(scroll is NestedScrollView)
        // 하단 버튼 3개는 스크롤 영역 바깥(루트 직계 자식)에 있어야 시트가 짧아져도 항상 보입니다.
        val root = view as android.view.ViewGroup
        val directChildren = (0 until root.childCount).map { root.getChildAt(it) }
        assertTrue(directChildren.any { it.id == R.id.btnSheetPdf })
        // ZIP·카톡 버튼은 한 줄 짜리 행 컨테이너 안에 있고, 그 행이 루트 직계 자식이어야 고정됩니다.
        for (id in listOf(R.id.btnSheetZip, R.id.btnSheetKakao)) {
            val row = view.findViewById<View>(id).parent as View
            assertTrue(directChildren.any { it === row })
        }
    }

    @Test
    fun siteMemoSheetHasScrollableRootThatReceivesImeInsets() {
        val view = inflate(R.layout.sheet_site_memo)
        assertTrue(view is NestedScrollView)
        assertViews(
            view, R.id.siteMemoScroll, R.id.etSiteSheet, R.id.etMemoSheet,
            R.id.btnApplySiteMemo, R.id.btnClearSiteMemo
        )
    }

    @Test
    fun measureLayoutHasNumberAndUnitViewsForEachCell() {
        val view = inflate(R.layout.activity_measure)
        assertViews(
            view, R.id.tvWidth, R.id.tvWidthUnit, R.id.tvDepth, R.id.tvDepthUnit,
            R.id.tvHeight, R.id.tvHeightUnit, R.id.btnSaveResult, R.id.btnUndo, R.id.btnResetRef
        )
    }

    @Test
    fun arToolButtonsAreContainersNotTextViews() {
        val view = inflate(R.layout.activity_ar_measure)
        for (id in listOf(R.id.btnArUndo, R.id.btnArClear, R.id.btnArSnapshot)) {
            val v = view.findViewById<View>(id)
            assertNotNull(v)
            assertTrue("$id must be a FrameLayout container", v is android.widget.FrameLayout)
        }
    }

    @Test
    fun arErrorCardsHaveTechnicalCodeAndRetryViews() {
        val view = inflate(R.layout.activity_ar_measure)
        assertViews(view, R.id.tvArStateCode, R.id.tvArUnsupportedCode, R.id.btnArRetry, R.id.btnArStateRetry)
    }

    @Test
    fun measureLayoutHasHandReferenceChipsAndInfoRow() {
        val view = inflate(R.layout.activity_measure)
        assertViews(
            view, R.id.handRefRow, R.id.btnRefFinger, R.id.btnRefSpan,
            R.id.btnHandEdit, R.id.tvHandInfo
        )
    }

    @Test
    fun handLengthSheetHasInputErrorRangeAndSave() {
        val view = inflate(R.layout.sheet_hand_length)
        assertViews(
            view, R.id.handLengthScroll, R.id.tvHandSheetTitle, R.id.tvHandSheetHint,
            R.id.etHandLength, R.id.tvHandLengthError, R.id.tvHandLengthRange,
            R.id.btnHandLengthSave, R.id.btnHandSheetClose
        )
    }

    @Test
    fun referenceRowHasOptionalEditButtonForHandLength() {
        val view = inflate(R.layout.item_reference_row)
        assertViews(view, R.id.rowRefRoot, R.id.tvRefName, R.id.tvRefSize, R.id.ivRefCheck, R.id.tvRefEdit)
    }
}
