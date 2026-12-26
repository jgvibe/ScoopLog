package com.example.drawer

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class VoiceNote(
    val id: String,
    val title: String,
    val fileName: String,
    val uri: String,
    val category: String,
    val savedAt: Long,
    val durationMs: Long
)

object VoiceNoteStore {
    private const val PREFS = "keith_voice_notes"
    private const val KEY_NOTES = "notes"
    const val DEFAULT_CATEGORY = "General"

    fun list(context: Context): List<VoiceNote> =
        read(context).sortedByDescending { it.savedAt }

    fun categories(context: Context): List<String> {
        val names = list(context).map { it.category.ifBlank { DEFAULT_CATEGORY } }.distinct()
        return (listOf(DEFAULT_CATEGORY) + names).distinct()
    }

    fun add(
        context: Context,
        title: String,
        fileName: String,
        uri: String,
        durationMs: Long,
        savedAt: Long = System.currentTimeMillis()
    ): VoiceNote {
        val existing = read(context).firstOrNull { it.uri == uri || it.fileName == fileName }
        if (existing != null) return existing
        val note = VoiceNote(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "Voice note" },
            fileName = fileName,
            uri = uri,
            category = DEFAULT_CATEGORY,
            savedAt = savedAt,
            durationMs = durationMs
        )
        write(context, listOf(note) + read(context))
        return note
    }

    fun rename(context: Context, id: String, title: String) {
        update(context, id) { it.copy(title = title.trim().ifBlank { it.title }) }
    }

    fun renameFile(context: Context, id: String, fileName: String) {
        val clean = fileName.trim()
        if (clean.isBlank()) return
        val named = if (clean.endsWith(".m4a", ignoreCase = true)) clean else "$clean.m4a"
        update(context, id) { it.copy(fileName = named) }
    }

    fun setCategory(context: Context, id: String, category: String) {
        update(context, id) { it.copy(category = category.trim().ifBlank { DEFAULT_CATEGORY }) }
    }

    fun delete(context: Context, id: String) {
        write(context, read(context).filterNot { it.id == id })
    }

    fun get(context: Context, id: String): VoiceNote? = read(context).firstOrNull { it.id == id }

    fun importSavedFiles(context: Context) {
        val knownNames = read(context).map { it.fileName }.toSet()
        val knownUris = read(context).map { it.uri }.toSet()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED
        )
        val selection: String
        val args: Array<String>
        if (Build.VERSION.SDK_INT >= 29) {
            selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ?"
            args = arrayOf("${VoiceRecordService.RECORD_RELATIVE_PATH}%", "keith-voice-%")
        } else {
            selection = "${MediaStore.Audio.Media.DISPLAY_NAME} LIKE ?"
            args = arrayOf("keith-voice-%")
        }
        runCatching {
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: continue
                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(idCol)).toString()
                    if (name in knownNames || uri in knownUris) continue
                    val duration = cursor.getLong(durationCol)
                    val savedAt = cursor.getLong(addedCol) * 1000L
                    add(
                        context,
                        title = "Voice note ${VoiceRecordService.formatElapsed(duration)}",
                        fileName = name,
                        uri = uri,
                        durationMs = duration,
                        savedAt = if (savedAt > 0L) savedAt else System.currentTimeMillis()
                    )
                }
            }
        }
    }

    private fun update(context: Context, id: String, change: (VoiceNote) -> VoiceNote) {
        write(context, read(context).map { if (it.id == id) change(it) else it })
    }

    private fun read(context: Context): List<VoiceNote> {
        val raw = prefs(context).getString(KEY_NOTES, "[]") ?: "[]"
        val array = JSONArray(raw)
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    VoiceNote(
                        id = item.getString("id"),
                        title = item.optString("title", "Voice note"),
                        fileName = item.optString("fileName"),
                        uri = item.optString("uri"),
                        category = item.optString("category", DEFAULT_CATEGORY),
                        savedAt = item.optLong("savedAt"),
                        durationMs = item.optLong("durationMs")
                    )
                )
            }
        }
    }

    private fun write(context: Context, notes: List<VoiceNote>) {
        val array = JSONArray()
        notes.forEach { note ->
            array.put(
                JSONObject()
                    .put("id", note.id)
                    .put("title", note.title)
                    .put("fileName", note.fileName)
                    .put("uri", note.uri)
                    .put("category", note.category)
                    .put("savedAt", note.savedAt)
                    .put("durationMs", note.durationMs)
            )
        }
        prefs(context).edit().putString(KEY_NOTES, array.toString()).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
