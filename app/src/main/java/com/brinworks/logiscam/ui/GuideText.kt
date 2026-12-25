package com.brinworks.logiscam.ui

import androidx.annotation.StringRes
import com.brinworks.logiscam.R
import com.brinworks.logiscam.core.LevelGuide
import com.brinworks.logiscam.core.ShotAdvice
import com.brinworks.logiscam.core.ShotIssueKind
import com.brinworks.logiscam.core.TiltDirection

/** 레벨 가이드와 촬영 경고를 strings.xml 문구로 연결합니다. */
object GuideText {

    @StringRes
    fun levelMessageRes(guide: LevelGuide): Int = when {
        guide.onTarget -> R.string.guide_level_ok
        guide.direction == TiltDirection.RIGHT -> R.string.guide_tilt_right
        guide.direction == TiltDirection.LEFT -> R.string.guide_tilt_left
        else -> R.string.guide_pitch_off
    }

    @StringRes
    fun shotMessageRes(advice: ShotAdvice): Int {
        val kind = advice.primary?.kind ?: return R.string.guide_shot_ok
        return when (kind) {
            ShotIssueKind.LOW_LIGHT -> R.string.guide_low_light
            ShotIssueKind.OVEREXPOSED -> R.string.guide_overexposed
            ShotIssueKind.BLURRY -> R.string.guide_blurry
            ShotIssueKind.SHAKY -> R.string.guide_shaky
        }
    }
}
