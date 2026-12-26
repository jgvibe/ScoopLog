package com.example.drawer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.io.File
import java.io.FileInputStream

class VoiceRecordService : Service() {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var savedName: String? = null
    private var startedAt = 0L
    private var accumulatedMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        instance = this
        startAsForeground()
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecording()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                if (recorder == null) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                pauseRecording()
                return START_STICKY
            }
            ACTION_RESUME -> {
                if (recorder == null) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                resumeRecording()
                return START_STICKY
            }
            else -> {
                startRecording()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        if (recorder != null) {
            runCatching { recorder?.stop() }
            releaseRecorder()
        }
        running = false
        paused = false
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun startAsForeground() {
        createChannel()
        val open = PendingIntent.getActivity(
            this,
            4,
            Intent(this, VoiceRecordActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(if (paused) "Keith voice note paused" else "Keith is recording a voice note")
            .setContentText(formatElapsed(elapsedMs()))
            .setOngoing(true)
            .setContentIntent(open)
            .build()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= 30) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
        )
    }

    private fun startRecording() {
        if (recorder != null) return
        val file = File(cacheDir, recordFileName(System.currentTimeMillis()))
        outputFile = file
        savedName = file.name
        accumulatedMs = 0L
        try {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioEncodingBitRate(128_000)
            mediaRecorder.setAudioSamplingRate(44_100)
            mediaRecorder.setOutputFile(file.absolutePath)
            mediaRecorder.prepare()
            mediaRecorder.start()
            recorder = mediaRecorder
            startedAt = SystemClock.elapsedRealtime()
            running = true
            paused = false
            startAsForeground()
        } catch (_: Exception) {
            releaseRecorder()
            file.delete()
            DrawerActions.toast(this, "Could not start voice recording")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun pauseRecording() {
        val mediaRecorder = recorder ?: return
        if (paused) return
        runCatching { mediaRecorder.pause() }.onSuccess {
            accumulatedMs += SystemClock.elapsedRealtime() - startedAt
            paused = true
            startAsForeground()
        }
    }

    private fun resumeRecording() {
        val mediaRecorder = recorder ?: return
        if (!paused) return
        runCatching { mediaRecorder.resume() }.onSuccess {
            startedAt = SystemClock.elapsedRealtime()
            paused = false
            startAsForeground()
        }
    }

    private fun stopRecording() {
        val file = outputFile
        val name = savedName
        val duration = elapsedMs()
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        releaseRecorder()
        running = false
        paused = false
        val uri = if (file != null && name != null && file.exists() && file.length() > 0L) {
            publish(file, name)
        } else {
            null
        }
        file?.delete()
        if (uri != null && name != null) {
            val note = VoiceNoteStore.add(this, "Voice note ${formatElapsed(duration)}", name, uri, duration)
            lastSavedId = note.id
            DrawerActions.toast(this, "Saved ${note.title}")
        } else {
            DrawerActions.toast(this, "Voice recording stopped")
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun publish(file: File, name: String): String? {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.RELATIVE_PATH, RECORD_RELATIVE_PATH)
            }
            val uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            contentResolver.openOutputStream(uri)?.use { output ->
                FileInputStream(file).use { input -> input.copyTo(output) }
            }
            uri.toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun releaseRecorder() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile = null
    }

    private fun currentElapsed(): Long {
        if (!running) return accumulatedMs
        return if (paused) accumulatedMs else accumulatedMs + (SystemClock.elapsedRealtime() - startedAt)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Voice recording", NotificationManager.IMPORTANCE_LOW)
        )
    }

    companion object {
        const val RECORD_RELATIVE_PATH = "Recordings/Keith"
        private const val CHANNEL_ID = "keith_voice"
        private const val NOTIFICATION_ID = 43
        private const val ACTION_STOP = "com.keith.app.STOP_VOICE"
        private const val ACTION_PAUSE = "com.keith.app.PAUSE_VOICE"
        private const val ACTION_RESUME = "com.keith.app.RESUME_VOICE"

        @Volatile
        var running: Boolean = false
            private set

        @Volatile
        var paused: Boolean = false
            private set

        @Volatile
        var lastSavedId: String? = null

        @Volatile
        private var instance: VoiceRecordService? = null

        fun elapsedMs(): Long = instance?.currentElapsed() ?: 0L

        fun start(context: Context) {
            send(context, null)
        }

        fun pause(context: Context) {
            send(context, ACTION_PAUSE)
        }

        fun resume(context: Context) {
            send(context, ACTION_RESUME)
        }

        fun stop(context: Context) {
            send(context, ACTION_STOP)
        }

        fun recordFileName(now: Long): String = "keith-voice-$now.m4a"

        fun formatElapsed(ms: Long): String {
            val total = (ms / 1000L).coerceAtLeast(0L)
            return "%d:%02d".format(total / 60L, total % 60L)
        }

        private fun send(context: Context, action: String?) {
            val intent = Intent(context, VoiceRecordService::class.java)
            if (action != null) intent.action = action
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
