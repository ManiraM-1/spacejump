package com.spacejump.app

import com.spacejump.app.phone.FinanceApps
import com.spacejump.app.phone.PayScreen
import com.spacejump.app.phone.PaymentPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Payment screens inside any app, and money apps that don't register for UPI links. */
class PayScreenTest {

    @Test fun npciPinPadInAnyAppIsCaught() {
        assertNotNull(PayScreen.byClass("org.npci.upi.security.pinactivitycomponent.GetCredential"))
        assertNotNull(PayScreen.byClass("com.example.shop.npci.PinActivity"))
    }

    @Test fun paymentClassNamesAreCaught() {
        assertNotNull(PayScreen.byClass("com.whatsapp.payments.ui.PaymentsSettingsActivity"))
        assertNotNull(PayScreen.byClass("com.whatsapp.payments.ui.IndiaUpiPinPrimerFullSheetActivity"))
        assertNotNull(PayScreen.byClass("in.amazon.mShop.wallet.WalletHomeActivity"))
        assertNotNull(PayScreen.byClass("com.example.app.PaymentActivity"))
        assertNotNull(PayScreen.byClass("com.example.app.TransactionPinActivity"))
    }

    @Test fun ordinaryScreensAreLeftAlone() {
        assertNull(PayScreen.byClass(null))
        assertNull(PayScreen.byClass("com.whatsapp.home.ui.HomeActivity"))
        assertNull(PayScreen.byClass("com.whatsapp.Conversation"))
        assertNull(PayScreen.byClass("android.widget.FrameLayout"))
        assertNull(PayScreen.byClass("androidx.appcompat.app.AlertDialog"))
        assertNull(PayScreen.byClass("com.example.DisplaySettingsActivity"))
    }

    @Test fun upiPinTextIsCaughtAtAnyLength() {
        assertNotNull(PayScreen.byText(listOf("Enter UPI PIN")))
        assertNotNull(PayScreen.byText(listOf("ENTER 6-DIGIT UPI PIN to pay ₹250.00 to a shop from your bank account ending 1234")))
        assertNotNull(PayScreen.byText(listOf("Enter MPIN")))
        assertNotNull(PayScreen.byText(listOf("యూపీఐ పిన్ నమోదు చేయండి")))
        assertNotNull(PayScreen.byText(listOf("Write down your secret recovery phrase")))
    }

    @Test fun walletAndPaymentLabelsAreCaught() {
        // WhatsApp Pay, Amazon Pay inside Amazon, a crypto exchange.
        assertNotNull(PayScreen.byText(listOf("Chats", "Send payment")))
        assertNotNull(PayScreen.byText(listOf("Payment methods")))
        assertNotNull(PayScreen.byText(listOf("Amazon Pay balance", "₹0")))
        assertNotNull(PayScreen.byText(listOf("Scan any QR")))
        assertNotNull(PayScreen.byText(listOf("Add money")))
        assertNotNull(PayScreen.byText(listOf("Buy Crypto")))
        assertNotNull(PayScreen.byText(listOf("Check balance")))
    }

    @Test fun chatsAndCartsDoNotTurnItOff() {
        assertNull(PayScreen.byText(listOf("Hi", "Can you send money to my bank account by tonight? I need it for the fees")))
        assertNull(PayScreen.byText(listOf("Chats", "Updates", "Communities", "Calls", "Payments")))
        // A cart is left to the session's own stop, which hands back before paying.
        assertNull(PayScreen.byText(listOf("Proceed to Pay", "Checkout", "Place order")))
        assertNull(PayScreen.byText(emptyList()))
    }

    @Test fun moneyAppNamesAreProtected() {
        listOf("Amazon Pay", "Google Pay", "PayZapp", "HDFC Bank", "Kotak Bank",
            "Trust Wallet", "CoinDCX", "Binance", "Bitcoin Wallet", "BHIM", "Zerodha Kite trading").forEach {
            assertTrue(it, FinanceApps.looksFinancial(it))
        }
    }

    @Test fun ordinaryAppNamesAreNot() {
        listOf("WhatsApp", "Amazon Shopping", "Swiggy", "Display", "Spotify", "Instagram", "YouTube",
            "Settings", "Camera", "SpaceJump", null, "").forEach {
            assertFalse(it.toString(), FinanceApps.looksFinancial(it))
        }
    }

    @Test fun knownMoneyAppsAreProtectedEvenWithoutUpi() {
        val policy = PaymentPolicy(emptySet())
        assertTrue(policy.protects("com.binance.dev"))
        assertTrue(policy.protects("com.coinbase.android"))
        assertTrue(policy.protects("com.zerodha.kite3"))
        assertFalse(policy.protects("com.whatsapp"))
    }

    @Test fun learnedAppStaysProtectedWithEverythingElse() {
        val policy = PaymentPolicy(setOf("com.phonepe.app"), setOf("example.bank")).with("example.wallet")
        assertTrue(policy.protects("example.wallet"))
        assertTrue(policy.protects("com.phonepe.app"))
        assertTrue(policy.protects("example.bank"))
        assertTrue(policy.protects("com.google.android.apps.nbu.paisa.user"))
    }
}
