package com.brinworks.logiscam.detect

import android.content.Context
import android.graphics.Bitmap
import com.brinworks.logiscam.core.AiBox
import com.brinworks.logiscam.core.AiHandInput
import com.brinworks.logiscam.core.AiMeasureAnalyzer
import com.brinworks.logiscam.core.AiMeasureFailure
import com.brinworks.logiscam.core.AiMeasureOutcome
import com.brinworks.logiscam.core.AiMeasurePlanner
import com.brinworks.logiscam.core.BoxEdgeRefiner
import com.brinworks.logiscam.core.DetectionConfidence
import com.brinworks.logiscam.core.ReferenceType
import com.brinworks.logiscam.core.Vec2
import com.brinworks.logiscam.core.orderQuad
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * v0.10.0 온디바이스 무료 AI 엔진 — MediaPipe Tasks Vision 0.10.21 (Apache License 2.0).
 *
 *  - 손 21관절: Hand Landmarker · `assets/hand_landmarker.task` (float16, 7,819,105 B)
 *  - 사물 감지: Object Detector / EfficientDet-Lite0 · `assets/efficientdet_lite0.tflite` (int8, 4,602,795 B)
 *  - 카드·A4·운송장: 기존 OpenCV 사각형 검출([ReferenceDetector])로 기준물 네 모서리를 찾고, 사물만 AI 로 찾습니다.
 *
 * 두 모델 모두 기기 안에서만 추론하며 사진을 네트워크로 보내지 않습니다(유지비 0원·오프라인).
 * 시간이 걸리는 추론은 [AiMeasureService.analyze] 를 부르는 쪽이 `Dispatchers.Default` 에서 실행합니다.
 */
object MediaPipeAiEngine : AiEngine {

    const val HAND_MODEL_ASSET = "hand_landmarker.task"
    const val OBJECT_MODEL_ASSET = "efficientdet_lite0.tflite"

    /** 긴 변이 이보다 크면 분석용으로 줄여서 추론합니다(속도·메모리 절약). 좌표는 원본 기준으로 되돌립니다. */
    const val ANALYSIS_MAX_SIDE = 1024

    /** EfficientDet-Lite0 점수 문턱입니다. 이보다 낮은 박스는 받지 않습니다. */
    const val OBJECT_SCORE_THRESHOLD = 0.30f
    const val MAX_OBJECT_RESULTS = 8

    /** 손 감지 문턱값(MediaPipe HandLandmarkerOptions). */
    const val HAND_DETECTION_CONFIDENCE = 0.5f
    const val HAND_PRESENCE_CONFIDENCE = 0.5f

    @Volatile
    private var handLandmarker: HandLandmarker? = null

    @Volatile
    private var objectDetector: ObjectDetector? = null

    override fun analyze(
        context: Context,
        bitmap: Bitmap,
        referenceType: ReferenceType,
        longHorizontal: Boolean,
        orientationUserSet: Boolean,
        handLengthCm: Double?
    ): AiMeasureOutcome {
        if (bitmap.width < 32 || bitmap.height < 32) {
            return AiMeasureOutcome.Failure(AiMeasureFailure.INVALID_SIZE)
        }
        return try {
            val analysis = scaledForAnalysis(bitmap)
            val sx = bitmap.width.toDouble() / analysis.width
            val sy = bitmap.height.toDouble() / analysis.height

            // 사물 박스 — 분석 해상도에서 찾고 원본 좌표로 되돌립니다.
            val objects = detectObjects(context, analysis).map { it.scaled(sx, sy) }

            // 고른 사물 박스의 경계를 사진 밝기 경계에 맞춰 다듬습니다(분석 해상도에서 하고 원본 좌표로 되돌림).
            var luma: IntArray? = null
            val refine: (AiBox) -> AiBox = { box ->
                val small = box.scaled(1.0 / sx, 1.0 / sy)
                val values = luma ?: lumaOf(analysis).also { luma = it }
                BoxEdgeRefiner.refine(values, analysis.width, analysis.height, small).scaled(sx, sy)
            }

            if (referenceType.isHand) {
                val hand = detectHand(context, analysis)?.let { raw ->
                    AiHandInput(raw.landmarksPx.map { Vec2(it.x * sx, it.y * sy) }, raw.confidence)
                }
                AiMeasurePlanner.planHand(
                    hand = hand,
                    objects = objects,
                    handRef = referenceType.hand ?: return AiMeasureOutcome.Failure(AiMeasureFailure.NO_HAND),
                    handLengthCm = handLengthCm,
                    imageWidth = bitmap.width,
                    imageHeight = bitmap.height,
                    refine = refine
                )
            } else {
                // 카드·A4·운송장: 기존 OpenCV 사각형 검출을 그대로 활용합니다(신뢰도 문턱 통과분만).
                val detection = ReferenceDetector.detect(bitmap, referenceType)
                val quad = if (DetectionConfidence.accept(detection?.score)) {
                    detection?.corners?.let { orderQuad(it) }
                } else null
                AiMeasurePlanner.planCard(
                    corners = quad,
                    referenceType = referenceType,
                    longHorizontal = longHorizontal,
                    orientationUserSet = orientationUserSet,
                    objects = objects,
                    imageWidth = bitmap.width,
                    imageHeight = bitmap.height,
                    refine = refine
                )
            }
        } catch (_: Throwable) {
            AiMeasureOutcome.Failure(AiMeasureFailure.ENGINE_UNAVAILABLE)
        }
    }

