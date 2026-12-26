package com.example.drawer

import android.content.Context

enum class DrawerEdge { LEFT, RIGHT, TOP, BOTTOM }

enum class DrawerZone { START, MIDDLE, END, SIDE2 }

enum class DrawerTarget { OFF, TOOL, TOGGLE, PIE }

enum class DrawerOpenMethod { HANDLE, GESTURE, BOTH }

data class DrawerEntrance(
    val edge: DrawerEdge,
    val zone: DrawerZone,
    val target: DrawerTarget,
    val method: DrawerOpenMethod
) {
    val enabled: Boolean get() = target != DrawerTarget.OFF
    val usesHandle: Boolean get() = enabled && method != DrawerOpenMethod.GESTURE
    val usesGesture: Boolean get() = enabled && method != DrawerOpenMethod.HANDLE
}

object DrawerEntrances {
    private const val PREFS = "keith_drawer"
    private const val KEY_READY = "entrances_ready"
    private const val KEY_PEEK = "peek_enabled"

    fun all(context: Context): List<DrawerEntrance> {
        ensureReady(context)
        return DrawerEdge.entries.flatMap { edge ->
            DrawerEdgeLayout.zonesFor(edge).map { zone -> read(context, edge, zone) }
        }
    }

    fun enabled(context: Context): List<DrawerEntrance> =
        all(context).filter { DrawerGestureMaps.active(context, it.edge, it.zone) }

    fun get(context: Context, edge: DrawerEdge, zone: DrawerZone): DrawerEntrance {
        ensureReady(context)
        return read(context, edge, zone)
    }

    fun set(context: Context, entrance: DrawerEntrance) {
        ensureReady(context)
        prefs(context).edit()
            .putString(key(entrance.edge, entrance.zone), encode(entrance))
            .apply()
        DrawerGestureMaps.applyLegacy(context, entrance)
    }

    fun peekEnabled(context: Context): Boolean {
        ensureReady(context)
        return prefs(context).getBoolean(KEY_PEEK, true)
    }

    fun setPeekEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PEEK, enabled).apply()
    }

    fun restoreSafeSetup(context: Context) {
        val editor = prefs(context).edit()
        safeDefaults().forEach { entrance ->
            editor.putString(key(entrance.edge, entrance.zone), encode(entrance))
        }
        editor.putBoolean(KEY_PEEK, true)
        editor.putBoolean(KEY_READY, true)
        editor.apply()
        DrawerCatalog.setHandleZone(context, DrawerHandleZone.FULL)
        DrawerEdgeLayout.reset(context)
        DrawerGestureMaps.reset(context)
    }

    fun safeDefaults(): List<DrawerEntrance> {
        return DrawerEdge.entries.flatMap { edge ->
            DrawerEdgeLayout.zonesFor(edge).map { zone ->
                when {
                    edge == DrawerEdge.LEFT && zone != DrawerZone.SIDE2 -> DrawerEntrance(
                        edge,
                        zone,
                        DrawerTarget.TOOL,
                        DrawerOpenMethod.BOTH
                    )
                    edge == DrawerEdge.RIGHT && zone == DrawerZone.MIDDLE -> DrawerEntrance(
                        edge,
                        zone,
                        DrawerTarget.TOGGLE,
                        DrawerOpenMethod.BOTH
                    )
                    else -> DrawerEntrance(edge, zone, DrawerTarget.OFF, DrawerOpenMethod.BOTH)
                }
            }
        }
    }

    fun isSafeSetup(context: Context): Boolean {
        return all(context) == safeDefaults() && peekEnabled(context)
    }

    private fun ensureReady(context: Context) {
        if (prefs(context).getBoolean(KEY_READY, false)) return
        restoreSafeSetup(context)
    }

    private fun read(context: Context, edge: DrawerEdge, zone: DrawerZone): DrawerEntrance {
        val raw = prefs(context).getString(key(edge, zone), null)
        if (zone == DrawerZone.SIDE2 && edge != DrawerEdge.LEFT && edge != DrawerEdge.RIGHT) {
            return DrawerEntrance(edge, zone, DrawerTarget.OFF, DrawerOpenMethod.BOTH)
        }
        return decode(edge, zone, raw) ?: safeDefaults().first { it.edge == edge && it.zone == zone }
    }

    private fun encode(entrance: DrawerEntrance): String {
        return "${entrance.target.name}|${entrance.method.name}"
    }

    private fun decode(edge: DrawerEdge, zone: DrawerZone, raw: String?): DrawerEntrance? {
        val parts = raw?.split("|").orEmpty()
        if (parts.size != 2) return null
        val target = DrawerTarget.entries.firstOrNull { it.name == parts[0] } ?: return null
        val method = DrawerOpenMethod.entries.firstOrNull { it.name == parts[1] } ?: return null
        return DrawerEntrance(edge, zone, target, method)
    }

    private fun key(edge: DrawerEdge, zone: DrawerZone) = "entrance_${edge.name}_${zone.name}"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
