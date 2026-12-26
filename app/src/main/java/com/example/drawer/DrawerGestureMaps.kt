package com.example.drawer

import android.content.Context
import kotlin.math.abs

enum class EdgeGesture {
    TAP,
    LONG_PRESS,
    PULL,
    PULL_DIAGONAL_UP,
    PULL_DIAGONAL_DOWN,
    SWIPE_START,
    SWIPE_END
}

enum class EdgeAction {
    OFF,
    TOOL,
    TOGGLE,
    PIE,
    BACK,
    HOME,
    RECENTS,
    NOTIFICATIONS,
    QUICK_SETTINGS
}

object DrawerGestureMaps {
    private const val PREFS = "keith_drawer"

    fun gesturesFor(edge: DrawerEdge): List<EdgeGesture> = EdgeGesture.entries

    fun action(context: Context, edge: DrawerEdge, zone: DrawerZone, gesture: EdgeGesture): EdgeAction {
        val saved = read(context, edge, zone)
        if (saved != null) return saved[gesture] ?: EdgeAction.OFF
        return legacyAction(DrawerEntrances.get(context, edge, zone), gesture)
    }

    fun set(context: Context, edge: DrawerEdge, zone: DrawerZone, gesture: EdgeGesture, action: EdgeAction) {
        val next = current(context, edge, zone).toMutableMap()
        next[gesture] = action
        write(context, edge, zone, next)
        syncLegacy(context, edge, zone, next)
    }

    fun active(context: Context, edge: DrawerEdge, zone: DrawerZone): Boolean {
        return current(context, edge, zone).values.any { it != EdgeAction.OFF }
    }

    fun applyLegacy(context: Context, entrance: DrawerEntrance) {
        val next = EdgeGesture.entries.associateWith { legacyAction(entrance, it) }
        write(context, entrance.edge, entrance.zone, next)
    }

    fun reset(context: Context) {
        val editor = prefs(context).edit()
        DrawerEdge.entries.forEach { edge ->
            DrawerEdgeLayout.zonesFor(edge).forEach { zone ->
                editor.remove(key(edge, zone))
            }
        }
        editor.apply()
    }

    fun classify(edge: DrawerEdge, dx: Float, dy: Float, heldMs: Long): EdgeGesture? {
        val inward = inward(edge, dx, dy)
        val along = along(edge, dx, dy)
        val travel = abs(dx) + abs(dy)
        if (travel < 18f) {
            return if (heldMs >= 400L) EdgeGesture.LONG_PRESS else EdgeGesture.TAP
        }
        if (inward > 28f && along > 28f) {
            return if (diagonalTowardStart(edge, dx, dy)) {
                EdgeGesture.PULL_DIAGONAL_UP
            } else {
                EdgeGesture.PULL_DIAGONAL_DOWN
            }
        }
        if (inward > 28f && inward >= along) return EdgeGesture.PULL
        if (along > 28f && along > inward) {
            return if (swipeTowardStart(edge, dx, dy)) EdgeGesture.SWIPE_START else EdgeGesture.SWIPE_END
        }
        return null
    }

    private fun current(context: Context, edge: DrawerEdge, zone: DrawerZone): Map<EdgeGesture, EdgeAction> {
        return read(context, edge, zone)
            ?: EdgeGesture.entries.associateWith { legacyAction(DrawerEntrances.get(context, edge, zone), it) }
    }

    private fun legacyAction(entrance: DrawerEntrance, gesture: EdgeGesture): EdgeAction {
        val target = when (entrance.target) {
            DrawerTarget.OFF -> EdgeAction.OFF
            DrawerTarget.TOOL -> EdgeAction.TOOL
            DrawerTarget.TOGGLE -> EdgeAction.TOGGLE
            DrawerTarget.PIE -> EdgeAction.PIE
        }
        return when (gesture) {
            EdgeGesture.TAP -> if (entrance.usesHandle) target else EdgeAction.OFF
            EdgeGesture.PULL -> if (entrance.usesGesture) target else EdgeAction.OFF
            EdgeGesture.LONG_PRESS -> if (entrance.target == DrawerTarget.TOOL) EdgeAction.PIE else EdgeAction.OFF
            else -> EdgeAction.OFF
        }
    }

    private fun syncLegacy(context: Context, edge: DrawerEdge, zone: DrawerZone, map: Map<EdgeGesture, EdgeAction>) {
        val tap = map[EdgeGesture.TAP] ?: EdgeAction.OFF
        val pull = map[EdgeGesture.PULL] ?: EdgeAction.OFF
        val primary = if (pull != EdgeAction.OFF) pull else tap
        val target = when (primary) {
            EdgeAction.TOOL -> DrawerTarget.TOOL
            EdgeAction.TOGGLE -> DrawerTarget.TOGGLE
            EdgeAction.PIE -> DrawerTarget.PIE
            else -> if (map.values.any { it != EdgeAction.OFF }) DrawerTarget.TOOL else DrawerTarget.OFF
        }
        val method = when {
            tap != EdgeAction.OFF && pull != EdgeAction.OFF -> DrawerOpenMethod.BOTH
            pull != EdgeAction.OFF -> DrawerOpenMethod.GESTURE
            else -> DrawerOpenMethod.HANDLE
        }
        val raw = "${target.name}|${method.name}"
        prefs(context).edit().putString("entrance_${edge.name}_${zone.name}", raw).apply()
    }

    private fun read(context: Context, edge: DrawerEdge, zone: DrawerZone): Map<EdgeGesture, EdgeAction>? {
        val raw = prefs(context).getString(key(edge, zone), null) ?: return null
        val parsed = mutableMapOf<EdgeGesture, EdgeAction>()
        raw.split(";").forEach { part ->
            val bits = part.split("=")
            if (bits.size != 2) return@forEach
            val gesture = EdgeGesture.entries.firstOrNull { it.name == bits[0] } ?: return@forEach
            val action = EdgeAction.entries.firstOrNull { it.name == bits[1] } ?: return@forEach
            parsed[gesture] = action
        }
        return if (parsed.isEmpty()) null else parsed
    }

    private fun write(context: Context, edge: DrawerEdge, zone: DrawerZone, map: Map<EdgeGesture, EdgeAction>) {
        val raw = EdgeGesture.entries.joinToString(";") { gesture ->
            "${gesture.name}=${(map[gesture] ?: EdgeAction.OFF).name}"
        }
        prefs(context).edit().putString(key(edge, zone), raw).apply()
    }

    private fun inward(edge: DrawerEdge, dx: Float, dy: Float): Float {
        return when (edge) {
            DrawerEdge.LEFT -> dx
            DrawerEdge.RIGHT -> -dx
            DrawerEdge.TOP -> dy
            DrawerEdge.BOTTOM -> -dy
        }
    }

    private fun along(edge: DrawerEdge, dx: Float, dy: Float): Float {
        return if (edge == DrawerEdge.LEFT || edge == DrawerEdge.RIGHT) abs(dy) else abs(dx)
    }

    private fun diagonalTowardStart(edge: DrawerEdge, dx: Float, dy: Float): Boolean {
        return if (edge == DrawerEdge.LEFT || edge == DrawerEdge.RIGHT) dy < 0f else dx < 0f
    }

    private fun swipeTowardStart(edge: DrawerEdge, dx: Float, dy: Float): Boolean {
        return if (edge == DrawerEdge.LEFT || edge == DrawerEdge.RIGHT) dy < 0f else dx < 0f
    }

    private fun key(edge: DrawerEdge, zone: DrawerZone) = "gestures_${edge.name}_${zone.name}"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
