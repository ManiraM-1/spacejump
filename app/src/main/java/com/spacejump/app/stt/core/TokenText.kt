package com.spacejump.app.stt.core

import java.io.ByteArrayOutputStream

/** Turns token ids back into text. "▁" starts a new word; "<0x41>" tokens are raw UTF-8 bytes. */
class TokenText(private val pieces: Map<Int, String>, private val skip: Set<Int> = emptySet()) {

    fun decode(ids: List<Int>): String {
        val bytes = ByteArrayOutputStream()
        for (id in ids) {
            if (id in skip) continue
            val piece = pieces[id] ?: continue
            val byte = BYTE.matchEntire(piece)
            if (byte != null) bytes.write(byte.groupValues[1].toInt(16))
            else bytes.write(piece.replace(WORD, ' ').toByteArray(Charsets.UTF_8))
        }
        return bytes.toString("UTF-8").replace(Regex("\\s+"), " ").trim()
    }

    companion object {
        private const val WORD = '\u2581'
        private val BYTE = Regex("<0x([0-9A-Fa-f]{2})>")

        /** A Hugging Face tokenizer.json (as Moonshine ships it). */
        fun fromTokenizerJson(text: String): TokenText = TokenText(Json.vocab(text), Json.specialIds(text))

        /** One token per line, the line number being its id (as NeMo vocab.txt). Blank lines count. */
        fun fromLines(text: String): TokenText {
            val lines = text.split('\n').map { it.trimEnd('\r') }.let { if (it.isNotEmpty() && it.last().isEmpty()) it.dropLast(1) else it }
            return TokenText(lines.withIndex().associate { (i, t) -> i to t.substringBefore('\t').substringBefore(' ').ifEmpty { t } })
        }
    }
}

/** Greedy CTC: best token per frame, repeats merged, blanks dropped. */
object Ctc {
    fun greedy(logprobs: FloatArray, frames: Int, vocab: Int, blank: Int = vocab - 1): List<Int> {
        val out = ArrayList<Int>()
        var previous = -1
        for (t in 0 until frames) {
            var best = 0
            var bestScore = Float.NEGATIVE_INFINITY
            val base = t * vocab
            for (v in 0 until vocab) {
                val s = logprobs[base + v]
                if (s > bestScore) {
                    bestScore = s
                    best = v
                }
            }
            if (best != previous && best != blank) out.add(best)
            previous = best
        }
        return out
    }
}
