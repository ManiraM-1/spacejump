package com.spacejump.app.phone

import com.spacejump.app.model.Move
import com.spacejump.app.model.Screen

class PhoneException(message: String) : Exception(message)

interface PhoneControl {
    suspend fun capture(includeImage: Boolean): Screen
    suspend fun perform(move: Move, screen: Screen)
    suspend fun fingerprint(): Int
    suspend fun waitQuiet()
}
