package com.brinworks.logiscam

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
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
            view, R.id.mainRoot, R.id.bottomDock, R.id.btnShutter, R.id.btnModeDate, R.id.btnModePhoto,
            R.id.btnModeAr, R.id.btnStamp, R.id.btnMore, R.id.rightStack, R.id.btnQuickGrid, R.id.btnQuickStamp
        )
    }

    @Test
    fun zoomStackIsAVerticalGlassStackOnTheRightEdge() {
        val view = inflate(R.layout.activity_main)
        val stack = view.findViewById<View>(R.id.rightStack)
        val lp = stack.layoutParams as android.widget.FrameLayout.LayoutParams
        assertTrue((lp.gravity and android.view.Gravity.END) == android.view.Gravity.END)
        val zoomBar = view.findViewById<View>(R.id.zoomBar)
        assertTrue(zoomBar is android.widget.LinearLayout)
        assertTrue((zoomBar as android.widget.LinearLayout).orientation == android.widget.LinearLayout.VERTICAL)
        // 세로 순서: 3x → 2x → 1x → 0.6x (위로 갈수록 큰 배율)
        val order = (0 until zoomBar.childCount).map { zoomBar.getChildAt(it).id }
        val zoomIds = listOf(R.id.btnZoom3, R.id.btnZoom2, R.id.btnZoom1, R.id.btnZoom06)
        val positions = zoomIds.map { order.indexOf(it) }
        assertTrue(positions.all { it >= 0 })
        assertEquals(positions.sorted(), positions)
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
    fun stampSheetHasPreviewMemoSizeTemplateAndSiteControls() {
        val view = inflate(R.layout.sheet_stamp)
        assertTrue(view is NestedScrollView)
        assertViews(
            view, R.id.stampSheetScroll, R.id.btnStampClose, R.id.stampPreviewBox, R.id.stampPreviewView,
            R.id.stampTemplateRow, R.id.btnTplInbound, R.id.btnTplWork, R.id.btnTplDefect,
            R.id.etStampMemo, R.id.etStampSite, R.id.stampSizeRow,
            R.id.btnSize0, R.id.btnSize1, R.id.btnSize2, R.id.btnSize3, R.id.btnSize4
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

    // ------------------------------------------------------------------ v0.4.5

    /** v0.4.5 (P2): 좁은 사진 캔버스에서도 1단계 안내 카드가 잘리지 않도록 스크롤 컨테이너로 감쌌고,
     * 안내 문구 5개가 모두 그 안에 들어 있어야 합니다. */
    @Test
    fun stepGuideCardIsScrollContainerHoldingEveryGuideLine() {
        val view = inflate(R.layout.activity_measure)
        val card = view.findViewById<View>(R.id.stepGuideCard)
        assertTrue("stepGuideCard must be a NestedScrollView", card is NestedScrollView)
        card as NestedScrollView
        assertTrue("fillViewport keeps short content vertically centered", card.isFillViewport)
        val lp = card.layoutParams as android.widget.FrameLayout.LayoutParams
        assertEquals(android.view.ViewGroup.LayoutParams.MATCH_PARENT, lp.height)
        val content = view.findViewById<View>(R.id.stepGuideContent)
        assertNotNull(content)
        for (id in listOf(
            R.id.tvGuideTitle, R.id.guideIllustration, R.id.tvGuideBody,
            R.id.tvGuideChecklist, R.id.tvGuideMissing
        )) {
            var parent = view.findViewById<View>(id).parent
            var inside = false
            while (parent != null) {
                if (parent === content) { inside = true; break }
                parent = parent.parent
            }
            assertTrue("${view.resources.getResourceEntryName(id)} must live inside stepGuideContent", inside)
        }
    }

    /** v0.4.5 (P3): 하단 독 `사진`·`스탬프` 라벨은 흐린 text2 대신 밝은 전용 색 + 옅은 그림자를 씁니다. */
    @Test
    fun dockLabelsUseBrightColorAndSoftShadow() {
        val view = inflate(R.layout.activity_main)
        val ctx = view.context
        val bright = ContextCompat.getColor(ctx, R.color.dock_label)
        val old = ContextCompat.getColor(ctx, R.color.text2)
        assertTrue(bright != old)
        assertTrue("dock label must be near-white", Color.luminance(bright) > 0.85f)
        for (id in listOf(R.id.tvThumbLabel, R.id.tvStampLabel)) {
            val label = view.findViewById<TextView>(id)
            assertEquals(bright, label.currentTextColor)
            assertTrue("dock label ${label.text} needs a dark shadow", Color.alpha(label.shadowColor) > 0x80)
            assertTrue("dock label ${label.text} shadow radius", label.shadowRadius > 0f)
            assertTrue("dock label ${label.text} size", label.textSize >= 12f * view.resources.displayMetrics.scaledDensity - 0.5f)
        }
    }

    /** v0.4.5 (P3): 하단 스크림은 맨 위만 투명하게 두고, 라벨(약 42%↓)부터 짙게 덮습니다. */
    @Test
    fun dockScrimIsClearOnTopAndDenseBehindLabels() {
        val view = inflate(R.layout.activity_main)
        val drawable = ContextCompat.getDrawable(view.context, R.drawable.bg_dock_scrim)
        assertTrue(drawable is GradientDrawable)
        val colors = (drawable as GradientDrawable).colors
        assertNotNull(colors)
        assertEquals(3, colors!!.size)
        // angle=90 은 아래→위: startColor(맨 아래)가 가장 짙고 endColor(독 맨 위)가 투명합니다.
        assertTrue("bottom stop must be nearly opaque", Color.alpha(colors[0]) >= 0xF0)
        assertTrue("middle stop behind labels must be >= 85% opaque", Color.alpha(colors[1]) >= 0xD9)
        assertEquals("top edge stays transparent for the glass tone", 0, Color.alpha(colors[2]))
    }
}
