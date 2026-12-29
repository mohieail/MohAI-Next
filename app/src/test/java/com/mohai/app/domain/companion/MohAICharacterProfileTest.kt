package com.mohai.app.domain.companion

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test

class MohAICharacterProfileTest {
    @Test
    fun officialMohAIProfileDeclaresCompleteCoreRigAndClips() {
        val errors = MohAICharacterCatalog.officialMohAI.validate()
        assertTrue("Profile errors: $errors", errors.isEmpty())
        assertEquals(7, MohAICharacterCatalog.officialMohAI.animationClips.size)
        assertFalse(MohAICharacterCatalog.officialMohAI.supportsFaceExpressions)
    }

    @Test
    fun catalogRejectsDuplicateCharacterIds() {
        val profile = MohAICharacterCatalog.officialMohAI
        val errors = MohAICharacterCatalog.validateAll(listOf(profile, profile))
        assertTrue(errors.any { it.contains("Duplicate character id") })
    }

    @Test
    fun catalogAllowsDifferentRigTopologyWhenPackDeclaresItsOwnBones() {
        val quadruped = MohAICharacterCatalog.officialMohAI.copy(
            id = "robot-dog-01",
            displayName = "Robot Dog",
            rigType = "quadruped",
            requiredBones = setOf("Root", "Spine", "Neck", "Head")
        )
        assertTrue("Rig-specific profile errors: ${quadruped.validate()}", quadruped.validate().isEmpty())
    }

    @Test
    fun catalogRejectsMissingRequiredBonesAndClips() {
        val broken = MohAICharacterCatalog.officialMohAI.copy(
            requiredBones = emptySet(),
            animationClips = setOf("Idle")
        )
        val errors = broken.validate()
        assertTrue(errors.any { it.contains("At least one rig bone") })
        assertTrue(errors.any { it.contains("Missing required animation clip") })
    }
}
