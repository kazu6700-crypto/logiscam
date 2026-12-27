package com.brinworks.logiscam.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.Coordinates
import com.brinworks.logiscam.core.LocationFormatter
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 스탬프 기본값(날짜·시간·현재 위치)의 위치 부분입니다. (v0.4.2)
 *
 * - 위치 권한이 있으면 LocationManager(GPS·NETWORK)의 마지막 위치를 읽고, 3초 간격으로 갱신을 받습니다.
 * - 좌표가 오면 백그라운드 스레드에서 Geocoder(기기 OS 서비스, 무료·API 키 불필요)로 짧은 주소를 만들고
 *   실패·오프라인·시간 초과면 좌표 표시로 폴백합니다.
 * - 권한이 없거나 거부돼도 예외를 밖으로 던지지 않습니다. 화면은 "위치 권한 필요"만 보여 주고 촬영은 그대로 동작합니다.
 * - 앱의 INTERNET 권한은 그대로 두지 않습니다(Geocoder 는 OS 서비스가 자기 통신으로 처리).
 */
class LocationTracker(
    context: Context,
    private val onChanged: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val locationManager = try {
        appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    } catch (_: Throwable) {
        null
    }
    private val geocoder: Geocoder? = try {
        if (Geocoder.isPresent()) Geocoder(appContext, Locale.KOREA) else null
    } catch (_: Throwable) {
        null
    }
    private val geocodeExecutor = Executors.newSingleThreadExecutor()

    private var listener: LocationListener? = null
    private var started = false

    @Volatile private var coordinates: Coordinates? = null
    @Volatile private var address: String? = null
    @Volatile private var geocoding = false
    @Volatile private var geocodeGeneration = 0

    /** 위치 권한(정확 또는 대략)이 있는지 확인합니다. */
    fun hasPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun currentCoordinates(): Coordinates? = coordinates

    /** 워터마크 위치 줄 값(접두어 제외)입니다. 예: "경기 이천시 백사면", "37.27, 127.49", "위치 확인 중", "위치 권한 필요". */
    fun currentLocationText(language: AppLanguage): String =
        LocationFormatter.displayText(hasPermission(), address, coordinates, language)

    /** 화면이 보일 때 부릅니다. 권한이 없으면 아무것도 하지 않고 상태만 알립니다. */
    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasPermission()) {
            stopInternal()
            notifyChanged()
            return
        }
        if (started) return
        val manager = locationManager ?: return
        started = true
        try {
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            val best = providers
                .mapNotNull { provider -> try { manager.getLastKnownLocation(provider) } catch (_: Throwable) { null } }
                .maxByOrNull { it.time }
            if (best != null) acceptLocation(best)
        } catch (_: Throwable) {
            // 마지막 위치를 못 읽어도 아래 실시간 요청은 계속합니다.
        }
        val locationListener = LocationListener { location: Location ->
            acceptLocation(location)
        }
        listener = locationListener
        for (provider in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (manager.isProviderEnabled(provider)) {
                    manager.requestLocationUpdates(provider, 3000L, 1f, locationListener, Looper.getMainLooper())
                }
            } catch (_: Throwable) {
                // 권한·기기 문제로 한 provider 가 실패해도 다른 provider 는 계속 시도합니다.
            }
        }
    }

    /** 화면이 가려지면 위치 갱신을 멈춥니다. 마지막 좌표·주소는 남겨 둡니다. */
    fun stop() {
        stopInternal()
    }

    fun shutdown() {
        stopInternal()
        try { geocodeExecutor.shutdownNow() } catch (_: Throwable) { }
    }

    private fun stopInternal() {
        val current = listener
        listener = null
        started = false
        if (current != null) {
            try { locationManager?.removeUpdates(current) } catch (_: Throwable) { }
        }
    }

    private fun acceptLocation(location: Location) {
        val lat = location.latitude
        val lng = location.longitude
        val next = Coordinates(lat, lng)
        if (!next.isUsable) return
        val previous = coordinates
        coordinates = next
        val movedFar = previous == null || distanceMeters(previous, next) > 40.0
        if (movedFar) {
            address = null
            requestGeocode(next)
        }
        notifyChanged()
    }

    private fun requestGeocode(target: Coordinates) {
        val coder = geocoder ?: return
        val generation = ++geocodeGeneration
        geocoding = true
        // Geocoder 가 응답 없이 멈춘 경우에도 2.5초 뒤 잠금을 풀고 좌표 표시로 남깁니다.
        mainHandler.postDelayed({
            if (geocodeGeneration == generation && geocoding) geocoding = false
        }, GEOCODE_TIMEOUT_MS)
        try {
            geocodeExecutor.execute {
                val resolved = try {
                    @Suppress("DEPRECATION")
                    val results = coder.getFromLocation(target.latitude, target.longitude, 1)
                    val a = results?.firstOrNull()
                    if (a == null) null else LocationFormatter.shortAddress(
                        a.adminArea,
                        a.locality,
                        a.subLocality ?: a.subAdminArea,
                        a.thoroughfare
                    )
                } catch (_: Throwable) {
                    null
                }
                mainHandler.post {
                    if (geocodeGeneration != generation) return@post
                    geocoding = false
                    address = resolved
                    notifyChanged()
                }
            }
        } catch (_: Throwable) {
            geocoding = false
        }
    }

    private fun notifyChanged() {
        try { onChanged() } catch (_: Throwable) { }
    }

    private fun distanceMeters(a: Coordinates, b: Coordinates): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLng = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLng / 2).pow(2)
        return 2 * earthRadius * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    companion object {
        /** 역지오코딩을 기다리는 최대 시간입니다. 지나면 좌표 표시로 폴백합니다. */
        const val GEOCODE_TIMEOUT_MS = 2500L
    }
}
