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
    }

    @Test
    fun defaultsShowForceStopRestartAndPomodoro() {
        val visible = DrawerCatalog.visible(context)
        assertTrue(DrawerActionId.SCREENSHOT in visible)
        assertTrue(DrawerActionId.SNIP in visible)
        assertTrue(DrawerActionId.QR in visible)
        assertTrue(DrawerActionId.VOICE in visible)
        assertTrue(DrawerActionId.VOICE.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertFalse(DrawerActionId.VOICE.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        assertFalse(DrawerCatalog.specs.any { it.label == "Voice notes" })
        assertEquals(
            DrawerItems.visibleOn(context, DrawerHome.TOOL),
            OverlayHost.previewPills(context, DrawerHome.TOOL).map { it.id }
        )
        assertTrue(DrawerActionId.STICKY in visible)
        assertTrue(DrawerActionId.STICKY.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertFalse(DrawerActionId.STICKY.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        assertTrue(DrawerActionId.BOARDS in visible)
        assertTrue(DrawerActionId.BOARDS.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertFalse(DrawerActionId.BOARDS.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        assertTrue(DrawerActionId.POMODORO in visible)
        assertEquals("Pomodoro", DrawerCatalog.spec(DrawerActionId.POMODORO).label)
        assertTrue(DrawerCatalog.spec(DrawerActionId.POMODORO).defaultOn)
        assertTrue(DrawerActionId.POMODORO.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertFalse(DrawerActionId.POMODORO.name in DrawerItems.visibleOn(context, DrawerHome.TOGGLE))
        assertTrue(DrawerActionId.FORCE_STOP in visible)
        assertTrue(DrawerCatalog.spec(DrawerActionId.FORCE_STOP).defaultOn)
        assertEquals("Force Stop", DrawerCatalog.spec(DrawerActionId.FORCE_STOP).label)
        assertTrue(DrawerActionId.FORCE_STOP.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertTrue(DrawerActionId.RESTART in visible)
        assertTrue(DrawerCatalog.spec(DrawerActionId.RESTART).defaultOn)
        assertEquals("Restart App", DrawerCatalog.spec(DrawerActionId.RESTART).label)
        assertTrue(DrawerActionId.RESTART.name in DrawerItems.visibleOn(context, DrawerHome.TOOL))
        assertFalse(DrawerCatalog.specs.any { it.label == "Song Search" })
    }

    @Test
    fun actionsCanBeTurnedOnOffAndReordered() {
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
    fun savedOffSetPicksUpTheNewDefaultOnActionsOnce() {
        context.getSharedPreferences("keith_drawer", Context.MODE_PRIVATE).edit()
            .putString("action_off", "FORCE_STOP,RESTART,LENS")
            .commit()
        val visible = DrawerCatalog.visible(context)
        assertTrue(DrawerActionId.FORCE_STOP in visible)
        assertTrue(DrawerActionId.RESTART in visible)
        assertTrue(DrawerActionId.POMODORO in visible)
        assertFalse(DrawerActionId.LENS in visible)
        DrawerCatalog.setEnabled(context, DrawerActionId.FORCE_STOP, false)
        assertFalse(DrawerActionId.FORCE_STOP in DrawerCatalog.visible(context))
    }
}
