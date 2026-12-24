package com.spacejump.app

import com.spacejump.app.agent.AgentStatus
import com.spacejump.app.agent.AppMatch
import com.spacejump.app.agent.Approval
import com.spacejump.app.agent.Chat
import com.spacejump.app.agent.Consent
import com.spacejump.app.agent.EnglishLines
import com.spacejump.app.agent.Phase
import com.spacejump.app.agent.Pilot
import com.spacejump.app.agent.Question
import com.spacejump.app.agent.Risk
import com.spacejump.app.agent.TeluguLines
import com.spacejump.app.agent.Utterance
import com.spacejump.app.model.Brief
import com.spacejump.app.model.AnswerCheck
import com.spacejump.app.model.Element
import com.spacejump.app.model.Move
import com.spacejump.app.model.MoveCodec
import com.spacejump.app.model.PlanRequest
import com.spacejump.app.model.Planner
import com.spacejump.app.model.PlannerException
import com.spacejump.app.model.Screen
import com.spacejump.app.phone.PhoneControl
import com.spacejump.app.stt.SentenceDesk
import com.spacejump.app.stt.core.GeminiEar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sending a WhatsApp message by voice, from the spoken command to the message going out, on a
 * make-believe WhatsApp. The answers are those of the session of Dec 24, 21:49 to 21:50, where a
 * clear "send it, bro" started a new task, eight times over. The names are made up.
 */
class WhatsAppSendTest {

    /** WhatsApp as SpaceJump sees it: a list of chats, its search, and open chats. */
    private class WhatsApp(var page: String = "home", val telugu: Boolean = false) : PhoneControl {
        val sent = mutableListOf<Pair<String, String>>()
        val searched = mutableListOf<String>()
        private var shots = 0L
        private fun el(id: Int, role: String, name: String, ref: String, top: Int, left: Int = 0, right: Int = 1000, editable: Boolean = false) =
            Element(id, role, name, ref, left, top, right, top + 90, editable, toggle = false, pkg = if (page == "home") "home" else "com.whatsapp")

        override suspend fun capture(includeImage: Boolean): Screen {
            val els = when (page) {
                "home" -> (1..6).map { el(it, "button", "App $it", "", it * 200) }
                "list" -> listOf(
                    el(1, "button", "Ask or search", "search_bar", 200), el(2, "button", "Latha", "row", 400),
                    el(3, "button", "+91 90000 00001 (You)", "row", 600), el(4, "button", "New chat", "fab", 1900),
                )
                "search" -> listOf(
                    el(1, "field", searched.lastOrNull()?.let { "Search: $it" } ?: "Search", "search_input", 100, editable = true),
                    el(2, "button", "Latha", "row", 400), el(3, "button", "+91 90000 00001 (You)", "row", 600), el(4, "button", "Back", "back", 1900),
                )
                else -> listOf(
                    el(1, "button", "Back", "whatsapp_toolbar_home", 100, right = 100),
                    el(2, "button", page + (if ("(You)" in page) " · Message yourself" else " · online"), "conversation_contact", 100, left = 120, right = 700),
                    el(3, "button", "Video call", "", 100, left = 720, right = 800), el(5, "button", "Payment", "pay", 1900, right = 100),
                    el(4, "field", "Message", "entry", 1900, left = 100, right = 800, editable = true),
                )
            }
            val pkg = if (page == "home") "home" else "com.whatsapp"
            return Screen(1000, 2000, els, if (page == "home") "Home" else "WhatsApp", pkg, keyboard = false, jpeg = null, takenAt = ++shots)
        }

        override suspend fun perform(move: Move, screen: Screen) {
            when (move) {
                is Move.Launch -> page = "list"
                Move.Back -> page = "list"
                is Move.Tap -> page = when {
                    page == "list" && move.id == 1 -> "search"
                    page in setOf("list", "search") && move.id in 2..3 -> screen.element(move.id)!!.name
                    else -> page
                }
                is Move.Type -> if (page == "search") {
                    assertFalse("search needs no Enter", move.submit)
                    searched.add(move.text)
                } else if (move.submit) sent.add(page to move.text)
                else -> Unit
            }
        }

