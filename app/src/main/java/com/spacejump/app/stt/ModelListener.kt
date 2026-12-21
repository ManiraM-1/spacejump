package com.spacejump.app.stt

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.spacejump.app.agent.Echo
import com.spacejump.app.speech.Listening
import com.spacejump.app.stt.core.Endpointer
import java.util.concurrent.Executors

/**
 * Listens with the downloaded on-device models instead of the phone's recognizer. It finds each
 * sentence by loudness, then the models write it down; there are no word-by-word partial
 * results. Callbacks run on the main thread, like [com.spacejump.app.speech.SpeechListener]'s.
 */
class ModelListener(
    private val context: Context,
    private val language: String,
    private val onFinal: (String, List<String>) -> Unit,
    private val onProblem: (String) -> Unit,
    private val onVoice: () -> Unit = {},
    private val onSpeechEnd: () -> Unit = {},
    private val onNote: (String) -> Unit = {},
    private val onBargeIn: () -> Unit = {},
) : Listening {
    override var bias: List<String> = emptyList()

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "SpaceJump-stt") }
    private val endpointer = Endpointer()
    private var mic: MicFrames? = null
    @Volatile private var running = false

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
                // Open the models before the first sentence, so it isn't slow.
                SttEngine.englishEntry(context)?.let { SttEngine.get(context, it) }
                SttEngine.teluguEntry(context)?.let { if (language != "en-IN") SttEngine.get(context, it) }
                main.post { onNote("On-device speech models ready (${SttEngine.nativeMb()} MB in use)") }
            } catch (e: Throwable) {
                main.post { onProblem("Couldn't open the speech models: ${e.message}") }
            }
        }
        val frames = MicFrames(onFrame = ::frame, onFailure = { reason -> main.post { onProblem("Microphone: $reason") } })
        try {
            frames.start()
            mic = frames
            onNote("Listening with on-device models (${frames.description})")
        } catch (e: Exception) {
            running = false
            onProblem("Microphone: ${e.message}")
        }
    }

    private fun frame(audio: FloatArray) {
        if (!running) return
        when (val event = endpointer.feed(audio)) {
            Endpointer.Event.VoiceStarted -> main.post { if (running && speaking == null) onVoice() }
            Endpointer.Event.Dropped -> main.post { if (running) onSpeechEnd() }
            is Endpointer.Event.Sentence -> {
                main.post { if (running) onSpeechEnd() }
                worker.execute { transcribe(event.audio) }
            }
            null -> Unit
        }
    }

    private fun transcribe(audio: FloatArray) {
        if (!running) return
        val started = SystemClock.elapsedRealtime()
        val heard = try {
            SttEngine.hear(context, language, audio)
        } catch (e: Throwable) {
            main.post { if (running) onNote("Speech model failed: ${e.message}") }
            return
        }
        val ms = SystemClock.elapsedRealtime() - started
        main.post {
            if (!running) return@post
            val text = heard.text.trim()
            if (text.isEmpty()) return@post
            if (ownVoice(text)) {
                onNote("Ignored while speaking: $text")
                return@post
            }
            val which = when (heard.picked) {
                com.spacejump.app.stt.core.LanguagePick.Pick.TELUGU -> "Telugu model"
                else -> "English model"
            }
            onNote("$which heard \u201C$text\u201D in $ms ms" + (heard.other?.let { ", other model: \u201C$it\u201D" } ?: ""))
            onFinal(text, listOfNotNull(heard.other))
        }
    }

    override fun stop() {
        running = false
        mic?.close()
        mic = null
        endpointer.reset()
        main.removeCallbacksAndMessages(null)
        // Give the memory back once the session ends.
        worker.execute { SttEngine.closeAll() }
        worker.shutdown()
    }
}
