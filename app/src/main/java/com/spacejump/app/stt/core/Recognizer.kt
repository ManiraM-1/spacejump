package com.spacejump.app.stt.core

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File

/** A speech model that turns one finished sentence of 16 kHz audio into text. */
interface Recognizer : Closeable {
    fun transcribe(audio: FloatArray): String
}

internal object Ort {
    val env: OrtEnvironment by lazy { OrtEnvironment.getEnvironment() }

    fun session(file: File, threads: Int): OrtSession {
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(threads)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            // Keeps memory close to the model's own size instead of a large reserved pool.
            setCPUArenaAllocator(false)
            setMemoryPatternOptimization(false)
        }
        return env.createSession(file.absolutePath, options)
    }
}
