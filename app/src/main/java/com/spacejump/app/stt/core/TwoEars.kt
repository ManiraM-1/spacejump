package com.spacejump.app.stt.core

import com.spacejump.app.agent.Words

/**
 * Each sentence is heard twice: by the on-device model and by the phone's own recognizer (the
 * online one, given the very same recording). This picks which to act on. On real Indian-English
 * speech the phone's recognizer gets far more words right than the small English model; the
 * model still answers offline, for Telugu, and when the phone's recognizer is slow or fails.
 */
object TwoEars {

    enum class From { MODEL, PHONE }

    data class Choice(val text: String, val other: String?, val from: From, val why: String)

    /**
     * [known] holds words that mean something here: app names on the phone and command words.
     * A model result that names more of them than the phone's wins, since a word like "Swiggy"
     * is easier to trust when it matches what's installed.
     */
    fun choose(model: String, phone: String?, modelIsTelugu: Boolean, known: Set<String>): Choice {
        val m = model.trim()
        val p = phone?.trim().orEmpty()
        if (p.isEmpty()) return Choice(m, null, From.MODEL, if (phone == null) "the phone's recognizer didn't answer in time" else "the phone's recognizer heard nothing")
        if (m.isEmpty()) return Choice(p, null, From.PHONE, "the model heard nothing")
        if (Words.same(m, p)) return Choice(p, null, From.PHONE, "both heard the same")
        if (modelIsTelugu) return Choice(m, p, From.MODEL, "it was Telugu, which the model hears better")
        val mk = Words.of(m).count { it in known }
        val pk = Words.of(p).count { it in known }
        if (mk > pk) return Choice(m, p, From.MODEL, "the model's words match more apps and commands")
        return Choice(p, m, From.PHONE, "the phone's recognizer is better with accents")
    }
}
