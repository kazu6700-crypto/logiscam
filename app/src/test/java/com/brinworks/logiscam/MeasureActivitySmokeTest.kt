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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * v0.4.2 사진 측정 화면 스모크 테스트: 사진 경로를 넘겨 열면 1단계(기준물 선택 안내 카드 + 주 버튼 1개)로
 * 시작하고, 3단계 저장 버튼은 숨겨져 있는지 확인합니다. (v0.4.1 까지 수동 모드에서 주 버튼이 없던 회귀 방지)
 * v0.4.3: 내 손(검지 / 한 뼘) 기준의 저장 길이 표시·수정 버튼·안내 문구도 확인합니다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeasureActivitySmokeTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // 테스트 환경 언어와 무관하게 한국어 문구를 확인합니다.
        context.getSharedPreferences("logiscam", Context.MODE_PRIVATE).edit()
            .clear()
            .putString("app_language", "ko")
            .commit()
    }

    private fun photoFile(): File {
        val file = File(context.cacheDir, "measure_capture_test.jpg")
        val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return file
    }

    private fun launch(refType: String): MeasureActivity {
        val intent = Intent(context, MeasureActivity::class.java).apply {
            putExtra(MeasureActivity.EXTRA_PHOTO_PATH, photoFile().absolutePath)
            putExtra(MeasureActivity.EXTRA_REF_TYPE, refType)
        }
        return Robolectric.buildActivity(MeasureActivity::class.java, intent).create().get()
    }

    @Test
    fun opensAtReferenceStepWithGuideCardAndSinglePrimaryButton() {
        val activity = launch("CARD")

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
        // 카드 기준에서는 내 손 정보 줄·수정 버튼이 숨겨져 있습니다.
        assertEquals(View.GONE, activity.findViewById<View>(R.id.tvHandInfo).visibility)
        assertEquals(View.GONE, activity.findViewById<View>(R.id.btnHandEdit).visibility)
    }

    @Test
    fun handReferenceWithSavedLength_showsSavedLengthEditButtonAndHonestDisclaimer() {
        context.getSharedPreferences("logiscam", Context.MODE_PRIVATE).edit()
            .putString("hand_len_index_finger", "7.8")
            .commit()
        val activity = launch("MY_INDEX_FINGER")

        assertFalse(activity.isFinishing)
        val info = activity.findViewById<TextView>(R.id.tvHandInfo)
        assertEquals(View.VISIBLE, info.visibility)
        assertEquals("내 검지 7.8 cm", info.text.toString())
        val edit = activity.findViewById<TextView>(R.id.btnHandEdit)
        assertEquals(View.VISIBLE, edit.visibility)
        assertEquals("수정", edit.text.toString())
        // 내 손 흐름: 주 버튼이 `다음: 내 손 2탭 찍기`, 2단계 칸이 `② 내 손 2탭 (0/2)`입니다.
        assertEquals("다음: 내 손 2탭 찍기", activity.findViewById<TextView>(R.id.btnMeasureStart).text.toString())
        assertTrue(activity.findViewById<TextView>(R.id.tvStep2).text.toString().contains("내 손 2탭 (0/2)"))
        // 정직 안내 1줄이 내 손 문구로 바뀝니다.
        assertEquals(
            "추정치 · 비스듬히 찍으면 ±5~10% 오차 가능",
            activity.findViewById<TextView>(R.id.tvDisclaimer).text.toString()
        )
        // 긴 변 방향 토글은 내 손 모드에서 숨깁니다.
        assertEquals(View.GONE, activity.findViewById<View>(R.id.btnOrientation).visibility)
    }

    @Test
    fun handReferenceWithoutSavedLength_showsMissingStateAndEnterButton() {
        val activity = launch("MY_HAND_SPAN")

        val info = activity.findViewById<TextView>(R.id.tvHandInfo)
        assertEquals(View.VISIBLE, info.visibility)
        assertEquals("한 뼘 길이를 먼저 입력해 주세요.", info.text.toString())
        assertEquals("입력", activity.findViewById<TextView>(R.id.btnHandEdit).text.toString())
        assertEquals("내 손 길이 입력", activity.findViewById<TextView>(R.id.btnMeasureStart).text.toString())
    }
}
