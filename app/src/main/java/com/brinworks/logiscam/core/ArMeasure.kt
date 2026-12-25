package com.brinworks.logiscam.core

import java.util.Locale
import kotlin.math.sqrt

/** ARCore 월드 좌표(미터)의 한 점입니다. ARCore 없이도 계산과 테스트를 할 수 있게 따로 둡니다. */
data class Vec3(val x: Float, val y: Float, val z: Float)

/** 화면 픽셀 좌표입니다. [visible]은 화면과 깊이 범위 안에 들어왔는지를 뜻합니다. */
data class ScreenPoint(val x: Float, val y: Float, val visible: Boolean)

/**
 * AR 줄자 계산입니다. 거리는 ARCore와 같은 미터 단위로 받아 mm로 바꾸고,
 * 표시는 사진 측정과 같은 [formatDistance](10cm 미만 mm, 그 이상 cm)를 씁니다.
 */
object ArMeasure {

    /** 이보다 가까운 두 점은 같은 점을 두 번 누른 것으로 보고 구간으로 만들지 않습니다. */
    const val MIN_SEGMENT_MM = 5.0

    /** AR 줄자 시험본에서 인정하는 한 구간 최대 길이입니다(10m). */
    const val MAX_SEGMENT_MM = 10_000.0

    fun distanceMeters(a: Vec3, b: Vec3): Float {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun distanceMm(a: Vec3, b: Vec3): Double = distanceMeters(a, b).toDouble() * 1000.0

    /** 두 점 사이를 측정 구간으로 인정할 수 있는지 봅니다. */
    fun isValidSegment(mm: Double): Boolean =
        mm.isFinite() && mm >= MIN_SEGMENT_MM && mm <= MAX_SEGMENT_MM

    /** 한 구간 길이 표시입니다. 예: 42.1 cm, 8 mm, -- */
    fun formatLength(mm: Double?): String = formatDistance(mm)

    /** 여러 구간의 합계 표시입니다. 1m 이상은 m로, 그 아래는 [formatDistance]를 씁니다. */
    fun formatTotalLength(totalMm: Double?): String {
        if (totalMm == null || !totalMm.isFinite() || totalMm < 0.0) return "--"
        return if (totalMm >= 1000.0) {
            String.format(Locale.ROOT, "%.2f m", totalMm / 1000.0)
        } else {
            formatDistance(totalMm)
        }
    }

    /** 유효한 구간 길이(mm)만 더합니다. */
    fun totalMm(segmentsMm: List<Double>): Double =
        segmentsMm.filter { it.isFinite() && it >= 0.0 }.sum()

    fun midpoint(a: Vec3, b: Vec3): Vec3 =
        Vec3((a.x + b.x) / 2f, (a.y + b.y) / 2f, (a.z + b.z) / 2f)
}

/**
 * ARCore 카메라의 view·projection 행렬을 합친 view-projection 행렬(열 우선 4x4)로
 * 월드 좌표를 화면 픽셀로 옮깁니다. ARCore가 없어도 단위 테스트로 검증할 수 있는 순수 계산입니다.
 */
object ArProjection {

    /**
     * [world]를 [width]×[height] 화면의 픽셀로 투영합니다.
     * 카메라 뒤(클립 w ≤ 0)이거나 값이 이상하면 null, 화면 밖이면 visible=false로 좌표는 돌려줍니다.
     */
    fun project(viewProjection: FloatArray, world: Vec3, width: Int, height: Int): ScreenPoint? {
        if (viewProjection.size != 16 || width <= 0 || height <= 0) return null
        val m = viewProjection
        val x = world.x.toDouble()
        val y = world.y.toDouble()
        val z = world.z.toDouble()
        val clipX = m[0] * x + m[4] * y + m[8] * z + m[12]
        val clipY = m[1] * x + m[5] * y + m[9] * z + m[13]
        val clipZ = m[2] * x + m[6] * y + m[10] * z + m[14]
        val clipW = m[3] * x + m[7] * y + m[11] * z + m[15]
        if (!clipW.isFinite() || clipW <= 1e-6) return null
        val ndcX = clipX / clipW
        val ndcY = clipY / clipW
        val ndcZ = clipZ / clipW
        if (!ndcX.isFinite() || !ndcY.isFinite() || !ndcZ.isFinite()) return null
        val screenX = ((ndcX + 1.0) * 0.5 * width).toFloat()
        val screenY = ((1.0 - ndcY) * 0.5 * height).toFloat()
        if (!screenX.isFinite() || !screenY.isFinite()) return null
        val visible = ndcZ in -1.0..1.0 && ndcX in -1.0..1.0 && ndcY in -1.0..1.0
        return ScreenPoint(screenX, screenY, visible)
    }

    /** view-projection 행렬을 곱한 뒤의 정규화 기기 좌표(NDC)를 돌려줍니다. 카메라 뒤면 null입니다. */
    fun toNdc(viewProjection: FloatArray, world: Vec3): Vec3? {
        if (viewProjection.size != 16) return null
        val m = viewProjection
        val x = world.x.toDouble()
        val y = world.y.toDouble()
        val z = world.z.toDouble()
        val w = m[3] * x + m[7] * y + m[11] * z + m[15]
        if (!w.isFinite() || w <= 1e-6) return null
        val ndcX = (m[0] * x + m[4] * y + m[8] * z + m[12]) / w
        val ndcY = (m[1] * x + m[5] * y + m[9] * z + m[13]) / w
        val ndcZ = (m[2] * x + m[6] * y + m[10] * z + m[14]) / w
        if (!ndcX.isFinite() || !ndcY.isFinite() || !ndcZ.isFinite()) return null
        return Vec3(ndcX.toFloat(), ndcY.toFloat(), ndcZ.toFloat())
    }
}
