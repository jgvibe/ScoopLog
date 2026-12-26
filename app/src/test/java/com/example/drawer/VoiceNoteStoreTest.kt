package com.example.drawer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceNoteStoreTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("keith_voice_notes", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun savedNotesCanBeTitledGroupedAndDeleted() {
        val note = VoiceNoteStore.add(context, "Voice note 0:04", "keith-voice-1.m4a", "content://note/1", 4000)
        VoiceNoteStore.rename(context, note.id, "Groceries")
        VoiceNoteStore.setCategory(context, note.id, "Home")
        VoiceNoteStore.renameFile(context, note.id, "groceries")
        val listed = VoiceNoteStore.list(context).single()
        assertEquals("Groceries", listed.title)
        assertEquals("Home", listed.category)
        assertEquals("groceries.m4a", listed.fileName)
        assertTrue("Home" in VoiceNoteStore.categories(context))
        VoiceNoteStore.delete(context, note.id)
        assertTrue(VoiceNoteStore.list(context).isEmpty())
        assertNull(VoiceNoteStore.get(context, note.id))
    }
}
