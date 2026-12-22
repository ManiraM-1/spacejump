package com.spacejump.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.spacejump.app.data.AppSettings
import com.spacejump.app.data.SecretStore
import com.spacejump.app.service.SpaceJumpService

object Setup {
    const val TOTAL = 3

    fun accessibilityOn() = SpaceJumpService.instance != null

    fun micAllowed(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun keySaved(secrets: SecretStore) = secrets.openRouterKey.isNotBlank()

    /** Experiment: the free brain's own key also lets a session start. */
    private fun anyKey(context: Context, secrets: SecretStore) =
        keySaved(secrets) || (AppSettings(context).freeBrain && secrets.geminiKey.isNotBlank())

    fun missing(context: Context, secrets: SecretStore): List<String> = buildList {
        if (!accessibilityOn()) add("turn on Accessibility")
        if (!micAllowed(context)) add("allow the microphone")
        if (!anyKey(context, secrets)) add("add an AI key (OpenRouter or free Google)")
    }
}
