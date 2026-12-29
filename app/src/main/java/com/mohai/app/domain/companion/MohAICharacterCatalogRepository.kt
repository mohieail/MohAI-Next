package com.mohai.app.domain.companion

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

data class MohAICharacterCatalogResult(
    val profiles: List<MohAICharacterProfile>,
    val errors: List<String>
)

/**
 * Manifest-driven character packs. Built-in packs live in assets/characters;
 * user-imported packs live in app-private files/characters and can be installed
 * without rebuilding or replacing the application.
 *
 * ZIP format: manifest.json at the archive root plus the GLB named by modelAsset.
 */
class MohAICharacterCatalogRepository(private val context: Context) {
    companion object {
        private const val PREFS = "mohai_character_catalog"
        private const val SELECTED_ID = "selected_character_id"
        private const val DEFAULT_ID = "mohai-original"
        private const val MAX_PACK_BYTES = 100L * 1024L * 1024L
        private const val MAX_ENTRIES = 100
    }

    fun load(): MohAICharacterCatalogResult {
        val profiles = mutableListOf<MohAICharacterProfile>()
        val errors = mutableListOf<String>()

        context.assets.list("characters").orEmpty()
            .filter { it.endsWith(".json", ignoreCase = true) }
            .sorted()
            .forEach { file ->
                runCatching {
                    val json = context.assets.open("characters/$file").bufferedReader().use { it.readText() }
                    val root = JSONObject(json)
                    val profile = parseProfile(root, root.getString("modelAsset"))
                    context.assets.open(profile.modelAssetPath).use { }
                    profiles += profile
                }.onFailure { errors += "$file: ${it.message ?: "invalid built-in character"}" }
            }

        val installedRoot = File(context.filesDir, "characters")
        installedRoot.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name }?.forEach { directory ->
            runCatching {
                val manifest = File(directory, "manifest.json")
                require(manifest.isFile) { "manifest.json is missing" }
                val root = JSONObject(manifest.readText())
                val relativeModel = safeRelativePath(root.getString("modelAsset"))
                val model = File(directory, relativeModel).canonicalFile
                require(model.path.startsWith(directory.canonicalPath + File.separator)) { "Model path escapes character pack" }
                require(model.isFile && model.extension.equals("glb", true)) { "GLB model is missing" }
                val profile = parseProfile(root, Uri.fromFile(model).toString())
                validateGlb(model, profile)
                profiles += profile
            }.onFailure { errors += "${directory.name}: ${it.message ?: "invalid installed character"}" }
        }

