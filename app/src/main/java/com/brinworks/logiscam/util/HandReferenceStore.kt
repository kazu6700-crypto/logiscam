package com.brinworks.logiscam.util

import android.content.SharedPreferences
import com.brinworks.logiscam.core.HandLengthInput
import com.brinworks.logiscam.core.HandReference
import com.brinworks.logiscam.core.ReferenceType

/**
 * v0.4.3 `내 손(검지 / 한 뼘)` 길이(cm)을 기기 로컬 `SharedPreferences("logiscam")`에 영구 저장합니다.
 * 서버 전송은 없고, 저장값은 3.0~30.0 cm 범위와 0.1 cm 단위로 검증·정규화됩니다.
 */
class HandReferenceStore(private val prefs: SharedPreferences) {

    /** 저장된 길이(cm)입니다. 저장된 적이 없거나 값이 깨졌으면 null입니다. */
    fun lengthCm(hand: HandReference): Double? {
        val raw = prefs.getString(key(hand), null) ?: return null
        return HandLengthInput.parse(raw).cm
    }

    /** 기준물 종류로 조회합니다. 내 손 기준이 아니면 항상 null입니다. */
    fun lengthCm(type: ReferenceType): Double? = type.hand?.let { lengthCm(it) }

    /** 범위 안의 길이를 0.1 cm 단위로 정규화해 저장합니다. 범위 밖이거나 숫자가 아니면 저장하지 않고 false. */
    fun save(hand: HandReference, cm: Double): Boolean {
        if (!HandLengthInput.isValidCm(cm)) return false
        val rounded = HandLengthInput.roundToOneDecimal(cm)
        if (!HandLengthInput.isValidCm(rounded)) return false
        prefs.edit().putString(key(hand), HandLengthInput.formatNumber(rounded)).apply()
        return true
    }

    private fun key(hand: HandReference): String = "hand_len_" + hand.key
}
