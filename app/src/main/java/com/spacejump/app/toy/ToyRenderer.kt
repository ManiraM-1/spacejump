package com.spacejump.app.toy

import android.content.res.AssetManager
import android.opengl.GLES30.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the toy with OpenGL ES 3, with no 3D library. The shape file holds the rigid parts; the
 * bendy ones come from the [Figure]. One soft lamp casts a shadow, and the floor's shadow is worked
 * out from a few balls. The background stays see-through.
 */
internal class ToyRenderer(private val assets: AssetManager) {
    private class Program(val id: Int) {
        private val places = HashMap<String, Int>()
        fun at(name: String) = places.getOrPut(name) { glGetUniformLocation(id, name) }
    }

    private lateinit var solid: Program
    private lateinit var dark: Program
    private lateinit var glow: Program
    private lateinit var floor: Program
    private lateinit var ranges: Array<IntArray>
    private var size = 1f
    private var shapePoints = 0
    private var shapeCorners = 0
    private var bendyPoints = 0
    private var bendyCorners = 0
    private var square = 0
    private var shapeArray = 0
    private var bendyArray = 0
    private var squareArray = 0
    private var shadowMap = 0
    private var shadowFrame = 0
    private var width = 1
    private var height = 1
    private val still = Mat.identity()
    private val plain = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    fun start(width: Int, height: Int) {
        solid = program("toy.vert", "toy.frag")
        dark = program("toy.vert", "dark.frag")
        glow = program("glow.vert", "glow.frag")
        floor = program("floor.vert", "floor.frag")
        loadShape()
        makeShadowMap()
        resize(width, height)
        val problem = glGetError()
        check(problem == GL_NO_ERROR) { "OpenGL error $problem" }
    }

    fun resize(width: Int, height: Int) {
        this.width = width
        this.height = height
    }

    private fun read(name: String): ByteArray = assets.open("toy/$name").use { it.readBytes() }

