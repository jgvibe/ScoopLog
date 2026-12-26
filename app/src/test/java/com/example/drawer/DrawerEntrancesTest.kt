package com.example.drawer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DrawerEntrancesTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("keith_drawer", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun safeSetupKeepsDrawer1OnTheLeftAndDrawer2OnTheRightMiddle() {
        val enabled = DrawerEntrances.enabled(context)
        assertEquals(4, enabled.size)
        assertTrue(enabled.filter { it.edge == DrawerEdge.LEFT }.all { it.target == DrawerTarget.TOOL })
        assertEquals(3, enabled.count { it.edge == DrawerEdge.LEFT })
        assertEquals(DrawerTarget.TOGGLE, DrawerEntrances.get(context, DrawerEdge.RIGHT, DrawerZone.MIDDLE).target)
        assertEquals(DrawerTarget.OFF, DrawerEntrances.get(context, DrawerEdge.TOP, DrawerZone.MIDDLE).target)
        assertEquals(DrawerTarget.OFF, DrawerEntrances.get(context, DrawerEdge.BOTTOM, DrawerZone.START).target)
        assertTrue(DrawerEntrances.peekEnabled(context))
        DrawerEdge.entries.forEach { edge ->
            val zones = DrawerEdgeLayout.zonesFor(edge)
            assertEquals(if (edge == DrawerEdge.LEFT || edge == DrawerEdge.RIGHT) 4 else 3, zones.size)
            zones.forEach { zone ->
                DrawerEntrances.get(context, edge, zone)
            }
        }
        assertFalse(DrawerGestureMaps.active(context, DrawerEdge.LEFT, DrawerZone.SIDE2))
        assertFalse(DrawerGestureMaps.active(context, DrawerEdge.RIGHT, DrawerZone.SIDE2))
    }

    @Test
    fun entranceCanTurnOffMoveToOddEdgeAndRestoreSafeSetup() {
        DrawerEntrances.set(
            context,
            DrawerEntrance(DrawerEdge.LEFT, DrawerZone.START, DrawerTarget.OFF, DrawerOpenMethod.BOTH)
        )
        DrawerEntrances.set(
            context,
            DrawerEntrance(DrawerEdge.BOTTOM, DrawerZone.MIDDLE, DrawerTarget.PIE, DrawerOpenMethod.GESTURE)
        )
        assertFalse(DrawerEntrances.get(context, DrawerEdge.LEFT, DrawerZone.START).enabled)
        assertEquals(DrawerTarget.PIE, DrawerEntrances.get(context, DrawerEdge.BOTTOM, DrawerZone.MIDDLE).target)
        assertEquals(DrawerOpenMethod.GESTURE, DrawerEntrances.get(context, DrawerEdge.BOTTOM, DrawerZone.MIDDLE).method)
        DrawerEntrances.restoreSafeSetup(context)
        assertTrue(DrawerEntrances.isSafeSetup(context))
        assertTrue(DrawerEntrances.get(context, DrawerEdge.LEFT, DrawerZone.START).enabled)
        assertEquals(DrawerTarget.OFF, DrawerEntrances.get(context, DrawerEdge.BOTTOM, DrawerZone.MIDDLE).target)
    }

    @Test
    fun itemsCanGoOnEitherDrawerOrBoth() {
        DrawerItems.setEnabled(context, DrawerActionId.SCREENSHOT.name, true)
        DrawerItems.setEnabled(context, DrawerToggleId.FLASHLIGHT.name, true)
        DrawerItems.setEnabled(context, DrawerActionId.ROTATE.name, true)
        assertTrue(DrawerActionId.SCREENSHOT.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertFalse(DrawerActionId.SCREENSHOT.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        DrawerPlacement.setHome(context, DrawerActionId.SCREENSHOT.name, DrawerHome.TOGGLE)
        assertTrue(DrawerActionId.SCREENSHOT.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        DrawerPlacement.setHome(context, DrawerToggleId.FLASHLIGHT.name, DrawerHome.BOTH)
        assertTrue(DrawerToggleId.FLASHLIGHT.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertTrue(DrawerToggleId.FLASHLIGHT.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        assertTrue(DrawerActionId.ROTATE.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertTrue(DrawerActionId.ROTATE.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        DrawerItems.move(context, DrawerToggleId.FLASHLIGHT.name, -1)
        assertTrue(DrawerItems.order(context).indexOf(DrawerToggleId.FLASHLIGHT.name) < DrawerItems.order(context).lastIndex)
    }

    @Test
    fun settingsListShowsOnlyThePickedDrawer() {
        val drawer1 = DrawerItems.itemsOn(context, DrawerHome.TOOL)
        val drawer2 = DrawerItems.itemsOn(context, DrawerHome.TOGGLE)
        assertTrue(DrawerActionId.SCREENSHOT.name in drawer1)
        assertFalse(DrawerToggleId.FLASHLIGHT.name in drawer1)
        assertTrue(DrawerToggleId.FLASHLIGHT.name in drawer2)
        assertFalse(DrawerActionId.SCREENSHOT.name in drawer2)
        assertTrue(DrawerActionId.ROTATE.name in drawer1)
        assertTrue(DrawerActionId.ROTATE.name in drawer2)
        assertTrue(DrawerActionId.FORCE_STOP.name in drawer1)
        DrawerItems.moveOn(context, DrawerActionId.SCREENSHOT.name, -1, DrawerHome.TOOL)
        val moved = DrawerItems.itemsOn(context, DrawerHome.TOOL)
        assertTrue(moved.indexOf(DrawerActionId.SCREENSHOT.name) < moved.indexOf(DrawerActionId.SNIP.name))
    }

    @Test
    fun toggledOffPillClosesUpAndReturnsAtTheEnd() {
        DrawerCatalog.specs.forEach { DrawerItems.setEnabled(context, it.id.name, true) }
        val before = DrawerItems.visibleOn(context, DrawerHome.TOOL)
        assertTrue(DrawerActionId.SCREENSHOT.name in before)
        DrawerItems.setEnabled(context, DrawerActionId.SCREENSHOT.name, false)
        val hidden = DrawerItems.visibleOn(context, DrawerHome.TOOL)
        assertFalse(DrawerActionId.SCREENSHOT.name in hidden)
        assertEquals(before.size - 1, hidden.size)
        assertEquals(before.filterNot { it == DrawerActionId.SCREENSHOT.name }, hidden)
        DrawerItems.setEnabled(context, DrawerActionId.SCREENSHOT.name, true)
        val restored = DrawerItems.visibleOn(context, DrawerHome.TOOL)
        assertEquals(DrawerActionId.SCREENSHOT.name, restored.last())
    }

    @Test
    fun holdMovePlacesPillOnTheTargetSpot() {
        context.getSharedPreferences("keith_drawer", Context.MODE_PRIVATE)
            .edit()
            .putString("item_order", DrawerItems.order(context).joinToString(","))
            .commit()
        DrawerCatalog.specs.forEach { DrawerItems.setEnabled(context, it.id.name, true) }
        DrawerItems.moveVisibleTo(
            context,
            DrawerActionId.SNIP.name,
            DrawerActionId.AI_SELECT.name,
            DrawerHome.TOOL
        )
        val visible = DrawerItems.visibleOn(context, DrawerHome.TOOL)
        assertEquals(DrawerActionId.SNIP.name, visible.first())
        assertEquals(DrawerActionId.AI_SELECT.name, visible[1])
        DrawerItems.moveVisibleTo(
            context,
            DrawerActionId.SNIP.name,
            DrawerActionId.SCREENSHOT.name,
            DrawerHome.TOOL
        )
        val shifted = DrawerItems.visibleOn(context, DrawerHome.TOOL)
        assertEquals(DrawerActionId.AI_SELECT.name, shifted.first())
        assertEquals(DrawerActionId.SCREENSHOT.name, shifted[1])
        assertEquals(DrawerActionId.SNIP.name, shifted[2])
    }
}
