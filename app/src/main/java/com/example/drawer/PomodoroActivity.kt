package com.example.drawer

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity

class PomodoroActivity : ComponentActivity() {
    private lateinit var tomato: TomatoClockView
    private lateinit var startPause: TextView
    private val refresh = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.parseColor("#FF1B1714")
        window.navigationBarColor = Color.parseColor("#FF1B1714")

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        tomato = TomatoClockView(this)
        startPause = deskButton("Start") { PomodoroHost.toggleRunning() }
        val reset = deskButton("Reset") { PomodoroHost.resetTimer() }
        val gear = deskButton("⚙") { PomodoroHost.showSettings(this) }
        val back = TextView(this).apply {
            text = "Popup"
            textSize = 14f
            setTextColor(Color.parseColor("#FFD8CBBE"))
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setOnClickListener { finish() }
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(24), 0, dp(24), dp(28))
            addView(startPause, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(10) })
            addView(reset, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(10) })
            addView(gear, LinearLayout.LayoutParams(dp(56), dp(48)))
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#FF1B1714"))
            addView(
                tomato,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                ).apply {
                    leftMargin = dp(28)
                    rightMargin = dp(28)
                    topMargin = dp(72)
                    bottomMargin = dp(120)
                }
            )
            addView(
                back,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.START
                )
            )
            addView(
                controls,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
                )
            )
        }
        setContentView(root)
        hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        PomodoroHost.onDeskOpened(this)
        PomodoroHost.addListener(refresh)
        render()
    }

    override fun onPause() {
        PomodoroHost.removeListener(refresh)
        PomodoroHost.onDeskClosed()
        super.onPause()
    }

    private fun render() {
        val snap = PomodoroHost.snapshot()
        val duration = snap.settings.durationMs(snap.phase).coerceAtLeast(1L)
        tomato.clockText = snap.clockText()
        tomato.phaseText = if (snap.sessionJustEnded) "Time's up · ${snap.phaseLabel()}" else snap.phaseLabel()
        tomato.progress = snap.remainingMs.toFloat() / duration.toFloat()
        tomato.ended = snap.sessionJustEnded
        startPause.text = if (snap.running) "Pause" else "Start"
    }

    private fun deskButton(label: String, onClick: () -> Unit): TextView {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        return TextView(this).apply {
            text = label
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FFF6EEE6"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#332F2A27"))
                cornerRadius = dp(16).toFloat()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
    }
}
