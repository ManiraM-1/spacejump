package com.spacejump.app.toy

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** The little 3D maths the toy needs. A matrix is 16 floats in OpenGL's order: column by column. */
internal object Mat {
    fun identity() = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }

    fun move(x: Float, y: Float, z: Float) = identity().also { it[12] = x; it[13] = y; it[14] = z }

    fun size(x: Float, y: Float = x, z: Float = x) = identity().also { it[0] = x; it[5] = y; it[10] = z }

    /** Turned around x, then y, then z. */
    fun turn(x: Float, y: Float, z: Float): FloatArray {
        val cx = cos(x); val sx = sin(x)
        val cy = cos(y); val sy = sin(y)
        val cz = cos(z); val sz = sin(z)
        val m = identity()
        m[0] = cy * cz; m[1] = cy * sz; m[2] = -sy
        m[4] = sx * sy * cz - cx * sz; m[5] = sx * sy * sz + cx * cz; m[6] = sx * cy
        m[8] = cx * sy * cz + sx * sz; m[9] = cx * sy * sz - sx * cz; m[10] = cx * cy
        return m
    }

    fun columns(x: FloatArray, y: FloatArray, z: FloatArray, at: FloatArray) = floatArrayOf(
        x[0], x[1], x[2], 0f, y[0], y[1], y[2], 0f, z[0], z[1], z[2], 0f, at[0], at[1], at[2], 1f,
    )

    /** The product of all [ms]: the last one happens first. */
    fun of(vararg ms: FloatArray): FloatArray {
        var m = ms[0]
        for (i in 1 until ms.size) m = times(m, ms[i])
        return m
    }

    fun times(a: FloatArray, b: FloatArray): FloatArray {
        val o = FloatArray(16)
        for (c in 0..3) for (r in 0..3) {
            o[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]
        }
        return o
    }

    fun point(m: FloatArray, x: Float, y: Float, z: Float) = floatArrayOf(
        m[0] * x + m[4] * y + m[8] * z + m[12], m[1] * x + m[5] * y + m[9] * z + m[13], m[2] * x + m[6] * y + m[10] * z + m[14],
    )

    fun point(m: FloatArray, p: FloatArray) = point(m, p[0], p[1], p[2])

    /** A direction: moved places don't matter to it. */
    fun way(m: FloatArray, x: Float, y: Float, z: Float) = floatArrayOf(
        m[0] * x + m[4] * y + m[8] * z, m[1] * x + m[5] * y + m[9] * z, m[2] * x + m[6] * y + m[10] * z,
    )

    /** What turns the normals of a part placed by [m], squashed or not: 9 floats, column by column. */
    fun normals(m: FloatArray): FloatArray {
        val a = m[0]; val b = m[4]; val c = m[8]
        val d = m[1]; val e = m[5]; val f = m[9]
        val g = m[2]; val h = m[6]; val i = m[10]
        val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        val k = if (det < 0) -1f else 1f
        // The length doesn't matter, so the determinant only keeps its sign.
        return floatArrayOf(
            k * (e * i - f * h), k * (c * h - b * i), k * (b * f - c * e),
            k * (f * g - d * i), k * (a * i - c * g), k * (c * d - a * f),
            k * (d * h - e * g), k * (b * g - a * h), k * (a * e - b * d),
        )
    }

    fun plus(a: FloatArray, b: FloatArray, k: Float = 1f) = floatArrayOf(a[0] + b[0] * k, a[1] + b[1] * k, a[2] + b[2] * k)
    fun minus(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    fun mid(a: FloatArray, b: FloatArray) = floatArrayOf((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2)
    fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    fun length(a: FloatArray) = sqrt(dot(a, a))
    fun unit(a: FloatArray): FloatArray = length(a).let { l -> floatArrayOf(a[0] / (l + 1e-9f), a[1] / (l + 1e-9f), a[2] / (l + 1e-9f)) }
    fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    /** A lens [wide] radians tall, looking from [near] to [far]. */
    fun lens(wide: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val t = 1f / kotlin.math.tan(wide / 2)
        return FloatArray(16).also {
            it[0] = t / aspect; it[5] = t; it[10] = (far + near) / (near - far); it[11] = -1f; it[14] = 2 * far * near / (near - far)
        }
    }

    /** A view with no perspective, [half] wide to each side: the lamp's, for shadows. */
    fun flat(half: Float, near: Float, far: Float) = identity().also {
        it[0] = 1 / half; it[5] = 1 / half; it[10] = -2 / (far - near); it[14] = -(far + near) / (far - near)
    }

    fun look(from: FloatArray, to: FloatArray): FloatArray {
        val f = unit(minus(to, from))
        val s = unit(cross(f, floatArrayOf(0f, 0f, 1f)))
        val u = cross(s, f)
        return floatArrayOf(
            s[0], u[0], -f[0], 0f, s[1], u[1], -f[1], 0f, s[2], u[2], -f[2], 0f, -dot(s, from), -dot(u, from), dot(f, from), 1f,
        )
    }
}
