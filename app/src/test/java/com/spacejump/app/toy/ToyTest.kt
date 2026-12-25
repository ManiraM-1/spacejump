package com.spacejump.app.toy

import com.spacejump.app.agent.AgentStatus
import com.spacejump.app.agent.EnglishLines
import com.spacejump.app.agent.Phase
import com.spacejump.app.agent.TeluguLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/** The little pilot: its moves match the approved ones, and it does the right one at the right time. */
class ToyTest {
    private val frame = 1 / 60f

    /** Runs [mind] for [seconds] and gives every pose to [seen]. */
    private class Stage(val mind: ToyMind) {
        var now = 0f
        fun run(seconds: Float, seen: (Pose) -> Unit = {}) {
            val end = now + seconds
            while (now < end) {
                now += 1 / 60f
                seen(mind.pose(now))
            }
        }

        fun until(act: ToyMind.Act, within: Float) {
            val end = now + within
            while (mind.act != act) {
                assertTrue("still ${mind.act}, not $act, after $within s", now < end)
                run(1 / 60f)
            }
        }
    }

    private fun stage(seed: Int = 1) = Stage(ToyMind(Random(seed)))

    @Test fun movesMatchTheApprovedOnes() {
        val lines = checkNotNull(javaClass.classLoader?.getResource("toy-poses.txt")).readText().trim().lines()
        assertTrue(lines.size > 20)
        val figure = Figure()
        for (line in lines) {
            val words = line.split(' ')
            val (move, at) = words[0].split('@')
            val t = at.toFloat()
            val pose = when (move) {
                "idle" -> Moves.idle(t)
                "think" -> Moves.think(t)
                "hooray" -> Moves.hooray(t)
                "fall" -> Moves.fall(t)
                "getup" -> Moves.getUp(t)
                "walk" -> Moves.walk(t, 1)
                "walk_l" -> Moves.walk(t, -1)
                "dance" -> Moves.dance(t)
                "jump" -> Moves.jump(t)
                else -> Moves.land(t)
            }
            Rig.draw(pose, figure)
            val got = listOf(Part.BODY, Part.HEAD, Part.HAND_L, Part.HAND_R, Part.FOOT_L, Part.FOOT_R)
                .flatMap { p -> figure.parts[p.ordinal].filterIndexed { i, _ -> i % 4 < 3 } }
            words.drop(1).forEachIndexed { i, want -> assertEquals("${words[0]} number $i", want.toFloat(), got[i], 0.004f) }
        }
    }

    @Test fun theFootOnTheFloorDoesNotSlide() {
        for (side in intArrayOf(-1, 1)) {
            val figure = Figure()
            var planted: Float? = null
            var worst = 0f
            for (i in 30 until 120) {
                val t = i * frame
                Rig.draw(Moves.walk(t, side), figure)
                val turns = t / 0.66f
                val down = turns - kotlin.math.floor(turns) < 0.53f
                val x = Mat.point(figure.parts[Part.FOOT_L.ordinal], 0f, 0f, 0f)[0] + side * Moves.WALK_SPEED * t
                if (!down) planted = null else worst = max(worst, abs(x - (planted ?: x.also { planted = it })))
            }
            assertTrue("slid by $worst", worst < 0.01f)
        }
    }

    private fun status(phase: Phase, label: String = "", lines: com.spacejump.app.agent.Lines = EnglishLines) = AgentStatus(phase, label, lines = lines)

