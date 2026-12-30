package com.brinworks.logiscam

import android.content.Context
import android.content.pm.PackageManager
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v0.6.0 AR 줄자 모드 제거 회귀 테스트(Robolectric).
 *
 * - 하단 모드 세그먼트는 `동영상 | 날짜 | 사진 측정` 3탭만 있고 AR 탭이 없습니다.
 * - AR 전용 문자열·레이아웃 리소스가 남아 있지 않습니다.
 * - 매니페스트에서 ARMeasureActivity·ARCore 메타데이터(`com.google.ar.core`)가 빠졌고 권한 변화는 없습니다.
 * - 도움말 문구에 AR 안내가 없습니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
class V060RemoveArTest {

    private fun themed(): Context =
        ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.Theme_LogiScam_Dark)

    @Test
    fun modeSegmentHasOnlyThreeTabsWithoutAr() {
        val root = LayoutInflater.from(themed()).inflate(R.layout.activity_main, null)
        val video = root.findViewById<TextView>(R.id.btnModeVideo)
        val segment = video.parent as LinearLayout
        assertEquals(3, segment.childCount)
        val labels = (0 until segment.childCount).map { (segment.getChildAt(it) as TextView).text.toString() }
        assertEquals(listOf("동영상", "날짜", "사진 측정"), labels)
        assertTrue(labels.none { it.contains("AR") || it.contains("줄자") })
        // 레이아웃 어디에도 AR 모드 버튼이 없습니다.
        assertFalse(hasViewId(root, "btnModeAr"))
    }

    @Test
    fun arResourcesAreGone() {
        val ctx = themed()
        val pkg = ctx.packageName
        for (name in listOf("mode_ar", "ar_title", "ar_help_title", "ar_help_body", "ar_unsupported_toast")) {
            assertEquals("string $name must be removed", 0, ctx.resources.getIdentifier(name, "string", pkg))
        }
        assertEquals("layout activity_ar_measure must be removed", 0, ctx.resources.getIdentifier("activity_ar_measure", "layout", pkg))
    }

    @Test
    fun manifestHasNoArActivityOrArCoreMetadata() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_ACTIVITIES or PackageManager.GET_META_DATA or PackageManager.GET_PERMISSIONS
        )
        val activityNames = info.activities?.map { it.name } ?: emptyList()
        assertTrue("ARMeasureActivity must be removed: $activityNames", activityNames.none { it.endsWith("ARMeasureActivity") })
        assertTrue("MainActivity stays", activityNames.any { it.endsWith("MainActivity") })
        val meta = info.applicationInfo?.metaData
        // Robolectric이 매니페스트 메타데이터를 읽지 못하면 null일 수 있어, 있을 때만 ARCore 키 부재를 확인합니다.
        if (meta != null) {
            assertFalse("com.google.ar.core meta-data must be removed", meta.containsKey("com.google.ar.core"))
        }
        val permissions = info.requestedPermissions?.toSet() ?: emptySet()
        assertTrue("CAMERA required", "android.permission.CAMERA" in permissions)
        assertTrue("RECORD_AUDIO stays", "android.permission.RECORD_AUDIO" in permissions)
    }

    @Test
    fun helpUsageBodyHasNoArSection() {
        val ctx = themed()
        val body = ctx.getString(R.string.help_usage_body)
        assertTrue(body.contains("날짜:"))
        assertTrue(body.contains("동영상:"))
        assertTrue(body.contains("사진 측정:"))
        assertFalse("help_usage_body must not mention AR: $body", body.contains("AR") || body.contains("줄자"))
    }

    private fun hasViewId(root: View, idName: String): Boolean {
        val id = root.resources.getIdentifier(idName, "id", root.context.packageName)
        if (id == 0) return false
        return root.findViewById<View>(id) != null
    }
}
