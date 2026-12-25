package com.spacejump.app.toy

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The parts of the shape file, in its order. */
internal enum class Part { BODY, HEAD, HAIR, HAND_L, HAND_R, FOOT_L, FOOT_R, BALL, FLAME }

/** The paints, numbered as in toy.frag. */
internal object Paint {
    const val HOODIE = 1f; const val WHITE = 3f; const val SOFT_LIME = 4f; const val TROUSERS = 6f; const val HAIR = 7f
    const val EYE = 8f; const val SPARKLE = 9f; const val CHEEK = 10f; const val MOUTH = 11f; const val TONGUE = 12f
}

/** One picture of the toy, ready to draw: where each part goes, and the bendy parts point by point. */
internal class Figure {
    val parts = Array(7) { Mat.identity() }
    val bend = FloatArray(2)
    class Ball(val place: FloatArray, val paint: Float)
    class Puff(val place: FloatArray, val thick: Float)
    val balls = ArrayList<Ball>()
    val flames = ArrayList<FloatArray>()
    val puffs = ArrayList<Puff>()
    /** The toy as 14 balls (x, y, z, radius) for its shadow on the floor. */
    val hides = FloatArray(56)

    /** Arms, legs, strings, brows, mouth: 8 floats a point (place, normal, shade, paint). */
    val points: FloatBuffer = ByteBuffer.allocateDirect(MAX_POINTS * 32).order(ByteOrder.nativeOrder()).asFloatBuffer()
    val corners: ShortBuffer = ByteBuffer.allocateDirect(MAX_POINTS * 12).order(ByteOrder.nativeOrder()).asShortBuffer()
    var count = 0
        private set

    fun clear() {
        balls.clear(); flames.clear(); puffs.clear()
        points.clear(); corners.clear()
        count = 0
    }

    fun point(p: FloatArray, n: FloatArray, shade: Float, paint: Float) {
        points.put(p).put(n).put(shade).put(paint)
        count++
    }

    fun triangle(a: Int, b: Int, c: Int) {
        corners.put(a.toShort()).put(b.toShort()).put(c.toShort())
    }

    companion object {
        const val MAX_POINTS = 2600
        const val POINT_BYTES = 32
    }
}

/** Turns a [Pose] into a [Figure]: where the pilot's body, head, hands and feet are, and what the face shows. */
internal object Rig {
    private const val HIP_Z = 0.40f
    private const val HIP_X = 0.125f
    private const val NECK = 0.80f
    private val SHOULDER = floatArrayOf(0.215f, 0f, 0.715f)
    private val ANKLE = floatArrayOf(0f, 0.03f, 0.16f)
    /** The face is drawn on this rounded shape: its middle and its radii. */
    private val FACE = floatArrayOf(0f, -0.012f, 1.195f)
    private val FACE_R = floatArrayOf(0.372f, 0.352f, 0.345f)
    /** Points of the body (part, x, y, z, radius) that rest on the floor in a fall. */
    private val TOUCH = arrayOf(
        floatArrayOf(1f, 0f, 0f, 1.215f, 0.40f), floatArrayOf(1f, -0.05f, 0.12f, 1.62f, 0.20f), floatArrayOf(0f, 0f, 0f, 0.55f, 0.24f),
        floatArrayOf(0f, -0.34f, 0.315f, 0.40f, 0.10f), floatArrayOf(0f, 0.34f, 0.315f, 0.40f, 0.10f),
        floatArrayOf(0f, -0.34f, 0.315f, 0.86f, 0.10f), floatArrayOf(0f, 0.34f, 0.315f, 0.86f, 0.10f),
    )
    /** The balls that make the floor's shadow: part, x, y, z, radius. */
    private val HIDES = arrayOf(
        floatArrayOf(5f, 0f, -0.16f, 0.075f, 0.10f), floatArrayOf(5f, 0f, 0.02f, 0.09f, 0.11f),
        floatArrayOf(6f, 0f, -0.16f, 0.075f, 0.10f), floatArrayOf(6f, 0f, 0.02f, 0.09f, 0.11f),
        floatArrayOf(0f, 0f, 0f, 0.52f, 0.26f), floatArrayOf(0f, 0f, 0f, 0.72f, 0.22f),
        floatArrayOf(1f, 0f, 0f, 1.23f, 0.40f), floatArrayOf(1f, 0.05f, -0.05f, 1.62f, 0.26f),
        floatArrayOf(0f, -0.33f, 0.315f, 0.5f, 0.115f), floatArrayOf(0f, -0.33f, 0.315f, 0.8f, 0.115f),
        floatArrayOf(0f, 0.33f, 0.315f, 0.5f, 0.115f), floatArrayOf(0f, 0.33f, 0.315f, 0.8f, 0.115f),
        floatArrayOf(3f, 0f, 0f, -0.05f, 0.09f), floatArrayOf(4f, 0f, 0f, -0.05f, 0.09f),
    )

