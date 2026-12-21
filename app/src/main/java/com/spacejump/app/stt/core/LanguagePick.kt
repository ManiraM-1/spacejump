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

    fun pick(english: String, telugu: String): Pick {
        if (telugu.isBlank()) return Pick.ENGLISH
        if (english.isBlank()) return Pick.TELUGU
        if (LanguageGuess.teluguWords(english) >= 1 && Words.of(english).size <= 8) return Pick.TELUGU
        val words = Telugu.words(telugu)
        val te = LanguageGuess.teluguWords(telugu)
        return if (te >= 1 && te * 5 >= words.size) Pick.TELUGU else Pick.ENGLISH
    }
}
