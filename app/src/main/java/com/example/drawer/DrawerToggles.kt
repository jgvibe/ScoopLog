package com.example.drawer

import android.content.Context

enum class DrawerToggleId {
    FLASHLIGHT,
    BRIGHTNESS,
    KEEP_AWAKE,
    VOLUME,
    WIFI,
    BLUETOOTH,
    DND
}

data class DrawerToggleSpec(
    val id: DrawerToggleId,
    val label: String,
    val defaultOn: Boolean
)

object DrawerToggles {
    private const val PREFS = "keith_drawer"
    private const val KEY_ORDER = "toggle_order"
    private const val KEY_OFF = "toggle_off"

    val specs = listOf(
        DrawerToggleSpec(DrawerToggleId.FLASHLIGHT, "Flashlight", false),
        DrawerToggleSpec(DrawerToggleId.BRIGHTNESS, "Brightness", false),
        DrawerToggleSpec(DrawerToggleId.KEEP_AWAKE, "Keep awake", false),
        DrawerToggleSpec(DrawerToggleId.VOLUME, "Volume", false),
        DrawerToggleSpec(DrawerToggleId.WIFI, "Wi-Fi", false),
        DrawerToggleSpec(DrawerToggleId.BLUETOOTH, "Bluetooth", false),
        DrawerToggleSpec(DrawerToggleId.DND, "Do not disturb", false)
    )

    fun spec(id: DrawerToggleId): DrawerToggleSpec = specs.first { it.id == id }

    fun order(context: Context): List<DrawerToggleId> {
        val saved = prefs(context).getString(KEY_ORDER, null)
            ?.split(",")
            ?.mapNotNull { raw -> DrawerToggleId.entries.firstOrNull { it.name == raw } }
            .orEmpty()
        val missing = specs.map { it.id }.filterNot { it in saved }
        return saved + missing
    }

    fun isEnabled(context: Context, id: DrawerToggleId): Boolean {
        DrawerCatalog.applyRevisedDefaults(context)
        val off = offSet(context)
        return if (off == null) spec(id).defaultOn else id.name !in off
    }

    fun setEnabled(context: Context, id: DrawerToggleId, enabled: Boolean) {
        DrawerCatalog.applyRevisedDefaults(context)
        val off = (offSet(context) ?: specs.filterNot { it.defaultOn }.map { it.id.name }.toSet()).toMutableSet()
        if (enabled) off.remove(id.name) else off.add(id.name)
        prefs(context).edit().putString(KEY_OFF, off.joinToString(",")).apply()
    }

    fun move(context: Context, id: DrawerToggleId, delta: Int) {
        val next = order(context).toMutableList()
        val index = next.indexOf(id)
        val target = (index + delta).coerceIn(0, next.lastIndex)
        if (index < 0 || index == target) return
        next.removeAt(index)
        next.add(target, id)
        prefs(context).edit().putString(KEY_ORDER, next.joinToString(",") { it.name }).apply()
    }

    fun visibleOn(context: Context, surface: DrawerHome): List<DrawerToggleId> {
        return order(context).filter { id ->
            isEnabled(context, id) &&
                DrawerPlacement.showsOn(context, id.name, surface, DrawerHome.TOGGLE)
        }
    }

    private fun offSet(context: Context): Set<String>? {
        val raw = prefs(context).getString(KEY_OFF, null) ?: return null
        return raw.split(",").filter { it.isNotBlank() }.toSet()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