    /** The whole toy, its body and its head, as placed by [p]. */
    fun bones(p: Pose, ground: Boolean = true): Array<FloatArray> {
        val q = p[Pose.SQUASH]
        val w = 1 / sqrt(q)
        var root = Mat.times(Mat.move(p[Pose.X], p[Pose.Y], p[Pose.Z]), Mat.turn(0f, 0f, p[Pose.YAW]))
        if (p[Pose.FALL] != 0f || p[Pose.SPIN] != 0f || p[Pose.PITCH] != 0f) {
            root = Mat.of(
                root, Mat.move(0f, 0f, p[Pose.PIVOT]), Mat.turn(0f, p[Pose.FALL], 0f), Mat.turn(0f, 0f, p[Pose.SPIN]),
                Mat.turn(p[Pose.PITCH], 0f, 0f), Mat.move(0f, 0f, -p[Pose.PIVOT]),
            )
        }
        root = Mat.times(root, Mat.size(w, w, q))
        if (ground && p[Pose.GROUND] != 0f) {
            val (r, b, h) = bones(p, ground = false)
            var low = Float.MAX_VALUE
            for (t in TOUCH) low = min(low, Mat.point(if (t[0] == 1f) h else b, t[1], t[2], t[3])[2] - t[4] * q)
            for (side in intArrayOf(-1, 1)) {
                val f = if (side < 0) Pose.FOOT_L else Pose.FOOT_R
                low = min(low, Mat.point(r, side * (HIP_X * 1.12f + p[f]), p[f + 1] - 0.08f, p[f + 2] + 0.09f)[2] - 0.10f)
            }
            root = Mat.times(Mat.move(0f, 0f, (p[Pose.Z] - low) * p[Pose.GROUND]), root)
        }
        val body = Mat.of(
            root, Mat.move(p[Pose.BODY_X], p[Pose.BODY_Y], p[Pose.BODY_Z]), Mat.move(0f, 0f, HIP_Z),
            Mat.turn(p[Pose.LEAN], p[Pose.TILT], p[Pose.TWIST]), Mat.move(0f, 0f, -HIP_Z),
        )
        val head = Mat.of(
            body, Mat.move(0f, 0f, NECK), Mat.turn(p[Pose.HEAD_NOD], p[Pose.HEAD_TILT], p[Pose.HEAD_TURN]), Mat.move(0f, 0f, -NECK),
        )
        return arrayOf(root, body, head)
    }

    fun draw(p: Pose, f: Figure) {
        f.clear()
        val (root, body, head) = bones(p)
        f.parts[Part.BODY.ordinal] = body
        f.parts[Part.HEAD.ordinal] = head
        f.parts[Part.HAIR.ordinal] = head
        f.bend[0] = p[Pose.HAIR]; f.bend[1] = p[Pose.HAIR + 1]
        limbs(p, f, root, body)
        face(p, f, head)
        for (side in intArrayOf(-1, 1)) string(f, body, side)
        jetpack(p, f, body)
        HIDES.forEachIndexed { i, h ->
            Mat.point(f.parts[h[0].toInt()], h[1], h[2], h[3]).copyInto(f.hides, i * 4)
            f.hides[i * 4 + 3] = h[4]
        }
        f.points.flip()
        f.corners.flip()
    }

