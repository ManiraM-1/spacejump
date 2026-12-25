package com.spacejump.app.toy

import com.spacejump.app.agent.AgentStatus
import com.spacejump.app.agent.Phase
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sign
import kotlin.random.Random

/** What the toy should feel, from what SpaceJump is doing. */
internal enum class Mood { WAIT, ASK, WORK, WON, FAILED }

/** Reads the [Mood] from each status. It cheers only for a task that did something, not for a chat answer. */
internal class MoodWatch {
    private var acted = false

    fun of(s: AgentStatus): Mood = when {
        s.approval != null || s.canResume || s.phase == Phase.CONFIRMING -> Mood.ASK
        s.phase == Phase.THINKING -> Mood.WORK
        s.phase == Phase.ACTING -> {
            if (s.label != s.lines.answer && s.label != s.lines.doneTitle) acted = true
            Mood.WORK
        }
        s.phase == Phase.ERROR -> Mood.FAILED.also { acted = false }
        s.phase == Phase.DONE -> (if (acted && s.label == s.lines.doneTitle) Mood.WON else Mood.WAIT).also { acted = false }
        else -> Mood.WAIT
    }
}

/**
 * Decides which move the toy makes and blends one move into the next. It thinks while SpaceJump
 * works, cheers when a task is done and falls over when one fails. While SpaceJump only waits, it
 * now and then takes a few steps, dances or jumps. Times are seconds; all calls come from one thread.
 */
internal class ToyMind(private val random: Random = Random.Default) {
    enum class Act { IDLE, ASK, THINK, HOORAY, JUMP, DANCE, WALK, HELD, LAND, FALL, GET_UP }

    var act = Act.IDLE
        private set
    private var since = 0f
    private var mood = Mood.WAIT
    /** A cheer or a fall that has to wait until the toy is put down. */
    private var owed: Act? = null
    private var playAt = FIRST_PLAY

    /** The move being left, and how long it takes to blend out of it. */
    private var before: ((Float) -> Pose)? = null
    private var blendFor = 0f

    /** How far the toy has walked from where the user put it, in its own units. */
    var along = 0f
        private set
    private var walkFrom = 0f
    private var walkTo = 0f

    /** Free space to the left and right of the toy on the screen, in its own units. */
    var roomLeft = 9f
    var roomRight = 9f
    private var slide = 0f
    /** How long the last fall took, the time on the floor included. */
    private var lay = Moves.FALL_S

    /** How hard the finger pulls to the side. */
    var pull = 0f
    private var swing = 0f
    private var last = 0f

    /** Fast moves are drawn at full rate; quiet standing needs fewer pictures. */
    val lively: Boolean get() = act != Act.IDLE && act != Act.ASK

    fun feel(m: Mood, now: Float) {
        if (m == mood) return
        mood = m
        when (m) {
            Mood.WON -> react(Act.HOORAY, now)
            Mood.FAILED -> react(Act.FALL, now)
            else -> if (act == Act.IDLE || act == Act.ASK || act == Act.THINK || act == Act.WALK || act == Act.DANCE) {
                if (act != resting()) start(resting(), now)
            }
        }
    }

    private fun react(a: Act, now: Float) {
        when (act) {
            Act.HELD, Act.LAND -> owed = a
            // Already on the floor: one fall is enough, but good news still gets its cheer.
            Act.FALL, Act.GET_UP -> owed = a.takeIf { it != Act.FALL }
            else -> start(a, now)
        }
    }

    fun tapped(now: Float) {
        if (act == Act.IDLE || act == Act.ASK || act == Act.THINK || act == Act.WALK || act == Act.DANCE) start(Act.JUMP, now)
    }

    /** The finger holds the toy. Its window takes over how far it had walked. */
    fun lifted(now: Float) {
        along = 0f
        start(Act.HELD, now)
    }

    fun dropped(now: Float) {
        if (act == Act.HELD) start(Act.LAND, now)
    }

    private fun resting() = when (mood) {
        Mood.WORK -> Act.THINK
        Mood.ASK -> Act.ASK
        else -> Act.IDLE
    }

    private fun start(a: Act, now: Float) {
        val here = look(now)
        val blending = before != null && now - since < blendFor
        val leaving = act
        val left = now - since
        val moved = slide
        // In the middle of a blend, or caught in the air: go on from exactly this pose.
        before = if (blending || a == Act.HELD) { _ -> here } else { t -> shape(leaving, left + t, moved) }
        if (leaving == Act.FALL) lay = left
        val quick = when (a) {
            Act.HOORAY, Act.FALL -> 0.12f
            Act.LAND -> 0.10f
            Act.JUMP, Act.HELD -> 0.16f
            Act.GET_UP -> 0f
            else -> 0.24f
        }
        act = a
        since = now
        if (a == Act.FALL) slide = maxOf(0f, FALL_LEFT - (roomLeft + along))
        if (a == Act.IDLE) playAt = now + 14f + random.nextFloat() * 16f
        if (a == Act.HELD) swing = 0f
        // The farther the pilot has to move, the longer it takes: it never snaps into a pose.
        val far = Mat.length(Mat.minus(headOf(here), headOf(shape(a, 0f, slide))))
        blendFor = if (a == Act.GET_UP) quick else maxOf(quick, far * 0.28f)
    }

    private fun headOf(p: Pose) = Mat.point(Rig.bones(p)[2], 0f, 0f, 1.5f)

