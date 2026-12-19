package com.spacejump.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Listens continuously with Android's own speech recognizer. Each sentence arrives as a stream
 * of partial transcripts, then one final transcript.
 *
 * On Android 13 and newer it first tries one long "segmented" session that hands back each
 * sentence without stopping, so nothing said between sentences is lost. If the phone's
 * recognizer doesn't support that, it falls back to starting again after every sentence.
 * Must be created and used on the main thread.
 */
class SpeechListener(
    private val context: Context,
    private val language: String,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onProblem: (String) -> Unit,
    /** The microphone heard a voice start, before any words are known. */
    private val onVoice: () -> Unit = {},
) {
    private companion object {
        /** How long one segmented session runs before it is started again. */
        const val SEGMENT_SESSION_MS = 60_000L
        const val VOICE_EVERY_MS = 700L
    }

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var heardInSentence = false
    /** Whether to try a segmented session; switched off for good if the recognizer refuses one. */
    private var segmented = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    private var segmentStartedAt = 0L
    private var segmentResults = 0
    private var partialsInSegment = false
    private var segmentsWithoutPartials = 0
    private var lastVoiceAt = 0L

    fun start() {
        if (running) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onProblem("No speech recognizer is available on this phone")
            return
        }
        running = true
        create()
        listen()
    }

    fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
    }

    private fun create() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).also { it.setRecognitionListener(listener) }
    }

    private fun listen() {
        if (!running) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            if (language.isNotBlank()) putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            if (segmented && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, SEGMENT_SESSION_MS)
            }
        }
        heardInSentence = false
        segmentStartedAt = android.os.SystemClock.elapsedRealtime()
        segmentResults = 0
        try {
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            restart(600, recreate = true)
        }
    }

    private fun restart(delayMs: Long, recreate: Boolean) {
        if (!running) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (!running) return@postDelayed
            if (recreate) create()
            listen()
        }, delayMs)
    }

    private fun voice() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastVoiceAt < VOICE_EVERY_MS) return
        lastVoiceAt = now
        onVoice()
    }

    private fun firstResult(bundle: Bundle?): String =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = voice()

        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        override fun onPartialResults(partialResults: Bundle?) {
            val text = firstResult(partialResults)
            if (text.isNotBlank()) {
                heardInSentence = true
                partialsInSegment = true
                onPartial(text)
            }
        }

        override fun onResults(results: Bundle?) {
            val text = firstResult(results)
            if (text.isNotBlank() || heardInSentence) onFinal(text)
            heardInSentence = false
            restart(0, recreate = false)
        }

        /** One sentence of a segmented session: the session keeps listening. */
        override fun onSegmentResults(segmentResults: Bundle) {
            val text = firstResult(segmentResults)
            if (text.isNotBlank() || heardInSentence) onFinal(text)
            heardInSentence = false
            this@SpeechListener.segmentResults++
            // Stopping on interruptions needs the words as they come. Without them, use the classic way.
            segmentsWithoutPartials = if (partialsInSegment) 0 else segmentsWithoutPartials + 1
            partialsInSegment = false
            if (segmentsWithoutPartials >= 2 && segmented) {
                segmented = false
                recognizer?.cancel()
                restart(0, recreate = true)
            }
        }

        override fun onEndOfSegmentedSession() {
            restart(0, recreate = false)
        }

        override fun onError(error: Int) {
            if (heardInSentence) onFinal("")
            heardInSentence = false
            // A recognizer that can't do segmented sessions fails straight away: stop asking for one.
            val quick = android.os.SystemClock.elapsedRealtime() - segmentStartedAt < 1500
            if (segmented && segmentResults == 0 && quick &&
                error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            ) {
                segmented = false
                restart(0, recreate = true)
                return
            }
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> restart(0, recreate = false)
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> restart(400, recreate = true)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    onProblem("Microphone permission is missing")
                    stop()
                }
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> {
                    onProblem("Speech recognition needs the network right now")
                    restart(1500, recreate = true)
                }
                else -> restart(500, recreate = true)
            }
        }
    }
}
