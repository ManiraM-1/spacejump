package com.spacejump.app.agent

/**
 * Payment, UPI and bank apps. These apps refuse to pay while any app holds the accessibility
 * permission, to protect against screen-reading scams. SpaceJump doesn't try to get around
 * that: when one opens, it offers to switch itself off so the user can pay.
 */
object PaymentApps {

    /** Known payment and bank apps, by package. Keep every addition here. */
    private val known = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp", // BHIM
        "com.dreamplug.androidapp", // CRED
        "com.mobikwik_new",
        "com.freecharge.android",
        "com.google.android.apps.walletnfcrel", // Google Wallet
        "com.paypal.android.p2pmobile",
        "com.sbi.lotusintouch", // SBI YONO
        "com.csam.icici.bank.imobile",
        "com.snapwork.hdfc",
        "com.axis.mobile",
        "com.msf.kbank.mobile", // Kotak
    )

    fun isPaymentApp(pkg: String): Boolean {
        val p = pkg.lowercase()
        if (p in known) return true
        // A bank or UPI app not listed above, by the parts of its package name.
        return p.split('.').drop(1).any { part -> "bank" in part || part.startsWith("upi") || part.endsWith("upi") }
    }

    /** How soon after SpaceJump's own move an app counts as opened by SpaceJump. */
    const val OWN_MOVE_MS = 4_000L

    /**
     * Decides what to do as apps come to the front. The offer shows once each time a payment
     * app is opened, not again while the user stays in it.
     */
    /** The offer isn't shown again for the same app within this long. */
    const val REOFFER_MS = 60_000L

    class Watch {
        private var inPayment: String? = null
        private val offeredAt = mutableMapOf<String, Long>()

        sealed interface Action {
            /** Show the switch-off offer. [stopTask] when a running task should stop first. */
            data class Offer(val pkg: String, val stopTask: Boolean) : Action
        }

        /**
         * [pkg] is now in front. [taskRunning] when SpaceJump is doing a task, and
         * [sinceOwnMove] is how long ago SpaceJump last acted on the screen.
         */
        fun onFront(pkg: String, selfPkg: String, taskRunning: Boolean, sinceOwnMove: Long, now: Long): Action? {
            // The keyboard and the status bar open over an app without leaving it.
            if (pkg.isBlank() || pkg == selfPkg || pkg == "com.android.systemui" || "inputmethod" in pkg) return null
            if (!isPaymentApp(pkg)) {
                inPayment = null
                return null
            }
            if (inPayment == pkg) return null
            inPayment = pkg
            val last = offeredAt[pkg]
            if (last != null && now - last < REOFFER_MS) return null
            offeredAt[pkg] = now
            // A payment the user asked SpaceJump to make goes on as before.
            val openedBySpaceJump = taskRunning && sinceOwnMove in 0..OWN_MOVE_MS
            return Action.Offer(pkg, stopTask = taskRunning && !openedBySpaceJump)
        }
    }
}