    private fun limbs(p: Pose, f: Figure, root: FloatArray, body: FloatArray) {
        val back = Mat.way(body, 0f, 1f, 0f)
        for (side in intArrayOf(-1, 1)) {
            val left = side < 0
            val a = if (left) Pose.ARM_L else Pose.ARM_R
            val e = if (left) Pose.ELBOW_L else Pose.ELBOW_R
            val foot = if (left) Pose.FOOT_L else Pose.FOOT_R
            val shoulder = floatArrayOf(side * SHOULDER[0], SHOULDER[1], SHOULDER[2])
            val hand = floatArrayOf(shoulder[0] + side * p[a], shoulder[1] + p[a + 1], shoulder[2] + p[a + 2])
            val elbow = Mat.mid(shoulder, hand).also { it[0] += side * p[e]; it[1] += p[e + 1]; it[2] += p[e + 2] }
            val p0 = Mat.point(body, shoulder)
            val p1 = Mat.point(body, elbow)
            val p2 = Mat.point(body, hand)
            val c1 = Mat.plus(p0, Mat.minus(p1, p0), 1.25f)
            val c2 = Mat.plus(p2, Mat.minus(p1, p2), 0.85f)
            tube(f, curve(p0, c1, c2, p2, 14), 14, back, Paint.HOODIE, darkStart = 0.55f, darkFor = 0.35f) { t -> (0.098f + 0.010f * t).let { r -> r to r } }

            val along = Mat.unit(Mat.minus(p2, at(p0, c1, c2, p2, 23 / 25f)))
            val out = Mat.way(body, side.toFloat(), 0f, 0f)
            var y = Mat.cross(along, out)
            if (Mat.length(y) < 0.05f) y = Mat.way(body, 0f, 1f, 0f)
            y = Mat.unit(y)
            val x = Mat.unit(Mat.cross(y, along))
            val z = floatArrayOf(-along[0], -along[1], -along[2])
            val across = floatArrayOf(x[0] * side, x[1] * side, x[2] * side)
            if (Mat.dot(Mat.cross(across, y), z) < 0) { y[0] = -y[0]; y[1] = -y[1]; y[2] = -y[2] }
            f.parts[(if (left) Part.HAND_L else Part.HAND_R).ordinal] = Mat.columns(across, y, z, p2)

            val sole = Mat.of(
                root, Mat.move(side * HIP_X * 1.12f + side * p[foot], p[foot + 1], p[foot + 2]),
                Mat.turn(p[if (left) Pose.TOE_L else Pose.TOE_R], 0f, side * p[if (left) Pose.FOOT_TURN_L else Pose.FOOT_TURN_R]),
            )
            f.parts[(if (left) Part.FOOT_L else Part.FOOT_R).ordinal] = sole
            val hip = Mat.point(body, side * HIP_X, 0f, HIP_Z)
            val ankle = Mat.point(sole, ANKLE)
            val knee = Mat.plus(Mat.mid(hip, ankle), Mat.way(root, side * 0.02f, -0.05f - max(0f, p[foot + 2]) * 0.35f, 0f))
            val k1 = Mat.plus(hip, Mat.minus(knee, hip), 1.2f)
            val k2 = Mat.plus(Mat.plus(ankle, Mat.minus(knee, ankle), 1.2f), Mat.way(sole, 0f, 0f, 0.05f))
            tube(f, curve(hip, k1, k2, ankle, 14), 14, back, Paint.TROUSERS, darkStart = 0.35f, darkFor = 0.55f) { t -> (0.112f - 0.004f * t).let { r -> r to r } }
        }
    }

    private fun string(f: Figure, body: FloatArray, side: Int) {
        val i = if (side < 0) 0 else 1
        val line = curve(
            Mat.point(body, side * 0.060f, -0.305f, 0.735f), Mat.point(body, side * 0.082f, -0.345f, 0.715f),
            Mat.point(body, side * 0.092f, -0.315f, 0.675f), Mat.point(body, side * 0.088f, -0.285f, 0.628f + 0.014f * i), 10,
        )
        tube(f, line, 8, floatArrayOf(1f, 0f, 0f), Paint.SOFT_LIME) { 0.0125f to 0.0125f }
        val end = line.last()
        f.balls.add(Figure.Ball(Mat.times(Mat.move(end[0], end[1], end[2]), Mat.size(0.021f)), Paint.WHITE))
    }

