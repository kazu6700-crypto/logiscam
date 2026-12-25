package com.brinworks.logiscam.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.asin
import kotlin.math.sqrt

/**
 * 중력 센서에서 읽은 자세입니다.
 * - [rollDeg]: 화면 평면 안에서의 좌우 기울기. 세로 들면 0°, 가로로 눕히면 ±90°입니다.
 * - [pitchDeg]: 카메라 광축의 상하 기울기. 수평으로 들면 0°, 바닥을 내려다보면 +90°입니다.
 */
data class LevelReading(val rollDeg: Double, val pitchDeg: Double)

/** 기울어진 쪽입니다. 오른쪽이 처졌으면 RIGHT, 왼쪽이 처졌으면 LEFT입니다. */
enum class TiltDirection { LEFT, RIGHT }

/** 레벨 판정 결과입니다. [onTarget]이 참이면 [direction]은 null입니다. */
data class LevelGuide(val onTarget: Boolean, val direction: TiltDirection?)

/**
 * 중력 벡터로 롤·피치를 계산하고, 수평 여부를 판정하며, 저역 통과 평활화를 합니다.
 * 순수 Kotlin이라 단위 테스트로 검증합니다.
 */
object LevelIndicator {

    /** 수평으로 인정하는 좌우 기울기 범위(도)입니다. */
    const val LEVEL_TOLERANCE_DEG = 3.0

    /** [evaluate]에 [pitchTargetDeg]를 넘겼을 때 허용하는 상하 기울기 범위(도)입니다. */
    const val PITCH_TOLERANCE_DEG = 5.0

    /** 저역 통과 평활화 계수입니다. 작을수록 부드럽게 따라갑니다. */
    const val SMOOTHING_ALPHA = 0.2

    /** 중력 벡터(m/s²)가 너무 작으면 자세를 알 수 없어 null을 돌려줍니다. */
    private const val MIN_MAGNITUDE = 1e-3

    /**
     * 안드로이드 중력 센서 값(x, y, z)에서 롤·피치를 계산합니다.
     * 기기가 평평하게 위를 보면 (0, 0, +9.81), 세로로 들면 y가 커집니다.
     */
    fun fromGravity(x: Double, y: Double, z: Double): LevelReading? {
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
        val magnitude = sqrt(x * x + y * y + z * z)
        if (magnitude < MIN_MAGNITUDE) return null
        val nx = x / magnitude
        val ny = y / magnitude
        val nz = (z / magnitude).coerceIn(-1.0, 1.0)
        val roll = Math.toDegrees(atan2(nx, ny))
        val pitch = Math.toDegrees(asin(nz))
        return LevelReading(roll, pitch)
    }

    /** 저역 통과 평활화입니다. 앞선 값이 없으면 새 값을 그대로 돌려줍니다. */
    fun smooth(
        previous: LevelReading?,
        reading: LevelReading,
        alpha: Double = SMOOTHING_ALPHA
    ): LevelReading {
        if (previous == null) return reading
        require(alpha in 0.0..1.0) { "alpha must be in 0..1" }
        val rollDelta = shortestAngleDelta(previous.rollDeg, reading.rollDeg)
        val roll = normalizeDegrees(previous.rollDeg + rollDelta * alpha)
        val pitch = previous.pitchDeg + (reading.pitchDeg - previous.pitchDeg) * alpha
        return LevelReading(roll, pitch)
    }

    /**
     * 수평 여부를 판정합니다.
     * [pitchTargetDeg]를 넘기지 않으면 롤만 봅니다(수평 촬영). 상자 윗면을 내려다보는 촬영이면 90.0을 넘깁니다.
     * 롤은 세로 0°와 가로 ±90° 모두 수평으로 인정합니다.
     */
    fun evaluate(
        reading: LevelReading,
        pitchTargetDeg: Double? = null,
        rollToleranceDeg: Double = LEVEL_TOLERANCE_DEG,
        pitchToleranceDeg: Double = PITCH_TOLERANCE_DEG
    ): LevelGuide {
        require(rollToleranceDeg >= 0.0) { "rollToleranceDeg must not be negative" }
        require(pitchToleranceDeg >= 0.0) { "pitchToleranceDeg must not be negative" }
        if (pitchTargetDeg != null) {
            if (!pitchTargetDeg.isFinite()) return LevelGuide(false, null)
            if (abs(reading.pitchDeg - pitchTargetDeg) > pitchToleranceDeg) {
                return LevelGuide(false, null)
            }
        }
        val nearest = Math.round(reading.rollDeg / 90.0) * 90.0
        val deviation = reading.rollDeg - nearest
        if (abs(deviation) <= rollToleranceDeg) return LevelGuide(true, null)
        val direction = if (deviation > 0.0) TiltDirection.RIGHT else TiltDirection.LEFT
        return LevelGuide(false, direction)
    }

    /** -180..180 범위로 정규화합니다. */
    fun normalizeDegrees(degrees: Double): Double {
        var value = (degrees + 180.0) % 360.0
        if (value < 0.0) value += 360.0
        return value - 180.0
    }

    /** 두 각도 사이의 가장 짧은 차이(-180..180)입니다. */
    private fun shortestAngleDelta(fromDeg: Double, toDeg: Double): Double =
        normalizeDegrees(toDeg - fromDeg)
}
