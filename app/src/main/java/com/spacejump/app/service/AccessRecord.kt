package com.spacejump.app.service

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Remembers when SpaceJump's Accessibility switch was turned on, and why SpaceJump turned it off
 * itself, so the app can explain a switch that's off instead of looking broken. Kept on the phone
 * only. It never changes when or whether SpaceJump turns itself off.
 */
object AccessRecord {
    private const val CONNECTED_AT = "connected_at"
    private const val UNBOUND_AT = "unbound_at"
    private const val SELF_OFF_AT = "self_off_at"
    private const val SELF_OFF_WHY = "self_off_why"
    private const val SELF_OFF_APP = "self_off_app"
    /** Only a fixed phrase or a screen's class name (see PayScreen.Hit), never text from the screen. */
    private const val SELF_OFF_SEEN = "self_off_label"
    private const val LAST_KIND = "last_kind_v2"
    private const val LAST_AT = "last_at"

    /** Keys from build 74, which could hold up to 60 characters of text read off a payment screen. */
    private val OLD_KEYS = listOf("self_off_seen", "last_kind")

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("access_record", Context.MODE_PRIVATE).also { p ->
            if (OLD_KEYS.any { p.contains(it) }) {
                val edit = p.edit()
                OLD_KEYS.forEach { edit.remove(it) }
                edit.commit()
            }
        }

    /** The service was connected: the switch is on. */
    fun connected(context: Context) {
        prefs(context).edit().putLong(CONNECTED_AT, System.currentTimeMillis()).apply()
    }

    /** Android let go of the service while SpaceJump kept running. */
    fun unbound(context: Context) {
        prefs(context).edit().putLong(UNBOUND_AT, System.currentTimeMillis()).apply()
    }

    /** SpaceJump is about to turn its own access off. Written at once, before the switch-off. */
    fun selfOff(context: Context, why: OffReason.SelfOffWhy, app: String, seen: String = "") {
        prefs(context).edit()
            .putLong(SELF_OFF_AT, System.currentTimeMillis())
            .putString(SELF_OFF_WHY, why.name)
            .putString(SELF_OFF_APP, app)
            .putString(SELF_OFF_SEEN, seen)
            .commit()
    }

    /** True when SpaceJump's service is in Android's list of switched-on accessibility services. */
    fun switchOn(context: Context): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val mine = ComponentName(context, SpaceJumpService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it.trim()) == mine }
    }

    /** Android's own record of how SpaceJump's process ended lately (Android 11+). */
    fun exits(context: Context): List<OffReason.Exit> = try {
        context.getSystemService(ActivityManager::class.java)
            ?.getHistoricalProcessExitReasons(context.packageName, 0, 10)
            .orEmpty()
            .map { OffReason.Exit(it.timestamp, it.reason, it.description) }
    } catch (e: Exception) {
        emptyList()
    }

    /** Why the switch is off, or null when it's on or there's nothing to explain. */
    fun explain(context: Context): OffReason.Explanation? {
        if (switchOn(context)) return null
        val found = explainRecorded(context) ?: return null
        prefs(context).edit().putString(LAST_KIND, found.kind).putLong(LAST_AT, System.currentTimeMillis()).apply()
        return found
    }

    private fun explainRecorded(context: Context): OffReason.Explanation? {
        val p = prefs(context)
        val selfOff = p.getString(SELF_OFF_WHY, null)
            ?.let { runCatching { OffReason.SelfOffWhy.valueOf(it) }.getOrNull() }
            ?.let { OffReason.SelfOff(p.getLong(SELF_OFF_AT, 0L), it, p.getString(SELF_OFF_APP, null) ?: "a payment app", p.getString(SELF_OFF_SEEN, null).orEmpty()) }
        return OffReason.explain(p.getLong(CONNECTED_AT, 0L), selfOff, p.getLong(UNBOUND_AT, 0L), exits(context))
    }

    fun batteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** The last explained switch-off, like "force stopped, 2 h ago", or null. */
    private fun lastOff(context: Context): String? {
        val p = prefs(context)
        val kind = p.getString(LAST_KIND, null) ?: return null
        val minutes = ((System.currentTimeMillis() - p.getLong(LAST_AT, 0L)) / 60_000L).coerceAtLeast(0L)
        return "$kind, ${KeepOn.ago(minutes)}"
    }

    fun report(context: Context): String {
        val on = switchOn(context)
        val version = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
        } catch (e: Exception) {
            "?"
        }
        return KeepOn.report(
            appVersion = version,
            maker = Build.MANUFACTURER,
            model = Build.MODEL,
            android = Build.VERSION.RELEASE,
            sdk = Build.VERSION.SDK_INT,
            batteryUnrestricted = batteryUnrestricted(context),
            switchOn = on,
            lastOff = if (on) lastOff(context) else explain(context)?.kind,
            exits = exits(context),
            now = System.currentTimeMillis(),
        )
    }
}
