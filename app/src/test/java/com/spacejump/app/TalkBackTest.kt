package com.spacejump.app

import com.spacejump.app.agent.AgentStatus
import com.spacejump.app.agent.Approval
import com.spacejump.app.agent.Phase
import com.spacejump.app.agent.Risk
import com.spacejump.app.agent.StepProgress
import com.spacejump.app.service.SessionNotice
import com.spacejump.app.service.SessionNotice.Button
import com.spacejump.app.service.StepReader
import com.spacejump.app.speech.ReaderEcho
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** GitHub issue 9: what TalkBack users hear and can press, and that nothing can say yes for them. */
class TalkBackTest {
    private val step = AgentStatus(Phase.ACTING, "Opening Swiggy", progress = StepProgress(1, 4, "Searching for biryani"))
    private val send = Approval(Risk.SEND, target = "Send", to = "Team group", app = "WhatsApp", body = "On my way")

    // ---- the notification ----

    @Test fun noticeShowsTheStepWithStopAndMute() {
        val n = SessionNotice.of(step, muted = false)
        assertEquals("Opening Swiggy", n.title)
        assertEquals("Step 2 of 4 \u00B7 Searching for biryani", n.text)
        assertEquals(listOf(Button.STOP, Button.MUTE), n.buttons)
    }

    @Test fun mutedNoticeOffersUnmute() {
        val n = SessionNotice.of(AgentStatus.listening, muted = true)
        assertEquals("Muted", n.title)
        assertEquals(listOf(Button.STOP, Button.UNMUTE), n.buttons)
    }

    @Test fun askingNoticeHasOnlyNoAndStop() {
        val asking = AgentStatus(Phase.CONFIRMING, send.title, approval = send)
        val n = SessionNotice.of(asking, muted = false)
        assertEquals("Send this message?", n.title)
        assertTrue(n.text.contains("Team group") && n.text.contains("On my way"))
        assertEquals(listOf(Button.NO, Button.STOP), n.buttons)
    }

    @Test fun countdownNoticeHasCancel() {
        val n = SessionNotice.of(AgentStatus(Phase.CONFIRMING, "Confirming", "Send to Team group", countdown = 2), muted = false)
        assertEquals(listOf(Button.CANCEL, Button.STOP), n.buttons)
    }

    @Test fun noNotificationButtonCanEverSayYes() {
        // The only buttons that exist stop, cancel, say no or mute.
        assertEquals(setOf("Stop", "Mute", "Unmute", "No", "Cancel"), Button.values().map { it.label }.toSet())
        val all = listOf(
            step, AgentStatus.listening, AgentStatus(Phase.CONFIRMING, send.title, approval = send),
            AgentStatus(Phase.DONE, "Your turn", "Pick the size", canResume = true),
            AgentStatus(Phase.CONFIRMING, "Confirming", "Send", countdown = 3),
        )
        for (status in all) for (muted in listOf(false, true)) {
            val labels = SessionNotice.of(status, muted).buttons.map { it.label }
            assertFalse(labels.any { it in setOf("Send", "Yes", "Call", "Post", "Carry on", "Pay") })
        }
    }

    // ---- reading steps out ----

    @Test fun eachNewStepIsReadOnce() {
        val r = StepReader()
        assertEquals("Opening Swiggy. Step 2 of 4.", r.onStatus(step, speaking = null, justSaid = null))
        assertNull(r.onStatus(step, speaking = null, justSaid = null))
        val next = AgentStatus(Phase.ACTING, "Typing biryani", progress = StepProgress(2, 4, "Search"))
        assertEquals("Typing biryani. Step 3 of 4.", r.onStatus(next, speaking = null, justSaid = null))
    }

    @Test fun neverReadsOverSpaceJumpsOwnVoice() {
        val r = StepReader()
        assertNull(r.onStatus(step, speaking = "On it.", justSaid = "On it."))
        assertEquals("Opening Swiggy. Step 2 of 4.", r.onQuiet(justSaid = "On it."))
        assertNull(r.onQuiet(justSaid = null))
    }

    @Test fun aStepThatEndedWhileSpaceJumpTalkedIsNotReadLate() {
        val r = StepReader()
        assertNull(r.onStatus(step, speaking = "On it.", justSaid = null))
        assertNull(r.onStatus(AgentStatus.listening, speaking = "Done.", justSaid = null))
        assertNull(r.onQuiet(justSaid = "Done."))
    }

    @Test fun skipsWhatSpaceJumpJustSaid() {
        val r = StepReader()
        val plain = AgentStatus(Phase.ACTING, "Opening Swiggy")
        assertNull(r.onStatus(plain, speaking = null, justSaid = "Opening Swiggy."))
    }

    @Test fun questionsAnswersAndListeningAreLeftToSpaceJumpsVoice() {
        assertNull(StepReader.lineFor(AgentStatus.listening))
        assertNull(StepReader.lineFor(AgentStatus(Phase.THINKING, "Thinking")))
        assertNull(StepReader.lineFor(AgentStatus(Phase.CONFIRMING, send.title, approval = send)))
        assertNull(StepReader.lineFor(AgentStatus(Phase.ACTING, "Answer", "It's 30 degrees")))
        assertNull(StepReader.lineFor(AgentStatus(Phase.DONE, "Done", "Opened Swiggy")))
    }

    // ---- the mic and TalkBack's voice ----

    @Test fun micDropsWhatTalkBackJustRead() {
        val echo = ReaderEcho(windowMs = 5_000)
        echo.readOut("Opening Swiggy. Step 2 of 4.", now = 1_000)
        assertTrue(echo.isEcho("opening swiggy step 2", now = 2_000))
        assertFalse(echo.isEcho("order chicken biryani", now = 2_000))
        assertFalse(echo.isEcho("opening swiggy step 2", now = 6_500))
    }

    @Test fun withoutTalkBackNothingIsDropped() {
        val echo = ReaderEcho()
        assertFalse(echo.isEcho("open swiggy", now = 0))
        assertFalse(echo.isEcho("open swiggy", now = 10_000))
    }
}
