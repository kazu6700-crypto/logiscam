package com.brinworks.logiscam.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** 화면·사진 픽셀 좌표와 기준 평면의 mm 좌표에 함께 쓰는 2차원 점입니다. */
data class Vec2(val x: Double, val y: Double) {
    fun distanceTo(other: Vec2): Double = hypot(other.x - x, other.y - y)

    /** v0.10.0: x·y 가 모두 유한한 숫자인지(NaN·무한대 방어)입니다. */
    fun isFinite(): Boolean = x.isFinite() && y.isFinite()
}

/** Shoelace 공식으로 다각형 넓이를 구합니다. */
fun polygonArea(points: List<Vec2>): Double {
    if (points.size < 3) return 0.0
    var sum = 0.0
    for (i in points.indices) {
        val a = points[i]
        val b = points[(i + 1) % points.size]
        sum += a.x * b.y - b.x * a.y
    }
    return abs(sum) / 2.0
}

/** 네 점이 볼록 사각형인지 확인합니다. */
fun isConvexQuad(points: List<Vec2>): Boolean {
    if (points.size != 4) return false
    var sign = 0
    for (i in 0 until 4) {
        val a = points[i]
        val b = points[(i + 1) % 4]
        val c = points[(i + 2) % 4]
        val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
        if (abs(cross) < 1e-9) return false
        val current = if (cross > 0) 1 else -1
        if (sign == 0) sign = current else if (sign != current) return false
    }
    return true
}

/**
 * 흩어진 네 점을 화면 기준 시계 방향(왼쪽 위 → 오른쪽 위 → 오른쪽 아래 → 왼쪽 아래)으로 정렬합니다.
 * 사진 좌표는 y축이 아래로 향하므로 각도 오름차순이 시계 방향이 됩니다.
 */
fun orderQuad(points: List<Vec2>): List<Vec2>? {
    if (points.size != 4) return null
    for (i in points.indices) {
        for (j in i + 1 until points.size) {
            if (points[i].distanceTo(points[j]) < 1e-6) return null
        }
    }
    val cx = points.sumOf { it.x } / 4.0
    val cy = points.sumOf { it.y } / 4.0
    val sorted = points.sortedBy { atan2(it.y - cy, it.x - cx) }
    val start = sorted.indices.minWithOrNull(
        compareBy<Int>({ sorted[it].x + sorted[it].y }, { sorted[it].y })
    ) ?: return null
    val rotated = List(4) { sorted[(start + it) % 4] }
    if (polygonArea(rotated) < 1e-6) return null
    if (!isConvexQuad(rotated)) return null
    return rotated
}

/** 사각형의 위·아래 변 평균 길이입니다. */
fun horizontalEdgeAverage(ordered: List<Vec2>): Double {
    require(ordered.size == 4)
    return (ordered[0].distanceTo(ordered[1]) + ordered[3].distanceTo(ordered[2])) / 2.0
}

/** 사각형의 왼쪽·오른쪽 변 평균 길이입니다. */
fun verticalEdgeAverage(ordered: List<Vec2>): Double {
    require(ordered.size == 4)
    return (ordered[0].distanceTo(ordered[3]) + ordered[1].distanceTo(ordered[2])) / 2.0
}