    private fun program(vertex: String, fragment: String): Program {
        fun shader(type: Int, name: String): Int {
            val id = glCreateShader(type)
            glShaderSource(id, read(name).decodeToString())
            glCompileShader(id)
            val ok = IntArray(1)
            glGetShaderiv(id, GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "$name: ${glGetShaderInfoLog(id)}" }
            return id
        }
        val v = shader(GL_VERTEX_SHADER, vertex)
        val f = shader(GL_FRAGMENT_SHADER, fragment)
        val id = glCreateProgram()
        glAttachShader(id, v)
        glAttachShader(id, f)
        glLinkProgram(id)
        val ok = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "$vertex with $fragment: ${glGetProgramInfoLog(id)}" }
        glDeleteShader(v)
        glDeleteShader(f)
        return Program(id)
    }

    private fun make(maker: (Int, IntArray, Int) -> Unit): Int = IntArray(1).also { maker(1, it, 0) }[0]

    private fun loadShape() {
        val file = ByteBuffer.wrap(read("pilot.bin")).order(ByteOrder.LITTLE_ENDIAN)
        val name = ByteArray(4).also { file.get(it) }
        check(name.decodeToString() == "TOY1") { "Not a toy shape" }
        size = file.getFloat()
        val points = file.getInt()
        val corners = file.getInt()
        ranges = Array(file.getInt()) { intArrayOf(file.getInt(), file.getInt()) }
        fun direct(bytes: Int): ByteBuffer {
            val part = ByteArray(bytes).also { file.get(it) }
            return ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder()).put(part).also { it.flip() }
        }
        shapeArray = make { n, a, o -> glGenVertexArrays(n, a, o) }
        glBindVertexArray(shapeArray)
        shapePoints = make { n, a, o -> glGenBuffers(n, a, o) }
        glBindBuffer(GL_ARRAY_BUFFER, shapePoints)
        glBufferData(GL_ARRAY_BUFFER, points * SHAPE_BYTES, direct(points * SHAPE_BYTES), GL_STATIC_DRAW)
        shapeCorners = make { n, a, o -> glGenBuffers(n, a, o) }
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, shapeCorners)
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, corners * 2, direct(corners * 2), GL_STATIC_DRAW)
        for (i in 0..3) glEnableVertexAttribArray(i)
        glVertexAttribPointer(0, 3, GL_SHORT, true, SHAPE_BYTES, 0)
        glVertexAttribPointer(1, 3, GL_BYTE, true, SHAPE_BYTES, 8)
        glVertexAttribPointer(2, 1, GL_UNSIGNED_BYTE, true, SHAPE_BYTES, 11)
        glVertexAttribPointer(3, 1, GL_SHORT, false, SHAPE_BYTES, 6)

        bendyArray = make { n, a, o -> glGenVertexArrays(n, a, o) }
        glBindVertexArray(bendyArray)
        bendyPoints = make { n, a, o -> glGenBuffers(n, a, o) }
        glBindBuffer(GL_ARRAY_BUFFER, bendyPoints)
        bendyCorners = make { n, a, o -> glGenBuffers(n, a, o) }
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, bendyCorners)
        for (i in 0..3) glEnableVertexAttribArray(i)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, Figure.POINT_BYTES, 0)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, Figure.POINT_BYTES, 12)
        glVertexAttribPointer(2, 1, GL_FLOAT, false, Figure.POINT_BYTES, 24)
        glVertexAttribPointer(3, 1, GL_FLOAT, false, Figure.POINT_BYTES, 28)

        squareArray = make { n, a, o -> glGenVertexArrays(n, a, o) }
        glBindVertexArray(squareArray)
        square = make { n, a, o -> glGenBuffers(n, a, o) }
        glBindBuffer(GL_ARRAY_BUFFER, square)
        val corner = ByteBuffer.allocateDirect(48).order(ByteOrder.nativeOrder()).asFloatBuffer()
        corner.put(floatArrayOf(-1f, -1f, 0f, 1f, -1f, 0f, -1f, 1f, 0f, 1f, 1f, 0f)).flip()
        glBufferData(GL_ARRAY_BUFFER, 48, corner, GL_STATIC_DRAW)
        glEnableVertexAttribArray(0)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0)
        glBindVertexArray(0)
    }

    private fun makeShadowMap() {
        shadowMap = make { n, a, o -> glGenTextures(n, a, o) }
        glBindTexture(GL_TEXTURE_2D, shadowMap)
        glTexStorage2D(GL_TEXTURE_2D, 1, GL_DEPTH_COMPONENT24, SHADOW, SHADOW)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL)
        shadowFrame = make { n, a, o -> glGenFramebuffers(n, a, o) }
        glBindFramebuffer(GL_FRAMEBUFFER, shadowFrame)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, shadowMap, 0)
        glDrawBuffers(1, intArrayOf(GL_NONE), 0)
        glReadBuffer(GL_NONE)
        val state = glCheckFramebufferStatus(GL_FRAMEBUFFER)
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        check(state == GL_FRAMEBUFFER_COMPLETE) { "Shadow map not usable ($state)" }
    }

    /** Draws [f], moved [along] to the side within the picture. */
    fun draw(f: Figure, along: Float) {
        glBindBuffer(GL_ARRAY_BUFFER, bendyPoints)
        glBufferData(GL_ARRAY_BUFFER, f.points.remaining() * 4, f.points, GL_STREAM_DRAW)
        glBindVertexArray(bendyArray)
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, f.corners.remaining() * 2, f.corners, GL_STREAM_DRAW)

        val body = Mat.point(f.parts[Part.BODY.ordinal], 0f, 0f, 0.5f)
        val head = Mat.point(f.parts[Part.HEAD.ordinal], 0f, 0f, 1.4f)
        val middle = Mat.mid(body, head)
        val lamp = Mat.times(Mat.flat(1.4f, 2.5f, 8.5f), Mat.look(Mat.plus(LAMP, floatArrayOf(middle[0], middle[1], middle[2] - 1f)), middle))

        glBindFramebuffer(GL_FRAMEBUFFER, shadowFrame)
        glViewport(0, 0, SHADOW, SHADOW)
        glDepthMask(true)
        glClear(GL_DEPTH_BUFFER_BIT)
        glEnable(GL_DEPTH_TEST)
        glDisable(GL_BLEND)
        glUseProgram(dark.id)
        glUniformMatrix4fv(dark.at("uCamera"), 1, false, lamp, 0)
        solids(dark, f)

        val eye = floatArrayOf(-along, -cos(TILT) * FAR, MIDDLE + sin(TILT) * FAR)
        val camera = Mat.times(
            Mat.lens(2 * atan(LENS), width / height.toFloat(), FAR - 3f, FAR + 3f),
            Mat.look(eye, floatArrayOf(-along, 0f, MIDDLE)),
        )
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glViewport(0, 0, width, height)
        glClearColor(0f, 0f, 0f, 0f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)

        glDisable(GL_DEPTH_TEST)
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        glUseProgram(floor.id)
        glUniformMatrix4fv(floor.at("uCamera"), 1, false, camera, 0)
        glUniform4fv(floor.at("uBalls"), 14, f.hides, 0)
        glUniform1f(floor.at("uStrength"), 0.95f)
        glUniform4f(floor.at("uGround"), middle[0], 0f, 1.9f, 1.5f)
        glBindVertexArray(squareArray)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)

        glEnable(GL_DEPTH_TEST)
        glDisable(GL_BLEND)
        glUseProgram(solid.id)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D, shadowMap)
        glUniform1i(solid.at("uDark"), 0)
        glUniform3f(solid.at("uEye"), eye[0], eye[1], eye[2])
        glUniformMatrix4fv(solid.at("uCamera"), 1, false, camera, 0)
        glUniformMatrix4fv(solid.at("uLamp"), 1, false, lamp, 0)
        solids(solid, f)

        glEnable(GL_BLEND)
        glDepthMask(false)
        glEnable(GL_CULL_FACE)
        glUseProgram(glow.id)
        glUniform3f(glow.at("uEye"), eye[0], eye[1], eye[2])
        glUniformMatrix4fv(glow.at("uCamera"), 1, false, camera, 0)
        glUniform1f(glow.at("uSize"), size)
        glBindVertexArray(shapeArray)
        for (flame in f.flames) {
            glUniform4f(glow.at("uGlow"), 0f, 0f, 0f, -1f)
            place(glow, flame)
            part(Part.FLAME)
        }
        for (puff in f.puffs) {
            glUniform4f(glow.at("uGlow"), 0.60f, 0.63f, 0.765f, puff.thick)
            place(glow, puff.place)
            part(Part.BALL)
        }
        glDisable(GL_CULL_FACE)
        glDepthMask(true)
        glBindVertexArray(0)
    }

    private fun solids(p: Program, f: Figure) {
        val lit = p === solid
        glBindVertexArray(shapeArray)
        glUniform1f(p.at("uSize"), size)
        if (lit) glUniform1f(p.at("uPaint"), -1f)
        for (part in Part.entries) {
            if (part.ordinal >= f.parts.size) break
            if (part == Part.HAIR) glUniform3f(p.at("uBend"), f.bend[0], f.bend[1], 1f) else glUniform3f(p.at("uBend"), 0f, 0f, 0f)
            place(p, f.parts[part.ordinal])
            part(part)
        }
        for (ball in f.balls) {
            if (lit) glUniform1f(p.at("uPaint"), ball.paint)
            place(p, ball.place)
            part(Part.BALL)
        }
        glUniform1f(p.at("uSize"), 1f)
        if (lit) glUniform1f(p.at("uPaint"), -1f)
        place(p, still)
        glBindVertexArray(bendyArray)
        glDrawElements(GL_TRIANGLES, f.corners.remaining(), GL_UNSIGNED_SHORT, 0)
    }

    private fun place(p: Program, m: FloatArray) {
        glUniformMatrix4fv(p.at("uModel"), 1, false, m, 0)
        if (p !== dark) glUniformMatrix3fv(p.at("uTurn"), 1, false, if (m === still) plain else Mat.normals(m), 0)
    }

    private fun part(part: Part) {
        val (from, count) = ranges[part.ordinal]
        glDrawElements(GL_TRIANGLES, count, GL_UNSIGNED_SHORT, from * 2)
    }

    companion object {
        private const val SHAPE_BYTES = 12
        private const val SHADOW = 512
        private val LAMP = floatArrayOf(-2.6f, -3.4f, 4.4f)
        /** The picture is this many of the toy's units tall, seen from a little above. */
        const val TALL = 3.4f
        const val MIDDLE = 1.2f
        private const val LENS = 18f / 95f
        private const val FAR = TALL / 2 / LENS
        const val TILT = 0.15707964f
    }
}
