package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.HandLengthError
import com.brinworks.logiscam.core.HandLengthInput
import com.brinworks.logiscam.core.HandReference
import com.brinworks.logiscam.core.ReferenceType
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

/**
 * v0.4.3 `내 손(검지 / 한 뼘)` 길이 입력 시트입니다.
 * - 기준물이 `내 손`인데 저장된 길이가 없으면 화면에서 자동으로 열립니다.
 * - 저장된 길이가 있으면 `수정` 버튼으로 다시 열어 바꿉니다.
 * - 3.0~30.0 cm 범위 밖·빈 값·문자는 각각 다른 안내를 보여 주고 저장하지 않습니다.
 */
object HandLengthSheet {

    fun show(
        activity: AppCompatActivity,
        type: ReferenceType,
        initialCm: Double?,
        onSaved: (Double) -> Unit
    ) {
        val hand: HandReference = type.hand ?: return
        val dialog = BottomSheetDialog(activity)
        val view = activity.layoutInflater.inflate(R.layout.sheet_hand_length, null)
        dialog.setContentView(view)

        val et = view.findViewById<EditText>(R.id.etHandLength)
        val error = view.findViewById<TextView>(R.id.tvHandLengthError)
        val hint = view.findViewById<TextView>(R.id.tvHandSheetHint)
        view.findViewById<TextView>(R.id.tvHandSheetTitle).text = activity.getString(R.string.hand_length_sheet_title)
        hint.text = activity.getString(
            if (hand == HandReference.INDEX_FINGER) R.string.hand_index_hint else R.string.hand_span_hint
        )
        if (initialCm != null && HandLengthInput.isValidCm(initialCm)) {
            et.setText(HandLengthInput.formatNumber(initialCm))
            et.setSelection(et.text.length)
        }

        fun showError(message: String) {
            error.text = message
            error.visibility = View.VISIBLE
        }

        fun submit() {
            val result = HandLengthInput.parse(et.text?.toString())
            if (result.cm == null) {
                val message = when (result.error) {
                    HandLengthError.EMPTY -> activity.getString(R.string.hand_length_error_empty)
                    HandLengthError.NOT_A_NUMBER -> activity.getString(R.string.hand_length_error_number)
                    HandLengthError.OUT_OF_RANGE -> activity.getString(R.string.hand_length_error_range)
                    null -> activity.getString(R.string.hand_length_error_number)
                }
                showError(message)
                return
            }
            onSaved(result.cm)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.btnHandLengthSave).setOnClickListener { submit() }
        view.findViewById<View>(R.id.btnHandSheetClose).setOnClickListener { dialog.dismiss() }
        et.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }
        // 아직 저장된 길이가 없으면 저장 제목을 안내문으로 바꿔 준다.
        if (initialCm == null) {
            et.postDelayed({
                val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
            }, 150L)
        }

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                BottomSheetBehavior.from(sheet).apply {
                    skipCollapsed = true
                    state = BottomSheetBehavior.STATE_EXPANDED
                }
            }
            // v0.4.1 규칙: 키보드(IME) 높이만큼 아래 패딩을 줘 저장 버튼이 키보드에 가리지 않게 합니다.
            ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
                val imeBottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                v.updatePadding(bottom = imeBottom)
                insets
            }
            ViewCompat.requestApplyInsets(view)
        }
        dialog.show()
        et.requestFocus()
    }
}
