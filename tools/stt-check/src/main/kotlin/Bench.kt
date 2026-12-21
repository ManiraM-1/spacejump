import com.spacejump.app.stt.core.Endpointer
import com.spacejump.app.stt.core.LanguagePick
import com.spacejump.app.stt.core.ModelCatalog
import com.spacejump.app.stt.core.Recognizer
import com.spacejump.app.stt.core.Score
import com.spacejump.app.stt.core.SentenceFinder
import com.spacejump.app.stt.core.SileroVad
import com.spacejump.app.stt.core.VadEndpointer
import java.io.File

/**
 * Usage: stt-check bench <models dir> <bench dir>
 * The bench dir holds one folder per set (en_*, te_*), each with NNN.wav (16 kHz mono, words
 * between 0.5 s of quiet before and 1 s after) and NNN.txt (what was said). Scores how each
 * sentence finder finds the sentence and how each model writes it down.
 */
fun bench(models: File, benchDir: File) {
    val vadFile = File(models, "silero-vad/silero_vad.onnx")
    val open = LinkedHashMap<ModelCatalog.Entry, Recognizer>()
    for (entry in ModelCatalog.all) {
        val dir = File(models, entry.id)
        if (dir.exists()) open[entry] = ModelCatalog.open(entry, dir, 4)
    }
    val finders = linkedMapOf<String, () -> SentenceFinder>("loudness" to { Endpointer(endSilenceMs = 600) })
    if (vadFile.exists()) finders["silero-vad"] = { VadEndpointer(SileroVad(vadFile), endSilenceMs = 600) }

    val sets = benchDir.listFiles { f -> f.isDirectory }!!.sortedBy { it.name }
    for (set in sets) {
        val clips = set.listFiles { f -> f.name.endsWith(".wav") }!!.sortedBy { it.name }
        if (clips.isEmpty()) continue
        val telugu = set.name.startsWith("te")
        println("\n### ${set.name}: ${clips.size} clips")
        // Sentence finders.
        val segmentsBy = HashMap<String, List<FloatArray>>()
        for ((name, make) in finders) {
            var found = 0
            var split = 0
            var missed = 0
            val delays = ArrayList<Long>()
            for (clip in clips) {
                val audio = readWav(clip)
                val finder = make()
                val pieces = ArrayList<FloatArray>()
                val wordsEndMs = (audio.size / 16 - 1000).toLong()
                var firstEndMs = -1L
                val frames = audio.size / Endpointer.FRAME
                for (i in 0 until frames) {
                    val e = finder.feed(audio.copyOfRange(i * Endpointer.FRAME, (i + 1) * Endpointer.FRAME))
                    if (e is Endpointer.Event.Sentence) {
                        pieces.add(e.audio)
                        firstEndMs = (i + 1) * 20L
                    }
                }
                // Two more seconds of quiet: a finder that never ends counts as missed.
                if (finder.speaking) {
                    for (i in 0 until 100) {
                        val e = finder.feed(FloatArray(Endpointer.FRAME))
                        if (e is Endpointer.Event.Sentence) {
                            pieces.add(e.audio)
                            firstEndMs = wordsEndMs + 1000 + (i + 1) * 20L
                        }
                    }
                }
                when {
                    pieces.isEmpty() -> missed++
                    pieces.size > 1 -> split++
                    else -> found++
                }
                if (pieces.isNotEmpty()) delays.add(firstEndMs - wordsEndMs)
                segmentsBy[name + "/" + clip.name] = pieces
            }
            println("finder $name: one sentence $found, split $split, missed $missed; ended ${avg(delays)} ms after the words on average")
        }
        val finder = if ("silero-vad" in finders) "silero-vad" else "loudness"
        // Models, on what the finder handed over (as the app does).
        val heardBy = HashMap<String, MutableList<String>>()
        val sureBy = HashMap<String, MutableList<Float>>()
        for ((entry, r) in open) {
            if (telugu && entry.language == "en" && entry != ModelCatalog.ENGLISH_TINY) continue
            val exact = ArrayList<Double>()
            val sound = ArrayList<Double>()
            val ms = ArrayList<Long>()
            val heard = ArrayList<String>()
            val sure = ArrayList<Float>()
            for ((i, clip) in clips.withIndex()) {
                val want = File(clip.path.removeSuffix(".wav") + ".txt").readText().trim()
                val pieces = segmentsBy["$finder/${clip.name}"].orEmpty()
                val started = System.nanoTime()
                val parts = pieces.map { r.recognize(it) }
                val text = parts.joinToString(" ") { it.text }.trim()
                sure.add(if (parts.isEmpty()) 0f else parts.map { it.confidence }.average().toFloat())
                ms.add((System.nanoTime() - started) / 1_000_000)
                heard.add(text)
                val s = Score.wer(want, text)
                exact.add(s.exact)
                sound.add(s.bySound)
                if (i < 3) println("  ${entry.id} ${clip.name}: want \"$want\" | heard \"$text\"")
            }
            heardBy[entry.id] = heard
            sureBy[entry.id] = sure
            println("  confidence ${entry.id}: " + sure.sorted().let { l -> if (l.isEmpty()) "-" else "min %.2f, median %.2f, max %.2f".format(l.first(), l[l.size / 2], l.last()) })
            println("model ${entry.id}: word errors ${pct(exact)} (by sound ${pct(sound)}), ${avg(ms)} ms per sentence")
        }
        // Auto: which model's text it would use.
        val en = heardBy[ModelCatalog.ENGLISH_TINY.id]
        val te = heardBy[ModelCatalog.TELUGU.id]
        if (en != null && te != null) {
            val ends = te.map { com.spacejump.app.stt.core.LanguagePick.consonantEndings(it) }.sorted()
            if (ends.isNotEmpty()) println("  telugu text words ending in a consonant: min %.2f, median %.2f, max %.2f".format(ends.first(), ends[ends.size / 2], ends.last()))
            val enSure = sureBy[ModelCatalog.ENGLISH_TINY.id]!!
            val teSure = sureBy[ModelCatalog.TELUGU.id]!!
            val rightBy = en.indices.count { i ->
                val pick = LanguagePick.pick(en[i], te[i], enSure[i], teSure[i])
                (pick == LanguagePick.Pick.TELUGU) == telugu
            }
            println("auto (with confidence) picked the right model for $rightBy of ${en.size}")
            for (i in en.indices) {
                features.add(Feature(telugu, en[i], te[i], enSure[i], teSure[i]))
            }
            for (i in 0 until minOf(6, en.size)) println("    %.2f %.2f %.2f | %s".format(enSure[i], teSure[i], ends.getOrNull(0)?.let { com.spacejump.app.stt.core.LanguagePick.consonantEndings(te[i]) } ?: 0f, te[i].take(60)))
            val right = en.indices.count { i ->
                val pick = LanguagePick.pick(en[i], te[i])
                (pick == LanguagePick.Pick.TELUGU) == telugu
            }
            println("auto picked the right model for $right of ${en.size}")
        }
    }
}

