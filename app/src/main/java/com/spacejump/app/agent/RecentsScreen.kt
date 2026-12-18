package com.spacejump.app.agent

import com.spacejump.app.model.Element
import com.spacejump.app.model.Screen

/** Finds the button that closes every app on the recent apps screen. Phone brands name it differently. */
object RecentsScreen {
    private val names = listOf("clear all", "close all", "close all apps", "clear all apps", "dismiss all", "clear", "close all tabs")
        .map { Words.of(it) }

    fun clearAll(screen: Screen): Element? {
        val buttons = screen.elements.filter { !it.editable && !it.toggle }
        for (name in names) {
            buttons.firstOrNull { Words.of(it.name) == name || Words.of(it.ref) == name }?.let { return it }
        }
        return null
    }
}
