package com.mohai.app

import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.mohai.app.domain.companion.MohAICharacterCatalogRepository
import com.mohai.app.presentation.companion.CompanionOverlayService
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class CharacterPackImportInstrumentedTest {

    @Test
    fun importedZipCharacterLoadsAndRendersInTheRealFloatingOverlay() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        val characterId = "mohai-import-smoke"
        val pack = File(context.cacheDir, "$characterId.zip")
        val screenshotFile = File(context.cacheDir, "$characterId-render.png")
        val installedDirectory = File(context.filesDir, "characters/$characterId")
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        try {
            // Instrumentation emulates the explicit system permission the user must
            // grant from Android settings before the real overlay can be shown.
            device.executeShellCommand(
                "appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow"
            )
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
            assertTrue("The imported character must become the selected profile", repository.select(characterId))

            // Launch the exact production path under test: the app's Service,
            // WindowManager overlay, ComposeView lifecycle, and SceneView GLB loader.
            scenario.onActivity { activity ->
                val serviceIntent = Intent(activity, CompanionOverlayService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    activity.startForegroundService(serviceIntent)
                } else {
                    activity.startService(serviceIntent)
                }
            }

            val dragHandle = device.wait(
                Until.findObject(By.desc("اسحب لنقل الروبوت العائم")),
                10_000
            )
            assertNotNull("The real floating overlay must become visible", dragHandle)

            val loadedModel = device.wait(
                Until.findObject(By.descContains("تم تحميل شخصية موهاي ثلاثية الأبعاد")),
                20_000
            )
            assertNotNull(
                "The imported file:// GLB must load into the production SceneView overlay",
                loadedModel
            )
            assertTrue(
                "Overlay state becomes active only after WindowManager attaches the view",
                CompanionOverlayService.isRunning(context)
            )

            // Capture the actual 3D viewport, not a second ComposeView layered over
            // MainActivity. The old test host produced an empty frame even though the
            // ModelInstance had loaded, so it did not prove that a user could see it.
            Thread.sleep(700)
            assertTrue("Could not capture the imported avatar", device.takeScreenshot(screenshotFile))
            val bitmap = requireNotNull(BitmapFactory.decodeFile(screenshotFile.absolutePath))
            try {
                val density = context.resources.displayMetrics.density
                val handle = dragHandle.visibleBounds
                val overlayLeft = handle.left - (5f * density).toInt()
                val overlayTop = handle.top - (5f * density).toInt()
                val crop = Rect(
                    overlayLeft + (5f * density).toInt(),
                    overlayTop + (38f * density).toInt(),
                    overlayLeft + (275f * density).toInt(),
                    overlayTop + (320f * density).toInt()
                )
                assertTrue(
                    "Imported avatar viewport crop is outside the screen: $crop",
                    Rect(0, 0, bitmap.width, bitmap.height).contains(crop)
                )
                var brightPixels = 0
                var turquoisePixels = 0
                for (y in crop.top until crop.bottom step 2) {
                    for (x in crop.left until crop.right step 2) {
                        val pixel = bitmap.getPixel(x, y)
                        val red = android.graphics.Color.red(pixel)
                        val green = android.graphics.Color.green(pixel)
                        val blue = android.graphics.Color.blue(pixel)
                        if (red > 170 && green > 170 && blue > 170) brightPixels++
                        if (green > 120 && blue > 120 && blue > red * 1.2) turquoisePixels++
                    }
                }
                assertTrue(
                    "Imported avatar should render its white armor; found $brightPixels bright pixels",
                    brightPixels > 100
                )
                assertTrue(
                    "Imported avatar should render its turquoise details; found $turquoisePixels turquoise pixels",
                    turquoisePixels > 20
                )

                val evidenceDirectory = File(
                    requireNotNull(context.externalMediaDirs.firstOrNull()),
                    "additional_test_output/import-evidence"
                )
                assertTrue(
                    "Import evidence directory must be available",
                    evidenceDirectory.mkdirs() || evidenceDirectory.isDirectory
                )
                FileOutputStream(File(evidenceDirectory, "imported-character-preview.jpg")).use { output ->
                    assertTrue(
                        "Could not save imported character visual evidence",
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, output)
                    )
                }
            } finally {
                bitmap.recycle()
            }
        } finally {
            context.stopService(Intent(context, CompanionOverlayService::class.java))
            device.wait(Until.gone(By.desc("اسحب لنقل الروبوت العائم")), 5_000)
            scenario.close()
            installedDirectory.deleteRecursively()
            pack.delete()
            screenshotFile.delete()
        }
    }
}
