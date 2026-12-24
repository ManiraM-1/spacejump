package com.spacejump.app.stt

import com.spacejump.app.agent.Consent
import com.spacejump.app.agent.FastPath
import com.spacejump.app.agent.QuickCommand
import com.spacejump.app.agent.SameWords
import com.spacejump.app.agent.SecondEar
import com.spacejump.app.agent.ShortWords
import com.spacejump.app.stt.core.GeminiEar

/**
 * Takes each finished sentence from the on-device models to the brain.
 *
 * A short, safe command ("open Swiggy", "stop", "yes") goes on at once on the model's words.
 * Anything else is heard again by Gemini. While Gemini listens, [onWaiting] tells the brain the
 * phone's own guesses, so it can plan ahead; the sentence itself goes on, through [onFinal], only
 * when Gemini has answered or failed. Everything here runs on the main thread except the hearing
 * itself, which [background] runs one sentence at a time.
 */
class SentenceDesk(
    /** Null when there's no Google key. */
    private val hear: ((FloatArray, List<String>, List<String>) -> GeminiEar.Result)?,
    private val background: (() -> Unit) -> Unit,
    private val main: (() -> Unit) -> Unit,
    private val clock: () -> Long,
    private val apps: () -> List<String>,
    private val muted: () -> Boolean,
    /** Whether these words are SpaceJump's own voice. Only looks. */
    private val soundsLikeMe: (String, List<String>) -> Boolean,
    /** The same check on words about to be acted on: other words while it speaks stop the voice. */
    private val ownVoice: (String, List<String>) -> Boolean,
    /** Gemini is listening to this sentence; the last value is false when it may be SpaceJump's own voice. */
    private val onWaiting: (Long, List<String>, Boolean) -> Unit,
    /** The sentence that was waiting won't come: it wasn't for SpaceJump, or it was dropped. */
    private val onUnheard: (Long) -> Unit,
    private val onFinal: (String, List<String>, SecondEar?) -> Unit,
    private val onNote: (String) -> Unit,
) {
    companion object {
        /** After a used-up free allowance or no internet, Gemini rests a while. */
        const val EAR_REST_MS = 60_000L
        /** Under 0.4 s of sound is a click or a breath, not worth asking Gemini about. */
        const val MIN_EAR_SAMPLES = 6_400
        /** Said while an earlier sentence is still being checked, these take that sentence back. */
        private val takesBack = setOf(QuickCommand.STOP, QuickCommand.NO, QuickCommand.WAIT)
    }

    private var count = 0L
    /** Sentences Gemini is still listening to, in the order they were said. */
    private val waiting = LinkedHashMap<Long, String>()
    private var fails = 0
    private var restUntil = 0L

    /**
     * One finished sentence: [text] is the words of the model that was picked, [other] the other
     * model's. [english] and [telugu] are the same two by model.
     */
    fun sentence(audio: FloatArray, text: String, other: String?, english: String? = null, telugu: String? = null) {
        val lines = guesses(english, telugu).ifEmpty { guesses(text, other) }
        if (audio.size < MIN_EAR_SAMPLES || quick(text)) {
            if (waiting.isNotEmpty() && QuickCommand.match(text) in takesBack && !muted() && !soundsLikeMe(text, listOfNotNull(other))) {
                dropWaiting("you said \u201C${text.trim()}\u201D")
            }
            deliver(text, listOfNotNull(other), null)
            return
        }
        val id = ++count
        val hear = hear?.takeIf { clock() >= restUntil }
        if (hear == null) {
            deliver(text, listOfNotNull(other), SecondEar(id, lines))
            return
        }
        waiting[id] = text
        onWaiting(id, lines, !muted() && !soundsLikeMe(text, listOfNotNull(other)))
        val names = apps()
        background {
            val result = hear(audio, lines, names)
            main { answered(id, text, other, lines, result) }
        }
    }

    /** Forgets the sentences Gemini is still listening to: the user pressed Stop or took them back. */
    fun dropWaiting(why: String) {
        for ((id, text) in waiting.toList()) {
            waiting.remove(id)
            onNote("Dropped \u201C$text\u201D: $why before it was checked")
            onUnheard(id)
        }
    }

    private fun answered(id: Long, text: String, other: String?, lines: List<String>, result: GeminiEar.Result) {
        // Taken back while Gemini was listening: its words come too late.
        if (waiting.remove(id) == null) return
        when (result) {
            is GeminiEar.Result.Heard -> {
                fails = 0
                onNote("Gemini heard: \u201C${result.said}\u201D in ${result.ms} ms" + if (!result.forMe) ", not meant for me" else "")
                when {
                    !result.forMe -> {
                        onNote("Ignored: it didn't sound like it was meant for me")
                        onUnheard(id)
                        onFinal("", emptyList(), null)
                    }
                    result.said.isBlank() -> deliver(text, listOfNotNull(other), SecondEar(id, lines, ms = result.ms))
                    else -> deliver(
                        result.said, listOfNotNull(text.takeIf { it.isNotBlank() }, other),
                        SecondEar(id, lines, answered = true, sameAs = result.sameAs, ms = result.ms),
                    )
                }
            }
            is GeminiEar.Result.Failed -> {
                onNote("Gemini couldn't hear this one (${result.why}), so the on-device words are used for it")
                // Only a used-up allowance or no internet stops the asking for a while. A slow
                // answer is one slow answer: the next sentence asks again.
                if (result.kind == GeminiEar.Trouble.NETWORK) fails++
                if (GeminiEar.rests(result.kind, fails)) {
                    restUntil = clock() + EAR_REST_MS
                    fails = 0
                    onNote(
                        if (result.kind == GeminiEar.Trouble.QUOTA) "Google's free allowance is used up for now, so for a minute only the on-device model hears you"
                        else "No internet, so for a minute only the on-device model hears you"
                    )
                }
                deliver(
                    text, listOfNotNull(other),
                    SecondEar(
                        id, lines,
                        slow = result.kind == GeminiEar.Trouble.SLOW, quotaUsedUp = result.kind == GeminiEar.Trouble.QUOTA,
                        today = result.today,
                    ),
                )
            }
        }
    }

    private fun deliver(text: String, others: List<String>, ear: SecondEar?) {
        if (muted()) {
            onNote("Ignored: the mic was muted")
            ear?.let { onUnheard(it.sentence) }
            return
        }
        val t = Repeats.collapse(text)
        if (t.isEmpty()) {
            ear?.let { onUnheard(it.sentence) }
            onFinal("", emptyList(), null)
            return
        }
        val rest = others.map { Repeats.collapse(it) }
        if (ownVoice(t, rest)) {
            onNote("Ignored while speaking: $t")
            ear?.let { onUnheard(it.sentence) }
            return
        }
        onFinal(t, rest.filter { it.isNotEmpty() && it != t }.distinct(), ear)
    }

    private fun guesses(vararg texts: String?): List<String> {
        val out = mutableListOf<String>()
        for (t in texts) {
            val line = Repeats.collapse(t.orEmpty()).trim()
            if (line.isNotEmpty() && out.none { SameWords.same(it, line) }) out.add(line)
        }
        return out
    }

    /** Words that are safe and quick to act on at once, even from the on-device model. */
    private fun quick(text: String): Boolean {
        if (text.isBlank()) return false
        return QuickCommand.match(text) != null || FastPath.parse(text) != null ||
            Consent.parse(text) != null || ShortWords.onlyFiller(text)
    }
}
