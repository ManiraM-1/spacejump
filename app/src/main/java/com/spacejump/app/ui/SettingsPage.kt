package com.spacejump.app.ui

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Settings with its sections, still empty. [SettingsActivity] and the screenshot tests fill the rows. */
class SettingsPage(private val kit: Kit, onBack: () -> Unit) {
    private val page = kit.page("Settings", onBack)
    val root: View get() = page.root
    val setup = section("SETUP", 70).second
    private val keys = section("MODELS", 40)
    val modelLabel: TextView = keys.first
    val models: LinearLayout = keys.second
    val assistant = section("ASSISTANT", 40).second
    init {
        section("PRIVACY", 40).second.addView(kit.paragraph(PRIVACY), kit.wide())
    }
    val help = section("HELP", 40).second
    val version: TextView = kit.text("", 28, Kit.FAINT).apply { gravity = Gravity.CENTER }.also { page.body.addView(it, kit.wide(56)) }

    private fun section(title: String, top: Int): Pair<TextView, LinearLayout> {
        val label = kit.label(title, top)
        val rows = LinearLayout(kit.context).apply { orientation = LinearLayout.VERTICAL }
        page.body.addView(label)
        page.body.addView(rows, kit.wide())
        return label to rows
    }

    companion object {
        const val PRIVACY = "During voice sessions, SpaceJump can send screenshots and screen text to the AI service you chose. " +
            "Even when idle, it checks app identities locally. Opening an excluded app turns off SpaceJump\u2019s Accessibility service. " +
            "Recognized payment apps are excluded automatically. Turn it back on manually after leaving the app. " +
            "Detection can be late or incomplete. For payments, switch off access before opening your bank. " +
            "What SpaceJump remembers about you stays on this phone, encrypted; only the lines that match a request are sent with it. " +
            "Your profile stays on this phone too: the AI gets its labels, though it may read a detail that shows on a screen. " +
            "With Wake by name on, the phone listens for the name itself and sends nothing before it hears it."

        /** Adds a row under the ones already there, with the gap the pictures have. */
        fun put(kit: Kit, rows: LinearLayout, row: View) {
            (row.layoutParams as LinearLayout.LayoutParams).topMargin = if (rows.childCount == 0) 0 else kit.px(18)
            rows.addView(row)
        }

        /** The small 3D pilot that stands on the screen during a session. */
        fun toyRow(kit: Kit, on: Boolean, new: Boolean, onClick: () -> Unit): View =
            kit.row("Little pilot", if (on) "On" else "Off", if (on) Kit.LIME else Kit.SECONDARY, badge = "New".takeIf { new }, highlight = new, onClick = onClick)

        fun aboutToy(kit: Kit, on: Boolean, onOff: () -> Unit, onOn: () -> Unit): View = kit.dialogBox(
            "Little pilot",
            "A small 3D pilot stands on the screen while SpaceJump runs. It thinks while a task is on, cheers when it's done and falls over when it fails. " +
                "Tap it and it jumps. Hold it to put it anywhere.",
            emptyList(), if (on) "Turn off" else "Not now", if (on) "Keep it" else "Turn on", onOff, onOn,
        )

        /** The two rows for the name and the profile, first under ASSISTANT. "New" shows until each was opened once. */
        fun nameAndProfile(kit: Kit, rows: LinearLayout, wake: WakeState, newWake: Boolean, details: Int, newProfile: Boolean, onWake: () -> Unit, onProfile: () -> Unit) {
            val (value, hex) = when (wake) {
                WakeState.Off -> "Off" to Kit.SECONDARY
                WakeState.Unfinished -> "Finish setting up" to Kit.AMBER
                is WakeState.On -> wake.name to Kit.LIME
            }
            put(kit, rows, kit.row("Wake by name", value, hex, badge = "New".takeIf { newWake }, highlight = newWake, onClick = onWake))
            val saved = if (details == 0) "Empty" else if (details == 1) "1 detail" else "$details details"
            put(kit, rows, kit.row("Your profile", saved, badge = "New".takeIf { newProfile }, highlight = newProfile, onClick = onProfile))
        }
    }

    sealed interface WakeState {
        data object Off : WakeState
        data object Unfinished : WakeState
        class On(val name: String) : WakeState
    }
}
