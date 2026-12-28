package com.mohai.app.domain.moments

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionPlacementPolicyTest {
    @Test
    fun placesCompanionOnSideWithMoreAvailableSpace() {
        val face = NormalizedRect(left = 0.35f, top = 0.12f, right = 0.58f, bottom = 0.42f)
        val anchor = CompanionPlacementPolicy.placeBesideFace(face)

        assertEquals(CompanionSide.RIGHT, anchor.side)
        assertTrue(anchor.position.x > face.right)
    }

    @Test
    fun usesTrackedShoulderHeightWhenAvailable() {
        val face = NormalizedRect(left = 0.2f, top = 0.1f, right = 0.5f, bottom = 0.4f)
        val rightShoulder = NormalizedPoint(x = 0.58f, y = 0.62f)
        val anchor = CompanionPlacementPolicy.placeBesideFace(
            face = face,
            rightShoulder = rightShoulder
        )

        assertEquals(0.62f, anchor.position.y, 0.0001f)
    }

    @Test
    fun keepsAnchorAndScaleInsideSafeBounds() {
        val face = NormalizedRect(left = 0.01f, top = 0.02f, right = 0.99f, bottom = 0.98f)
        val anchor = CompanionPlacementPolicy.placeBesideFace(face)

        assertTrue(anchor.position.x in 0.02f..0.98f)
        assertTrue(anchor.position.y in 0.05f..0.95f)
        assertTrue(anchor.scaleRelativeToFace in 0.08f..0.45f)
    }
}
