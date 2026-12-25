package com.spacejump.app.toy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES30
import android.util.Log
import com.spacejump.app.data.AppSettings
import com.spacejump.app.data.SecretStore
import com.spacejump.app.phone.AccessibilityPhone
import com.spacejump.app.phone.PaymentApps
import com.spacejump.app.service.SpaceJumpService
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** For the emulator check, and only in debug builds: `am broadcast -n .../.toy.ToyCheck --es do draw`. */
class ToyCheck : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        val out = File(context.getExternalFilesDir(null), "toy").apply { mkdirs() }
        val word = intent.getStringExtra("say").orEmpty().replace('_', ' ')
        val service = SpaceJumpService.instance
        when (val what = intent.getStringExtra("do")) {
            "say" -> {
                // A made-up key: opening an app needs no AI, and anything else fails on purpose.
                if (SecretStore(context).openRouterKey.isBlank()) SecretStore(context).openRouterKey = "sk-or-v1-emulatorcheck0000"
                Log.i(TAG, "said \u201C$word\u201D: ${service?.submitTyped(word) ?: if (service == null) "no service" else "ok"}")
                done.finish()
            }
            "stop" -> { service?.stopSession(); done.finish() }
            // An error on the main thread, or on another one.
            "crash" -> {
                val fail = { error("a made-up error") }
                if (word == "main") android.os.Handler(android.os.Looper.getMainLooper()).post { fail() } else Thread { fail() }.start()
                done.finish()
            }
            "wake" -> {
                AppSettings(context).wakeByName = word == "on"
                service?.wakeChanged()
                done.finish()
            }
            "exclude" -> {
                PaymentApps.save(context, setOf(word))
                service?.reloadPaymentApps()
                done.finish()
            }
            "place" -> {
                val (x, y) = word.split(',').map { it.toFloat() }
                AppSettings(context).run { toyX = x; toyY = y }
                done.finish()
            }
            else -> Thread {
                runCatching {
                    when (what) {
                        "shot" -> shot(service, out)
                        "touch" -> touch(service, word)
                        else -> draw(context, out)
                    }
                }.onFailure { Log.e(TAG, "$what failed", it) }
                done.finish()
            }.start()
        }
    }

    private fun phone(service: SpaceJumpService?) =
        SpaceJumpService::class.java.getDeclaredField("phone").apply { isAccessible = true }.get(service) as AccessibilityPhone

    /** The picture and the screen text the AI would get now. */
    private fun shot(service: SpaceJumpService?, out: File) {
        val phone = phone(service)
        val screen = runBlocking { phone.capture(includeImage = true) }
        File(out, "ai-sees.jpg").writeBytes(checkNotNull(screen.jpeg))
        Log.i(TAG, "the AI reads ${screen.pkgs}: ${screen.elements.joinToString(" | ") { it.name }}")
        val dots = mutableListOf(lime(screen.jpeg!!))
        val took = List(8) {
            val started = System.nanoTime()
            val jpeg = runBlocking { phone.screenshot() }
            val ms = (System.nanoTime() - started) / 1_000_000
            dots.add(lime(checkNotNull(jpeg)))
            Thread.sleep(400)
            ms
        }
        Log.i(TAG, "pictures took $took ms")
        Log.i(TAG, "dots of the pilot's lime in them: $dots")
    }

    /** How much of the pilot's lime the lower part of a picture holds: nothing else there is lime. */
    private fun lime(jpeg: ByteArray): Int {
        val picture = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        var count = 0
        for (y in picture.height / 5 until picture.height) for (x in 0 until picture.width) {
            val c = picture.getPixel(x, y)
            if (Color.green(c) > 170 && Color.green(c) - Color.blue(c) > 110 && Color.green(c) - Color.red(c) > 40) count++
        }
        return count
    }

    /** SpaceJump's own finger, the way it touches the screen in a task. */
    private fun touch(service: SpaceJumpService?, at: String) {
        val (x, y) = at.split(',').map { it.toFloat() }
        val phone = phone(service)
        val stroke = AccessibilityPhone::class.java.declaredMethods.first { it.name == "stroke" }.apply { isAccessible = true }
        runBlocking { suspendCoroutineUninterceptedOrReturn<Any?> { stroke.invoke(phone, x, y, x, y, 60L, it) } }
        Log.i(TAG, "touched $at")
    }

    /** The moves of the approved pictures, drawn by the app's own renderer. */
    private fun draw(context: Context, out: File) {
        var side = 1000
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1))
        val config = arrayOfNulls<EGLConfig>(1)
        val wanted = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_SAMPLES, 4, EGL14.EGL_NONE,
        )
        val count = IntArray(1)
        if (!EGL14.eglChooseConfig(display, wanted, 0, config, 0, 1, count, 0) || count[0] == 0) {
            wanted[15] = 0
            // Drawn twice as large and made smaller, which smooths the edges the same way.
            side = 2000
            Log.i(TAG, "no smooth edges here")
            check(EGL14.eglChooseConfig(display, wanted, 0, config, 0, 1, count, 0) && count[0] > 0)
        }
        val gl = EGL14.eglCreateContext(display, config[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        val surface = EGL14.eglCreatePbufferSurface(display, config[0], intArrayOf(EGL14.EGL_WIDTH, side, EGL14.EGL_HEIGHT, side, EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, surface, surface, gl)) { "no picture (${EGL14.eglGetError()})" }
        Log.i(TAG, "drawing with ${GLES30.glGetString(GLES30.GL_RENDERER)}")
        val renderer = ToyRenderer(context.assets).also { it.start(side, side) }
        val figure = Figure()
        val poses = mapOf(
            "1-standing" to Moves.idle(0f), "2-thinking" to Moves.think(0.4f), "3-hooray" to Moves.hooray(0.5f), "4-fallen" to Moves.fall(1.4f),
            "5-walking" to Moves.walk(0.05f, 1), "6-dancing" to Moves.dance(0.24f), "7-jumping" to Moves.jump(0.5f), "8-carried" to Moves.held(1.5f, 0.35f),
        )
        for ((name, pose) in poses) {
            Rig.draw(pose, figure)
            renderer.draw(figure, 0f)
            GLES30.glFinish()
            val pixels = ByteBuffer.allocateDirect(side * side * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, side, side, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels)
            val upside = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(pixels) }
            val picture = Bitmap.createBitmap(upside, 0, 0, side, side, Matrix().apply { setScale(1000f / side, -1000f / side) }, true)
            File(out, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        repeat(4) {
            val started = System.nanoTime()
            for (i in 0 until 300) Rig.draw(Moves.dance(i / 60f), figure)
            Log.i(TAG, "a pose takes ${(System.nanoTime() - started) / 300_000} us, OpenGL error ${GLES30.glGetError()}")
        }
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, surface)
        EGL14.eglDestroyContext(display, gl)
        Log.i(TAG, "drawn")
    }

    private companion object {
        const val TAG = "ToyCheck"
    }
}
