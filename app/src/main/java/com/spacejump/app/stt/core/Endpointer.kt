package com.spacejump.app.stt.core

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Finds where a spoken sentence starts and ends in a stream of 16 kHz audio, by loudness above
 * the room's own noise level. Feed it 20 ms frames; it reports the start of a voice and hands
 * back each finished sentence (with a little audio from just before it began).
 */
class Endpointer(
    /** Quiet this long ends the sentence. */
    private val endSilenceMs: Int = 700,
    private val maxSentenceMs: Int = 15_000,
    private val minSpeechMs: Int = 200,
) {
    sealed interface Event {
        data object VoiceStarted : Event
        /** A finished sentence; [audio] is mono float samples in -1..1. */
        class Sentence(val audio: FloatArray) : Event
        /** A voice started but was too short to be words (a click, a cough). */
        data object Dropped : Event
    }

    companion object {
        const val RATE = 16_000
        const val FRAME = 320
        private const val FRAME_MS = 20
        private const val PRE_ROLL_FRAMES = 15
        private const val START_FRAMES = 3
        private const val ABOVE_NOISE_DB = 10.0
        private const val KEEP_ABOVE_NOISE_DB = 6.0
        private const val QUIETEST_SPEECH_DB = -55.0

        fun levelDb(frame: FloatArray): Double {
            var sum = 0.0
            for (v in frame) sum += v * v
            val rms = sqrt(sum / max(1, frame.size))
            return 20 * log10(rms + 1e-9)
        }
    }

    /** The room's noise level, followed while nobody speaks. */
    var noiseDb = -60.0
        private set
    private var inSpeech = false
    private var loudRun = 0
    private var quietRun = 0
    private var speechFrames = 0
    private val preRoll = ArrayDeque<FloatArray>()
    private val sentence = ArrayList<FloatArray>()

    val speaking: Boolean get() = inSpeech

    @Synchronized
    fun reset() {
        inSpeech = false
        loudRun = 0
        quietRun = 0
        speechFrames = 0
        preRoll.clear()
        sentence.clear()
    }

    /** Feeds one 20 ms frame; returns what happened, if anything. */
    @Synchronized
    fun feed(frame: FloatArray): Event? {
        val db = levelDb(frame)
        if (!inSpeech) {
            val loud = db > max(noiseDb + ABOVE_NOISE_DB, QUIETEST_SPEECH_DB)
            preRoll.addLast(frame)
            if (preRoll.size > PRE_ROLL_FRAMES) preRoll.removeFirst()
            if (loud) {
                loudRun++
                if (loudRun >= START_FRAMES) {
                    inSpeech = true
                    quietRun = 0
                    speechFrames = loudRun
                    sentence.clear()
                    sentence.addAll(preRoll)
                    preRoll.clear()
                    return Event.VoiceStarted
                }
            } else {
                loudRun = 0
                // Follow the noise down quickly and up slowly.
                noiseDb = if (db < noiseDb) noiseDb * 0.7 + db * 0.3 else noiseDb * 0.98 + db * 0.02
            }
            return null
        }
        sentence.add(frame)
        if (db > max(noiseDb + KEEP_ABOVE_NOISE_DB, QUIETEST_SPEECH_DB)) {
            quietRun = 0
            speechFrames++
        } else {
            quietRun++
        }
        val ended = quietRun * FRAME_MS >= endSilenceMs
        val tooLong = sentence.size * FRAME_MS >= maxSentenceMs
        if (!ended && !tooLong) return null
        val enough = speechFrames * FRAME_MS >= minSpeechMs
        val keep = if (ended) sentence.size - quietRun + 10 else sentence.size
        val audio = join(sentence.subList(0, keep.coerceIn(1, sentence.size)))
        inSpeech = false
        loudRun = 0
        quietRun = 0
        speechFrames = 0
        sentence.clear()
        return if (enough) Event.Sentence(audio) else Event.Dropped
    }

    /** Ends a sentence now (the user tapped stop), if one is going. */
    @Synchronized
    fun flush(): Event? {
        if (!inSpeech) return null
        val enough = speechFrames * FRAME_MS >= minSpeechMs
        val audio = join(sentence)
        reset()
        return if (enough) Event.Sentence(audio) else Event.Dropped
    }

    private fun join(frames: List<FloatArray>): FloatArray {
        val out = FloatArray(frames.sumOf { it.size })
        var at = 0
        for (f in frames) {
            f.copyInto(out, at)
            at += f.size
        }
        return out
    }
}
