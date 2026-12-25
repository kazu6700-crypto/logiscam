package com.brinworks.logiscam.core

import com.brinworks.logiscam.core.SizingEvidenceGate.Decision.*
import com.brinworks.logiscam.core.SizingEvidenceGate.Dimensions
import com.brinworks.logiscam.core.SizingEvidenceGate.Evidence
import org.junit.Assert.assertEquals
import org.junit.Test

class SizingEvidenceGateTest {
    private val box = Dimensions(300.0, 220.0, 160.0)
    private val ready = Evidence(true, 0.75, true, false, 2, true, true, box, box)

    @Test fun matchingEstimatesMayOnlyProceedToReview() = assertEquals(REVIEW_3D_ESTIMATE, SizingEvidenceGate.assess(ready))
    @Test fun unknownAndOutOfRangeHold() {
        listOf(null, 0.499, 1.001, Double.NaN, Double.POSITIVE_INFINITY).forEach {
            assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(rangeMeters = it)))
        }
        listOf(0.5, 1.0).forEach { assertEquals(REVIEW_3D_ESTIMATE, SizingEvidenceGate.assess(ready.copy(rangeMeters = it))) }
    }
    @Test fun rectangularCandidateWithoutPhysicalReferenceHolds() = assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(physicalReferenceConfirmed = false)))
    @Test fun mismatchedBoxOrMarkerHolds() = assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(matchingBoxAndReference = false)))
    @Test fun samePlaneRouteNeverReturns3D() = assertEquals(PLANAR_PREVIEW_ONLY,
        SizingEvidenceGate.assess(ready.copy(commonPlaneOnly = true, independentlyTrackedViews = 0,
            threeAxesHaveVisibleEndpoints = false, depthAndPoseUsable = false, first = null, second = null)))
    @Test fun duplicateOrSingleViewIsInsufficient() = assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(independentlyTrackedViews = 1)))
    @Test fun occlusionOrBadDepthHold() {
        assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(threeAxesHaveVisibleEndpoints = false)))
        assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(depthAndPoseUsable = false)))
    }
    @Test fun invalidEstimateCannotPass() {
        assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(second = null)))
        assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(second = box.copy(depthMm = Double.NaN))))
        assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(second = box.copy(depthMm = -1.0))))
    }
    @Test fun disagreementOnAnyAxisHolds() {
        listOf(box.copy(widthMm = 309.0), box.copy(depthMm = 229.0), box.copy(heightMm = 169.0)).forEach {
            assertEquals(HOLD, SizingEvidenceGate.assess(ready.copy(second = it)))
        }
        assertEquals(REVIEW_3D_ESTIMATE, SizingEvidenceGate.assess(ready.copy(second = box.copy(heightMm = 168.0))))
    }
}
