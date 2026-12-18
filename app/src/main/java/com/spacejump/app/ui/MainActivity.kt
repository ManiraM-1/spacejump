package com.spacejump.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.spacejump.app.R
import com.spacejump.app.agent.Phase
import com.spacejump.app.data.AppSettings
import com.spacejump.app.data.SecretStore
import com.spacejump.app.model.Models
import com.spacejump.app.service.SessionBus
import com.spacejump.app.service.SpaceJumpService
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var secrets: SecretStore
    private lateinit var settings: AppSettings

    private lateinit var accessibilityState: TextView
    private lateinit var micState: TextView
    private lateinit var keyState: TextView
    private lateinit var keyInput: EditText
    private lateinit var primaryInput: AutoCompleteTextView
    private lateinit var fallbackInput: AutoCompleteTextView
    private lateinit var languageInput: EditText
    private lateinit var talkButton: Button
    private lateinit var statusView: TextView
    private lateinit var heardView: TextView
    private lateinit var logView: TextView

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { talk() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        secrets = SecretStore(this)
        settings = AppSettings(this)

        accessibilityState = findViewById(R.id.accessibility_state)
        micState = findViewById(R.id.mic_state)
        keyState = findViewById(R.id.key_state)
        keyInput = findViewById(R.id.key_input)
        primaryInput = findViewById(R.id.primary_model)
        fallbackInput = findViewById(R.id.fallback_model)
        languageInput = findViewById(R.id.language)
        talkButton = findViewById(R.id.talk)
        statusView = findViewById(R.id.status)
        heardView = findViewById(R.id.heard)
        logView = findViewById(R.id.log)

        val presets = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, Models.choices)
        primaryInput.setAdapter(presets)
        fallbackInput.setAdapter(presets)
        primaryInput.setText(settings.primaryModel, false)
        fallbackInput.setText(settings.fallbackModel, false)
        languageInput.setText(settings.language)

        findViewById<Button>(R.id.open_accessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.grant_mic).setOnClickListener { askMic.launch(Manifest.permission.RECORD_AUDIO) }
        findViewById<Button>(R.id.save_key).setOnClickListener {
            secrets.openRouterKey = keyInput.text.toString()
            keyInput.setText("")
            refresh()
        }
        findViewById<Button>(R.id.save_models).setOnClickListener {
            saveModels()
            Toast.makeText(this, "Saved. Applies to the next session.", Toast.LENGTH_SHORT).show()
        }
        talkButton.setOnClickListener {
            if (SessionBus.running.value) {
                SpaceJumpService.instance?.stopSession()
            } else if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
                askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                talk()
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { SessionBus.serviceConnected.collect { refresh() } }
                launch { SessionBus.running.collect { refresh() } }
                launch {
                    SessionBus.status.collect { s ->
                        val label = if (s.countdown != null) "${s.label} in ${s.countdown}" else s.label
                        statusView.text = if (s.detail.isEmpty()) label else "$label: ${s.detail}"
                        statusView.setTextColor(
                            ContextCompat.getColor(
                                this@MainActivity,
                                if (s.phase == Phase.ERROR) R.color.error else R.color.text_primary
                            )
                        )
                    }
                }
                launch { SessionBus.heard.collect { heardView.text = if (it.isEmpty()) "" else "Heard: \u201C$it\u201D" } }
                launch { SessionBus.log.collect { logView.text = it.asReversed().joinToString("\n") } }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun saveModels() {
        settings.primaryModel = primaryInput.text.toString().ifBlank { Models.DEFAULT_MAIN }
        settings.fallbackModel = fallbackInput.text.toString()
        settings.language = languageInput.text.toString()
    }

    private fun talk() {
        val service = SpaceJumpService.instance
        when {
            service == null -> toast("Turn on SpaceJump in Accessibility settings first")
            !granted(Manifest.permission.RECORD_AUDIO) -> askMic.launch(Manifest.permission.RECORD_AUDIO)
            else -> {
                saveModels()
                val problem = service.startSession()
                if (problem != null) toast(problem) else moveTaskToBack(true)
            }
        }
        refresh()
    }

    private fun refresh() {
        if (!::talkButton.isInitialized) return
        val connected = SpaceJumpService.instance != null
        accessibilityState.text = if (connected) "Accessibility: on" else "Accessibility: off — turn on SpaceJump"
        micState.text = if (granted(Manifest.permission.RECORD_AUDIO)) "Microphone: allowed" else "Microphone: not allowed"
        keyState.text = if (secrets.openRouterKey.isNotBlank()) "OpenRouter key: saved" else "OpenRouter key: missing"
        talkButton.text = if (SessionBus.running.value) "Stop" else "Talk"
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
}
