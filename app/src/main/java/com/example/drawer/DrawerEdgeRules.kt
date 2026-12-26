package com.example.drawer

import android.app.KeyguardManager
import android.content.Context

object DrawerEdgeRules {
    private const val PREFS = "keith_drawer"
    private const val KEY_MARKERS = "edge_markers"
    private const val KEY_COLOR = "edge_marker_color"
    private const val KEY_PAUSE_LOCK = "pause_lock"
    private const val KEY_PAUSE_HOME = "pause_home"
    private const val KEY_PAUSE_APPS = "pause_apps"
    private const val KEY_OVER_KEYBOARD = "edges_over_keyboard"

    const val DEFAULT_COLOR = "#8EB4FF"

    @Volatile
    var foregroundPackage: String? = null

    @Volatile
    var keyboardVisible: Boolean = false

    fun markersShown(context: Context): Boolean =
        prefs(context).getBoolean(KEY_MARKERS, true)

    fun setMarkersShown(context: Context, shown: Boolean) {
        prefs(context).edit().putBoolean(KEY_MARKERS, shown).apply()
    }

    fun markerColor(context: Context): String =
        prefs(context).getString(KEY_COLOR, DEFAULT_COLOR) ?: DEFAULT_COLOR

    fun setMarkerColor(context: Context, color: String) {
        prefs(context).edit().putString(KEY_COLOR, color).apply()
    }

    fun pauseLockScreen(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PAUSE_LOCK, false)

    fun setPauseLockScreen(context: Context, pause: Boolean) {
        prefs(context).edit().putBoolean(KEY_PAUSE_LOCK, pause).apply()
    }

    fun pauseHome(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PAUSE_HOME, false)

    fun setPauseHome(context: Context, pause: Boolean) {
        prefs(context).edit().putBoolean(KEY_PAUSE_HOME, pause).apply()
    }

    fun pausedApps(context: Context): Set<String> {
        val raw = prefs(context).getString(KEY_PAUSE_APPS, "").orEmpty()
        return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    fun setAppPaused(context: Context, packageName: String, paused: Boolean) {
        val next = pausedApps(context).toMutableSet()
        if (paused) next.add(packageName) else next.remove(packageName)
        prefs(context).edit().putString(KEY_PAUSE_APPS, next.joinToString(",")).apply()
    }

    fun edgesOverKeyboard(context: Context): Boolean =
        prefs(context).getBoolean(KEY_OVER_KEYBOARD, true)

    fun setEdgesOverKeyboard(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_OVER_KEYBOARD, enabled).apply()
    }

    fun edgesPaused(context: Context): Boolean {
        val locked = (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
        return shouldPause(
            pauseLock = pauseLockScreen(context),
            locked = locked,
            pauseHome = pauseHome(context),
            home = ForceStopTarget.isHome(foregroundPackage),
            pausedApps = pausedApps(context),
            foregroundPackage = foregroundPackage,
            keyboardVisible = keyboardVisible,
            edgesOverKeyboard = edgesOverKeyboard(context)
        )
    }

    fun shouldPause(
        pauseLock: Boolean,
        locked: Boolean,
        pauseHome: Boolean,
        home: Boolean,
        pausedApps: Set<String>,
        foregroundPackage: String?,
        keyboardVisible: Boolean,
        edgesOverKeyboard: Boolean
    ): Boolean {
        if (pauseLock && locked) return true
        if (pauseHome && home) return true
        if (!foregroundPackage.isNullOrBlank() && foregroundPackage in pausedApps) return true
        if (keyboardVisible && !edgesOverKeyboard) return true
        return false
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
