package com.example.drawer

import android.content.Context

object PomodoroStore {
    private const val PREFS = "keith_pomodoro"
    private const val KEY_FOCUS = "focus_minutes"
    private const val KEY_SHORT = "short_break_minutes"
    private const val KEY_LONG = "long_break_minutes"
    private const val KEY_SESSIONS = "sessions_before_long_break"

    fun load(context: Context): PomodoroSettings {
        val prefs = prefs(context)
        return PomodoroSettings(
            focusMinutes = prefs.getInt(KEY_FOCUS, PomodoroEngine.DEFAULT_FOCUS_MINUTES),
            shortBreakMinutes = prefs.getInt(KEY_SHORT, PomodoroEngine.DEFAULT_SHORT_BREAK_MINUTES),
            longBreakMinutes = prefs.getInt(KEY_LONG, PomodoroEngine.DEFAULT_LONG_BREAK_MINUTES),
            sessionsBeforeLongBreak = prefs.getInt(
                KEY_SESSIONS,
                PomodoroEngine.DEFAULT_SESSIONS_BEFORE_LONG_BREAK
            )
        ).sanitized()
    }

    fun save(context: Context, settings: PomodoroSettings) {
        val clean = settings.sanitized()
        prefs(context).edit()
            .putInt(KEY_FOCUS, clean.focusMinutes)
            .putInt(KEY_SHORT, clean.shortBreakMinutes)
            .putInt(KEY_LONG, clean.longBreakMinutes)
            .putInt(KEY_SESSIONS, clean.sessionsBeforeLongBreak)
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