    private fun jetpack(p: Pose, f: Figure, body: FloatArray) {
        val size = p[Pose.FLAME]
        val clock = p.clock
        for ((i, side) in intArrayOf(-1, 1).withIndex()) {
            if (size <= 0.02f) break
            val long = size * (1 + 0.10f * sin(clock * 41 + i * 1.7f) + 0.07f * sin(clock * 67 + i * 2.9f))
            val wide = min(1.35f, size.pow(0.45f) * (1 + 0.05f * sin(clock * 53 + i))).coerceAtLeast(1e-3f)
            f.flames.add(
                Mat.of(
                    body, Mat.move(side * 0.325f, 0.315f, 0.035f), Mat.turn(0f, side * 0.05f, 0f), Mat.move(0f, 0f, 0.27f),
                    Mat.size(wide, wide, max(1e-3f, long)),
                ),
            )
        }
        if (p.smoke < 0) return
        // Smoke rises from the upper tank's nozzle: fourteen puffs, one after another.
        val from = Mat.point(body, 0.335f, 0.315f, 0.25f)
        val away = Mat.unit(Mat.way(body, 0f, 0f, -1f))
        for (i in 0 until 14) {
            val t = (p.smoke - i * 0.075f) / 1.05f
            if (t <= 0f || t >= 1f) continue
            val e = 1 - (1 - t) * (1 - t)
            val z = i * 2.4f
            val r = (0.050f + 0.165f * e) * (0.85f + 0.22f * sin(z * 1.3f))
            val at = Mat.plus(from, away, 0.035f + 0.05f * e)
            f.puffs.add(
                Figure.Puff(
                    Mat.times(
                        Mat.move(at[0] + 0.10f * e * sin(z) + 0.05f * t, at[1] - 0.03f - 0.05f * e, at[2] + 0.62f * e + 0.16f * t * t + 0.05f * cos(z * 1.7f) * e),
                        Mat.size(r),
                    ),
                    0.97f * min(1f, t / 0.06f) * sqrt(1 - t),
                ),
            )
        }
    }

    // ---- the face ----

    /** A point of the face, [u] to the side and [v] up from its middle, and which way it looks. */
    private fun skin(u: Float, v: Float): Pair<FloatArray, FloatArray> {
        val a = u / FACE_R[0]
        val b = v / FACE_R[2]
        val d = sqrt(max(0.02f, 1 - a * a - b * b))
        val p = floatArrayOf(u, -FACE_R[1] * d, v)
        return Mat.plus(FACE, p) to Mat.unit(floatArrayOf(p[0] / (FACE_R[0] * FACE_R[0]), p[1] / (FACE_R[1] * FACE_R[1]), p[2] / (FACE_R[2] * FACE_R[2])))
    }

    private fun spot(u: Float, v: Float, lift: Float = 0f): FloatArray {
        val (at, n) = skin(u, v)
        var x = Mat.unit(floatArrayOf(-n[1], n[0], 0f))
        if (x[0] < 0) x = floatArrayOf(-x[0], -x[1], -x[2])
        val y = floatArrayOf(-n[0], -n[1], -n[2])
        var z = Mat.cross(x, y)
        if (z[2] < 0) z = floatArrayOf(-z[0], -z[1], -z[2])
        return Mat.times(Mat.columns(x, y, z, at), Mat.move(0f, -lift, 0f))
    }

    private fun onSkin(head: FloatArray, u: Float, v: Float, lift: Float): FloatArray {
        val (at, n) = skin(u, v)
        return Mat.point(head, Mat.plus(at, n, lift))
    }

    private const val FEATURE = 1.05f
    private const val EYE_X = 0.146f
    private const val EYE_Z = -0.040f
    private const val EYE_W = 0.062f
    private const val EYE_H = 0.086f

