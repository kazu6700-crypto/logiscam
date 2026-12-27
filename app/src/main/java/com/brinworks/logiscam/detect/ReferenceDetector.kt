package com.brinworks.logiscam.detect

import android.graphics.Bitmap
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.Vec2
import com.brinworks.logiscam.core.horizontalEdgeAverage
import com.brinworks.logiscam.core.orderQuad
import com.brinworks.logiscam.core.polygonArea
import com.brinworks.logiscam.core.verticalEdgeAverage
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 사진에서 기준물로 그럴듯한 사각형 하나를 찾습니다.
 * OpenCV가 초기화되지 않거나 후보가 없으면 null을 돌려주고, 화면은 수동 네 모서리 지정으로 넘어갑니다.
 */
object ReferenceDetector {

    private const val MAX_DETECT_SIDE = 960.0

    /** 검출 후보와 그 점수입니다. 점수가 [DetectionConfidence.MIN_ACCEPT_SCORE] 이상일 때만 화면에 표시합니다. */
    data class ReferenceDetection(val corners: List<Vec2>, val score: Double)

    fun detect(bitmap: Bitmap, type: ReferenceType): ReferenceDetection? {
        if (bitmap.width < 32 || bitmap.height < 32) return null
        val initialized = try {
            OpenCVLoader.initLocal()
        } catch (_: Throwable) {
            false
        }
        if (!initialized) return null

        val created = ArrayList<Mat>()
        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()
        try {
            val rgba = Mat().also { created += it }
            Utils.bitmapToMat(bitmap, rgba)

            val scale = min(1.0, MAX_DETECT_SIDE / max(bitmap.width, bitmap.height))
            val sw = (bitmap.width * scale).toInt().coerceAtLeast(32)
            val sh = (bitmap.height * scale).toInt().coerceAtLeast(32)
            val resized = Mat().also { created += it }
            Imgproc.resize(rgba, resized, Size(sw.toDouble(), sh.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)

            val gray = Mat().also { created += it }
            Imgproc.cvtColor(resized, gray, Imgproc.COLOR_RGBA2GRAY)

            val blurred = Mat().also { created += it }
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)

            // 1) Canny 가장자리
            val edges = Mat().also { created += it }
            Imgproc.Canny(blurred, edges, 40.0, 130.0)
            val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
            val dilated = Mat().also { created += it }
            Imgproc.dilate(edges, dilated, kernel)
            Imgproc.findContours(dilated, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)

            // 2) 적응 임계값과 Otsu 이진화: 흰 운송장·A4처럼 내부가 균일한 기준물의 바깥 윤곽을 잡습니다.
            val adaptive = Mat().also { created += it }
            Imgproc.adaptiveThreshold(
                blurred, adaptive, 255.0, Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY, 31, 2.0
            )
            val contours2 = ArrayList<MatOfPoint>()
            val hierarchy2 = Mat().also { created += it }
            Imgproc.findContours(adaptive, contours2, hierarchy2, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            contours.addAll(contours2)

            val otsu = Mat().also { created += it }
            Imgproc.threshold(blurred, otsu, 0.0, 255.0, Imgproc.THRESH_BINARY + Imgproc.THRESH_OTSU)
            val contours3 = ArrayList<MatOfPoint>()
            val hierarchy3 = Mat().also { created += it }
            Imgproc.findContours(otsu, contours3, hierarchy3, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
            contours.addAll(contours3)

            var best: List<Vec2>? = null
            var bestScore = 0.0
            val expectedAspect = type.aspect
            val invScale = bitmap.width.toDouble() / sw

            val minContourArea = sw.toDouble() * sh.toDouble() * 0.006
            for (contour in contours) {
                val contourPoints = contour.toArray()
                if (contourPoints.size < 4) continue
                if (Imgproc.contourArea(contour) < minContourArea) continue
                val curve = MatOfPoint2f(*contourPoints)
                val approx = MatOfPoint2f()
                try {
                    val perimeter = Imgproc.arcLength(curve, true)
                    if (perimeter < 40.0) continue
                    Imgproc.approxPolyDP(curve, approx, 0.02 * perimeter, true)
                    if (approx.total() != 4L) continue
                    val raw = approx.toArray().map { Vec2(it.x, it.y) }
                    val ordered = orderQuad(raw) ?: continue
                    val score = scoreCandidate(ordered, sw.toDouble(), sh.toDouble(), expectedAspect) ?: continue
                    if (score > bestScore) {
                        bestScore = score
                        best = ordered.map { Vec2(it.x * invScale, it.y * invScale) }
                    }
                } finally {
                    try { curve.release() } catch (_: Throwable) { }
                    try { approx.release() } catch (_: Throwable) { }
                }
            }
            // 후보의 점수까지 돌려줍니다. 표시 여부(신뢰도 문턱)는 DetectionConfidence가 정합니다.
            val bestCorners = best
            return if (bestCorners != null && bestScore > 0.0) ReferenceDetection(bestCorners, bestScore) else null
        } catch (_: Throwable) {
            return null
        } finally {
            for (mat in created) {
                try { mat.release() } catch (_: Throwable) { }
            }
            for (contour in contours) {
                try { contour.release() } catch (_: Throwable) { }
            }
            try { hierarchy.release() } catch (_: Throwable) { }
        }
    }

    private fun scoreCandidate(
        ordered: List<Vec2>,
        width: Double,
        height: Double,
        expectedAspect: Double
    ): Double? {
        val area = polygonArea(ordered)
        val areaFraction = area / (width * height)
        if (areaFraction < 0.012 || areaFraction > 0.78) return null

        val horizontal = horizontalEdgeAverage(ordered)
        val vertical = verticalEdgeAverage(ordered)
        if (min(horizontal, vertical) < 12.0) return null
        val imageAspect = max(horizontal, vertical) / min(horizontal, vertical)
        if (imageAspect > 6.0) return null

        // 사진 전체 테두리를 기준물로 잘못 잡는 경우를 거릅니다.
        val borderCount = ordered.count { p ->
            p.x <= 2.0 || p.y <= 2.0 || p.x >= width - 2.0 || p.y >= height - 2.0
        }
        if (borderCount >= 3) return null

        val aspectLog = ln(imageAspect / expectedAspect)
        val aspectFactor = exp(-0.5 * (aspectLog / 0.75) * (aspectLog / 0.75))

        val h1 = ordered[0].distanceTo(ordered[1])
        val h2 = ordered[3].distanceTo(ordered[2])
        val v1 = ordered[0].distanceTo(ordered[3])
        val v2 = ordered[1].distanceTo(ordered[2])
        val regularH = min(h1, h2) / max(h1, h2)
        val regularV = min(v1, v2) / max(v1, v2)
        val regularity = (0.55 + 0.45 * regularH) * (0.55 + 0.45 * regularV)

        val borderFactor = if (borderCount >= 2) 0.35 else 1.0
        val areaFactor = sqrt(areaFraction)
        val score = areaFactor * aspectFactor * regularity * borderFactor
        return if (abs(score) < 1e-9) null else score
    }
}
