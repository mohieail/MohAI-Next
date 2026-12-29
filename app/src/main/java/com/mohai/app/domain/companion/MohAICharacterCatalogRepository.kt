package com.mohai.app.domain.companion

import android.content.Context
import org.json.JSONObject

/**
 * Loads character packs from app/src/main/assets/characters.
 *
 * Adding a character requires a manifest + GLB + textures/animations in the pack.
 * The renderer stays generic and does not need character-specific code.
 */
data class MohAICharacterCatalogResult(
    val profiles: List<MohAICharacterProfile>,
    val errors: List<String>
)

class MohAICharacterCatalogRepository(
    private val context: Context
) {
    companion object {
        private const val PREFS = "mohai_character_catalog"
        private const val SELECTED_ID = "selected_character_id"
        private const val DEFAULT_ID = "mohai-original"
    }

    fun load(): MohAICharacterCatalogResult {
        val profiles = mutableListOf<MohAICharacterProfile>()
        val errors = mutableListOf<String>()
        val files = runCatching { context.assets.list("characters").orEmpty() }
            .getOrElse {
                return MohAICharacterCatalogResult(emptyList(), listOf("Cannot list character manifests: ${it.message}"))
            }

        files.filter { it.endsWith(".json", ignoreCase = true) }.sorted().forEach { file ->
            runCatching {
                val json = context.assets.open("characters/$file").bufferedReader().use { it.readText() }
                val root = JSONObject(json)
                require(root.optInt("schemaVersion", 0) in 1..2) { "Unsupported schemaVersion" }
                val rig = root.getJSONObject("rig")
                val face = root.optJSONObject("face")
                val profile = MohAICharacterProfile(
                    id = root.getString("characterId"),
                    displayName = root.getString("displayName"),
                    modelAssetPath = root.getString("modelAsset"),
                    rigVersion = rig.getInt("version"),
                    requiredBones = rig.getJSONArray("requiredBones").toStringSet(),
                    animationClips = root.getJSONArray("animations").toStringSet(),
                    accessorySlots = rig.getJSONArray("accessorySlots").toStringSet(),
                    supportsFaceExpressions = face?.optJSONArray("expressions")?.length()?.let { it > 0 } == true
                )
                val validation = profile.validate()
                require(validation.isEmpty()) { validation.joinToString("; ") }
                context.assets.open(profile.modelAssetPath).use { /* Verify pack is complete. */ }
                profiles += profile
            }.onFailure {
                errors += "$file: ${it.message ?: "invalid character manifest"}"
            }
        }

        errors += MohAICharacterCatalog.validateAll(profiles)
        return MohAICharacterCatalogResult(
            profiles = profiles.distinctBy { it.id },
            errors = errors.distinct()
        )
    }

    fun selectedProfile(): MohAICharacterProfile? {
        val result = load()
        val selectedId = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(SELECTED_ID, DEFAULT_ID) ?: DEFAULT_ID
        return result.profiles.firstOrNull { it.id == selectedId }
            ?: result.profiles.firstOrNull { it.id == DEFAULT_ID }
            ?: result.profiles.firstOrNull()
    }

    fun select(characterId: String): Boolean {
        val exists = load().profiles.any { it.id == characterId }
        if (!exists) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(SELECTED_ID, characterId).apply()
        return true
    }

    private fun org.json.JSONArray.toStringSet(): Set<String> =
        (0 until length()).mapNotNull { index -> optString(index).takeIf(String::isNotBlank) }.toSet()
}
