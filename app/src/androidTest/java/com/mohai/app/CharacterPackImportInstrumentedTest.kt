package com.mohai.app

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mohai.app.domain.companion.MohAICharacterCatalogRepository
import io.github.sceneview.SceneView
import io.github.sceneview.rememberModelInstance
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class CharacterPackImportInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun importedZipCharacterLoadsInSceneViewFromPrivateFileUri() {
        val context = androidx.test.platform.app.InstrumentationRegistry
            .getInstrumentation().targetContext
        val characterId = "mohai-import-smoke"
        val pack = File(context.cacheDir, "$characterId.zip")
        val installedDirectory = File(context.filesDir, "characters/$characterId")
        try {
            val manifest = context.assets.open("characters/mohai-original.json")
                .bufferedReader().use { it.readText() }
            val json = JSONObject(manifest)
                .put("characterId", characterId)
                .put("displayName", "MohAI Import Smoke")
            ZipOutputStream(pack.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(json.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("models/mohai-v2-rigged.glb"))
                context.assets.open("models/mohai-v2-rigged.glb").use { input ->
                    input.copyTo(zip)
                }
                zip.closeEntry()
            }

            val repository = MohAICharacterCatalogRepository(context)
            val imported = repository.importPack(Uri.fromFile(pack)).getOrThrow()
            assertEquals("file", Uri.parse(imported.modelAssetPath).scheme)
            val modelFile = File(requireNotNull(Uri.parse(imported.modelAssetPath).path))
            assertTrue("Imported GLB must exist in private storage", modelFile.isFile)
            assertTrue("Imported GLB must have content", modelFile.length() > 20L)
            assertTrue(repository.load().profiles.any { it.id == characterId })

            // MainActivity already owns a Compose root. Reuse that root rather than
            // asking AndroidComposeTestRule to install a second Activity content view.
            composeRule.runOnUiThread {
                val composeView = findComposeView(composeRule.activity.findViewById(android.R.id.content))
                    ?: error("MainActivity ComposeView was not found")
                composeView.setContent {
                    var rendered by remember { mutableStateOf(false) }
                    val path = imported.modelAssetPath
                    SceneView(modifier = Modifier.fillMaxSize()) {
                        rememberModelInstance(modelLoader, path)?.let { instance ->
                            LaunchedEffect(instance) { rendered = true }
                            ModelNode(modelInstance = instance, scaleToUnits = 1f)
                        }
                    }
                    if (rendered) Text("IMPORTED_CHARACTER_RENDERED")
                }
            }
            composeRule.waitUntil(30_000) {
                composeRule.onAllNodesWithText("IMPORTED_CHARACTER_RENDERED")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } finally {
            installedDirectory.deleteRecursively()
            pack.delete()
        }
    }

    private fun findComposeView(view: ViewGroup): ComposeView? {
        // Android's content root owns MainActivity's single ComposeView.
        // Prefer the direct content child so we never accidentally replace an
        // unrelated ComposeView such as a dialog or test overlay.
        for (index in 0 until view.childCount) {
            val child = view.getChildAt(index)
            if (child is ComposeView) return child
            if (child is ViewGroup) {
                findComposeView(child)?.let { return it }
            }
        }
        return null
    }
}
