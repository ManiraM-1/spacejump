package com.spacejump.app.toy

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.view.Choreographer
import android.view.TextureView

/**
 * The see-through picture the toy moves in. It is drawn on a thread of its own, so SpaceJump's work
 * never waits for it, and it stops by itself while the screen is off.
 */
@SuppressLint("ViewConstructor")
internal class ToyView(
    context: Context,
    private val onBroken: (String) -> Unit,
    /** The pilot has walked this far from where it was put, in its own units. */
    private val onWalked: (Float) -> Unit,
) : TextureView(context), TextureView.SurfaceTextureListener {
    private val thread = HandlerThread("toy", Process.THREAD_PRIORITY_DISPLAY).also { it.start() }
    private val handler = Handler(thread.looper)
    private val mind = ToyMind()
    private val hair = HairSpring()
    private val figure = Figure()
    private var gl: Gl? = null
    private var renderer: ToyRenderer? = null
    private var began = 0L
    private var lastFrame = 0L
    private var released = false
    private var told = 0f
    /** Where the toy's feet are on the screen, in its own units: a fast drag swings the hair. */
    @Volatile
    private var carryX = 0f
    @Volatile
    private var carryZ = 0f

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    private val tick = Choreographer.FrameCallback { frame(it) }

    /** Runs [does] on the toy's thread, with the toy's clock. */
    fun tell(does: ToyMind.(now: Float) -> Unit) {
        handler.post { if (!released) mind.does(clock()) }
    }

    fun carried(x: Float, z: Float) {
        carryX = x
        carryZ = z
    }

    private fun clock(): Float = if (began == 0L) 0f else (System.nanoTime() - began) / 1e9f

    private fun frame(time: Long) {
        val gl = gl ?: return
        Choreographer.getInstance().postFrameCallback(tick)
        val gap = if (mind.lively) FAST_NS else CALM_NS
        // A little early is on time: screens don't refresh at exact intervals.
        if (time - lastFrame < gap - 3_000_000L) return
        val dt = if (lastFrame == 0L) 0f else (time - lastFrame) / 1e9f
        lastFrame = time
        try {
            val pose = mind.pose(clock())
            hair.swing(pose, dt, carryX + mind.along, carryZ)
            Rig.draw(pose, figure)
            renderer?.draw(figure, mind.along)
            if (mind.act != ToyMind.Act.WALK && mind.along != told) {
                told = mind.along
                val far = told
                post { onWalked(far) }
            }
            if (!gl.show()) stopDrawing()
        } catch (e: RuntimeException) {
            broken(e)
        }
    }

    private fun broken(e: RuntimeException) {
        stopDrawing()
        val why = e.message ?: e.javaClass.simpleName
        post { onBroken(why) }
    }

    private fun stopDrawing() {
        Choreographer.getInstance().removeFrameCallback(tick)
        renderer = null
        gl?.release()
        gl = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        handler.post {
            if (released) return@post
            try {
                stopDrawing()
                gl = Gl(surface)
                renderer = ToyRenderer(context.assets).also { it.start(width, height) }
                if (began == 0L) began = System.nanoTime()
                lastFrame = 0L
                Choreographer.getInstance().postFrameCallback(tick)
            } catch (e: RuntimeException) {
                broken(e)
            }
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        handler.post { renderer?.resize(width, height) }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        // The toy's thread may be drawing on it: it lets go first.
        val sent = handler.post {
            stopDrawing()
            surface.release()
        }
        return !sent
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    /** The end: nothing is drawn after this. */
    fun release() {
        handler.post {
            released = true
            stopDrawing()
        }
        thread.quitSafely()
    }

    /** The connection between OpenGL and the picture. */
    private class Gl(texture: SurfaceTexture) {
        private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "No OpenGL display" }
            // Smooth edges where the phone offers them.
            val config = config(4) ?: config(2) ?: config(0) ?: error("No OpenGL ES 3 picture format")
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
            check(context != EGL14.EGL_NO_CONTEXT) { "No OpenGL ES 3" }
            surface = EGL14.eglCreateWindowSurface(display, config, texture, intArrayOf(EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, surface, surface, context)) { "OpenGL couldn't open the picture (${EGL14.eglGetError()})" }
        }

        private fun config(samples: Int): EGLConfig? {
            val wanted = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE,
            )
            val found = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            return if (EGL14.eglChooseConfig(display, wanted, 0, found, 0, 1, count, 0) && count[0] > 0) found[0] else null
        }

        fun show(): Boolean = EGL14.eglSwapBuffers(display, surface)

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
        }
    }

    private companion object {
        const val FAST_NS = 16_666_667L
        const val CALM_NS = 33_333_333L
    }
}
