package com.example.ui.screens

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.drawer.DrawerEdge
import com.example.drawer.DrawerEdgeHaptics
import com.example.drawer.DrawerEdgeLayout
import com.example.drawer.DrawerEdgeRules
import com.example.drawer.DrawerGestureMaps
import com.example.drawer.DrawerZone
import com.example.drawer.EdgeAction
import com.example.drawer.EdgeGesture
import com.example.drawer.OverlayHost
import kotlin.math.roundToInt

sealed class EdgeSettingsPage {
    data class Edge(val edge: DrawerEdge) : EdgeSettingsPage()
    data object Markers : EdgeSettingsPage()
    data object Haptics : EdgeSettingsPage()
    data object Rules : EdgeSettingsPage()
}

@Composable
fun EdgeSettingsHost(
    page: EdgeSettingsPage,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (page) {
        is EdgeSettingsPage.Edge -> EdgeLayoutPage(page.edge, onBack, modifier)
        EdgeSettingsPage.Markers -> EdgeMarkersPage(onBack, modifier)
        EdgeSettingsPage.Haptics -> EdgeHapticsPage(onBack, modifier)
        EdgeSettingsPage.Rules -> EdgeRulesPage(onBack, modifier)
    }
}

@Composable
private fun EdgeLayoutPage(edge: DrawerEdge, onBack: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var zone by remember { mutableStateOf(DrawerZone.MIDDLE) }
    fun bump() {
        tick += 1
        OverlayHost.reloadHandle()
    }
    tick
    val zones = DrawerEdgeLayout.zonesFor(edge)
    if (zone !in zones) zone = zones.first()
    val layout = DrawerEdgeLayout.get(context, edge, zone)

    EdgePageScaffold(title = edgeTitle(edge), subtitle = "Position, thickness, length, and gestures for this edge.", onBack = onBack, modifier = modifier) {
        item {
            SettingsCard(title = "Zone") {
                ChipRow {
                    zones.forEach { option ->
                        FilterChip(
                            selected = zone == option,
                            onClick = { zone = option },
                            label = { Text(zoneLabel(edge, option)) }
                        )
                    }
                }
            }
        }
        item {
            SettingsCard(title = "Size") {
                SliderLine("Position", layout.position, 0, 100, "%") {
                    DrawerEdgeLayout.set(context, layout.copy(position = it))
                    bump()
                }
                SliderLine("Thickness", layout.thicknessDp, DrawerEdgeLayout.MIN_THICKNESS_DP, DrawerEdgeLayout.MAX_THICKNESS_DP, " dp") {
                    DrawerEdgeLayout.set(context, layout.copy(thicknessDp = it))
                    bump()
                }
                SliderLine("Length", layout.lengthPercent, DrawerEdgeLayout.MIN_LENGTH, DrawerEdgeLayout.MAX_LENGTH, "%") {
                    DrawerEdgeLayout.set(context, layout.copy(lengthPercent = it))
                    bump()
                }
            }
        }
        item {
            SettingsCard(title = "Gestures") {
                Text(
                    text = "Each gesture on this zone can open a different target.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DrawerGestureMaps.gesturesFor(edge).forEach { gesture ->
                    val action = DrawerGestureMaps.action(context, edge, zone, gesture)
                    Text(
                        text = gestureLabel(edge, gesture),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    ChipRow {
                        EdgeAction.entries.forEach { option ->
                            FilterChip(
                                selected = action == option,
                                onClick = {
                                    DrawerGestureMaps.set(context, edge, zone, gesture, option)
                                    bump()
                                },
                                label = { Text(actionLabel(option)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EdgeMarkersPage(onBack: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    fun bump() {
        tick += 1
        OverlayHost.reloadHandle()
    }
    tick
    val colors = listOf("#8EB4FF", "#0074FF", "#8DEBFF", "#FFFFFF", "#FF8A80")
    EdgePageScaffold(title = "Edge markers", subtitle = "Markers can stay visible or hide while the edge still listens.", onBack = onBack, modifier = modifier) {
        item {
            SettingsCard(title = "Markers") {
                ToggleLine("Show edge markers", DrawerEdgeRules.markersShown(context)) {
                    DrawerEdgeRules.setMarkersShown(context, it)
                    bump()
                }
                Text(
                    text = "Color",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                    colors.forEach { hex ->
                        val selected = DrawerEdgeRules.markerColor(context).equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(android.graphics.Color.parseColor(hex)))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable {
                                    DrawerEdgeRules.setMarkerColor(context, hex)
                                    bump()
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EdgeHapticsPage(onBack: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var strength by remember { mutableIntStateOf(DrawerEdgeHaptics.strength(context)) }
    EdgePageScaffold(
        title = "Edge haptics",
        subtitle = "Sets how strong the rumble is when an edge zone or drawer tile is tapped.",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            SettingsCard(title = "Strength") {
                Text(
                    text = if (strength < 34) "Light" else if (strength < 67) "Medium" else "Strong",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("Haptic strength  $strength", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 8.dp))
                Slider(
                    value = strength.toFloat(),
                    onValueChange = {
                        strength = it.roundToInt().coerceIn(DrawerEdgeHaptics.MIN, DrawerEdgeHaptics.MAX)
                        DrawerEdgeHaptics.setStrength(context, strength)
                    },
                    onValueChangeFinished = { DrawerEdgeHaptics.rumble(context) },
                    valueRange = DrawerEdgeHaptics.MIN.toFloat()..DrawerEdgeHaptics.MAX.toFloat()
                )
                Text(
                    text = "Light is a small tick. Strong is a firmer rumble. Moving the slider plays the current strength.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun EdgeRulesPage(onBack: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    fun bump() {
        tick += 1
        OverlayHost.reloadHandle()
    }
    tick
    val apps = remember { launchableApps(context.packageManager) }
    val paused = DrawerEdgeRules.pausedApps(context)
    EdgePageScaffold(
        title = "Pause and keyboard",
        subtitle = "Edges can pause on the lock screen, home, or chosen apps. They can also stay usable over the keyboard.",
        onBack = onBack,
        modifier = modifier
    ) {
        item {
            SettingsCard(title = "Pause") {
                ToggleLine("Pause on lock screen", DrawerEdgeRules.pauseLockScreen(context)) {
                    DrawerEdgeRules.setPauseLockScreen(context, it)
                    bump()
                }
                ToggleLine("Pause on home screen", DrawerEdgeRules.pauseHome(context)) {
                    DrawerEdgeRules.setPauseHome(context, it)
                    bump()
                }
            }
        }
        item {
            SettingsCard(title = "Keyboard") {
                ToggleLine("Edges usable over the keyboard", DrawerEdgeRules.edgesOverKeyboard(context)) {
                    DrawerEdgeRules.setEdgesOverKeyboard(context, it)
                    bump()
                }
            }
        }
        item {
            SettingsCard(title = "Pause in apps") {
                if (apps.isEmpty()) {
                    Text("No apps found.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                apps.forEach { app ->
                    ToggleLine(app.label, app.packageName in paused) {
                        DrawerEdgeRules.setAppPaused(context, app.packageName, it)
                        bump()
                    }
                }
            }
        }
    }
}

@Composable
private fun EdgePageScaffold(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().widthIn(max = 760.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Back")
                }
                Column {
                    Text(title, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        content()
    }
}

@Composable
private fun SliderLine(label: String, value: Int, min: Int, max: Int, suffix: String, onChange: (Int) -> Unit) {
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Text("$label  $value$suffix", color = MaterialTheme.colorScheme.onSurface)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt().coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 10.dp)
    ) { content() }
}

private data class LaunchApp(val packageName: String, val label: String)

private fun launchableApps(pm: PackageManager): List<LaunchApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { LaunchApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

private fun edgeTitle(edge: DrawerEdge): String = when (edge) {
    DrawerEdge.LEFT -> "Left edge"
    DrawerEdge.RIGHT -> "Right edge"
    DrawerEdge.TOP -> "Top edge"
    DrawerEdge.BOTTOM -> "Bottom edge"
}

private fun zoneLabel(edge: DrawerEdge, zone: DrawerZone): String {
    if (zone == DrawerZone.SIDE2) {
        return if (edge == DrawerEdge.LEFT) "Left Edge 2" else "Right Edge 2"
    }
    return when (edge) {
        DrawerEdge.LEFT, DrawerEdge.RIGHT -> when (zone) {
            DrawerZone.START -> "Upper"
            DrawerZone.MIDDLE -> "Middle"
            DrawerZone.END -> "Lower"
            DrawerZone.SIDE2 -> "Edge 2"
        }
        DrawerEdge.TOP, DrawerEdge.BOTTOM -> when (zone) {
            DrawerZone.START -> "Left"
            DrawerZone.MIDDLE -> "Middle"
            DrawerZone.END -> "Right"
            DrawerZone.SIDE2 -> "Edge 2"
        }
    }
}

private fun gestureLabel(edge: DrawerEdge, gesture: EdgeGesture): String {
    val side = edge == DrawerEdge.LEFT || edge == DrawerEdge.RIGHT
    return when (gesture) {
        EdgeGesture.TAP -> "Tap"
        EdgeGesture.LONG_PRESS -> "Long press"
        EdgeGesture.PULL -> "Pull inward"
        EdgeGesture.PULL_DIAGONAL_UP -> if (side) "Pull diagonal up" else "Pull diagonal left"
        EdgeGesture.PULL_DIAGONAL_DOWN -> if (side) "Pull diagonal down" else "Pull diagonal right"
        EdgeGesture.SWIPE_START -> if (side) "Swipe up" else "Swipe left"
        EdgeGesture.SWIPE_END -> if (side) "Swipe down" else "Swipe right"
    }
}

private fun actionLabel(action: EdgeAction): String = when (action) {
    EdgeAction.OFF -> "Off"
    EdgeAction.TOOL -> "Drawer 1"
    EdgeAction.TOGGLE -> "Drawer 2"
    EdgeAction.PIE -> "Pie"
    EdgeAction.BACK -> "Back"
    EdgeAction.HOME -> "Home"
    EdgeAction.RECENTS -> "Recents"
    EdgeAction.NOTIFICATIONS -> "Notifications"
    EdgeAction.QUICK_SETTINGS -> "Quick settings"
}
