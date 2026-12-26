package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.drawer.CaptureKind
import com.example.drawer.CaptureStore
import com.example.drawer.DrawerEdge
import com.example.drawer.DrawerEntrances
import com.example.drawer.DrawerHome
import com.example.drawer.DrawerItems
import com.example.drawer.DrawerPlacement
import com.example.drawer.OverlayHost
import com.example.ui.components.cardHairlineBorder

@Composable
fun DrawerSettingsCards(
    drawerEnabled: Boolean,
    onDrawerEnabledChange: (Boolean) -> Unit,
    onOpenDrawerItems: (DrawerHome) -> Unit,
    onOpenRearrange: () -> Unit,
    onOpenEdgePage: (EdgeSettingsPage) -> Unit
) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    fun bump() {
        tick += 1
        OverlayHost.reloadHandle()
    }
    tick

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsCard(title = "Drawers") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.drawer_enabled_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.drawer_enabled_sub),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = drawerEnabled,
                    onCheckedChange = onDrawerEnabledChange,
                    modifier = Modifier.testTag("drawer_enabled_switch")
                )
            }
            Text(
                text = "Drawer 1 and Drawer 2. Either one can hold any mix of tiles. Turn peek on to switch between them, or turn peek off to keep them separate.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
            ToggleLine(
                label = "Peek handle",
                checked = DrawerEntrances.peekEnabled(context)
            ) {
                DrawerEntrances.setPeekEnabled(context, it)
                bump()
            }
        }

        SettingsCard(title = "Edges") {
            Text(
                text = "Each edge has its own layout page. Safe setup opens Drawer 1 from the left edge and Drawer 2 from the right middle.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = {
                DrawerEntrances.restoreSafeSetup(context)
                bump()
            }) { Text("Restore safe setup") }
            DrawerEntranceRow("Left edge", "Upper, middle, lower, and Left Edge 2") {
                onOpenEdgePage(EdgeSettingsPage.Edge(DrawerEdge.LEFT))
            }
            DrawerEntranceRow("Right edge", "Upper, middle, lower, and Right Edge 2") {
                onOpenEdgePage(EdgeSettingsPage.Edge(DrawerEdge.RIGHT))
            }
            DrawerEntranceRow("Top edge", "Position, thickness, length, and gestures") {
                onOpenEdgePage(EdgeSettingsPage.Edge(DrawerEdge.TOP))
            }
            DrawerEntranceRow("Bottom edge", "Position, thickness, length, and gestures") {
                onOpenEdgePage(EdgeSettingsPage.Edge(DrawerEdge.BOTTOM))
            }
            DrawerEntranceRow("Edge markers", "Show or hide markers, and pick a color") {
                onOpenEdgePage(EdgeSettingsPage.Markers)
            }
            DrawerEntranceRow("Edge haptics", "How strong the rumble is when an edge zone or drawer tile is tapped") {
                onOpenEdgePage(EdgeSettingsPage.Haptics)
            }
            DrawerEntranceRow("Pause and keyboard", "Pause on lock, home, or apps, and keyboard rules") {
                onOpenEdgePage(EdgeSettingsPage.Rules)
            }
        }

        CaptureCard(title = "Screenshot", kind = CaptureKind.SCREENSHOT, onChanged = { tick += 1 })
        CaptureCard(title = "Snip", kind = CaptureKind.SNIP, onChanged = { tick += 1 })

        SettingsCard(title = "Items") {
            Text(
                text = "Open a drawer to change its items. The item switches stay on that drawer page.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            DrawerEntranceRow(
                title = "Drawer 1",
                subtitle = "Items on Drawer 1",
                onClick = { onOpenDrawerItems(DrawerHome.TOOL) }
            )
            DrawerEntranceRow(
                title = "Drawer 2",
                subtitle = "Items on Drawer 2",
                onClick = { onOpenDrawerItems(DrawerHome.TOGGLE) }
            )
            DrawerEntranceRow(
                title = "Rearrange pills",
                subtitle = "Move pills on a live mini drawer",
                onClick = onOpenRearrange
            )
        }
    }
}

@Composable
fun DrawerItemsSettingsPage(
    home: DrawerHome,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    fun bump() {
        tick += 1
        OverlayHost.reloadHandle()
    }
    tick
    val title = if (home == DrawerHome.TOGGLE) "Drawer 2" else "Drawer 1"

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = "Back"
                    )
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Turn items on or off, change their order, or move an item to the other drawer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item {
            SettingsCard(title = "Items") {
                DrawerItems.itemsOn(context, home).forEach { id ->
                    val spec = DrawerItems.spec(id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(spec.label, color = MaterialTheme.colorScheme.onSurface)
                            TextButton(onClick = {
                                val next = nextHome(DrawerPlacement.home(context, id, spec.defaultHome))
                                DrawerPlacement.setHome(context, id, next)
                                bump()
                            }) {
                                Text(homeLabel(DrawerPlacement.home(context, id, spec.defaultHome)))
                            }
                        }
                        TextButton(onClick = {
                            DrawerItems.moveOn(context, id, -1, home)
                            bump()
                        }) { Text("Up") }
                        TextButton(onClick = {
                            DrawerItems.moveOn(context, id, 1, home)
                            bump()
                        }) { Text("Down") }
                        Switch(
                            checked = DrawerItems.isEnabled(context, id),
                            onCheckedChange = {
                                DrawerItems.setEnabled(context, id, it)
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
internal fun DrawerEntranceRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}


private fun homeLabel(home: DrawerHome): String {
    return when (home) {
        DrawerHome.TOOL -> "Drawer 1"
        DrawerHome.TOGGLE -> "Drawer 2"
        DrawerHome.BOTH -> "Both"
    }
}

private fun nextHome(home: DrawerHome): DrawerHome {
    return when (home) {
        DrawerHome.TOOL -> DrawerHome.TOGGLE
        DrawerHome.TOGGLE -> DrawerHome.BOTH
        DrawerHome.BOTH -> DrawerHome.TOOL
    }
}

@Composable
private fun CaptureCard(title: String, kind: CaptureKind, onChanged: () -> Unit) {
    val context = LocalContext.current
    val toggles = CaptureStore.toggles(context, kind)
    SettingsCard(title = title) {
        Text(
            text = "At least one of Save or Copy stays on.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ToggleLine("Save", toggles.save) {
            CaptureStore.setSave(context, kind, it)
            onChanged()
        }
        ToggleLine("Copy to clipboard", toggles.copy) {
            CaptureStore.setCopy(context, kind, it)
            onChanged()
        }
    }
}

@Composable
internal fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(28.dp),
        border = cardHairlineBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}

@Composable
internal fun ToggleLine(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
