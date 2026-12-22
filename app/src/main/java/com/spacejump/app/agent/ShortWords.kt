package com.spacejump.app.agent

/**
 * One-word and filler utterances. A speech model hears a lone short word with no sentence around
 * it, so it often lands on a near miss ("damn" for "done"); and "uh", "okay" or "hmm" said while
 * the work goes on is not an instruction.
 */
object ShortWords {

    /** Near misses for the short commands people say most, used only when that word is all that was said. */
    private val nearMiss = mapOf(
        "damn" to "done", "dumb" to "done", "dun" to "done", "don" to "done", "dunn" to "done", "dan" to "done",
        "dawn" to "done", "down" to "done",
        "stap" to "stop", "stob" to "stop", "stopp" to "stop",
        "necks" to "next", "nex" to "next", "nest" to "next",
        "yah" to "yes", "yeh" to "yes", "yas" to "yes",
        "nah" to "no", "naw" to "no",
    )

    private val fillers = setOf(
        "uh", "um", "umm", "uhm", "hmm", "hm", "ah", "oh", "okay", "ok", "so", "well", "yeah", "right", "alright",
        "wow", "oops", "huh", "mm", "mmm", "er", "erm", "bro", "accha", "acha", "sare", "haa", "ha",
    )

    /** The word the user most likely said, when the whole utterance is one near-miss word; else the text as heard. */
    fun fix(heard: String): String {
        val words = Words.of(heard)
        if (words.size != 1) return heard
        return nearMiss[words[0]] ?: heard
    }

    /** Nothing but filler sounds: "uh", "okay", "hmm okay". */
    fun onlyFiller(heard: String): Boolean {
        val words = Words.of(heard)
        return words.isNotEmpty() && words.size <= 3 && words.all { it in fillers }
    }

    /** Words that start a stop or a correction: only these pause the work while the sentence is still coming. */
    private val holdStarts = setOf(
        "stop", "wait", "no", "not", "don", "dont", "hold", "pause", "cancel", "never", "wrong", "apu", "agu", "vaddu", "kadu",
    )

    fun startsAHold(partial: String): Boolean = Words.of(partial).firstOrNull() in holdStarts
}
