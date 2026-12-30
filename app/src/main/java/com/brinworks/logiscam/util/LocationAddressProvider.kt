package com.brinworks.logiscam.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.core.AddressFormat
import com.brinworks.logiscam.core.AppLanguage
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 스탬프에 찍을 위치·주소를 기기 안에서 모아 두는 공급자입니다. (v0.5.2)
 *
 * - 위치 권한이 있으면 `LocationManager`(GPS·네트워크·패시브)로 위치를 받아 두고,
 *   **역지오코딩(Geocoder)** 으로 `경기도 이천시 백사면 도립리` 같은 짧은 행정구역 주소로 다듬습니다([AddressFormat]).
 * - v0.5.3: 시골 지역에서 Geocoder가 리를 `getAddressLine(0)`에만 넣는 경우가 있어 주소 한 줄 원문도 함께 넘깁니다.
 * - 촬영을 막지 않도록 [current]는 언제나 즉시 돌려주는 캐시 스냅샷입니다. 위치·주소 갱신은 백그라운드에서 일어나고
 *   바뀌면 [onChanged]로 알립니다(메인 스레드).
 * - 같은 동네(100m 이내)·10분 안의 좌표는 직전 역지오코딩 결과를 재사용해 네트워크 호출과 지연을 줄입니다.
 * - 인터넷이 꺼져 있거나 Geocoder가 실패하면 주소 없이 위경도만 남기고(스탬프에선 위경도 폴백),
 *   위치 자체를 못 얻으면 빈 값입니다. 어떤 경우에도 예외를 밖으로 던지지 않습니다.
 * - 마지막 스냅샷은 SharedPreferences에 저장해 두어 앱을 다시 열어도 30분 안이면 바로 주소를 보여 줍니다.
 */