class Feature(val telugu: Boolean, val en: String, val te: String, val enSure: Float, val teSure: Float) {
    val cons = com.spacejump.app.stt.core.LanguagePick.consonantEndings(te)
    val words = LanguagePick.pick(en, te) == LanguagePick.Pick.TELUGU
}

val features = ArrayList<Feature>()

/** Tries candidate Auto rules on every clip and prints how often each is right. */
fun tryRules() {
    if (features.isEmpty()) return
    val rules = LinkedHashMap<String, (Feature) -> Boolean>()
    rules["current"] = { f -> LanguagePick.pick(f.en, f.te, f.enSure, f.teSure) == LanguagePick.Pick.TELUGU }
    rules["words only"] = { f -> f.words }
    for (t in listOf(0.1f, 0.2f, 0.3f, 0.4f, 0.5f)) rules["te-en > $t"] = { f -> f.teSure - f.enSure > t }
    for (t in listOf(-0.15f, -0.2f, -0.25f, -0.3f, -0.4f)) rules["te > $t"] = { f -> f.teSure > t }
    for (w in listOf(0.5f, 1f, 2f)) for (t in listOf(0f, 0.1f, 0.2f, 0.3f)) {
        rules["te-en-$w*cons > $t"] = { f -> f.teSure - f.enSure - w * f.cons > t }
    }
    for (w in listOf(1f, 2f)) for (t in listOf(-0.3f, -0.4f, -0.5f, -0.6f)) {
        rules["te-$w*cons > $t"] = { f -> f.teSure - w * f.cons > t }
    }
    val en = features.count { !it.telugu }
    val te = features.count { it.telugu }
    println("\n### Auto rules on ${features.size} clips ($en English, $te Telugu)")
    for ((name, rule) in rules) {
        val enRight = features.count { !it.telugu && !rule(it) }
        val teRight = features.count { it.telugu && rule(it) }
        println("rule %-26s English %d/%d, Telugu %d/%d, total %d".format(name, enRight, en, teRight, te, enRight + teRight))
    }
}

private fun avg(values: List<Long>): Long = if (values.isEmpty()) 0 else values.sum() / values.size
private fun pct(values: List<Double>): String = if (values.isEmpty()) "-" else "%.1f%%".format(values.average() * 100)
