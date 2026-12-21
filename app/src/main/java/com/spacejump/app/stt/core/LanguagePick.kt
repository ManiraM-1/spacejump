package com.spacejump.app.stt.core

import com.spacejump.app.agent.LanguageGuess
import com.spacejump.app.agent.Telugu
import com.spacejump.app.agent.Words

/**
 * In Auto, both models hear each sentence: the English model and the Telugu one. This picks
 * which text to use. Telugu wins when its text has real Telugu words ("చెయ్యి", "లో"), not just
 * English words in Telugu letters, or when the English model heard Telugu words in Latin
 * letters ("open cheyyi").
 */
object LanguagePick {

    enum class Pick { ENGLISH, TELUGU }

    /**
     * Share of the Telugu model's words that end in a consonant (with a virama, "్"). English
     * words in Telugu letters mostly do ("ఓపెన్", "సెర్చ్"); Telugu words almost always end in a vowel.
     */
    fun consonantEndings(telugu: String): Float {
        val words = Words.of(telugu).filter { Telugu.has(it) }
        if (words.isEmpty()) return 0f
        return words.count { it.trimEnd('\u200C', '\u200D').endsWith('\u0C4D') }.toFloat() / words.size
    }

    /** As [pick], also weighing how sure each model was (see [Recognizer.Heard.confidence]). */
    fun pick(english: String, telugu: String, englishConfidence: Float, teluguConfidence: Float): Pick {
        if (telugu.isBlank()) return Pick.ENGLISH
        if (english.isBlank()) return Pick.TELUGU
        if (pick(english, telugu) == Pick.TELUGU) return Pick.TELUGU
        if (consonantEndings(telugu) >= CONSONANT_SHARE) return Pick.ENGLISH
        return if (englishConfidence < ENGLISH_UNSURE) Pick.TELUGU else Pick.ENGLISH
    }

    private const val CONSONANT_SHARE = 0.4f
    private const val ENGLISH_UNSURE = -0.6f

    fun pick(english: String, telugu: String): Pick {
        if (telugu.isBlank()) return Pick.ENGLISH
        if (english.isBlank()) return Pick.TELUGU
        if (LanguageGuess.teluguWords(english) >= 1 && Words.of(english).size <= 8) return Pick.TELUGU
        val words = Telugu.words(telugu)
        val te = LanguageGuess.teluguWords(telugu)
        return if (te >= 1 && te * 5 >= words.size) Pick.TELUGU else Pick.ENGLISH
    }
}
