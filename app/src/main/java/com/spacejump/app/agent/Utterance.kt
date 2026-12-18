package com.spacejump.app.agent

/**
 * Speech recognizers often end a sentence at the first short pause, so "open the" can arrive
 * as a finished sentence. A sentence that ends on a word that needs something after it is
 * treated as unfinished: SpaceJump waits a moment for the rest before acting on it.
 */
object Utterance {
    private val needsMore = setOf(
        // articles and possessives
        "a", "an", "the", "my", "your", "his", "her", "our", "their", "this", "that", "these", "those", "some",
        // prepositions
        "to", "for", "in", "into", "on", "onto", "at", "of", "with", "from", "about", "by", "near", "like",
        // joining words
        "and", "or", "but", "then", "so", "also", "plus", "minus", "times",
        // actions that need a target
        "open", "launch", "start", "search", "find", "play", "show", "call", "message", "text", "send",
        "type", "write", "book", "check", "set", "add", "split", "go", "put", "turn", "switch", "tell", "what",
        "is", "are",
    )

    fun unfinished(text: String): Boolean {
        val words = Words.of(text)
        if (words.isEmpty()) return false
        return words.last() in needsMore
    }

    /** The held start of a sentence followed by what came after it. */
    fun join(lead: String, rest: String): String = listOf(lead.trim(), rest.trim()).filter { it.isNotEmpty() }.joinToString(" ")
}
