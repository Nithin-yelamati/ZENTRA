package com.nithinyelamati.zentra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nithinyelamati.zentra.MainViewModel
import com.nithinyelamati.zentra.Screen
import com.nithinyelamati.zentra.data.CustomButton
import com.nithinyelamati.zentra.data.Widget
import com.nithinyelamati.zentra.protocol.LinkState
import com.nithinyelamati.zentra.protocol.NamedItem
import com.nithinyelamati.zentra.protocol.PcCommand
import com.nithinyelamati.zentra.protocol.PcConfig
import com.nithinyelamati.zentra.protocol.PcMetrics

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val state by vm.state.collectAsStateWithLifecycle()
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var editButton by remember { mutableStateOf<CustomButton?>(null) }
    val connected = state is LinkState.Connected
    val live = if (connected) metrics else null

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(config?.pcName ?: settings.pc?.name ?: "Your PC", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        StatusPill(state)
                    }
                },
                actions = {
                    IconButton(onClick = { editing = !editing }) {
                        Icon(if (editing) Icons.Rounded.Check else Icons.Rounded.Edit, contentDescription = if (editing) "Done editing" else "Edit dashboard")
                    }
                    IconButton(onClick = { vm.go(Screen.SETTINGS) }) { Icon(Icons.Rounded.Settings, contentDescription = "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackHost(snackbar) },
    ) { pad ->
        val visible = settings.layout.filter { it.visible }.map { it.widget }
        val hidden = settings.layout.filterNot { it.visible }.map { it.widget }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!connected) item(span = { GridItemSpan(maxLineSpan) }) { ConnectionBanner(state, vm) }
            if (editing) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Reorder or hide widgets. Your layout is saved on this phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(visible, key = { it.name }, span = { w -> GridItemSpan(if (w.wide) maxLineSpan else 1) }) { w ->
                Column {
                    if (editing) EditBar(w, onUp = { vm.moveWidget(w, -1) }, onDown = { vm.moveWidget(w, 1) }, onHide = { vm.setWidgetVisible(w, false) })
                    WidgetContent(w, live, config, settings.buttons, connected, vm, editing, onEditButton = { editButton = it })
                }
            }
            if (editing && hidden.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    hidden.forEach { w ->
                        AssistChip(onClick = { vm.setWidgetVisible(w, true) }, label = { Text("Show ${w.title}") }, leadingIcon = { Icon(Icons.Rounded.Visibility, null, Modifier.size(18.dp)) })
                    }
                }
            }
        }
    }
    editButton?.let { b ->
        ButtonEditor(
            initial = b,
            isNew = settings.buttons.none { it.id == b.id },
            config = config,
            onSave = { vm.saveButton(it); editButton = null },
            onDelete = { vm.deleteButton(b.id); editButton = null },
            onDismiss = { editButton = null },
        )
    }
}

@Composable
private fun ConnectionBanner(state: LinkState, vm: MainViewModel) {
    ZCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val (title, body) = when (state) {
                    is LinkState.Reconnecting -> "Reconnecting in ${(state.retryInMs + 999) / 1000} s" to state.reason
                    is LinkState.Failed -> "Not connected" to state.message
                    is LinkState.Connecting -> "Connecting to ${state.host}…" to "Make sure ZENTRA is running on the PC."
                    else -> "Offline" to "Tap Connect to reach your PC."
                }
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Stats and controls appear when connected.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state is LinkState.Failed && state.needsPairing) TextButton(onClick = { vm.go(Screen.CONNECT) }) { Text("Pair again") }
            else if (state !is LinkState.Connecting) TextButton(onClick = vm::reconnect) { Text("Connect") }
        }
    }
}

@Composable
private fun EditBar(w: Widget, onUp: () -> Unit, onDown: () -> Unit, onHide: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(w.title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onUp, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowUpward, "Move ${w.title} up", Modifier.size(18.dp)) }
        IconButton(onClick = onDown, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowDownward, "Move ${w.title} down", Modifier.size(18.dp)) }
        IconButton(onClick = onHide, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.VisibilityOff, "Hide ${w.title}", Modifier.size(18.dp)) }
    }
}

