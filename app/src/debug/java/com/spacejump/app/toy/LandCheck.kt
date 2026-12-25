package com.spacejump.app.toy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.spacejump.app.agent.Phase
import com.spacejump.app.agent.Pilot
import com.spacejump.app.model.Brief
import com.spacejump.app.model.Dir
import com.spacejump.app.model.Move
import com.spacejump.app.model.PlanRequest
import com.spacejump.app.model.Planner
import com.spacejump.app.model.Screen
import com.spacejump.app.phone.AccessibilityPhone
import com.spacejump.app.service.SpaceJumpService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * For the emulator check, and only in debug builds: does a whole task on a real screen, with a made-up
 * brain in place of the AI. `app` and `query` say what to search, `want` what to tap: the names that
 * bring it further, the last step first, with the one that means "done" in front.
 */
class LandCheck : BroadcastReceiver() {
    private class Brain(val app: String, val query: String, val want: List<String>, val thinks: Long) : Planner {
        override val name = "check"
        var asked = 0
        override suspend fun plan(request: PlanRequest, onMove: suspend (Move) -> Unit) {
            asked++
            Log.i(TAG, "sees ${request.screen.elements.joinToString(" | ") { it.name.take(40) }}")
            delay(thinks)
            onMove(next(request.screen, request.history.isEmpty()))
        }

        /** As the real one in the logs: with nothing to go on but the bars, it goes for the search box. */
        private fun next(s: Screen, first: Boolean): Move {
            fun at(part: String) = s.elements.firstOrNull { part.lowercase() in it.name.lowercase() }
            if (first) return Move.Search(app, query, "the rest")
            if (at(want.first()) != null) return Move.Finish("Done")
            if (s.keyboard) return Move.Type(query, submit = true, left = "the rest")
            want.drop(1).firstNotNullOfOrNull(::at)?.let { return Move.Tap(it.id) }
            if (s.namedCount >= FULL) return Move.Scroll(Dir.DOWN)
            return (at(query) ?: at("Search"))?.let { Move.Tap(it.id) } ?: Move.Back
        }
    }

    /**
     * Puts a dish in the cart, going only by the text a real AI gets. With [ids] it uses the button
     * inside the card when it is listed; without, it taps the card as the real one did, and the place
     * of the button once it gets a picture.
     */
    private class Buyer(val ids: Boolean) : Planner {
        override val name = "check"
        var asked = 0
        override suspend fun plan(request: PlanRequest, onMove: suspend (Move) -> Unit) {
            asked++
            val text = Brief.user(request)
            text.substringAfter("ELEMENTS").lines().drop(1).forEach { Log.i(TAG, "   $it") }
            delay(1000)
            val dish = request.screen.elements.firstOrNull { it.name.startsWith("Pani puri") }
            val s = request.screen
            onMove(
                when {
                    "item added" in text -> Move.Finish("Done")
                    dish == null || asked > 8 -> Move.YourTurn("It could not be added")
                    ids && PART in text -> Move.Tap(Regex("(\\d+) button inside ${dish.id} \"add button\"").find(text)!!.groupValues[1].toInt())
                    s.jpeg != null -> Move.TapAt(s.gx(dish.right - 150), s.gy(dish.bottom - 70))
                    else -> Move.Tap(dish.id)
                },
            )
        }

        private companion object {
            const val PART = "\"add button\""
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        fun text(key: String) = intent.getStringExtra(key).orEmpty()
        val cart = text("cart")
        val brain = Brain(text("app"), text("query"), text("want").split('|'), intent.getIntExtra("thinks", 1000).toLong())
        val service = SpaceJumpService.instance
        val phone = service?.let { SpaceJumpService::class.java.getDeclaredField("phone").apply { isAccessible = true }.get(it) as? AccessibilityPhone }
        if (phone == null) {
            Log.i(TAG, "END no session")
            return
        }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope.launch {
            val end = CompletableDeferred<String>()
            val began = SystemClock.elapsedRealtime()
            val buyer = Buyer(ids = cart == "ids")
            val pilot = Pilot(
                phone, if (cart.isEmpty()) brain else buyer, scope,
                onStatus = { if (it.phase == Phase.DONE || it.phase == Phase.ERROR) end.complete(it.detail) },
                log = { Log.i(TAG, it) }, selfPkg = context.packageName,
            )
            pilot.onHeard(if (cart.isEmpty()) "Search ${brain.app} for ${brain.query} and play the newest one there" else "Pick one here and add it to the cart", final = true)
            val how = withTimeoutOrNull(60_000) { end.await() } ?: "no end in a minute"
            Log.i(TAG, "END ${if (how == "Done") "ok" else "failed"} after ${SystemClock.elapsedRealtime() - began} ms, asked ${brain.asked + buyer.asked} times: $how")
            pilot.shutdown()
            scope.cancel()
        }
    }

    private companion object {
        const val TAG = "LandCheck"
        /** A page with this many things has more on it than its bars, so what's missing may be further down. */
        const val FULL = 12
    }
}
