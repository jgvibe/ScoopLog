package com.example.drawer

import android.content.Context

enum class DrawerActionId {
    AI_SELECT,
    SCREENSHOT,
    SNIP,
    RECORDER,
    VOICE,
    STICKY,
    BOARDS,
    TEXT_PICK,
    FORCE_STOP,
    RESTART,
    ROTATE,
    COLOR,
    LENS,
    QR,
    KEITH,
    POMODORO
}

data class DrawerActionSpec(
    val id: DrawerActionId,
    val label: String,
    val defaultOn: Boolean
)

enum class DrawerHandleZone { FULL, UPPER, MIDDLE, LOWER }

object DrawerCatalog {
    private const val PREFS = "keith_drawer"
    private const val KEY_ORDER = "action_order"
    private const val KEY_OFF = "action_off"
    private const val KEY_ZONE = "handle_zone"
    private const val KEY_WIDE = "handle_wide"
    private const val KEY_DEFAULTS_REV = "action_defaults_rev"
    private const val DEFAULTS_REV = 2

    val specs = listOf(
        DrawerActionSpec(DrawerActionId.AI_SELECT, "AI Select", true),
        DrawerActionSpec(DrawerActionId.SCREENSHOT, "Screenshot", true),
        DrawerActionSpec(DrawerActionId.SNIP, "Snip", true),
        DrawerActionSpec(DrawerActionId.RECORDER, "Recorder", true),
        DrawerActionSpec(DrawerActionId.VOICE, "Voice Recorder", true),
        DrawerActionSpec(DrawerActionId.STICKY, "Sticky Notes", true),
        DrawerActionSpec(DrawerActionId.BOARDS, "Boards", true),
        DrawerActionSpec(DrawerActionId.TEXT_PICK, "Text Pick", true),
        DrawerActionSpec(DrawerActionId.FORCE_STOP, "Force Stop", true),
        DrawerActionSpec(DrawerActionId.RESTART, "Restart App", true),
        DrawerActionSpec(DrawerActionId.ROTATE, "Rotate", true),
        DrawerActionSpec(DrawerActionId.COLOR, "Color Picker", true),
        DrawerActionSpec(DrawerActionId.LENS, "Lens", true),
        DrawerActionSpec(DrawerActionId.QR, "QR", true),
        DrawerActionSpec(DrawerActionId.KEITH, "Keith", true),
        DrawerActionSpec(DrawerActionId.POMODORO, "Pomodoro", true)
    )

    fun spec(id: DrawerActionId): DrawerActionSpec = specs.first { it.id == id }

    fun order(context: Context): List<DrawerActionId> {
        val saved = prefs(context).getString(KEY_ORDER, null)
            ?.split(",")
            ?.mapNotNull { raw -> DrawerActionId.entries.firstOrNull { it.name == raw } }
            .orEmpty()
        val missing = specs.map { it.id }.filterNot { it in saved }
        return saved + missing
    }

    fun visible(context: Context): List<DrawerActionId> =
        order(context).filter { isEnabled(context, it) }

    fun isEnabled(context: Context, id: DrawerActionId): Boolean {
        applyRevisedDefaults(context)
        val off = offSet(context)
        return if (off == null) spec(id).defaultOn else id.name !in off
    }

    fun setEnabled(context: Context, id: DrawerActionId, enabled: Boolean) {
        applyRevisedDefaults(context)
        val off = (offSet(context) ?: specs.filterNot { it.defaultOn }.map { it.id.name }.toSet()).toMutableSet()
        if (enabled) off.remove(id.name) else off.add(id.name)
        prefs(context).edit().putString(KEY_OFF, off.joinToString(",")).apply()
    }

    fun move(context: Context, id: DrawerActionId, delta: Int) {
        val next = order(context).toMutableList()
        val index = next.indexOf(id)
        val target = (index + delta).coerceIn(0, next.lastIndex)
        if (index < 0 || index == target) return
        next.removeAt(index)
        next.add(target, id)
        prefs(context).edit().putString(KEY_ORDER, next.joinToString(",") { it.name }).apply()
    }

    fun handleZone(context: Context): DrawerHandleZone {
        val raw = prefs(context).getString(KEY_ZONE, DrawerHandleZone.FULL.name)
        return DrawerHandleZone.entries.firstOrNull { it.name == raw } ?: DrawerHandleZone.FULL
    }

    fun setHandleZone(context: Context, zone: DrawerHandleZone) {
        prefs(context).edit().putString(KEY_ZONE, zone.name).apply()
    }

    fun handleWide(context: Context): Boolean = prefs(context).getBoolean(KEY_WIDE, true)

    fun setHandleWide(context: Context, wide: Boolean) {
        prefs(context).edit().putBoolean(KEY_WIDE, wide).apply()
    }

    private fun applyRevisedDefaults(context: Context) {
        val store = prefs(context)
        if (store.getInt(KEY_DEFAULTS_REV, 1) >= DEFAULTS_REV) return
        val editor = store.edit().putInt(KEY_DEFAULTS_REV, DEFAULTS_REV)
        val raw = store.getString(KEY_OFF, null)
        if (raw != null) {
            val next = raw.split(",").filter { it.isNotBlank() }.toMutableSet()
            next.remove(DrawerActionId.FORCE_STOP.name)
            next.remove(DrawerActionId.RESTART.name)
            next.remove(DrawerActionId.POMODORO.name)
            editor.putString(KEY_OFF, next.joinToString(","))
        }
        editor.apply()
    }

    private fun offSet(context: Context): Set<String>? {
        val raw = prefs(context).getString(KEY_OFF, null) ?: return null
        return raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