@Composable
private fun WidgetContent(
    w: Widget, m: PcMetrics?, config: PcConfig?, buttons: List<CustomButton>, connected: Boolean,
    vm: MainViewModel, editing: Boolean, onEditButton: (CustomButton) -> Unit,
) {
    when (w) {
        Widget.CPU -> StatCard(Icons.Rounded.DeveloperBoard, ZBlue, "CPU", m?.let { "%.0f%%".format(it.cpu) }, null, m?.let { (it.cpu / 100).toFloat() })
        Widget.MEMORY -> StatCard(
            Icons.Rounded.Memory, ZViolet, "Memory", m?.let { "%.0f%%".format(it.ramUsed * 100.0 / it.ramTotal) },
            m?.let { "${bytes(it.ramUsed)} of ${bytes(it.ramTotal)}" }, m?.let { it.ramUsed.toFloat() / it.ramTotal },
        )
        Widget.NETWORK -> StatCard(Icons.Rounded.SwapVert, ZCoral, "Network", m?.let { "${bytes(it.netRx)}/s" }, m?.let { "Up ${bytes(it.netTx)}/s" }, null)
        Widget.STORAGE -> StorageCard(m)
        Widget.VOLUME -> VolumeCard(m, connected, vm)
        Widget.MEDIA -> MediaCard(connected, vm)
        Widget.BUTTONS -> ButtonsCard(buttons, connected, editing, vm, onEditButton)
        Widget.APPS -> ItemsCard("Apps", Icons.Rounded.RocketLaunch, ZTeal, config?.apps, connected,
            "No apps approved yet. On your PC, open ZENTRA, then Apps, then Approve an app.") { vm.send(PcCommand.LaunchApp(it.id)) }
        Widget.MACROS -> ItemsCard("Macros", Icons.Rounded.Bolt, ZViolet, config?.macros, connected,
            "No macros yet. Create them in ZENTRA on your PC, under Macros.") { vm.send(PcCommand.RunMacro(it.id)) }
    }
}

@Composable
private fun CardHeader(icon: ImageVector, tint: Color, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint, 28.dp)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatCard(icon: ImageVector, tint: Color, title: String, value: String?, sub: String?, fraction: Float?) {
    ZCard(Modifier.fillMaxWidth().heightIn(min = 132.dp)) {
        Column(Modifier.padding(14.dp)) {
            CardHeader(icon, tint, title)
            Spacer(Modifier.height(10.dp))
            Text(value ?: "—", style = StatNumber, color = MaterialTheme.colorScheme.onSurface)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (fraction != null) { Spacer(Modifier.height(10.dp)); Meter(fraction, tint) }
        }
    }
}

