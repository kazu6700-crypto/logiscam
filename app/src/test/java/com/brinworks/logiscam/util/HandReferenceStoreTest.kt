package com.brinworks.logiscam.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.HandReference
import com.brinworks.logiscam.core.ReferenceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** v0.4.3 내 손 길이(cm) SharedPreferences 로컬 영구 저장 테스트. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HandReferenceStoreTest {

    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var store: HandReferenceStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        prefs = context.getSharedPreferences("logiscam", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        store = HandReferenceStore(prefs)
    }

    @Test
    fun emptyAtFirst() {
        assertNull(store.lengthCm(HandReference.INDEX_FINGER))
        assertNull(store.lengthCm(HandReference.HAND_SPAN))
        assertNull(store.lengthCm(ReferenceType.MY_INDEX_FINGER))
        // 카드·A4 기준은 내 손 저장소와 무관하게 항상 null입니다.
        assertNull(store.lengthCm(ReferenceType.CARD))
    }

    @Test
    fun savesRoundedValueAndPersistsPerHand() {
        assertTrue(store.save(HandReference.INDEX_FINGER, 7.84))
        assertTrue(store.save(HandReference.HAND_SPAN, 20.5))
        assertEquals(7.8, store.lengthCm(HandReference.INDEX_FINGER)!!, 1e-9)
        assertEquals(20.5, store.lengthCm(HandReference.HAND_SPAN)!!, 1e-9)
        // 새 저장소 인스턴스에서도 같은 SharedPreferences에서 읽힙니다(영구 저장).
        val another = HandReferenceStore(prefs)
        assertEquals(7.8, another.lengthCm(ReferenceType.MY_INDEX_FINGER)!!, 1e-9)
        assertEquals("7.8", prefs.getString("hand_len_index_finger", null))
        assertEquals("20.5", prefs.getString("hand_len_hand_span", null))
    }

    @Test
    fun rejectsOutOfRangeOrInvalidValuesAndKeepsPrevious() {
        assertTrue(store.save(HandReference.INDEX_FINGER, 7.8))
        assertFalse(store.save(HandReference.INDEX_FINGER, 2.9))
        assertFalse(store.save(HandReference.INDEX_FINGER, 30.1))
        assertFalse(store.save(HandReference.INDEX_FINGER, Double.NaN))
        assertFalse(store.save(HandReference.INDEX_FINGER, -7.0))
        assertEquals(7.8, store.lengthCm(HandReference.INDEX_FINGER)!!, 1e-9)
    }

    @Test
    fun corruptStoredValueIsTreatedAsMissing() {
        prefs.edit().putString("hand_len_index_finger", "abc").commit()
        assertNull(store.lengthCm(HandReference.INDEX_FINGER))
        prefs.edit().putString("hand_len_index_finger", "99").commit()
        assertNull(store.lengthCm(HandReference.INDEX_FINGER))
    }
}
