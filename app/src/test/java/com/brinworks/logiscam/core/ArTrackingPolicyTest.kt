package com.brinworks.logiscam.core

import android.view.Surface
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableArcoreNotInstalledException
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException
import org.junit.Assert.assertEquals
import org.junit.Test

/** v0.4.3 AR 추적 상태·오류 코드 정책 테스트. */
class ArTrackingPolicyTest {

    @Test
    fun tracking_isAlwaysTrackingPhase() {
        assertEquals(
            ArTrackingPhase.TRACKING,
            ArTrackingPolicy.phase(ArTrackStatus.TRACKING, hasTrackedOnce = false, msSinceResume = 0, msSinceLastTracking = 0)
        )
        assertEquals(
            ArTrackingPhase.TRACKING,
            ArTrackingPolicy.phase(ArTrackStatus.TRACKING, hasTrackedOnce = true, msSinceResume = 9000, msSinceLastTracking = 9000)
        )
    }

    @Test
    fun pausedBeforeFirstTracking_waitsForWarmupGraceBeforeShowingCard() {
        // 세션 직후 정상 초기화 구간: 유예 시간 안에는 카드를 띄우지 않습니다.
        assertEquals(
            ArTrackingPhase.WARMUP,
            ArTrackingPolicy.phase(ArTrackStatus.PAUSED, hasTrackedOnce = false, msSinceResume = 0, msSinceLastTracking = 0)
        )
        assertEquals(
            ArTrackingPhase.WARMUP,
            ArTrackingPolicy.phase(ArTrackStatus.PAUSED, hasTrackedOnce = false, msSinceResume = 3999, msSinceLastTracking = 3999)
        )
        assertEquals(
            ArTrackingPhase.PAUSED_CARD,
            ArTrackingPolicy.phase(ArTrackStatus.PAUSED, hasTrackedOnce = false, msSinceResume = 4000, msSinceLastTracking = 4000)
        )
    }

    @Test
    fun pausedAfterTracking_usesShortLostGrace() {
        assertEquals(
            ArTrackingPhase.WARMUP,
            ArTrackingPolicy.phase(ArTrackStatus.PAUSED, hasTrackedOnce = true, msSinceResume = 10000, msSinceLastTracking = 1499)
        )
        assertEquals(
            ArTrackingPhase.PAUSED_CARD,
            ArTrackingPolicy.phase(ArTrackStatus.PAUSED, hasTrackedOnce = true, msSinceResume = 10000, msSinceLastTracking = 1500)
        )
    }

    @Test
    fun stopped_showsCardAfterGraceOrOnceTracked() {
        assertEquals(
            ArTrackingPhase.WARMUP,
            ArTrackingPolicy.phase(ArTrackStatus.STOPPED, hasTrackedOnce = false, msSinceResume = 100, msSinceLastTracking = 100)
        )
        assertEquals(
            ArTrackingPhase.STOPPED_CARD,
            ArTrackingPolicy.phase(ArTrackStatus.STOPPED, hasTrackedOnce = false, msSinceResume = 4000, msSinceLastTracking = 4000)
        )
        assertEquals(
            ArTrackingPhase.STOPPED_CARD,
            ArTrackingPolicy.phase(ArTrackStatus.STOPPED, hasTrackedOnce = true, msSinceResume = 100, msSinceLastTracking = 100)
        )
    }

    @Test
    fun hintFor_mapsArCoreTrackingFailureReasons() {
        assertEquals(ArFailureHint.DARK, ArTrackingPolicy.hintFor("INSUFFICIENT_LIGHT"))
        assertEquals(ArFailureHint.PLAIN_SURFACE, ArTrackingPolicy.hintFor("INSUFFICIENT_FEATURES"))
        assertEquals(ArFailureHint.MOVING_FAST, ArTrackingPolicy.hintFor("EXCESSIVE_MOTION"))
        assertEquals(ArFailureHint.CAMERA_BUSY, ArTrackingPolicy.hintFor("CAMERA_UNAVAILABLE"))
        assertEquals(ArFailureHint.INTERNAL, ArTrackingPolicy.hintFor("BAD_STATE"))
        assertEquals(ArFailureHint.UNKNOWN, ArTrackingPolicy.hintFor("NONE"))
        assertEquals(ArFailureHint.UNKNOWN, ArTrackingPolicy.hintFor(null))
        // 소문자로 들어와도 같은 안내를 고릅니다.
        assertEquals(ArFailureHint.DARK, ArTrackingPolicy.hintFor("insufficient_light"))
    }

    @Test
    fun trackingCode_keepsRawArCoreNamesForDiagnosis() {
        assertEquals(
            "TrackingState=PAUSED · INSUFFICIENT_FEATURES",
            ArTrackingPolicy.trackingCode(ArTrackStatus.PAUSED, "INSUFFICIENT_FEATURES")
        )
        assertEquals("TrackingState=PAUSED · NONE", ArTrackingPolicy.trackingCode(ArTrackStatus.PAUSED, null))
        assertEquals("TrackingState=STOPPED · NONE", ArTrackingPolicy.trackingCode(ArTrackStatus.STOPPED, "NONE"))
        assertEquals("TrackingState=TRACKING · NONE", ArTrackingPolicy.trackingCode(ArTrackStatus.TRACKING, ""))
    }

    @Test
    fun errorCode_usesExceptionClassName() {
        assertEquals("CameraNotAvailableException", ArTrackingPolicy.errorCode(CameraNotAvailableException()))
        assertEquals("UnavailableDeviceNotCompatibleException", ArTrackingPolicy.errorCode(UnavailableDeviceNotCompatibleException()))
        assertEquals("UnavailableArcoreNotInstalledException", ArTrackingPolicy.errorCode(UnavailableArcoreNotInstalledException()))
        assertEquals("IllegalStateException", ArTrackingPolicy.errorCode(IllegalStateException("boom")))
        assertEquals("UnknownError", ArTrackingPolicy.errorCode(null))
    }

    @Test
    fun rotationDegrees_convertsSurfaceRotationConstantsToArcCoreDegrees() {
        assertEquals(0, ArTrackingPolicy.rotationDegrees(Surface.ROTATION_0))
        assertEquals(90, ArTrackingPolicy.rotationDegrees(Surface.ROTATION_90))
        assertEquals(180, ArTrackingPolicy.rotationDegrees(Surface.ROTATION_180))
        assertEquals(270, ArTrackingPolicy.rotationDegrees(Surface.ROTATION_270))
        assertEquals(0, ArTrackingPolicy.rotationDegrees(99))
    }
}
