package com.spacejump.app.toy

internal enum class Eyes { OPEN, HAPPY, OUT }

internal enum class Mouth { SMILE, FLAT, SMIRK, WAVY, OPEN, WIDE, ROUND }

/**
 * How the toy holds itself at one moment: angles in radians, lengths in the toy's own units (it is
 * about 2 units tall). The numbers blend smoothly from one pose to another; the eyes, the mouth
 * and the smoke switch.
 */
internal class Pose(
    val v: FloatArray = REST.copyOf(),
    var eyes: Eyes = Eyes.OPEN,
    var mouth: Mouth = Mouth.SMILE,
    /** Seconds since the jetpack began to smoke, or below zero for no smoke. */
    var smoke: Float = -1f,
    /** The flame's own clock, for its flicker. */
    var clock: Float = 0f,
) {
    operator fun get(i: Int) = v[i]
    operator fun set(i: Int, x: Float) {
        v[i] = x
    }

    fun put(i: Int, a: Float, b: Float, c: Float): Pose {
        v[i] = a; v[i + 1] = b; v[i + 2] = c
        return this
    }

    fun put(i: Int, a: Float, b: Float): Pose {
        v[i] = a; v[i + 1] = b
        return this
    }

    fun with(i: Int, a: Float): Pose {
        v[i] = a
        return this
    }

    fun face(eyes: Eyes? = null, mouth: Mouth? = null): Pose {
        if (eyes != null) this.eyes = eyes
        if (mouth != null) this.mouth = mouth
        return this
    }

    fun copy() = Pose(v.copyOf(), eyes, mouth, smoke, clock)

    companion object {
        const val X = 0; const val Y = 1; const val Z = 2; const val YAW = 3
        const val FALL = 4; const val SPIN = 5; const val PITCH = 6
        /** How high the point is that a fall turns around. */
        const val PIVOT = 7
        /** 1 keeps the lowest part of the body on the floor. */
        const val GROUND = 8
        const val FLAME = 9
        /** Squash (below 1) and stretch (above 1). */
        const val SQUASH = 10
        const val BODY_X = 11; const val BODY_Y = 12; const val BODY_Z = 13
        const val LEAN = 14; const val TILT = 15; const val TWIST = 16
        const val HEAD_NOD = 17; const val HEAD_TILT = 18; const val HEAD_TURN = 19
        const val ARM_L = 20; const val ARM_R = 23
        const val ELBOW_L = 26; const val ELBOW_R = 29
        const val FOOT_L = 32; const val FOOT_R = 35
        const val TOE_L = 38; const val TOE_R = 39
        const val FOOT_TURN_L = 40; const val FOOT_TURN_R = 41
        const val HAIR = 42
        const val BLINK = 44
        const val LOOK = 45
        const val BROW = 47
        /** How wide open the eyes are. */
        const val WIDE = 48
        const val COUNT = 49

        /** Standing, arms down. */
        val REST = FloatArray(COUNT).also {
            it[PIVOT] = 0.45f; it[FLAME] = 0.6f; it[SQUASH] = 1f; it[WIDE] = 1f
            it[FOOT_TURN_L] = 0.22f; it[FOOT_TURN_R] = 0.22f
            for (arm in intArrayOf(ARM_L, ARM_R)) { it[arm] = 0.145f; it[arm + 1] = -0.05f; it[arm + 2] = -0.27f }
            for (elbow in intArrayOf(ELBOW_L, ELBOW_R)) { it[elbow] = 0.075f; it[elbow + 1] = 0.03f; it[elbow + 2] = 0.02f }
        }

        fun blend(a: Pose, b: Pose, k: Float): Pose {
            val near = if (k < 0.5f) a else b
            return Pose(FloatArray(COUNT) { a.v[it] + (b.v[it] - a.v[it]) * k }, near.eyes, near.mouth, near.smoke, near.clock)
        }
    }
}

/**
 * Key poses at set times, with a smooth path between them that never swings past a key. Each key
 * keeps what the one before it set, so a key only names what changes.
 */
internal class Track(vararg keys: Pair<Float, Pose.() -> Unit>) {
    private val at = FloatArray(keys.size) { keys[it].first }
    private val poses: List<Pose> = buildList {
        var last = Pose()
        for ((_, change) in keys) {
            last = last.copy().apply(change)
            add(last)
        }
    }
    private val slopes: Array<FloatArray> = Array(Pose.COUNT) { i -> slopes(i) }

    private fun slopes(i: Int): FloatArray {
        val n = at.size
        val gap = FloatArray(n - 1) { at[it + 1] - at[it] }
        val rise = FloatArray(n - 1) { (poses[it + 1].v[i] - poses[it].v[i]) / gap[it] }
        if (n == 2) return floatArrayOf(rise[0], rise[0])
        return FloatArray(n) { k ->
            when (k) {
                0 -> end(gap[0], gap[1], rise[0], rise[1])
                n - 1 -> end(gap[n - 2], gap[n - 3], rise[n - 2], rise[n - 3])
                else -> {
                    val a = rise[k - 1]
                    val b = rise[k]
                    if (a * b <= 0f) 0f else {
                        val w1 = 2 * gap[k] + gap[k - 1]
                        val w2 = gap[k] + 2 * gap[k - 1]
                        (w1 + w2) / (w1 / a + w2 / b)
                    }
                }
            }
        }
    }

    private fun end(h0: Float, h1: Float, m0: Float, m1: Float): Float {
        val d = ((2 * h0 + h1) * m0 - h0 * m1) / (h0 + h1)
        return when {
            sign(d) != sign(m0) -> 0f
            sign(m0) != sign(m1) && kotlin.math.abs(d) > 3 * kotlin.math.abs(m0) -> 3 * m0
            else -> d
        }
    }

    private fun sign(x: Float) = if (x > 0) 1 else if (x < 0) -1 else 0

    fun pose(time: Float): Pose {
        val t = time.coerceIn(at.first(), at.last())
        var k = 0
        while (k < at.size - 2 && t >= at[k + 1]) k++
        val h = at[k + 1] - at[k]
        val s = (t - at[k]) / h
        val a = poses[k].v
        val b = poses[k + 1].v
        val s2 = s * s
        val s3 = s2 * s
        val v = FloatArray(Pose.COUNT) { i ->
            if (a[i] == b[i] && slopes[i][k] == 0f && slopes[i][k + 1] == 0f) a[i]
            else (2 * s3 - 3 * s2 + 1) * a[i] + (s3 - 2 * s2 + s) * h * slopes[i][k] + (3 * s2 - 2 * s3) * b[i] + (s3 - s2) * h * slopes[i][k + 1]
        }
        val face = poses[at.indexOfLast { it <= time + 1e-6f }.coerceAtLeast(0)]
        return Pose(v, face.eyes, face.mouth)
    }
}
