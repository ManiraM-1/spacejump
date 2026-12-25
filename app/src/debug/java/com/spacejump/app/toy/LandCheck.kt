package com.spacejump.app.toy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.spacejump.app.model.Move
import com.spacejump.app.model.Screen
import com.spacejump.app.phone.AccessibilityPhone
import com.spacejump.app.service.SpaceJumpService
import kotlinx.coroutines.runBlocking

/** For the emulator check, and only in debug builds: how an app's page comes up after a step. */
class LandCheck : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        val step = intent.getStringExtra("step").orEmpty().replace('_', ' ')
        Thread {
            runCatching { watch(step) }.onFailure { Log.i(TAG, "$step failed: $it") }
            Log.i(TAG, "END")
            done.finish()
        }.start()
    }

    private fun phone(service: SpaceJumpService): AccessibilityPhone? =
        SpaceJumpService::class.java.getDeclaredField("phone").apply { isAccessible = true }.get(service) as? AccessibilityPhone

    private fun lastEvent(phone: AccessibilityPhone) =
        AccessibilityPhone::class.java.getDeclaredField("lastEventAt").apply { isAccessible = true }.getLong(phone)

    private fun watch(step: String) = runBlocking {
        val service = checkNotNull(SpaceJumpService.instance) { "no service" }
        val phone = checkNotNull(phone(service)) { "no session" }
        val before = phone.capture(includeImage = false)
        val (kind, what) = step.split('|', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val move = when (kind) {
            "search" -> Move.Search(what.substringBefore('|'), what.substringAfter('|'))
            "tap" -> Move.Tap(checkNotNull(before.elements.firstOrNull { what.lowercase() in it.name.lowercase() }) { "no \u201C$what\u201D in ${names(before)}" }.id)
            "back" -> Move.Back
            else -> error(kind)
        }
        Log.i(TAG, "STEP $step")
        val began = SystemClock.elapsedRealtime()
        phone.perform(move, before)
        val performed = SystemClock.elapsedRealtime() - began
        phone.waitQuiet()
        Log.i(TAG, "performed in $performed ms, quiet after ${SystemClock.elapsedRealtime() - began} ms: the AI would look now")
        var last = 0
        while (SystemClock.elapsedRealtime() - began < 9000) {
            val at = SystemClock.elapsedRealtime() - began
            val s = runCatching { phone.capture(includeImage = false) }.getOrNull()
            if (s != null && s.contentPrint != last) {
                last = s.contentPrint
                Log.i(TAG, "+$at ms, last event +${lastEvent(phone) - began}: ${s.elements.size} things, ${s.namedCount} named, keyboard ${s.keyboard}, busy ${busy(service)}")
                names(s).chunked(3000).forEach { Log.i(TAG, "   $it") }
            }
            Thread.sleep(80)
        }
    }

    private fun names(s: Screen) = s.elements.joinToString(" | ") { "${it.id} ${it.role} ${it.name.ifEmpty { "#" + it.ref }.take(60)}" }

    /** Everything on screen that says it is working on something. */
    private fun busy(service: SpaceJumpService): String {
        val out = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { service.rootInActiveWindow?.let(::add) }
        var n = 0
        while (queue.isNotEmpty() && n++ < 900) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName?.substringAfter(":id/").orEmpty()
            val cls = node.className?.toString()?.substringAfterLast('.').orEmpty()
            if (node.isVisibleToUser && (cls == "ProgressBar" || listOf("progress", "loading", "shimmer", "skeleton", "ghost").any { it in id.lowercase() })) {
                out.add("$cls#$id${Rect().also(node::getBoundsInScreen).toShortString()} range ${node.rangeInfo?.let { "${it.min}-${it.max}:${it.current}" }}")
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return "$out of $n views"
    }

    private companion object {
        const val TAG = "LandCheck"
    }
}
