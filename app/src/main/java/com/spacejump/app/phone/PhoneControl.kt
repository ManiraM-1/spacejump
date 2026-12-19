package com.spacejump.app.phone

import com.spacejump.app.model.Move
import com.spacejump.app.model.Screen
import kotlinx.coroutines.delay

class PhoneException(message: String) : Exception(message)

interface PhoneControl {
    suspend fun capture(includeImage: Boolean): Screen
    suspend fun perform(move: Move, screen: Screen)
    suspend fun fingerprint(): Int
    suspend fun waitQuiet()

    /** A screenshot of the screen as it is now, or null when it can't be taken. */
    suspend fun screenshot(): ByteArray? = null

    /** The names of the apps that can be opened. */
    suspend fun appNames(): List<String> = emptyList()

    /** Closes the app in front (through the recent apps screen) and goes home. */
    suspend fun closeFrontApp(selfPkg: String) {
        perform(Move.Home, capture(includeImage = false))
    }

    /** Waits until the screen differs from [from], for at most [ms]. True when it changed. */
    suspend fun waitChange(from: Int, ms: Long): Boolean {
        var left = ms
        while (left > 0) {
            if (fingerprint() != from) return true
            delay(100)
            left -= 100
        }
        return fingerprint() != from
    }
}
