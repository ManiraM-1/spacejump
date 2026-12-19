package com.spacejump.app.agent

/**
 * What the "Speech language" setting means for listening and speaking. "auto" hears English,
 * Telugu, or the two mixed: it listens as Telugu, which also writes the English words people
 * mix in, and on Android 14 and newer it also asks the phone to switch between the two.
 */
object SpeechLanguage {
    const val AUTO = "auto"
    const val TELUGU = "te-IN"
    const val ENGLISH_INDIA = "en-IN"

    /** The language the recognizer is asked for when online. Empty means the phone's own. */
    fun listenAs(setting: String): String = if (setting == AUTO) TELUGU else setting

    /** Languages the phone may switch between by itself (Android 14 and newer), or none. */
    fun switchBetween(setting: String): List<String> = if (setting == AUTO) listOf(TELUGU, ENGLISH_INDIA) else emptyList()

    /** Offline speech packs to try, in order, for this setting. */
    fun offlineChoices(setting: String): List<String> = when (setting) {
        AUTO -> listOf(TELUGU, ENGLISH_INDIA)
        TELUGU -> listOf(TELUGU, ENGLISH_INDIA)
        else -> listOf(setting)
    }

    /** The voice for English replies. */
    fun englishVoice(setting: String): String = when (setting) {
        AUTO, TELUGU, "" -> ENGLISH_INDIA
        else -> setting
    }

    /** Recognizer errors that mean the language or the switching isn't supported. */
    private val unsupported = setOf(12, 13, 14, 15)

    /** True when the phone turned language switching down, so it should be left off. */
    fun dropSwitch(error: Int, switching: Boolean): Boolean = switching && error in unsupported
}
