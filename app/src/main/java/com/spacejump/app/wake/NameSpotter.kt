package com.spacejump.app.wake

import com.spacejump.app.stt.core.Endpointer
import com.spacejump.app.stt.core.SentenceFinder

/**
 * Listens for the taught name in 20 ms pieces of sound, and for what is said after it in the same
 * breath ("Chintu, open YouTube"). Everything stays in memory and is forgotten within seconds.
 *
 * Two checks have to pass before it answers: the sound is close enough to one of the taught
 * samples, and a second sample agrees. In the middle of a longer stretch of talk it has to be closer
 * still, because people call a name at the start of what they say.
 */
class NameSpotter(
    private val finder: SentenceFinder,
    private val printer: SoundPrinter,
    private val taught: TaughtName,
    /** Someone stopped speaking without the name being recognised: how close the nearest moment came. */
    private val onMissed: (Float) -> Unit = {},
    private val sureness: () -> Sureness,
) {
    sealed interface Event {
        /** The name was called. [closeness] is for the log: the best sample's distance and the next one's. */
        class Called(val closeness: Pair<Float, Float>) : Event
        /** The user has finished speaking. [command] is what came after the name; null when nothing did. */
        class Finished(val command: FloatArray?) : Event
    }

    private val paths = taught.samples.map { Path(it) }
    /** Each sample's best distance in the last moments, newest last. */
    private val recent = paths.map { ArrayDeque<Float>() }
    private val lead = ArrayDeque<FloatArray>()
    private var step = FloatArray(SoundPrinter.STEP)
    private var filled = 0
    private var called = false
    /** The sample that recognised the name, its best distance, and how long to go on looking for the name's end. */
    private var by = 0
    private var closest = 0f
    private var settling = 0
    private val after = ArrayList<FloatArray>()
    /** The nearest anything in this voice came to the name, for [onMissed]. */
    private var nearest = Float.MAX_VALUE

    fun reset() {
        finder.reset()
        lead.clear()
        forget()
    }

    private fun forget() {
        printer.reset()
        paths.forEach { it.reset() }
        recent.forEach { it.clear() }
        filled = 0
        called = false
        nearest = Float.MAX_VALUE
        after.clear()
    }

    fun feed(frame: FloatArray): Event? {
        val event = finder.feed(frame)
        if (event == Endpointer.Event.VoiceStarted) {
            forget()
            // The sound just before the voice, so the first print already has something to look at.
            var hit: Event? = null
            for (f in lead) take(f)?.let { hit = it }
            lead.clear()
            return take(frame) ?: hit
        }
        if (called) {
            take(frame)
            if (event != null || !finder.speaking) return finish()
            return null
        }
        if (finder.speaking) return take(frame)
        if (nearest != Float.MAX_VALUE) {
            onMissed(nearest)
            nearest = Float.MAX_VALUE
        }
        lead.addLast(frame)
        while (lead.size > LEAD_FRAMES) lead.removeFirst()
        return null
    }

    /** Collects sound into steps, and looks for the name after each. */
    private fun take(frame: FloatArray): Event? {
        after.add(frame)
        // The last moment may already hold the first sound of the command.
        while (!called && after.size > MARGIN_FRAMES) after.removeAt(0)
        if (called && settling == 0) return null
        var at = 0
        var hit: Event? = null
        while (at < frame.size) {
            val n = minOf(step.size - filled, frame.size - at)
            frame.copyInto(step, filled, at, at + n)
            filled += n
            at += n
            if (filled == step.size) {
                filled = 0
                val print = printer.feed(step) ?: continue
                if (called) settle(print) else hit = look(print) ?: hit
            }
        }
        return hit
    }

    private fun look(print: FloatArray): Event? {
        paths.forEachIndexed { i, path ->
            recent[i].addLast(path.add(print))
            if (recent[i].size > AGREE_STEPS) recent[i].removeFirst()
        }
        val best = recent.map { it.min() }
        val order = best.indices.sortedBy { best[it] }
        val first = best[order[0]]
        val second = best.getOrElse(order.getOrElse(1) { 0 }) { first }
        if (first < nearest) nearest = first
        val want = sureness()
        val opening = paths[order[0]].began <= OPENING_STEPS
        val limit = if (opening || want == Sureness.EASY) want.first else minOf(want.first, Sureness.STRICT.first)
        if (first >= limit || second >= want.second) return null
        called = true
        by = order[0]
        closest = first
        settling = SETTLE_STEPS
        return Event.Called(first to second)
    }

    /** The name is often recognised just before its last sound: its end is where the match is closest. */
    private fun settle(print: FloatArray) {
        settling--
        val now = paths[by].add(print)
        if (now >= closest) return
        closest = now
        while (after.size > MARGIN_FRAMES) after.removeAt(0)
    }

    private fun finish(): Event {
        val audio = FloatArray(after.sumOf { it.size })
        var at = 0
        for (f in after) {
            f.copyInto(audio, at)
            at += f.size
        }
        val spokenFrames = after.size - MARGIN_FRAMES - QUIET_END_FRAMES
        forget()
        return Event.Finished(audio.takeIf { spokenFrames >= MIN_COMMAND_FRAMES })
    }

    companion object {
        /** Quiet that ends the sentence, in ms; the finder is made with it. */
        const val END_SILENCE_MS = 600
        private const val FRAME_MS = 20
        /** 1.2 s of sound is kept from before a voice. */
        private const val LEAD_FRAMES = 60
        /** A match that begins this soon after the voice does is someone starting to speak: the lead, then half a second. */
        private const val OPENING_STEPS = 13
        /** Samples agree when their best moments are this close together. */
        private const val AGREE_STEPS = 5
        /** The name's end is looked for this much longer, 0.4 s. */
        private const val SETTLE_STEPS = 5
        private const val MARGIN_FRAMES = 8
        private const val QUIET_END_FRAMES = END_SILENCE_MS / FRAME_MS
        /** Less than 0.3 s after the name is a breath, not a command. */
        private const val MIN_COMMAND_FRAMES = 15
    }
}
