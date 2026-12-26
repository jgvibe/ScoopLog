package com.example.drawer

import android.content.Context

data class EdgeZoneLayout(
    val edge: DrawerEdge,
    val zone: DrawerZone,
    val position: Int,
    val thicknessDp: Int,
    val lengthPercent: Int
)

object DrawerEdgeLayout {
    private const val PREFS = "keith_drawer"
    const val MIN_THICKNESS_DP = 8
    const val MAX_THICKNESS_DP = 64
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 100

    fun zonesFor(edge: DrawerEdge): List<DrawerZone> {
        return if (edge == DrawerEdge.LEFT || edge == DrawerEdge.RIGHT) {
            listOf(DrawerZone.START, DrawerZone.MIDDLE, DrawerZone.END, DrawerZone.SIDE2)
        } else {
            listOf(DrawerZone.START, DrawerZone.MIDDLE, DrawerZone.END)
        }
    }

    fun get(context: Context, edge: DrawerEdge, zone: DrawerZone): EdgeZoneLayout {
        val raw = prefs(context).getString(key(edge, zone), null)
        return decode(edge, zone, raw) ?: defaultLayout(context, edge, zone)
    }

    fun set(context: Context, layout: EdgeZoneLayout) {
        val cleaned = layout.copy(
            position = layout.position.coerceIn(0, 100),
            thicknessDp = layout.thicknessDp.coerceIn(MIN_THICKNESS_DP, MAX_THICKNESS_DP),
            lengthPercent = layout.lengthPercent.coerceIn(MIN_LENGTH, MAX_LENGTH)
        )
        prefs(context).edit().putString(key(cleaned.edge, cleaned.zone), encode(cleaned)).apply()
    }

    fun reset(context: Context) {
        val editor = prefs(context).edit()
        DrawerEdge.entries.forEach { edge ->
            zonesFor(edge).forEach { zone -> editor.remove(key(edge, zone)) }
        }
        editor.apply()
    }

    fun defaultLayout(context: Context, edge: DrawerEdge, zone: DrawerZone): EdgeZoneLayout {
        val thickness = if (DrawerCatalog.handleWide(context)) 28 else 18
        val (position, length) = when (zone) {
            DrawerZone.START -> 0 to 33
            DrawerZone.MIDDLE -> 33 to 34
            DrawerZone.END -> 67 to 33
            DrawerZone.SIDE2 -> 72 to 20
        }
        return EdgeZoneLayout(edge, zone, position, thickness, length)
    }

    private fun encode(layout: EdgeZoneLayout): String {
        return "${layout.position},${layout.thicknessDp},${layout.lengthPercent}"
    }

    private fun decode(edge: DrawerEdge, zone: DrawerZone, raw: String?): EdgeZoneLayout? {
        val parts = raw?.split(",").orEmpty()
        if (parts.size != 3) return null
        val position = parts[0].toIntOrNull() ?: return null
        val thickness = parts[1].toIntOrNull() ?: return null
        val length = parts[2].toIntOrNull() ?: return null
        return EdgeZoneLayout(
            edge = edge,
            zone = zone,
            position = position.coerceIn(0, 100),
            thicknessDp = thickness.coerceIn(MIN_THICKNESS_DP, MAX_THICKNESS_DP),
            lengthPercent = length.coerceIn(MIN_LENGTH, MAX_LENGTH)
        )
    }

    private fun key(edge: DrawerEdge, zone: DrawerZone) = "layout_${edge.name}_${zone.name}"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