    @Test fun cheersOnlyForWorkThatGotDone() {
        for (l in listOf(EnglishLines, TeluguLines)) {
            val moods = MoodWatch()
            assertEquals(Mood.WAIT, moods.of(AgentStatus.listening))
            assertEquals(Mood.WORK, moods.of(status(Phase.THINKING, l.thinking, l)))
            assertEquals(Mood.WORK, moods.of(status(Phase.ACTING, "Opening Maps", l)))
            assertEquals(Mood.WON, moods.of(status(Phase.DONE, l.doneTitle, l)))
            // An answer in words: nothing was opened or done, so no cheer.
            moods.of(status(Phase.THINKING, l.thinking, l))
            moods.of(status(Phase.ACTING, l.answer, l))
            assertEquals(Mood.WAIT, moods.of(status(Phase.DONE, l.doneTitle, l)))
            // Stopped halfway, said no, or handed over: no cheer either.
            moods.of(status(Phase.ACTING, "Opening Maps", l))
            assertEquals(Mood.WAIT, moods.of(status(Phase.DONE, l.cancelled, l)))
            moods.of(status(Phase.ACTING, "Opening Maps", l))
            assertEquals(Mood.ASK, moods.of(status(Phase.DONE, l.yourTurn, l).copy(canResume = true)))
            assertEquals(Mood.FAILED, moods.of(status(Phase.ERROR, l.couldnt, l)))
            assertEquals(Mood.ASK, moods.of(status(Phase.CONFIRMING, "Send?", l)))
        }
    }

    @Test fun thinksThenCheersThenRests() {
        val s = stage()
        s.run(1f)
        assertEquals(ToyMind.Act.IDLE, s.mind.act)
        s.mind.feel(Mood.WORK, s.now)
        s.run(6f)
        assertEquals(ToyMind.Act.THINK, s.mind.act)
        s.mind.feel(Mood.WON, s.now)
        s.run(0.3f)
        // SpaceJump goes back to listening right away: the cheer still plays to its end.
        s.mind.feel(Mood.WAIT, s.now)
        s.run(1f)
        assertEquals(ToyMind.Act.HOORAY, s.mind.act)
        s.until(ToyMind.Act.IDLE, 2f)
    }

    @Test fun fallsLiesAndGetsUp() {
        val s = stage()
        s.mind.feel(Mood.WORK, s.now)
        s.run(1f)
        s.mind.feel(Mood.FAILED, s.now)
        s.mind.feel(Mood.WAIT, s.now + 0.01f)
        s.run(1.4f)
        val lying = s.mind.pose(s.now)
        assertEquals(Eyes.OUT, lying.eyes)
        assertTrue("smoke", lying.smoke > 0 && lying[Pose.FLAME] < 0.02f)
        s.until(ToyMind.Act.GET_UP, 2f)
        s.until(ToyMind.Act.IDLE, 2f)
        s.run(0.5f)
        assertEquals(0f, s.mind.pose(s.now)[Pose.FALL], 0.001f)
    }

    @Test fun nearTheLeftEdgeAFallStaysOnTheScreen() {
        val s = stage()
        s.mind.roomLeft = 0.75f
        s.mind.feel(Mood.FAILED, s.now)
        s.run(1.4f)
        val figure = Figure()
        Rig.draw(s.mind.pose(s.now), figure)
        val hairTip = Mat.point(figure.parts[Part.HEAD.ordinal], 0.45f, 0f, 1.95f)[0]
        assertTrue("hair at $hairTip", hairTip > -0.80f)
    }

    @Test fun aNewTaskInterruptsTheFloorAndTheCheer() {
        val s = stage()
        s.mind.feel(Mood.FAILED, s.now)
        s.run(1f)
        s.mind.feel(Mood.WORK, s.now)
        s.until(ToyMind.Act.THINK, 3f)
        s.mind.feel(Mood.WON, s.now)
        s.run(0.5f)
        s.mind.feel(Mood.WORK, s.now)
        s.until(ToyMind.Act.THINK, 1.2f)
    }

    @Test fun carriedWhileATaskEndsItCheersAfterLanding() {
        val s = stage()
        s.mind.feel(Mood.WORK, s.now)
        s.mind.lifted(s.now)
        s.run(1f)
        s.mind.feel(Mood.WON, s.now)
        s.mind.feel(Mood.WAIT, s.now)
        s.run(1f)
        assertEquals(ToyMind.Act.HELD, s.mind.act)
        s.mind.dropped(s.now)
        s.until(ToyMind.Act.HOORAY, 1f)
    }

