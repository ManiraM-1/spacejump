package com.spacejump.app.toy

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.SurfaceControl
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import com.spacejump.app.agent.AgentStatus
import com.spacejump.app.data.AppSettings
import com.spacejump.app.ui.StepAside
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The little pilot on the screen while a session runs. It uses two windows: a see-through picture
 * that lets every touch pass, and a small one just over the pilot that takes a tap or a drag. Both
 * are added before the status bar's window, so the bar and its question card always lie on top.
 */
internal class ToyWindow(private val context: Context, private val onBroken: (String) -> Unit) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val settings = AppSettings(context)
    private val density = context.resources.displayMetrics.density
    private val moods = MoodWatch()
    private var picture: ToyView? = null
    private var grip: View? = null
    /** While SpaceJump touches the screen. */
    private var aside = false
    private var caughtAt: Pair<Float, Float>? = null
    private val pictureAt = params(dp(WIDE_DP), dp(TALL_DP), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        .apply { title = "Little pilot, picture" }
    private val gripAt = params(dp(GRIP_WIDE_DP), dp(GRIP_TALL_DP), WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        .apply { title = "Little pilot, touch" }
    private var place = ToyPlace(1, 1, 0, 0, density)

    /** Where the pilot stands: the middle of its feet, in pixels. */
    private var x = 0f
    private var y = 0f
    /** How far it has walked from there by itself. */
    private var strayed = 0f

    private fun dp(v: Float) = (v * density).roundToInt()

    private fun params(width: Int, height: Int, flags: Int) = WindowManager.LayoutParams(
        width, height, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or flags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        if (picture != null) return
        measure()
        val view = ToyView(context, onBroken) { far ->
            strayed = far * UNIT_DP * density
            settle()
        }
        val touch = View(context)
        // A screen reader has nothing to read here, and SpaceJump itself never reads its own windows.
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        touch.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        touch.setOnTouchListener(Fingers())
        put()
        aim()
        picture = view
        grip = touch
        wm.addView(view, pictureAt)
        wm.addView(touch, gripAt)
        settle()
    }

    fun hide() {
        val view = picture ?: return
        runCatching { wm.removeViewImmediate(view) }
        view.release()
        grip?.let { runCatching { wm.removeViewImmediate(it) } }
        picture = null
        grip = null
    }

    /** What SpaceJump is doing now. */
    fun status(status: AgentStatus) {
        val mood = moods.of(status)
        picture?.tell { now -> feel(mood, now) }
    }

    /** Out of the way while SpaceJump touches the screen, like the status bar. */
    fun stepAside(away: Boolean) {
        aside = away
        caughtAt = null
        StepAside.set(wm, picture, away)
        StepAside.set(wm, grip, away)
    }

    /**
     * True when the touch that was meant for the app at [x], [y] ended up on the pilot, because Android
     * hadn't moved its window aside yet. Asking forgets it.
     */
    fun caught(x: Float, y: Float): Boolean {
        val at = caughtAt ?: return false
        caughtAt = null
        return abs(at.first - x) < 4 && abs(at.second - y) < 4
    }

    /**
     * Not in the picture the AI gets. Returns true when there was something to hide, and runs [gone]
     * once Android has really taken it off the screen: a slow phone needs longer for that.
     */
    fun unseen(on: Boolean, gone: () -> Unit): Boolean {
        val view = picture ?: return false
        view.alpha = if (on) 0f else 1f
        if (!on) return true
        val root = if (Build.VERSION.SDK_INT >= 31) view.rootSurfaceControl else null
        val sent = root != null && Build.VERSION.SDK_INT >= 31 && root.applyTransactionOnDraw(
            SurfaceControl.Transaction().addTransactionCommittedListener(context.mainExecutor) { gone() },
        )
        if (!sent) view.viewTreeObserver.registerFrameCommitCallback { view.postDelayed(gone, OLD_PHONE_MS) }
        view.invalidate()
        return true
    }

    /** The screen turned or changed its size. */
    fun refit() {
        if (picture == null) return
        measure()
        move()
        settle()
    }

    private fun measure() {
        val metrics = wm.currentWindowMetrics
        val bars = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        place = ToyPlace(metrics.bounds.width(), metrics.bounds.height(), bars.top, bars.bottom, density)
        val (px, py) = place.from(settings.toyX, settings.toyY)
        x = px
        y = py
    }

    /** Puts the picture's window under the feet. */
    private fun put() {
        pictureAt.x = (x - pictureAt.width / 2f).roundToInt()
        pictureAt.y = (y - pictureAt.height * FEET).roundToInt()
        picture?.carried(x / (UNIT_DP * density), -y / (UNIT_DP * density))
    }

    private fun move() {
        put()
        picture?.let { runCatching { wm.updateViewLayout(it, pictureAt) } }
    }

    private fun aim() {
        gripAt.x = (x + strayed - gripAt.width / 2f).roundToInt()
        gripAt.y = (y - gripAt.height + dp(4f)).roundToInt()
    }

    /** The small touch window goes where the pilot now stands. */
    private fun settle() {
        aim()
        grip?.let { v ->
            v.systemGestureExclusionRects = listOf(android.graphics.Rect(0, 0, gripAt.width, gripAt.height))
            runCatching { wm.updateViewLayout(v, gripAt) }
        }
        val unit = UNIT_DP * density
        val left = x / unit
        val right = (place.width - x) / unit
        picture?.tell {
            roomLeft = left
            roomRight = right
        }
    }

    /** A tap makes the pilot jump. Holding or dragging picks it up by the hair. */
    private inner class Fingers : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var fingerX = 0f
        private var fingerY = 0f
        private var held = false
        /** From the finger to where the pilot was: shrinks quickly, so it glides under the finger. */
        private var offX = 0f
        private var offY = 0f
        private var lastFrame = 0L
        private var lastMove = 0L
        private var speed: VelocityTracker? = null

        private val hold = Runnable { lift() }

        private val follow = object : Runnable {
            override fun run() {
                if (!held) return
                val now = SystemClock.uptimeMillis()
                val fade = exp(-(now - lastFrame) / 55f)
                lastFrame = now
                offX *= fade
                offY *= fade
                val nx = fingerX + offX
                val ny = fingerY + hang() + offY
                if (abs(nx - x) > 0.3f || abs(ny - y) > 0.3f) {
                    x = nx
                    y = ny
                    move()
                }
                // A finger that stopped no longer pulls the body to the side.
                if (now - lastMove > 60) picture?.tell { pull = 0f }
                grip?.postOnAnimation(this)
            }
        }

        /** The finger holds the hair, so the feet hang this far below it. */
        private fun hang() = (Moves.HELD_BY + Moves.HELD_UP) * UNIT_DP * density * 0.988f

        private fun lift() {
            if (held) return
            held = true
            x += strayed
            strayed = 0f
            offX = x - fingerX
            offY = y - (fingerY + hang())
            lastFrame = SystemClock.uptimeMillis()
            picture?.tell { now -> lifted(now) }
            grip?.postOnAnimation(follow)
        }

        private fun drop() {
            held = false
            grip?.removeCallbacks(follow)
            picture?.tell { now ->
                pull = 0f
                dropped(now)
            }
            val fromX = x
            val fromY = y
            val (toX, toY) = place.keep(x, y)
            settings.toyX = place.shareX(toX)
            settings.toyY = place.shareY(toY)
            val started = SystemClock.uptimeMillis()
            // Let go outside its allowed place: it slides back in while it lands.
            val slide = object : Runnable {
                override fun run() {
                    if (held || picture == null) return
                    val k = Moves.ease((SystemClock.uptimeMillis() - started) / 220f)
                    x = fromX + (toX - fromX) * k
                    y = fromY + (toY - fromY) * k
                    move()
                    if (k < 1f) grip?.postOnAnimation(this) else settle()
                }
            }
            if (fromX == toX && fromY == toY) settle() else slide.run()
        }

        /** This touch is SpaceJump's own: the pilot doesn't answer to it. */
        private var notMine = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                notMine = aside
                if (aside) caughtAt = e.rawX to e.rawY
            }
            if (notMine) return true
            fingerX = e.rawX
            fingerY = e.rawY
            lastMove = SystemClock.uptimeMillis()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = fingerX
                    downY = fingerY
                    speed?.recycle()
                    speed = VelocityTracker.obtain()
                    v.postDelayed(hold, HOLD_MS)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!held && (abs(fingerX - downX) > slop || abs(fingerY - downY) > slop)) {
                        v.removeCallbacks(hold)
                        lift()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.removeCallbacks(hold)
                    if (held) drop() else if (e.actionMasked == MotionEvent.ACTION_UP) picture?.tell { now -> tapped(now) }
                    speed?.recycle()
                    speed = null
                    return true
                }
            }
            speed?.let { s ->
                // The touch window stays put during a drag, so its own coordinates are true ones.
                s.addMovement(e)
                s.computeCurrentVelocity(1000)
                val sideways = s.xVelocity / (500 * density)
                if (held) picture?.tell { pull = sideways }
            }
            return true
        }
    }

    companion object {
        /** One of the toy's own units on the screen: the pilot is about 2.3 of them tall, hair included. */
        const val UNIT_DP = 53f
        private const val TALL_DP = UNIT_DP * ToyRenderer.TALL
        private const val WIDE_DP = 252f
        /** How far down the picture the feet stand. */
        private const val FEET = 0.848f
        private const val GRIP_WIDE_DP = 66f
        private const val GRIP_TALL_DP = 122f
        private const val HOLD_MS = 220L
        /** Before Android 12 nothing says when a drawn frame has reached the screen: about three frames. */
        private const val OLD_PHONE_MS = 48L
    }
}

/**
 * Where the pilot may stand on a screen of [width] by [height] pixels, with the phone's own bars at
 * the [top] and [bottom]: fully on the screen and below SpaceJump's bar.
 */
internal class ToyPlace(val width: Int, height: Int, top: Int, bottom: Int, density: Float) {
    private val left = 40 * density
    private val right = maxOf(left, width - 40 * density)
    private val high = minOf(top + (BAR_DP + PILOT_DP) * density, height * 0.9f)
    private val low = maxOf(high, height - bottom - 6 * density)

    fun keep(x: Float, y: Float) = x.coerceIn(left, right) to y.coerceIn(high, low)

    /** Saved as shares of the free space, so the place still fits when the screen turns. */
    fun shareX(x: Float) = if (right > left) ((x - left) / (right - left)).coerceIn(0f, 1f) else 0.5f
    fun shareY(y: Float) = if (low > high) ((y - high) / (low - high)).coerceIn(0f, 1f) else 1f
    fun from(shareX: Float, shareY: Float) = (left + (right - left) * shareX) to (high + (low - high) * shareY)

    private companion object {
        const val BAR_DP = 74
        const val PILOT_DP = 122
    }
}
