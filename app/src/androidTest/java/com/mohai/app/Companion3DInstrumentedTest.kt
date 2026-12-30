package com.mohai.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import android.util.Log
import com.mohai.app.domain.companion.MohAICharacterCatalogRepository
import com.mohai.app.presentation.companion.CompanionOverlayService
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Companion3DInstrumentedTest {
    @Test
    fun characterCatalogLoadsOfficialProfileAndPersistsSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val repository = MohAICharacterCatalogRepository(context)
        val catalog = repository.load()
        assertTrue("Catalog errors: ${catalog.errors}", catalog.errors.isEmpty())
        val official = catalog.profiles.firstOrNull { it.id == "mohai-original" }
        assertNotNull("Official MohAI profile should be available", official)
        assertTrue(repository.select("mohai-original"))
        assertEquals("mohai-original", repository.selectedProfile()?.id)
    }

    @Test
    fun companionPreviewOpensAndAnimationChoicesRespond() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.use {
            val previewEntry = device.wait(
                Until.findObject(By.text("فتح معاينة الشخصية")),
                5_000
            ) ?: device.wait(
                Until.findObject(By.text("معاينة الشخصية ثلاثية الأبعاد")),
                5_000
            )
            assertNotNull("3D preview entry should be visible", previewEntry)
            previewEntry.click()

            val screenTitle = device.wait(
                Until.findObject(By.text("شخصية موهاي ثلاثية الأبعاد")),
                10_000
            )
            assertNotNull("3D companion screen should open", screenTitle)
            val previewModel = device.wait(
                Until.findObject(By.text("تم تحميل شخصية موهاي ثلاثية الأبعاد")),
                20_000
            )
            assertNotNull("Official GLB should load inside the 3D preview", previewModel)

            val previewAnimations = listOf("هدوء", "ترحيب", "مشي", "رقص", "تحدث", "قفز", "تسلق")
            for (label in previewAnimations) {
                val animation = device.wait(Until.findObject(By.text(label)), 3_000)
                assertNotNull("Animation option '$label' should be visible without scrolling", animation)
                animation.click()
            }

            assertNotNull(
                "3D companion screen should remain open after selecting Talk",
                device.findObject(By.text("شخصية موهاي ثلاثية الأبعاد"))
            )
        }
    }

    @Test
    fun floatingCompanionCanBeShownDraggedAndClosed() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val targetContext = instrumentation.targetContext
        val device = UiDevice.getInstance(instrumentation)
        device.executeShellCommand("appops set com.mohai.app SYSTEM_ALERT_WINDOW allow")
        val customization = targetContext.getSharedPreferences("mohai_robot_customization", android.content.Context.MODE_PRIVATE)
        customization.edit()
            .putString("outfit", "ملابس رياضية")
            .putString("shoes", "مضيء")
            .putString("hat", "خوذة فضاء")
            .apply()

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.use {
            val scroller = UiScrollable(UiSelector().scrollable(true))
            scroller.scrollTextIntoView("تشغيل الروبوت العائم")
            val startButton = device.wait(
                Until.findObject(By.text("تشغيل الروبوت العائم")),
                5_000
            )
            assertNotNull("Floating companion start control should be available", startButton)
            startButton.click()

            val dragHandle = device.wait(
                Until.findObject(By.desc("اسحب لنقل الروبوت العائم")),
                10_000
            )
            assertNotNull("Floating overlay drag handle should appear", dragHandle)

            val loadedModel = device.wait(
                Until.findObject(By.descContains("تم تحميل شخصية موهاي ثلاثية الأبعاد")),
                15_000
            )
            assertNotNull("Rigged GLB model should load inside the floating overlay", loadedModel)
            assertTrue(
                "The floating GLB should contain and apply the selected 3D wearable meshes",
                waitUntil(8_000) {
                    val log = device.executeShellCommand("logcat -d -s MohAI3D:I")
                    log.contains("Applied 3D accessories: outfit=ملابس رياضية shoes=مضيء hat=خوذة فضاء") &&
                        log.contains("renderables=") && log.contains("visible=")
                }
            )
            customization.edit()
                .putString("outfit", "بدلة رسمية")
                .putString("shoes", "كلاسيكي")
                .putString("hat", "قبعة رسمية")
                .apply()
            assertTrue(
                "Changing accessory preferences should update the visible 3D mesh selection",
                waitUntil(8_000) {
                    device.executeShellCommand("logcat -d -s MohAI3D:I")
                        .contains("Applied 3D accessories: outfit=بدلة رسمية shoes=كلاسيكي hat=قبعة رسمية")
                }
            )
            assertTrue(
                "Overlay state must become running only after the system window is attached",
                CompanionOverlayService.isRunning(targetContext)
            )

            val floatingAnimations = listOf(
                "هدوء" to "Idle",
                "ترحيب" to "Wave",
                "مشي" to "Walk",
                "رقص" to "Dance",
                "تحدث" to "Talk",
                "قفز" to "Jump",
                "تسلق" to "Climb"
            )
            val density = targetContext.resources.displayMetrics.density
            val evidenceDirectory = File(
                requireNotNull(targetContext.externalMediaDirs.firstOrNull()) {
                    "Android additional test output directory is unavailable"
                },
                "additional_test_output/animation-evidence"
            )
            assertTrue("Animation evidence directory should be creatable", evidenceDirectory.mkdirs() || evidenceDirectory.isDirectory)

            for ((index, animation) in floatingAnimations.withIndex()) {
                val (label, clipName) = animation
                val animationButton = device.wait(Until.findObject(By.text(label)), 3_000)
                assertNotNull("Floating animation '$label' should be visible without scrolling", animationButton)
                animationButton.click()
                // The embedded 3D surface may continue rendering frames; the explicit
                // animation-state wait below is more reliable than waiting for global idleness.
                Thread.sleep(200)
                // Compose accessibility nodes inside TYPE_APPLICATION_OVERLAY are not
                // consistently exposed to UiAutomator. Verify the renderer's own state log
                // instead of treating a missing accessibility node as a failed animation.
                assertTrue(
                    "Floating model should switch to the '$label' ($clipName) animation state",
                    waitForAnimationState(device, clipName)
                )

                // A semantic label alone does not prove that Filament presented moving frames.
                // Compare two screenshots of the avatar-only area while this clip is playing.
                Thread.sleep(350)
                val firstFrame = captureAvatarFrame(device, dragHandle.visibleBounds, density, targetContext.cacheDir)
                Thread.sleep(700)
                val secondFrame = captureAvatarFrame(device, dragHandle.visibleBounds, density, targetContext.cacheDir)
                saveEvidence(evidenceDirectory, index, label, "before", firstFrame)
                saveEvidence(evidenceDirectory, index, label, "after", secondFrame)

                val changedPixels = countChangedPixels(firstFrame, secondFrame)
                val requiredPixels = maxOf(16, firstFrame.width * firstFrame.height / 5_000)
                Log.i(
                    "MohAIAnimation",
                    "clip=$label changedPixels=$changedPixels requiredPixels=$requiredPixels " +
                        "frame=${firstFrame.width}x${firstFrame.height}"
                )
                firstFrame.recycle()
                secondFrame.recycle()
                assertTrue(
                    "Animation '$label' did not produce visible pixel changes: " +
                        "$changedPixels changed pixels; expected at least $requiredPixels. " +
                        "See animation-evidence screenshots in the test artifact.",
                    changedPixels >= requiredPixels
                )
            }

            val before = dragHandle.visibleBounds
            device.swipe(
                before.centerX(),
                before.centerY(),
                before.centerX() + 90,
                before.centerY() + 110,
                18
            )
            val movedHandle = device.wait(
                Until.findObject(By.desc("اسحب لنقل الروبوت العائم")),
                5_000
            )
            assertNotNull("Floating overlay should remain visible after dragging", movedHandle)
            val after = movedHandle.visibleBounds
            assertTrue(
                "Floating overlay should respond to drag gestures",
                before.centerX() != after.centerX() || before.centerY() != after.centerY()
            )

            val closeButton = device.wait(
                Until.findObject(By.desc("إغلاق الروبوت العائم")),
                5_000
            )
            assertNotNull("Floating overlay close control should be visible", closeButton)
            closeButton.click()

            val removed = device.wait(
                Until.gone(By.desc("اسحب لنقل الروبوت العائم")),
                5_000
            )
            assertTrue("Floating overlay should be removed after close", removed)
            val stateCleared = waitUntil(5_000) {
                !CompanionOverlayService.isRunning(targetContext)
            }
            assertTrue("Overlay running state must clear after the window is removed", stateCleared)
        }
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(100)
        }
        return condition()
    }

    private fun waitForAnimationState(device: UiDevice, clipName: String, timeoutMs: Long = 8_000): Boolean {
        val expected = "Floating animation state: $clipName"
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val rendererLog = device.executeShellCommand("logcat -d -s MohAI3D:I")
            if (rendererLog.lineSequence().any { it.contains(expected) }) return true
            Thread.sleep(150)
        }
        return false
    }

    private fun captureAvatarFrame(
        device: UiDevice,
        dragHandleBounds: Rect,
        density: Float,
        cacheDirectory: File
    ): Bitmap {
        val overlayLeft = dragHandleBounds.left - (5f * density).roundToInt()
        val overlayTop = dragHandleBounds.top - (5f * density).roundToInt()
        // Capture the complete 3D viewport, not a small fixed square near the
        // model origin. The previous crop cut off the lower body and moving limbs,
        // making valid Wave/Walk/Dance motion look almost static.
        val crop = Rect(
            overlayLeft + (5f * density).roundToInt(),
            overlayTop + (38f * density).roundToInt(),
            overlayLeft + (275f * density).roundToInt(),
            overlayTop + (320f * density).roundToInt()
        )
        val screenshotFile = File.createTempFile("mohai-screen-", ".png", cacheDirectory)
        try {
            assertTrue(
                "Could not capture the emulator display",
                device.takeScreenshot(screenshotFile)
            )
            val screenshot = requireNotNull(BitmapFactory.decodeFile(screenshotFile.absolutePath)) {
                "Could not decode the emulator screenshot"
            }
            try {
                val screenBounds = Rect(0, 0, screenshot.width, screenshot.height)
                assertTrue(
                    "Avatar screenshot crop is outside the emulator display: $crop",
                    screenBounds.contains(crop)
                )
                return Bitmap.createBitmap(
                    screenshot,
                    crop.left,
                    crop.top,
                    crop.width(),
                    crop.height()
                )
            } finally {
                screenshot.recycle()
            }
        } finally {
            screenshotFile.delete()
        }
    }

    private fun countChangedPixels(first: Bitmap, second: Bitmap): Int {
        assertTrue("Animation screenshots must have identical dimensions", first.width == second.width && first.height == second.height)
        val pixelCount = first.width * first.height
        val firstPixels = IntArray(pixelCount)
        val secondPixels = IntArray(pixelCount)
        first.getPixels(firstPixels, 0, first.width, 0, 0, first.width, first.height)
        second.getPixels(secondPixels, 0, second.width, 0, 0, second.width, second.height)

        var changed = 0
        for (index in 0 until pixelCount) {
            val a = firstPixels[index]
            val b = secondPixels[index]
            val difference = maxOf(
                abs(Color.red(a) - Color.red(b)),
                abs(Color.green(a) - Color.green(b)),
                abs(Color.blue(a) - Color.blue(b))
            )
            if (difference >= 16) changed++
        }
        return changed
    }

    private fun saveEvidence(
        directory: File,
        index: Int,
        label: String,
        frame: String,
        bitmap: Bitmap
    ) {
        val safeLabel = label.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(directory, "%02d-%s-%s.png".format(index + 1, safeLabel, frame))
        FileOutputStream(file).use { output ->
            assertTrue("Could not save animation evidence: ${file.name}", bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
    }
}
