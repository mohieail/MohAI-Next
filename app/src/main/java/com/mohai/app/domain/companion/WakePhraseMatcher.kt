package com.mohai.app.domain.companion

/**
 * Text-level matcher used after an on-device speech recognizer or hotword engine
 * produces a candidate phrase. This does not access the microphone itself.
 */
object WakePhraseMatcher {
    private val acceptedPhrases = setOf("mohai", "hey mohai", "يا موهاي", "موهاي", "مو هاي")

    fun matches(candidate: String): Boolean {
        val normalized = candidate
            .trim()
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        return normalized in acceptedPhrases
    }
}
