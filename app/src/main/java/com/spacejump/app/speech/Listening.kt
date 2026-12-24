package com.spacejump.app.speech

/** Something that listens for the user's sentences during a session. */
interface Listening {
    /** What SpaceJump is saying right now, or null when it is quiet. */
    var speaking: String?
    /** App names and command words to expect, where the listener can use them. */
    var bias: List<String>
    /**
     * The mute button: while true, nothing said is heard or acted on. A sentence being spoken when
     * it turns on is dropped; listening carries on as before when it turns off.
     */
    var muted: Boolean
    /** TalkBack just read [text] out for SpaceJump: the mic may hear it, so it isn't taken as words to act on. */
    fun readOut(text: String) {}
    /** The sound of SpaceJump's voice has just stopped ([speaking] clears a moment later). */
    fun voiceEnded() {}
    /** Forgets sentences already said that are still being checked: the user pressed Stop. */
    fun dropWaiting() {}
    fun start()
    fun stop()
}
