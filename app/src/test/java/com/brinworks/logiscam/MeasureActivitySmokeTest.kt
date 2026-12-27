package com.brinworks.logiscam

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * v0.4.2 사진 측정 화면 스모크 테스트: 사진 경로를 넘겨 열면 1단계(기준물 선택 안내 카드 + 주 버튼 1개)로
 * 시작하고, 3단계 저장 버튼은 숨겨져 있는지 확인합니다. (v0.4.1 까지 수동 모드에서 주 버튼이 없던 회귀 방지)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeasureActivitySmokeTest {

    @Test
    fun opensAtReferenceStepWithGuideCardAndSinglePrimaryButton() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.cacheDir, "measure_capture_test.jpg")
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }

        val intent = Intent(context, MeasureActivity::class.java).apply {
            putExtra(MeasureActivity.EXTRA_PHOTO_PATH, file.absolutePath)
            putExtra(MeasureActivity.EXTRA_REF_TYPE, "CARD")
        }
        val activity = Robolectric.buildActivity(MeasureActivity::class.java, intent).create().get()

        assertFalse(activity.isFinishing)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.stepGuideCard).visibility)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.btnMeasureStart).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.btnSaveResult).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.tvCenterResult).visibility)
        val primary = activity.findViewById<TextView>(R.id.btnMeasureStart)
        assertTrue(primary.text.isNotBlank())
        // 1단계 진행 배너가 활성(주 버튼과 함께 보임)입니다.
        val step1 = activity.findViewById<TextView>(R.id.tvStep1)
        val step3 = activity.findViewById<TextView>(R.id.tvStep3)
        assertTrue(step1.text.isNotBlank() && step3.text.isNotBlank())
    }
}
