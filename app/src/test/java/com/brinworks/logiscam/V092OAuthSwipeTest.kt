package com.brinworks.logiscam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Looper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.DriveConfig
import com.brinworks.logiscam.core.EnhanceMode
import com.brinworks.logiscam.core.ShotSession
import com.brinworks.logiscam.core.SwipeNavigator
import com.brinworks.logiscam.core.WatermarkTemplate
import com.brinworks.logiscam.ui.EnhanceSheetUi
import com.brinworks.logiscam.util.GoogleAuthManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.time.ZoneId

/**
 * v0.9.2 계약 테스트 — Google OAuth 리다이렉트 수정 + 촬영 결과 시트 사진 가로 스와이프.
 *
 * ① AndroidManifest 의 OAuthRedirectActivity `<data>` 가 `DriveConfig.REDIRECT_URI` 의 scheme·path 와 정확히 일치하고
 *    잘못된 `android:host` 가 없음(실기기 400 invalid_request·승인 뒤 앱 미복귀 원인 수정 회귀 방지)
 * ② 인증 URL 이 설치형 Android 앱 표준 PKCE 흐름의 필수 파라미터를 모두 갖추고 redirect_uri 가 맞춤 URI 스킴 형식임
 * ③ `SwipeNavigator` — 왼쪽 드래그(dx<0)→이전 사진(index-1), 오른쪽 드래그(dx>0)→다음 사진(index+1),
 *    경계 유지(무한 순환 없음), 세로 드래그·짧은 탭·미세 이동 무시, 빠른 플링 허용, 1장 이하 무시
 * ④ 촬영 결과 시트 미리보기 우상단 위치 배지(2장 이상만, `3 / 3`)와 실제 스와이프 시 사진 전환
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V092OAuthSwipeTest {

    private val prefsName = "logiscam"
    private val zone = ZoneId.of("Asia/Seoul")

    @Before
    fun resetPrefs() {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun manifestText(): String = File("src/main/AndroidManifest.xml").readText()

    /** AndroidManifest 의 OAuthRedirectActivity 활동 블록만 잘라냅니다. */
    private fun oauthActivityBlock(manifest: String): String =
        manifest.substringAfter("android:name=\".OAuthRedirectActivity\"").substringBefore("</activity>")

    private fun oauthDataTag(manifest: String): String {
        val block = oauthActivityBlock(manifest)
        assertTrue("OAuthRedirectActivity 에 VIEW intent-filter 가 있어야 합니다", block.contains("android.intent.action.VIEW"))
        val match = Regex("<data\\b[^>]*?/>", RegexOption.DOT_MATCHES_ALL).find(block)
        assertNotNull("OAuthRedirectActivity 에 <data> 가 있어야 합니다", match)
        return match!!.value
    }

    private fun attr(tag: String, name: String): String? =
        Regex("android:$name=\"([^\"]*)\"").find(tag)?.groupValues?.get(1)

    // ---------------------------------------------------------------- ① 매니페스트 ↔ DriveConfig

    @Test
    fun manifestOAuthRedirect_matchesDriveConfigUri_bySchemeAndPathWithoutHost() {
        val tag = oauthDataTag(manifestText())

        // 수정한 그대로: scheme + path="/oauth2redirect", host 없음
        assertEquals(DriveConfig.REDIRECT_SCHEME, attr(tag, "scheme"))
        assertEquals("/oauth2redirect", attr(tag, "path"))
        assertNull("v0.9.1의 잘못된 android:host 가 남아 있으면 승인 뒤 앱으로 돌아오지 못합니다", attr(tag, "host"))
        assertNull(attr(tag, "pathPrefix"))
        assertNull(attr(tag, "pathPattern"))

        // DriveConfig.REDIRECT_URI 와 정확히 같은 scheme/path (host 없음)
        val uri = URI(DriveConfig.REDIRECT_URI)
        assertEquals("com.brinworks.logiscam", uri.scheme)
        assertEquals("com.brinworks.logiscam:/oauth2redirect", DriveConfig.REDIRECT_URI)
        assertFalse("맞춤 URI 스킴은 //(authority) 형식이 아닙니다", DriveConfig.REDIRECT_URI.contains("://"))
        assertNull(uri.host)
        assertNull(uri.rawAuthority)
        assertEquals(uri.scheme, attr(tag, "scheme"))
        assertEquals(uri.path, attr(tag, "path"))
        assertEquals(DriveConfig.REDIRECT_SCHEME, uri.scheme)
        assertEquals(DriveConfig.REDIRECT_PATH, uri.path)
        assertEquals(attr(tag, "path"), DriveConfig.REDIRECT_PATH)
    }

    @Test
    fun manifestOAuthRedirect_hasViewDefaultBrowsableCategories() {
        val block = oauthActivityBlock(manifestText())
        assertTrue(block.contains("android.intent.action.VIEW"))
        assertTrue(block.contains("android.intent.category.DEFAULT"))
        assertTrue(block.contains("android.intent.category.BROWSABLE"))
        assertTrue(block.contains("android:exported=\"true\""))
        assertTrue(block.contains("android:scheme=\"com.brinworks.logiscam\""))
    }

    @Test
    fun oauthRedirectIntent_resolvesForCustomSchemePathUri() {
        val ctx = appContext()
        val good = Intent(Intent.ACTION_VIEW, Uri.parse("com.brinworks.logiscam:/oauth2redirect?code=abc&state=s1"))
        val resolved = ctx.packageManager.queryIntentActivities(good, 0)
        assertTrue(
            "com.brinworks.logiscam:/oauth2redirect 는 OAuthRedirectActivity 로 열려야 합니다",
            resolved.any { it.activityInfo.name.endsWith("OAuthRedirectActivity") }
        )
        // 승인 코드가 붙어도 같은 path 로 열립니다.
        val withQuery = Intent(Intent.ACTION_VIEW, Uri.parse("${
            DriveConfig.REDIRECT_URI
        }?code=abc&state=s1"))
        assertTrue(
            ctx.packageManager.queryIntentActivities(withQuery, 0)
                .any { it.activityInfo.name.endsWith("OAuthRedirectActivity") }
        )
    }

    // ---------------------------------------------------------------- ② 인증 URL

    @Test
    fun authUrl_hasAllRequiredParameters_andCustomSchemeRedirect() {
        val url = GoogleAuthManager().buildAuthUrl("state-123", "challenge-xyz")
        val uri = Uri.parse(url)
        assertEquals("https", uri.scheme)
        assertEquals("accounts.google.com", uri.host)
        assertEquals("/o/oauth2/v2/auth", uri.path)
        assertEquals(DriveConfig.OAUTH_CLIENT_ID, uri.getQueryParameter("client_id"))
        assertEquals(DriveConfig.REDIRECT_URI, uri.getQueryParameter("redirect_uri"))
        assertEquals("com.brinworks.logiscam:/oauth2redirect", uri.getQueryParameter("redirect_uri"))
        assertEquals("code", uri.getQueryParameter("response_type"))
        assertEquals(DriveConfig.SCOPE_DRIVE_FILE, uri.getQueryParameter("scope"))
        assertEquals("S256", uri.getQueryParameter("code_challenge_method"))
        assertEquals("challenge-xyz", uri.getQueryParameter("code_challenge"))
        assertEquals("offline", uri.getQueryParameter("access_type"))
        assertEquals("consent", uri.getQueryParameter("prompt"))
        assertEquals("state-123", uri.getQueryParameter("state"))
        assertFalse("설치형 앱은 client_secret 을 보내지 않습니다", url.contains("client_secret"))
        // 드라이브 전체 접근 범위 금지 — drive.file 하나만
        assertEquals(listOf(DriveConfig.SCOPE_DRIVE_FILE), DriveConfig.SCOPES)
    }

    // ---------------------------------------------------------------- ③ SwipeNavigator (순수 로직)

    @Test
    fun swipeLeft_movesToPreviousOlderPhoto() {
        // 왼쪽 드래그(오른쪽→왼쪽, dx<0) → index-1 (더 오래된 사진)
        assertEquals(
            1,
            SwipeNavigator.targetIndex(index = 2, count = 3, dx = -300f, dy = 12f, thresholdPx = 144f)
        )
        assertEquals(
            SwipeNavigator.Direction.PREVIOUS,
            SwipeNavigator.direction(dx = -300f, dy = 10f, thresholdPx = 144f)
        )
        // 3장 중 마지막(2번)에서 왼쪽 두 번이면 첫 사진(0번) — 순서 확인
        assertEquals(0, SwipeNavigator.targetIndex(1, 3, -300f, 0f, 144f))
    }

    @Test
    fun swipeRight_movesToNextNewerPhoto() {
        // 오른쪽 드래그(왼쪽→오른쪽, dx>0) → index+1 (더 최근 사진)
        assertEquals(
            1,
            SwipeNavigator.targetIndex(index = 0, count = 3, dx = 300f, dy = 12f, thresholdPx = 144f)
        )
        assertEquals(
            SwipeNavigator.Direction.NEXT,
            SwipeNavigator.direction(dx = 300f, dy = 10f, thresholdPx = 144f)
        )
        assertEquals(2, SwipeNavigator.targetIndex(1, 3, 300f, 0f, 144f))
    }

    @Test
    fun swipeAtBoundaries_staysWithoutWrapping() {
        // 첫 사진에서 더 이전으로 → 제자리
        assertEquals(0, SwipeNavigator.targetIndex(0, 3, dx = -500f, dy = 0f, thresholdPx = 144f))
        // 마지막 사진에서 더 다음으로 → 제자리
        assertEquals(2, SwipeNavigator.targetIndex(2, 3, dx = 500f, dy = 0f, thresholdPx = 144f))
        // 무한 순환 금지
        assertEquals(0, SwipeNavigator.targetIndex(0, 2, -500f, 0f, 144f))
        assertEquals(1, SwipeNavigator.targetIndex(1, 2, 500f, 0f, 144f))
    }

    @Test
    fun verticalDrag_isIgnored() {
        // 세로로 더 많이 움직이면 시트 스크롤 제스처 — 사진을 넘기지 않음
        assertEquals(1, SwipeNavigator.targetIndex(1, 3, dx = -30f, dy = 300f, thresholdPx = 144f))
        assertEquals(1, SwipeNavigator.targetIndex(1, 3, dx = -300f, dy = 420f, thresholdPx = 144f))
        assertEquals(1, SwipeNavigator.targetIndex(1, 3, dx = 300f, dy = 420f, thresholdPx = 144f))
    }

    @Test
    fun shortTapOrTinyMove_isIgnored() {
        // 48dp(144px) 미만의 짧은 움직임은 탭으로 봅니다
        assertEquals(1, SwipeNavigator.targetIndex(1, 3, dx = -40f, dy = 2f, thresholdPx = 144f, velocityX = -200f))
        assertEquals(1, SwipeNavigator.targetIndex(1, 3, dx = 143f, dy = 0f, thresholdPx = 144f, velocityX = 500f))
        assertEquals(1, SwipeNavigator.targetIndex(1, 3, dx = 0f, dy = 0f, thresholdPx = 144f))
        assertEquals(SwipeNavigator.Direction.NONE, SwipeNavigator.direction(0f, 0f, 144f))
    }

    @Test
    fun fastHorizontalFling_movesOnePhoto_evenBelowThreshold() {
        // 임계값(144px) 미만이어도 아주 빠른 가로 플링이면 한 장 넘김
        assertEquals(
            1,
            SwipeNavigator.targetIndex(2, 3, dx = -70f, dy = 4f, thresholdPx = 144f, velocityX = -3000f)
        )
        assertEquals(
            2,
            SwipeNavigator.targetIndex(1, 3, dx = 70f, dy = 4f, thresholdPx = 144f, velocityX = 3000f)
        )
        // 반대 방향 속도면 플링으로 보지 않음
        assertEquals(
            2,
            SwipeNavigator.targetIndex(2, 3, dx = -70f, dy = 4f, thresholdPx = 144f, velocityX = 3000f)
        )
        // 임계값의 1/4(36px)도 못 미치는 아주 짧은 튕김은 무시
        assertEquals(
            2,
            SwipeNavigator.targetIndex(2, 3, dx = -20f, dy = 0f, thresholdPx = 144f, velocityX = -9000f)
        )
    }

    @Test
    fun singlePhotoOutOfRangeAndBadInputs_stayUnchanged() {
        assertEquals(0, SwipeNavigator.targetIndex(0, 1, -500f, 0f, 144f))
        assertEquals(0, SwipeNavigator.targetIndex(0, 0, -500f, 0f, 144f))
        assertEquals(-1, SwipeNavigator.targetIndex(-1, 3, -500f, 0f, 144f))
        assertEquals(9, SwipeNavigator.targetIndex(9, 3, 500f, 0f, 144f))
        // NaN 입력은 방향 없음 → 제자리
        assertEquals(1, SwipeNavigator.targetIndex(1, 3, Float.NaN, 0f, 144f))
        assertEquals(0, SwipeNavigator.oneBasedPosition(0, 3) - 1)
        assertEquals(3, SwipeNavigator.oneBasedPosition(2, 3))
        assertEquals(0, SwipeNavigator.oneBasedPosition(3, 3))
        assertEquals(48f, SwipeNavigator.THRESHOLD_DP)
    }

    // ---------------------------------------------------------------- ④ 리소스·레이아웃 계약

    @Test
    fun previewPositionBadge_existsInLayoutAndAllFourLanguages() {
        val ctx = appContext()
        val layout = File("src/main/res/layout/sheet_export.xml").readText()
        assertTrue("v0.9.2 위치 배지 뷰가 필요합니다", layout.contains("android:id=\"@+id/tvSheetPosition\""))
        assertTrue("우상단(top|end) 배치", layout.contains("android:layout_gravity=\"top|end\""))
        assertTrue("처음에는 숨김", Regex("tvSheetPosition[\\s\\S]*?android:visibility=\"gone\"").containsMatchIn(layout))
        // 위치 배지는 미리보기 틀(previewFrame) 안에 있습니다
        val frame = layout.substringAfter("android:id=\"@+id/previewFrame\"").substringBefore("</FrameLayout>")
        assertTrue(frame.contains("android:id=\"@+id/tvSheetPosition\""))
        assertTrue(frame.contains("android:id=\"@+id/tvSheetPreviewTag\""))

        // 4개 언어 모두 같은 키·같은 "3 / 3" 결과
        for (folder in listOf("values", "values-en", "values-zh-rCN", "values-mn")) {
            val xml = File("src/main/res/$folder/strings.xml").readText()
            assertTrue("$folder 에 sheet_preview_position 키가 있어야 합니다", xml.contains("<string name=\"sheet_preview_position\">%1\$d / %2\$d</string>"))
        }
        assertEquals("3 / 3", ctx.getString(R.string.sheet_preview_position, 3, 3))
        assertEquals("1 / 12", ctx.getString(R.string.sheet_preview_position, 1, 12))
    }

    @Test
    fun mainActivity_sourceWiresSwipeAndBadge() {
        val main = File("src/main/java/com/brinworks/logiscam/MainActivity.kt").readText()
        val block = main.substringAfter("private fun openExportSheet").substringBefore("private data class SharePayload")
        assertTrue("SwipeNavigator.targetIndex 를 써야 합니다", block.contains("SwipeNavigator.targetIndex("))
        assertTrue("가로 드래그 중 부모 가로채기 방지", block.contains("requestDisallowInterceptTouchEvent(true)"))
        assertTrue("손을 뗄 때 가로채기 해제", block.contains("requestDisallowInterceptTouchEvent(false)"))
        assertTrue("위치 배지 갱신", block.contains("tvSheetPosition.text = getString("))
        assertTrue("2장 이상일 때만 배지", block.contains("all.size >= 2"))
        assertTrue("전환 뒤 기존 refresh() 호출", block.contains("previewId = all[target].id") && block.contains("refresh()"))
        assertTrue("busy 중 스와이프 무시", block.contains("!busy && all.size >= 2"))
    }

    // ---------------------------------------------------------------- ⑤ Robolectric: 실제 시트 동작

    private fun openSheetWith(count: Int): Pair<android.app.Activity, android.app.Dialog> {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()
        val sessionField = MainActivity::class.java.getDeclaredField("session").apply { isAccessible = true }
        val session = sessionField.get(activity) as ShotSession
        repeat(count) { i ->
            session.add(
                WatermarkTemplate.INBOUND_CHECK,
                1_790_000_000_000L + i * 60_000L,
                zone,
                siteName = "도립리 창고",
                memo = "입고 검수 ${i + 1}"
            )
        }
        val openExport = MainActivity::class.java.getDeclaredMethod("openExportSheet", Integer::class.java)
        openExport.isAccessible = true
        openExport.invoke(activity, null as Int?)
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("촬영 결과 시트가 열려야 합니다", dialog)
        return activity to dialog
    }

    private fun swipe(view: View, fromX: Float, toX: Float, fromY: Float = 200f, toY: Float = 200f, durationMs: Long = 250L) {
        val downTime = 1_000L
        val down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, fromX, fromY, 0)
        view.dispatchTouchEvent(down)
        down.recycle()
        val steps = 4
        for (i in 1..steps) {
            val t = downTime + durationMs * i / steps
            val x = fromX + (toX - fromX) * i / steps
            val y = fromY + (toY - fromY) * i / steps
            val move = MotionEvent.obtain(downTime, t, MotionEvent.ACTION_MOVE, x, y, 0)
            view.dispatchTouchEvent(move)
            move.recycle()
        }
        val up = MotionEvent.obtain(downTime, downTime + durationMs, MotionEvent.ACTION_UP, toX, toY, 0)
        view.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun exportSheet_swipeChangesPreview_leftShowsPrevious_rightShowsNext_withBoundaries() {
        val (_, dialog) = openSheetWith(3)
        val position = dialog.findViewById<TextView>(R.id.tvSheetPosition)
        val frame = dialog.findViewById<View>(R.id.previewFrame)
        assertEquals(View.VISIBLE, position.visibility)
        // 시트를 열면 최신(마지막) 사진부터 보여 줍니다: 3 / 3
        assertEquals("3 / 3", position.text.toString())

        // 왼쪽으로 드래그(dx<0) → 직전에 찍은 사진(2 / 3)
        swipe(frame, fromX = 900f, toX = 300f)
        assertEquals("2 / 3", position.text.toString())
        // 한 번 더 왼쪽 → 1 / 3
        swipe(frame, fromX = 900f, toX = 300f)
        assertEquals("1 / 3", position.text.toString())
        // 첫 사진에서 더 왼쪽 → 제자리
        swipe(frame, fromX = 900f, toX = 300f)
        assertEquals("1 / 3", position.text.toString())

        // 오른쪽으로 드래그(dx>0) → 다음(더 최근) 사진
        swipe(frame, fromX = 300f, toX = 900f)
        assertEquals("2 / 3", position.text.toString())
        swipe(frame, fromX = 300f, toX = 900f)
        assertEquals("3 / 3", position.text.toString())
        // 마지막 사진에서 더 오른쪽 → 제자리
        swipe(frame, fromX = 300f, toX = 900f)
        assertEquals("3 / 3", position.text.toString())
    }

    @Test
    fun exportSheet_verticalDragAndShortTapDoNotChangePhoto() {
        val (_, dialog) = openSheetWith(3)
        val position = dialog.findViewById<TextView>(R.id.tvSheetPosition)
        val frame = dialog.findViewById<View>(R.id.previewFrame)
        assertEquals("3 / 3", position.text.toString())
        // 세로 드래그 → 그대로
        swipe(frame, fromX = 500f, toX = 520f, fromY = 100f, toY = 600f)
        assertEquals("3 / 3", position.text.toString())
        // 짧은 탭(움직임 없음) → 그대로
        swipe(frame, fromX = 500f, toX = 500f, fromY = 200f, toY = 200f, durationMs = 40L)
        assertEquals("3 / 3", position.text.toString())
        // 짧은 미세 이동(40px, 48dp=144px 미만) → 그대로
        swipe(frame, fromX = 500f, toX = 456f)
        assertEquals("3 / 3", position.text.toString())
    }

    @Test
    fun exportSheet_positionBadgeHiddenWhenSinglePhoto() {
        val (_, dialog) = openSheetWith(1)
        val position = dialog.findViewById<TextView>(R.id.tvSheetPosition)
        assertEquals(View.GONE, position.visibility)
        val frame = dialog.findViewById<View>(R.id.previewFrame)
        // 1장일 때는 스와이프해도 그대로
        swipe(frame, fromX = 900f, toX = 300f)
        assertEquals(View.GONE, position.visibility)
    }

    // ---------------------------------------------------------------- 미리보기 렌더(위치 배지)

    private fun px(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()

    @Test
    fun renderPreview_exportSheetWithPositionBadge_ko() {
        val ctx = ContextThemeWrapper(appContext(), R.style.Theme_LogiScam_Dark)
        val root = LayoutInflater.from(ctx).inflate(R.layout.sheet_export, null)
        val w = px(ctx, 384)
        val h = px(ctx, 760)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST)
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)

        // 미리보기 사진 자리(그라데이션) — 우상단 3 / 3 배지의 위치·대칭 확인용
        val photo = Bitmap.createBitmap(960, 1280, Bitmap.Config.ARGB_8888)
        val pc = Canvas(photo)
        pc.drawColor(Color.rgb(47, 111, 235))
        pc.drawRect(120f, 820f, 840f, 1160f, Paint().apply { color = Color.rgb(61, 220, 151) })
        root.findViewById<ImageView>(R.id.ivSheetPreview).setImageBitmap(photo)
        root.findViewById<TextView>(R.id.tvSheetCount).text = ctx.getString(R.string.sheet_selected_count, 3, 3)
        root.findViewById<TextView>(R.id.btnSelectToggle).text = ctx.getString(R.string.sheet_select_none)
        root.findViewById<TextView>(R.id.btnSheetClear).text = ctx.getString(R.string.sheet_clear)
        root.findViewById<TextView>(R.id.tvSheetPreviewTag).text = ctx.getString(R.string.sheet_preview_stamped)
        val badge = root.findViewById<TextView>(R.id.tvSheetPosition)
        badge.visibility = View.VISIBLE
        badge.text = ctx.getString(R.string.sheet_preview_position, 3, 3)
        val stampedBtn = root.findViewById<TextView>(R.id.btnPreviewStamped)
        stampedBtn.setBackgroundResource(R.drawable.bg_segment_active)
        stampedBtn.setTextColor(Color.WHITE)
        stampedBtn.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        root.findViewById<TextView>(R.id.btnPreviewOriginal).text = ctx.getString(R.string.sheet_preview_original)
        root.findViewById<TextView>(R.id.btnBeforeAfter).text = ctx.getString(R.string.before_after_button)
        EnhanceSheetUi.bindModes(root, AppLanguage.KOREAN, EnhanceMode.OFF) {}
        root.findViewById<TextView>(R.id.tvShareSafeNote).text = ctx.getString(R.string.share_safe_note_on)
        root.findViewById<TextView>(R.id.btnSheetPdf).text = ctx.getString(R.string.sheet_pdf)
        root.findViewById<TextView>(R.id.btnSheetZip).text = ctx.getString(R.string.sheet_zip)
        root.findViewById<TextView>(R.id.btnSheetCsv).text = ctx.getString(R.string.sheet_csv)
        root.findViewById<TextView>(R.id.btnSheetKakao).text = ctx.getString(R.string.sheet_kakao)

        val frame = root.findViewById<View>(R.id.previewFrame)
        frame.layoutParams = frame.layoutParams.apply { height = px(ctx, 300) }
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST)
        )
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)

        val out = Bitmap.createBitmap(w, root.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFF0B1220.toInt())
        root.draw(canvas)
        val dir = File("build/v092_preview").apply { mkdirs() }
        FileOutputStream(File(dir, "v092_01_export_swipe_badge_ko.png")).use {
            out.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        assertTrue("위치 배지가 그려져야 합니다", badge.width > 0 && badge.height > 0)
        assertTrue("배지가 미리보기 틀 안에 있어야 합니다", badge.right <= frame.width)
        out.recycle()
    }
}
