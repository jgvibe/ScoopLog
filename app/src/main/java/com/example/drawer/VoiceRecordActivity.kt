package com.example.drawer

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class VoiceRecordActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var clock: TextView
    private lateinit var startButton: Button
    private lateinit var pauseButton: Button
    private lateinit var stopButton: Button
    private lateinit var savedNote: TextView
    private lateinit var openNotesButton: Button
    private var autoStartPending = false
    private var shownSavedId: String? = null
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else DrawerActions.toast(this, "Microphone permission denied")
    }

    private val tick = object : Runnable {
        override fun run() {
            renderRecorder()
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        autoStartPending = intent.getBooleanExtra(EXTRA_AUTO_START, false)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#FF0A0B0C"))
            setPadding(48, 72, 48, 48)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(TextView(this).apply {
            text = "Keith Voice"
            textSize = 28f
            setTextColor(Color.WHITE)
        })
        status = TextView(this).apply {
            textSize = 22f
            setTextColor(Color.parseColor("#FFFFD60A"))
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 8)
        }
        root.addView(status)
        clock = TextView(this).apply {
            text = "0:00"
            textSize = 64f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 36)
        }
        root.addView(clock)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        startButton = control("Start") { startRecording() }
        pauseButton = control("Pause") { togglePause() }
        stopButton = control("Stop") { stopRecording() }
        controls.addView(startButton)
        controls.addView(pauseButton)
        controls.addView(stopButton)
        root.addView(controls)
        savedNote = TextView(this).apply {
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 40, 0, 16)
            visibility = android.view.View.GONE
        }
        root.addView(savedNote)
        openNotesButton = Button(this).apply {
            text = "Open voice notes"
            visibility = android.view.View.GONE
            setOnClickListener { DrawerActions.openVoiceNotes(this@VoiceRecordActivity, shownSavedId) }
        }
        root.addView(openNotesButton)
        setContentView(root)
        if (autoStartPending) startRecording()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AUTO_START, false) && !VoiceRecordService.running) {
            startRecording()
        }
    }

    override fun onResume() {
        super.onResume()
        renderRecorder()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun control(label: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = label
            textSize = 18f
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
                marginEnd = 8
            }
        }
    }

    private fun startRecording() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (!VoiceRecordService.running) VoiceRecordService.start(this)
        autoStartPending = false
        renderRecorder()
    }

    private fun togglePause() {
        if (!VoiceRecordService.running) return
        if (VoiceRecordService.paused) VoiceRecordService.resume(this) else VoiceRecordService.pause(this)
    }

    private fun stopRecording() {
        if (VoiceRecordService.running) VoiceRecordService.stop(this)
    }

    private fun renderRecorder() {
        val running = VoiceRecordService.running
        val paused = VoiceRecordService.paused
        clock.text = VoiceRecordService.formatElapsed(if (running) VoiceRecordService.elapsedMs() else 0L)
        status.text = when {
            running && paused -> "Paused"
            running -> "Recording"
            else -> "Ready to record"
        }
        startButton.isEnabled = !running
        pauseButton.isEnabled = running
        pauseButton.text = if (paused) "Resume" else "Pause"
        stopButton.isEnabled = running
        val savedId = VoiceRecordService.lastSavedId
        if (!running && savedId != null && savedId != shownSavedId) {
            val note = VoiceNoteStore.get(this, savedId)
            shownSavedId = savedId
            savedNote.visibility = android.view.View.VISIBLE
            savedNote.text = "Saved ${note?.title ?: "voice note"}"
            openNotesButton.visibility = android.view.View.VISIBLE
        }
    }

    companion object {
        const val EXTRA_AUTO_START = "auto_start"
    }
}
