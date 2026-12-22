package com.spacejump.app.stt

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.spacejump.app.agent.Echo
import com.spacejump.app.speech.Listening
import com.spacejump.app.stt.core.Endpointer
import com.spacejump.app.stt.core.LanguagePick
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Listens with the downloaded on-device models instead of the phone's recognizer. It finds each
 * sentence by loudness; while you speak, the English model writes down what it has heard so far
 * (about every 0.6 s) so the words show up as you talk, and when you stop the models write the
 * whole sentence. If the models can't open, or keep failing or running slowly, [onGiveUp] hands
 * listening back to the phone's recognizer. Callbacks run on the main thread.
 */
class ModelListener(
    private val context: Context,
    private val language: String,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String, List<String>) -> Unit,
    private val onProblem: (String) -> Unit,
    private val onVoice: () -> Unit = {},
    private val onSpeechEnd: () -> Unit = {},
    private val onNote: (String) -> Unit = {},
    private val onBargeIn: () -> Unit = {},
    /** The models can't be used; the reason is in plain words. */
    private val onGiveUp: (String) -> Unit = {},
    /** Also give each sentence to the phone's own recognizer and act on the better of the two. */
    private val phoneToo: Boolean = true,
) : Listening {
    override var bias: List<String> = emptyList()

    private companion object {
        /** How often words are written down while you are still talking. */
        const val PARTIAL_EVERY_MS = 600L
        /** A sentence taking longer than this to write down counts as slow. */
        const val SLOW_MS = 4000L
        const val SLOW_OR_FAILED_LIMIT = 2
        /** How long the model's result waits for the phone recognizer's, at most. */
        const val PHONE_WAIT_MS = 1500L
        const val PHONE_TIMEOUT_MS = 6000L
    }

    /** One sentence's two hearings, joined on the main thread. */
    private class Pending(val audioSeconds: String) {
        var model: SttEngine.Heard? = null
        var modelMs = 0L
        var phone: PhoneOnAudio.Outcome? = null
        var phoneDone = false
        var decided = false
    }

    private val pending = HashMap<Int, Pending>()
    private var nextSentence = 0
    @Volatile private var phoneUsable = phoneToo

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "SpaceJump-stt") }
    private val endpointer = SttEngine.sentenceFinder(context)
    private var mic: MicFrames? = null
    @Volatile private var running = false
    @Volatile private var ready = false
    private val partialBusy = AtomicBoolean(false)
    private val troubles = AtomicInteger(0)

    // Audio of the sentence being spoken, for words-so-far; touched only on the mic thread.
    private val soFar = ArrayList<FloatArray>()
    private var lastPartialAt = 0L
    private var partialText = ""

    private var recentSpeech: String? = null
    private var recentUntil = 0L
    override var speaking: String? = null
        set(value) {
            if (field != null && field != value) {
                recentSpeech = field
                recentUntil = SystemClock.elapsedRealtime() + 1200L
            }
            field = value
        }

    /** Ignores SpaceJump's own voice; other words while it speaks stop the voice. */
    private fun ownVoice(text: String): Boolean {
        if (SystemClock.elapsedRealtime() < recentUntil && Echo.isDelayedEcho(text, recentSpeech.orEmpty())) return true
        val now = speaking ?: return false
        if (Echo.isEcho(text, now)) return true
        speaking = null
        onBargeIn()
        return false
    }

    override fun start() {
        if (running) return
        running = true
        worker.execute {
            try {
                val started = SystemClock.elapsedRealtime()
                // Open the models before the first sentence, so it isn't slow.
                SttEngine.englishEntry(context)?.let { if (language != "te-IN") SttEngine.get(context, it) }
                SttEngine.teluguEntry(context)?.let { if (language != "en-IN" || SttEngine.englishEntry(context) == null) SttEngine.get(context, it) }
                ready = true
                val ms = SystemClock.elapsedRealtime() - started
                main.post { if (running) onNote("On-device speech models ready in $ms ms (${SttEngine.nativeMb()} MB in use)") }
            } catch (e: Throwable) {
                giveUp("The speech models couldn't open (${e.message})")
            }
        }
        val frames = MicFrames(onFrame = ::frame, onFailure = { reason -> giveUp("The microphone stopped ($reason)") })
        try {
            frames.start()
            mic = frames
            val finder = if (endpointer is com.spacejump.app.stt.core.VadEndpointer) "voice detector" else "loudness"
            onNote("Listening with on-device models (${frames.description}, sentences found by $finder)")
        } catch (e: Exception) {
            running = false
            main.post { onGiveUp("The microphone couldn't open for the models (${e.message})") }
        }
    }

    private fun giveUp(reason: String) {
        main.post {
            if (!running) return@post
            stop()
            onGiveUp(reason)
        }
    }

    // Mic thread.
    private fun frame(audio: FloatArray) {
        if (!running) return
        val event = endpointer.feed(audio)
        if (endpointer.speaking) soFar.add(audio)
        when (event) {
            Endpointer.Event.VoiceStarted -> {
                lastPartialAt = SystemClock.elapsedRealtime()
                partialText = ""
                main.post { if (running && speaking == null) onVoice() }
            }
            Endpointer.Event.Dropped -> {
                soFar.clear()
                main.post { if (running) onSpeechEnd() }
            }
            is Endpointer.Event.Sentence -> {
                soFar.clear()
                val audio = event.audio
                main.post {
                    if (!running) return@post
                    onSpeechEnd()
                    val id = nextSentence++
                    pending[id] = Pending("%.1f".format(audio.size / 16_000.0))
                    if (phoneUsable) askPhone(id, audio) else pending[id]?.phoneDone = true
                    worker.execute { transcribe(id, audio) }
                }
            }
            null -> if (endpointer.speaking) maybePartial()
        }
    }

    /** Writes down the words so far, when the English model is free and not too much time has passed. */
    private fun maybePartial() {
        if (language == "te-IN" || !ready) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastPartialAt < PARTIAL_EVERY_MS) return
        if (!partialBusy.compareAndSet(false, true)) return
        lastPartialAt = now
        val audio = FloatArray(soFar.sumOf { it.size })
        var at = 0
        for (f in soFar) {
            f.copyInto(audio, at)
            at += f.size
        }
        worker.execute {
            try {
                val entry = SttEngine.englishEntry(context) ?: return@execute
                val text = SttEngine.get(context, entry).transcribe(audio).trim()
                if (text.isNotEmpty() && text != partialText) {
                    partialText = text
                    main.post { if (running && endpointer.speaking && speaking == null) onPartial(text) }
                }
            } catch (_: Throwable) {
            } finally {
                partialBusy.set(false)
            }
        }
    }

    // Main thread: the phone's recognizer hears the same recording.
    private fun askPhone(id: Int, audio: FloatArray) {
        val lang = if (language == "te-IN") "te-IN" else "en-IN"
        val started = SystemClock.elapsedRealtime()
        PhoneOnAudio(context).run(audio, lang, realTime = false, timeoutMs = PHONE_TIMEOUT_MS) { outcome ->
            val p = pending[id] ?: return@run
            p.phone = outcome
            p.phoneDone = true
            val problem = outcome.problem
            if (problem != null && ("Android 13" in problem || "refused" in problem || "no speech recognizer" in problem)) {
                phoneUsable = false
                onNote("Phone recognizer can't take recordings on this phone ($problem): using the on-device model only")
            }
            onNote(
                "Phone recognizer: " + (problem?.let { "nothing ($it)" } ?: "\u201C${outcome.text}\u201D") +
                    " (${SystemClock.elapsedRealtime() - started} ms after the sentence)"
            )
            decide(id)
        }
    }

    // Worker thread.
    private fun transcribe(id: Int, audio: FloatArray) {
        if (!running) return
        val started = SystemClock.elapsedRealtime()
        val heard = try {
            SttEngine.hear(context, language, audio)
        } catch (e: Throwable) {
            trouble("The speech model failed (${e.message})")
            main.post {
                val p = pending[id] ?: return@post
                p.model = SttEngine.Heard("", null, null, null, LanguagePick.Pick.ENGLISH)
                decide(id)
            }
            return
        }
        val ms = SystemClock.elapsedRealtime() - started
        if (ms > SLOW_MS) trouble("The speech models are too slow on this phone (${ms / 1000.0} s for one sentence)") else troubles.set(0)
        main.post {
            if (!running) return@post
            val p = pending[id] ?: return@post
            p.model = heard
            p.modelMs = ms
            val which = if (heard.picked == LanguagePick.Pick.TELUGU) "Telugu model" else "English model"
            onNote("$which: \u201C${heard.text.trim()}\u201D (${p.audioSeconds} s of speech, written in $ms ms" +
                (heard.english?.let { e -> heard.telugu?.let { t -> "; English ${e.ms} ms, Telugu ${t.ms} ms" } } ?: "") + ")" +
                (heard.other?.let { ", other model heard \u201C$it\u201D" } ?: ""))
            if (!p.phoneDone) main.postDelayed({ decide(id, waited = true) }, PHONE_WAIT_MS)
            decide(id)
        }
    }

    /** Main thread. Once the model has answered, and the phone has too or the wait is over: act on the better one. */
    private fun decide(id: Int, waited: Boolean = false) {
        val p = pending[id] ?: return
        if (p.decided || !running) return
        val model = p.model ?: return
        if (!p.phoneDone && !waited) return
        p.decided = true
        pending.remove(id)
        val phoneText = if (p.phoneDone) p.phone?.text.orEmpty() else null
        val known = bias.flatMap { com.spacejump.app.agent.Words.of(it) }.toSet()
        val choice = com.spacejump.app.stt.core.TwoEars.choose(
            model.text, phoneText, model.picked == LanguagePick.Pick.TELUGU, known,
        )
        if (phoneText != null && choice.other != null) {
            onNote("Using the ${if (choice.from == com.spacejump.app.stt.core.TwoEars.From.PHONE) "phone recognizer's" else "model's"} words: ${choice.why}")
        }
        val text = choice.text.trim()
        if (text.isEmpty()) {
            onFinal("", emptyList())
            return
        }
        if (ownVoice(text)) {
            onNote("Ignored while speaking: $text")
            return
        }
        onFinal(text, listOfNotNull(choice.other, model.other).distinct().filter { it != text })
    }

    private fun trouble(reason: String) {
        main.post { if (running) onNote(reason) }
        if (troubles.incrementAndGet() >= SLOW_OR_FAILED_LIMIT) giveUp(reason)
    }

    override fun stop() {
        if (!running) return
        running = false
        mic?.close()
        mic = null
        endpointer.reset()
        pending.clear()
        main.removeCallbacksAndMessages(null)
        // Give the memory back once listening ends.
        worker.execute { SttEngine.closeAll() }
        worker.shutdown()
    }
}
