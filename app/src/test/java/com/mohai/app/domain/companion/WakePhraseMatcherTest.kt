package com.mohai.app.domain.companion

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakePhraseMatcherTest {
    @Test
    fun recognizesEnglishWakePhraseCaseInsensitively() {
        assertTrue(WakePhraseMatcher.matches("  MOHAI! "))
        assertTrue(WakePhraseMatcher.matches("mohai"))
    }

    @Test
    fun recognizesArabicWakePhrase() {
        assertTrue(WakePhraseMatcher.matches("موهاي"))
        assertTrue(WakePhraseMatcher.matches("مو هاي"))
        assertTrue(WakePhraseMatcher.matches("يا موهاي"))
        assertTrue(WakePhraseMatcher.matches("Hey Mohai"))
    }

    @Test
    fun rejectsUnrelatedSpeech() {
        assertFalse(WakePhraseMatcher.matches("hello mohai friend"))
        assertFalse(WakePhraseMatcher.matches("hello"))
        assertFalse(WakePhraseMatcher.matches(""))
    }
}
