package com.spacejump.app.toy

import com.spacejump.app.toy.Pose.Companion.ARM_L
import com.spacejump.app.toy.Pose.Companion.ARM_R
import com.spacejump.app.toy.Pose.Companion.BLINK
import com.spacejump.app.toy.Pose.Companion.BODY_X
import com.spacejump.app.toy.Pose.Companion.BODY_Z
import com.spacejump.app.toy.Pose.Companion.BROW
import com.spacejump.app.toy.Pose.Companion.ELBOW_L
import com.spacejump.app.toy.Pose.Companion.ELBOW_R
import com.spacejump.app.toy.Pose.Companion.FALL
import com.spacejump.app.toy.Pose.Companion.FLAME
import com.spacejump.app.toy.Pose.Companion.FOOT_L
import com.spacejump.app.toy.Pose.Companion.FOOT_R
import com.spacejump.app.toy.Pose.Companion.FOOT_TURN_L
import com.spacejump.app.toy.Pose.Companion.FOOT_TURN_R
import com.spacejump.app.toy.Pose.Companion.GROUND
import com.spacejump.app.toy.Pose.Companion.HAIR
import com.spacejump.app.toy.Pose.Companion.HEAD_NOD
import com.spacejump.app.toy.Pose.Companion.HEAD_TILT
import com.spacejump.app.toy.Pose.Companion.HEAD_TURN
import com.spacejump.app.toy.Pose.Companion.LEAN
import com.spacejump.app.toy.Pose.Companion.LOOK
import com.spacejump.app.toy.Pose.Companion.PIVOT
import com.spacejump.app.toy.Pose.Companion.SPIN
import com.spacejump.app.toy.Pose.Companion.SQUASH
import com.spacejump.app.toy.Pose.Companion.TILT
import com.spacejump.app.toy.Pose.Companion.TOE_L
import com.spacejump.app.toy.Pose.Companion.TOE_R
import com.spacejump.app.toy.Pose.Companion.TWIST
import com.spacejump.app.toy.Pose.Companion.WIDE
import com.spacejump.app.toy.Pose.Companion.X
import com.spacejump.app.toy.Pose.Companion.YAW
import com.spacejump.app.toy.Pose.Companion.Z
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.withSign

/**
 * The little pilot's moves, each a pose for a time in seconds. They are plain formulas, so they
 * take no space and stay smooth at any frame rate.
 */
internal object Moves {
    const val HOORAY_S = 2.6f
    const val JUMP_S = 1.45f
    const val DANCE_S = 3.84f
    const val LAND_S = 0.75f
    /** The fall and the time spent on the floor. */
    const val FALL_S = 2.5f
    const val GET_UP_S = 1.7f

    private const val TAU = (2 * PI).toFloat()
    private fun rad(degrees: Float) = degrees * (PI / 180).toFloat()

