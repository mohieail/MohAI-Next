package com.mohai.app

import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Companion3DInstrumentedTest {
    @Test
    fun companionPreviewOpensAndAnimationChoicesRespond() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        ActivityScenario.launch(MainActivity::class.java).use {
            device.waitForIdle()

            val previewEntry = device.wait(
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

            val initialAnimations = listOf("هدوء", "ترحيب", "مشي", "رقص")
            for (label in initialAnimations) {
                val animation = device.wait(Until.findObject(By.text(label)), 5_000)
                assertNotNull("Animation option '$label' should be available", animation)
                animation.click()
            }

            // The final option may be outside the horizontal animation strip.
            val size = device.displaySizeDp
            device.swipe(size.x - 40, size.y - 110, 40, size.y - 110, 24)
            val talk = device.wait(Until.findObject(By.text("تحدث")), 5_000)
            assertNotNull("Talk animation option should be reachable by horizontal scroll", talk)
            talk.click()

            assertTrue("MohAI activity should remain alive", !it.state.isFinishing)
        }
    }
}
