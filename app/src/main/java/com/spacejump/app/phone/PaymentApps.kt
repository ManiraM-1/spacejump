package com.spacejump.app.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

object PaymentApps {
    private fun prefs(context: Context) = context.getSharedPreferences("payment_apps", Context.MODE_PRIVATE)

    fun extra(context: Context): Set<String> = prefs(context).getStringSet("extra", emptySet()).orEmpty()

    fun save(context: Context, packages: Set<String>) {
        prefs(context).edit().putStringSet("extra", packages.toSet()).apply()
    }

    /**
     * Apps that turn SpaceJump off when they open: every app that answers UPI payment links, plus
     * installed apps whose name says they handle money (wallets, banks, brokers, crypto).
     */
    fun automatic(context: Context): Set<String> {
        val pm = context.packageManager
        val found = pm.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")), PackageManager.MATCH_ALL
        ).mapTo(mutableSetOf()) { it.activityInfo.packageName }
        try {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.packageName != context.packageName }
                .filter { FinanceApps.looksFinancial(it.loadLabel(pm)?.toString()) }
                .mapTo(found) { it.activityInfo.packageName }
        } catch (e: Exception) {
            // The UPI list and the known list still apply.
        }
        return found
    }

    /**
     * True when [pkg] answers UPI payment links. [automatic] finds these when SpaceJump's access is
     * switched on; this also catches an app installed, or updated to take UPI payments, after that.
     */
    fun handlesUpi(context: Context, pkg: String): Boolean = try {
        pkg != context.packageName && context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")).setPackage(pkg), PackageManager.MATCH_ALL
        ).isNotEmpty()
    } catch (e: Exception) {
        false
    }

    /** True when an app's name, as the phone shows it, says it handles money. */
    fun namedForMoney(context: Context, pkg: String): Boolean = try {
        val pm = context.packageManager
        pkg != context.packageName && FinanceApps.looksFinancial(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString())
    } catch (e: Exception) {
        false
    }

    fun policy(context: Context) = PaymentPolicy(automatic(context), extra(context))
}
