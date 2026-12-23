package com.spacejump.app.service

import android.app.ApplicationExitInfo

/**
 * Works out why SpaceJump's Accessibility switch is off, in words a user understands. Pure, so it
 * can be tested on a computer: the Android parts (saved record, exit history) are read in
 * [AccessRecord] and handed in.
 */
object OffReason {

    enum class SelfOffWhy { PAYMENT_APP, PAYMENT_SCREEN, EXCLUDED_APP, BEFORE_PAYING }

    data class SelfOff(val at: Long, val why: SelfOffWhy, val app: String, val seen: String = "")

    /** One of Android's records of how SpaceJump's process ended. */
    data class Exit(val at: Long, val reason: Int, val description: String?)

    data class Explanation(
        /** What happened, in one or two sentences. */
        val happened: String,
        /** What to do now, as numbered steps. */
        val todo: List<String>,
        /** True when the phone closed SpaceJump, so the phone-cleaner steps help. */
        val phoneClosedIt: Boolean,
        /** A short name for the report and the session log. */
        val kind: String,
    ) {
        /** All of it as plain text. */
        val text: String get() = (listOf(happened) + todo).joinToString(" ")
    }

    private const val TURN_ON = "Tap Turn it on and switch SpaceJump on in Accessibility."
    private const val KEEP_ON = "Tap Keep it on to stop your phone doing this again."

    /**
     * [connectedAt]: when the switch was last turned on (0 if never). [unboundAt]: when Android last
     * let go of the service while SpaceJump was still running (0 if never). Returns null when
     * there's nothing to explain, like a first setup.
     */
    fun explain(connectedAt: Long, selfOff: SelfOff?, unboundAt: Long, exits: List<Exit>): Explanation? {
        if (connectedAt <= 0L) return null
        if (selfOff != null && selfOff.at >= connectedAt) return selfOffText(selfOff)
        // Android let go of the service while SpaceJump kept running: someone switched it off in
        // Settings, by hand or by a phone setting. A force stop gives no such callback.
        if (unboundAt >= connectedAt) {
            return Explanation(
                "Accessibility for SpaceJump was switched off in Android's settings, by hand or by a phone setting.",
                listOf(TURN_ON), phoneClosedIt = false, kind = "switched off in settings",
            )
        }
        val exit = exits.filter { it.at >= connectedAt }.maxByOrNull { it.at }
            ?: return Explanation(
                "Accessibility for SpaceJump is off, and SpaceJump didn't turn it off itself.",
                listOf(TURN_ON), phoneClosedIt = false, kind = "off, cause unknown",
            )
        return exitText(exit)
    }

    private fun selfOffText(s: SelfOff): Explanation {
        val app = s.app.ifBlank { "a payment app" }
        val appTitle = app.replaceFirstChar { it.uppercase() }
        return when (s.why) {
            SelfOffWhy.PAYMENT_APP -> Explanation(
                "$appTitle opened. $appTitle handles payments or money, and SpaceJump always turns its own access off in payment, wallet, bank and crypto apps.",
                listOf("Finish in $app.", TURN_ON), phoneClosedIt = false, kind = "payment app opened: $app",
            )
            SelfOffWhy.PAYMENT_SCREEN -> Explanation(
                "A payment screen opened in $app" +
                    (if (s.seen.isNotBlank()) " (it showed \u201C${s.seen}\u201D)" else "") +
                    ". SpaceJump always turns its own access off on payment, wallet and UPI PIN screens.",
                listOf("Finish in $app.", TURN_ON),
                phoneClosedIt = false, kind = "payment screen opened: $app" + (if (s.seen.isNotBlank()) " (${s.seen})" else ""),
            )
            SelfOffWhy.EXCLUDED_APP -> Explanation(
                "$appTitle opened. You chose $app in Excluded apps, so SpaceJump turned its own access off.",
                listOf("Finish in $app.", TURN_ON), phoneClosedIt = false, kind = "excluded app opened: $app",
            )
            SelfOffWhy.BEFORE_PAYING -> Explanation(
                "You turned SpaceJump's access off before paying.",
                listOf("Finish paying.", TURN_ON), phoneClosedIt = false, kind = "turned off before paying",
            )
        }
    }

    private fun exitText(e: Exit): Explanation = when (e.reason) {
        ApplicationExitInfo.REASON_USER_REQUESTED -> Explanation(
            "Your phone fully closed SpaceJump (Force stop, a cleaner, battery saver, or clearing recent apps). Android then turns its Accessibility off.",
            listOf(TURN_ON, KEEP_ON), phoneClosedIt = true, kind = "force stopped",
        )
        ApplicationExitInfo.REASON_CRASH,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_ANR,
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> Explanation(
            "SpaceJump stopped after an error (${label(e.reason)}), and its access was off afterwards.",
            listOf(TURN_ON, "Send the report: Settings > Help > Keep SpaceJump on > Copy report."),
            phoneClosedIt = false, kind = "error: ${label(e.reason)}",
        )
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> Explanation(
            "SpaceJump was updated, and its access was off afterwards.",
            listOf(TURN_ON), phoneClosedIt = false, kind = "updated",
        )
        else -> Explanation(
            "Your phone stopped SpaceJump in the background (${label(e.reason)}), and its access was off afterwards.",
            listOf(TURN_ON, KEEP_ON), phoneClosedIt = true, kind = "stopped by the phone: ${label(e.reason)}",
        )
    }

    fun label(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_EXIT_SELF -> "exited"
        ApplicationExitInfo.REASON_SIGNALED -> "killed by a signal"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_ANR -> "not responding"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "permission changed"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "used too much battery or memory"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "force stopped"
        ApplicationExitInfo.REASON_USER_STOPPED -> "user stopped"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "a needed app stopped"
        ApplicationExitInfo.REASON_OTHER -> "closed by the phone"
        ApplicationExitInfo.REASON_FREEZER -> "frozen in the background"
        ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE -> "app state changed"
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> "updated"
        else -> "reason $reason"
    }
}
