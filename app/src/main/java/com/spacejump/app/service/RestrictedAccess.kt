package com.spacejump.app.service

/**
 * Android 13 and newer can refuse to switch Accessibility on for an app that was installed from a
 * file, until the user allows it in App info ("Allow restricted settings"). An app can't lift that
 * block and Android doesn't let it read whether it's there, so this works it out from what an app
 * may know: the Android version, how the app was installed, and whether the user has switched
 * Accessibility on since then. Pure, so it can be tested; [AccessRecord] reads the facts.
 */
object RestrictedAccess {
    const val FIRST_SDK = 33

    /** The same numbers as PackageInstaller.PACKAGE_SOURCE_... */
    const val UNKNOWN = 0
    const val STORE = 2
    const val LOCAL_FILE = 3
    const val DOWNLOADED_FILE = 4

    /**
     * [installedAt]: the last install or update. An update from a file brings the block back, so
     * only what happened after it counts.
     */
    data class Facts(
        val sdk: Int,
        val source: Int,
        val installedAt: Long,
        val switchOn: Boolean,
        /** When the user last switched Accessibility on after it had been off. */
        val turnedOnAt: Long = 0L,
        /** When SpaceJump last sent the user to Android's Accessibility settings. */
        val triedAt: Long = 0L,
        /** When SpaceJump last sent the user to its App info. */
        val infoAt: Long = 0L,
    )

    private fun Facts.tried() = triedAt > 0L && triedAt >= installedAt

    /** Whether to offer the steps. Gone once the switch was turned on by hand since the last install. */
    fun offers(f: Facts): Boolean {
        if (f.sdk < FIRST_SDK || f.source == STORE || f.switchOn) return false
        if (f.turnedOnAt > 0L && f.turnedOnAt >= f.installedAt) return false
        // Some phones don't say how an app was installed: there, a try that left the switch off tells.
        return f.source == LOCAL_FILE || f.source == DOWNLOADED_FILE || f.tried()
    }

    /**
     * Which of the three steps comes next: try the switch, allow it in App info, switch it on. A try
     * after App info that left the switch off leads back to App info.
     */
    fun next(f: Facts): Int = when {
        !f.tried() -> 1
        f.infoAt >= f.triedAt -> 3
        else -> 2
    }

    /** For the report a user can copy. */
    fun line(f: Facts): String = when {
        f.sdk < FIRST_SDK -> "not on this Android version"
        f.turnedOnAt > 0L && f.turnedOnAt >= f.installedAt -> "switched on since the last install"
        offers(f) -> "may block the switch"
        else -> "not checked since the last install"
    } + ", installed from " + when (f.source) {
        STORE -> "a store"
        LOCAL_FILE -> "a file"
        DOWNLOADED_FILE -> "a downloaded file"
        else -> "an unnamed source"
    }
}
