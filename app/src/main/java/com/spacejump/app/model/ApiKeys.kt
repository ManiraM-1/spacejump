package com.spacejump.app.model

/**
 * Tidies a pasted API key and tells which service it belongs to. A key copied from a web page
 * often carries spaces, a line break, quotes or a "Bearer " in front, and any of those makes
 * the service reject it as missing.
 */
object ApiKeys {
    enum class Kind { OPENROUTER, GOOGLE, UNKNOWN }

    private val invisible = Regex("[\\s\\u200B-\\u200D\\uFEFF\\u00A0]")

    fun clean(raw: String): String {
        var key = raw.replace(invisible, "")
        key = key.trim('"', '\'', '`', '<', '>')
        if (key.startsWith("Bearer", ignoreCase = true)) key = key.substring("Bearer".length)
        return key.trim('"', '\'', ':', '=')
    }

    fun kind(key: String): Kind = when {
        key.startsWith("sk-or-") -> Kind.OPENROUTER
        key.startsWith("AIza") -> Kind.GOOGLE
        else -> Kind.UNKNOWN
    }

    private val openRouterShape = Regex("^sk-or-v1-[0-9a-f]{64}$")

    /** An OpenRouter key of the usual length and letters. False suggests it was copied only in part. */
    fun looksWhole(key: String): Boolean = kind(key) != Kind.OPENROUTER || openRouterShape.matches(key)

    /** Safe to show and log: the start and the last four characters, never the key itself. */
    fun describe(key: String): String = when {
        key.isEmpty() -> "none saved"
        key.length < 12 -> "saved, but only ${key.length} characters long"
        else -> "${key.take(6)}…${key.takeLast(4)}, ${key.length} characters"
    }
}
