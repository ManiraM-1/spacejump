package com.spacejump.app.agent

/** Why a step waits for the user's yes. */
enum class Risk { SEND, POST, CALL, MONEY, DESTROY, SENSITIVE, REMEMBER }

/**
 * One step that needs the user's yes before it runs, described the way the user sees it:
 * what it does, to whom, in which app, and what it sends.
 */
data class Approval(
    val risk: Risk,
    /** The button that would be tapped, or the text that would be sent. */
    val target: String,
    val to: String? = null,
    val app: String? = null,
    /** The message itself, when the step sends one. */
    val body: String? = null,
    /** The language of the task the step belongs to. */
    val lines: Lines = EnglishLines,
) {
    val title: String get() = lines.askTitle(this)

    /** A plain warning under the title, for steps that can't be taken back. */
    val warning: String? get() = lines.askWarning(risk)

    val yesLabel: String get() = lines.yesLabel(risk)

    /** "Amma · WhatsApp": who and where, for the card. */
    val where: String?
        get() = listOfNotNull(to, app).joinToString("  \u00B7  ").ifEmpty { null }

    /** The short line for the session log and the brain, always in English: Send “hi”, Tap “Pay now”. */
    val summary: String
        get() = when {
            risk == Risk.REMEMBER -> "Remember: ${body.orEmpty().take(60)}"
            body != null && target == body -> "Send \u201C${body.take(40)}\u201D"
            else -> "Tap \u201C${target.take(40)}\u201D"
        }

    /** The same short line for the user. */
    val shown: String get() = lines.askSummary(this)

    /**
     * What SpaceJump says out loud. It holds no word that could count as a yes, so the
     * microphone hearing SpaceJump's own voice can never approve the step.
     */
    val question: String get() = lines.askQuestion(this)
}
