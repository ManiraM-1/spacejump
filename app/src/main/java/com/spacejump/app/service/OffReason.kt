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
        val text: String,
        /** True when the phone closed SpaceJump, so the phone-cleaner steps help. */
        val phoneClosedIt: Boolean,
        /** A short name for the report and the session log. */
        val kind: String,
    )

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
                "Accessibility for SpaceJump was switched off in Android's settings, by hand or by a phone setting. Turn it back on to use SpaceJump.",
                phoneClosedIt = false, kind = "switched off in settings",
            )
        }
        val exit = exits.filter { it.at >= connectedAt }.maxByOrNull { it.at }
            ?: return Explanation(
                "Accessibility for SpaceJump is off. SpaceJump didn't turn it off itself. Turn it back on to use SpaceJump.",
                phoneClosedIt = false, kind = "off, cause unknown",
            )
        return exitText(exit)
    }

    private fun selfOffText(s: SelfOff): Explanation {
        val app = s.app.ifBlank { "a payment app" }
        val appTitle = app.replaceFirstChar { it.uppercase() }
        return when (s.why) {
        SelfOffWhy.PAYMENT_APP -> Explanation(
            "SpaceJump turned its own access off because $app opened. $appTitle handles payments or money, and SpaceJump always stays out of payment, wallet, bank and crypto apps. Turn SpaceJump back on after you close $app.",
            phoneClosedIt = false, kind = "payment app opened: $app",
        )
        SelfOffWhy.PAYMENT_SCREEN -> Explanation(
            "SpaceJump turned its own access off because a payment, wallet or UPI PIN screen opened in $app" +
                (if (s.seen.isNotBlank()) " (it showed \u201C${s.seen}\u201D)" else "") +
                ". Turn SpaceJump back on after you finish there.",
            phoneClosedIt = false, kind = "payment screen opened: $app" + (if (s.seen.isNotBlank()) " (${s.seen})" else ""),
        )
        SelfOffWhy.EXCLUDED_APP -> Explanation(
            "SpaceJump turned its own access off because $app opened. You chose $app in Excluded apps. Turn SpaceJump back on after you close $app.",
            phoneClosedIt = false, kind = "excluded app opened: $app",
        )
        SelfOffWhy.BEFORE_PAYING -> Explanation(
            "You turned SpaceJump's access off before paying. Turn it back on when you're done.",
            phoneClosedIt = false, kind = "turned off before paying",
        )
        }
    }

    private fun exitText(e: Exit): Explanation = when (e.reason) {
        ApplicationExitInfo.REASON_USER_REQUESTED -> Explanation(
            "Your phone fully closed SpaceJump (Force stop, a cleaner, a battery saver, or clearing recent apps). Android turns Accessibility off for any app closed that way.",
            phoneClosedIt = true, kind = "force stopped",
        )
        ApplicationExitInfo.REASON_CRASH,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_ANR,
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> Explanation(
            "SpaceJump stopped after an error (${label(e.reason)}), and its access was off afterwards. Please send the report from Settings > Help > Keep SpaceJump on.",
            phoneClosedIt = false, kind = "error: ${label(e.reason)}",
        )
        ApplicationExitInfo.REASON_PACKAGE_UPDATED -> Explanation(
            "SpaceJump was updated, and its access was off afterwards. Turn it back on to use SpaceJump.",
            phoneClosedIt = false, kind = "updated",
        )
        else -> Explanation(
            "Your phone stopped SpaceJump in the background (${label(e.reason)}), and its access was off afterwards.",
            phoneClosedIt = true, kind = "stopped by the phone: ${label(e.reason)}",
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
