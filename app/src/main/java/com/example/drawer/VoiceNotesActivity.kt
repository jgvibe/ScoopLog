package com.example.drawer

import android.app.AlertDialog
import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity

class VoiceNotesActivity : ComponentActivity() {
    private lateinit var body: LinearLayout
    private var player: MediaPlayer? = null
    private var playingId: String? = null
    private var filter: String = "All"
    private var highlightId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        highlightId = intent.getStringExtra(EXTRA_HIGHLIGHT_ID)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FF0A0B0C"))
            setPadding(40, 64, 40, 40)
        }
        root.addView(TextView(this).apply {
            text = "Voice notes"
            textSize = 28f
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "Tap a note to open it. Play, title, or delete it from the note."
            textSize = 15f
            setTextColor(Color.parseColor("#FFD0D0D0"))
            setPadding(0, 8, 0, 16)
        })
        root.addView(Button(this).apply {
            text = "Record a note"
            setOnClickListener { DrawerActions.openVoiceRecorder(this@VoiceNotesActivity, autoStart = true) }
        })
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply {
            addView(body)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        })
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        VoiceNoteStore.importSavedFiles(this)
        render()
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }

    private fun render() {
        body.removeAllViews()
        val notes = VoiceNoteStore.list(this)
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        (listOf("All") + VoiceNoteStore.categories(this)).forEach { category ->
            chips.addView(Button(this).apply {
                text = if (category == filter) "• $category" else category
                setOnClickListener {
                    filter = category
                    render()
                }
            })
        }
        body.addView(HorizontalScrollView(this).apply { addView(chips) })
        val visible = if (filter == "All") notes else notes.filter { it.category == filter }
        if (visible.isEmpty()) {
            body.addView(TextView(this).apply {
                text = "No voice notes yet"
                textSize = 18f
                setTextColor(Color.parseColor("#FFD0D0D0"))
                setPadding(0, 24, 0, 0)
            })
            return
        }
        visible.forEach { note -> body.addView(noteCard(note)) }
    }

    private fun noteCard(note: VoiceNote): LinearLayout {
        val highlighted = note.id == highlightId
        val opened = playingId == note.id
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 20, 0, 20)
            setOnClickListener { togglePlay(note) }
            addView(TextView(this@VoiceNotesActivity).apply {
                text = if (highlighted) "${note.title}  ·  just saved" else note.title
                textSize = 20f
                setTextColor(if (highlighted) Color.parseColor("#FFFFD60A") else Color.WHITE)
                setOnClickListener { togglePlay(note) }
            })
            addView(TextView(this@VoiceNotesActivity).apply {
                text = if (opened) {
                    "Open  ·  ${note.category}  ·  ${VoiceRecordService.formatElapsed(note.durationMs)}"
                } else {
                    "${note.category}  ·  ${VoiceRecordService.formatElapsed(note.durationMs)}"
                }
                textSize = 14f
                setTextColor(Color.parseColor("#FFB0B0B0"))
                setOnClickListener { togglePlay(note) }
            })
            val row = LinearLayout(this@VoiceNotesActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.START
            }
            row.addView(small(if (opened) "Stop" else "Play") { togglePlay(note) })
            row.addView(small("Title") { editTitle(note) })
            row.addView(small("Delete") { deleteNote(note) })
            addView(row)
            val row2 = LinearLayout(this@VoiceNotesActivity).apply { orientation = LinearLayout.HORIZONTAL }
            row2.addView(small("Rename") { editFileName(note) })
            row2.addView(small("Group") { editCategory(note) })
            addView(row2)
        }
    }

    private fun small(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        }
    }

    private fun togglePlay(note: VoiceNote) {
        if (playingId == note.id) {
            stopPlayback()
            render()
            return
        }
        stopPlayback()
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(this@VoiceNotesActivity, Uri.parse(note.uri))
                setOnCompletionListener {
                    stopPlayback()
                    render()
                }
                prepare()
                start()
            }
            playingId = note.id
        }.onFailure {
            stopPlayback()
            DrawerActions.toast(this, "Could not play that voice note")
        }
        render()
    }

    private fun stopPlayback() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        playingId = null
    }

    private fun editTitle(note: VoiceNote) {
        val input = EditText(this).apply { setText(note.title) }
        AlertDialog.Builder(this)
            .setTitle("Title")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                VoiceNoteStore.rename(this, note.id, input.text.toString())
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun editFileName(note: VoiceNote) {
        val input = EditText(this).apply { setText(note.fileName.removeSuffix(".m4a")) }
        AlertDialog.Builder(this)
            .setTitle("Rename")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val next = input.text.toString().trim()
                if (next.isNotBlank()) {
                    val named = if (next.endsWith(".m4a", ignoreCase = true)) next else "$next.m4a"
                    runCatching {
                        contentResolver.update(
                            Uri.parse(note.uri),
                            android.content.ContentValues().apply {
                                put(android.provider.MediaStore.Audio.Media.DISPLAY_NAME, named)
                            },
                            null,
                            null
                        )
                    }
                    VoiceNoteStore.renameFile(this, note.id, named)
                }
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun editCategory(note: VoiceNote) {
        val input = EditText(this).apply {
            setText(note.category)
            hint = "Group name"
        }
        AlertDialog.Builder(this)
            .setTitle("Group")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                VoiceNoteStore.setCategory(this, note.id, input.text.toString())
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteNote(note: VoiceNote) {
        AlertDialog.Builder(this)
            .setTitle("Delete this voice note?")
            .setPositiveButton("Delete") { _, _ ->
                if (playingId == note.id) stopPlayback()
                runCatching { contentResolver.delete(Uri.parse(note.uri), null, null) }
                VoiceNoteStore.delete(this, note.id)
                render()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    companion object {
        const val EXTRA_HIGHLIGHT_ID = "highlight_id"
    }
}
