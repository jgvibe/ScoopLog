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
class DrawerCatalogTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("keith_drawer", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun drawerPillsShareOneMediumSize() {
        assertEquals(116, OverlayHost.TILE_HEIGHT_DP)
        assertEquals(34, OverlayHost.TILE_ICON_DP)
        assertEquals(27f, OverlayHost.TILE_GLYPH_SP)
        assertTrue(OverlayHost.TILE_HEIGHT_DP > OverlayHost.TILE_ICON_DP)
        assertTrue(OverlayHost.TILE_HEIGHT_DP in 109..123)
        assertTrue(OverlayHost.TILE_ICON_DP in 33..35)
        assertEquals(4, OverlayHost.TILE_VISIBLE_ROWS)
        assertEquals(
            OverlayHost.TILE_VISIBLE_ROWS * (OverlayHost.TILE_HEIGHT_DP + OverlayHost.TILE_MARGIN_DP * 2),
            OverlayHost.DRAWER_BODY_HEIGHT_DP
        )
        assertEquals(2, OverlayHost.DRAWER2_TILE_ROWS)
        assertEquals(OverlayHost.DRAWER2_TILE_HEIGHT_DP, OverlayHost.DRAWER2_TOP_HEIGHT_DP)
    }

    @Test
    fun firstLaunchLeavesEveryTileOffAndBothDrawersEmpty() {
        assertTrue(DrawerCatalog.visible(context).isEmpty())
        assertTrue(DrawerItems.visibleOn(context, DrawerHome.TOOL).isEmpty())
        assertTrue(DrawerItems.visibleOn(context, DrawerHome.TOGGLE).isEmpty())
        DrawerCatalog.specs.forEach { spec ->
            assertFalse(spec.defaultOn)
            assertFalse(DrawerCatalog.isEnabled(context, spec.id))
        }
        DrawerToggles.specs.forEach { spec ->
            assertFalse(spec.defaultOn)
            assertFalse(DrawerToggles.isEnabled(context, spec.id))
        }
        assertFalse(DrawerCatalog.specs.any { it.label == "Voice notes" })
        assertFalse(DrawerCatalog.specs.any { it.label == "Song Search" })
        assertEquals("Pomodoro", DrawerCatalog.spec(DrawerActionId.POMODORO).label)
        assertEquals("Force Stop", DrawerCatalog.spec(DrawerActionId.FORCE_STOP).label)
        assertEquals("Restart App", DrawerCatalog.spec(DrawerActionId.RESTART).label)
        assertEquals(
            DrawerItems.visibleOn(context, DrawerHome.TOOL),
            OverlayHost.previewPills(context, DrawerHome.TOOL).map { it.id }
        )
    }

    @Test
    fun aTileCanBeTurnedOnAndPlacedOnEitherDrawer() {
        DrawerItems.setEnabled(context, DrawerActionId.SCREENSHOT.name, true)
        DrawerItems.setEnabled(context, DrawerToggleId.FLASHLIGHT.name, true)
        assertTrue(DrawerActionId.SCREENSHOT.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertFalse(DrawerActionId.SCREENSHOT.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        assertTrue(DrawerToggleId.FLASHLIGHT.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        assertFalse(DrawerToggleId.FLASHLIGHT.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        DrawerPlacement.setHome(context, DrawerActionId.SCREENSHOT.name, DrawerHome.TOGGLE)
        DrawerPlacement.setHome(context, DrawerToggleId.FLASHLIGHT.name, DrawerHome.TOOL)
        assertTrue(DrawerActionId.SCREENSHOT.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        assertFalse(DrawerActionId.SCREENSHOT.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertTrue(DrawerToggleId.FLASHLIGHT.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertFalse(DrawerToggleId.FLASHLIGHT.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
    }

    @Test
    fun actionsCanBeTurnedOnOffAndReordered() {
        DrawerCatalog.setEnabled(context, DrawerActionId.FORCE_STOP, true)
        DrawerCatalog.setEnabled(context, DrawerActionId.LENS, true)
        DrawerCatalog.setEnabled(context, DrawerActionId.RESTART, true)
        DrawerCatalog.setEnabled(context, DrawerActionId.POMODORO, true)
        DrawerCatalog.setEnabled(context, DrawerActionId.QR, true)
        DrawerCatalog.setEnabled(context, DrawerActionId.FORCE_STOP, false)
        DrawerCatalog.setEnabled(context, DrawerActionId.LENS, false)
        DrawerCatalog.move(context, DrawerActionId.QR, -1)
        val visible = DrawerCatalog.visible(context)
        assertFalse(DrawerActionId.FORCE_STOP in visible)
        assertFalse(DrawerActionId.LENS in visible)
        assertTrue(DrawerActionId.RESTART in visible)
        assertTrue(DrawerActionId.POMODORO in visible)
        assertEquals(DrawerActionId.QR, DrawerCatalog.order(context)[DrawerCatalog.order(context).indexOf(DrawerActionId.LENS) - 1])
    }

    @Test
    fun savedDebugOnSetIsClearedOnceThenAManualOnSticks() {
        context.getSharedPreferences("keith_drawer", Context.MODE_PRIVATE).edit()
            .putString("action_off", "LENS")
            .putInt("action_defaults_rev", 2)
            .commit()
        assertTrue(DrawerCatalog.visible(context).isEmpty())
        assertTrue(DrawerItems.visibleOn(context, DrawerHome.TOGGLE).isEmpty())
        DrawerCatalog.setEnabled(context, DrawerActionId.FORCE_STOP, true)
        assertTrue(DrawerActionId.FORCE_STOP in DrawerCatalog.visible(context))
        DrawerCatalog.setEnabled(context, DrawerActionId.FORCE_STOP, false)
        assertFalse(DrawerActionId.FORCE_STOP in DrawerCatalog.visible(context))
    }
}
