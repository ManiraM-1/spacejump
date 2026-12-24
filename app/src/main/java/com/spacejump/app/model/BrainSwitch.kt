package com.spacejump.app.model

/** What SpaceJump says, once, when the backup brain takes over from the main one. */
object BrainSwitch {
    fun message(brains: Brains.Pick, why: String): String? {
        val backup = brains.backup ?: return null
        val mainFree = brains.main.provider == Provider.GEMINI
        val backupFree = backup.provider == Provider.GEMINI
        return when {
            mainFree && why.contains("today's free", ignoreCase = true) ->
                "Today's free Google limit is used, so I'm using your paid ${paidName(backup)} for now."
            mainFree -> "The free brain is busy, so I'm using your paid ${paidName(backup)} for now."
            backupFree && why.contains("credits are too low") ->
                "Your ${brains.main.provider.label} credit ran out, so I'm carrying on with the free Google brain."
            backupFree -> "Your paid brain isn't answering, so I'm using the free Google brain for now."
            else -> "Your main model isn't answering, so I'm using your backup."
        }
    }

    private fun paidName(b: Brains.Brain): String =
        if (b.model.contains("deepseek", ignoreCase = true)) "DeepSeek" else b.model.substringAfter('/')
}
