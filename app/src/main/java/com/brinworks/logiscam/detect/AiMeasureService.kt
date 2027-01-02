package com.brinworks.logiscam.detect

import android.content.Context
import android.graphics.Bitmap
import com.brinworks.logiscam.core.AiMeasureFailure
import com.brinworks.logiscam.core.AiMeasureOutcome
import com.brinworks.logiscam.core.ReferenceType

/**
 * v0.10.0: AI 자동 분석을 실행하는 엔진의 약속입니다.
 * 기본 구현은 온디바이스 MediaPipe([MediaPipeAiEngine])이고, 테스트에서는 가짜 엔진을 끼워 화면 동작을 검증합니다.
 */
interface AiEngine {
    fun analyze(
        context: Context,
        bitmap: Bitmap,
        referenceType: ReferenceType,
        longHorizontal: Boolean,
        orientationUserSet: Boolean,
        handLengthCm: Double?
    ): AiMeasureOutcome
}

/** AI 자동 분석 호출 창구입니다. 어떤 예외가 나도 화면이 죽지 않도록 [AiMeasureFailure.ENGINE_UNAVAILABLE] 로 바꿉니다. */
object AiMeasureService {

    /** 화면이 쓰는 엔진입니다. 테스트에서만 가짜 엔진으로 바꿔 끼웁니다. */
    @Volatile
    var engine: AiEngine = MediaPipeAiEngine

    fun analyze(
        context: Context,
        bitmap: Bitmap,
        referenceType: ReferenceType,
        longHorizontal: Boolean,
        orientationUserSet: Boolean,
        handLengthCm: Double?
    ): AiMeasureOutcome = try {
        engine.analyze(context, bitmap, referenceType, longHorizontal, orientationUserSet, handLengthCm)
    } catch (_: Throwable) {
        AiMeasureOutcome.Failure(AiMeasureFailure.ENGINE_UNAVAILABLE)
    }
}
