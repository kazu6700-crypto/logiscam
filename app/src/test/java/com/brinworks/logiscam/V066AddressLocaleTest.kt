package com.brinworks.logiscam

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AddressFormat
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.util.LocaleHelper
import com.brinworks.logiscam.util.LocationAddressProvider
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
import java.io.File
import java.util.Locale

/**
 * v0.6.6 주소 언어 불일치 수정 계약 테스트(Robolectric + 순수 Kotlin).
 *
 * 대표님 지적(2026-12-31 23:28 KST, LIN CAM v0.6.4 EN 모드 실기기 스크린샷): "주소가 한글이야"
 * — 상단은 `EN`, 시간·날짜는 영어인데 주소만 `경기도 이천시 백사면 모전리`로 나왔습니다.
 *
 * ① `AddressFormat` 이 영어(`Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri`)·
 *    중국어 간체(`京畿道 利川市 柏沙面 毛田里`) 주소를 짧은 행정구역으로 다듬고, 한국어 동작은 그대로다
 * ② 오프라인(역지오코딩 실패)이면 현재 언어의 위경도 폴백(`Lat …, Lon …` / `纬度 …, 经度 …`)을 쓴다
 * ③ 캐시 재사용 조건에 언어 태그가 들어간다 — 언어가 다르거나 옛 캐시(태그 없음)면 재사용하지 않는다
 * ④ 저장된 스냅샷의 언어가 앱 언어와 다르면 주소는 버리고 좌표만 남긴다(좌표 폴백 + 새 언어로 재조회)
 * ⑤ `LocationAddressProvider` 는 앱 언어 로캘(`LocaleHelper.localeFor(language)`)로 Geocoder를 만들고,
 *    `MainActivity` 는 현재 앱 언어를 넘긴다(기기 시스템 언어 `Locale.getDefault()` 미사용)
 * ⑥ 보너스: 영어 하단 탭 `Photo measure` 잘림 → `Measure` 로 줄여 384dp 에서 잘리지 않는다
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V066AddressLocaleTest {

    private val prefsName = "logiscam"

    @Before
    fun resetPrefs() {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun putCachedSnapshot(
        address: String?,
        languageTag: String?,
        at: Long = System.currentTimeMillis(),
        lat: Double = 37.40712,
        lon: Double = 127.53959
    ) {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
            .putString("loc_address_v1", address)
            .putLong("loc_lat_bits_v1", lat.toRawBits())
            .putLong("loc_lon_bits_v1", lon.toRawBits())
            .putLong("loc_at_v1", at)
            .putString("loc_lang_v1", languageTag)
            .commit()
    }

    // ---------------------------------------------------------------- ① AddressFormat: 영어·중국어

    @Test
    fun englishPartsAndAddressLine_formatAsShortCommaSeparatedAdminArea() {
        val parts = AddressFormat.Parts(
            adminArea = "Gyeonggi-do",
            locality = "Icheon-si",
            subLocality = "Baeksa-myeon",
            thoroughfare = "Mojeon-ri"
        )
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(parts, AppLanguage.ENGLISH)
        )

        // 주소 한 줄만 와도 국가명·번지를 빼고 행정구역까지
        val lineOnly = AddressFormat.Parts(
            addressLine = "South Korea Gyeonggi-do Icheon-si Baeksa-myeon Mojeon-ri 93"
        )
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(lineOnly, AppLanguage.ENGLISH)
        )

        // 도로명(thoroughfare 가 -ro)은 버리고 면까지
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon",
            AddressFormat.shortAddress(parts.copy(thoroughfare = "Iyeo-ro"), AppLanguage.ENGLISH)
        )

        // 구성 요소에 리가 없고 주소 한 줄에만 리가 있어도 보탭니다.
        val withLine = parts.copy(
            thoroughfare = "Iyeo-ro",
            addressLine = "South Korea, Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri 93"
        )
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri",
            AddressFormat.shortAddress(withLine, AppLanguage.ENGLISH)
        )
    }

    @Test
    fun chineseGeocoderPartsAndAddressLine_formatAsShortChineseAdminArea() {
        val parts = AddressFormat.Parts(
            adminArea = "京畿道",
            locality = "利川市",
            subLocality = "柏沙面",
            thoroughfare = "毛田里"
        )
        assertEquals("京畿道 利川市 柏沙面 毛田里", AddressFormat.shortAddress(parts, AppLanguage.CHINESE))

        // 주소 한 줄만: 국가명 `韩国` 은 버리고 한자 행정구역만
        val lineOnly = AddressFormat.Parts(addressLine = "韩国 京畿道 利川市 柏沙面 毛田里 93")
        assertEquals("京畿道 利川市 柏沙面 毛田里", AddressFormat.shortAddress(lineOnly, AppLanguage.CHINESE))

        // 번호가 글자에 붙은 주소 한 줄(중국어 표기에서 흔한 형태)도 번호만 떼고 살립니다.
        val gluedLine = AddressFormat.Parts(addressLine = "韩国 京畿道 利川市 柏沙面 毛田里93")
        assertEquals("京畿道 利川市 柏沙面 毛田里", AddressFormat.shortAddress(gluedLine, AppLanguage.CHINESE))

        // 도로명(路)은 버리고 면까지
        assertEquals(
            "京畿道 利川市 柏沙面",
            AddressFormat.shortAddress(parts.copy(thoroughfare = "利川路"), AppLanguage.CHINESE)
        )
    }

    @Test
    fun chineseMode_keepsLegacyKoreanParts_andToleratesRomanizedParts_emptyGivesNull() {
        // 기존 동작 유지(v0.6.4 회귀 방지): 중국어 화면에서 한글 행정구역이 오면 그대로 다듬습니다.
        val korean = AddressFormat.Parts(
            adminArea = "경기도", locality = "이천시", subLocality = "백사면", thoroughfare = "모전리"
        )
        assertEquals("경기도 이천시 백사면 모전리", AddressFormat.shortAddress(korean, AppLanguage.CHINESE))

        // 중국어 응답이 일부 로마자로 와도 버리지 않고 이어 줍니다.
        val mixed = AddressFormat.Parts(
            adminArea = "京畿道", locality = "利川市", subLocality = "Baeksa-myeon", thoroughfare = "Mojeon-ri"
        )
        assertEquals("京畿道 利川市 Baeksa-myeon Mojeon-ri", AddressFormat.shortAddress(mixed, AppLanguage.CHINESE))

        // 빈 값·숫자만 있으면 null(줄을 그리지 않고 위경도 폴백)
        assertNull(AddressFormat.shortAddress(AddressFormat.Parts(), AppLanguage.ENGLISH))
        assertNull(AddressFormat.shortAddress(AddressFormat.Parts(addressLine = "   "), AppLanguage.CHINESE))
        assertNull(AddressFormat.shortAddress(AddressFormat.Parts(addressLine = "93-1 101"), AppLanguage.ENGLISH))
        assertNull(AddressFormat.shortAddress(AddressFormat.Parts(adminArea = " ", locality = ""), AppLanguage.ENGLISH))
    }

    // ---------------------------------------------------------------- ② 오프라인 폴백(현재 언어)

    @Test
    fun offlineCoordinateFallback_usesCurrentLanguage() {
        assertEquals(
            "Lat 37.40712, Lon 127.53959",
            AddressFormat.locationLine(null, 37.40712, 127.53959, AppLanguage.ENGLISH)
        )
        assertEquals(
            "纬度 37.40712, 经度 127.53959",
            AddressFormat.locationLine(null, 37.40712, 127.53959, AppLanguage.CHINESE)
        )
        assertEquals(
            "위도 37.40712, 경도 127.53959",
            AddressFormat.locationLine(null, 37.40712, 127.53959, AppLanguage.KOREAN)
        )
        // 주소가 있으면 위경도보다 주소가 먼저입니다.
        assertEquals(
            "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri",
            AddressFormat.locationLine(
                "Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri", 37.4, 127.5, AppLanguage.ENGLISH
            )
        )
    }

    // ---------------------------------------------------------------- ③ 캐시 재사용 키에 언어 태그

    @Test
    fun cacheReuse_requiresSameLanguageTag_andRejectsUntaggedLegacyCache() {
        val now = 1_000_000_000L
        val lat = 37.40712
        val lon = 127.53959

        // 같은 언어 태그면 기존처럼 재사용
        assertTrue(
            AddressFormat.canReuseCachedAddress(
                lat, lon, now - 60_000L, lat, lon, now, 100.0, 600_000L, "en", "en"
            )
        )
        // 언어가 다르면 재사용하지 않고 새 언어로 다시 조회
        assertFalse(
            AddressFormat.canReuseCachedAddress(
                lat, lon, now - 60_000L, lat, lon, now, 100.0, 600_000L, "ko", "en"
            )
        )
        // 캐시에 언어 태그가 없으면(옛 버전 캐시) 믿지 않고 다시 조회
        assertFalse(
            AddressFormat.canReuseCachedAddress(
                lat, lon, now - 60_000L, lat, lon, now, 100.0, 600_000L, null, "en"
            )
        )
        // 언어 태그를 안 넘기는 기존 호출은 그대로 동작(회귀 방지)
        assertTrue(AddressFormat.canReuseCachedAddress(lat, lon, now - 60_000L, lat, lon, now))
    }

    @Test
    fun appLanguageLocaleTags_areStableCacheKeys_koEnZhCN() {
        assertEquals("ko", LocaleHelper.localeFor(AppLanguage.KOREAN).toLanguageTag())
        assertEquals("en", LocaleHelper.localeFor(AppLanguage.ENGLISH).toLanguageTag())
        assertEquals("zh-CN", LocaleHelper.localeFor(AppLanguage.CHINESE).toLanguageTag())
        // 중국어는 간체 지역(zh-CN)을 명시한 로캘을 그대로 씁니다.
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleHelper.localeFor(AppLanguage.CHINESE))
    }

    // ---------------------------------------------------------------- ④ 저장 스냅샷 언어 불일치 → 주소 폐기

    @Test
    fun cachedAddressInAnotherLanguage_isDropped_whileCoordinatesKept() {
        // v0.6.5까지는 한국어(시스템 언어) 주소가 EN 모드에서도 그대로 보였습니다.
        putCachedSnapshot("경기도 이천시 백사면 모전리", "ko")

        val en = LocationAddressProvider(appContext(), AppLanguage.ENGLISH) {}
        assertNull("다른 언어 주소는 현재 언어 스탬프에 남지 않아야 합니다", en.current().address)
        assertTrue("좌표는 남아 있어야 위경도 폴백을 그립니다", en.current().hasCoordinates)
        assertEquals(37.40712, en.current().latitude!!, 1e-6)
        assertEquals(127.53959, en.current().longitude!!, 1e-6)
        // prefs에 남은 옛 한국어 주소도 정리됩니다.
        val prefs = appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        assertNull(prefs.getString("loc_address_v1", null))
        assertNull(prefs.getString("loc_lang_v1", null))
        en.shutdown()

        // 같은 언어 태그면 저장된 주소를 그대로 보여 줍니다(오프라인 재실행 경험 유지).
        putCachedSnapshot("Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri", "en")
        val enSame = LocationAddressProvider(appContext(), AppLanguage.ENGLISH) {}
        assertEquals("Gyeonggi-do, Icheon-si, Baeksa-myeon, Mojeon-ri", enSame.current().address)
        assertEquals("en", enSame.current().languageTag)
        enSame.shutdown()

        // zh-CN 태그로 받은 주소는 중국어 모드에서만 유지하고, 한국어 모드에서는 버립니다.
        putCachedSnapshot("京畿道 利川市 柏沙面 毛田里", "zh-CN")
        val zh = LocationAddressProvider(appContext(), AppLanguage.CHINESE) {}
        assertEquals("京畿道 利川市 柏沙面 毛田里", zh.current().address)
        assertEquals("zh-CN", zh.current().languageTag)
        zh.shutdown()
        val ko = LocationAddressProvider(appContext(), AppLanguage.KOREAN) {}
        assertNull(ko.current().address)
        assertTrue(ko.current().hasCoordinates)
        ko.shutdown()
    }

    @Test
    fun legacyCacheWithoutLanguageTag_isReGeocoded_notShownAsCurrentLanguage() {
        // v0.6.5까지의 캐시에는 언어 태그가 없습니다(당시엔 기기 시스템 언어로 조회).
        putCachedSnapshot("경기도 이천시 백사면 모전리", null)
        val ko = LocationAddressProvider(appContext(), AppLanguage.KOREAN) {}
        assertNull("언어 태그 없는 옛 캐시 주소는 그대로 믿지 않고 다시 조회합니다", ko.current().address)
        assertTrue(ko.current().hasCoordinates)
        ko.shutdown()
    }

    // ---------------------------------------------------------------- ⑤ 소스 계약·MainActivity 연결

    @Test
    fun sourceContract_geocoderUsesAppLanguageLocale_languageTagInCacheKey_mainPassesLanguage() {
        val providerSrc = File("src/main/java/com/brinworks/logiscam/util/LocationAddressProvider.kt").readText()
        assertTrue(providerSrc.contains("LocaleHelper.localeFor(language)"))
        assertTrue(providerSrc.contains("Geocoder(appContext, geocoderLocale)"))
        assertFalse(
            "기기 시스템 언어(Locale.getDefault())로 Geocoder를 만들지 않습니다",
            providerSrc.contains("Geocoder(appContext, Locale.getDefault())")
        )
        assertTrue("저장 캐시에 언어 태그 키를 씁니다", providerSrc.contains("loc_lang_v1"))
        val reuseCall = providerSrc.substringAfter("AddressFormat.canReuseCachedAddress(").substringBefore(")")
        assertTrue("재사용 판단에 언어 태그를 넘깁니다", reuseCall.contains("lastGeocodedLanguageTag") && reuseCall.contains("languageTag"))
        val loadBlock = providerSrc.substringAfter("private fun loadCachedSnapshot()")
        assertTrue("읽을 때 언어 태그가 다르면 주소를 버립니다", loadBlock.contains("storedTag == languageTag"))

        val mainSrc = File("src/main/java/com/brinworks/logiscam/MainActivity.kt").readText()
        assertTrue(mainSrc.contains("LocationAddressProvider(applicationContext, language)"))
        assertTrue("언어가 다른 공급자는 정리합니다", mainSrc.contains("it.language != language"))
    }

    @Test
    fun mainActivity_startsProviderWithCurrentAppLanguage_andDropsOtherLanguageCachedAddress() {
        val app = appContext() as Application
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        app.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
            .putBoolean("coach_date_v1", true)
            .putString("app_language", "en")
            .commit()
        putCachedSnapshot("경기도 이천시 백사면 모전리", "ko")

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val activity = controller.get()

        val provider = MainActivity::class.java.getDeclaredField("locationProvider").apply { isAccessible = true }
            .get(activity) as LocationAddressProvider?
        assertNotNull("위치 권한이 있으면 공급자가 시작되어야 합니다", provider)
        assertEquals(AppLanguage.ENGLISH, provider!!.language)
        assertNull("EN 모드에서 한국어 캐시 주소를 보여 주지 않습니다", provider.current().address)
        assertTrue(provider.current().hasCoordinates)

        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    // ---------------------------------------------------------------- ⑥ 영어 하단 탭 잘림

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS-w384dp-h780dp-xxhdpi")
    fun englishBottomTabs_fitWithoutEllipsisAt384dp() {
        val ctx = ContextThemeWrapper(appContext(), R.style.Theme_LogiScam_Dark)
        val root = LayoutInflater.from(ctx).inflate(R.layout.activity_main, null)
        val d = ctx.resources.displayMetrics.density
        val w = (384 * d).toInt()
        val h = (780 * d).toInt()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)

        val photo = root.findViewById<TextView>(R.id.btnModePhoto)
        assertEquals("Photo measure → Measure", "Measure", photo.text.toString())
        for (id in listOf(R.id.btnModeVideo, R.id.btnModeDate, R.id.btnModePhoto)) {
            val tab = root.findViewById<TextView>(id)
            val name = ctx.resources.getResourceEntryName(id)
            val textWidth = tab.paint.measureText(tab.text.toString())
            assertTrue("$name '${tab.text}' ($textWidth px) must fit in ${tab.width} px", textWidth <= tab.width + 1f)
            assertEquals("$name must be single line", 1, tab.lineCount)
        }
    }
}
