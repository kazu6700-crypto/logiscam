package com.brinworks.logiscam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.core.widget.NestedScrollView
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.ui.ReferenceGuideView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * v0.4.5 (P2·P3) 실측에 가까운 Robolectric 렌더링·레이아웃 회귀 테스트.
 *
 * - P2: 갤럭시 A33(384×780dp)처럼 사진 캔버스가 좁을 때 1단계 안내 카드가 잘리지 않고
 *   스크롤로 체크리스트·하단 안내(tvGuideMissing)까지 읽히는지 실제 텍스트 줄바꿈 높이로 확인합니다.
 * - P3: 흰 타일 배경을 깔고 하단 독을 실제로 그려, `사진`·`스탬프` 라벨 픽셀이 배경보다 뚜렷하게
 *   밝은지(WCAG 대비) 확인합니다.
 *
 * NATIVE 그래픽 모드라 실제 스키아 폰트 측정·안티앨리어싱 렌더링을 씁니다.
 * 검증용 PNG·수치는 모듈의 `build/v045_evidence/`에 남깁니다(소스 트리 밖).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h740dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V045UiPolishTest {

    private val evidenceDir = File("build/v045_evidence")

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    private fun px(ctx: Context, dp: Int): Int =
        (dp * ctx.resources.displayMetrics.density).toInt()

    private fun inflateAt(layout: Int, widthDp: Int, heightDp: Int): View {
        val ctx = themed()
        val root = LayoutInflater.from(ctx).inflate(layout, null)
        val w = px(ctx, widthDp)
        val h = px(ctx, heightDp)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
        return root
    }

    private fun applyHandGuideCopy(root: View, ctx: Context) {
        root.findViewById<TextView>(R.id.tvGuideTitle).text = ctx.getString(R.string.measure_guide_title_hand)
        root.findViewById<TextView>(R.id.tvGuideBody).text = ctx.getString(R.string.measure_guide_body_hand)
        root.findViewById<TextView>(R.id.tvGuideChecklist).text = ctx.getString(R.string.measure_guide_checklist_hand)
        root.findViewById<TextView>(R.id.tvGuideMissing).text = ctx.getString(R.string.measure_guide_missing_hand)
        root.findViewById<ReferenceGuideView>(R.id.guideIllustration).handMode = true
    }

    private fun savePng(name: String, bitmap: Bitmap) {
        runCatching {
            evidenceDir.mkdirs()
            FileOutputStream(File(evidenceDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun saveText(name: String, text: String) {
        runCatching {
            evidenceDir.mkdirs()
            File(evidenceDir, name).writeText(text)
        }
    }

    /** attach되지 않은(inflate만 한) 뷰 트리에서도 동작하는 좌표 계산: ancestor 원점 기준 descendant의 (x, y). */
    private fun offsetIn(ancestor: View, descendant: View): Pair<Int, Int> {
        var x = 0
        var y = 0
        var v: View? = descendant
        while (v != null && v !== ancestor) {
            x += v.left
            y += v.top
            v = v.parent as? View
        }
        return x to y
    }

    private fun relLuminance(color: Int): Float {
        fun ch(c: Int): Float {
            val s = c / 255f
            return if (s <= 0.03928f) s / 12.92f else Math.pow(((s + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        return 0.2126f * ch(Color.red(color)) + 0.7152f * ch(Color.green(color)) + 0.0722f * ch(Color.blue(color))
    }

    private fun contrast(a: Float, b: Float): Float {
        val hi = maxOf(a, b)
        val lo = minOf(a, b)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    // ---------------------------------------------------------------- P2

    @Test
    fun narrowCanvas_guideCardScrollsAndAllGuideLinesReachable() {
        val root = inflateAt(R.layout.activity_measure, 384, 740)
        val ctx = root.context
        applyHandGuideCopy(root, ctx)
        // 안내 문구를 바꾼 뒤 다시 측정·배치 (MeasureActivity.applyReferenceCopy와 같은 순서)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(px(ctx, 384), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(ctx, 740), View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, px(ctx, 384), px(ctx, 740))

        val card = root.findViewById<NestedScrollView>(R.id.stepGuideCard)
        val canvas = card.parent as View
        val density = ctx.resources.displayMetrics.density
        val canvasDp = canvas.height / density
        val viewportDp = card.height / density
        assertTrue("A33와 비슷한 좁은 사진 캔버스(실측 ${canvasDp}dp)여야 재현이 됩니다", canvasDp in 180f..260f)
        // 카드가 사진 캔버스 안에서 위아래 12dp 여백만 빼고 꽉 차야 합니다(예전처럼 내용 높이만큼 커져 잘리지 않음).
        assertEquals(canvas.height - px(ctx, 24), card.height)

        val content = card.getChildAt(0)
        val contentDp = content.height / density
        val body = root.findViewById<TextView>(R.id.tvGuideBody)
        val checklist = root.findViewById<TextView>(R.id.tvGuideChecklist)
        val missing = root.findViewById<TextView>(R.id.tvGuideMissing)

        if (content.height > card.height) {
            // 내용이 뷰포트보다 크면: 아래로 스크롤할 수 있어야 하고, 끝까지 내리면 마지막 안내가 온전히 보여야 합니다.
            assertTrue("guide card must be scrollable on a narrow canvas", card.canScrollVertically(1))
            assertTrue("tvGuideMissing starts below the fold (this is the bug P2 reproduced)", missing.bottom > card.height)
            savePng("p2_narrow_top.png", render(root))
            card.scrollTo(0, content.height)
            val missingTop = missing.top - card.scrollY
            val missingBottom = missing.bottom - card.scrollY
            assertTrue("after scrolling, tvGuideMissing top must be inside the card ($missingTop)", missingTop >= 0)
            assertTrue(
                "after scrolling, tvGuideMissing bottom $missingBottom must be inside the card height ${card.height}",
                missingBottom <= card.height
            )
            assertTrue("tvGuideChecklist must be reachable too", checklist.bottom - card.scrollY <= card.height)
            saveText(
                "p2_measure.txt",
                "canvas=${"%.1f".format(canvasDp)}dp viewport=${"%.1f".format(viewportDp)}dp " +
                    "content=${"%.1f".format(contentDp)}dp scrollRange=${"%.1f".format((content.height - card.height) / density)}dp " +
                    "bodyLines=${body.lineCount} checklistTopAfterScroll=${checklist.top - card.scrollY} " +
                    "missingBottomAfterScroll=$missingBottom cardHeight=${card.height}\n"
            )
            savePng("p2_narrow_scrolled.png", render(root))
        } else {
            // 아주 넓은 화면처럼 내용이 다 들어가면 스크롤 없이 모든 줄이 카드 안에 있어야 합니다.
            assertFalse(card.canScrollVertically(1))
            assertTrue(missing.bottom <= card.height)
            saveText("p2_measure.txt", "canvas=${"%.1f".format(canvasDp)}dp -> fits (content=${"%.1f".format(contentDp)}dp)\n")
        }
        // 본문이 한 줄로 잘려 있지 않고 여러 줄로 나뉘는지(말줄임 없음)
        assertTrue("guide body must wrap (lines=${body.lineCount})", body.lineCount >= 2)
        assertTrue("guide body must not be capped to one line", body.maxLines > 2)
    }

    @Test
    fun tallCanvas_guideCardFitsWithoutScrollAndStaysCentered() {
        val root = inflateAt(R.layout.activity_measure, 384, 1000)
        val ctx = root.context
        applyHandGuideCopy(root, ctx)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(px(ctx, 384), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(ctx, 1000), View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, px(ctx, 384), px(ctx, 1000))

        val card = root.findViewById<NestedScrollView>(R.id.stepGuideCard)
        val content = card.getChildAt(0)
        val density = ctx.resources.displayMetrics.density
        saveText(
            "p2_tall.txt",
            "viewport=${"%.1f".format(card.height / density)}dp content=${"%.1f".format(content.height / density)}dp " +
                "naturalTop=${root.findViewById<View>(R.id.tvGuideTitle).top}px\n"
        )
        if (content.height >= card.height - 1) {
            // 내용이 뷰포트보다 크면 스크롤 가능 상태면 됩니다.
            assertTrue(card.canScrollVertically(1) || content.height == card.height)
        } else {
            assertFalse(card.canScrollVertically(1))
        }
        // fillViewport + center_vertical: 내용이 짧을 때 위쪽에 붙지 않고 가운데에 놓입니다.
        val title = root.findViewById<View>(R.id.tvGuideTitle)
        val missing = root.findViewById<View>(R.id.tvGuideMissing)
        if (content.height == card.height) {
            assertTrue("title should not hug the top padding when content is short", title.top > px(ctx, 12))
            assertTrue("missing should stay inside the card with breathing room", missing.bottom < card.height - px(ctx, 12))
        }
    }

    private fun render(root: View): Bitmap {
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(20, 24, 30))
        root.draw(canvas)
        return bmp
    }

    // ---------------------------------------------------------------- P3

    @Test
    fun dockLabelsOverWhiteTileHaveStrongRenderedContrast() {
        val root = inflateAt(R.layout.activity_main, 384, 780)
        val ctx = root.context
        val dock = root.findViewById<View>(R.id.bottomDock)
        assertTrue("dock must be laid out", dock.height > 0)

        // 밝은 타일(흰색) 바탕 위에 하단 독만 실제로 그립니다.
        val bitmap = Bitmap.createBitmap(root.width, dock.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        // View.draw(canvas)는 뷰 원점(0,0) 기준으로 그리므로 dock을 비트맵 맨 위에 바로 그립니다.
        dock.draw(canvas)

        val report = StringBuilder()
        // 실패해도 원인을 눈으로 볼 수 있게 먼저 증거 이미지를 남깁니다.
        savePng("p3_dock_bitmap.png", bitmap)
        report.append("dock=${dock.width}x${dock.height}px, root=${root.width}x${root.height}px\n")
        // 스크림 방향: 독 맨 위는 투명(흰 타일이 비쳐 밝음), 아래로 갈수록 짙어야 합니다.
        val edgeX = px(ctx, 8)
        val topLum = relLuminance(bitmap.getPixel(edgeX, 2))
        val bottomLum = relLuminance(bitmap.getPixel(edgeX, dock.height - 3))
        report.append("scrim topLum=${"%.3f".format(topLum)} (transparent over white), bottomLum=${"%.3f".format(bottomLum)} (dense)\n")
        saveText("p3_dock_contrast.txt", report.toString())
        assertTrue("dock top edge should stay transparent over white tile (lum=$topLum)", topLum >= 0.80f)
        assertTrue("dock bottom should be densely covered (lum=$bottomLum)", bottomLum <= 0.08f)
        for ((id, name) in listOf(R.id.tvThumbLabel to "thumb(사진)", R.id.tvStampLabel to "stamp(스탬프)")) {
            val label = root.findViewById<TextView>(id)
            val (lx, ly) = offsetIn(dock, label)
            val rect = Rect(lx, ly, lx + label.width, ly + label.height)
            report.append("$name text='${label.text}' offsetInDock=${lx},${ly} size=${label.width}x${label.height} rectInBitmap=$rect color=${Integer.toHexString(label.currentTextColor)}\n")
            assertTrue("label rect must be inside dock bitmap: $rect / ${bitmap.width}x${bitmap.height}",
                rect.left >= 0 && rect.top >= 0 && rect.right <= bitmap.width && rect.bottom <= bitmap.height && rect.width() > 0 && rect.height() > 0)
            var maxLum = 0f
            val bgLums = ArrayList<Float>()
            for (y in rect.top until rect.bottom) {
                for (x in rect.left until rect.right) {
                    val lum = relLuminance(bitmap.getPixel(x, y))
                    if (lum > maxLum) maxLum = lum
                    bgLums.add(lum)
                }
            }
            bgLums.sort()
            val bgMedian = bgLums[bgLums.size / 2]
            val ratio = contrast(maxLum, bgMedian)
            report.append("$name maxLum=${"%.3f".format(maxLum)} bgMedian=${"%.3f".format(bgMedian)} contrast=${"%.1f".format(ratio)}:1\n")
            saveText("p3_dock_contrast.txt", report.toString())
            assertTrue("$name glyph should render bright over white tile (maxLum=$maxLum)", maxLum >= 0.70f)
            assertTrue("$name contrast $ratio must be >= 4.5:1 over white tile", ratio >= 4.5f)
        }
        report.append("dockHeight=${dock.height}px (${"%.1f".format(dock.height / ctx.resources.displayMetrics.density)}dp)\n")
        saveText("p3_dock_contrast.txt", report.toString())
        // 하단 독 전체를 밝은 타일 위에 그린 증거 이미지 (384dp 폭 전체 × 독 높이 아래 여유 24dp)
        val full = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val fc = Canvas(full)
        fc.drawColor(Color.WHITE)
        fc.save()
        fc.translate(0f, (root.height - dock.height).toFloat())
        dock.draw(fc)
        fc.restore()
        savePng("p3_dock_on_white_tile.png", Bitmap.createBitmap(full, 0, root.height - dock.height - px(ctx, 24), root.width, dock.height + px(ctx, 24)))
    }
}
