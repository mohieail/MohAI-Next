package com.mohai.app

import android.graphics.BitmapFactory
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.mohai.app.domain.companion.MohAICharacterCatalogRepository
import io.github.sceneview.SceneView
import io.github.sceneview.rememberModelInstance
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class CharacterPackImportInstrumentedTest {

    @Test
    fun importedZipCharacterLoadsAndRendersInSceneViewFromPrivateFileUri() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val characterId = "mohai-import-smoke"
        val pack = File(context.cacheDir, "$characterId.zip")
        val screenshotFile = File(context.cacheDir, "$characterId-render.png")
        val installedDirectory = File(context.filesDir, "characters/$characterId")
        val modelLoaded = CountDownLatch(1)
        var sceneHost: ComposeView? = null
        val scenario = ActivityScenario.launch(MainActivity::class.java)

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

            // Do not use createAndroidComposeRule here. Compose's Espresso idling link
            // waits for every recomposition, while SceneView has its own continuously
            // updating render surface. A direct model-loaded latch is deterministic and
            // does not mistake a live 3D scene for a busy UI.
            scenario.onActivity { activity ->
                val contentRoot = activity.findViewById<ViewGroup>(android.R.id.content)
                val host = ComposeView(activity).apply {
                    setViewCompositionStrategy(
                        ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                    )
                }
                sceneHost = host
                contentRoot.addView(
                    host,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                host.setContent {
                    SceneView(
                        modifier = Modifier.fillMaxSize(),
                        autoFitContent = true
                    ) {
                        rememberModelInstance(modelLoader = modelLoader, fileLocation = imported.modelAssetPath)?.let { instance ->
                            LaunchedEffect(instance) {
                                modelLoaded.countDown()
                            }
                            ModelNode(
                                modelInstance = instance,
                                autoAnimate = false,
                                scaleToUnits = 1f
                            )
                        }
                    }
                }
            }

            assertTrue(
                "Imported GLB should load into a Filament ModelInstance within 30 seconds",
                modelLoaded.await(30, TimeUnit.SECONDS)
            )

            // Give Filament time to present the newly attached renderable, then check
            // the actual emulator frame rather than relying on an accessibility label.
            Thread.sleep(1_000)
            val device = UiDevice.getInstance(instrumentation)
            assertTrue(
                "Could not capture the imported character render",
                device.takeScreenshot(screenshotFile)
            )
            val bitmap = requireNotNull(BitmapFactory.decodeFile(screenshotFile.absolutePath)) {
                "Could not decode the imported character screenshot"
            }
            try {
                val left = bitmap.width / 6
                val right = bitmap.width * 5 / 6
                val top = bitmap.height / 8
                val bottom = bitmap.height * 7 / 8
                var brightPixels = 0
                for (y in top until bottom step 2) {
                    for (x in left until right step 2) {
                        val pixel = bitmap.getPixel(x, y)
                        val red = android.graphics.Color.red(pixel)
                        val green = android.graphics.Color.green(pixel)
                        val blue = android.graphics.Color.blue(pixel)
                        if (red > 170 && green > 170 && blue > 170) brightPixels++
                    }
                }
                assertTrue(
                    "The imported model loaded but no bright avatar pixels were found in the 3D viewport",
                    brightPixels > 100
                )
            } finally {
                bitmap.recycle()
            }
        } finally {
            scenario.onActivity { activity ->
                sceneHost?.let { host ->
                    host.disposeComposition()
                    (host.parent as? ViewGroup)?.removeView(host)
                }
            }
            scenario.close()
            installedDirectory.deleteRecursively()
            pack.delete()
            screenshotFile.delete()
        }
    }
}
