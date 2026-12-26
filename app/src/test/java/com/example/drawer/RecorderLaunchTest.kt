package com.example.drawer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecorderLaunchTest {
    @Test
    fun keithRecordingLandsInMoviesKeith() {
        assertEquals("Movies/Keith", ScreenRecordService.RECORD_RELATIVE_PATH)
        assertEquals("keith-record-123.mp4", ScreenRecordService.recordFileName(123))
        assertTrue(ScreenRecordService.recordFileName(123).endsWith(".mp4"))
    }

    @Test
    fun keithVoiceNotesLandInRecordingsKeith() {
        assertEquals("Recordings/Keith", VoiceRecordService.RECORD_RELATIVE_PATH)
        assertEquals("keith-voice-123.m4a", VoiceRecordService.recordFileName(123))
        assertTrue(VoiceRecordService.recordFileName(123).endsWith(".m4a"))
        assertEquals("1:05", VoiceRecordService.formatElapsed(65_000))
    }

    @Test
    fun recorderUsesEvenFrameSize() {
        assertEquals(1440, ScreenRecordService.even(1440))
        assertEquals(3120, ScreenRecordService.even(3120))
        assertEquals(1080, ScreenRecordService.even(1080))
        assertEquals(1080, ScreenRecordService.even(1081))
    }
}