    private fun shape(a: Act, t: Float, slide: Float): Pose = when (a) {
        Act.IDLE -> Moves.idle(t)
        Act.ASK -> Moves.ask(t)
        Act.THINK -> Moves.think(t)
        Act.HOORAY -> Moves.hooray(t)
        Act.JUMP -> Moves.jump(t)
        Act.DANCE -> Moves.dance(t)
        Act.WALK -> Moves.walk(t, if (walkTo < walkFrom) -1 else 1)
        Act.HELD -> Moves.held(t, swing)
        Act.LAND -> Moves.land(t)
        Act.FALL -> Moves.fall(t, slide)
        Act.GET_UP -> Moves.getUp(t, slide, lay)
    }

    /** Moves on to the next move when this one is over. */
    private fun next(now: Float) {
        val t = now - since
        when (act) {
            Act.HOORAY -> if (t > Moves.HOORAY_S || (t > 1.3f && mood == Mood.WORK)) start(resting(), now)
            Act.JUMP -> if (t > Moves.JUMP_S) start(resting(), now)
            Act.DANCE -> if (t > Moves.DANCE_S) start(resting(), now)
            Act.LAND -> if (t > Moves.LAND_S) {
                val a = owed
                owed = null
                start(a ?: resting(), now)
            }
            Act.FALL -> if (t > Moves.FALL_S || (t > 1.5f && mood == Mood.WORK)) start(Act.GET_UP, now)
            Act.GET_UP -> if (t > Moves.GET_UP_S) {
                val a = owed
                owed = null
                start(a ?: resting(), now)
            }
            Act.WALK -> {
                val far = abs(walkTo - walkFrom)
                along = walkFrom + sign(walkTo - walkFrom) * min(far, stepped(t, far))
                if (t >= walkTime(far)) {
                    along = walkTo
                    start(resting(), now)
                    // Away from its place: look around, then come back.
                    if (act == Act.IDLE && abs(along) > 0.05f) playAt = now + 2.2f
                }
            }
            Act.IDLE -> if (now > playAt && mood != Mood.WORK) play(now)
            Act.ASK, Act.THINK, Act.HELD -> Unit
        }
    }

    private fun play(now: Float) {
        if (abs(along) > 0.05f) {
            walk(0f, now)
            return
        }
        when (random.nextInt(10)) {
            in 0..4 -> {
                val right = roomRight > roomLeft
                val far = min(WALK_FAR, (if (right) roomRight else roomLeft) - WALK_ROOM)
                if (far > 0.5f) walk(if (right) far else -far, now) else start(Act.JUMP, now)
            }
            in 5..7 -> start(Act.DANCE, now)
            else -> start(Act.JUMP, now)
        }
    }

    private fun walk(to: Float, now: Float) {
        walkFrom = along
        walkTo = to
        start(Act.WALK, now)
    }

    private fun walkTime(far: Float) = far / Moves.WALK_SPEED + GATHER

    /** Gathers speed, walks at the pace of its feet, and slows down. */
    private fun stepped(t: Float, far: Float): Float {
        val d = walkTime(far)
        return Moves.WALK_SPEED * when {
            t < GATHER -> t * t / (2 * GATHER)
            t < d - GATHER -> t - GATHER / 2
            t < d -> (d - GATHER) - (d - t) * (d - t) / (2 * GATHER)
            else -> d - GATHER
        }
    }

    fun pose(now: Float): Pose {
        val dt = (now - last).coerceIn(0f, 0.1f)
        if (dt > 0f) {
            last = now
            swing += (pull.coerceIn(-0.42f, 0.42f) - swing) * (1 - exp(-dt / 0.12f))
            next(now)
        }
        return look(now)
    }

    private fun look(now: Float): Pose {
        val t = now - since
        val p = shape(act, t, slide)
        val from = before
        if (from == null || t >= blendFor) return p
        return Pose.blend(from(t), p, Moves.ease(t / blendFor))
    }

    private companion object {
        const val FIRST_PLAY = 12f
        /** How far left of its feet a fallen pilot reaches. */
        const val FALL_LEFT = 1.50f
        const val WALK_FAR = 1.35f
        const val WALK_ROOM = 0.75f
        const val GATHER = 0.28f
    }
}

/** The hair swings after the head like a soft spring. */
internal class HairSpring {
    private var x = 0f
    private var y = 0f
    private var vx = 0f
    private var vy = 0f
    private var at: FloatArray? = null
    private var speed = floatArrayOf(0f, 0f, 0f)

    /** [carryX] and [carryZ]: where the whole toy is on the screen, in its own units. */
    fun swing(p: Pose, dt: Float, carryX: Float, carryZ: Float) {
        val head = Rig.bones(p)[2]
        val now = Mat.point(head, 0f, 0f, 1.9f).also { it[0] += carryX; it[2] += carryZ }
        val old = at
        at = now
        if (old == null || dt <= 0f || dt > 0.06f) {
            speed = floatArrayOf(0f, 0f, 0f)
            return
        }
        val v = FloatArray(3) { (now[it] - old[it]) / dt }
        val pull = FloatArray(3) { (v[it] - speed[it]) / dt }
        speed = v
        // The pull as the head feels it: sideways and front to back.
        val side = Mat.unit(Mat.way(head, 1f, 0f, 0f))
        val back = Mat.unit(Mat.way(head, 0f, 1f, 0f))
        val ax = Mat.dot(pull, side).coerceIn(-40f, 40f)
        val ay = Mat.dot(pull, back).coerceIn(-40f, 40f)
        val steps = 8
        val h = dt / steps
        repeat(steps) {
            vx += (-ax - x * 260 - vx * 9) * h; x += vx * h
            vy += (-ay - y * 260 - vy * 9) * h; y += vy * h
        }
        p[Pose.HAIR] = (p[Pose.HAIR] + x * 9).coerceIn(-1f, 1f)
        p[Pose.HAIR + 1] = (p[Pose.HAIR + 1] + y * 9).coerceIn(-1f, 1f)
    }
}