    private fun face(p: Pose, f: Figure, head: FloatArray) {
        val size = Mat.length(floatArrayOf(head[0], head[1], head[2]))
        val up = Mat.way(head, 0f, 0f, 1f)
        val lx = p[Pose.LOOK]
        val ly = p[Pose.LOOK + 1]
        val line = rounded(0.0165f * FEATURE * size)
        for (side in intArrayOf(-1, 1)) {
            f.balls.add(Figure.Ball(Mat.of(head, spot(side * 0.232f, -0.128f), Mat.size(0.050f * FEATURE, 0.006f, 0.030f * FEATURE)), Paint.CHEEK))
            val u = side * EYE_X + lx * 0.03f
            val v = EYE_Z + ly * 0.03f
            val h = EYE_H * p[Pose.WIDE]
            val w = EYE_W * (1 + (p[Pose.WIDE] - 1) * 0.5f)
            when (p.eyes) {
                Eyes.OPEN -> {
                    val open = max(0.10f, 1 - p[Pose.BLINK])
                    val at = Mat.times(head, spot(u, v))
                    f.balls.add(Figure.Ball(Mat.times(at, Mat.size(w * (1 + 0.12f * (1 - open)), 0.030f, h * open)), Paint.EYE))
                    if (open > 0.45f) {
                        f.balls.add(Figure.Ball(Mat.of(at, Mat.move(-w * 0.30f + lx * 0.012f, -0.0285f, h * 0.36f * open + ly * 0.01f), Mat.size(w * 0.33f, 0.006f, w * 0.36f * open)), Paint.SPARKLE))
                        f.balls.add(Figure.Ball(Mat.of(at, Mat.move(w * 0.34f + lx * 0.012f, -0.0275f, -h * 0.36f * open + ly * 0.01f), Mat.size(w * 0.15f, 0.005f, w * 0.16f * open)), Paint.SPARKLE))
                    }
                }
                Eyes.HAPPY -> tube(
                    f, Array(16) { i -> (i / 7.5f - 1).let { a -> onSkin(head, u + a * w * 1.05f, v + h * 0.42f * (1 - a * a) - h * 0.12f, 0.006f) } }, 8, up, Paint.EYE, size = line,
                )
                Eyes.OUT -> for (d in intArrayOf(-1, 1)) tube(
                    f, Array(8) { i -> ((i / 3.5f - 1) * w * 0.82f).let { a -> onSkin(head, u + a, v + d * a, 0.006f) } }, 8, up, Paint.EYE, size = line,
                )
            }
            brow(p, f, head, side, up)
        }
        mouth(p, f, head, up, size)
    }

    private fun brow(p: Pose, f: Figure, head: FloatArray, side: Int, up: FloatArray) {
        val points = Array(14) { i ->
            val a = i / 6.5f - 1
            val v = 0.104f + 0.022f * p[Pose.BROW] - 0.020f * a * a + (if (side > 0) 0.012f else 0f) + side * a * 0.006f
            onSkin(head, side * 0.145f + a * 0.064f, v, 0.008f)
        }
        tube(f, points, 8, up, Paint.HAIR) { t -> 0.0165f * (0.45f + 0.55f * sin(PI.toFloat() * (t * 0.9f + 0.05f))) to 0.010f }
    }