    fun ease(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

    /** A straight line through ([at], [to]) pairs. */
    private fun line(t: Float, at: FloatArray, to: FloatArray): Float {
        if (t <= at[0]) return to[0]
        for (i in 1 until at.size) if (t <= at[i]) return to[i - 1] + (to[i] - to[i - 1]) * (t - at[i - 1]) / (at[i] - at[i - 1])
        return to.last()
    }

    private fun blink(t: Float, vararg at: Float): Float {
        var b = 0f
        for (x in at) {
            val d = abs(t - x)
            if (d < 0.11f) b = max(b, 1 - max(0f, d - 0.035f) / 0.075f)
        }
        return b.coerceIn(0f, 1f)
    }

    /** The first poses were made for longer arms: this fits them to the pilot. */
    private fun Pose.fitArms(): Pose {
        for (a in intArrayOf(ARM_L, ARM_R)) {
            v[a] *= 0.82f
            v[a + 2] *= if (v[a + 2] > 0) 1.12f else 0.95f
        }
        v[ELBOW_L] *= 0.85f
        v[ELBOW_R] *= 0.85f
        return this
    }

    private fun Pose.arms(x: Float, y: Float, z: Float): Pose = put(ARM_L, x, y, z).put(ARM_R, x, y, z)
    private fun Pose.armsUp(): Pose = arms(0.47f, -0.12f, 0.58f).put(ELBOW_L, 0.13f, -0.02f, -0.07f).put(ELBOW_R, 0.13f, -0.02f, -0.07f)
    private fun Pose.armsDown(): Pose = arms(0.145f, -0.05f, -0.27f).put(ELBOW_L, 0.075f, 0.03f, 0.02f).put(ELBOW_R, 0.075f, 0.03f, 0.02f)
    private fun Pose.flame(size: Float, t: Float, smoke: Float = -1f): Pose {
        v[FLAME] = size
        clock = t
        this.smoke = smoke
        return this
    }

    fun idle(t: Float): Pose {
        val w = TAU * t / 3f
        val b = sin(2 * w)
        return Pose().apply {
            v[YAW] = rad(-8f); v[SQUASH] = 1 + 0.012f * b; v[BODY_X] = 0.012f * sin(w); v[TILT] = 0.02f * sin(w)
            v[HEAD_TILT] = 0.045f * sin(w - 0.5f); v[HEAD_NOD] = 0.02f * sin(2 * w - 0.6f); v[BLINK] = blink(t % 4.2f, 1.9f)
            arms(0.18f + 0.008f * b, -0.05f, -0.27f + 0.012f * b)
        }.flame(0.55f, t)
    }

    /** Waiting for the user's yes: the pilot looks up at the card. */
    fun ask(t: Float): Pose = idle(t).apply {
        v[HEAD_NOD] -= 0.13f
        put(LOOK, 0.1f, 1f)
        v[BROW] = 0.8f
    }

    /** One hand at the chin, a foot tapping, the flame pulsing. */
    fun think(t: Float): Pose {
        val w = TAU * t / 2.8f
        val tap = max(0f, sin(4 * w)).pow(2)
        return Pose().apply {
            v[YAW] = rad(12f); v[BODY_X] = 0.045f + 0.012f * sin(w); v[TILT] = 0.06f
            v[HEAD_TILT] = -0.17f + 0.05f * sin(w); v[HEAD_TURN] = -0.10f; v[HEAD_NOD] = -0.02f + 0.02f * sin(2 * w)
            v[SQUASH] = 1 + 0.008f * sin(2 * w)
            put(ARM_R, -0.075f, -0.455f, 0.115f + 0.02f * tap).put(ELBOW_R, 0.235f, -0.10f, -0.13f)
            put(ARM_L, 0.075f, -0.06f, -0.225f).put(ELBOW_L, 0.215f, 0.07f, 0.03f)
            v[TOE_L] = -0.30f * max(0f, sin(4 * w + 0.4f))
            put(FOOT_L, 0.02f, -0.05f, 0f)
            put(LOOK, 0.75f + 0.25f * sin(w), 0.9f)
            put(HAIR, 0.3f * sin(2 * w), 0.15f)
            v[BLINK] = blink(t % 5.6f, 1.15f, 3.9f); v[BROW] = 0.5f + 0.3f * sin(w)
            mouth = Mouth.SMIRK
        }.flame(0.50f + 0.42f * (0.5f + 0.5f * sin(4 * w - 1)), t)
    }

    private val hoorayTrack = Track(
        0f to {},
        0.22f to { v[SQUASH] = 0.84f; v[BODY_Z] = -0.05f; v[LEAN] = 0.12f; arms(0.20f, 0.12f, -0.24f); v[HEAD_NOD] = 0.10f },
        0.36f to { v[SQUASH] = 1.12f; v[Z] = 0.16f; v[BODY_Z] = 0f; v[LEAN] = -0.04f; v[HEAD_NOD] = -0.10f; face(Eyes.HAPPY, Mouth.WIDE); armsUp() },
        0.56f to { v[SQUASH] = 1.03f; v[Z] = 0.46f; put(FOOT_L, 0.06f, -0.02f, -0.02f); put(FOOT_R, 0.06f, -0.02f, -0.02f); v[TOE_L] = 0.5f; v[TOE_R] = 0.5f },
        0.60f to { v[Z] = 0.465f },
        0.80f to { v[SQUASH] = 1.06f; v[Z] = 0.08f; put(FOOT_L, 0.03f, 0f, 0f); put(FOOT_R, 0.03f, 0f, 0f); v[TOE_L] = 0.1f; v[TOE_R] = 0.1f },
        0.90f to { v[SQUASH] = 0.85f; v[Z] = 0f; v[TOE_L] = 0f; v[TOE_R] = 0f; arms(0.50f, -0.12f, 0.44f) },
        1.06f to { v[SQUASH] = 1.05f; armsUp() },
        1.18f to { v[SQUASH] = 0.985f },
        1.30f to { v[SQUASH] = 1f },
    )

    fun hooray(t: Float): Pose {
        var p = hoorayTrack.pose(t)
        if (t > 1.06f) {
            val k = ease((t - 1.06f) / 0.25f) * (1 - ease((t - 2.05f) / 0.25f))
            val s = sin((t - 1.06f) * TAU * 2.1f)
            p[HEAD_TILT] += 0.09f * s * k; p[BODY_X] += 0.035f * s * k; p[TILT] += 0.05f * s * k
            p[ARM_L] += 0.07f * s * k; p[ARM_R] -= 0.07f * s * k
            p[SQUASH] *= 1 + 0.02f * abs(s) * k
        }
        if (t > 2.2f) p = Pose.blend(p, Pose(), ease((t - 2.2f) / 0.4f))
        p[YAW] = rad(-6f)
        p.fitArms()
        p[BROW] = 0.8f
        return p.flame(
            line(t, floatArrayOf(0f, 0.20f, 0.28f, 0.40f, 0.60f, 0.80f, 0.95f, 2.0f, 2.4f), floatArrayOf(0.5f, 0.25f, 1.3f, 2.0f, 1.5f, 0.8f, 0.7f, 0.75f, 0.55f)), t,
        )
    }

    private val fallTrack = Track(
        0f to { v[YAW] = rad(-6f) },
        0.16f to { v[TILT] = -0.13f; v[HEAD_TILT] = -0.12f; v[BODY_X] = -0.05f; put(ARM_L, 0.34f, -0.10f, 0.18f); put(ARM_R, 0.30f, -0.10f, -0.05f); v[WIDE] = 1.12f; face(mouth = Mouth.ROUND) },
        0.36f to { v[TILT] = 0.16f; v[HEAD_TILT] = 0.14f; v[BODY_X] = 0.06f; put(ARM_L, 0.34f, -0.10f, 0.10f); put(ARM_R, 0.34f, -0.10f, 0.36f); put(FOOT_L, 0f, 0f, 0.10f); v[TOE_L] = 0.3f },
        0.50f to { v[FALL] = rad(12f); put(ARM_L, 0.36f, -0.05f, 0.42f); put(ARM_R, 0.36f, -0.05f, 0.40f); put(FOOT_L, 0.05f, -0.05f, 0.16f); v[X] = -0.04f },
        0.70f to {
            v[FALL] = rad(55f); v[SPIN] = rad(-25f); v[X] = -0.40f; v[Z] = 0.10f; v[GROUND] = 1f; v[PIVOT] = 0.34f; v[TILT] = 0.05f; v[HEAD_TILT] = 0f
            put(FOOT_L, 0.12f, -0.12f, 0.20f); put(FOOT_R, 0.05f, -0.05f, 0.06f)
        },
        0.78f to {
            v[SQUASH] = 0.93f; put(ARM_L, 0.30f, -0.10f, 0.30f); put(ARM_R, 0.30f, -0.10f, 0.20f); put(FOOT_L, 0.14f, -0.20f, 0.30f); put(FOOT_R, 0.10f, -0.16f, 0.22f)
            v[WIDE] = 1f; face(Eyes.OUT, Mouth.WAVY); v[FALL] = rad(74f); v[SPIN] = rad(-38f); v[X] = -0.62f; v[Z] = 0f; v[PIVOT] = 0.30f; v[GROUND] = 1f
        },
        0.92f to { v[FALL] = rad(69f); v[Z] = 0.07f; v[SQUASH] = 1.03f; put(FOOT_L, 0.16f, -0.24f, 0.34f); put(FOOT_R, 0.14f, -0.22f, 0.30f) },
        1.08f to { v[FALL] = rad(74f); v[Z] = 0f; v[SQUASH] = 0.98f; put(ARM_L, 0.33f, -0.10f, 0.02f); put(ARM_R, 0.33f, -0.14f, 0.12f); put(FOOT_L, 0.15f, -0.18f, 0.18f); put(FOOT_R, 0.12f, -0.16f, 0.14f) },
        1.25f to {
            v[SQUASH] = 1f; put(FOOT_L, 0.15f, -0.06f, 0.06f); put(FOOT_R, 0.12f, -0.05f, 0.04f); v[TOE_L] = 0.2f; v[TOE_R] = 0.2f
            put(ARM_L, 0.32f, -0.12f, -0.08f); put(ARM_R, 0.34f, -0.16f, -0.02f); v[HEAD_TILT] = 0.03f; put(HAIR, -0.4f, -0.2f)
        },
    )

    private fun tumble(t: Float): Pose = fallTrack.pose(t).apply { if (t > 1.25f) v[HEAD_TILT] = 0.03f + 0.03f * sin((t - 1.25f) * 4) }

    /** Left and right swapped: the pilot falls to its left, so the hair points up and isn't squashed. */
    private fun Pose.mirrored(): Pose {
        for (i in intArrayOf(FALL, SPIN, X, TILT, HEAD_TILT, BODY_X, YAW, HEAD_TURN, TWIST, LOOK, HAIR)) v[i] = -v[i]
        fun swap(a: Int, b: Int, n: Int) = repeat(n) { k -> v[a + k] = v[b + k].also { v[b + k] = v[a + k] } }
        swap(ARM_L, ARM_R, 3); swap(ELBOW_L, ELBOW_R, 3); swap(FOOT_L, FOOT_R, 3); swap(TOE_L, TOE_R, 1); swap(FOOT_TURN_L, FOOT_TURN_R, 1)
        return this
    }

    /** Lying flat on the back of the jetpack, the feet a little lower. */
    private fun Pose.laid(): Pose {
        val q = ease(abs(v[FALL]) / rad(74f))
        v[FOOT_R] = v[FOOT_R] * (1 - q) - 0.05f * q; v[FOOT_R + 2] *= 1 - 0.55f * q
        v[FOOT_L] *= 1 - 0.45f * q; v[FOOT_L + 2] *= 1 - 0.3f * q
        v[SPIN] *= 0.30f
        v[FALL] *= 1 + 0.27f * q
        return this
    }

    /** Slips and lies on the floor with only smoke left. [slide] moves the landing spot, near an edge of the screen. */
    fun fall(t: Float, slide: Float = 0f): Pose = tumble(t).fitArms().mirrored().laid()
        .flame(line(t, floatArrayOf(0f, 0.3f, 0.5f, 0.72f), floatArrayOf(0.55f, 0.8f, 0.35f, 0f)), t, t - 0.74f)
        .apply { v[X] += slide * ease((t - 0.36f) / 0.42f) }

    fun getUp(t: Float, slide: Float = 0f, lay: Float = FALL_S): Pose {
        val down = tumble(2f)
        val p = if (t < 0.35f) {
            down.apply {
                face(Eyes.OPEN, Mouth.FLAT); v[BLINK] = blink(t, 0.05f, 0.24f); put(LOOK, -0.4f + t, 0.2f); put(FOOT_L, 0.14f, -0.06f, 0.06f)
            }
        } else {
            down.face(Eyes.OPEN, Mouth.FLAT).put(LOOK, 0f, 0.2f)
            val half = Pose().apply {
                v[YAW] = rad(-6f); v[FALL] = rad(20f); v[SPIN] = rad(-15f); v[X] = -0.22f; v[GROUND] = 1f; v[PIVOT] = 0.32f; v[SQUASH] = 0.92f
                put(ARM_L, 0.32f, -0.1f, -0.20f); put(ARM_R, 0.30f, -0.2f, 0.10f); put(FOOT_L, 0.04f, -0.1f, 0.05f); put(FOOT_R, 0.02f, -0.05f, 0f); mouth = Mouth.SMIRK
            }
            if (t < 0.70f) Pose.blend(down, half, ease((t - 0.35f) / 0.35f)) else {
                Pose.blend(half, Pose().with(YAW, rad(-6f)), ease((t - 0.70f) / 0.28f)).apply {
                    if (t > 0.86f) v[SQUASH] *= 1 - 0.09f * exp(-(t - 0.86f) * 9) * cos((t - 0.86f) * 26)
                    // A little shake of the head, then ready again.
                    if (t > 1f) v[HEAD_TURN] = 0.22f * sin((t - 1f) * TAU * 2.6f) * (1 - ease((t - 1.2f) / 0.3f))
                    v[BLINK] = blink(t, 1.42f)
                }
            }
        }
        return p.fitArms().mirrored().laid()
            .flame(line(t, floatArrayOf(0f, 0.9f, 1.0f, 1.1f, 1.25f, 1.6f), floatArrayOf(0f, 0f, 0.7f, 0.25f, 0.65f, 0.55f)), t, t + lay - 0.74f)
            .apply { v[X] += slide * (1 - ease((t - 0.35f) / 0.6f)) }
    }

    private const val STEP = 0.19f
    private const val STEP_S = 0.66f
    private const val ON_FLOOR = 0.55f
    /** How far the pilot gets each second while walking, so that the foot on the floor doesn't slide. */
    const val WALK_SPEED = 2 * STEP / (ON_FLOOR * STEP_S) * 0.8660254f

    /** Walks on the spot, turned to the left for [side] -1 and to the right for 1. The caller moves it along. */
    fun walk(t: Float, side: Int): Pose = Pose().apply {
        foot(t / STEP_S, FOOT_L, TOE_L)
        foot(t / STEP_S + 0.5f, FOOT_R, TOE_R)
        v[FOOT_TURN_L] = 0.05f; v[FOOT_TURN_R] = 0.05f
        val w = TAU * t / STEP_S
        val c = cos(w - 0.35f)
        val b = cos(2 * w - 1.4f)
        put(ARM_L, 0.16f, 0.21f * c - 0.04f, -0.25f); put(ARM_R, 0.16f, -0.21f * c - 0.04f, -0.25f)
        put(ELBOW_L, 0.07f, 0.07f, 0f); put(ELBOW_R, 0.07f, 0.07f, 0f)
        v[YAW] = rad(60f) * side; v[BODY_Z] = 0.022f * b + 0.006f; v[LEAN] = 0.08f; v[TWIST] = 0.10f * c; v[TILT] = 0.055f * sin(w - 0.35f)
        v[HEAD_TILT] = -0.05f * sin(w - 0.1f); v[HEAD_NOD] = -0.03f + 0.03f * cos(2 * w - 2.1f); v[HEAD_TURN] = -side * rad(24f); v[SQUASH] = 1 + 0.014f * b
        fitArms()
    }.flame(0.50f, t)

    private fun Pose.foot(turns: Float, foot: Int, toe: Int) {
        val u = turns - kotlin.math.floor(turns)
        val ahead: Float
        val up: Float
        if (u < ON_FLOOR) {
            val k = u / ON_FLOOR
            ahead = STEP - 2 * STEP * k
            up = 0f
            v[toe] = -0.22f * max(0f, 1 - k * 6) + 0.30f * max(0f, (k - 0.72f) / 0.28f)
        } else {
            val k = (u - ON_FLOOR) / (1 - ON_FLOOR)
            ahead = -STEP + 2 * STEP * ease(k)
            up = 0.12f * sin(PI.toFloat() * k).coerceAtLeast(0f).pow(0.9f)
            v[toe] = 0.30f * (1 - k) + 0.22f * sin(PI.toFloat() * k) * (1 - k) - 0.22f * k * k
        }
        put(foot, -0.045f, -ahead, up)
    }

    fun dance(t: Float): Pose {
        val beat = 1.92f
        val w = TAU * t / beat
        val s = sin(2 * w)
        val b = abs(cos(2 * w))
        val q = abs(s).pow(0.7f).withSign(s)
        val left = 0.5f + 0.5f * q
        val right = 1 - left
        val turn = sin(w)
        return Pose().apply {
            v[YAW] = rad(-6f) + 0.35f * turn; v[BODY_X] = 0.085f * q; v[TILT] = -0.15f * q; v[BODY_Z] = -0.05f * b
            v[SQUASH] = 1 - 0.045f * b + 0.02f * (1 - b)
            v[HEAD_TILT] = 0.20f * q; v[HEAD_NOD] = 0.07f * b - 0.02f; v[HEAD_TURN] = -0.18f * turn; v[TWIST] = 0.12f * q
            fun arm(i: Int, k: Float) = put(i, 0.10f + 0.36f * k, -0.24f + 0.08f * k, -0.16f + 0.68f * k)
            arm(ARM_L, left); arm(ARM_R, right)
            put(ELBOW_L, 0.17f - 0.05f * left, 0f, -0.05f * left); put(ELBOW_R, 0.17f - 0.05f * right, 0f, -0.05f * right)
            put(FOOT_L, 0.03f, 0f, 0.09f * max(0f, q).pow(1.5f)); put(FOOT_R, 0.03f, 0f, 0.09f * max(0f, -q).pow(1.5f))
            v[TOE_L] = 0.35f * max(0f, q); v[TOE_R] = 0.35f * max(0f, -q)
            face(if (t % beat < beat * 0.72f) Eyes.HAPPY else Eyes.OPEN, Mouth.OPEN)
            fitArms()
            v[BROW] = 0.6f
        }.flame(0.65f + 0.25f * abs(sin(2 * w)), t)
    }

    private val jumpTrack = Track(
        0f to {},
        0.24f to { v[SQUASH] = 0.80f; v[BODY_Z] = -0.07f; v[LEAN] = 0.16f; v[HEAD_NOD] = -0.10f; arms(0.22f, 0.20f, -0.22f); face(mouth = Mouth.FLAT) },
        0.36f to { v[SQUASH] = 1.15f; v[Z] = 0.20f; v[BODY_Z] = 0.02f; v[LEAN] = 0f; v[HEAD_NOD] = -0.12f; arms(0.34f, -0.05f, 0.20f); v[TOE_L] = 0.7f; v[TOE_R] = 0.7f; face(mouth = Mouth.OPEN) },
        0.60f to {
            v[SQUASH] = 1f; v[Z] = 0.70f; v[HEAD_NOD] = 0f; arms(0.42f, -0.08f, 0.34f); put(FOOT_L, 0.16f, -0.02f, 0.05f); put(FOOT_R, 0.16f, -0.02f, 0.05f)
            v[TOE_L] = 0.25f; v[TOE_R] = 0.25f; face(Eyes.HAPPY)
        },
        0.68f to { v[Z] = 0.70f },
        0.90f to {
            v[SQUASH] = 1.09f; v[Z] = 0.12f; put(FOOT_L, 0.05f, 0f, 0f); put(FOOT_R, 0.05f, 0f, 0f); v[TOE_L] = 0.1f; v[TOE_R] = 0.1f
            arms(0.40f, -0.05f, 0.30f); face(Eyes.OPEN)
        },
        0.99f to { v[SQUASH] = 0.80f; v[Z] = 0f; v[BODY_Z] = -0.05f; v[LEAN] = 0.12f; v[TOE_L] = 0f; v[TOE_R] = 0f; arms(0.36f, -0.10f, -0.10f) },
        1.14f to { v[SQUASH] = 1.05f; v[BODY_Z] = 0f; v[LEAN] = 0f; face(mouth = Mouth.SMILE); armsDown() },
        1.26f to { v[SQUASH] = 0.985f },
        1.38f to { v[SQUASH] = 1f; put(FOOT_L, 0f, 0f, 0f); put(FOOT_R, 0f, 0f, 0f) },
    )

    fun jump(t: Float): Pose = jumpTrack.pose(t).apply { v[YAW] = rad(-10f) }.fitArms().flame(
        line(t, floatArrayOf(0f, 0.22f, 0.30f, 0.45f, 0.62f, 0.85f, 1.0f, 1.4f), floatArrayOf(0.55f, 0.25f, 1.2f, 1.7f, 1.0f, 0.9f, 0.6f, 0.55f)), t,
    )

    /** Let go: the last part of a jump. */
    fun land(t: Float): Pose = jump(0.90f + t).apply { v[YAW] = rad(-8f) }

    /** Hanging from the finger by the hair. [swing] is how far the body trails behind, from -0.42 to 0.42. */
    fun held(t: Float, swing: Float): Pose {
        val w = TAU * t / 1.6f
        val s = sin(w)
        val k = sin(2 * w)
        return Pose().apply {
            v[YAW] = rad(-8f); v[Z] = HELD_UP; v[PIVOT] = HELD_BY; v[FALL] = -0.10f * s + swing; v[TILT] = -0.10f * sin(w - 0.9f); v[HEAD_TILT] = 0.05f * s; v[SQUASH] = 1.05f
            put(ARM_L, 0.36f, -0.10f, 0.12f + 0.10f * k); put(ARM_R, 0.36f, -0.10f, 0.12f - 0.10f * k)
            put(ELBOW_L, 0.12f, 0f, 0.05f); put(ELBOW_R, 0.12f, 0f, 0.05f)
            put(FOOT_L, 0.02f, -0.02f + 0.13f * k, -0.06f + 0.03f * k); put(FOOT_R, 0.02f, -0.02f - 0.13f * k, -0.06f - 0.03f * k)
            v[TOE_L] = 0.55f + 0.2f * k; v[TOE_R] = 0.55f - 0.2f * k
            v[WIDE] = 1.14f; mouth = Mouth.ROUND; put(LOOK, 0f, 1f)
            fitArms()
            v[BROW] = 0.9f
        }.flame(0.8f, t)
    }

    const val HELD_UP = 0.34f
    /** The point of the hair the finger holds, above the feet. */
    const val HELD_BY = 1.80f
}
