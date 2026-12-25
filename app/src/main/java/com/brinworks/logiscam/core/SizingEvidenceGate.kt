package com.brinworks.logiscam.core

import kotlin.math.abs

/** Pure phase-2 prototype. Evidence comes from future image/pose producers, never from defaults. */
object SizingEvidenceGate {
    enum class Decision { HOLD, PLANAR_PREVIEW_ONLY, REVIEW_3D_ESTIMATE }

    data class Evidence(
        val physicalReferenceConfirmed: Boolean,
        val rangeMeters: Double?,
        val matchingBoxAndReference: Boolean,
        val commonPlaneOnly: Boolean,
        val independentlyTrackedViews: Int,
        val threeAxesHaveVisibleEndpoints: Boolean,
        val depthAndPoseUsable: Boolean,
        val first: Dimensions? = null,
        val second: Dimensions? = null,
    )

    data class Dimensions(val widthMm: Double, val depthMm: Double, val heightMm: Double) {
        internal fun values() = listOf(widthMm, depthMm, heightMm)
    }

    /** Initial quality gate only: two similar estimates can share bias. This does not prove ±1 cm. */
    fun assess(evidence: Evidence, maxPairDeltaMm: Double = 8.0): Decision {
        require(maxPairDeltaMm.isFinite() && maxPairDeltaMm > 0.0)
        if (!evidence.physicalReferenceConfirmed || !evidence.matchingBoxAndReference) return Decision.HOLD
        val range = evidence.rangeMeters ?: return Decision.HOLD
        if (!range.isFinite() || range !in 0.5..1.0) return Decision.HOLD
        if (evidence.commonPlaneOnly) return Decision.PLANAR_PREVIEW_ONLY
        if (evidence.independentlyTrackedViews < 2 || !evidence.threeAxesHaveVisibleEndpoints ||
            !evidence.depthAndPoseUsable) return Decision.HOLD
        val first = evidence.first?.values() ?: return Decision.HOLD
        val second = evidence.second?.values() ?: return Decision.HOLD
        if ((first + second).any { !it.isFinite() || it <= 0.0 }) return Decision.HOLD
        if (first.zip(second).any { (a, b) -> abs(a - b) > maxPairDeltaMm }) return Decision.HOLD
        return Decision.REVIEW_3D_ESTIMATE
    }
}
