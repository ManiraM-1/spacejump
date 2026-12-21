package com.spacejump.app

import com.spacejump.app.agent.Guard
import com.spacejump.app.model.Element
import com.spacejump.app.model.Move
import com.spacejump.app.model.Screen
import com.spacejump.app.phone.PaymentPolicy
import org.junit.Assert.*
import org.junit.Test

class PaymentPolicyTest {
    private val policy = PaymentPolicy(setOf("example.newprovider"))
    private fun screen(label: String) = Screen(100, 100, listOf(
        Element(1, "button", label, "", 0, 0, 50, 50, false, false),
        Element(2, "button", "Maps", "", 51, 51, 100, 100, false, false)
    ), "Launcher", "home", false, null, 1)

    @Test fun protectedApps() {
        for (pkg in listOf("com.google.android.apps.nbu.paisa.user", "com.phonepe.app",
            "net.one97.paytm", "in.org.npci.upiapp", "example.newprovider")) {
            assertFalse(policy.permits(pkg, listOf("home")))
            assertFalse(policy.permits("home", listOf("home", pkg)))
        }
    }

    @Test fun additionalFinanceApp() {
        val custom = PaymentPolicy(setOf("example.upi"), setOf("example.bank"))
        assertTrue(custom.protects("example.bank"))
        assertTrue(custom.protects("example.upi"))
        assertTrue(custom.protects("com.google.android.apps.nbu.paisa.user"))
        assertFalse(custom.protects(null))
        assertFalse(custom.permits("home", listOf("home", "example.bank")))
        assertFalse(policy.protects("example.bank"))
    }

    @Test fun unknownWindows() {
        assertFalse(policy.permits(null, listOf("home")))
        assertFalse(policy.permits("home", listOf(null)))
        assertFalse(policy.permits("home", emptyList()))
        assertTrue(policy.permits("home", listOf("home", "maps")))
    }

    @Test fun unrelatedLauncherTap() {
        val home = screen("Google Pay")
        assertFalse(Guard.paymentScreen(home.elements))
        assertFalse(Guard.paymentAction(Move.Tap(2), home))
        assertTrue(Guard.paymentAction(Move.Tap(1), home))
        assertTrue(Guard.paymentAction(Move.TapAt(250, 250), home))
    }

    @Test fun merchantCheckout() {
        for (label in listOf("Pay now", "Enter UPI PIN", "Select payment method", "Checkout")) {
            assertTrue(Guard.paymentScreen(screen(label).elements))
            assertTrue(Guard.paymentAction(Move.Type("123"), screen(label)))
        }
        assertTrue(Guard.paymentAction(Move.Type("x", true), screen("Send money")))
    }
}
