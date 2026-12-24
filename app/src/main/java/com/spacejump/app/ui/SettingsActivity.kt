package com.spacejump.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.spacejump.app.BuildConfig
import com.spacejump.app.R
import com.spacejump.app.data.AppSettings
import com.spacejump.app.data.MemoryStore
import com.spacejump.app.model.ApiKeys
import com.spacejump.app.model.Brains
import com.spacejump.app.model.Models
import com.spacejump.app.stt.SpeechModels
import com.spacejump.app.stt.SttPrefs
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import com.spacejump.app.data.SecretStore
import com.spacejump.app.service.SessionBus
import com.spacejump.app.service.SpaceJumpService
import com.spacejump.app.phone.PaymentApps
import com.spacejump.app.phone.PaymentPolicy

class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: AppSettings
    private lateinit var secrets: SecretStore
    private lateinit var setupRows: LinearLayout
    private lateinit var modelRows: LinearLayout
    private lateinit var assistantRows: LinearLayout
    private lateinit var helpRows: LinearLayout

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        settings = AppSettings(this)
        secrets = SecretStore(this)
        setupRows = findViewById(R.id.setup_rows)
        modelRows = findViewById(R.id.model_rows)
        assistantRows = findViewById(R.id.assistant_rows)
        helpRows = findViewById(R.id.help_rows)
        findViewById<ImageButton>(R.id.back).setOnClickListener { finish() }
        findViewById<TextView>(R.id.version).text = "SpaceJump ${BuildConfig.VERSION_NAME}"
        // The speech download keeps going in the background; its row follows it here.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                SpeechModels.state.collect { render() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun chooseExcludedApps() {
        val automatic = PaymentPolicy(PaymentApps.automatic(this))
        val selected = PaymentApps.extra(this).toMutableSet()
        val apps = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0
        ).map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName && !automatic.protects(it.first) }
            .sortedBy { it.second.lowercase() }
        MaterialAlertDialogBuilder(this)
            .setTitle("Turn off SpaceJump access when I open…")
            .setMultiChoiceItems(apps.map { it.second }.toTypedArray(),
                BooleanArray(apps.size) { apps[it].first in selected }) { _, i, checked ->
                if (checked) selected.add(apps[i].first) else selected.remove(apps[i].first)
            }
            .setNegativeButton("Cancel", null)
            .setPositiveButton(if (SessionBus.running.value) "Save and stop session" else "Save") { _, _ ->
                PaymentApps.save(this, selected)
                SpaceJumpService.instance?.reloadPaymentApps()
            }.show()
    }

    private fun render() {
        setupRows.removeAllViews()
        val accessibility = Setup.accessibilityOn()
        val mic = Setup.micAllowed(this)
        val key = secrets.openRouterKey
        setupRows.addView(row("Accessibility", if (accessibility) "On" else "Turn on", done = accessibility) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        setupRows.addView(row("Excluded apps", "Choose apps") { chooseExcludedApps() })
        setupRows.addView(row("Microphone", if (mic) "Allowed" else "Allow", done = mic) {
            if (mic) openAppSettings() else askMic.launch(Manifest.permission.RECORD_AUDIO)
        })
        val mode = settings.brainMode(secrets)
        val free = mode == Brains.Mode.FREE
        val google = secrets.geminiKey
        val viaDeepSeek = settings.paidSource == Brains.Source.DEEPSEEK
        val paidKey = if (viaDeepSeek) secrets.deepseekKey else key
        val brainReady = if (free) google.isNotBlank() else paidKey.isNotBlank()
        setupRows.addView(row("AI brain", when {
            free && google.isBlank() -> "Free · add a Google key"
            free -> "Free · Google"
            paidKey.isBlank() -> "Paid · add a key"
            viaDeepSeek -> "Paid · DeepSeek"
            else -> "Paid · OpenRouter"
        }, done = brainReady) { pickBrain() })
        setupRows.addView(speechRow())

        modelRows.removeAllViews()
        if (free) {
            modelRows.addView(row("Google key", if (google.isBlank()) "Add" else "Saved") { editFreeBrain() })
            modelRows.addView(row("When the free brain is busy", when {
                secrets.deepseekKey.isNotBlank() && viaDeepSeek -> "Your paid DeepSeek"
                key.isNotBlank() -> "Your paid ${Names.model(settings.primaryModel)}"
                secrets.deepseekKey.isNotBlank() -> "Your paid DeepSeek"
                else -> "Wait · no paid key"
            }) { pickPaidSource() })
        } else {
            modelRows.addView(row("Paid key", when {
                paidKey.isBlank() -> if (viaDeepSeek) "DeepSeek · add" else "OpenRouter · add"
                viaDeepSeek && ApiKeys.wrongService(paidKey, ApiKeys.Kind.DEEPSEEK) -> "Check: not a DeepSeek key"
                !viaDeepSeek && ApiKeys.wrongService(paidKey, ApiKeys.Kind.OPENROUTER) -> "Check: not an OpenRouter key"
                viaDeepSeek -> "DeepSeek · saved"
                else -> "OpenRouter · saved"
            }) { pickPaidSource() })
            modelRows.addView(row("Main", if (viaDeepSeek) Names.model(Models.DEEPSEEK_DIRECT) else Names.model(settings.primaryModel)) {
                if (viaDeepSeek) toast("With a DeepSeek key, the main model is DeepSeek V4.1 Flash") else pickModel(main = true)
            })
            val backupValue = when (settings.fallbackModel) {
                Models.BACKUP_FREE -> if (google.isBlank()) "None · no Google key" else "Free Google brain"
                else -> Names.model(settings.fallbackModel)
            }
            modelRows.addView(row("Backup", backupValue) { pickModel(main = false) })
            modelRows.addView(row("Google key", if (google.isBlank()) "Add · free backup" else "Saved") { editFreeBrain() })
        }
        modelRows.addView(row("Speech language", Names.language(settings.language)) { pickLanguage() })

        assistantRows.removeAllViews()
        assistantRows.addView(row("Before sending or calling", if (settings.askFirst) "Ask me" else "3-second countdown") {
            pickConfirmStyle()
        })
        assistantRows.addView(row("Top bar", BarStyle.of(settings.barStyle).label) { pickBarStyle() })
        assistantRows.addView(row("What I remember", "${MemoryStore.of(this).all.size} things") {
            startActivity(Intent(this, MemoryActivity::class.java))
        })

        helpRows.removeAllViews()
        helpRows.addView(row("Session log", "For bug reports") { showLog() })
        helpRows.addView(row("Keep SpaceJump on", "If your phone turns it off") { KeepOnDialog.showSteps(this) })
        // For testing only: hidden in the public release.
        if (com.spacejump.app.BuildConfig.DEV_TOOLS) {
            helpRows.addView(row("Save screen dump", "Any app, in 6 s") { saveScreenDump() })
            helpRows.addView(row("Speech test", "Compare how each model hears you") {
                startActivity(Intent(this, com.spacejump.app.stt.SttTestActivity::class.java))
            })
        }
        helpRows.addView(row("Report a problem", "GitHub") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ManiraM-1/spacejump/issues/new/choose")))
        })
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    private fun row(title: String, value: String, done: Boolean? = null, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.bg_row)
            minimumHeight = dp(58)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { bottomMargin = dp(8) }
        }
        if (done != null) {
            val badge = FrameLayout(this).apply {
                background = ContextCompat.getDrawable(this@SettingsActivity, if (done) R.drawable.bg_check else R.drawable.bg_todo)
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(14) }
            }
            if (done) badge.addView(ImageView(this).apply { setImageResource(R.drawable.ic_check) })
            row.addView(badge)
        }
        row.addView(TextView(this).apply {
            text = title
            setTextAppearance(R.style.RowTitle)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(TextView(this).apply {
            text = value
            setTextAppearance(R.style.RowValue)
            if (done == false) setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.amber))
        })
        row.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_chevron)
            layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(10) }
        })
        return row
    }

    private fun input(hint: String, password: Boolean): EditText = EditText(this).apply {
        this.hint = hint
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or (if (password) InputType.TYPE_TEXT_VARIATION_PASSWORD else 0)
    }

    private fun padded(view: View): View = FrameLayout(this).apply {
        setPadding(dp(24), dp(8), dp(24), 0)
        addView(view)
    }

    /** On-device speech: download the models, follow the download, or switch them on and off. */
    private fun speechRow(): View {
        val language = settings.language
        val missing = SpeechModels.missingMb(this, language)
        val state = SpeechModels.state.value
        val value = when {
            state is SpeechModels.State.Downloading -> "Downloading ${state.percent}%"
            missing > 0 && state is SpeechModels.State.Failed -> "Try again · ${state.reason.take(30)}"
            // The size is in the download prompt; here the row says why to download.
            missing > 0 -> "Download for faster responses"
            SpeechModels.inUse(this) -> "On"
            else -> "Off · phone recognizer"
        }
        val ready = missing == 0 && SpeechModels.inUse(this)
        return row("On-device speech", value, done = ready) {
            when {
                SpeechModels.downloading -> MaterialAlertDialogBuilder(this)
                    .setTitle("Stop the download?")
                    .setPositiveButton("Stop") { _, _ -> SpeechModels.cancel() }
                    .setNegativeButton("Keep going", null)
                    .show()
                missing > 0 -> offerSpeechDownload()
                else -> {
                    val prefs = SttPrefs(this)
                    prefs.useModels = !prefs.useModels
                    toast(if (prefs.useModels) "On-device speech on" else "Using the phone's recognizer")
                    render()
                }
            }
        }
    }

    private fun offerSpeechDownload() {
        val mb = SpeechModels.missingMb(this, settings.language)
        MaterialAlertDialogBuilder(this)
            .setTitle("Download on-device speech?")
            .setMessage(
                "SpaceJump will hear you with free models that run on this phone, in English and Telugu. " +
                    "If you also save a Google AI Studio key, Gemini hears each command too. " +
                    "It's a one-time download of about $mb MB, best on Wi-Fi. " +
                    "Until it finishes, the phone's own recognizer is used."
            )
            .setPositiveButton("Download") { _, _ ->
                SpeechModels.download(this, settings.language)
                render()
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    /** Free or paid: which brain thinks. */
    private fun pickBrain() {
        val secondary = ContextCompat.getColor(this, R.color.text_secondary)
        val labels: Array<CharSequence> = arrayOf(
            choice(
                "Free", "Gemini Flash-Lite on your own free Google key · about 1 second a step. " +
                    "Google sets a daily free limit and may use what's sent to improve its products.", secondary,
            ),
            choice("Paid", "DeepSeek with your OpenRouter or DeepSeek key · about 1,000 tasks per \$1 on OpenRouter", secondary),
        )
        val current = if (settings.brainMode(secrets) == Brains.Mode.FREE) 0 else 1
        MaterialAlertDialogBuilder(this)
            .setTitle("AI brain")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                dialog.dismiss()
                if (which == 0) {
                    settings.setBrainMode(Brains.Mode.FREE)
                    settings.freeBrain = true
                    if (secrets.geminiKey.isBlank()) editFreeBrain()
                } else {
                    settings.setBrainMode(Brains.Mode.PAID)
                    val viaDeepSeek = settings.paidSource == Brains.Source.DEEPSEEK
                    if ((if (viaDeepSeek) secrets.deepseekKey else secrets.openRouterKey).isBlank()) pickPaidSource()
                }
                if (SessionBus.running.value) toast("Applies from the next session")
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * The user's own Google AI Studio key: the free brain thinks with it, and Gemini hears commands
     * with it, which fixes most mishearing.
     */
    private fun editFreeBrain() {
        val field = input("AQ.… or AIza…", password = true)
        val saved = secrets.geminiKey.isNotBlank()
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Free Google brain")
            .setMessage(
                "You need a Google account. No card, no payment.\n\n" +
                    "1. Tap Open AI Studio and sign in.\n" +
                    "2. Tap Get API key, then Create API key.\n" +
                    "3. Tap Copy, come back here and paste it below.\n\n" +
                    "On Google's free plan, Google may use what's sent, like your commands and what's on screen, to improve its products, and people may read it. " +
                    "The key is stored encrypted on this phone." +
                    if (saved) "\n\nSaved key: ${ApiKeys.describe(secrets.geminiKey, ApiKeys.Kind.GOOGLE)}" else ""
            )
            .setView(padded(field))
            .setPositiveButton("Save") { _, _ ->
                val value = ApiKeys.clean(field.text.toString())
                if (value.isNotEmpty()) secrets.geminiKey = value
                if (secrets.geminiKey.isBlank()) {
                    toast("Paste your Google AI Studio key first")
                } else {
                    settings.freeBrain = true
                    if (ApiKeys.kind(secrets.geminiKey) != ApiKeys.Kind.GOOGLE) {
                        toast("Saved, but Google AI Studio keys start with AQ. or AIza. Check you copied the whole key")
                    } else {
                        checkGoogleKey(secrets.geminiKey)
                    }
                }
                render()
            }
            .setNeutralButton("Open AI Studio") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
            }
        if (saved) {
            dialog.setNegativeButton("Remove key") { _, _ ->
                secrets.geminiKey = ""
                render()
            }
        } else {
            dialog.setNegativeButton("Cancel", null)
        }
        dialog.show()
    }

    /** Asks Google once whether the key works, so the user knows before a session needs it. */
    private fun checkGoogleKey(key: String) {
        toast("Checking the key with Google…")
        Thread {
            val works = try {
                val http = okhttp3.OkHttpClient.Builder().callTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build()
                val request = okhttp3.Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1")
                    .header("x-goog-api-key", key)
                    .build()
                http.newCall(request).execute().use { it.code }
            } catch (e: Exception) {
                -1
            }
            runOnUiThread {
                toast(
                    when (works) {
                        200 -> "Google accepted the key. The free brain is ready"
                        -1 -> "Couldn't reach Google to check the key. It's saved; it will be tried when a session starts"
                        else -> "Google didn't accept this key (HTTP $works). Copy it again from AI Studio"
                    }
                )
            }
        }.start()
    }

    /** Where the paid key comes from: OpenRouter (cheapest route) or DeepSeek's own site. */
    private fun pickPaidSource() {
        val secondary = ContextCompat.getColor(this, R.color.text_secondary)
        val labels: Array<CharSequence> = arrayOf(
            choice(
                "OpenRouter" + if (secrets.openRouterKey.isNotBlank()) " · saved" else "",
                "Cheapest route · about 1,000 tasks per \$1 with DeepSeek", secondary,
            ),
            choice(
                "DeepSeek" + if (secrets.deepseekKey.isNotBlank()) " · saved" else "",
                "Key from platform.deepseek.com · several hundred tasks per \$1, double in DeepSeek's busy hours", secondary,
            ),
        )
        val current = if (settings.paidSource == Brains.Source.DEEPSEEK) 1 else 0
        MaterialAlertDialogBuilder(this)
            .setTitle("Paid key from")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                dialog.dismiss()
                if (which == 0) {
                    settings.paidSource = Brains.Source.OPENROUTER
                    editKey()
                } else {
                    settings.paidSource = Brains.Source.DEEPSEEK
                    editDeepSeekKey()
                }
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun editDeepSeekKey() {
        val field = input("sk-…", password = true)
        MaterialAlertDialogBuilder(this)
            .setTitle("DeepSeek key")
            .setMessage(
                "Create one at platform.deepseek.com, under API keys, after adding a little balance. It starts with sk-. " +
                    "SpaceJump uses DeepSeek V4.1 Flash with it. It's stored encrypted on this phone." +
                    if (secrets.deepseekKey.isNotBlank()) "\n\nSaved key: ${ApiKeys.describe(secrets.deepseekKey, ApiKeys.Kind.DEEPSEEK)}" else ""
            )
            .setView(padded(field))
            .setPositiveButton("Save") { _, _ ->
                val value = ApiKeys.clean(field.text.toString())
                when {
                    value.isEmpty() -> Unit
                    ApiKeys.kind(value) == ApiKeys.Kind.GOOGLE -> {
                        secrets.geminiKey = value
                        toast("That's a Google AI Studio key, so I saved it as the free brain's key")
                    }
                    ApiKeys.kind(value) == ApiKeys.Kind.OPENROUTER -> {
                        secrets.openRouterKey = value
                        settings.paidSource = Brains.Source.OPENROUTER
                        toast("That's an OpenRouter key, so I saved it as your OpenRouter key")
                    }
                    else -> {
                        secrets.deepseekKey = value
                        toast(if (ApiKeys.wrongService(value, ApiKeys.Kind.DEEPSEEK)) "Saved, but DeepSeek keys start with sk-. Check you copied the whole key" else "Key saved")
                    }
                }
                render()
            }
            .setNeutralButton("Remove") { _, _ ->
                secrets.deepseekKey = ""
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun editKey() {
        val field = input("sk-or-…", password = true)
        MaterialAlertDialogBuilder(this)
            .setTitle("OpenRouter key")
            .setMessage(
                "Create one at openrouter.ai/keys. It starts with sk-or-. It's stored encrypted on this phone." +
                    if (secrets.openRouterKey.isNotBlank()) "\n\nSaved key: ${ApiKeys.describe(secrets.openRouterKey, ApiKeys.Kind.OPENROUTER)}" else ""
            )
            .setView(padded(field))
            .setPositiveButton("Save") { _, _ ->
                val value = ApiKeys.clean(field.text.toString())
                when {
                    value.isEmpty() -> Unit
                    ApiKeys.kind(value) == ApiKeys.Kind.GOOGLE -> {
                        // A Google AI Studio key belongs to the free brain, not OpenRouter.
                        secrets.geminiKey = value
                        settings.freeBrain = true
                        toast("That's a Google AI Studio key, so I saved it as the free brain's key")
                    }
                    ApiKeys.kind(value) != ApiKeys.Kind.OPENROUTER -> {
                        secrets.openRouterKey = value
                        val other = ApiKeys.kind(value)
                        toast(
                            if (other == ApiKeys.Kind.UNKNOWN) "Saved, but OpenRouter keys start with sk-or-. Check you copied the whole key"
                            else "Saved, but that's a ${other.label} key. OpenRouter keys start with sk-or-, from openrouter.ai/keys"
                        )
                    }
                    !ApiKeys.looksWhole(value) -> {
                        secrets.openRouterKey = value
                        toast("Saved, but it's not the usual length. Check you copied the whole key")
                    }
                    else -> {
                        secrets.openRouterKey = value
                        toast("Key saved")
                    }
                }
                render()
            }
            .setNeutralButton("Remove") { _, _ ->
                secrets.openRouterKey = ""
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickBarStyle() {
        val styles = BarStyle.entries
        val labels = styles.map { "${it.label}: ${it.about}" }
        val current = styles.indexOf(BarStyle.of(settings.barStyle))
        MaterialAlertDialogBuilder(this)
            .setTitle("Top bar")
            .setSingleChoiceItems(labels.toTypedArray(), current) { dialog, which ->
                dialog.dismiss()
                settings.barStyle = styles[which].id
                render()
                if (SessionBus.running.value) {
                    android.widget.Toast.makeText(this, "The new top bar shows the next time SpaceJump starts", android.widget.Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickModel(main: Boolean) {
        val secondary = ContextCompat.getColor(this, R.color.text_secondary)
        val ids = (if (main) emptyList() else listOf(Models.BACKUP_FREE, Models.BACKUP_NONE)) + Names.modelIds
        val labels: List<CharSequence> = ids.map { id ->
            val note = when (id) {
                Models.BACKUP_FREE -> if (secrets.geminiKey.isBlank()) "Needs a free Google key" else "Free · uses your Google key, no credit used"
                Models.BACKUP_NONE -> "If the main model fails, SpaceJump stops and says why"
                else -> Names.cost(id)
            }
            choice(Names.model(id), note, secondary)
        } + "Custom model ID…"
        val current = if (main) settings.primaryModel else settings.fallbackModel
        MaterialAlertDialogBuilder(this)
            .setTitle(if (main) "Main model" else "Backup model")
            .setSingleChoiceItems(labels.toTypedArray(), ids.indexOf(current)) { dialog, which ->
                dialog.dismiss()
                if (which == ids.size) {
                    customModel(main)
                } else {
                    confirmModel(main, ids[which])
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** Saves a model choice; a model that costs far more than DeepSeek asks once first. */
    private fun confirmModel(main: Boolean, id: String) {
        fun save() {
            if (main) settings.primaryModel = id else settings.fallbackModel = id
            render()
        }
        if (!Names.costly(id)) {
            save()
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Use a costly model?")
            .setMessage(Names.costWarning(id) + "\n\nMain and backup share the same OpenRouter credit.")
            .setPositiveButton(if (main) "Keep DeepSeek" else "Keep the free backup") { _, _ -> render() }
            .setNegativeButton("Use ${Names.model(id)}") { _, _ -> save() }
            .show()
    }

    private fun customModel(main: Boolean) {
        val field = input("provider/model-name", password = false)
        MaterialAlertDialogBuilder(this)
            .setTitle("OpenRouter model ID")
            .setMessage("Any model on openrouter.ai/models that accepts images.")
            .setView(padded(field))
            .setPositiveButton("Save") { _, _ ->
                val id = field.text.toString().trim()
                if (id.contains('/')) {
                    confirmModel(main, id)
                } else {
                    toast("Model IDs look like provider/model-name")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /** A picker line, with an optional smaller grey note under it. */
    private fun choice(name: String, note: String?, color: Int): CharSequence {
        if (note == null) return name
        val b = SpannableStringBuilder(name).append('\n')
        val start = b.length
        b.append(note)
        b.setSpan(RelativeSizeSpan(0.85f), start, b.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        b.setSpan(ForegroundColorSpan(color), start, b.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return b
    }

    private fun pickConfirmStyle() {
        val choices = arrayOf("Ask me, and wait for my yes", "3-second countdown I can cancel")
        MaterialAlertDialogBuilder(this)
            .setTitle("Before sending, calling, posting or deleting")
            .setSingleChoiceItems(choices, if (settings.askFirst) 0 else 1) { dialog, which ->
                settings.askFirst = which == 0
                if (SessionBus.running.value) toast("Applies from the next session")
                dialog.dismiss()
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun pickLanguage() {
        val codes = Names.languages.keys.toList()
        val secondary = ContextCompat.getColor(this, R.color.text_secondary)
        val labels: Array<CharSequence> = Names.languages.map { (code, name) -> choice(name, Names.languageNotes[code], secondary) }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle("Speech language")
            .setSingleChoiceItems(labels, codes.indexOf(settings.language).coerceAtLeast(0)) { dialog, which ->
                settings.language = codes[which]
                dialog.dismiss()
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showLog() {
        val text = SessionBus.log.value.joinToString("\n").ifEmpty { "Nothing yet. Start a session first." }
        val view = TextView(this).apply {
            this.text = text
            setTextIsSelectable(true)
            textSize = 12f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(ContextCompat.getColor(this@SettingsActivity, R.color.text_secondary))
            setPadding(dp(24), dp(8), dp(24), dp(8))
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Session log")
            .setView(ScrollView(this).apply { addView(view) })
            .setPositiveButton("Copy") { _, _ ->
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SpaceJump log", text))
                toast("Copied")
            }
            .setNegativeButton("Close", null)
            .show()
    }

    /**
     * For an app that hides its screen from SpaceJump: the user opens it within 6 seconds, and
     * what it shows to accessibility is saved as a text file in Downloads, to share for a fix.
     */
    private fun saveScreenDump() {
        val service = SpaceJumpService.instance
        if (service == null) {
            toast("Turn on SpaceJump's Accessibility switch first")
            return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Save screen dump")
            .setMessage(
                "After you tap Start, open the app and screen you want, like Swiggy's home or search. " +
                    "In 6 seconds SpaceJump saves what that screen shows it as a text file in Downloads. " +
                    "It can include text on that screen. It stays on your phone until you share it."
            )
            .setPositiveButton("Start") { _, _ ->
                toast("Open the app now. Saving in 6 seconds")
                service.saveScreenDump(6_000) { message -> Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show() }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun openAppSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
