package com.brinworks.logiscam.core

/**
 * 사이즈 측정 결과 저장의 최소 조건입니다.
 *
 * v0.3.2 QA에서 가로 한 값만 있어도 세로·높이가 `--`인 채로 `측정 결과 저장`이 눌렸습니다.
 * 의도는 다음처럼 정합니다.
 * - **필수: 가로·세로 두 값** — 두 쌍(4점)만 찍으면 축척이 가장 안정적인 치수가 나옵니다.
 * - **높이는 선택** — 화면의 `높이 건너뛰기`로 건너뛸 수 있고, 그때는 높이 칸이 비어 있어도 저장합니다.
 * 그래서 "한 값만 있는 상태"로는 저장할 수 없습니다.
 */
object MeasureSavePolicy {

    fun isValid(mm: Double?): Boolean = mm != null && mm.isFinite() && mm >= 0.0

    /** 가로(widthMm)와 세로(depthMm)가 모두 계산되었을 때만 저장할 수 있습니다. 높이는 선택입니다. */
    fun canSave(widthMm: Double?, depthMm: Double?): Boolean = isValid(widthMm) && isValid(depthMm)

    /** 높이 건너뛰기는 가로·세로가 모두 계산된 뒤에만 의미가 있습니다. */
    fun canSkipHeight(widthMm: Double?, depthMm: Double?): Boolean = canSave(widthMm, depthMm)
}
