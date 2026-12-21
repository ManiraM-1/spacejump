package com.spacejump.app.stt.core

import java.io.File

/**
 * The speech models this test build can download. None of them is inside the app: each is
 * fetched from Hugging Face the first time it's wanted, at a fixed revision, and can be deleted.
 */
object ModelCatalog {

    enum class Kind { MOONSHINE, CONFORMER_CTC }

    class Entry(
        val id: String,
        val label: String,
        /** "en" or "te". */
        val language: String,
        val kind: Kind,
        val licence: String,
        /** Base address of the files, ending in "/". */
        val base: String,
        /** Files to fetch, with their approximate size in MB (shown before downloading). */
        val files: List<Pair<String, Int>>,
        val note: String,
    ) {
        val sizeMb: Int get() = files.sumOf { it.second }
        fun url(file: String) = base + file
    }

    val ENGLISH_TINY = Entry(
        id = "moonshine-tiny-en",
        label = "Moonshine Streaming Tiny (English)",
        language = "en",
        kind = Kind.MOONSHINE,
        licence = "MIT",
        base = "https://huggingface.co/felixem/moonshine-streaming-tiny-optimized/resolve/62de9611040d681e1434acf9d8b8989d88baa2b6/onnx_int8/",
        files = listOf(
            "encoder_model_int8.onnx" to 10,
            "decoder_model_int8.onnx" to 36,
            "decoder_with_past_model_int8.onnx" to 34,
            "tokenizer.json" to 4,
        ),
        note = "34M parameters, about 12% word errors on standard English tests",
    )

    val ENGLISH_SMALL = Entry(
        id = "moonshine-small-en",
        label = "Moonshine Streaming Small (English)",
        language = "en",
        kind = Kind.MOONSHINE,
        licence = "MIT",
        base = "https://huggingface.co/Immortalizer/moonshine-streaming-small-onnx/resolve/64ebc81403e04e7810c557615f4119717a6ae88f/",
        files = listOf(
            "encoder_model_quantized.onnx" to 75,
            "decoder_model_merged_quantized.onnx" to 151,
            "tokenizer.json" to 4,
        ),
        note = "123M parameters, about 7.8% word errors on standard English tests",
    )

    val TELUGU = Entry(
        id = "indicconformer-te",
        label = "IndicConformer (Telugu)",
        language = "te",
        kind = Kind.CONFORMER_CTC,
        licence = "MIT (AI4Bharat model), Apache 2.0 (this compressed pack)",
        base = "https://huggingface.co/nmukthap/vertexvoice-indic/resolve/10c4d4be11a187fc515840f290b6a11d9d66412f/te/",
        files = listOf(
            "model.int8.opt.onnx" to 1,
            "model.int8.opt.onnx.data" to 136,
            "vocab.txt" to 0,
            "mel_filters.json" to 0,
            "hanning_window.json" to 0,
        ),
        note = "AI4Bharat's Telugu model, trained on Indian speech; writes English words in Telugu letters",
    )

    val all = listOf(ENGLISH_TINY, ENGLISH_SMALL, TELUGU)

    fun byId(id: String): Entry? = all.firstOrNull { it.id == id }

    /** Opens the model in [dir], which holds the entry's files. */
    fun open(entry: Entry, dir: File, threads: Int): Recognizer = when (entry.kind) {
        Kind.CONFORMER_CTC -> ConformerCtc(dir, threads)
        Kind.MOONSHINE -> {
            val names = entry.files.map { it.first }
            Moonshine(
                encoder = File(dir, names.first { it.startsWith("encoder") }),
                decoder = File(dir, names.first { it.startsWith("decoder") && !it.contains("with_past") }),
                decoderWithPast = names.firstOrNull { it.contains("with_past") }?.let { File(dir, it) },
                tokenizer = File(dir, "tokenizer.json"),
                threads = threads,
            )
        }
    }
}
