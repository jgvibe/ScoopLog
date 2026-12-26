package com.example.drawer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PomodoroEngineTest {
    @Test
    fun defaultsAreClassicPomodoroTimes() {
        val engine = PomodoroEngine()
        val snap = engine.snapshot()
        assertEquals(25, snap.settings.focusMinutes)
        assertEquals(5, snap.settings.shortBreakMinutes)
        assertEquals(15, snap.settings.longBreakMinutes)
        assertEquals(4, snap.settings.sessionsBeforeLongBreak)
        assertEquals(PomodoroPhase.FOCUS, snap.phase)
        assertEquals("25:00", snap.clockText())
        assertFalse(snap.running)
    }

    @Test
    fun startPauseAndResetControlTheCountdown() {
        val engine = PomodoroEngine()
        engine.start()
        assertTrue(engine.running)
        engine.tick(60_000L)
        assertEquals("24:00", engine.snapshot().clockText())
        engine.pause()
        engine.tick(30_000L)
        assertEquals("24:00", engine.snapshot().clockText())
        engine.reset()
        assertFalse(engine.running)
        assertEquals("25:00", engine.snapshot().clockText())
    }

    @Test
    fun fourthFocusSessionLeadsToALongBreak() {
        val engine = PomodoroEngine(
            PomodoroSettings(focusMinutes = 1, shortBreakMinutes = 1, longBreakMinutes = 1, sessionsBeforeLongBreak = 4)
        )
        repeat(3) {
            engine.start()
            assertTrue(engine.tick(60_000L))
            assertEquals(PomodoroPhase.SHORT_BREAK, engine.phase)
            engine.start()
            assertTrue(engine.tick(60_000L))
            assertEquals(PomodoroPhase.FOCUS, engine.phase)
        }
        engine.start()
        assertTrue(engine.tick(60_000L))
        assertEquals(PomodoroPhase.LONG_BREAK, engine.phase)
        assertTrue(engine.sessionJustEnded)
        assertEquals("1:00", engine.snapshot().clockText())
    }

    @Test
    fun changingIdleSettingsUpdatesTheVisibleCountdown() {
        val engine = PomodoroEngine()
        engine.applySettings(PomodoroSettings(focusMinutes = 30, shortBreakMinutes = 7, longBreakMinutes = 20, sessionsBeforeLongBreak = 3))
        assertEquals("30:00", engine.snapshot().clockText())
        assertEquals(7, engine.settings.shortBreakMinutes)
        assertEquals(20, engine.settings.longBreakMinutes)
        assertEquals(3, engine.settings.sessionsBeforeLongBreak)
    }
}
