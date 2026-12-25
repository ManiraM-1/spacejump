package com.spacejump.app.wake

/** When the phone may listen for the name. Every line has to hold, and it stops as soon as one doesn't. */
data class WakeRules(
    /** The user turned it on. */
    val on: Boolean,
    /** A name has been taught and the model that hears it is on the phone. */
    val ready: Boolean,
    val micAllowed: Boolean,
    /** SpaceJump is turning its own access off, for a payment app or because the user asked. */
    val turningOff: Boolean,
    /** The user is already talking with SpaceJump. */
    val inSession: Boolean,
    val screenOn: Boolean,
    val locked: Boolean,
    val inCall: Boolean,
    /** Another app is recording: it goes first. */
    val micTaken: Boolean,
    /** SpaceJump's own page for teaching and trying the name is using the microphone. */
    val beingTaught: Boolean,
) {
    /** The setting is on and could work: the notice shows. */
    val standingBy get() = on && ready && micAllowed && !turningOff && !inSession
    val listen get() = standingBy && screenOn && !locked && !inCall && !micTaken && !beingTaught
}