    private fun mouth(p: Pose, f: Figure, head: FloatArray, up: FloatArray, size: Float) {
        val mu = p[Pose.LOOK] * 0.02f
        val mv = -0.150f + p[Pose.LOOK + 1] * 0.02f
        val w = 0.062f * FEATURE
        val shape: ((Float) -> Pair<Float, Float>)? = when (p.mouth) {
            Mouth.SMILE -> { a -> a * w to 0.034f * FEATURE * (a * a - 0.6f) }
            Mouth.FLAT -> { a -> a * w * 0.55f to 0f }
            Mouth.WAVY -> { a -> a * w * 1.05f to 0.013f * FEATURE * sin(a * 7) }
            Mouth.SMIRK -> { a -> a * w * 0.62f + 0.012f to 0.018f * FEATURE * (a * a - 0.5f) + a * 0.007f }
            else -> null
        }
        if (shape != null) {
            val points = Array(20) { i -> shape(i / 9.5f - 1).let { (u, v) -> onSkin(head, mu + u, mv + v, 0.004f) } }
            tube(f, points, 8, up, Paint.EYE, size = rounded(0.0125f * FEATURE * size))
            return
        }
        val at = Mat.times(head, spot(mu, mv - 0.012f, 0.010f))
        val round = p.mouth == Mouth.ROUND
        val wide = w * if (round) 0.5f else if (p.mouth == Mouth.WIDE) 1.15f else 1f
        val tall = w * if (round) 0.6f else if (p.mouth == Mouth.WIDE) 1.05f else 0.72f
        val front = Mat.unit(Mat.way(at, 0f, -1f, 0f))
        // A round mouth for "oh", flat on top for a laugh.
        val rings = arrayOf(0f to 0.004f, 0.6f to 0.006f, 0.9f to 0f, 1f to -0.02f)
        val first = f.count
        val n = 28
        for ((r, deep) in rings) for (j in 0 until n) {
            val a = 2 * PI.toFloat() * j / n
            var z = sin(a) * r
            if (!round) z *= if (z > 0) 0.32f else 1.25f
            f.point(Mat.point(at, cos(a) * r * wide, -0.010f - deep * 0.3f, z * tall), front, 1f, Paint.MOUTH)
        }
        for (i in 0 until rings.size - 1) for (j in 0 until n) quad(f, first + i * n + j, first + i * n + (j + 1) % n, n)
        if (!round) f.balls.add(Figure.Ball(Mat.of(at, Mat.move(0f, -0.0105f, -tall * 0.80f), Mat.size(wide * 0.50f, 0.004f, tall * 0.36f)), Paint.TONGUE))
    }

    private fun quad(f: Figure, a: Int, b: Int, next: Int) {
        f.triangle(a, b, b + next)
        f.triangle(a, b + next, a + next)
    }

    // ---- bendy parts ----

    private fun at(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, t: Float): FloatArray {
        val s = 1 - t
        val k0 = s * s * s; val k1 = 3 * s * s * t; val k2 = 3 * s * t * t; val k3 = t * t * t
        return FloatArray(3) { k0 * a[it] + k1 * b[it] + k2 * c[it] + k3 * d[it] }
    }

    private fun curve(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, n: Int) = Array(n) { at(a, b, c, d, it / (n - 1f)) }

    /** A line with round ends. */
    private fun rounded(r: Float): (Float) -> Pair<Float, Float> = { t ->
        val end = 0.12f
        val u = max(1 - t / end, (t - 1 + end) / end).coerceIn(0f, 1f)
        val q = sqrt(1 - u * u)
        r * q + 1e-5f to r * q * 0.8f + 1e-5f
    }

    /** A bendy tube along [line], [size] wide and thick at each part of the way. Darker near its start by [darkStart]. */
    private fun tube(
        f: Figure, line: Array<FloatArray>, around: Int, side: FloatArray, paint: Float,
        darkStart: Float = 1f, darkFor: Float = 1f, size: (Float) -> Pair<Float, Float>,
    ) {
        val n = line.size
        val first = f.count
        var s = side
        for (i in 0 until n) {
            val along = Mat.unit(Mat.minus(line[min(n - 1, i + 1)], line[max(0, i - 1)]))
            val a = Mat.unit(Mat.plus(s, along, -Mat.dot(s, along)))
            val b = Mat.cross(along, a)
            s = a
            val t = i / (n - 1f)
            val (wide, thick) = size(t)
            val shade = darkStart + (1 - darkStart) * (t / darkFor).coerceIn(0f, 1f)
            for (j in 0 until around) {
                val turn = 2 * PI.toFloat() * j / around
                val x = cos(turn)
                val y = sin(turn)
                val nx = x * thick
                val ny = y * wide
                val l = hypot(nx, ny) + 1e-9f
                f.point(
                    FloatArray(3) { k -> line[i][k] + a[k] * x * wide + b[k] * y * thick },
                    FloatArray(3) { k -> (a[k] * nx + b[k] * ny) / l }, shade, paint,
                )
            }
        }
        for (i in 0 until n - 1) for (j in 0 until around) quad(f, first + i * around + j, first + i * around + (j + 1) % around, around)
    }
}
