package com.brinworks.logiscam.core

/**
 * 자동 기준물 검출 결과를 화면에 표시할 만큼 확실한지 판정합니다.
 *
 * v0.3.2 실기기 QA에서 어두운 단색 면의 빛 번짐(사각형에 가까운 밝기 경계)을 기준물로 잘못 잡은
 * 사례가 있었습니다(ReferenceDetector 점수 0.035 문턱이 너무 낮았음).
 * 점수는 0~1 사이(사각형 면적 비율의 제곱근 × 비율 일치도 × 네 변 균일도 × 테두리 감점)이고,
 * 이 값이 [MIN_ACCEPT_SCORE] 이상일 때만 "기준물을 찾았습니다"로 표시합니다.
 * 그 아래면 후보를 버리고 수동 `네 모서리 지정`으로 바로 넘어갑니다.
 */
object DetectionConfidence {

    /** 표시를 허용하는 최소 점수입니다. v0.3.2의 0.035 → 0.08로 올렸습니다. */
    const val MIN_ACCEPT_SCORE = 0.08

    fun accept(score: Double?): Boolean = score != null && score.isFinite() && score >= MIN_ACCEPT_SCORE
}