    @Test fun aTapMakesItJumpAndThenGoOn() {
        val s = stage()
        s.mind.feel(Mood.WORK, s.now)
        s.run(1f)
        s.mind.tapped(s.now)
        assertEquals(ToyMind.Act.JUMP, s.mind.act)
        s.until(ToyMind.Act.THINK, 2f)
    }

    @Test fun playsOnlyWhileWaitingAndComesBackToItsPlace() {
        val seen = HashSet<ToyMind.Act>()
        var far = 0f
        for (seed in 1..6) {
            val s = stage(seed)
            s.mind.roomLeft = 5f
            s.mind.roomRight = 2f
            s.run(180f) { seen.add(s.mind.act); far = max(far, abs(s.mind.along)) }
            // It walks, but ends where the user put it.
            if (abs(s.mind.along) > 0.05f) s.run(12f)
            assertTrue("away by ${s.mind.along}", abs(s.mind.along) < 0.05f || s.mind.act == ToyMind.Act.WALK)
            s.mind.feel(Mood.WORK, s.now)
            s.run(4f)
            s.run(120f) { assertEquals(ToyMind.Act.THINK, s.mind.act) }
        }
        assertTrue("$seen", seen.containsAll(listOf(ToyMind.Act.WALK, ToyMind.Act.DANCE, ToyMind.Act.JUMP)))
        assertTrue("walked $far", far in 0.6f..1.36f)
    }

    /** Whatever comes in, one picture never jumps from the one before it. */
    @Test fun neverJerks() {
        val dice = Random(7)
        val s = stage(3)
        var before: Array<FloatArray>? = null
        val hair = HairSpring()
        repeat(4000) {
            when (dice.nextInt(40)) {
                0 -> s.mind.feel(Mood.entries.random(dice), s.now)
                1 -> s.mind.tapped(s.now)
                2 -> if (s.mind.act != ToyMind.Act.WALK && abs(s.mind.along) < 0.01f) s.mind.lifted(s.now)
                3, 4 -> s.mind.dropped(s.now)
                5 -> s.mind.pull = dice.nextFloat() - 0.5f
            }
            s.run(frame / 2) { p ->
                hair.swing(p, frame, s.mind.along, 0f)
                assertTrue(p.v.all { it.isFinite() })
                val bones = Rig.bones(p)
                val now = arrayOf(Mat.point(bones[1], 0f, 0f, 0.6f), Mat.point(bones[2], 0f, 0f, 1.5f))
                for (p2 in now) p2[0] += s.mind.along
                before?.let { old -> for (i in 0..1) {
                    val step = Mat.length(Mat.minus(now[i], old[i]))
                    // A landing is the quickest move there is.
                    assertTrue("${s.mind.act} jumped $step", step < 0.30f)
                } }
                before = now
            }
        }
    }

    @Test fun staysOnTheScreenAndBelowTheBar() {
        val place = ToyPlace(width = 1080, height = 2400, top = 100, bottom = 60, density = 3f)
        for (x in listOf(-500f, 0f, 540f, 3000f)) for (y in listOf(-500f, 0f, 1200f, 5000f)) {
            val (px, py) = place.keep(x, y)
            assertTrue(px >= 120f && px <= 960f)
            // The hair stays under the bar, and the feet above the phone's own bar.
            assertTrue(py - 122 * 3 >= 100 + 60 * 3 && py <= 2340f)
            val (bx, by) = place.from(place.shareX(px), place.shareY(py))
            assertEquals(px, bx, 1f)
            assertEquals(py, by, 1f)
        }
        // Turned to the side, the screen is short: the pilot still fits as well as it can.
        val (_, low) = ToyPlace(2400, 1080, 60, 60, 3f).keep(1200f, 5000f)
        assertTrue(low <= 1080f)
        assertFalse(low.isNaN())
    }
}