        errors += MohAICharacterCatalog.validateAll(profiles)
        return MohAICharacterCatalogResult(profiles.distinctBy { it.id }, errors.distinct())
    }

    /** Imports and validates a user-selected ZIP pack into private app storage. */
    fun importPack(uri: Uri): Result<MohAICharacterProfile> = runCatching {
        val root = File(context.filesDir, "characters").apply { mkdirs() }
        val staging = File(root, ".import-${System.nanoTime()}").apply { mkdirs() }
        try {
            var totalBytes = 0L
            var entryCount = 0
            context.contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Cannot read selected character pack" }
                ZipInputStream(input).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        entryCount++
                        require(entryCount <= MAX_ENTRIES) { "Character pack contains too many files" }
                        val relative = safeRelativePath(entry.name)
                        val output = File(staging, relative).canonicalFile
                        require(output.path.startsWith(staging.canonicalPath + File.separator) || output == staging) {
                            "Unsafe ZIP entry path"
                        }
                        if (entry.isDirectory) {
                            output.mkdirs()
                        } else {
                            output.parentFile?.mkdirs()
                            output.outputStream().use { stream ->
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val count = zip.read(buffer)
                                    if (count < 0) break
                                    totalBytes += count
                                    require(totalBytes <= MAX_PACK_BYTES) { "Character pack exceeds 100 MB" }
                                    stream.write(buffer, 0, count)
                                }
                            }
                        }
                        zip.closeEntry()
                    }
                }
            }

            val manifest = File(staging, "manifest.json")
            require(manifest.isFile) { "ZIP must contain manifest.json at its root" }
            val json = JSONObject(manifest.readText())
            val id = json.getString("characterId")
            require(id.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,63}"))) { "Invalid characterId" }
            val relativeModel = safeRelativePath(json.getString("modelAsset"))
            val model = File(staging, relativeModel).canonicalFile
            require(model.path.startsWith(staging.canonicalPath + File.separator)) { "Model path escapes character pack" }
            require(model.isFile && model.extension.equals("glb", true)) { "Pack GLB model is missing" }

            val duplicate = load().profiles.any { it.id == id }
            require(!duplicate) { "Character id '$id' already exists" }
            val profile = parseProfile(json, Uri.fromFile(model).toString())
            validateGlb(model, profile)

            val destination = File(root, id)
            require(!destination.exists()) { "Character pack destination already exists" }
            require(staging.renameTo(destination)) { "Could not install character pack" }
            val installedModel = File(destination, relativeModel).canonicalFile
            profile.copy(modelAssetPath = Uri.fromFile(installedModel).toString())
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    fun selectedProfile(): MohAICharacterProfile? {
        val selectedId = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(SELECTED_ID, DEFAULT_ID) ?: DEFAULT_ID
        val profiles = load().profiles
        return profiles.firstOrNull { it.id == selectedId }
            ?: profiles.firstOrNull { it.id == DEFAULT_ID }
            ?: profiles.firstOrNull()
    }

    fun select(characterId: String): Boolean {
        if (load().profiles.none { it.id == characterId }) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(SELECTED_ID, characterId).apply()
        return true
    }

    /** Validate the imported GLB's real nodes, skin joints, animation tracks and skin attributes. */
    private fun validateGlb(file: File, profile: MohAICharacterProfile) {
        RandomAccessFile(file, "r").use { input ->
            require(input.length() >= 20L) { "GLB is too small" }
            val header = ByteArray(20)
            input.readFully(header)
            val bytes = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            require(bytes.int == 0x46546C67) { "Invalid GLB magic" }
            require(bytes.int == 2) { "Only GLB version 2 is supported" }
            require(bytes.int.toLong() == input.length()) { "GLB length does not match its header" }
            val jsonLength = bytes.int
            require(bytes.int == 0x4E4F534A) { "GLB JSON chunk is missing" }
            require(jsonLength > 0 && jsonLength <= input.length() - 20) { "Invalid GLB JSON chunk length" }
            val jsonBytes = ByteArray(jsonLength)
            input.readFully(jsonBytes)
            val document = JSONObject(String(jsonBytes, StandardCharsets.UTF_8).trim())
            val nodes = document.getJSONArray("nodes")
            val nodeNames = (0 until nodes.length()).mapNotNull { nodes.getJSONObject(it).optString("name").takeIf { name -> name.isNotBlank() } }.toSet()
            val missingBones = profile.requiredBones - nodeNames
            require(missingBones.isEmpty()) { "GLB is missing declared bones: " + missingBones.joinToString() }

            val animations = document.optJSONArray("animations") ?: error("GLB has no animation clips")
            val clipNames = (0 until animations.length()).map { animations.getJSONObject(it).optString("name") }.toSet()
            val missingClips = profile.animationClips - clipNames
            require(missingClips.isEmpty()) { "GLB is missing declared clips: " + missingClips.joinToString() }
            for (index in 0 until animations.length()) {
                val animation = animations.getJSONObject(index)
                require(animation.optJSONArray("channels")?.length()?.let { it > 0 } == true) {
                    "Animation " + animation.optString("name") + " has no channels"
                }
                require(animation.optJSONArray("samplers")?.length()?.let { it > 0 } == true) {
                    "Animation " + animation.optString("name") + " has no samplers"
                }
            }

            val skins = document.optJSONArray("skins") ?: error("GLB has no skin")
            require(skins.length() > 0) { "GLB has no skin" }
            val joints = skins.getJSONObject(0).getJSONArray("joints")
            val jointNames = (0 until joints.length()).map { jointIndex ->
                nodes.getJSONObject(joints.getInt(jointIndex)).optString("name")
            }.toSet()
            require(profile.requiredBones.all { it in jointNames }) { "Declared bones are not all part of the skin" }

            val accessors = document.getJSONArray("accessors")
            val meshes = document.getJSONArray("meshes")
            var skinnedMeshCount = 0
            for (nodeIndex in 0 until nodes.length()) {
                val node = nodes.getJSONObject(nodeIndex)
                if (!node.has("skin") || !node.has("mesh")) continue
                skinnedMeshCount++
                val primitives = meshes.getJSONObject(node.getInt("mesh")).getJSONArray("primitives")
                for (primitiveIndex in 0 until primitives.length()) {
                    val attributes = primitives.getJSONObject(primitiveIndex).getJSONObject("attributes")
                    for (semantic in listOf("JOINTS_0", "WEIGHTS_0")) {
                        require(attributes.has(semantic)) { "Skinned primitive is missing " + semantic }
                        val accessor = accessors.getJSONObject(attributes.getInt(semantic))
                        require(accessor.optInt("count", 0) > 0) { "Empty " + semantic + " accessor" }
                    }
                }
            }
            require(skinnedMeshCount > 0) { "GLB has no mesh bound to the skin" }
        }
    }

    private fun parseProfile(root: JSONObject, resolvedModelPath: String): MohAICharacterProfile {
        require(root.optInt("schemaVersion", 0) in 1..2) { "Unsupported schemaVersion" }
        val rig = root.getJSONObject("rig")
        val face = root.optJSONObject("face")
        val profile = MohAICharacterProfile(
            id = root.getString("characterId"),
            displayName = root.getString("displayName"),
            modelAssetPath = resolvedModelPath,
            rigVersion = rig.getInt("version"),
            rigType = rig.getString("type"),
            requiredBones = rig.getJSONArray("requiredBones").toStringSet(),
            animationClips = root.getJSONArray("animations").toStringSet(),
            accessorySlots = rig.getJSONArray("accessorySlots").toStringSet(),
            supportsFaceExpressions = face?.optJSONArray("expressions")?.length()?.let { it > 0 } == true
        )
        val errors = profile.validate()
        require(errors.isEmpty()) { errors.joinToString("; ") }
        return profile
    }

    private fun safeRelativePath(path: String): String {
        val normalized = path.trimEnd('/')
        require(normalized.isNotBlank() && !normalized.startsWith("/") && !normalized.contains("\\")) { "Invalid pack file path" }
        val parts = normalized.split("/")
        require(parts.none { it.isBlank() || it == "." || it == ".." }) { "Unsafe pack file path" }
        return parts.joinToString(File.separator)
    }

    private fun org.json.JSONArray.toStringSet(): Set<String> =
        (0 until length()).mapNotNull { index -> optString(index).takeIf { it.isNotBlank() } }.toSet()
}
