package com.example.drawer

enum class PomodoroPhase {
    FOCUS,
    SHORT_BREAK,
    LONG_BREAK
}

data class PomodoroSettings(
    val focusMinutes: Int = PomodoroEngine.DEFAULT_FOCUS_MINUTES,
    val shortBreakMinutes: Int = PomodoroEngine.DEFAULT_SHORT_BREAK_MINUTES,
    val longBreakMinutes: Int = PomodoroEngine.DEFAULT_LONG_BREAK_MINUTES,
    val sessionsBeforeLongBreak: Int = PomodoroEngine.DEFAULT_SESSIONS_BEFORE_LONG_BREAK
) {
    fun sanitized(): PomodoroSettings = PomodoroSettings(
        focusMinutes = focusMinutes.coerceIn(PomodoroEngine.MIN_FOCUS_MINUTES, PomodoroEngine.MAX_FOCUS_MINUTES),
        shortBreakMinutes = shortBreakMinutes.coerceIn(
            PomodoroEngine.MIN_BREAK_MINUTES,
            PomodoroEngine.MAX_SHORT_BREAK_MINUTES
        ),
        longBreakMinutes = longBreakMinutes.coerceIn(
            PomodoroEngine.MIN_BREAK_MINUTES,
            PomodoroEngine.MAX_LONG_BREAK_MINUTES
        ),
        sessionsBeforeLongBreak = sessionsBeforeLongBreak.coerceIn(
            PomodoroEngine.MIN_SESSIONS,
            PomodoroEngine.MAX_SESSIONS
        )
    )

    fun durationMs(phase: PomodoroPhase): Long {
        val minutes = when (phase) {
            PomodoroPhase.FOCUS -> focusMinutes
            PomodoroPhase.SHORT_BREAK -> shortBreakMinutes
            PomodoroPhase.LONG_BREAK -> longBreakMinutes
        }
        return minutes * 60_000L
    }
}

data class PomodoroSnapshot(
    val settings: PomodoroSettings,
    val phase: PomodoroPhase,
    val remainingMs: Long,
    val running: Boolean,
    val completedFocusSessions: Int,
    val sessionJustEnded: Boolean
) {
    val remainingSeconds: Int
        get() = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(0)

    fun clockText(): String {
        val total = remainingSeconds
        val minutes = total / 60
        val seconds = total % 60
        return "%d:%02d".format(minutes, seconds)
    }

    fun phaseLabel(): String = when (phase) {
        PomodoroPhase.FOCUS -> "Focus"
        PomodoroPhase.SHORT_BREAK -> "Short break"
        PomodoroPhase.LONG_BREAK -> "Long break"
    }
}

class PomodoroEngine(
    settings: PomodoroSettings = PomodoroSettings()
) {
    var settings: PomodoroSettings = settings.sanitized()
        private set

    var phase: PomodoroPhase = PomodoroPhase.FOCUS
        private set

    var remainingMs: Long = this.settings.durationMs(PomodoroPhase.FOCUS)
        private set

    var running: Boolean = false
        private set

    var completedFocusSessions: Int = 0
        private set

    var sessionJustEnded: Boolean = false
        private set

    fun snapshot(): PomodoroSnapshot = PomodoroSnapshot(
        settings = settings,
        phase = phase,
        remainingMs = remainingMs,
        running = running,
        completedFocusSessions = completedFocusSessions,
        sessionJustEnded = sessionJustEnded
    )

    fun applySettings(next: PomodoroSettings) {
        val previousDuration = settings.durationMs(phase)
        val idleAtFull = !running && remainingMs == previousDuration
        settings = next.sanitized()
        if (idleAtFull) {
            remainingMs = settings.durationMs(phase)
        } else {
            remainingMs = remainingMs.coerceAtMost(settings.durationMs(phase)).coerceAtLeast(0L)
        }
    }

    fun start() {
        if (remainingMs <= 0L) {
            remainingMs = settings.durationMs(phase)
        }
        sessionJustEnded = false
        running = true
    }

    fun pause() {
        running = false
    }

    fun reset() {
        running = false
        sessionJustEnded = false
        remainingMs = settings.durationMs(phase)
    }

    fun tick(elapsedMs: Long): Boolean {
        if (!running || elapsedMs <= 0L) return false
        remainingMs = (remainingMs - elapsedMs).coerceAtLeast(0L)
        if (remainingMs > 0L) return false
        completeSession()
        return true
    }

    private fun completeSession() {
        running = false
        sessionJustEnded = true
        if (phase == PomodoroPhase.FOCUS) {
            completedFocusSessions += 1
            phase = if (completedFocusSessions >= settings.sessionsBeforeLongBreak) {
                completedFocusSessions = 0
                PomodoroPhase.LONG_BREAK
            } else {
                PomodoroPhase.SHORT_BREAK
            }
        } else {
            phase = PomodoroPhase.FOCUS
        }
        remainingMs = settings.durationMs(phase)
    }

    companion object {
        const val DEFAULT_FOCUS_MINUTES = 25
        const val DEFAULT_SHORT_BREAK_MINUTES = 5
        const val DEFAULT_LONG_BREAK_MINUTES = 15
        const val DEFAULT_SESSIONS_BEFORE_LONG_BREAK = 4
        const val MIN_FOCUS_MINUTES = 1
        const val MAX_FOCUS_MINUTES = 90
        const val MIN_BREAK_MINUTES = 1
        const val MAX_SHORT_BREAK_MINUTES = 30
        const val MAX_LONG_BREAK_MINUTES = 60
        const val MIN_SESSIONS = 1
        const val MAX_SESSIONS = 12
    }
}
