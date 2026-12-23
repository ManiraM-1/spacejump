package com.spacejump.app.phone

import com.spacejump.app.agent.Words

/**
 * Spots a payment, wallet, bank or UPI PIN screen inside any app, so SpaceJump can turn its own
 * access off there even when the app as a whole isn't a payment app (WhatsApp Pay, Amazon Pay
 * inside the Amazon app, and the like). It only ever adds reasons to turn off. Pure, so it can be
 * tested on a computer.
 */
object PayScreen {

    /**
     * The screen's own class name. The UPI PIN pad that most UPI apps use comes from NPCI's common
     * library (org.npci...), whatever app shows it. Payment screens of other apps usually carry
     * words like upi, payment or wallet in their class name.
     */
    fun byClass(className: String?): String? {
        val name = className?.trim().orEmpty()
        if (name.isEmpty()) return null
        if (name.startsWith("org.npci.") || name.contains(".npci.")) return "UPI PIN screen"
        // Android's own and AndroidX classes say nothing about the app's screen.
        if (name.startsWith("android.") || name.startsWith("androidx.")) return null
        val words = Words.of(name)
        return when {
            "upi" in words -> "UPI screen"
            words.any { it == "payment" || it == "payments" } -> "payment screen"
            "wallet" in words -> "wallet screen"
            "pin" in words && words.any { it == "pay" || it == "transaction" || it == "mpin" } -> "UPI PIN screen"
            else -> null
        }
    }

    /** Phrases that mean a UPI PIN or another payment secret is being asked for, at any length. */
    private val pinPhrases = listOf(
        "upi pin", "enter upi pin", "set upi pin", "mpin", "enter mpin", "transaction pin", "atm pin",
        "card pin", "enter pin to pay", "payment pin", "wallet pin", "trading pin", "seed phrase",
        "recovery phrase", "secret recovery phrase", "private key",
        "యూపీఐ పిన్", "UPI పిన్", "యూపీఐ PIN",
    ).map { Words.of(it) }

    /**
     * Labels of payment, wallet and bank screens. Matched only in short texts (buttons, titles,
     * menu items), so a chat message that mentions money doesn't turn SpaceJump off. Cart words
     * like "checkout" or "proceed to pay" are left to the voice session's own stop, which hands
     * back before paying.
     */
    private val payLabels = listOf(
        "upi id", "upi payment", "upi payments", "pay via upi", "pay using upi", "upi lite",
        "payment method", "payment methods", "select payment method", "choose payment method",
        "payment options", "confirm payment", "complete payment", "amount payable",
        "send money", "send payment", "receive money", "request money", "add money",
        "scan and pay", "scan any qr", "scan payment qr code", "pay to contacts", "pay contacts",
        "pay phone number", "bank transfer", "to bank account", "check balance", "check bank balance",
        "wallet balance", "pay balance", "amazon pay balance", "pay later", "enter cvv", "card number",
        "withdraw", "deposit", "buy crypto", "sell crypto", "spot trading", "p2p trading",
        "చెల్లింపు పద్ధతి", "చెల్లింపును నిర్ధారించండి", "కార్డ్ నంబర్", "డబ్బు పంపండి", "డబ్బులు పంపండి",
    ).map { Words.of(it) }

    /** A label longer than this is likely a message or an article, not part of the screen. */
    const val LABEL_MAX = 48

    /** What kind of payment screen the visible texts show, or null. */
    fun byText(texts: List<String>): String? {
        for (text in texts) {
            val t = text.trim()
            if (t.isEmpty()) continue
            val words = Words.of(t)
            if (pinPhrases.any { Words.containsPhrase(words, it) }) return "UPI PIN or payment secret screen"
            if (t.length <= LABEL_MAX && payLabels.any { Words.containsPhrase(words, it) }) return "payment screen"
        }
        return null
    }
}