    /** 분석용으로 긴 변을 최대 [maxSide] 픽셀로 줄인 사본을 만듭니다. 원본이 더 작으면 그대로 돌려줍니다. */
    internal fun scaledForAnalysis(bitmap: Bitmap, maxSide: Int = ANALYSIS_MAX_SIDE): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toDouble() / longest
        val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    /** 분석용 비트맵에서 밝기(0~255) 배열을 만듭니다. */
    internal fun lumaOf(bitmap: Bitmap): IntArray {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return BoxEdgeRefiner.lumaFromArgb(pixels)
    }

    @Synchronized
    private fun handLandmarker(context: Context): HandLandmarker {
        handLandmarker?.let { return it }
        val base = BaseOptions.builder()
            .setModelAssetPath(HAND_MODEL_ASSET)
            .setDelegate(Delegate.CPU)
            .build()
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setNumHands(1)
            .setMinHandDetectionConfidence(HAND_DETECTION_CONFIDENCE)
            .setMinHandPresenceConfidence(HAND_PRESENCE_CONFIDENCE)
            .setMinTrackingConfidence(HAND_PRESENCE_CONFIDENCE)
            .build()
        return HandLandmarker.createFromOptions(context, options).also { handLandmarker = it }
    }

    @Synchronized
    private fun objectDetector(context: Context): ObjectDetector {
        objectDetector?.let { return it }
        val base = BaseOptions.builder()
            .setModelAssetPath(OBJECT_MODEL_ASSET)
            .setDelegate(Delegate.CPU)
            .build()
        val options = ObjectDetector.ObjectDetectorOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setMaxResults(MAX_OBJECT_RESULTS)
            .setScoreThreshold(OBJECT_SCORE_THRESHOLD)
            .build()
        return ObjectDetector.createFromOptions(context, options).also { objectDetector = it }
    }

    /** 손 21관절입니다. 손을 못 찾으면 null. [landmarksPx] 는 넘긴 비트맵의 픽셀 좌표입니다. */
    @Synchronized
    internal fun detectHand(context: Context, bitmap: Bitmap): AiHandInput? {
        val result = handLandmarker(context).detect(BitmapImageBuilder(bitmap).build())
        val landmarks = result.landmarks().firstOrNull() ?: return null
        // MediaPipe 가 주는 handedness(왼손/오른손) 분류 점수를 손 판별 신뢰도로 씁니다(0~1).
        val confidence = result.handedness().firstOrNull()?.firstOrNull()?.score()?.toDouble()
        val normalized = landmarks.map { it.x().toDouble() to it.y().toDouble() }
        return AiHandInput(AiMeasureAnalyzer.landmarksToPixels(normalized, bitmap.width, bitmap.height), confidence)
    }

    /** 사물 감지 박스 목록입니다. 넘긴 비트맵의 픽셀 좌표입니다. */
    @Synchronized
    internal fun detectObjects(context: Context, bitmap: Bitmap): List<AiBox> {
        val result = objectDetector(context).detect(BitmapImageBuilder(bitmap).build())
        return result.detections().mapNotNull { detection ->
            val rect = detection.boundingBox()
            val category = detection.categories().maxByOrNull { it.score() }
            AiBox(
                left = rect.left.toDouble(),
                top = rect.top.toDouble(),
                right = rect.right.toDouble(),
                bottom = rect.bottom.toDouble(),
                label = category?.categoryName().orEmpty(),
                score = (category?.score() ?: 0f).toDouble()
            ).takeIf { it.isValid }
        }
    }
}
