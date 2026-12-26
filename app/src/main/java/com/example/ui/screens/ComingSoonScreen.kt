package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.drawer.DrawerHome
import com.example.drawer.DrawerStatus
import com.example.drawer.OverlayHost
import com.example.ui.components.cardHairlineBorder

@Composable
fun ComingSoonScreen(
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var overlayGranted by remember { mutableStateOf(DrawerStatus.canDrawOverlays(context)) }
    var accessibilityGranted by remember { mutableStateOf(DrawerStatus.accessibilityEnabled(context)) }
    var writeSettingsGranted by remember { mutableStateOf(DrawerStatus.canWriteSettings(context)) }
    var drawerEnabled by remember { mutableStateOf(DrawerStatus.isEnabled(context)) }
    var drawerRunning by remember { mutableStateOf(OverlayHost.isRunning()) }
    var itemsDrawer by remember { mutableStateOf<DrawerHome?>(null) }
    var rearrangeOpen by remember { mutableStateOf(false) }
    var edgePage by remember { mutableStateOf<EdgeSettingsPage?>(null) }

    fun refresh() {
        overlayGranted = DrawerStatus.canDrawOverlays(context)
        accessibilityGranted = DrawerStatus.accessibilityEnabled(context)
        writeSettingsGranted = DrawerStatus.canWriteSettings(context)
        drawerEnabled = DrawerStatus.isEnabled(context)
        if (drawerEnabled && overlayGranted) {
            OverlayHost.start(context)
        }
        drawerRunning = OverlayHost.isRunning()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        refresh()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = itemsDrawer != null || edgePage != null || rearrangeOpen) {
        when {
            edgePage != null -> edgePage = null
            rearrangeOpen -> rearrangeOpen = false
            else -> itemsDrawer = null
        }
    }

    val openDrawer = itemsDrawer
    if (openDrawer != null) {
        DrawerItemsSettingsPage(
            home = openDrawer,
            onBack = { itemsDrawer = null },
            modifier = modifier.testTag("drawer_items_page")
        )
        return
    }

    if (rearrangeOpen) {
        DrawerRearrangePage(
            onBack = { rearrangeOpen = false },
            modifier = modifier.testTag("drawer_rearrange_page")
        )
        return
    }

    val openEdge = edgePage
    if (openEdge != null) {
        EdgeSettingsHost(
            page = openEdge,
            onBack = { edgePage = null },
            modifier = modifier.testTag("edge_settings_page")
        )
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .testTag("coming_soon_page"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.page_title_keith),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.page_job_coming_soon),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.coming_soon_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("coming_soon_open_settings")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.nav_settings)
                    )
                }
            }
        }

        if (!overlayGranted) {
            item {
                StatusCard(
                    label = stringResource(R.string.drawer_overlay_label),
                    ok = false
                )
            }
        }
        if (!accessibilityGranted) {
            item {
                StatusCard(
                    label = stringResource(R.string.drawer_accessibility_label),
                    ok = false
                )
            }
        }
        if (!drawerRunning) {
            item {
                StatusCard(
                    label = stringResource(R.string.drawer_running_label),
                    ok = false
                )
            }
        }
        if (!writeSettingsGranted) {
            item {
                StatusCard(
                    label = stringResource(R.string.drawer_write_settings_label),
                    ok = false
                )
            }
        }

        if (!overlayGranted) {
            item {
                Button(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_grant_overlay")
                ) {
                    Text(stringResource(R.string.drawer_grant_overlay))
                }
            }
        }

        if (!accessibilityGranted) {
            item {
                Button(
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_grant_accessibility")
                ) {
                    Text(stringResource(R.string.drawer_grant_accessibility))
                }
            }
        }

        if (!writeSettingsGranted) {
            item {
                Button(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_grant_write_settings")
                ) {
                    Text(stringResource(R.string.drawer_grant_write_settings))
                }
            }
        }

        item {
            DrawerSettingsCards(
                drawerEnabled = drawerEnabled,
                onDrawerEnabledChange = { enabled ->
                    OverlayHost.setEnabled(context, enabled)
                    refresh()
                },
                onOpenDrawerItems = { itemsDrawer = it },
                onOpenRearrange = { rearrangeOpen = true },
                onOpenEdgePage = { edgePage = it }
            )
        }

        item {
            Button(
                onClick = { refresh() },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawer_start")
            ) {
                Text(stringResource(R.string.drawer_start))
            }
        }

        item {
            OutlinedButton(
                onClick = { OverlayHost.openDrawer() },
                enabled = overlayGranted && drawerEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawer_open_now")
            ) {
                Text(stringResource(R.string.drawer_open_now))
            }
        }

        item {
            OutlinedButton(
                onClick = { OverlayHost.openPie() },
                enabled = overlayGranted && drawerEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pie_open_now")
            ) {
                Text(stringResource(R.string.pie_open_now))
            }
        }

        item {
            OutlinedButton(
                onClick = { OverlayHost.openFollowUp() },
                enabled = overlayGranted && drawerEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("followup_open_now")
            ) {
                Text(stringResource(R.string.followup_open_now))
            }
        }

        item {
            Text(
                text = stringResource(R.string.coming_soon_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusCard(label: String, ok: Boolean) {
    Card(
        shape = RoundedCornerShape(20.dp),
        border = cardHairlineBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (ok) stringResource(R.string.drawer_status_ready) else stringResource(R.string.drawer_status_needed),
                style = MaterialTheme.typography.titleMedium,
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
    }
}
