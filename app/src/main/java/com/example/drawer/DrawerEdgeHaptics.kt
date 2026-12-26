package com.example.drawer

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object DrawerEdgeHaptics {
    private const val PREFS = "keith_drawer"
    private const val KEY_STRENGTH = "edge_haptic_strength"
    const val MIN = 1
    const val MAX = 100
    const val DEFAULT = 40
    private const val DURATION_MS = 28L

    fun strength(context: Context): Int {
        return prefs(context).getInt(KEY_STRENGTH, DEFAULT).coerceIn(MIN, MAX)
    }

    fun setStrength(context: Context, strength: Int) {
        prefs(context).edit().putInt(KEY_STRENGTH, strength.coerceIn(MIN, MAX)).apply()
    }

    fun amplitude(strength: Int): Int {
        val cleaned = strength.coerceIn(MIN, MAX)
        return ((cleaned * 255) / MAX).coerceIn(1, 255)
    }

    fun rumble(context: Context) {
        val vibrator = vibrator(context) ?: return
        if (!vibrator.hasVibrator()) return
        val amplitude = amplitude(strength(context))
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createOneShot(DURATION_MS, amplitude))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(DURATION_MS)
        }
    }

    private fun vibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
