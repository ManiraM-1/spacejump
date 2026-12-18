package com.spacejump.app.model

data class Element(
    val id: Int,
    val role: String,
    val name: String,
    val ref: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val editable: Boolean,
    val toggle: Boolean,
    val pkg: String = "",
) {
    val cx: Int get() = (left + right) / 2
    val cy: Int get() = (top + bottom) / 2
    val area: Long get() = (right - left).toLong() * (bottom - top)

    fun contains(x: Int, y: Int) = x in left..right && y in top..bottom
}

class Screen(
    val widthPx: Int,
    val heightPx: Int,
    val elements: List<Element>,
    val appLabel: String,
    val pkg: String,
    val keyboard: Boolean,
    val jpeg: ByteArray?,
    val takenAt: Long,
    val pkgs: List<String> = listOf(pkg),
) {
    val fingerprint: Int = (listOf(pkg) + elements.map { "${it.role}:${it.left},${it.top},${it.right},${it.bottom}" }).hashCode()

    fun element(id: Int): Element? = elements.firstOrNull { it.id == id }

    fun elementAt(x: Int, y: Int): Element? = elements.filter { it.contains(x, y) }.minByOrNull { it.area }

    fun gx(px: Int): Int = if (widthPx > 0) px * 1000 / widthPx else 0
    fun gy(py: Int): Int = if (heightPx > 0) py * 1000 / heightPx else 0
    fun px(gx: Int): Int = gx * widthPx / 1000
    fun py(gy: Int): Int = gy * heightPx / 1000

    fun pointOf(move: Move): Pair<Int, Int>? = when (move) {
        is Move.Tap -> element(move.id)?.let { it.cx to it.cy }
        is Move.TapAt -> px(move.gx) to py(move.gy)
        else -> null
    }

    fun targetOf(move: Move): Element? = pointOf(move)?.let { (x, y) ->
        if (move is Move.Tap) element(move.id) else elementAt(x, y)
    }
}

data class PlanRequest(
    val goal: String,
    val speaking: Boolean,
    val history: List<Pair<Move, String>>,
    val screen: Screen,
)
