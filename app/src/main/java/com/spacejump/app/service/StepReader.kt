package com.spacejump.app.service

import com.spacejump.app.agent.AgentStatus
import com.spacejump.app.agent.Echo
import com.spacejump.app.agent.Phase

/**
 * While TalkBack is on, picks which steps TalkBack reads out: each new step once, never over
 * SpaceJump's own voice, and not when SpaceJump has just said the same thing. Answers, questions
 * and results are already spoken by SpaceJump, so only the steps it works through are read.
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
        /** Labels shown while SpaceJump says the answer itself. */
        private val spokenLabels = setOf("Answer")

        fun lineFor(status: AgentStatus): String? {
            if (status.phase != Phase.ACTING || status.approval != null || status.canResume) return null
            if (status.label.isBlank() || status.label in spokenLabels) return null
            val progress = status.progress ?: return status.label
            return "${status.label}. ${progress.label}."
        }
    }
}