        override suspend fun fingerprint() = capture(false).fingerprint
        override suspend fun waitQuiet() = Unit
        override suspend fun installedApps() = listOf(AppMatch.App("WhatsApp", "com.whatsapp"), AppMatch.App("Maps", "maps"))
    }

    private val own = "+91 90000 00001 (You)"
    private fun hi(self: Boolean = false, to: String = "Latha") = Move.Type("హాయ్", submit = true, sensitive = true, to = to, self = self)
    private val toLatha = "వాట్సాప్‌లో లతకి హాయ్ మెసేజ్ పంపు"
    private val toMe = "వాట్సాప్‌లో నాకు హాయ్ మెసేజ్ పంపు"

    /** The brain: [plan] makes the moves, [meaning] stands in for its reading of an answer. */
    private class Brain(val ms: Long = 60, val meaning: (List<String>) -> Consent.Meaning? = { null }, val plan: (PlanRequest) -> List<Move>) : Planner {
        override val name = "brain"
        val plans = mutableListOf<PlanRequest>()
        val answers = mutableListOf<List<String>>()
        override suspend fun plan(request: PlanRequest, onMove: suspend (Move) -> Unit) {
            val check = request.answer
            if (check != null) answers.add(check.lines) else plans.add(request)
            delay(ms)
            if (check != null) onMove(Move.Answered(meaning(check.lines) ?: throw PlannerException("no answer")))
            else plan(request).forEach { onMove(it) }
        }
    }

    private class Heard(val said: String?, val ms: Long, val means: Consent.Meaning? = null)

    private inner class Run(val phone: WhatsApp, val brain: Brain, scope: CoroutineScope, askMs: Long) {
        val logs = mutableListOf<String>()
        val spoken = mutableListOf<String>()
        val statuses = mutableListOf<AgentStatus>()
        /** What Gemini makes of each sentence it gets, in order; it runs out of time when there is none. */
        val gemini = ArrayDeque<Heard>()
        var geminiCalls = 0
        private val line = Mutex()
        val pilot = Pilot(
            phone, brain, scope, onStatus = { statuses.add(it) }, log = { logs.add(it) }, selfPkg = "com.spacejump.app",
            clock = { System.nanoTime() / 1_000_000 }, speak = { spoken.add(it) }, askTimeoutMs = askMs,
        )
        private var current: Heard? = null
        val desk = SentenceDesk(
            hear = { _, _, _, _ ->
                val h = current!!
                if (h.said == null) GeminiEar.Result.Failed("no answer within ${h.ms} ms", GeminiEar.Trouble.SLOW)
                else GeminiEar.Result.Heard(h.said, true, h.ms, 0, h.means)
            },
            background = { work ->
                scope.launch {
                    line.withLock {
                        geminiCalls++
                        val h = gemini.removeFirstOrNull() ?: Heard(null, 5000)
                        delay(h.ms)
                        current = h
                        work()
                    }
                }
            },
            main = { it() }, clock = { System.nanoTime() / 1_000_000 }, apps = { emptyList() }, muted = { false },
            soundsLikeMe = { _, _ -> false }, ownVoice = { _, _ -> false },
            onWaiting = { id, lines, may -> pilot.onGuess(id, lines, may) }, onUnheard = { pilot.onUnheard(it) },
            onFinal = { text, others, ear -> pilot.onHeard(text, final = true, alsoHeard = others, ear = ear) },
            onNote = { logs.add(it) }, question = { pilot.question },
        )

        /** One spoken sentence, as the phone's two models wrote it. */
        fun say(picked: String, other: String? = null, over: String? = null) = desk.sentence(FloatArray(16_000), picked, other, other, picked, over)
        val asking get() = pilot.question != null
        val asks get() = logs.count { it.startsWith("Asking:") }
    }

