package com.spacejump.app.agent

import android.os.SystemClock
import com.spacejump.app.model.Anchor
import com.spacejump.app.model.Dir
import com.spacejump.app.model.Move
import com.spacejump.app.model.MoveCodec
import com.spacejump.app.model.PlanRequest
import com.spacejump.app.model.Planner
import com.spacejump.app.model.PlannerException
import com.spacejump.app.model.Screen
import com.spacejump.app.phone.PhoneControl
import com.spacejump.app.phone.PhoneException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Flies the phone for the user. Speech arrives through [onHeard]; each goal becomes a mission
 * that runs in rounds: capture the screen, stream a plan from the model, carry the moves out.
 * Everything here runs on the main thread.
 */
class Pilot(
    private val phone: PhoneControl,
    private val planner: Planner,
    private val scope: CoroutineScope,
    private val onStatus: (AgentStatus) -> Unit,
    private val log: (String) -> Unit,
    private val selfPkg: String,
    private val onStep: (String, String) -> Unit = { _, _ -> },
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
) {
    companion object {
        const val MAX_ROUNDS = 10
        const val MAX_EARLY_ROUNDS = 4
        const val MAX_MOVES = 30
        const val COUNTDOWN_SECONDS = 3
        const val AMEND_WINDOW_MS = 6000L
        const val RESULT_HOLD_MS = 1500L
        const val MIN_WORDS_TO_START = 3
        /** How long to wait for the rest of a sentence that stopped on a word like "the" or "open". */
        const val LINGER_MS = 2000L
        /** The model's pauses are capped: the app already waits for the screen to settle. */
        const val FIRST_PAUSE_MS = 250L
        const val MAX_PAUSE_MS = 600L
        const val ANSWER_HOLD_MS = 3000L
    }

    private class Mission {
        val earlier = mutableListOf<String>()
        var hearing = ""
        var final = true
        val history = mutableListOf<Pair<Move, String>>()
        var endedAt: Long? = null
        var cancelled = false
        var answer: String? = null
        var note = ""
        /** The start of a sentence that ended too early, kept until the rest arrives. */
        var lead = ""
        var problem: String? = null
        var lastStep: String? = null

        fun goal(): String = (earlier + hearing).filter { it.isNotBlank() }.joinToString("\n")
    }

    private enum class RoundEnd { FINISHED, LOOK_AGAIN, WAIT_FOR_SPEECH }

    private class Budget { var moves = 0 }

    private class HandBack(message: String) : Exception(message)

    private var mission: Mission? = null
    private var live: Mission? = null
    private var job: Job? = null
    private var runToken = 0
    private var running: Int? = null
    private var countingDown = false
    private var lastStatus: AgentStatus? = null
    private var linger: Job? = null
    private val speechTick = MutableStateFlow(0L)

    init {
        show(AgentStatus.listening)
    }

    private fun now() = clock()

    // ---- speech in ----

    fun onHeard(text: String, final: Boolean) {
        val heard = text.trim()
        if (countingDown) abandonCountdown()
        linger?.cancel()
        linger = null
        val bound = live?.takeIf { it === mission && !it.cancelled }
        val said = if (bound != null) Utterance.join(bound.lead, heard) else heard

        if (!final) {
            if (heard.isEmpty()) return
            if (bound != null) {
                bound.hearing = said
            } else if (Words.of(heard).size >= MIN_WORDS_TO_START && QuickCommand.match(heard) == null &&
                !StatusQuestion.matches(heard)
            ) {
                begin(heard, final = false)
            }
            tick()
            return
        }

        live = null
        val command = if (bound == null || bound.lead.isEmpty()) QuickCommand.match(heard) else null
        when {
            command != null -> quick(command, heard)
            heard.isEmpty() -> bound?.let { settle(it) }
            bound == null && StatusQuestion.matches(heard) -> answerStatus(heard)
            Utterance.unfinished(said) -> hold(bound, said)
            bound != null -> {
                heardLine(said)
                bound.hearing = said
                bound.lead = ""
                bound.final = true
                if (running == null) start(bound)
            }
            else -> {
                heardLine(heard)
                begin(heard, final = true)
            }
        }
        tick()
    }

    private fun heardLine(text: String) {
        log("Heard: $text")
        onStep("Heard", text)
    }

    /** The sentence stopped on a word that needs more after it: act on safe moves only and wait for the rest. */
    private fun hold(bound: Mission?, said: String) {
        log("Heard: $said (waiting for the rest)")
        val m = if (bound != null) {
            bound.hearing = said
            bound.final = false
            bound
        } else {
            begin(said, final = false)
        }
        m.lead = said
        live = m
        linger = scope.launch {
            delay(LINGER_MS)
            if (m === mission && !m.cancelled && !m.final) {
                live = null
                settle(m)
                tick()
            }
        }
    }

    /** Nothing more is coming: treat what was heard as the whole sentence. */
    private fun settle(m: Mission) {
        val wasHeld = m.lead.isNotEmpty()
        m.lead = ""
        m.final = true
        if (wasHeld) {
            heardLine(m.hearing)
            if (running == null && !m.cancelled && m === mission) start(m)
        }
    }

    private fun report(): MissionReport? = mission?.let {
        MissionReport(
            goal = it.goal(),
            running = running != null && !it.cancelled,
            lastStep = it.lastStep,
            result = it.answer ?: it.note,
            problem = it.problem ?: if (it.cancelled) "it was stopped" else null,
        )
    }

    /** "What are you doing?" or "did you book it?": answered from what was done, without the model. */
    private fun answerStatus(heard: String) {
        heardLine(heard)
        val text = StatusQuestion.answer(report())
        log("Answer: $text")
        onStep("Answered", text)
        show(AgentStatus(Phase.DONE, "Answer", text))
        if (running == null) {
            scope.launch {
                delay(ANSWER_HOLD_MS)
                if (running == null && lastStatus?.detail == text) show(AgentStatus.listening)
            }
        }
    }

    fun cancelCountdown() {
        if (countingDown) halt("Cancelled")
    }

    fun stop() = halt("Stopped")

    fun shutdown() {
        job?.cancel()
        job = null
    }

    // ---- missions ----

    private fun begin(heard: String, final: Boolean): Mission {
        val current = mission
        val recentlyEnded = current?.endedAt?.let { now() - it < AMEND_WINDOW_MS } == true
        val target = if (current != null && !current.cancelled && (running != null || recentlyEnded)) {
            current.earlier.add(current.hearing)
            current.hearing = heard
            current.final = final
            current.endedAt = null
            current.answer = null
            current.problem = null
            current
        } else {
            Mission().also {
                it.hearing = heard
                it.final = final
                mission = it
            }
        }
        if (!final) live = target
        start(target)
        return target
    }

    private fun start(m: Mission) {
        val token = ++runToken
        running = token
        replaceJob { run(m, token) }
    }

    private fun replaceJob(block: suspend () -> Unit) {
        val previous = job
        previous?.cancel()
        job = scope.launch {
            previous?.join()
            block()
        }
    }

    private fun halt(title: String) {
        mission?.cancelled = true
        linger?.cancel()
        live = null
        running = null
        countingDown = false
        log(title)
        replaceJob {
            show(AgentStatus(Phase.DONE, title))
            delay(RESULT_HOLD_MS)
            show(AgentStatus.listening)
        }
    }

    private fun abandonCountdown() {
        countingDown = false
        running = null
        mission?.endedAt = now()
        log("Cancelled the sensitive step")
        replaceJob {
            show(AgentStatus(Phase.DONE, "Cancelled"))
            delay(RESULT_HOLD_MS)
            show(AgentStatus.listening)
        }
    }

    private fun quick(command: QuickCommand, heard: String) {
        if (command == QuickCommand.STOP) {
            halt("Stopped")
            return
        }
        mission?.cancelled = true
        live = null
        running = null
        countingDown = false
        val move = when (command) {
            QuickCommand.HOME -> Move.Home
            QuickCommand.BACK -> Move.Back
            QuickCommand.SCROLL_DOWN -> Move.Scroll(Dir.DOWN)
            QuickCommand.SCROLL_UP -> Move.Scroll(Dir.UP)
            QuickCommand.CLOSE_ALL -> null
            QuickCommand.STOP -> return
        }
        log("Command: $heard")
        if (move == null) {
            replaceJob { closeAll(heard) }
            return
        }
        replaceJob {
            show(AgentStatus(Phase.ACTING, move.label, heard))
            try {
                phone.perform(move, phone.capture(includeImage = false))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(AgentStatus(Phase.ERROR, "Couldn't do that", e.message ?: ""))
            }
            delay(RESULT_HOLD_MS)
            show(AgentStatus.listening)
        }
    }

    /** "Close everything": the recent apps screen, then its Clear all button (with the countdown), then home. */
    private suspend fun closeAll(heard: String) {
        show(AgentStatus(Phase.ACTING, "Closing apps", heard))
        var result = "Went home"
        try {
            phone.perform(Move.Recents, phone.capture(includeImage = false))
            phone.waitQuiet()
            val recents = phone.capture(includeImage = false)
            val clear = RecentsScreen.clearAll(recents)
            if (clear != null) {
                val tap = Move.Tap(clear.id)
                Guard.check(tap, recents)?.let { countdown(it) }
                phone.perform(tap, recents)
                result = "Closed all apps"
                phone.waitQuiet()
            } else {
                log("No Clear all button on the recent apps screen")
            }
            phone.perform(Move.Home, phone.capture(includeImage = false))
            log("Done: $result")
            onStep("Done", result)
            show(AgentStatus(Phase.DONE, "Done", result))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            show(AgentStatus(Phase.ERROR, "Couldn't do that", e.message ?: ""))
        }
        delay(RESULT_HOLD_MS)
        show(AgentStatus.listening)
    }

    private suspend fun run(m: Mission, token: Int) {
        try {
            fly(m)
            val result = m.answer ?: m.note
            log("Done" + if (result.isNotEmpty()) ": $result" else "")
            onStep("Done", result)
            show(AgentStatus(Phase.DONE, "Done", result))
        } catch (e: CancellationException) {
            throw e
        } catch (e: HandBack) {
            m.problem = "it needs you: ${e.message}"
            log("Your turn: ${e.message}")
            onStep("Your turn", e.message ?: "")
            show(AgentStatus(Phase.DONE, "Your turn", e.message ?: ""))
        } catch (e: Halt) {
            fail(m, e.title, e.message ?: "")
        } catch (e: PlannerException) {
            fail(m, "Model problem", e.message ?: "")
        } catch (e: PhoneException) {
            fail(m, "Phone problem", e.message ?: "")
        } catch (e: Exception) {
            fail(m, "Something went wrong", e.message ?: e.javaClass.simpleName)
        } finally {
            if (running == token) {
                running = null
                if (mission === m) m.endedAt = now()
            }
        }
        delay(RESULT_HOLD_MS)
        show(AgentStatus.listening)
    }

    private fun fail(m: Mission, title: String, detail: String) {
        val line = detail.lineSequence().firstOrNull().orEmpty().take(120)
        m.problem = line.ifEmpty { title }
        log("$title: $line")
        onStep("Problem", line)
        show(AgentStatus(Phase.ERROR, title, line))
    }

    private suspend fun fly(m: Mission) {
        val budget = Budget()
        var rounds = 0
        var earlyRounds = 0
        while (true) {
            if (rounds >= MAX_ROUNDS) throw Halt("Gave up", "No result after $MAX_ROUNDS tries")
            if (!m.final && earlyRounds >= MAX_EARLY_ROUNDS) {
                while (!m.final) awaitSpeech()
            }
            val began = now()
            phone.waitQuiet()
            val settled = now()
            val screen = phone.capture(includeImage = true)
            val read = now()
            Guard.handBack(screen)?.let { throw HandBack(it) }
            val speaking = !m.final
            val askedWith = m.hearing
            rounds++
            if (speaking) earlyRounds++
            show(AgentStatus(Phase.THINKING, "Thinking", m.hearing))
            val timing = Timing(rounds, settled - began, read - settled, read)
            val end = round(m, screen, speaking, budget, timing)
            log(timing.line(now()))
            when (end) {
                RoundEnd.FINISHED -> return
                RoundEnd.LOOK_AGAIN -> Unit
                RoundEnd.WAIT_FOR_SPEECH -> awaitChangeFrom(m, askedWith)
            }
        }
    }

    /** Where a round's time went, logged so a slow session can be read from the session log. */
    private class Timing(val round: Int, val settleMs: Long, val readMs: Long, val askedAt: Long) {
        var firstMoveAt: Long? = null

        fun line(doneAt: Long): String {
            val first = firstMoveAt?.let { "first move ${secs(it - askedAt)}" } ?: "no moves"
            return "Round $round: settle ${secs(settleMs)}, read ${secs(readMs)}, $first, total ${secs(doneAt - askedAt + settleMs + readMs)}"
        }

        private fun secs(ms: Long) = String.format(java.util.Locale.US, "%.1fs", ms / 1000.0)
    }

    private suspend fun round(m: Mission, screen: Screen, speaking: Boolean, budget: Budget, timing: Timing): RoundEnd {
        val request = PlanRequest(m.goal(), speaking, m.history.toList(), screen)
        var end = RoundEnd.LOOK_AGAIN
        var touched = false
        var first = true
        coroutineScope {
            val moves = Channel<Move>(Channel.UNLIMITED)
            val producer = launch {
                try {
                    planner.plan(request) { moves.send(it) }
                    moves.close()
                } catch (e: CancellationException) {
                    moves.close()
                    throw e
                } catch (e: Exception) {
                    moves.close(e)
                }
            }
            try {
                for (move in moves) {
                    if (timing.firstMoveAt == null) timing.firstMoveAt = now()
                    log("Plan: ${MoveCodec.encode(move)}")
                    val leading = first
                    first = false
                    if (speaking && move is Move.Pause) continue
                    if (speaking && !allowedWhileSpeaking(move, m.hearing)) {
                        end = RoundEnd.WAIT_FOR_SPEECH
                        break
                    }
                    when (move) {
                        is Move.Finish -> {
                            m.note = move.note
                            end = RoundEnd.FINISHED
                        }
                        is Move.Reply -> {
                            m.answer = move.text
                            log("Answer: ${move.text}")
                            onStep("Answered", move.text)
                            show(AgentStatus(Phase.ACTING, "Answer", move.text))
                        }
                        is Move.Pause -> {
                            show(AgentStatus(Phase.ACTING, move.label, m.hearing))
                            delay(move.ms.coerceAtMost(if (leading) FIRST_PAUSE_MS else MAX_PAUSE_MS))
                        }
                        else -> {
                            var act: Move = move
                            var base = screen
                            if (touched && dependsOnLayout(move)) {
                                val fresh = try {
                                    phone.capture(includeImage = false)
                                } catch (e: PhoneException) {
                                    null
                                } ?: break
                                if (fresh.fingerprint != screen.fingerprint) {
                                    act = Anchor.follow(move, screen, fresh) ?: break
                                    base = fresh
                                }
                            }
                            val ok = carryOut(act, m, base, budget)
                            touched = true
                            if (!ok) break
                        }
                    }
                    if (end == RoundEnd.FINISHED) break
                }
            } finally {
                producer.cancel()
            }
        }
        if (speaking && end != RoundEnd.FINISHED) end = RoundEnd.WAIT_FOR_SPEECH
        return end
    }

    private suspend fun carryOut(move: Move, m: Mission, screen: Screen, budget: Budget): Boolean {
        Guard.forbidden(move, screen, selfPkg)?.let {
            remember(m, move, "refused: $it")
            log("Refused: $it")
            onStep("Refused", it)
            return false
        }
        Guard.check(move, screen)?.let { countdown(it) }
        if (budget.moves >= MAX_MOVES) throw Halt("Gave up", "Stopped after $MAX_MOVES moves")
        budget.moves++
        show(AgentStatus(Phase.ACTING, move.label, m.hearing))
        val what = targetName(move, screen)
        return try {
            phone.perform(move, screen)
            remember(m, move, "ok$what")
            describe(move, screen)?.let { (step, detail) ->
                m.lastStep = if (detail.isEmpty()) step else "$step $detail"
                onStep(step, detail)
            }
            true
        } catch (e: PhoneException) {
            remember(m, move, "failed$what: ${e.message}")
            log("Failed: ${e.message}")
            false
        }
    }

    /** The name of what a tap hits, so the history the model reads says "tapped 7", not just an old id. */
    private fun targetName(move: Move, screen: Screen): String {
        if (move !is Move.Tap && move !is Move.TapAt) return ""
        val name = screen.targetOf(move)?.name?.take(40)?.replace("\"", "'").orEmpty()
        return if (name.isEmpty()) "" else " (tapped \"$name\")"
    }

    private fun remember(m: Mission, move: Move, outcome: String) {
        if (mission === m && !m.cancelled) m.history.add(move to outcome)
    }

    private suspend fun countdown(what: String) {
        countingDown = true
        try {
            for (left in COUNTDOWN_SECONDS downTo 1) {
                show(AgentStatus(Phase.CONFIRMING, "Confirming", what, left))
                delay(1000)
            }
        } finally {
            countingDown = false
        }
    }

    private fun describe(move: Move, screen: Screen): Pair<String, String>? = when (move) {
        is Move.Tap, is Move.TapAt -> "Tapped" to (screen.targetOf(move)?.name?.take(60)?.ifEmpty { null } ?: "a spot on screen")
        is Move.Type -> (if (move.submit) "Sent" else "Typed") to move.text.take(60)
        is Move.Scroll -> "Scrolled" to move.dir.name.lowercase()
        is Move.Launch -> "Opened" to move.app
        is Move.Split -> "Split screen" to move.app
        Move.Back -> "Went back" to ""
        Move.Home -> "Went home" to ""
        Move.Recents -> "Opened recent apps" to ""
        else -> null
    }

    private fun dependsOnLayout(move: Move) = move is Move.Tap || move is Move.TapAt

    /** While the user is still talking, only moves that can't go wrong whatever they say next. */
    private fun allowedWhileSpeaking(move: Move, hearing: String): Boolean = when (move) {
        Move.Back, Move.Home, is Move.Scroll -> true
        is Move.Launch -> {
            val said = Words.of(hearing)
            val app = Words.of(move.app)
            app.isNotEmpty() && said.containsAll(app) && said.last() !in app
        }
        else -> false
    }

    // ---- waiting on speech ----

    private fun tick() {
        speechTick.value = speechTick.value + 1
    }

    private suspend fun awaitSpeech() {
        val seen = speechTick.value
        speechTick.first { it != seen }
    }

    private suspend fun awaitChangeFrom(m: Mission, asked: String) {
        while (!m.final && Words.same(m.hearing, asked)) awaitSpeech()
    }

    private fun show(status: AgentStatus) {
        if (status == lastStatus) return
        lastStatus = status
        onStatus(status)
    }
}
