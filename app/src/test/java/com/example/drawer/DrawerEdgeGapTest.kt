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
class DrawerEdgeGapTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("keith_drawer", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun eachZoneKeepsItsOwnPositionThicknessAndLength() {
        DrawerEdgeLayout.set(context, EdgeZoneLayout(DrawerEdge.LEFT, DrawerZone.START, 4, 22, 18))
        DrawerEdgeLayout.set(context, EdgeZoneLayout(DrawerEdge.TOP, DrawerZone.MIDDLE, 40, 36, 12))
        val left = DrawerEdgeLayout.get(context, DrawerEdge.LEFT, DrawerZone.START)
        val top = DrawerEdgeLayout.get(context, DrawerEdge.TOP, DrawerZone.MIDDLE)
        assertEquals(4, left.position)
        assertEquals(22, left.thicknessDp)
        assertEquals(18, left.lengthPercent)
        assertEquals(40, top.position)
        assertEquals(36, top.thicknessDp)
        assertEquals(12, top.lengthPercent)
        assertEquals(28, DrawerEdgeLayout.get(context, DrawerEdge.RIGHT, DrawerZone.MIDDLE).thicknessDp)
    }

    @Test
    fun secondSideZoneCanMapItsOwnGestures() {
        DrawerGestureMaps.set(context, DrawerEdge.LEFT, DrawerZone.SIDE2, EdgeGesture.PULL, EdgeAction.BACK)
        DrawerGestureMaps.set(
            context,
            DrawerEdge.LEFT,
            DrawerZone.SIDE2,
            EdgeGesture.PULL_DIAGONAL_DOWN,
            EdgeAction.RECENTS
        )
        assertTrue(DrawerGestureMaps.active(context, DrawerEdge.LEFT, DrawerZone.SIDE2))
        assertEquals(EdgeAction.BACK, DrawerGestureMaps.action(context, DrawerEdge.LEFT, DrawerZone.SIDE2, EdgeGesture.PULL))
        assertEquals(
            EdgeAction.RECENTS,
            DrawerGestureMaps.action(context, DrawerEdge.LEFT, DrawerZone.SIDE2, EdgeGesture.PULL_DIAGONAL_DOWN)
        )
        assertEquals(EdgeAction.TOOL, DrawerGestureMaps.action(context, DrawerEdge.LEFT, DrawerZone.MIDDLE, EdgeGesture.PULL))
        assertEquals(EdgeGesture.PULL_DIAGONAL_UP, DrawerGestureMaps.classify(DrawerEdge.LEFT, 40f, -40f, 120L))
        assertEquals(EdgeGesture.PULL_DIAGONAL_DOWN, DrawerGestureMaps.classify(DrawerEdge.RIGHT, -40f, 40f, 120L))
        assertEquals(EdgeGesture.PULL, DrawerGestureMaps.classify(DrawerEdge.LEFT, 50f, 4f, 120L))
    }

    @Test
    fun hapticStrengthMapsFromLightToStrong() {
        assertEquals(DrawerEdgeHaptics.DEFAULT, DrawerEdgeHaptics.strength(context))
        DrawerEdgeHaptics.setStrength(context, 1)
        assertEquals(1, DrawerEdgeHaptics.strength(context))
        assertEquals(2, DrawerEdgeHaptics.amplitude(1))
        DrawerEdgeHaptics.setStrength(context, 100)
        assertEquals(100, DrawerEdgeHaptics.strength(context))
        assertEquals(255, DrawerEdgeHaptics.amplitude(100))
        DrawerEdgeHaptics.setStrength(context, 0)
        assertEquals(1, DrawerEdgeHaptics.strength(context))
        DrawerEdgeHaptics.setStrength(context, 140)
        assertEquals(100, DrawerEdgeHaptics.strength(context))
    }

    @Test
    fun markersAndPauseRulesStayIndependent() {
        assertTrue(DrawerEdgeRules.markersShown(context))
        DrawerEdgeRules.setMarkersShown(context, false)
        DrawerEdgeRules.setMarkerColor(context, "#0074FF")
        assertFalse(DrawerEdgeRules.markersShown(context))
        assertEquals("#0074FF", DrawerEdgeRules.markerColor(context))
        assertTrue(DrawerEdgeRules.edgesOverKeyboard(context))
        assertTrue(
            DrawerEdgeRules.shouldPause(
                pauseLock = true,
                locked = true,
                pauseHome = false,
                home = false,
                pausedApps = emptySet(),
                foregroundPackage = "com.example.app",
                keyboardVisible = false,
                edgesOverKeyboard = true
            )
        )
        assertTrue(
            DrawerEdgeRules.shouldPause(
                pauseLock = false,
                locked = false,
                pauseHome = true,
                home = true,
                pausedApps = emptySet(),
                foregroundPackage = "com.sec.android.app.launcher",
                keyboardVisible = false,
                edgesOverKeyboard = true
            )
        )
        assertTrue(
            DrawerEdgeRules.shouldPause(
                pauseLock = false,
                locked = false,
                pauseHome = false,
                home = false,
                pausedApps = setOf("com.example.app"),
                foregroundPackage = "com.example.app",
                keyboardVisible = false,
                edgesOverKeyboard = true
            )
        )
        assertTrue(
            DrawerEdgeRules.shouldPause(
                pauseLock = false,
                locked = false,
                pauseHome = false,
                home = false,
                pausedApps = emptySet(),
                foregroundPackage = "com.example.app",
                keyboardVisible = true,
                edgesOverKeyboard = false
            )
        )
        assertFalse(
            DrawerEdgeRules.shouldPause(
                pauseLock = false,
                locked = false,
                pauseHome = false,
                home = false,
                pausedApps = emptySet(),
                foregroundPackage = "com.example.app",
                keyboardVisible = true,
                edgesOverKeyboard = true
            )
        )
    }
}
