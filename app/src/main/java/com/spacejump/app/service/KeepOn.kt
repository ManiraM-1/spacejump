package com.spacejump.app.service

/**
 * How to stop a phone from fully closing SpaceJump. Android turns Accessibility off for any app
 * that gets force stopped, and several phone makers force stop apps to save battery. Pure, so the
 * wording can be tested.
 */
object KeepOn {

    const val WHY =
        "When a phone fully closes an app (Force stop, a cleaner, a battery saver, or clearing recent apps), Android turns that app's Accessibility off. That's Android's rule, not a SpaceJump setting. These steps stop your phone doing it. Menu names can differ a little between phones."

    /** Steps for the phone's maker, from Build.MANUFACTURER (or BRAND). */
    fun steps(maker: String): List<String> = when (family(maker)) {
        Family.XIAOMI -> listOf(
            "Open SpaceJump's app info (Open settings below) and turn on Autostart.",
            "In Battery saver there, choose No restrictions.",
            "In recent apps, press and hold SpaceJump and tap the lock, so clearing recent apps skips it.",
            "Ultra battery saver closes SpaceJump fully. Turn SpaceJump back on after using it.",
        )
        Family.VIVO -> listOf(
            "Open SpaceJump's app info (Open settings below). In Battery, allow high background power use (or choose Don't restrict).",
            "Allow Autostart for SpaceJump (in i Manager > App manager, or in app info).",
            "In recent apps, pull SpaceJump's card down to lock it, so clearing recent apps skips it.",
        )
        Family.OPPO -> listOf(
            "Open SpaceJump's app info (Open settings below). In Battery usage, allow background activity and Auto launch.",
            "In recent apps, tap the menu on SpaceJump's card and choose Lock, so clearing recent apps skips it.",
        )
        Family.SAMSUNG -> listOf(
            "Open SpaceJump's app info (Open settings below). In Battery, choose Unrestricted.",
            "In Settings > Battery > Background usage limits, take SpaceJump out of Sleeping apps and Deep sleeping apps.",
        )
        Family.OTHER -> listOf(
            "Open SpaceJump's app info (Open settings below). In Battery, choose Unrestricted (or Don't optimize).",
            "If your phone has a cleaner or phone manager app, add SpaceJump to its allowed or locked apps.",
        )
    }.plus("Don't use Force stop on SpaceJump. Stop a session with the Stop button instead.")

    enum class Family { XIAOMI, VIVO, OPPO, SAMSUNG, OTHER }

    /**
     * The maker's own Autostart screen, tried in order (names change between versions). Opening
     * the wrong one just fails and the next is tried; app info is the last resort.
     */
    fun autostartScreens(family: Family): List<Pair<String, String>> = when (family) {
        Family.XIAOMI -> listOf(
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        )
        Family.VIVO -> listOf(
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
        )
        Family.OPPO -> listOf(
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
            "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
        )
        Family.SAMSUNG, Family.OTHER -> emptyList()
    }

    fun family(maker: String): Family = when (maker.trim().lowercase()) {
        "xiaomi", "redmi", "poco" -> Family.XIAOMI
        "vivo", "iqoo" -> Family.VIVO
        "oppo", "realme", "oneplus" -> Family.OPPO
        "samsung" -> Family.SAMSUNG
        else -> Family.OTHER
    }

    /**
     * A short report a user can paste into a message or a GitHub issue. Holds the app version, the
     * phone model and Android version, and the reason, nothing personal.
     */
    fun report(
        appVersion: String,
        maker: String,
        model: String,
        android: String,
        sdk: Int,
        batteryUnrestricted: Boolean,
        switchOn: Boolean,
        lastOff: String?,
        exits: List<OffReason.Exit>,
        now: Long,
    ): String = buildString {
        appendLine("SpaceJump $appVersion")
        appendLine("Phone: $maker $model, Android $android (API $sdk)")
        appendLine("Accessibility switch: ${if (switchOn) "on" else "off"}")
        appendLine("Battery: ${if (batteryUnrestricted) "unrestricted" else "optimized"}")
        appendLine("Last switch-off: ${lastOff ?: "none recorded"}")
        if (exits.isEmpty()) appendLine("App exits: none recorded")
        exits.sortedByDescending { it.at }.take(5).forEach { e ->
            val minutes = ((now - e.at) / 60_000L).coerceAtLeast(0L)
            appendLine("Exit ${ago(minutes)}: ${OffReason.label(e.reason)}" + (e.description?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""))
        }
    }.trimEnd()

    fun ago(minutes: Long): String = when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 48 * 60 -> "${minutes / 60} h ago"
        else -> "${minutes / (24 * 60)} days ago"
    }
}
