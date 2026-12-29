package com.mohai.app.domain.companion

/**
 * A character is a self-contained asset package. The renderer consumes the same
 * contract for every avatar; character-specific geometry and clips remain isolated.
 */
data class MohAICharacterProfile(
    val id: String,
    val displayName: String,
    val modelAssetPath: String,
    val rigVersion: Int,
    val rigType: String,
    val requiredBones: Set<String>,
    val animationClips: Set<String>,
    val accessorySlots: Set<String>,
    val supportsFaceExpressions: Boolean
) {
    fun validate(): List<String> = buildList {
        if (id.isBlank()) add("Character id is required")
        if (displayName.isBlank()) add("Character display name is required")
        if (!modelAssetPath.endsWith(".glb")) add("Character model must be a GLB asset")
        if (rigVersion < 1) add("Rig version must be positive")
        if (rigType.isBlank()) add("Rig type is required")
        if (requiredBones.isEmpty()) add("At least one rig bone must be declared")
        REQUIRED_ANIMATIONS.filterNot(animationClips::contains).forEach {
            add("Missing required animation clip: $it")
        }
        REQUIRED_ACCESSORY_SLOTS.filterNot(accessorySlots::contains).forEach {
            add("Missing accessory slot: $it")
        }
    }

    companion object {
        val REQUIRED_ANIMATIONS = setOf("Idle", "Wave", "Walk", "Dance", "Talk", "Jump", "Climb")
        val REQUIRED_BONES = setOf(
            "Hips", "Spine", "Chest", "Neck", "Head", "Jaw",
            "LeftShoulder", "RightShoulder",
            "LeftUpperArm", "RightUpperArm",
            "LeftForearm", "RightForearm",
            "LeftHand", "RightHand",
            "LeftUpperLeg", "RightUpperLeg",
            "LeftLowerLeg", "RightLowerLeg",
            "LeftAnkle", "RightAnkle", "LeftFoot", "RightFoot", "LeftToe", "RightToe",
            "LeftThumb", "LeftIndex", "LeftMiddle", "RightThumb", "RightIndex", "RightMiddle"
        )
        val REQUIRED_ACCESSORY_SLOTS = setOf(
            "Headwear", "UpperBody", "Footwear", "ChestBadge"
        )
    }
}

/** Initial catalog entry. It becomes the default only after its GLB passes runtime validation. */
object MohAICharacterCatalog {
    val officialMohAI = MohAICharacterProfile(
        id = "mohai-original",
        displayName = "MohAI",
        modelAssetPath = "models/mohai-v2-rigged.glb",
        rigVersion = 2,
        rigType = "humanoid-plus-articulated-hands-face-feet",
        requiredBones = MohAICharacterProfile.REQUIRED_BONES,
        animationClips = setOf("Idle", "Wave", "Walk", "Dance", "Talk", "Jump", "Climb"),
        accessorySlots = MohAICharacterProfile.REQUIRED_ACCESSORY_SLOTS,
        supportsFaceExpressions = false
    )

    fun validateAll(profiles: List<MohAICharacterProfile>): List<String> {
        val errors = profiles.flatMap { profile ->
            profile.validate().map { "${profile.id}: $it" }
        }.toMutableList()
        profiles.groupBy { it.id }.filterValues { it.size > 1 }.keys.forEach {
            errors += "Duplicate character id: $it"
        }
        return errors
    }
}
