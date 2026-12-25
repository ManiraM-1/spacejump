package com.spacejump.app.wake

/**
 * Whether the taught name is in a sentence that was already recorded. The speech models write an
 * unusual name in a different way each time, so its sound is looked for too, next to what they wrote.
 */
class NameInSpeech(private val printer: SoundPrinter, private val taught: TaughtName) {

    /** How close the sentence came to the name: at its start, and anywhere in it. Smaller is closer. */
    class Closeness(val opening: Float, val anywhere: Float)

    fun heard(audio: FloatArray): Boolean = closeness(audio).let { it.opening < OPENING || it.anywhere < ANYWHERE }

    /** Two of the taught samples have to agree at the same moment, so a match is as far as the second of them. */
    fun closeness(audio: FloatArray): Closeness {
        printer.reset()
        val paths = taught.samples.map { Path(it) }
        val recent = paths.map { ArrayDeque<Float>() }
        var opening = Float.MAX_VALUE
        var anywhere = Float.MAX_VALUE
        var at = -LEAD
        val step = FloatArray(SoundPrinter.STEP)
        // Quiet before and after, as there was around the samples when they were taught.
        while (at < audio.size + TAIL) {
            for (i in step.indices) step[i] = audio.getOrElse(at + i) { 0f }
            at += step.size
            val print = printer.feed(step) ?: continue
            paths.forEachIndexed { i, path ->
                recent[i].addLast(path.add(print))
                if (recent[i].size > AGREE_STEPS) recent[i].removeFirst()
            }
            val best = recent.map { it.min() }
            val order = best.indices.sortedBy { best[it] }
            val close = best.getOrElse(order.getOrElse(1) { 0 }) { best[order[0]] } * AGREE + best[order[0]] * (1 - AGREE)
            if (close < anywhere) anywhere = close
            if (close < opening && paths[order[0]].began <= OPENING_STEPS) opening = close
        }
        return Closeness(opening, anywhere)
    }

    companion object {
        /** The first sample counts for more; the second has to come near as well. */
        private const val AGREE = 0.3f
        const val OPENING = 0.95f
        const val ANYWHERE = 0.7f
        private const val LEAD = 16_000
        private const val TAIL = 4_000
        private const val AGREE_STEPS = 5
        /** The lead, the recording's own quiet start, and a "hey". */
        private const val OPENING_STEPS = 16
    }
}
