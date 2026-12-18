package com.spacejump.app.phone

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.spacejump.app.model.Dir
import com.spacejump.app.model.Move
import com.spacejump.app.model.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class AccessibilityPhone(private val service: AccessibilityService) : PhoneControl {

    @Volatile
    private var lastEventAt = 0L
    private var lastShotAt = 0L
    private var apps: List<Pair<String, String>>? = null
    private val readings = LinkedHashMap<Long, Reading>()

    /** Called by the service for every accessibility event, so [waitQuiet] knows when the screen settles. */
    fun noteEvent() {
        lastEventAt = SystemClock.elapsedRealtime()
    }

    private fun bounds(): Rect = Rect(service.getSystemService(WindowManager::class.java).currentWindowMetrics.bounds)

    override suspend fun capture(includeImage: Boolean): Screen {
        val size = bounds()
        val root = service.rootInActiveWindow ?: throw PhoneException("Can't read the screen right now")
        val reading = withContext(Dispatchers.Default) { ScreenReader(size).read(root) }
        val pkg = root.packageName?.toString().orEmpty()
        val takenAt = SystemClock.elapsedRealtimeNanos()
        readings[takenAt] = reading
        while (readings.size > 4) readings.remove(readings.keys.first())
        return Screen(
            widthPx = size.width(),
            heightPx = size.height(),
            elements = reading.elements,
            appLabel = labelOf(pkg),
            pkg = pkg,
            keyboard = service.windows.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD },
            jpeg = if (includeImage) shot(size) else null,
            takenAt = takenAt,
        )
    }

    override suspend fun fingerprint(): Int = capture(includeImage = false).fingerprint

    override suspend fun waitQuiet() {
        val start = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - start < QUIET_MAX_MS) {
            if (SystemClock.elapsedRealtime() - lastEventAt >= QUIET_GAP_MS) return
            delay(60)
        }
    }

    override suspend fun perform(move: Move, screen: Screen) {
        when (move) {
            is Move.Tap -> {
                val e = screen.element(move.id) ?: throw PhoneException("No element ${move.id} on this screen")
                val node = readings[screen.takenAt]?.nodes?.get(move.id)
                if (e.editable || node == null || !clickNode(node)) tap(e.cx.toFloat(), e.cy.toFloat())
            }
            is Move.TapAt -> tap(screen.px(move.gx).toFloat(), screen.py(move.gy).toFloat())
            is Move.Type -> type(move.text, move.submit, screen)
            is Move.Scroll -> {
                val scroller = readings[screen.takenAt]?.scroller
                if (!scrollNode(scroller, move.dir)) scroll(move.dir)
            }
            is Move.Launch -> launch(move.app, beside = false)
            is Move.Split -> split(move.app)
            Move.Back -> global(AccessibilityService.GLOBAL_ACTION_BACK, "Back")
            Move.Home -> global(AccessibilityService.GLOBAL_ACTION_HOME, "Home")
            is Move.Pause, is Move.Reply, is Move.Finish -> Unit
        }
        noteEvent()
    }

    // ---- touch ----

    private suspend fun clickNode(node: AccessibilityNodeInfo): Boolean {
        if (!node.refresh() || !node.isVisibleToUser || !node.isEnabled) return false
        val target = generateSequence(node) { it.parent }.take(4).firstOrNull { it.isClickable } ?: return false
        if (!target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return false
        delay(60)
        return true
    }

    private suspend fun scrollNode(node: AccessibilityNodeInfo?, dir: Dir): Boolean {
        if (node == null || !node.refresh()) return false
        val action = when (dir) {
            Dir.DOWN, Dir.RIGHT -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            Dir.UP, Dir.LEFT -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        if (dir == Dir.LEFT || dir == Dir.RIGHT) return false
        if (!node.performAction(action)) return false
        delay(150)
        return true
    }

    private suspend fun tap(x: Float, y: Float) {
        stroke(Path().apply { moveTo(x, y) }, 50)
        delay(60)
    }

    private suspend fun scroll(dir: Dir) {
        val b = bounds()
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val p = Path()
        when (dir) {
            Dir.DOWN -> { p.moveTo(w / 2, h * 0.75f); p.lineTo(w / 2, h * 0.28f) }
            Dir.UP -> { p.moveTo(w / 2, h * 0.28f); p.lineTo(w / 2, h * 0.75f) }
            Dir.RIGHT -> { p.moveTo(w * 0.85f, h / 2); p.lineTo(w * 0.15f, h / 2) }
            Dir.LEFT -> { p.moveTo(w * 0.15f, h / 2); p.lineTo(w * 0.85f, h / 2) }
        }
        stroke(p, 300)
        delay(120)
    }

    private suspend fun stroke(path: Path, ms: Long) {
        val done = suspendCancellableCoroutine<Boolean> { cont ->
            val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build()
            val sent = service.dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(false)
                }
            }, null)
            if (!sent && cont.isActive) cont.resume(false)
        }
        if (!done) throw PhoneException("The touch was interrupted")
    }

    private fun global(action: Int, what: String) {
        if (!service.performGlobalAction(action)) throw PhoneException("$what didn't work here")
    }

    // ---- text ----

    private suspend fun type(text: String, submit: Boolean, screen: Screen) {
        val field = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: focusOnlyField(screen)
            ?: throw PhoneException("No text field is selected: tap one first")
        if (field.isPassword) throw PhoneException("SpaceJump never types passwords. Please type it yourself")
        val current = if (field.isShowingHintText || field.isPassword) "" else field.text?.toString().orEmpty()
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, current + text)
        }
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            throw PhoneException("This field won't take text")
        }
        delay(100)
        if (submit && !field.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
            throw PhoneException("Typed, but this keyboard has no action key to press")
        }
    }

    private suspend fun focusOnlyField(screen: Screen): AccessibilityNodeInfo? {
        val reading = readings[screen.takenAt] ?: return null
        val fields = screen.elements.filter { it.editable }
        if (fields.size != 1) return null
        val node = reading.nodes[fields[0].id] ?: return null
        if (!node.refresh()) return null
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        delay(250)
        return service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: node
    }

    // ---- apps ----

    private fun installed(): List<Pair<String, String>> {
        apps?.let { return it }
        val pm = service.packageManager
        val list = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL
        ).map { it.loadLabel(pm).toString() to it.activityInfo.packageName }.distinctBy { it.second }
        apps = list
        return list
    }

    private fun squash(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun find(name: String): String? {
        val want = squash(name)
        if (want.isEmpty()) return null
        val list = installed()
        val ranked = list.mapNotNull { (label, pkg) ->
            val have = squash(label)
            val score = when {
                have == want -> 0
                have.startsWith(want) -> 1
                want.startsWith(have) && have.length >= 3 -> 2
                have.contains(want) -> 3
                pkg.lowercase().contains(want) -> 4
                else -> null
            }
            score?.let { Triple(it, label.length, pkg) }
        }
        return ranked.minWithOrNull(compareBy({ it.first }, { it.second }))?.third
    }

    private suspend fun launch(name: String, beside: Boolean) {
        val pkg = find(name) ?: run { apps = null; find(name) } ?: throw PhoneException("\"$name\" isn't installed")
        val intent = service.packageManager.getLaunchIntentForPackage(pkg)
            ?: throw PhoneException("\"$name\" can't be opened")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (beside) intent.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        else intent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        service.startActivity(intent)
        val until = SystemClock.elapsedRealtime() + 4000
        while (SystemClock.elapsedRealtime() < until) {
            delay(120)
            val front = service.windows.any { w -> w.root?.packageName?.toString() == pkg }
            if (front) {
                delay(300)
                return
            }
        }
    }

    private suspend fun split(name: String) {
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)) {
            throw PhoneException("This screen can't be split")
        }
        delay(900)
        launch(name, beside = true)
    }

    private fun labelOf(pkg: String): String {
        if (pkg.isEmpty()) return ""
        return try {
            val pm = service.packageManager
            "${pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))} ($pkg)"
        } catch (e: PackageManager.NameNotFoundException) {
            pkg
        }
    }

    // ---- screenshot ----

    private class ShotFailed(code: Int) : Exception("Screenshot failed ($code)")

    private suspend fun shot(size: Rect): ByteArray? {
        for (attempt in 1..3) {
            val wait = SHOT_GAP_MS - (SystemClock.elapsedRealtime() - lastShotAt)
            if (wait > 0) delay(wait)
            val bitmap = try {
                grab()
            } catch (e: ShotFailed) {
                null
            }
            lastShotAt = SystemClock.elapsedRealtime()
            if (bitmap != null) {
                return withContext(Dispatchers.Default) {
                    val scale = minOf(1f, IMAGE_WIDTH.toFloat() / size.width().coerceAtLeast(1))
                    val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
                    val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
                    val small = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, w, h, true) else bitmap
                    val out = ByteArrayOutputStream()
                    small.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                    if (small !== bitmap) small.recycle()
                    bitmap.recycle()
                    out.toByteArray()
                }
            }
        }
        return null
    }

    private suspend fun grab(): Bitmap = suspendCancellableCoroutine { cont ->
        service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    val buffer = result.hardwareBuffer
                    val hw = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                    val copy = hw?.copy(Bitmap.Config.ARGB_8888, false)
                    hw?.recycle()
                    buffer.close()
                    if (!cont.isActive) return
                    if (copy != null) cont.resume(copy) else cont.resumeWithException(ShotFailed(-1))
                }

                override fun onFailure(errorCode: Int) {
                    if (cont.isActive) cont.resumeWithException(ShotFailed(errorCode))
                }
            })
    }

    companion object {
        const val IMAGE_WIDTH = 768
        const val JPEG_QUALITY = 72
        const val SHOT_GAP_MS = 350L
        const val QUIET_GAP_MS = 280L
        const val QUIET_MAX_MS = 1800L
    }
}
