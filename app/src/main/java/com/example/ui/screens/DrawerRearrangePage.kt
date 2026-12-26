package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.drawer.DrawerEdgeHaptics
import com.example.drawer.DrawerHome
import com.example.drawer.DrawerItems
import com.example.drawer.OverlayHost

@Composable
fun DrawerRearrangePage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var home by remember { mutableStateOf(DrawerHome.TOOL) }
    tick
    val pills = OverlayHost.previewPills(context, home)

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp)
    ) {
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
                    text = "Rearrange pills",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "This mini drawer shows the same pills as the real drawer. Hold a pill, then drag it onto another pill.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { home = DrawerHome.TOOL }) {
                Text(if (home == DrawerHome.TOOL) "• Drawer 1" else "Drawer 1")
            }
            TextButton(onClick = { home = DrawerHome.TOGGLE }) {
                Text(if (home == DrawerHome.TOGGLE) "• Drawer 2" else "Drawer 2")
            }
        }
        Spacer(Modifier.height(12.dp))
        MiniDrawerPreview(
            pills = pills,
            onMove = { from, to ->
                DrawerItems.moveVisibleTo(context, from, to, home)
                OverlayHost.refreshOpenDrawers()
                tick += 1
            }
        )
    }
}

@Composable
private fun MiniDrawerPreview(
    pills: List<OverlayHost.DrawerPreviewPill>,
    onMove: (String, String) -> Unit
) {
    val context = LocalContext.current
    val bounds = remember { mutableStateMapOf<String, Rect>() }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var hoverId by remember { mutableStateOf<String?>(null) }
    var dragPoint by remember { mutableStateOf(Offset.Zero) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xF21C1C1E), RoundedCornerShape(28.dp))
            .padding(12.dp)
    ) {
        Text(
            text = if (pills.isEmpty()) "No pills on this drawer" else "Live drawer preview",
            color = Color.White,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp)
        )
        pills.chunked(4).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { pill ->
                    MiniPill(
                        pill = pill,
                        dragging = draggingId == pill.id,
                        hovered = hoverId == pill.id && draggingId != pill.id,
                        modifier = Modifier
                            .weight(1f)
                            .padding(4.dp)
                            .onGloballyPositioned { bounds[pill.id] = it.boundsInRoot() }
                            .pointerInput(pill.id, pills.map { it.id }) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { offset ->
                                        draggingId = pill.id
                                        hoverId = pill.id
                                        dragPoint = (bounds[pill.id]?.topLeft ?: Offset.Zero) + offset
                                        DrawerEdgeHaptics.rumble(context)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val origin = bounds[pill.id]?.topLeft ?: Offset.Zero
                                        dragPoint = origin + change.position
                                        hoverId = bounds.entries.firstOrNull { it.value.contains(dragPoint) }?.key
                                    },
                                    onDragEnd = {
                                        val from = draggingId
                                        val to = hoverId
                                        draggingId = null
                                        hoverId = null
                                        if (!from.isNullOrBlank() && !to.isNullOrBlank() && from != to) {
                                            onMove(from, to)
                                        }
                                    },
                                    onDragCancel = {
                                        draggingId = null
                                        hoverId = null
                                    }
                                )
                            }
                    )
                }
                repeat(4 - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MiniPill(
    pill: OverlayHost.DrawerPreviewPill,
    dragging: Boolean,
    hovered: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(72.dp)
            .background(
                when {
                    dragging -> Color(0xFF3A3A3C)
                    hovered -> Color(0xFF48484A)
                    else -> Color(0xFF2C2C2E)
                },
                RoundedCornerShape(16.dp)
            )
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (pill.iconRes != 0) {
            Image(
                painter = painterResource(pill.iconRes),
                contentDescription = pill.label,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(pill.glyph, color = Color.White, fontSize = 18.sp)
        }
        Text(
            text = pill.label,
            color = Color(0xFFE5E5EA),
            fontSize = 10.sp,
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}
