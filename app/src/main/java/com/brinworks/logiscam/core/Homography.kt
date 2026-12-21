package com.brinworks.logiscam.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * 평면 사영 변환(호모그래피)입니다. 기준물 네 모서리의 사진 픽셀 좌표를
 * 기준물의 실제 mm 좌표로 옮기는 데 사용합니다. 순수 Kotlin으로 계산합니다.
 */
class Homography private constructor(private val h: DoubleArray) {

    /** 사진 픽셀 점을 기준 평면의 mm 점으로 옮깁니다. 소실점에 걸리면 null입니다. */
    fun map(point: Vec2): Vec2? {
        val den = h[6] * point.x + h[7] * point.y + h[8]
        if (abs(den) < 1e-9) return null
        val x = (h[0] * point.x + h[1] * point.y + h[2]) / den
        val y = (h[3] * point.x + h[4] * point.y + h[5]) / den
        if (!x.isFinite() || !y.isFinite()) return null
        return Vec2(x, y)
    }

    companion object {
        /** 점 순서가 같은 네 쌍의 대응점으로 호모그래피를 만듭니다. 퇴화한 경우 null입니다. */
        fun fromPoints(source: List<Vec2>, destination: List<Vec2>): Homography? {
            if (source.size != 4 || destination.size != 4) return null
            val srcNorm = normalize(source) ?: return null
            val dstNorm = normalize(destination) ?: return null

            val a = Array(8) { DoubleArray(8) }
            val b = DoubleArray(8)
            for (i in 0 until 4) {
                val u = srcNorm.points[i].x
                val v = srcNorm.points[i].y
                val x = dstNorm.points[i].x
                val y = dstNorm.points[i].y
                val row = i * 2
                a[row][0] = u
                a[row][1] = v
                a[row][2] = 1.0
                a[row][6] = -x * u
                a[row][7] = -x * v
                b[row] = x
                a[row + 1][3] = u
                a[row + 1][4] = v
                a[row + 1][5] = 1.0
                a[row + 1][6] = -y * u
                a[row + 1][7] = -y * v
                b[row + 1] = y
            }
            val solution = solveLinear(a, b) ?: return null
            val hNorm = doubleArrayOf(
                solution[0], solution[1], solution[2],
                solution[3], solution[4], solution[5],
                solution[6], solution[7], 1.0
            )
            // H = Tdst^-1 * Hnorm * Tsrc
            val h = multiply(multiply(dstNorm.inverse, hNorm), srcNorm.transform)
            val scale = h[8]
            if (abs(scale) < 1e-12) return null
            return Homography(h)
        }

        private data class Normalized(
            val points: List<Vec2>,
            val transform: DoubleArray,
            val inverse: DoubleArray
        )

        private fun normalize(points: List<Vec2>): Normalized? {
            val cx = points.sumOf { it.x } / points.size
            val cy = points.sumOf { it.y } / points.size
            val meanDistance = points.sumOf { hypot(it.x - cx, it.y - cy) } / points.size
            if (meanDistance < 1e-9) return null
            val s = sqrt(2.0) / meanDistance
            val normalized = points.map { Vec2((it.x - cx) * s, (it.y - cy) * s) }
            val transform = doubleArrayOf(
                s, 0.0, -s * cx,
                0.0, s, -s * cy,
                0.0, 0.0, 1.0
            )
            val inverse = doubleArrayOf(
                1.0 / s, 0.0, cx,
                0.0, 1.0 / s, cy,
                0.0, 0.0, 1.0
            )
            return Normalized(normalized, transform, inverse)
        }

        /** 3x3 행렬 곱셈(행 우선 9개 원소)입니다. */
        private fun multiply(a: DoubleArray, b: DoubleArray): DoubleArray {
            val out = DoubleArray(9)
            for (row in 0 until 3) {
                for (col in 0 until 3) {
                    var sum = 0.0
                    for (k in 0 until 3) {
                        sum += a[row * 3 + k] * b[k * 3 + col]
                    }
                    out[row * 3 + col] = sum
                }
            }
            return out
        }

        /** 부분 피벗 가우스 소거법으로 8x8 연립방정식을 풉니다. */
        private fun solveLinear(matrix: Array<DoubleArray>, vector: DoubleArray): DoubleArray? {
            val n = vector.size
            val a = Array(n) { matrix[it].copyOf() }
            val b = vector.copyOf()
            for (col in 0 until n) {
                var pivot = col
                var maxAbs = abs(a[col][col])
                for (row in col + 1 until n) {
                    val value = abs(a[row][col])
                    if (value > maxAbs) {
                        maxAbs = value
                        pivot = row
                    }
                }
                if (maxAbs < 1e-12) return null
                if (pivot != col) {
                    val tempRow = a[col]
                    a[col] = a[pivot]
                    a[pivot] = tempRow
                    val tempB = b[col]
                    b[col] = b[pivot]
                    b[pivot] = tempB
                }
                val pivotValue = a[col][col]
                for (row in col + 1 until n) {
                    val factor = a[row][col] / pivotValue
                    if (factor == 0.0) continue
                    a[row][col] = 0.0
                    for (k in col + 1 until n) {
                        a[row][k] -= factor * a[col][k]
                    }
                    b[row] -= factor * b[col]
                }
            }
            val x = DoubleArray(n)
            for (row in n - 1 downTo 0) {
                var sum = b[row]
                for (k in row + 1 until n) {
                    sum -= a[row][k] * x[k]
                }
                x[row] = sum / a[row][row]
            }
            return if (x.all { it.isFinite() }) x else null
        }
    }
}
