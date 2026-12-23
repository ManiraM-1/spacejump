package com.spacejump.app.phone

/** Include multi-purpose apps if they register to handle UPI payments. */
class PaymentPolicy(private val handlers: Set<String>, private val extra: Set<String> = emptySet()) {
    fun protects(pkg: String?): Boolean = pkg in handlers || pkg in known || pkg in extra || pkg in FinanceApps.known

    /** The same policy with one more protected app, found while SpaceJump runs. */
    fun with(pkg: String) = PaymentPolicy(handlers + pkg, extra)

    fun permits(active: String?, windows: List<String?>): Boolean =
        !active.isNullOrBlank() && !protects(active) && windows.isNotEmpty() &&
            windows.all { !it.isNullOrBlank() && !protects(it) }

    private companion object {
        val known = setOf(
            "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm",
            "in.org.npci.upiapp", "com.dreamplug.androidapp", "com.mobikwik_new",
            "com.freecharge.android", "com.csam.icici.bank.imobile",
            "com.sbi.lotusintouch", "com.snapwork.hdfc", "com.axis.mobile",
        )
    }
}