    private fun run(brain: Brain, phone: WhatsApp = WhatsApp(), askMs: Long = 8000, body: suspend Run.() -> Unit) = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val r = Run(phone, brain, scope, askMs)
        try {
            r.body()
        } catch (e: AssertionError) {
            throw AssertionError("${e.message}\n" + r.logs.joinToString("\n"), e)
        } finally {
            r.pilot.shutdown()
            scope.cancel()
        }
    }

    private suspend fun until(what: String, ms: Long = 7000, test: () -> Boolean) {
        val end = System.nanoTime() / 1_000_000 + ms
        while (System.nanoTime() / 1_000_000 < end) {
            if (test()) return
            delay(5)
        }
        throw AssertionError("never happened: $what")
    }

    /** Opens the chat the user asked for and asks there, as a good brain does. */
    private fun sends(meaning: (List<String>) -> Consent.Meaning? = { null }) = Brain(meaning = meaning) { r ->
        when {
            r.history.any { it.first is Move.Type && it.second.startsWith("ok") } -> listOf(Move.Finish("హాయ్ పంపాను"))
            r.screen.pkg == "home" -> listOf(Move.Launch("WhatsApp"))
            r.screen.elements.none { it.ref == "entry" } -> listOf(Move.Tap(2))
            else -> listOf(hi())
        }
    }

    private suspend fun Run.commandTo(text: String) {
        pilot.onTyped(text)
        until("it asks") { asking }
    }

    // ---- What the card says always works, at once ----

    @Test fun theWordsOnTheCardAndNaturalYesesSendAtOnceWithoutAnyAi() {
        for (yes in listOf("పంపు", "పంపు బ్రో", "పంపబ్రో", "పంపండి", "అవును పంపు", "అవును చెయ్యి", "అవును", "avunu pampu")) run(sends()) {
            commandTo(toLatha)
            val before = System.nanoTime()
            say(yes, "Come to grow.")
            until("$yes sends") { phone.sent.isNotEmpty() }
            val took = (System.nanoTime() - before) / 1_000_000
            assertEquals(listOf("Latha" to "హాయ్"), phone.sent)
            assertEquals("no AI for $yes", 0, brain.answers.size + geminiCalls)
            assertTrue("$yes took $took ms", took < 400)
        }
    }

    @Test fun theOtherModelsLineCountsWhenItIsTheCardsWord() = run(sends()) {
        commandTo(toLatha)
        say("Come to grow.", "పంపబ్రో")
        until("sent") { phone.sent.isNotEmpty() }
        assertEquals(0, brain.answers.size + geminiCalls)
    }

    @Test fun theEnglishCardTakesItsOwnWordToo() = run(sends()) {
        commandTo("Send hi to Latha on WhatsApp")
        assertEquals("Should I send “హాయ్” to Latha?", spoken.last())
        assertEquals("Send", statuses.last().approval!!.yesLabel)
        say("Send bro.")
        until("sent") { phone.sent.isNotEmpty() }
        assertEquals(0, brain.answers.size + geminiCalls)
    }

    @Test fun everyCardUnderstandsItsButtonsInBothLanguages() {
        for (lines in listOf(EnglishLines, TeluguLines)) for (risk in Risk.values()) {
            val a = Approval(risk, "x", "Latha", "WhatsApp", if (risk == Risk.SEND) "x" else null, lines = lines)
            val q = Question(a.question, a.summary, a.yesLabel, lines.noLabel)
            assertEquals("$risk ${a.yesLabel}", Consent.Answer.YES, q.settles(a.yesLabel))
            assertEquals(Consent.Answer.NO, q.settles(lines.noLabel))
            assertNull("the question itself is no answer: ${a.question}", q.settles(a.question))
        }
    }

    @Test fun aRefusalThatSoundsLikeTheButtonIsNeverAYes() {
        val q = Question("", "", TeluguLines.yesLabel(Risk.SEND), TeluguLines.noLabel)
        for (no in listOf("పంపకు", "పంపకు బ్రో", "పంపొద్దు", "పంపవద్దు", "పంపొద్దు బ్రో", "పంపలేదు", "పంపాలా", "వద్దు పంపకు", "పంపు వద్దు", "పంపడం వద్దు", "don't send", "not send")) {
            assertTrue(no, q.settles(no) != Consent.Answer.YES)
        }
    }

    // ---- Answers the phone wrote down badly ----

    private val yesInAnyWords = { lines: List<String> -> if (lines.any { it in setOf("పంపుగ్రో", "వెల్లు", "go do it right") }) Consent.Meaning.YES else Consent.Meaning.UNCLEAR }

    @Test fun aBadlyWrittenYesIsUnderstoodEvenWhenGeminiIsTooSlow() = run(sends(yesInAnyWords)) {
        commandTo(toLatha)
        val before = System.nanoTime()
        say("పంపుగ్రో", "Omko Gro,")
        until("sent") { phone.sent.isNotEmpty() }
        assertTrue("without waiting for Gemini's 5 seconds", (System.nanoTime() - before) / 1_000_000 < 2600)
        assertEquals(1, brain.answers.size)
        delay(3200)
        assertEquals("Gemini's late words start nothing", 1, phone.sent.size)
        assertEquals("one question, no new task", 1, asks)
    }

    @Test fun geminiHearsTheAnswerAsAnAnswer() = run(sends()) {
        commandTo(toLatha)
        gemini.add(Heard("go do it right", 150, Consent.Meaning.YES))
        say("Go to eat right", "గో టు")
        until("sent") { phone.sent.isNotEmpty() }
        assertEquals(1, asks)
    }

    @Test fun nonsenseSendsNothingStartsNothingAndTheQuestionStays() = run(sends { Consent.Meaning.UNCLEAR }) {
        commandTo(toLatha)
        val plans = brain.plans.size
        for ((picked, other) in listOf("Bumble," to "అంత", "ఆలలు" to "Oh la la", "Umbrella" to "వంద")) {
            gemini.add(Heard(null, 200))
            say(picked, other)
            delay(400)
            assertTrue("still asking", asking)
        }
        assertTrue(phone.sent.isEmpty())
        assertEquals("no new task", plans, brain.plans.size)
        assertEquals("asked once", 1, asks)
        assertEquals("told once how to answer", 1, spoken.count { "అర్థం కాలేదు" in it })
        say("పంపు")
        until("sent") { phone.sent.isNotEmpty() }
    }

    @Test fun withNoAiAtAllTheCardStillWorks() = run(sends()) {
        commandTo(toLatha)
        gemini.add(Heard(null, 50))
        say("వెల్లు", "Beloo!")
        until("told") { spoken.any { "అర్థం కాలేదు" in it } }
        assertTrue(phone.sent.isEmpty() && asking)
        pilot.approve()
        until("sent") { phone.sent.isNotEmpty() }
    }

    @Test fun noAndSilenceSendNothing() {
        for (no in listOf("వద్దు", "వదుో", "పంపకు", "no")) run(sends()) {
            commandTo(toLatha)
            say(no, "What do")
            until("dropped") { !asking && !pilot.busy }
            assertTrue(phone.sent.isEmpty())
            assertEquals(0, brain.answers.size + geminiCalls)
        }
        run(sends { Consent.Meaning.NO }) {
            commandTo(toLatha)
            say("పంపొద్దు బ్రో", "Ponder bro")
            until("dropped") { !asking && !pilot.busy }
            assertTrue(phone.sent.isEmpty())
        }
        run(sends(), askMs = 300) {
            commandTo(toLatha)
            until("time runs out") { !asking && !pilot.busy }
            assertTrue(phone.sent.isEmpty())
        }
    }

    @Test fun anAnswerSaidInTimeCountsThoughItsMeaningComesLater() = run(sends(yesInAnyWords), askMs = 500) {
        commandTo(toLatha)
        delay(350)
        gemini.add(Heard("వెళ్లు", 700, Consent.Meaning.YES))
        say("వెల్లు", "Beloo!")
        until("sent") { phone.sent.isNotEmpty() }
    }

    // ---- The right person ----

    /** A brain that got it wrong as in the log: another person's chat is open and it wants to send there. */
    private fun mistaken(self: Boolean) = Brain { r ->
        when {
            r.history.any { it.first is Move.Type && it.second.startsWith("ok") } -> listOf(Move.Finish(""))
            r.history.lastOrNull()?.second?.contains("their own chat") == true -> listOf(Move.Back)
            r.screen.elements.any { it.ref == "row" } -> listOf(Move.Tap(3))
            else -> listOf(hi(self = self || "(You)" in r.screen.elements[1].name))
        }
    }

    @Test fun aMessageToMyselfIsNeverOfferedInAnotherChat() {
        for (self in listOf(true, false)) run(mistaken(self), WhatsApp(page = "Latha")) {
            commandTo(toMe)
            assertEquals("మీ సొంత చాట్ కి “హాయ్” అని పంపాలా, వద్దా?", spoken.last())
            assertEquals("Latha's chat was never offered", 1, asks)
            say("పంపు")
            until("sent") { phone.sent.isNotEmpty() }
            assertEquals(listOf(own to "హాయ్"), phone.sent)
        }
    }

    @Test fun aComplaintCorrectsTheSameTask() {
        val brain = Brain(meaning = { Consent.Meaning.CHANGE }) { r ->
            val toSelf = "నాకు" in r.goal
            when {
                r.history.any { it.first is Move.Type && it.second.startsWith("ok") } -> listOf(Move.Finish(""))
                r.screen.elements.any { it.ref == "row" } -> listOf(Move.Tap(if (toSelf) 3 else 2))
                toSelf && "Latha" in r.screen.elements[1].name -> listOf(Move.Back)
                else -> listOf(hi(self = toSelf))
            }
        }
        run(brain, WhatsApp(page = "Latha")) {
            commandTo(toLatha)
            assertEquals("Latha కి “హాయ్” అని పంపాలా, వద్దా?", spoken.last())
            gemini.add(Heard(null, 300))
            say("ఎవరికి పంపమని చెప్పా నేను నాకు పంపమని చెప్పా", null)
            until("asks for the own chat") { asks == 2 && asking }
            assertEquals("మీ సొంత చాట్ కి “హాయ్” అని పంపాలా, వద్దా?", spoken.last())
            assertTrue("the brain knows it was corrected", this.brain.plans.last().history.any { "corrected" in it.second })
            say("పంపబ్రో")
            until("sent") { phone.sent.isNotEmpty() }
            assertEquals(listOf(own to "హాయ్"), phone.sent)
        }
    }

    @Test fun aNameTheUserDidntSayIsCheckedByNameOnlyWhenTheBrainInsists() = run(
        Brain { r -> if (r.history.any { it.first is Move.Type && it.second.startsWith("ok") }) listOf(Move.Finish("")) else listOf(hi()) }, WhatsApp(page = "Latha"),
    ) {
        commandTo("వాట్సాప్‌లో మా అక్కకి హాయ్ పంపు")
        assertTrue(spoken.last(), "Latha" in spoken.last() && "వినిపించలేదు" in spoken.last())
        assertTrue(brain.plans[1].history.any { "didn't say" in it.second })
    }

    @Test fun namesMatchBySoundInAnyWording() {
        for ((title, said) in listOf("Latha" to toLatha, "Latha" to "message latha", "Ravi Kumar" to "రవికి హాయ్ చెప్పు", "Ravi" to "Ravi tho", "Suresh Anna" to "సురేష్‌తో మాట్లాడాలి")) {
            assertTrue("$title in $said", Chat.named(title, said))
        }
        for ((title, said) in listOf("Latha" to toMe, "Latha" to "send hi to myself", "Ravi" to "send hi to me on whatsapp", "Suresh" to toLatha)) {
            assertFalse("$title in $said", Chat.named(title, said))
        }
    }

    // ---- Search is not sending ----

    @Test fun searchingForAChatIsNotAskedAbout() {
        val brain = Brain { r ->
            when {
                r.history.any { it.second.startsWith("ok") && (it.first as? Move.Type)?.sensitive == true } -> listOf(Move.Finish(""))
                r.screen.elements.any { it.ref == "search_bar" } -> listOf(Move.Tap(1), Move.Type("You", submit = true))
                r.screen.elements.any { it.ref == "search_input" } -> listOf(Move.Tap(3))
                else -> listOf(hi(self = true))
            }
        }
        run(brain, WhatsApp(page = "list")) {
            commandTo(toMe)
            assertEquals(listOf("You"), phone.searched)
            assertEquals("only the message is asked about", 1, asks)
            assertTrue(phone.sent.isEmpty())
        }
    }

    @Test fun wordsForASearchNeverGoOutAsAMessage() = run(Brain { listOf(Move.Type("నాకే", submit = true)) }, WhatsApp(page = "Latha")) {
        pilot.onTyped(toMe)
        until("it stops and says what is missing") { statuses.lastOrNull()?.canResume == true }
        assertEquals(0, asks)
        assertTrue(phone.sent.isEmpty())
        assertTrue(spoken.last(), "ఎవరికో" in spoken.last())
        assertTrue("it doesn't go on by itself", !pilot.busy)
    }

    // ---- No loops ----

    @Test fun theSameQuestionAgainAndAgainEndsWithOneLine() {
        val brain = Brain(meaning = { Consent.Meaning.CHANGE }) { r -> listOf(Move.Type("మాట ${r.goal.lines().size}", submit = true, sensitive = true, to = "Latha")) }
        run(brain, WhatsApp(page = "Latha")) {
            commandTo(toLatha)
            repeat(3) { n ->
                gemini.add(Heard(null, 100))
                say("అది కాదు $n లతకి వేరేది", "Adi")
                until("moves on") { asks == n + 2 || statuses.last().canResume }
            }
            until("stops") { statuses.last().canResume }
            assertEquals(Pilot.MAX_ASKS, asks)
            assertTrue(phone.sent.isEmpty())
            assertTrue(spoken.last(), "ఎవరికో" in spoken.last())
        }
    }

    @Test fun theStepJustCorrectedIsNotAskedAgainAsItWas() = run(Brain(meaning = { Consent.Meaning.CHANGE }) { listOf(hi()) }, WhatsApp(page = "Latha")) {
        commandTo(toLatha)
        gemini.add(Heard(null, 100))
        say("లతకి కాదు బ్రో", "Lata")
        until("stops") { statuses.last().canResume }
        assertEquals(1, asks)
        assertTrue(phone.sent.isEmpty())
    }

    // ---- Its own voice ----

    @Test fun itsOwnVoiceNeverSends() {
        val question = "Latha కి “హాయ్” అని పంపాలా, వద్దా?"
        run(sends { Consent.Meaning.YES }, askMs = 20_000) {
            commandTo(toLatha)
            assertEquals(question, spoken.last())
            val words = question.split(" ")
            val pieces = words.indices.flatMap { a -> (a + 1..words.size).map { words.subList(a, it).joinToString(" ") } }
            // Every piece of the question, and the ways the speech models could write its end.
            for (piece in pieces + listOf("పంపు", "పంప", "పంపా", "పంపలా", "వద్దు", "వద్ద", "పంపబ్రో")) {
                say(piece, "Come to", over = question)
                assertTrue("“$piece” left the question open", asking)
            }
            assertTrue("none of it counted as an answer", logs.none { it.endsWith("(yes)") || it.endsWith("(no)") })
            // Nonsense over the voice, which the AI takes for a yes: not sure enough.
            gemini.add(Heard("వెళ్లు", 50, Consent.Meaning.YES))
            say("Bumble", "ఆలలు", over = question)
            delay(400)
            assertTrue(phone.sent.isEmpty() && asking)
            // The user, over the voice, with a yes that isn't in the question.
            say("అవును", "Ounu", over = question)
            until("sent") { phone.sent.isNotEmpty() }
        }
    }

    @Test fun onThePhonesOwnRecognizerItsOwnVoiceNeverSendsEither() = run(sends()) {
        commandTo(toLatha)
        pilot.voice(spoken.last())
        pilot.onHeard("పంపు", final = true)
        pilot.voice(null)
        pilot.onHeard("పంపు", final = true)
        delay(100)
        assertTrue(phone.sent.isEmpty() && asking)
        delay(Pilot.VOICE_TAIL_MS)
        pilot.onHeard("పంపు", final = true)
        until("sent") { phone.sent.isNotEmpty() }
    }

    @Test fun everyQuestionIsAskedOutLoudAlsoTheSameOneAgain() = run(sends()) {
        repeat(2) {
            phone.page = "home"
            commandTo(toLatha)
            say("వద్దు")
            until("dropped") { !asking && !pilot.busy }
            pilot.stop()
        }
        assertEquals(2, spoken.count { it == "Latha కి “హాయ్” అని పంపాలా, వద్దా?" })
        assertTrue(spoken.contains("WhatsApp తెరుస్తున్నాను."))
    }

    @Test fun aYesToAnEarlierQuestionDoesntApproveTheNext() {
        val brain = Brain(ms = 40, meaning = { Consent.Meaning.UNCLEAR }) { r ->
            listOf(Move.Type(if (r.goal.lines().size > 1) "రెండు" else "ఒకటి", submit = true, sensitive = true, to = "Latha"))
        }
        run(brain, WhatsApp(page = "Latha")) {
            commandTo(toLatha)
            gemini.add(Heard("వెళ్లు", 900, Consent.Meaning.YES))
            say("వెల్లు", "Beloo!")
            say("వద్దు")
            until("dropped") { !asking && !pilot.busy }
            pilot.onTyped("లతకి వేరేది పంపు")
            until("asks about the new one") { asks == 2 && asking }
            delay(1000)
            assertTrue("still open, nothing sent", asking && phone.sent.isEmpty())
        }
    }

    // ---- Small parts ----

    @Test fun theAnswerIsReadTheSameWayByBothAis() {
        val q = "Latha కి “హాయ్” అని పంపాలా, వద్దా?"
        val heard = GeminiEar.prompt(listOf("Omko Gro,", "పంపుగ్రో"), listOf("Swiggy"), englishOnly = false, question = q)
        assertTrue(q in heard && Brief.ANSWERS in heard && "\"means\"" in heard && "Swiggy" !in heard)
        assertFalse("ordinary commands are asked as before", "means" in GeminiEar.prompt(listOf("a", "b"), listOf("Swiggy"), englishOnly = false))
        val nothing = Screen(0, 0, emptyList(), "", "", false, null, 0)
        val written = Brief.user(PlanRequest("", false, emptyList(), nothing, answer = AnswerCheck(q, "Send “హాయ్”, to Latha", listOf("పంపుగ్రో", "Omko Gro,"))))
        assertTrue(q in written && "పంపుగ్రో" in written && Brief.ANSWERS in written && written.length < 2000)
        fun parse(json: String, answering: Boolean = true) = GeminiEar.parse("""{"candidates":[{"content":{"parts":[{"text":${org.json.JSONObject.quote(json)}}]}}]}""", 5, answering) as GeminiEar.Result.Heard
        assertEquals(Consent.Meaning.YES, parse("""{"said":"పంపబ్రో","means":"yes"}""").means)
        assertEquals("anything odd is unclear", Consent.Meaning.UNCLEAR, parse("""{"said":"x","means":"maybe yes"}""").means)
        assertNull(parse("""{"said":"x","means":"yes"}""", answering = false).means)
        assertEquals(Move.Answered(Consent.Meaning.CHANGE), MoveCodec.decode("""{"do":"answer","means":"change"}"""))
        val self = Move.Type("hi", submit = true, sensitive = true, to = "You", self = true)
        assertEquals(self, MoveCodec.decode(MoveCodec.encode(self)))
    }

    @Test fun aQuestionThatEndsOnIsIsWhole() {
        assertFalse(Utterance.unfinished("So you know what my name is?"))
        assertTrue(Utterance.unfinished("tell me what the time is"))
        assertTrue(Utterance.unfinished("open the"))
    }
}
