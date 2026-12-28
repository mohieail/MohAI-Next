package com.mohai.app

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class Companion3DInstrumentedTest {
    @Test
    fun companionPreviewOpensAndAnimationChoicesRespond() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        // The 3D renderer continuously produces frames. Do not make UI Automator
        // wait for a globally idle UI before every accessibility interaction.
        Configurator.getInstance().setWaitForIdleTimeout(0)
        Configurator.getInstance().setActionAcknowledgmentTimeout(5_000)

        ActivityScenario.launch(MainActivity::class.java).use {
            val openPreview = device.wait(
                Until.findObject(By.text("معاينة الشخصية ثلاثية الأبعاد")),
                10_000
            )
            assertNotNull("3D preview entry point was not visible", openPreview)
            openPreview!!.click()

            val title = device.wait(
                Until.findObject(By.text("شخصية موهاي ثلاثية الأبعاد")),
                15_000
            )
            assertNotNull("3D preview screen did not open", title)

            val animationLabels = listOf("هدوء", "ترحيب", "مشي", "رقص", "تحدث")
            for (label in animationLabels) {
                var action = device.wait(Until.findObject(By.text(label)), 1_000)
                if (action == null) {
                    // The animation row scrolls horizontally on narrow phone screens.
                    repeat(3) {
                        if (action == null) {
                            device.swipe(device.displayWidth - 40, device.displayHeight - 115,
                                40, device.displayHeight - 115, 24)
                            action = device.wait(Until.findObject(By.text(label)), 1_000)
                        }
                    }
                }
                assertNotNull("Animation action was not visible: $label", action)
                if (label == "ترحيب" || label == "مشي" || label == "رقص") {
                    action!!.click()
                }
            }

            assertTrue("MohAI activity was unexpectedly destroyed", device.currentPackageName == "com.mohai.app")
        }
    }
}
