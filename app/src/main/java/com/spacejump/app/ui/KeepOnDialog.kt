package com.spacejump.app.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.spacejump.app.service.AccessRecord
import com.spacejump.app.service.KeepOn
import com.spacejump.app.service.OffReason

/** Says why Accessibility is off, and how to stop the phone from closing SpaceJump fully. */
object KeepOnDialog {

    /** Why the switch is off, with a button to turn it back on. Adds the phone steps when they help. */
    fun showOff(activity: Activity, reason: OffReason.Explanation) {
        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle("SpaceJump's access is off")
            .setMessage(reason.text)
            .setPositiveButton("Turn it on") { _, _ -> openAccessibility(activity) }
            .setNegativeButton("Close", null)
        if (reason.phoneClosedIt) builder.setNeutralButton("Keep it on") { _, _ -> showSteps(activity) }
        builder.show()
    }

    /** The steps for this phone's maker, the battery state, and a report the user can copy. */
    fun showSteps(activity: Activity) {
        val steps = KeepOn.steps(Build.MANUFACTURER.ifBlank { Build.BRAND })
        val battery = if (AccessRecord.batteryUnrestricted(activity)) {
            "Battery: unrestricted, good."
        } else {
            "Battery: optimized. Your phone may close SpaceJump to save battery. Tap Open settings to change it."
        }
        val message = KeepOn.WHY + "\n\n" +
            steps.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n") +
            "\n\n" + battery
        MaterialAlertDialogBuilder(activity)
            .setTitle("Keep SpaceJump on")
            .setMessage(message)
            .setPositiveButton("Open settings") { _, _ -> chooseSetting(activity) }
            .setNeutralButton("Copy report") { _, _ -> copyReport(activity) }
            .setNegativeButton("Close", null)
            .show()
    }

    /** The settings that keep SpaceJump running on this phone, each opened directly where it can be. */
    private fun chooseSetting(activity: Activity) {
        val family = KeepOn.family(Build.MANUFACTURER.ifBlank { Build.BRAND })
        val choices = buildList<Pair<String, () -> Unit>> {
            if (!AccessRecord.batteryUnrestricted(activity)) add("Allow in the background (battery)" to { askBattery(activity) })
            if (KeepOn.autostartScreens(family).isNotEmpty()) add("Autostart" to { openAutostart(activity, family) })
            add("SpaceJump's app info" to { openAppInfo(activity) })
        }
        MaterialAlertDialogBuilder(activity)
            .setTitle("Open which setting?")
            .setItems(choices.map { it.first }.toTypedArray()) { _, i -> choices[i].second() }
            .setNegativeButton("Close", null)
            .show()
    }

    /** Android's own prompt to leave SpaceJump out of battery saving. */
    private fun askBattery(activity: Activity) {
        try {
            activity.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${activity.packageName}"))
            )
        } catch (e: Exception) {
            openAppInfo(activity)
        }
    }

    private fun openAutostart(activity: Activity, family: KeepOn.Family) {
        for ((pkg, cls) in KeepOn.autostartScreens(family)) {
            try {
                activity.startActivity(Intent().setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: Exception) {
                // Not on this phone's version; try the next.
            }
        }
        Toast.makeText(activity, "Find Autostart in SpaceJump's app info", Toast.LENGTH_LONG).show()
        openAppInfo(activity)
    }

    /** Shown once, the first time the switch is on, on phones known to close apps fully. */
    fun offerOnce(activity: Activity) {
        val family = KeepOn.family(Build.MANUFACTURER.ifBlank { Build.BRAND })
        if (family == KeepOn.Family.OTHER) return
        val prefs = activity.getSharedPreferences("keep_on", Activity.MODE_PRIVATE)
        if (prefs.getBoolean("offered", false)) return
        prefs.edit().putBoolean("offered", true).apply()
        showSteps(activity)
    }

    private fun openAccessibility(activity: Activity) {
        try {
            activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(activity, "Open Settings > Accessibility on your phone", Toast.LENGTH_LONG).show()
        }
    }

    private fun openAppInfo(activity: Activity) {
        try {
            activity.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null))
            )
        } catch (e: Exception) {
            Toast.makeText(activity, "Open Settings > Apps > SpaceJump on your phone", Toast.LENGTH_LONG).show()
        }
    }

    private fun copyReport(activity: Activity) {
        val report = AccessRecord.report(activity)
        activity.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("SpaceJump report", report))
        Toast.makeText(activity, "Report copied. Paste it in your message or GitHub issue.", Toast.LENGTH_LONG).show()
    }
}
