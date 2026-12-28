package com.mohai.app

import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Companion3DInstrumentedTest {
    @Test
    fun companionPreviewOpensAndAnimationChoicesRespond() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.use {
            device.waitForIdle()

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

            val previewAnimations = listOf("هدوء", "ترحيب", "مشي", "رقص", "تحدث")
            for (label in previewAnimations) {
                var animation = device.wait(Until.findObject(By.text(label)), 1_000)
                repeat(4) {
                    if (animation == null) {
                        val strip = device.wait(
                            Until.findObject(By.desc("خيارات حركات شخصية موهاي")),
                            2_000
                        )
                        assertNotNull("Animation strip should be accessible while seeking '$label'", strip)
                        val bounds = strip.visibleBounds
                        device.swipe(
                            bounds.right - 12,
                            bounds.centerY(),
                            bounds.left + 12,
                            bounds.centerY(),
                            18
                        )
                        animation = device.wait(Until.findObject(By.text(label)), 1_000)
                    }
                }
                assertNotNull("Animation option '$label' should be reachable", animation)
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
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.executeShellCommand("appops set com.mohai.app SYSTEM_ALERT_WINDOW allow")

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.use {
            device.waitForIdle()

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
                Until.findObject(By.desc("تم تحميل شخصية موهاي ثلاثية الأبعاد")),
                15_000
            )
            assertNotNull("Rigged GLB model should load inside the floating overlay", loadedModel)

            val floatingAnimations = listOf("هدوء", "ترحيب", "مشي", "رقص", "تحدث")
            for (label in floatingAnimations) {
                var animationButton = device.wait(Until.findObject(By.text(label)), 1_000)
                repeat(4) {
                    if (animationButton == null) {
                        val strip = device.wait(
                            Until.findObject(By.descContains("خيارات حركات الروبوت العائم")),
                            2_000
                        )
                        assertNotNull("Floating animation strip should be accessible while seeking '$label'", strip)
                        val bounds = strip.visibleBounds
                        device.swipe(
                            bounds.right - 8,
                            bounds.centerY(),
                            bounds.left + 8,
                            bounds.centerY(),
                            16
                        )
                        animationButton = device.wait(Until.findObject(By.text(label)), 1_000)
                    }
                }
                assertNotNull("Floating animation '$label' should be reachable", animationButton)
                animationButton.click()
                val activeAnimation = device.wait(
                    Until.findObject(By.descContains("حركة الروبوت الحالية: $label")),
                    5_000
                )
                assertNotNull(
                    "Floating model should switch to the '$label' animation state",
                    activeAnimation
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
        }
    }
}
