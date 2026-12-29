package com.example.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.example.MainActivity

/**
 * Minimal, dependency-free crash diagnostic screen running in its own `:crash` process.
 * Shows the exact exception message and stack trace with Copy Error, Restart, and Close actions.
 */
class CrashActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val title = intent?.getStringExtra(CrashReporter.EXTRA_CRASH_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Unexpected error occurred"
        val report = intent?.getStringExtra(CrashReporter.EXTRA_CRASH_REPORT)
            ?.takeIf { it.isNotBlank() }
            ?: CrashReporter.readLastReport(this).ifBlank { "No stack trace was captured." }

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B0E14"))
            setPadding(dp(18), dp(44), dp(18), dp(24))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val heading = TextView(this).apply {
            text = "CineSilk Player hit an error"
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#FFFFFF"))
        }
        root.addView(heading)

        val sub = TextView(this).apply {
            text = title
            textSize = 13f
            setTextColor(Color.parseColor("#FF8A80"))
            setPadding(0, dp(8), 0, dp(12))
            setTextIsSelectable(true)
        }
        root.addView(sub)

        val hint = TextView(this).apply {
            text = "Tap Copy Error below to share the exact file and line number for a quick fix."
            textSize = 12f
            setTextColor(Color.parseColor("#A5B4CC"))
            setPadding(0, 0, 0, dp(12))
        }
        root.addView(hint)

        val traceCardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#141923"))
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), Color.parseColor("#2A3447"))
        }

        val scrollY = ScrollView(this).apply {
            background = traceCardBg
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val scrollX = HorizontalScrollView(this)
        val traceView = TextView(this).apply {
            text = report
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#D8E2F0"))
            setTextIsSelectable(true)
        }
        scrollX.addView(traceView)
        scrollY.addView(scrollX)
        root.addView(scrollY)

        val buttonsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, 0)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val copyBtn = Button(this).apply {
            text = "Copy Error"
            setTextColor(Color.parseColor("#041519"))
            setBackgroundColor(Color.parseColor("#38E4AE"))
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                try {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("CineSilk Crash Report", report))
                    text = "Copied!"
                } catch (_: Throwable) {
                }
            }
        }
        buttonsRow.addView(copyBtn)

        val restartBtn = Button(this).apply {
            text = "Restart"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#253042"))
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                try {
                    startActivity(
                        Intent(this@CrashActivity, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        }
                    )
                } catch (_: Throwable) {
                }
                finish()
            }
        }
        buttonsRow.addView(restartBtn)

        val closeBtn = Button(this).apply {
            text = "Close"
            setTextColor(Color.parseColor("#CBD5E1"))
            setBackgroundColor(Color.parseColor("#18202D"))
            minHeight = dp(48)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setOnClickListener {
                finishAffinity()
            }
        }
        buttonsRow.addView(closeBtn)

        root.addView(buttonsRow)
        setContentView(root)
    }
}
