package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.5.2 스탬프 주소 포맷(행정구역 정제·중복 제거·위경도 폴백·캐시 재사용) 테스트. */
class AddressFormatTest {

    @Test
    fun shortAddress_keepsAdministrativeAreaUpToRiOrDong() {
        // 대표님 예시: 경기도 이천시 백사면 도림리
        val icheon = AddressFormat.Parts(
            adminArea = "경기도",
            locality = "이천시",
            subLocality = "백사면",
            thoroughfare = "도림리"
        )
        assertEquals("경기도 이천시 백사면 도림리", AddressFormat.shortAddress(icheon, AppLanguage.KOREAN))

        // 서울 강남 역삼동 (thoroughfare 가 도로명 `역삼로`면 버리고 동까지만)
        val seoul = AddressFormat.Parts(
            adminArea = "서울특별시",
            locality = "강남구",
            subLocality = "역삼동",
            thoroughfare = "역삼로"
        )
        assertEquals("서울특별시 강남구 역삼동", AddressFormat.shortAddress(seoul, AppLanguage.KOREAN))
    }

    @Test
    fun shortAddress_removesDuplicatesAndContainedParts() {
        // subLocality 가 locality 와 겹치면 한 번만
        val dup = AddressFormat.Parts(
            adminArea = "경기도",
            locality = "이천시",
            subLocality = "이천시",
            thoroughfare = "도림리"
        )
        assertEquals("경기도 이천시 도림리", AddressFormat.shortAddress(dup, AppLanguage.KOREAN))
        // thoroughfare 가 subLocality 와 겹치면 버림
        val dupTail = AddressFormat.Parts(
            adminArea = "경기도",
            locality = "이천시",
            subLocality = "백사면",
            thoroughfare = "백사면"
        )
        assertEquals("경기도 이천시 백사면", AddressFormat.shortAddress(dupTail, AppLanguage.KOREAN))
        // 빈 조각은 건너뜀
        val sparse = AddressFormat.Parts(adminArea = "  ", locality = "이천시", subLocality = null, thoroughfare = "도림리")
        assertEquals("이천시 도림리", AddressFormat.shortAddress(sparse, AppLanguage.KOREAN))
    }

    @Test
    fun shortAddress_dropsCountryNumbersAndRoadNames() {
        val withCountry = AddressFormat.Parts(
            adminArea = "대한민국",
            locality = "경기도",
            subLocality = "이천시",
            thoroughfare = "백사면"
        )
        assertEquals("경기도 이천시 백사면", AddressFormat.shortAddress(withCountry, AppLanguage.KOREAN))

        // 번지·도로명(숫자 포함)은 버림
        val numbered = AddressFormat.Parts(
            adminArea = "경기도",
            locality = "이천시",
            subLocality = "백사면 도림리 123-4",
            thoroughfare = "도림로 12번길"
        )
        assertEquals("경기도 이천시", AddressFormat.shortAddress(numbered, AppLanguage.KOREAN))

        // 아무것도 못 만들면 null (줄을 그리지 않음)
        assertNull(AddressFormat.shortAddress(AddressFormat.Parts(thoroughfare = "도림로"), AppLanguage.KOREAN))
        assertNull(AddressFormat.shortAddress(AddressFormat.Parts(adminArea = " ", locality = ""), AppLanguage.KOREAN))
    }

    @Test
    fun shortAddress_joinsEnglishPartsWithCommas() {
        val en = AddressFormat.Parts(
            adminArea = "Gyeonggi-do",
            locality = "Icheon-si",
            subLocality = "Baeksa-myeon",
            thoroughfare = "Dorim-ri"
        )
        assertEquals("Gyeonggi-do, Icheon-si, Baeksa-myeon, Dorim-ri", AddressFormat.shortAddress(en, AppLanguage.ENGLISH))
        val road = en.copy(thoroughfare = "Dorim-ro")
        assertEquals("Gyeonggi-do, Icheon-si, Baeksa-myeon", AddressFormat.shortAddress(road, AppLanguage.ENGLISH))
    }

    @Test
    fun coordinateText_formatsFiveDecimalsAndRejectsInvalidValues() {
        assertEquals("위도 37.40712, 경도 127.53959", AddressFormat.coordinateText(37.407123, 127.539587, AppLanguage.KOREAN))
        assertEquals("Lat 37.40712, Lon 127.53959", AddressFormat.coordinateText(37.407123, 127.539587, AppLanguage.ENGLISH))
        // 잘못된 값·기본값(0,0)은 null
        assertNull(AddressFormat.coordinateText(null, 127.0, AppLanguage.KOREAN))
        assertNull(AddressFormat.coordinateText(Double.NaN, 127.0, AppLanguage.KOREAN))
        assertNull(AddressFormat.coordinateText(91.0, 127.0, AppLanguage.KOREAN))
        assertNull(AddressFormat.coordinateText(37.0, 181.0, AppLanguage.KOREAN))
        assertNull(AddressFormat.coordinateText(0.0, 0.0, AppLanguage.KOREAN))
    }

    @Test
    fun locationLine_addressFirstThenCoordinatesThenNull() {
        assertEquals(
            "경기도 이천시 백사면 도림리",
            AddressFormat.locationLine(" 경기도 이천시 백사면 도림리 ", 37.4, 127.5, AppLanguage.KOREAN)
        )
        assertEquals(
            "위도 37.40712, 경도 127.53959",
            AddressFormat.locationLine(null, 37.40712, 127.53959, AppLanguage.KOREAN)
        )
        assertEquals(
            "위도 37.40712, 경도 127.53959",
            AddressFormat.locationLine("   ", 37.40712, 127.53959, AppLanguage.KOREAN)
        )
        assertNull(AddressFormat.locationLine(null, null, null, AppLanguage.KOREAN))
    }

    @Test
    fun distanceMeters_andCacheReuseRule() {
        // 같은 자리(0m)와 100m 이내는 재사용
        assertEquals(0.0, AddressFormat.distanceMeters(37.40712, 127.53959, 37.40712, 127.53959), 0.01)
        val about50m = AddressFormat.distanceMeters(37.40712, 127.53959, 37.40712 + 0.00045, 127.53959)
        assertTrue("expected ~50m but was $about50m", about50m in 40.0..60.0)

        val now = 1_000_000_000L
        assertTrue(
            AddressFormat.canReuseCachedAddress(37.40712, 127.53959, now - 60_000L, 37.40712, 127.53959, now)
        )
        // 200m 이상 떨어지면 새로 조회
        assertFalse(
            AddressFormat.canReuseCachedAddress(37.40712, 127.53959, now - 60_000L, 37.40712 + 0.002, 127.53959, now)
        )
        // 10분이 넘으면 새로 조회
        assertFalse(
            AddressFormat.canReuseCachedAddress(37.40712, 127.53959, now - 11 * 60 * 1000L, 37.40712, 127.53959, now)
        )
        // 캐시가 없거나 시간이 거꾸로면 재사용하지 않음
        assertFalse(AddressFormat.canReuseCachedAddress(null, null, now, 37.4, 127.5, now))
        assertFalse(AddressFormat.canReuseCachedAddress(37.4, 127.5, now + 5_000L, 37.4, 127.5, now))
    }
}
