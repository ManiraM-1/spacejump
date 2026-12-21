import com.spacejump.app.stt.core.LanguagePick
import com.spacejump.app.stt.core.ModelCatalog
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Usage: stt-check <models dir> <wav dir>
 * The models dir holds one folder per catalogue id with that model's files. Every 16 kHz mono
 * 16-bit WAV in the wav dir is transcribed by every model present, with timings and memory.
 */
fun main(args: Array<String>) {
    if (args[0] == "bench") {
        bench(File(args[1]), File(args[2]))
        tryRules()
        return
    }
    val models = File(args[0])
    val wavs = File(args[1]).listFiles { f -> f.name.endsWith(".wav") }!!.sortedBy { it.name }
    println("Memory before loading: ${rssMb()} MB")
    val open = LinkedHashMap<ModelCatalog.Entry, com.spacejump.app.stt.core.Recognizer>()
    for (entry in ModelCatalog.all) {
        val dir = File(models, entry.id)
        if (!dir.exists()) continue
        val before = rssMb()
        val started = System.nanoTime()
        try {
            val r = ModelCatalog.open(entry, dir, 4)
            if (r is com.spacejump.app.stt.core.Moonshine) {
                print(r.describe())
                r.debug = { println("    [${entry.id}] $it") }
            }
            open[entry] = r
            println("Opened ${entry.label} in ${(System.nanoTime() - started) / 1_000_000} ms, memory +${rssMb() - before} MB")
        } catch (e: Throwable) {
            println("FAILED to open ${entry.label}: $e")
            e.printStackTrace()
        }
    }
    for (wav in wavs) {
        val audio = readWav(wav)
        println("\n== ${wav.name} (%.1f s)".format(audio.size / 16_000.0))
        val heard = HashMap<String, String>()
        for ((entry, r) in open) {
            try {
                r.transcribe(audio) // warm up
                (r as? com.spacejump.app.stt.core.Moonshine)?.debug = null
                val started = System.nanoTime()
                val text = r.transcribe(audio)
                val ms = (System.nanoTime() - started) / 1_000_000
                heard[entry.language + entry.id] = text
                println("  ${entry.id}: \"$text\" ($ms ms)")
            } catch (e: Throwable) {
                println("  ${entry.id}: FAILED $e")
                e.printStackTrace()
            }
        }
        val en = heard.entries.firstOrNull { it.key.startsWith("en") }?.value
        val te = heard.entries.firstOrNull { it.key.startsWith("te") }?.value
        if (en != null && te != null) println("  auto pick: ${LanguagePick.pick(en, te, 0f)}")
    }
    println("\nMemory with all models open: ${rssMb()} MB")
}

fun rssMb(): Long {
    val status = File("/proc/self/status")
    if (!status.exists()) return 0
    val line = status.readLines().firstOrNull { it.startsWith("VmRSS:") } ?: return 0
    return line.filter { it.isDigit() }.toLong() / 1024
}

fun readWav(file: File): FloatArray {
    RandomAccessFile(file, "r").use { f ->
        val bytes = ByteArray(f.length().toInt())
        f.readFully(bytes)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var at = 12
        while (at + 8 <= bytes.size) {
            val id = String(bytes, at, 4)
            val size = b.getInt(at + 4)
            if (id == "fmt ") {
                require(b.getShort(at + 8).toInt() == 1 && b.getShort(at + 10).toInt() == 1 && b.getInt(at + 12) == 16_000 && b.getShort(at + 22).toInt() == 16) {
                    "${file.name} must be 16 kHz mono 16-bit PCM"
                }
            }
            if (id == "data") {
                val n = size / 2
                return FloatArray(n) { b.getShort(at + 8 + it * 2) / 32768f }
            }
            at += 8 + size + (size and 1)
        }
        error("${file.name} has no audio")
    }
}
