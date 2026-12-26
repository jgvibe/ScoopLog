package com.example.drawer

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

object PomodoroHost {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val engine = PomodoroEngine()
    private val listeners = mutableListOf<() -> Unit>()
    private var appContext: Context? = null
    private var windowManager: WindowManager? = null
    private var timerView: View? = null
    private var sheetView: View? = null
    private var phaseView: TextView? = null
    private var clockView: TextView? = null
    private var startPauseView: TextView? = null
    private var cardBackground: GradientDrawable? = null
    private var lastTickAt = 0L
    private var ticking = false
    private var deskOpen = false
    private var popupWanted = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!ticking) return
            val now = SystemClock.elapsedRealtime()
            val elapsed = (now - lastTickAt).coerceAtLeast(0L)
            lastTickAt = now
            val ended = engine.tick(elapsed)
            if (ended) {
                announceSessionEnd()
            }
            renderAll()
            if (engine.running) {
                mainHandler.postDelayed(this, 250L)
            } else {
                ticking = false
            }
        }
    }

    fun snapshot(): PomodoroSnapshot = engine.snapshot()

    fun addListener(listener: () -> Unit) {
        if (listener !in listeners) listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun show(context: Context) {
        val app = context.applicationContext
        val work = Runnable { showPopup(app) }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    fun dismiss() {
        val work = Runnable {
            popupWanted = false
            hidePopup()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    fun shutdown() {
        val work = Runnable {
            popupWanted = false
            deskOpen = false
            hideSettingsSheet()
            hidePopup()
            ticking = false
            mainHandler.removeCallbacks(tickRunnable)
            engine.pause()
            windowManager = null
            appContext = null
            notifyListeners()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    fun toggleRunning() {
        if (engine.running) engine.pause() else engine.start()
        syncTicker()
        renderAll()
    }

    fun resetTimer() {
        engine.reset()
        syncTicker()
        renderAll()
    }

    fun openDesk(context: Context) {
        val app = context.applicationContext
        appContext = app
        engine.applySettings(PomodoroStore.load(app))
        deskOpen = true
        hidePopup()
        hideSettingsSheet()
        val intent = Intent(app, PomodoroActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        app.startActivity(intent)
        renderAll()
    }

    fun onDeskOpened(context: Context) {
        appContext = context.applicationContext
        engine.applySettings(PomodoroStore.load(context.applicationContext))
        deskOpen = true
        hidePopup()
        renderAll()
    }

    fun onDeskClosed() {
        deskOpen = false
        val context = appContext
        if (popupWanted && context != null) {
            showPopup(context)
        } else {
            renderAll()
        }
    }

    fun showSettings(context: Context) {
        val app = context.applicationContext
        val work = Runnable { showSettingsSheet(app) }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    private fun showPopup(context: Context) {
        if (!Settings.canDrawOverlays(context)) {
            DrawerActions.toast(context, "Turn on overlay permission for Pomodoro")
            return
        }
        appContext = context
        popupWanted = true
        engine.applySettings(PomodoroStore.load(context))
        if (deskOpen) {
            renderAll()
            return
        }
        if (timerView != null) {
            renderAll()
            return
        }
        val wm = windowManager(context)
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val cardFill = GradientDrawable().apply {
            setColor(Color.parseColor("#FF2C2C2E"))
            cornerRadius = dp(18).toFloat()
        }
        cardBackground = cardFill

        val phase = TextView(context).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#FFC7C7CC"))
            gravity = Gravity.CENTER
        }
        val clock = TextView(context).apply {
            textSize = 36f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(4))
        }
        val hint = TextView(context).apply {
            text = "Tap for desk clock"
            textSize = 11f
            setTextColor(Color.parseColor("#FF8E8E93"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        val startPause = pillButton(context, ::dp, "Start") { toggleRunning() }
        val reset = pillButton(context, ::dp, "Reset") { resetTimer() }
        val gear = pillButton(context, ::dp, "⚙") { showSettingsSheet(context) }
        val close = TextView(context).apply {
            text = "Close"
            textSize = 13f
            setTextColor(Color.parseColor("#FFC7C7CC"))
            setPadding(dp(8), dp(4), dp(4), dp(4))
            setOnClickListener { dismiss() }
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(
                TextView(context).apply {
                    text = "Pomodoro"
                    textSize = 14f
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
            )
            addView(close)
        }
        val openDeskArea = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(phase)
            addView(clock)
            addView(hint)
            setOnClickListener { openDesk(context) }
        }
        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(startPause, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            })
            addView(reset, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            })
            addView(gear, LinearLayout.LayoutParams(dp(48), LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = cardFill
            setPadding(dp(16), dp(12), dp(16), dp(14))
            addView(header)
            addView(openDeskArea)
            addView(controls)
        }
        val params = WindowManager.LayoutParams(
            dp(292),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(96)
        }
        val added = runCatching { wm.addView(card, params) }.isSuccess
        if (!added) {
            DrawerActions.toast(context, "Could not put the Pomodoro timer on screen")
            return
        }
        timerView = card
        phaseView = phase
        clockView = clock
        startPauseView = startPause
        renderAll()
        syncTicker()
    }

    private fun showSettingsSheet(context: Context) {
        if (!Settings.canDrawOverlays(context)) {
            DrawerActions.toast(context, "Turn on overlay permission for Pomodoro settings")
            return
        }
        appContext = context
        engine.applySettings(PomodoroStore.load(context))
        val wm = windowManager(context)
        if (sheetView != null) return
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        var draft = engine.settings
        val focusValue = valueLabel(context)
        val shortValue = valueLabel(context)
        val longValue = valueLabel(context)
        val sessionsValue = valueLabel(context)

        fun refreshDraft() {
            focusValue.text = "${draft.focusMinutes} min"
            shortValue.text = "${draft.shortBreakMinutes} min"
            longValue.text = "${draft.longBreakMinutes} min"
            sessionsValue.text = draft.sessionsBeforeLongBreak.toString()
        }

        fun commit(next: PomodoroSettings) {
            draft = next.sanitized()
            PomodoroStore.save(context, draft)
            engine.applySettings(draft)
            refreshDraft()
            renderAll()
        }

        val sheet = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF1C1C1E"))
                cornerRadii = floatArrayOf(
                    dp(20).toFloat(), dp(20).toFloat(),
                    dp(20).toFloat(), dp(20).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
            setPadding(dp(18), dp(14), dp(18), dp(20))
            addView(
                TextView(context).apply {
                    text = "Pomodoro times"
                    textSize = 16f
                    setTextColor(Color.WHITE)
                    setPadding(0, 0, 0, dp(10))
                }
            )
            addView(
                settingRow(context, ::dp, "Focus length", focusValue, {
                    commit(draft.copy(focusMinutes = draft.focusMinutes - 1))
                }, {
                    commit(draft.copy(focusMinutes = draft.focusMinutes + 1))
                })
            )
            addView(
                settingRow(context, ::dp, "Short break", shortValue, {
                    commit(draft.copy(shortBreakMinutes = draft.shortBreakMinutes - 1))
                }, {
                    commit(draft.copy(shortBreakMinutes = draft.shortBreakMinutes + 1))
                })
            )
            addView(
                settingRow(context, ::dp, "Long break", longValue, {
                    commit(draft.copy(longBreakMinutes = draft.longBreakMinutes - 1))
                }, {
                    commit(draft.copy(longBreakMinutes = draft.longBreakMinutes + 1))
                })
            )
            addView(
                settingRow(context, ::dp, "Sessions before long break", sessionsValue, {
                    commit(draft.copy(sessionsBeforeLongBreak = draft.sessionsBeforeLongBreak - 1))
                }, {
                    commit(draft.copy(sessionsBeforeLongBreak = draft.sessionsBeforeLongBreak + 1))
                })
            )
            addView(
                TextView(context).apply {
                    text = "Done"
                    textSize = 15f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#FF3A3A3C"))
                        cornerRadius = dp(14).toFloat()
                    }
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    setOnClickListener { hideSettingsSheet() }
                },
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(12) }
            )
        }
        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            setOnClickListener { hideSettingsSheet() }
            addView(
                sheet,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM
                )
            )
            sheet.setOnClickListener { }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        )
        val added = runCatching { wm.addView(root, params) }.isSuccess
        if (!added) {
            DrawerActions.toast(context, "Could not open Pomodoro settings")
            return
        }
        sheetView = root
        refreshDraft()
    }

    private fun hideSettingsSheet() {
        val view = sheetView ?: return
        windowManager?.let { wm -> runCatching { wm.removeView(view) } }
        sheetView = null
    }

    private fun hidePopup() {
        timerView?.let { view ->
            windowManager?.let { wm -> runCatching { wm.removeView(view) } }
        }
        timerView = null
        phaseView = null
        clockView = null
        startPauseView = null
        cardBackground = null
    }

    private fun windowManager(context: Context): WindowManager {
        val existing = windowManager
        if (existing != null) return existing
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        return wm
    }

    private fun syncTicker() {
        if (engine.running) {
            if (!ticking) {
                ticking = true
                lastTickAt = SystemClock.elapsedRealtime()
                mainHandler.removeCallbacks(tickRunnable)
                mainHandler.post(tickRunnable)
            }
        } else {
            ticking = false
            mainHandler.removeCallbacks(tickRunnable)
        }
    }

    private fun renderAll() {
        renderPopup()
        notifyListeners()
    }

    private fun renderPopup() {
        val snap = engine.snapshot()
        phaseView?.text = if (snap.sessionJustEnded) {
            "Time's up · ${snap.phaseLabel()}"
        } else {
            snap.phaseLabel()
        }
        clockView?.text = snap.clockText()
        clockView?.setTextColor(
            if (snap.sessionJustEnded) Color.parseColor("#FFFFD60A") else Color.WHITE
        )
        startPauseView?.text = if (snap.running) "Pause" else "Start"
        cardBackground?.setColor(
            if (snap.sessionJustEnded) Color.parseColor("#FF3A2E12") else Color.parseColor("#FF2C2C2E")
        )
        timerView?.invalidate()
    }

    private fun notifyListeners() {
        listeners.toList().forEach { listener -> listener() }
    }

    private fun announceSessionEnd() {
        val context = appContext ?: return
        DrawerEdgeHaptics.rumble(context)
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 280)
            mainHandler.postDelayed({ runCatching { tone.release() } }, 400L)
        }
        if (!deskOpen && timerView == null && popupWanted) {
            showPopup(context)
        }
        DrawerActions.toast(context, "Pomodoro session ended")
    }

    private fun pillButton(
        context: Context,
        dp: (Int) -> Int,
        label: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF3A3A3C"))
                cornerRadius = dp(12).toFloat()
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener { onClick() }
        }
    }

    private fun valueLabel(context: Context): TextView {
        return TextView(context).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            minWidth = (56 * context.resources.displayMetrics.density).toInt()
        }
    }

    private fun settingRow(
        context: Context,
        dp: (Int) -> Int,
        label: String,
        value: TextView,
        onMinus: () -> Unit,
        onPlus: () -> Unit
    ): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
            addView(
                TextView(context).apply {
                    text = label
                    textSize = 14f
                    setTextColor(Color.parseColor("#FFE5E5EA"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
            )
            addView(stepButton(context, dp, "−", onMinus))
            addView(value)
            addView(stepButton(context, dp, "+", onPlus))
        }
    }

    private fun stepButton(
        context: Context,
        dp: (Int) -> Int,
        label: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF3A3A3C"))
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
            setOnClickListener { onClick() }
        }
    }
}
