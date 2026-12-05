package com.example.puente_whatsapp

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Launcher information only. Telephone intents still use the transparent receiver. */
class AboutActivity : Activity() {
    private val green = Color.rgb(8, 127, 104)
    private val ink = Color.rgb(27, 48, 42)
    private val muted = Color.rgb(92, 111, 104)
    private val canvas = Color.rgb(245, 248, 246)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun fullWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun shape(color: Int, radius: Int, border: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (border != null) setStroke(dp(1), border)
    }

    private fun label(resource: Int, size: Float, color: Int = ink,
        bold: Boolean = false, centered: Boolean = false) = TextView(this).apply {
        setText(resource)
        textSize = size
        setTextColor(color)
        gravity = if (centered) Gravity.CENTER else Gravity.START
        setLineSpacing(dp(2).toFloat(), 1f)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun LinearLayout.gap(height: Int) {
        addView(View(this@AboutActivity), LinearLayout.LayoutParams(1, dp(height)))
    }

    private fun card(color: Int = Color.WHITE) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(20))
        background = shape(color, 20, Color.rgb(227, 235, 230))
    }

    private fun addStep(parent: LinearLayout, number: Int, title: Int, body: Int) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        row.addView(TextView(this).apply {
            text = number.toString()
            textSize = 14f
            setTextColor(green)
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = shape(Color.rgb(230, 245, 237), 16)
        }, LinearLayout.LayoutParams(dp(32), dp(32)))
        val detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        detail.addView(label(title, 16f, bold = true), fullWidth())
        detail.gap(4)
        detail.addView(label(body, 14f, muted), fullWidth())
        row.addView(detail, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(12)
        })
        parent.addView(row, fullWidth())
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            (if (Build.VERSION.SDK_INT >= 26) View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            // These margins exist even when a device does not dispatch window insets.
            setPadding(dp(24), dp(24), dp(24), dp(24))
        }
        column.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_bridge_chat)
            setPadding(dp(13), dp(13), dp(13), dp(13))
            background = shape(Color.rgb(226, 244, 234), 18)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(56), dp(56)))
        column.gap(14)
        column.addView(label(R.string.launcher_name, 26f, green, bold = true, centered = true), fullWidth())
        column.gap(8)
        column.addView(label(R.string.about_summary, 15f, muted, centered = true), fullWidth())
        column.gap(14)
        column.addView(label(R.string.author_credit, 13f, green, bold = true, centered = true).apply {
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = shape(Color.rgb(230, 245, 237), 20)
        })
        column.gap(24)

        val steps = card()
        steps.addView(label(R.string.how_title, 18f, bold = true), fullWidth())
        steps.gap(20)
        addStep(steps, 1, R.string.step_one_title, R.string.step_one_body)
        steps.gap(20)
        addStep(steps, 2, R.string.step_two_title, R.string.step_two_body)
        steps.gap(20)
        addStep(steps, 3, R.string.step_three_title, R.string.step_three_body)
        column.addView(steps, fullWidth())
        column.gap(16)

        val note = card(Color.rgb(255, 250, 235))
        note.addView(label(R.string.about_limit_title, 14f, Color.rgb(112, 83, 30), bold = true), fullWidth())
        note.gap(6)
        note.addView(label(R.string.about_limit, 13f, Color.rgb(112, 94, 60)), fullWidth())
        column.addView(note, fullWidth())
        column.gap(20)

        column.addView(Button(this).apply {
            setText(R.string.close_screen)
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = shape(green, 16)
            backgroundTintList = ColorStateList.valueOf(green)
            minimumHeight = dp(52)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            stateListAnimator = null
            setOnClickListener { finish() }
        }, fullWidth())
        column.gap(14)
        val version = packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        column.addView(label(R.string.version_label, 12f, muted, centered = true).apply {
            text = getString(R.string.version_label, version)
        }, fullWidth())

        // Center a readable content width on tablets without sacrificing phone margins.
        val host = FrameLayout(this).apply {
            addView(column, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                val width = minOf(view.width, dp(560))
                if (width > 0 && column.layoutParams.width != width) {
                    column.layoutParams = FrameLayout.LayoutParams(
                        width, FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                }
            }
        }
        val page = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(host)
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(canvas)
            addView(page, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        setContentView(root)
        root.requestApplyInsets()
    }
}
