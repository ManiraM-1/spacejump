package com.spacejump.app.agent

/** What SpaceJump knows about the latest mission, for answering "did you book it?" without the model. */
data class MissionReport(
    val goal: String,
    val running: Boolean,
    val lastStep: String?,
    val result: String?,
    val problem: String?,
)

/**
 * Short questions about SpaceJump's own work ("what are you doing", "did you book") are answered
 * from what the agent already did. Sending them to the model made it open apps to look for an
 * answer, such as reading the user's ride history.
 */
object StatusQuestion {
    private val openers = listOf(
        "did you", "have you", "are you", "were you", "what are you", "what did you", "what have you",
        "is it done", "is that done", "are we done", "what happened", "what s happening", "what is happening",
        "where are you", "how is it going", "how s it going", "status", "any update",
    ).map { Words.of(it) }

    private val notAboutStatus = setOf("able", "can", "could", "help", "please")

    private const val MAX_WORDS = 6

    fun matches(utterance: String): Boolean {
        val words = Words.of(utterance)
        if (words.isEmpty() || words.size > MAX_WORDS) return false
        if (words.any { it in notAboutStatus }) return false
        return openers.any { it.size <= words.size && words.subList(0, it.size) == it }
    }

    fun answer(report: MissionReport?): String {
        if (report == null) return "I haven't done anything yet. Tell me what you'd like."
        val goal = report.goal.lineSequence().lastOrNull { it.isNotBlank() }.orEmpty().trim().take(80)
        return when {
            report.running -> "I'm still working on \u201C$goal\u201D" + (report.lastStep?.let { ". Last step: $it" } ?: "") + "."
            report.problem != null -> "No. I couldn't finish \u201C$goal\u201D: ${report.problem}"
            else -> "I finished \u201C$goal\u201D" + (report.result?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ".")
        }
    }
}
