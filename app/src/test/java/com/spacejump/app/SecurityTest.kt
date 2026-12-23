package com.spacejump.app

import com.spacejump.app.phone.PayScreen
import com.spacejump.app.stt.core.ModelCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks from the security review: what's saved about a payment screen, and model downloads. */
class SecurityTest {

    private fun item(text: String, top: Float = 0.5f, tappable: Boolean = false) =
        PayScreen.Item(text, top, tappable, editable = false)

    @Test fun aChatMessageWithAPinIsNeverKeptAsEvidence() {
        val hit = PayScreen.byScreen(null, emptyList(), listOf(item("Ravi: my upi pin is 4821 dont tell anyone")))
        assertNotNull(hit)
        assertEquals("upi pin", hit!!.evidence)
        assertFalse(hit.evidence.contains("4821"))
        assertFalse(hit.evidence.contains("Ravi", ignoreCase = true))
    }

    @Test fun aPaymentTitleKeepsOnlyItsFixedPhrase() {
        val hit = PayScreen.byScreen("Send money to Ravi Kumar", emptyList(), emptyList())
        assertNotNull(hit)
        assertEquals("send money", hit!!.evidence)
    }

    @Test fun aTitleBarWithAnAmountKeepsOnlyItsFixedPhrase() {
        val hit = PayScreen.byScreen(null, emptyList(), listOf(item("Payment of 2,500 to Asha", top = 0.05f)))
        assertNotNull(hit)
        assertEquals("payment", hit!!.evidence)
    }

    @Test fun theLongestMatchingTitleIsNamed() {
        assertEquals("payment methods", PayScreen.byScreen("Payment methods", emptyList(), emptyList())!!.evidence)
    }

    @Test fun everyDownloadedModelFileHasAChecksum() {
        val hex = Regex("^[0-9a-f]{64}$")
        for (entry in ModelCatalog.all + ModelCatalog.VAD) {
            for ((file, _) in entry.files) {
                val want = entry.sha256[entry.local(file)]
                assertNotNull("${entry.id}/$file has no checksum", want)
                assertTrue("${entry.id}/$file checksum isn't SHA-256", hex.matches(want!!))
            }
            assertTrue("${entry.id} isn't fetched over https", entry.base.startsWith("https://"))
        }
    }
}
