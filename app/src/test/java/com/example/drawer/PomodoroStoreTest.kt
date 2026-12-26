package com.example.drawer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PomodoroStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("keith_pomodoro", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun settingsPersistAndStayInsideTheAllowedRange() {
        assertEquals(PomodoroSettings(), PomodoroStore.load(context))
        PomodoroStore.save(
            context,
            PomodoroSettings(
                focusMinutes = 40,
                shortBreakMinutes = 8,
                longBreakMinutes = 18,
                sessionsBeforeLongBreak = 5
            )
        )
        assertEquals(
            PomodoroSettings(40, 8, 18, 5),
            PomodoroStore.load(context)
        )
        PomodoroStore.save(
            context,
            PomodoroSettings(
                focusMinutes = 0,
                shortBreakMinutes = 99,
                longBreakMinutes = 0,
                sessionsBeforeLongBreak = 40
            )
        )
        val clamped = PomodoroStore.load(context)
        assertEquals(PomodoroEngine.MIN_FOCUS_MINUTES, clamped.focusMinutes)
        assertEquals(PomodoroEngine.MAX_SHORT_BREAK_MINUTES, clamped.shortBreakMinutes)
        assertEquals(PomodoroEngine.MIN_BREAK_MINUTES, clamped.longBreakMinutes)
        assertEquals(PomodoroEngine.MAX_SESSIONS, clamped.sessionsBeforeLongBreak)
    }
}
