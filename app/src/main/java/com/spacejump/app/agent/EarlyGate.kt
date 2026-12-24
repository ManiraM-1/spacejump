package com.spacejump.app.agent

/**
 * Decides whether the brain may start planning while Gemini is still listening.
 *
 * Planning early costs one more request each time the plan has to be made again, and on the free
 * brain both requests use the same Google key. So early planning has to earn its place: it stops
 * when Google shows any sign of trouble, and rests when the early plans keep being thrown away.
 * While it's off, listening and thinking run one after the other, exactly as before.
 */
class EarlyGate(
    /** The brain and Gemini's hearing use the same free Google key. */
    private val sharedKey: Boolean,
    /** Why this session never plans early (a costly model), or null when it may. */
    private val never: String? = null,
    private val clock: () -> Long,
) {
    companion object {
        /** On a shared free key: with this many requests in the last minute, one more isn't risked. */
        const val MAX_A_MINUTE = 12
        /** This many early plans thrown away in a row: rest for [REST_MS]. */
        const val MISSES_TO_REST = 3
        const val REST_MS = 5 * 60_000L
        /** Hearing this much slower than usual while the brain plans too, twice in a row, is a sign of crowding. */
        const val CROWDED = 1.5
        private const val MINUTE_MS = 60_000L
        private const val KEEP = 8
        private const val SLOW_WITHOUT_USUAL_MS = 3000L
    }

    private val asked = ArrayDeque<Long>()
    private val alone = ArrayDeque<Long>()
    private var crowdedInARow = 0
    private var missesInARow = 0
    private var restUntil = 0L
    private var off: String? = never

    /** One request went out, to the brain or to Gemini's hearing. */
    fun asked() {
        asked.addLast(clock())
        while (asked.isNotEmpty() && clock() - asked.first() > MINUTE_MS) asked.removeFirst()
    }

    /** Null when planning early is fine now, otherwise why not. */
    fun closed(): String? {
        off?.let { return it }
        if (clock() < restUntil) return "the last few early plans didn't fit, so this rests a while"
        if (sharedKey && asked.count { clock() - it <= MINUTE_MS } >= MAX_A_MINUTE) return "saving your free Google requests this minute"
        return null
    }

    /** Gemini's hearing of a sentence ended, [together] with an early plan or on its own. A line for the log when that changes things. */
    fun heard(ear: SecondEar, together: Boolean): String? {
        if (off != null) return null
        if (sharedKey && ear.quotaUsedUp) return turnOff("Google's free limit was reached")
        if (!ear.answered && !ear.slow) return null
        if (!together) {
            if (ear.answered) {
                alone.addLast(ear.ms)
                while (alone.size > KEEP) alone.removeFirst()
            }
            return null
        }
        if (!sharedKey) return null
        if (ear.slow) return turnOff("Gemini was too slow while the brain was planning too")
        val usual = if (alone.size >= 2) alone.sorted()[alone.size / 2] else null
        val crowded = if (usual != null) ear.ms > usual * CROWDED else ear.ms > SLOW_WITHOUT_USUAL_MS
        crowdedInARow = if (crowded) crowdedInARow + 1 else 0
        return if (crowdedInARow >= 2) turnOff("Gemini heard slower while the brain was planning too") else null
    }

    /** The early request itself was turned down for a limit. */
    fun refused(): String? = if (off == null && sharedKey) turnOff("Google's free limit was reached") else null

    fun kept() {
        missesInARow = 0
    }

    fun thrownAway() {
        if (++missesInARow >= MISSES_TO_REST) {
            missesInARow = 0
            restUntil = clock() + REST_MS
        }
    }

    private fun turnOff(why: String): String {
        off = why
        return "$why, so for this session SpaceJump listens first and thinks after, as before"
    }
}
