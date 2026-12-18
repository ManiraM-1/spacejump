package com.spacejump.app.agent

enum class QuickCommand {
    STOP, HOME, BACK, SCROLL_DOWN, SCROLL_UP, CLOSE_ALL;

    companion object {
        private val fillers = setOf("please", "hey", "ok", "okay", "now", "just", "um", "uh", "spacejump")
        private val phrases = mapOf(
            STOP to setOf("stop", "stop it", "cancel", "cancel that", "never mind", "nevermind", "abort", "enough"),
            HOME to setOf("home", "go home", "home screen", "go to home", "go to the home screen"),
            BACK to setOf("back", "go back"),
            SCROLL_DOWN to setOf("scroll down", "scroll", "down"),
            SCROLL_UP to setOf("scroll up", "up"),
            CLOSE_ALL to setOf(
                "close everything", "close all", "close all apps", "close all the apps", "close the apps",
                "clear everything", "clear all", "clear all apps", "clear all the apps", "close all windows",
            ),
        )

        fun match(utterance: String): QuickCommand? {
            val kept = Words.of(utterance).filter { it !in fillers }
            val collapsed = kept.filterIndexed { i, w -> i == 0 || kept[i - 1] != w }.joinToString(" ")
            if (collapsed.isEmpty()) return null
            return phrases.entries.firstOrNull { collapsed in it.value }?.key
        }
    }
}