@Composable
private fun StorageCard(m: PcMetrics?) {
    ZCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardHeader(Icons.Rounded.Storage, ZTeal, "Storage")
            when {
                m == null -> Text("—", style = StatNumber)
                m.disks.isEmpty() -> Text("No drives reported", style = MaterialTheme.typography.bodySmall)
                else -> m.disks.forEach { d ->
                    Column {
                        Row {
                            Text(d.mount, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text("${bytes(d.free)} free of ${bytes(d.total)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(6.dp))
                        Meter(if (d.total > 0) (d.total - d.free).toFloat() / d.total else 0f, ZTeal)
                    }
                }
            }
        }
    }
}

@Composable
private fun VolumeCard(m: PcMetrics?, connected: Boolean, vm: MainViewModel) {
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val volume = m?.volume
    val enabled = connected && volume != null
    ZCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardHeader(if (m?.muted == true) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, ZBlue, "Volume")
                Spacer(Modifier.weight(1f))
                Text(
                    when { volume == null -> "—"; m?.muted == true -> "Muted"; else -> "${(dragging?.toInt() ?: volume)}%" },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (connected && m != null && volume == null) {
                Text("This PC has no audio output device to control.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Slider(
                value = dragging ?: (volume ?: 0).toFloat(),
                onValueChange = { dragging = it },
                onValueChangeFinished = { dragging?.let { vm.setVolume(it.toInt()) }; dragging = null; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                valueRange = 0f..100f,
                enabled = enabled,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalIconButton(onClick = { vm.volumeStep(-5) }, enabled = enabled) { Icon(Icons.AutoMirrored.Rounded.VolumeDown, "Volume down") }
                FilledTonalIconButton(onClick = { vm.volumeStep(5) }, enabled = enabled) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Volume up") }
                FilledTonalIconButton(onClick = vm::toggleMute, enabled = enabled) {
                    Icon(if (m?.muted == true) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, if (m?.muted == true) "Unmute" else "Mute")
                }
            }
        }
    }
}

@Composable
private fun MediaCard(connected: Boolean, vm: MainViewModel) {
    val haptic = LocalHapticFeedback.current
    fun media(a: String) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.send(PcCommand.Media(a)) }
    ZCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            CardHeader(Icons.Rounded.PlayArrow, ZCoral, "Media")
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { media("previous") }, enabled = connected, modifier = Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "Previous track") }
                FilledTonalIconButton(
                    onClick = { media("play_pause") }, enabled = connected, modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = ZCoral, contentColor = Color.White),
                ) {
                    Row { Icon(Icons.Rounded.PlayArrow, "Play or pause", Modifier.size(26.dp)); Icon(Icons.Rounded.Pause, null, Modifier.size(26.dp)) }
                }
                FilledTonalIconButton(onClick = { media("next") }, enabled = connected, modifier = Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, "Next track") }
                FilledTonalIconButton(onClick = { media("stop") }, enabled = connected, modifier = Modifier.size(44.dp)) { Icon(Icons.Rounded.Stop, "Stop") }
            }
        }
    }
}

@Composable
private fun Tile(label: String, color: Color, enabled: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    Column(
        Modifier.widthIn(min = 96.dp, max = 160.dp).clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = if (enabled) 0.14f else 0.06f))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(20.dp)); Spacer(Modifier.height(6.dp)) }
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ButtonsCard(buttons: List<CustomButton>, connected: Boolean, editing: Boolean, vm: MainViewModel, onEdit: (CustomButton) -> Unit) {
    val haptic = LocalHapticFeedback.current
    ZCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            CardHeader(Icons.Rounded.TouchApp, ZBlue, "My buttons")
            Spacer(Modifier.height(10.dp))
            if (buttons.isEmpty()) {
                Text("Add buttons for the things you do most: media keys, volume steps, apps or macros.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                buttons.forEach { b ->
                    Tile(b.label, b.accent.color(), enabled = editing || connected, icon = if (editing) Icons.Rounded.Edit else null) {
                        if (editing) onEdit(b) else { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.runButton(b) }
                    }
                }
                Box(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onEdit(CustomButton(vm.newButtonId(), "", com.nithinyelamati.zentra.data.Accent.BLUE, "media:play_pause")) }
                        .padding(14.dp),
                ) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Add button", style = MaterialTheme.typography.labelLarge) } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemsCard(title: String, icon: ImageVector, tint: Color, items: List<NamedItem>?, connected: Boolean, empty: String, onRun: (NamedItem) -> Unit) {
    val haptic = LocalHapticFeedback.current
    ZCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            CardHeader(icon, tint, title)
            Spacer(Modifier.height(10.dp))
            when {
                items == null -> Text(if (connected) "Loading…" else "Connect to see your PC's ${title.lowercase()}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                items.isEmpty() -> Text(empty, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { item -> Tile(item.name, tint, connected, icon) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onRun(item) } }
                }
            }
        }
    }
}
