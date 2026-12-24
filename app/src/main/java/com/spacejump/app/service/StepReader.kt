package com.spacejump.app.service

import com.spacejump.app.agent.AgentStatus
import com.spacejump.app.agent.Echo
import com.spacejump.app.agent.Phase

/**
 * While TalkBack is on, picks which steps TalkBack reads out: each new step once, never over
 * SpaceJump's own voice, and not when SpaceJump has just said the same thing. Answers, questions
 * and results are already spoken by SpaceJump. Only where it is going is read: the app it opens or
 * searches, and each new step of a goal with several steps. Taps and scrolls are not.
 */
class StepReader {
    private var lastRead: String? = null
    /** A step that came while SpaceJump was talking, read once it's quiet. */
    private var waiting: String? = null

    /** A new status. Returns the words to read now, or null. */
    fun onStatus(status: AgentStatus, speaking: String?, justSaid: String?): String? {
        val line = lineFor(status)
        waiting = null
        if (line == null || line == lastRead) return null
        if (speaking != null) {
            waiting = line
            return null
        }
        return read(line, justSaid)
    }

    /** SpaceJump stopped talking. Returns the step that waited, if it is still the one showing. */
    fun onQuiet(justSaid: String?): String? {
        val line = waiting ?: return null
        waiting = null
        if (line == lastRead) return null
        return read(line, justSaid)
    }

    private fun read(line: String, justSaid: String?): String? {
        lastRead = line
        if (justSaid != null && Echo.sameMessage(line, justSaid)) return null
        return line
    }

    companion object {
        /** Moves worth reading: they say where SpaceJump is going. "Tapping" or "Scrolling" says nothing. */
        private val readable = listOf("Opening ", "Searching ", "Splitting screen with ", "Closing ")

        fun lineFor(status: AgentStatus): String? {
            if (status.approval != null || status.canResume) return null
            val progress = status.progress
            // A goal with several steps: each step once, when it starts.
            if (progress != null && progress.total >= 2) {
                if (status.phase != Phase.ACTING && status.phase != Phase.THINKING) return null
                val now = progress.current.trim().trimEnd('.')
                return if (now.isEmpty()) "${progress.label}." else "${progress.label}. $now."
            }
            if (status.phase != Phase.ACTING) return null
            val label = status.label.trim()
            return label.takeIf { l -> readable.any { l.startsWith(it) } }
        }
    }
}