class LocationAddressProvider(
    context: Context,
    private val onChanged: () -> Unit
) {

    /** 촬영 순간에 붙잡아 두는 위치·주소 값입니다. */
    data class Snapshot(
        val address: String? = null,
        val latitude: Double? = null,
        val longitude: Double? = null,
        val updatedAtMillis: Long = 0L
    ) {
        val hasCoordinates: Boolean
            get() = latitude != null && longitude != null &&
                latitude.isFinite() && longitude.isFinite()
    }

    companion object {
        /** SharedPreferences 이름 — 앱의 설정 저장소(logiscam)를 그대로 씁니다. */
        private const val PREFS = "logiscam"
        private const val KEY_ADDRESS = "loc_address_v1"
        private const val KEY_LAT = "loc_lat_bits_v1"
        private const val KEY_LON = "loc_lon_bits_v1"
        private const val KEY_AT = "loc_at_v1"

        /** 앱을 다시 열었을 때 저장된 스냅샷을 바로 보여 줄 최대 나이 */
        const val CACHE_TTL_MS = 30 * 60 * 1000L

        /** 이 거리 안이면 직전 역지오코딩 주소를 다시 씁니다. */
        const val REUSE_RADIUS_METERS = 100.0

        /** 역지오코딩 결과를 다시 쓰는 최대 시간 */
        const val REUSE_MAX_AGE_MS = 10 * 60 * 1000L

        /** 마지막으로 받은 위치가 이보다 오래되면 새 위치를 기다립니다. */
        const val LOCATION_MAX_AGE_MS = 5 * 60 * 1000L

        /** 역지오코딩 실패 뒤 다시 시도하기까지의 간격 */
        private const val RETRY_AFTER_FAILURE_MS = 30 * 1000L

        /** 위치 갱신 간격(30초)과 최소 이동 거리(40m) */
        private const val UPDATE_INTERVAL_MS = 30_000L
        private const val UPDATE_MIN_DISTANCE_M = 40f
    }

    private val appContext: Context = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    @Volatile
    private var snapshot: Snapshot = loadCachedSnapshot()

    @Volatile
    private var started = false

    private var lastGeocodedLat: Double? = null
    private var lastGeocodedLon: Double? = null
    private var lastGeocodedAt: Long = 0L
    private var geocodeInFlight = false
    private var pendingLat: Double? = null
    private var pendingLon: Double? = null

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocation(location)
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    init {
        val cached = snapshot
        if (cached.address != null && cached.hasCoordinates) {
            lastGeocodedLat = cached.latitude
            lastGeocodedLon = cached.longitude
            lastGeocodedAt = cached.updatedAtMillis
        }
    }

    /** 지금까지 모아 둔 위치·주소(언제나 즉시 반환, 블로킹 없음) */
    fun current(): Snapshot = snapshot

    fun hasPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    /** 위치 갱신을 시작합니다. 권한이 없으면 아무것도 하지 않습니다. */
    fun start() {
        if (!hasPermission()) return
        if (started) return
        val lm = locationManager ?: return
        started = true
        try {
            val providers: List<String> = lm.allProviders ?: emptyList()
            for (provider in listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )) {
                if (!providers.contains(provider)) continue
                try {
                    lm.requestLocationUpdates(provider, UPDATE_INTERVAL_MS, UPDATE_MIN_DISTANCE_M, locationListener, Looper.getMainLooper())
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
        primeFromLastKnown(lm)
        requestSingleUpdate(lm)
    }

    /** 위치 갱신을 멈춥니다(화면이 백그라운드로 갈 때). 캐시 스냅샷은 남습니다. */
    fun stop() {
        started = false
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Throwable) {
        }
    }

    /** 촬영 직전에 부르는 단발 위치 요청입니다. 결과가 오면 [onChanged]로 알리고, 없으면 캐시를 그대로 씁니다. */
    fun refreshNow() {
        if (!hasPermission()) return
        requestSingleUpdate(locationManager ?: return)
    }

    /** 공급자를 모두 정리합니다(Activity 소멸 시). */
    fun shutdown() {
        stop()
        try {
            worker.shutdownNow()
        } catch (_: Throwable) {
        }
    }

    // ------------------------------------------------------------------ 내부

    private fun primeFromLastKnown(lm: LocationManager) {
        val candidates = ArrayList<Location>(3)
        for (provider in listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )) {
            val loc = try {
                lm.getLastKnownLocation(provider)
            } catch (_: Throwable) {
                null
            }
            if (loc != null) candidates += loc
        }
        val now = System.currentTimeMillis()
        val freshest = candidates
            .filter { loc -> loc.latitude.isFinite() && loc.longitude.isFinite() }
            .filter { loc -> now - loc.time in 0..LOCATION_MAX_AGE_MS }
            .maxByOrNull { it.time }
        if (freshest != null) handleLocation(freshest)
    }

    private fun requestSingleUpdate(lm: LocationManager) {
        val provider = pickProvider(lm) ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lm.getCurrentLocation(
                    provider,
                    null,
                    ContextCompat.getMainExecutor(appContext),
                    currentLocationConsumer
                )
            } else {
                @Suppress("DEPRECATION")
                lm.requestSingleUpdate(provider, locationListener, Looper.getMainLooper())
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * v0.5.4: `LocationManager.getCurrentLocation()` 결과를 받아 처리합니다.
     *
     * 이 콜백은 위치를 받지 못하면(시간 초과·공급자 꺼짐 등) **`null`로 불릴 수 있습니다.**
     * v0.5.3까지는 Kotlin의 `override fun accept(location: Location)`으로 널 불가 타입을 받아,
     * Kotlin이 생성하는 널 검사에서 `NullPointerException: Parameter specified as non-null is null`이 나
     * 메인 스레드가 종료됐습니다
     * (브린폰 실기기 스택: LocationAddressProvider.kt:209 → LocationManager$GetCurrentLocationTransport).
     * v0.5.4부터는 null이면 조용히 무시하고, 위치가 있을 때만 [handleLocation]으로 넘깁니다.
     */
    internal fun onCurrentLocation(location: Location?) {
        if (location == null) return
        try {
            handleLocation(location)
        } catch (_: Throwable) {
        }
    }

    /**
     * v0.5.4: `getCurrentLocation`에 넘기는 콜백입니다. null을 그대로 받을 수 있도록 Java
     * [CurrentLocationConsumer]로 두었습니다(Kotlin으로 받으면 널 검사에서 NPE가 납니다).
     */
    internal val currentLocationConsumer: java.util.function.Consumer<Location> =
        CurrentLocationConsumer { location -> onCurrentLocation(location) }

    private fun pickProvider(lm: LocationManager): String? = try {
        when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.PASSIVE_PROVIDER) -> LocationManager.PASSIVE_PROVIDER
            else -> null
        }
    } catch (_: Throwable) {
        null
    }

    private fun handleLocation(location: Location) {
        val lat = location.latitude
        val lon = location.longitude
        if (!lat.isFinite() || !lon.isFinite()) return
        val now = System.currentTimeMillis()
        val previous = snapshot
        val sameArea = previous.hasCoordinates &&
            AddressFormat.distanceMeters(previous.latitude!!, previous.longitude!!, lat, lon) <= REUSE_RADIUS_METERS

        // 직전 역지오코딩 주소를 그대로 쓸 수 있으면 네트워크 호출 없이 확정합니다.
        if (previous.address != null && AddressFormat.canReuseCachedAddress(
                lastGeocodedLat, lastGeocodedLon, lastGeocodedAt, lat, lon, now,
                REUSE_RADIUS_METERS, REUSE_MAX_AGE_MS
            )
        ) {
            publish(previous.address, lat, lon, now)
            return
        }

        // 좌표를 먼저 반영합니다. 다른 동네로 멀어졌으면 낡은 주소는 지웁니다(위경도 폴백).
        publish(if (sameArea) previous.address else null, lat, lon, now)
        requestGeocode(lat, lon)
    }

    private fun requestGeocode(lat: Double, lon: Double) {
        if (geocodeInFlight) {
            pendingLat = lat
            pendingLon = lon
            return
        }
        geocodeInFlight = true
        try {
            worker.execute {
                val found = geocodeSync(lat, lon)
                mainHandler.post {
                    geocodeInFlight = false
                    val now = System.currentTimeMillis()
                    if (found != null) {
                        lastGeocodedLat = lat
                        lastGeocodedLon = lon
                        lastGeocodedAt = now
                        publish(found, lat, lon, now)
                    } else {
                        // 실패(오프라인·Geocoder 없음): 30초 뒤 같은 시도가 또 오면 다시 해 봅니다.
                        lastGeocodedLat = lat
                        lastGeocodedLon = lon
                        lastGeocodedAt = now - (REUSE_MAX_AGE_MS - RETRY_AFTER_FAILURE_MS)
                        val cur = snapshot
                        val keep = cur.address?.takeIf {
                            cur.hasCoordinates &&
                                AddressFormat.distanceMeters(cur.latitude!!, cur.longitude!!, lat, lon) <= REUSE_RADIUS_METERS
                        }
                        publish(keep, lat, lon, now)
                    }
                    val nextLat = pendingLat
                    val nextLon = pendingLon
                    pendingLat = null
                    pendingLon = null
                    if (nextLat != null && nextLon != null) requestGeocode(nextLat, nextLon)
                }
            }
        } catch (_: Throwable) {
            geocodeInFlight = false
        }
    }

    /** 백그라운드 스레드에서 역지오코딩합니다(Android 13+ 비동기 콜백도 짧게 기다려 같은 결과로 맞춥니다). */
    private fun geocodeSync(lat: Double, lon: Double): String? {
        return try {
            if (!Geocoder.isPresent()) return null
            val geocoder = Geocoder(appContext, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val latch = CountDownLatch(1)
                var result: String? = null
                geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        // v0.5.4: 이 콜백은 바인더 스레드에서 불립니다. 예외가 밖으로 새면 앱이 종료되므로 여기서 막습니다.
                        try {
                            result = addresses?.firstOrNull()?.let { shortFromAddress(it) }
                        } catch (_: Throwable) {
                            result = null
                        } finally {
                            latch.countDown()
                        }
                    }

                    override fun onError(errorMessage: String?) {
                        latch.countDown()
                    }
                })
                latch.await(4, TimeUnit.SECONDS)
                result
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()?.let { shortFromAddress(it) }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun shortFromAddress(address: Address): String? {
        // v0.5.3: 리(예: 도립리)가 구성 요소가 아니라 주소 한 줄(getAddressLine(0))에만 들어오는 경우를 보완합니다.
        val line = try {
            address.getAddressLine(0)
        } catch (_: Throwable) {
            null
        }
        return AddressFormat.shortAddress(
            AddressFormat.Parts(
                adminArea = address.adminArea,
                locality = address.locality,
                subLocality = address.subLocality,
                thoroughfare = address.thoroughfare,
                addressLine = line
            ),
            currentLanguage()
        )
    }

    private fun currentLanguage(): AppLanguage {
        val tag = try {
            appContext.resources.configuration.locales[0].language
        } catch (_: Throwable) {
            "ko"
        }
        return AppLanguage.fromTag(tag) ?: AppLanguage.KOREAN
    }

    private fun publish(address: String?, lat: Double?, lon: Double?, at: Long) {
        val cleanAddress = address?.trim()?.takeIf { it.isNotEmpty() }
        val next = Snapshot(cleanAddress, lat, lon, at)
        if (next == snapshot) return
        snapshot = next
        saveSnapshot(next)
        mainHandler.post {
            try {
                onChanged()
            } catch (_: Throwable) {
            }
        }
    }

    private fun saveSnapshot(value: Snapshot) {
        try {
            prefs.edit()
                .putString(KEY_ADDRESS, value.address)
                .putLong(KEY_LAT, (value.latitude ?: Double.NaN).toRawBits())
                .putLong(KEY_LON, (value.longitude ?: Double.NaN).toRawBits())
                .putLong(KEY_AT, value.updatedAtMillis)
                .apply()
        } catch (_: Throwable) {
        }
    }

    private fun loadCachedSnapshot(): Snapshot {
        return try {
            val at = prefs.getLong(KEY_AT, 0L)
            val now = System.currentTimeMillis()
            if (at <= 0L || now < at || now - at > CACHE_TTL_MS) return Snapshot()
            val lat = Double.fromBits(prefs.getLong(KEY_LAT, Double.NaN.toRawBits())).takeIf { it.isFinite() }
            val lon = Double.fromBits(prefs.getLong(KEY_LON, Double.NaN.toRawBits())).takeIf { it.isFinite() }
            val address = prefs.getString(KEY_ADDRESS, null)?.trim()?.takeIf { it.isNotEmpty() }
            if (lat == null || lon == null) Snapshot() else Snapshot(address, lat, lon, at)
        } catch (_: Throwable) {
            Snapshot()
        }
    }
}
