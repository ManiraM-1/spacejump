package com.spacejump.app.ui

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.spacejump.app.agent.AgentStatus
import com.spacejump.app.agent.Phase

/**
 * The dark pill at the top of the screen: what was heard, what is happening, and a Stop
 * button (Cancel during the countdown before a risky step). Drawn as an accessibility overlay,
 * so it needs no extra permission and stays above every app.
 */
class StatusOverlay(
    private val context: Context,
    private val onStop: () -> Unit,
    private val onCancel: () -> Unit,
) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private var root: LinearLayout? = null
    private lateinit var labelView: TextView
    private lateinit var detailView: TextView
    private lateinit var heardView: TextView
    private lateinit var button: Button
    private var confirming = false

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    fun show() {
        if (root != null) return
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        labelView = text(15f, Color.WHITE, bold = true)
        detailView = text(13f, Color.parseColor("#D0D0D0"), bold = false)
        heardView = text(12f, Color.parseColor("#8FB8FF"), bold = false)
        texts.addView(labelView)
        texts.addView(detailView)
        texts.addView(heardView)

        button = Button(context).apply {
            text = "Stop"
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 13f
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(14), dp(6), dp(14), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor("#C62828"))
            }
            setOnClickListener { if (confirming) onCancel() else onStop() }
        }

        val pill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(Color.parseColor("#E6111111"))
            }
            addView(texts)
            addView(button, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) })
        }

        val width = (context.resources.displayMetrics.widthPixels * 0.92).toInt()
        val params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(36)
        }
        wm.addView(pill, params)
        root = pill
        update(AgentStatus.listening)
        updateHeard("")
    }

    fun hide() {
        root?.let { wm.removeView(it) }
        root = null
    }

    fun update(status: AgentStatus) {
        if (root == null) return
        confirming = status.phase == Phase.CONFIRMING
        labelView.text = if (status.countdown != null) "${status.label} in ${status.countdown}" else status.label
        detailView.text = status.detail
        detailView.visibility = if (status.detail.isEmpty()) View.GONE else View.VISIBLE
        button.text = if (confirming) "Cancel" else "Stop"
        labelView.setTextColor(
            when (status.phase) {
                Phase.ERROR -> Color.parseColor("#FF8A80")
                Phase.CONFIRMING -> Color.parseColor("#FFD54F")
                Phase.DONE -> Color.parseColor("#A5D6A7")
                else -> Color.WHITE
            }
        )
    }

    fun updateHeard(heard: String) {
        if (root == null) return
        heardView.text = if (heard.isEmpty()) "" else "\u201C$heard\u201D"
        heardView.visibility = if (heard.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun text(size: Float, color: Int, bold: Boolean) = TextView(context).apply {
        textSize = size
        setTextColor(color)
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
}
