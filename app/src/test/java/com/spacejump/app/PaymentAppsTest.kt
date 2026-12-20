package com.spacejump.app

import com.spacejump.app.agent.PaymentApps
import com.spacejump.app.agent.Pilot
import com.spacejump.app.model.Element
import com.spacejump.app.model.Move
import com.spacejump.app.model.PlanRequest
import com.spacejump.app.model.Planner
import com.spacejump.app.model.Screen
import com.spacejump.app.phone.PhoneControl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import com.spacejump.app.agent.PaymentApps.Watch.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spotting payment and bank apps, and when to offer the switch-off. */
class PaymentAppsTest {
    private val self = "com.spacejump.app"
    private val gpay = "com.google.android.apps.nbu.paisa.user"
    private val t = 1_000_000L

    @Test fun paymentAndBankAppsAreSpotted() {
        assertTrue(PaymentApps.isPaymentApp(gpay))
        assertTrue(PaymentApps.isPaymentApp("com.phonepe.app"))
        assertTrue(PaymentApps.isPaymentApp("in.org.npci.upiapp"))
        assertTrue(PaymentApps.isPaymentApp("com.example.citybank.mobile"))
        assertFalse(PaymentApps.isPaymentApp("com.google.android.youtube"))
        assertFalse(PaymentApps.isPaymentApp("com.whatsapp"))
        assertFalse(PaymentApps.isPaymentApp("com.example.calc"))
        assertFalse(PaymentApps.isPaymentApp("com.example.cupid"))
    }

    @Test fun theOfferShowsOncePerVisit() {
        val w = PaymentApps.Watch()
        assertEquals(Action.Offer(gpay, stopTask = false), w.onFront(gpay, self, taskRunning = false, sinceOwnMove = 60_000, now = t))
        assertNull(w.onFront(gpay, self, taskRunning = false, sinceOwnMove = 60_000, now = t))
        assertNull(w.onFront("com.android.systemui", self, taskRunning = false, sinceOwnMove = 60_000, now = t))
        assertNull(w.onFront(gpay, self, taskRunning = false, sinceOwnMove = 60_000, now = t))
        assertNull(w.onFront("com.google.android.inputmethod.latin", self, taskRunning = false, sinceOwnMove = 60_000, now = t))
        assertNull(w.onFront(gpay, self, taskRunning = false, sinceOwnMove = 60_000, now = t))
        assertNull(w.onFront("com.google.android.youtube", self, taskRunning = false, sinceOwnMove = 60_000, now = t))
        // Back within a minute: not offered again.
        assertNull(w.onFront(gpay, self, taskRunning = false, sinceOwnMove = 60_000, now = t + 10_000))
        assertNull(w.onFront("com.google.android.youtube", self, taskRunning = false, sinceOwnMove = 60_000, now = t + 20_000))
        assertEquals(Action.Offer(gpay, stopTask = false), w.onFront(gpay, self, taskRunning = false, sinceOwnMove = 60_000, now = t + 90_000))
    }

    @Test fun aRunningTaskStopsOnlyWhenTheUserOpenedTheApp() {
        assertEquals(Action.Offer(gpay, stopTask = true), PaymentApps.Watch().onFront(gpay, self, taskRunning = true, sinceOwnMove = 20_000, now = t))
        // SpaceJump opened it for a payment the user asked for: that goes on as before.
        assertEquals(Action.Offer(gpay, stopTask = false), PaymentApps.Watch().onFront(gpay, self, taskRunning = true, sinceOwnMove = 800, now = t))
    }

    @Test fun otherAppsNeverTriggerIt() {
        val w = PaymentApps.Watch()
        assertNull(w.onFront(self, self, taskRunning = true, sinceOwnMove = 0, now = t))
        assertNull(w.onFront("com.google.android.youtube", self, taskRunning = true, sinceOwnMove = 20_000, now = t))
        assertNull(w.onFront("", self, taskRunning = true, sinceOwnMove = 20_000, now = t))
    }

    @Test fun aRunningTaskStopsAndSaysWhy() = runBlocking {
        val spoken = mutableListOf<String>()
        val slow = object : Planner {
            override val name = "slow"
            override suspend fun plan(request: PlanRequest, onMove: suspend (Move) -> Unit) {
                delay(5_000)
                onMove(Move.Finish("late"))
            }
        }
        val phone = object : PhoneControl {
            override suspend fun capture(includeImage: Boolean): Screen {
                val els = (1..15).map { Element(it, "text", "Line $it", "", 0, it * 100, 1000, it * 100 + 90, editable = false, toggle = false) }
                return Screen(1000, 2000, els, "Notes", "com.example.notes", keyboard = false, jpeg = null, takenAt = System.nanoTime())
            }
            override suspend fun perform(move: Move, screen: Screen) = Unit
            override suspend fun fingerprint(): Int = 1
            override suspend fun waitQuiet() = Unit
        }
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val pilot = Pilot(phone, slow, scope, {}, {}, self, clock = { System.nanoTime() / 1_000_000 }, speak = { spoken.add(it) })
        try {
            pilot.stopBecause("Payment app", "A payment app opened, so I stopped.")
            assertTrue(spoken.isEmpty())
            pilot.onHeard("tell me what is written on this screen please", final = true)
            repeat(100) { if (!pilot.busy) delay(10) }
            assertTrue(pilot.busy)
            pilot.stopBecause("Payment app", "A payment app opened, so I stopped.")
            assertFalse(pilot.busy)
            assertTrue(spoken.contains("A payment app opened, so I stopped."))
        } finally {
            pilot.shutdown()
            scope.cancel()
        }
    }
}
