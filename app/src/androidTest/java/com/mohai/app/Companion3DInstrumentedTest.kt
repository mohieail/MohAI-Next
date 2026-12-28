package com.mohai.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class Companion3DInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun companionPreviewOpensAndAnimationChoicesRespond() {
        composeRule.onNodeWithText("معاينة الشخصية ثلاثية الأبعاد")
            .assertIsDisplayed()
            .performClick()

        composeRule.onNodeWithText("شخصية موهاي ثلاثية الأبعاد")
            .assertIsDisplayed()

        // Use Compose scroll semantics rather than fragile screen-coordinate swipes.
        // The last animation may begin outside the viewport on narrow displays.
        val animationLabels = listOf("هدوء", "ترحيب", "مشي", "رقص", "تحدث")
        for (label in animationLabels) {
            val action = composeRule.onNodeWithText(label)
            action.performScrollTo()
            action.assertIsDisplayed()
            if (label == "ترحيب" || label == "مشي" || label == "رقص") {
                action.performClick()
            }
        }

        composeRule.onNodeWithText("شخصية موهاي ثلاثية الأبعاد").assertIsDisplayed()
        assertTrue("MohAI activity should remain alive", !composeRule.activity.isFinishing)
    }
}
