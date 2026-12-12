package com.nithinyelamati.zentra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.rounded.MusicNote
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
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nithinyelamati.zentra.MainViewModel
import com.nithinyelamati.zentra.Screen
import com.nithinyelamati.zentra.data.Accent
import com.nithinyelamati.zentra.data.CustomButton
import com.nithinyelamati.zentra.data.Settings
import com.nithinyelamati.zentra.data.Widget
import com.nithinyelamati.zentra.data.WidgetGroup
import com.nithinyelamati.zentra.protocol.LinkState
import com.nithinyelamati.zentra.protocol.NamedItem
import com.nithinyelamati.zentra.protocol.PcCommand
import com.nithinyelamati.zentra.protocol.PcConfig
import com.nithinyelamati.zentra.protocol.PcMetrics
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/** Everything the dashboard shows. Built from live state in the app, from fixtures in tests. */
data class DashboardUi(
    val state: LinkState,
    val metrics: PcMetrics?,
    val config: PcConfig?,
    val settings: Settings,
    val cpuHistory: List<Float>,
    val netHistory: List<Pair<Long, Long>>,
)

class DashboardActions(
    val onSettings: () -> Unit = {},
    val onReconnect: () -> Unit = {},
    val onPairAgain: () -> Unit = {},
    val onMedia: (String) -> Unit = {},
    val onSetVolume: (Int) -> Unit = {},
    val onVolumeStep: (Int) -> Unit = {},
    val onToggleMute: () -> Unit = {},
    val onLaunchApp: (String) -> Unit = {},
    val onRunMacro: (String) -> Unit = {},
    val onButton: (CustomButton) -> Unit = {},
    val onMoveWidget: (Widget, Int) -> Unit = { _, _ -> },
    val onSetWidgetVisible: (Widget, Boolean) -> Unit = { _, _ -> },
    val onSaveButton: (CustomButton) -> Unit = {},
    val onDeleteButton: (String) -> Unit = {},
    val newButtonId: () -> String = { "new" },
)

@Composable
fun DashboardScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val state by vm.state.collectAsStateWithLifecycle()
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val cpu by vm.cpuHistory.collectAsStateWithLifecycle()
    val net by vm.netHistory.collectAsStateWithLifecycle()
    val actions = remember(vm) {
        DashboardActions(
            onSettings = { vm.go(Screen.SETTINGS) },
            onReconnect = { vm.reconnect() },
            onPairAgain = { vm.go(Screen.CONNECT) },
            onMedia = { vm.send(PcCommand.Media(it)) },
            onSetVolume = { vm.setVolume(it) },
            onVolumeStep = { vm.volumeStep(it) },
            onToggleMute = { vm.toggleMute() },
            onLaunchApp = { vm.send(PcCommand.LaunchApp(it)) },
            onRunMacro = { vm.send(PcCommand.RunMacro(it)) },
            onButton = { vm.runButton(it) },
            onMoveWidget = { w, d -> vm.moveWidget(w, d) },
            onSetWidgetVisible = { w, v -> vm.setWidgetVisible(w, v) },
            onSaveButton = { vm.saveButton(it) },
            onDeleteButton = { vm.deleteButton(it) },
            newButtonId = { vm.newButtonId() },
        )
    }
    Scaffold(snackbarHost = { SnackHost(snackbar) }, containerColor = MaterialTheme.colorScheme.background) { pad ->
        DashboardContent(DashboardUi(state, metrics, config, settings, cpu, net), actions, Modifier.padding(pad))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardContent(ui: DashboardUi, actions: DashboardActions, modifier: Modifier = Modifier) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var editButton by remember { mutableStateOf<CustomButton?>(null) }
    val connected = ui.state is LinkState.Connected
    val live = if (connected) ui.metrics else null
    val visible = ui.settings.layout.filter { it.visible }.map { it.widget }
    val hidden = ui.settings.layout.filterNot { it.visible }.map { it.widget }

    val tile: @Composable (Widget, Modifier) -> Unit = { w, m ->
        Column(m) {
            if (editing) EditBar(w, onUp = { actions.onMoveWidget(w, -1) }, onDown = { actions.onMoveWidget(w, 1) }, onHide = { actions.onSetWidgetVisible(w, false) })
            WidgetTile(w, ui, live, connected, editing, actions, Modifier.weight(1f, fill = true)) { editButton = it }
        }
    }

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight && maxWidth >= 600.dp
        Column(Modifier.fillMaxSize()) {
            Header(ui, editing, landscape, onEdit = { editing = !editing }, onSettings = actions.onSettings)
            if (!connected) ConnectionBanner(ui.state, actions)
            if (editing) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text("Reorder or hide widgets. Your layout is saved on this phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (hidden.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        hidden.forEach { w ->
                            AssistChip(onClick = { actions.onSetWidgetVisible(w, true) }, label = { Text("Show ${w.title}") }, leadingIcon = { Icon(Icons.Rounded.Visibility, null, Modifier.size(18.dp)) })
                        }
                    }
                }
            }
            if (landscape) LandscapeBody(visible, editing, tile) else PortraitBody(visible, editing, tile)
        }
    }
    }

    editButton?.let { b ->
        ButtonEditor(
            initial = b,
            isNew = ui.settings.buttons.none { it.id == b.id },
            config = ui.config,
            onSave = { actions.onSaveButton(it); editButton = null },
            onDelete = { actions.onDeleteButton(b.id); editButton = null },
            onDismiss = { editButton = null },
        )
    }
}

private val EDIT_BAR = 36.dp

/** Landscape desk panel: stats on the left in an even grid that fills the height, controls on the right. */
@Composable
private fun LandscapeBody(visible: List<Widget>, editing: Boolean, tile: @Composable (Widget, Modifier) -> Unit) {
    val stats = visible.filter { it.group == WidgetGroup.STATS }
    val controls = visible.filter { it.group == WidgetGroup.CONTROLS }
    Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 12.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (stats.isNotEmpty()) {
            BoxWithConstraints(Modifier.weight(if (controls.isEmpty()) 1f else 0.56f).fillMaxHeight()) {
                val rows = (stats.size + 1) / 2
                val gap = 12.dp
                val tileH = ((maxHeight - gap * (rows - 1)) / rows).coerceAtLeast(150.dp)
                LazyVerticalGrid(GridCells.Fixed(2), verticalArrangement = Arrangement.spacedBy(gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    items(stats, key = { it.name }, span = { w ->
                        // An odd last stat spans the full width instead of leaving a hole.
                        GridItemSpan(if (stats.size % 2 == 1 && w == stats.last()) 2 else 1)
                    }) { w -> tile(w, Modifier.height(tileH)) }
                }
            }
        }
        if (controls.isNotEmpty()) {
            LazyColumn(Modifier.weight(if (stats.isEmpty()) 1f else 0.44f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(controls, key = { it.name }) { w -> tile(w, Modifier.height(controlHeight(w, compact = true) + if (editing) EDIT_BAR else 0.dp)) }
            }
        }
    }
}

/** Compact (landscape) media and volume drop their headers so the decks fit on screen too. */
private fun controlHeight(w: Widget, compact: Boolean = false): Dp = when (w) {
    Widget.MEDIA -> if (compact) 84.dp else 128.dp
    Widget.VOLUME -> if (compact) 68.dp else 108.dp
    else -> 136.dp
}

private val COMPACT_BELOW = 100.dp

/** Portrait: CPU and memory side by side, everything else full width, scrolling. */
@Composable
private fun PortraitBody(visible: List<Widget>, editing: Boolean, tile: @Composable (Widget, Modifier) -> Unit) {
    LazyVerticalGrid(
        GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(visible, key = { it.name }, span = { w -> GridItemSpan(if (w == Widget.CPU || w == Widget.MEMORY) 1 else 2) }) { w ->
            val h = when (w) {
                Widget.CPU, Widget.MEMORY -> 190.dp
                Widget.NETWORK -> 170.dp
                Widget.STORAGE -> 200.dp
                else -> controlHeight(w)
            }
            tile(w, Modifier.height(h + if (editing) EDIT_BAR else 0.dp))
        }
    }
}

@Composable
private fun Header(ui: DashboardUi, editing: Boolean, landscape: Boolean, onEdit: () -> Unit, onSettings: () -> Unit) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(15_000) } }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = if (landscape) 8.dp else 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(24.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ui.config?.pcName ?: ui.settings.pc?.name ?: "Your PC",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            StatusPill(ui.state)
        }
        Text(
            DateFormat.getTimeInstance(DateFormat.SHORT).format(now),
            style = (if (landscape) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall).copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        IconButton(onClick = onEdit) { Icon(if (editing) Icons.Rounded.Check else Icons.Rounded.Edit, if (editing) "Done editing" else "Edit dashboard") }
        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
    }
}

@Composable
private fun ConnectionBanner(state: LinkState, actions: DashboardActions) {
    val (title, body) = when (state) {
        is LinkState.Reconnecting -> "Reconnecting in ${(state.retryInMs + 999) / 1000} s" to state.reason
        is LinkState.Failed -> "Not connected" to state.message
        is LinkState.Connecting -> "Connecting to ${state.host}…" to "Make sure ZENTRA is running on the PC."
        else -> "Offline" to "Tap Connect to reach your PC."
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp))
            .background(ZWarn.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Warning, null, tint = ZWarn, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (state is LinkState.Failed && state.needsPairing) TextButton(onClick = actions.onPairAgain) { Text("Pair again") }
        else if (state !is LinkState.Connecting) TextButton(onClick = actions.onReconnect) { Text("Connect") }
    }
}

@Composable
private fun EditBar(w: Widget, onUp: () -> Unit, onDown: () -> Unit, onHide: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(EDIT_BAR), verticalAlignment = Alignment.CenterVertically) {
        Text(w.title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onUp, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowUpward, "Move ${w.title} up", Modifier.size(18.dp)) }
        IconButton(onClick = onDown, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.ArrowDownward, "Move ${w.title} down", Modifier.size(18.dp)) }
        IconButton(onClick = onHide, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.VisibilityOff, "Hide ${w.title}", Modifier.size(18.dp)) }
    }
}

@Composable
private fun WidgetTile(
    w: Widget, ui: DashboardUi, m: PcMetrics?, connected: Boolean, editing: Boolean,
    actions: DashboardActions, modifier: Modifier, onEditButton: (CustomButton) -> Unit,
) {
    when (w) {
        Widget.CPU -> CpuTile(m, ui.cpuHistory, modifier)
        Widget.MEMORY -> MemoryTile(m, modifier)
        Widget.NETWORK -> NetworkTile(m, ui.netHistory, modifier)
        Widget.STORAGE -> StorageTile(m, modifier)
        Widget.MEDIA -> MediaTile(connected, actions, modifier)
        Widget.VOLUME -> VolumeTile(m, connected, actions, modifier)
        Widget.BUTTONS -> ButtonsDeck(ui.settings.buttons, connected, editing, actions, modifier, onEditButton)
        Widget.APPS -> ItemsDeck("Apps", Icons.Rounded.RocketLaunch, ZTeal, ui.config?.apps, connected, modifier,
            "No apps approved yet. On your PC: ZENTRA → Apps → Approve an app.") { actions.onLaunchApp(it.id) }
        Widget.MACROS -> ItemsDeck("Macros", Icons.Rounded.Bolt, ZViolet, ui.config?.macros, connected, modifier,
            "No macros yet. Create them in ZENTRA on your PC, under Macros.") { actions.onRunMacro(it.id) }
    }
}

@Composable
private fun TileHeader(icon: ImageVector, tint: Color, title: String, trailing: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, tint, 26.dp)
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun GaugeTile(
    icon: ImageVector, tint: Color, title: String, fraction: Float?, value: String, caption: String?,
    modifier: Modifier, footer: @Composable () -> Unit = {},
) {
    ZCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            TileHeader(icon, tint, title)
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val size = min(maxWidth, maxHeight).coerceAtMost(132.dp)
                RingGauge(fraction, tint, size) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(value, style = StatNumber.copy(fontSize = (size.value * 0.24f).sp), color = MaterialTheme.colorScheme.onSurface)
                        if (caption != null) Text(caption, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
            }
            footer()
        }
    }
}

@Composable
private fun CpuTile(m: PcMetrics?, history: List<Float>, modifier: Modifier) {
    GaugeTile(Icons.Rounded.DeveloperBoard, ZBlue, "CPU", m?.let { (it.cpu / 100).toFloat() }, m?.let { "%.0f%%".format(it.cpu) } ?: "—", null, modifier) {
        Sparkline(listOf(history to ZBlue), Modifier.fillMaxWidth().height(22.dp), minMax = 100f)
    }
}

@Composable
private fun MemoryTile(m: PcMetrics?, modifier: Modifier) {
    val f = m?.let { it.ramUsed.toFloat() / it.ramTotal }
    GaugeTile(Icons.Rounded.Memory, ZViolet, "Memory", f, f?.let { "%.0f%%".format(it * 100) } ?: "—", null, modifier) {
        Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
            Text(m?.let { "${bytes(it.ramUsed)} of ${bytes(it.ramTotal)}" } ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun NetworkTile(m: PcMetrics?, history: List<Pair<Long, Long>>, modifier: Modifier) {
    ZCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            TileHeader(Icons.Rounded.SwapVert, ZCoral, "Network")
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("Down", style = MaterialTheme.typography.labelSmall, color = ZCoral)
                    Text(m?.let { "${bytes(it.netRx)}/s" } ?: "—", style = StatNumber.copy(fontSize = 22.sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
                Column(Modifier.weight(1f)) {
                    Text("Up", style = MaterialTheme.typography.labelSmall, color = ZTeal)
                    Text(m?.let { "${bytes(it.netTx)}/s" } ?: "—", style = StatNumber.copy(fontSize = 22.sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
            }
            Spacer(Modifier.height(8.dp))
            Sparkline(
                listOf(history.map { it.first.toFloat() } to ZCoral, history.map { it.second.toFloat() } to ZTeal),
                Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}

private fun storageColor(used: Float): Color = when {
    used >= 0.95f -> ZBad
    used >= 0.85f -> ZWarn
    else -> ZTeal
}

@Composable
private fun StorageTile(m: PcMetrics?, modifier: Modifier) {
    val disks = m?.disks?.sortedBy { it.mount } ?: emptyList()
    val low = disks.filter { it.total > 0 && (it.total - it.free).toFloat() / it.total >= 0.95f }
    ZCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            TileHeader(Icons.Rounded.Storage, ZTeal, "Storage") {
                if (low.isNotEmpty()) Row(
                    Modifier.clip(CircleShape).background(ZBad.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Warning, null, tint = ZBad, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${low.joinToString { it.mount }} almost full", style = MaterialTheme.typography.labelSmall, color = ZBad)
                }
            }
            Spacer(Modifier.height(6.dp))
            when {
                m == null -> Text("—", style = StatNumber)
                disks.isEmpty() -> Text("No drives reported", style = MaterialTheme.typography.bodySmall)
                else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    disks.forEach { d ->
                        val used = if (d.total > 0) (d.total - d.free).toFloat() / d.total else 0f
                        val c = storageColor(used)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.mount, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(30.dp))
                            Meter(used, c, Modifier.weight(1f))
                            Text(
                                "${bytes(d.free)} free",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (used >= 0.85f) c else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.End, maxLines = 1,
                                modifier = Modifier.width(84.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaTile(connected: Boolean, actions: DashboardActions, modifier: Modifier) {
    val haptic = LocalHapticFeedback.current
    fun media(a: String) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        actions.onMedia(a)
    }
    ZCard(modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < COMPACT_BELOW
        Column(Modifier.fillMaxSize().padding(if (compact) 8.dp else 14.dp)) {
            if (!compact) TileHeader(Icons.Rounded.MusicNote, ZCoral, "Media")
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { media("stop") }, enabled = connected, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.Stop, "Stop", Modifier.size(20.dp)) }
                FilledTonalIconButton(onClick = { media("previous") }, enabled = connected, modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.SkipPrevious, "Previous track") }
                FilledTonalIconButton(
                    onClick = { media("play_pause") }, enabled = connected, modifier = Modifier.size(if (compact) 64.dp else 68.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = ZCoral, contentColor = Color.White),
                ) {
                    Row { Icon(Icons.Rounded.PlayArrow, "Play or pause", Modifier.size(24.dp)); Icon(Icons.Rounded.Pause, null, Modifier.size(24.dp)) }
                }
                FilledTonalIconButton(onClick = { media("next") }, enabled = connected, modifier = Modifier.size(52.dp)) { Icon(Icons.Rounded.SkipNext, "Next track") }
                Spacer(Modifier.size(40.dp))
            }
        }
        }
    }
}

@Composable
private fun VolumeTile(m: PcMetrics?, connected: Boolean, actions: DashboardActions, modifier: Modifier) {
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val volume = m?.volume
    val muted = m?.muted == true
    val enabled = connected && volume != null
    val label = when {
        volume == null -> if (connected && m != null) "No audio device" else "—"
        muted -> "Muted"
        else -> "${dragging?.toInt() ?: volume}%"
    }
    ZCard(modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxHeight < COMPACT_BELOW
        Column(Modifier.fillMaxSize().padding(start = if (compact) 6.dp else 14.dp, end = 6.dp, top = if (compact) 0.dp else 14.dp, bottom = if (compact) 0.dp else 4.dp)) {
            if (!compact) Box(Modifier.padding(end = 8.dp)) {
                TileHeader(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, ZBlue, "Volume") {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (muted) ZBad else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = actions.onToggleMute, enabled = enabled) {
                    Icon(
                        if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeDown,
                        if (muted) "Unmute" else "Mute",
                        tint = if (muted) ZBad else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = dragging ?: (volume ?: 0).toFloat(),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { actions.onSetVolume(it.toInt()) }
                        dragging = null
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    valueRange = 0f..100f,
                    enabled = enabled,
                    colors = SliderDefaults.colors(thumbColor = ZBlue, activeTrackColor = ZBlue),
                    modifier = Modifier.weight(1f),
                )
                if (compact) Text(
                    label, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    color = if (muted) ZBad else MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End, maxLines = 1,
                    modifier = Modifier.width(if (volume == null) 96.dp else 44.dp),
                )
                IconButton(onClick = { actions.onVolumeStep(-5) }, enabled = enabled) { Text("−", fontSize = 22.sp, fontWeight = FontWeight.SemiBold) }
                IconButton(onClick = { actions.onVolumeStep(5) }, enabled = enabled) { Text("+", fontSize = 22.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        }
    }
}

/** A square, coloured tap target used by the button, app and macro decks. */
@Composable
private fun DeckTile(label: String, color: Color, icon: ImageVector, enabled: Boolean, badge: ImageVector? = null, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 92.dp, height = 84.dp).clip(RoundedCornerShape(16.dp))
            .background(color.copy(alpha = if (enabled) 0.16f else 0.07f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(10.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Icon(icon, null, tint = if (enabled) color else color.copy(alpha = 0.5f), modifier = Modifier.size(22.dp))
            Spacer(Modifier.weight(1f))
            Text(
                label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (badge != null) Icon(badge, null, Modifier.size(14.dp).align(Alignment.TopEnd), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun iconFor(action: String): ImageVector = when {
    action == "media:play_pause" -> Icons.Rounded.PlayArrow
    action == "media:next" -> Icons.Rounded.SkipNext
    action == "media:previous" -> Icons.Rounded.SkipPrevious
    action == "media:stop" -> Icons.Rounded.Stop
    action == "volume:up" -> Icons.AutoMirrored.Rounded.VolumeUp
    action == "volume:down" -> Icons.AutoMirrored.Rounded.VolumeDown
    action == "mute:toggle" -> Icons.AutoMirrored.Rounded.VolumeOff
    action.startsWith("app:") -> Icons.Rounded.RocketLaunch
    action.startsWith("macro:") -> Icons.Rounded.Bolt
    else -> Icons.Rounded.TouchApp
}

@Composable
private fun DeckCard(title: String, icon: ImageVector, tint: Color, modifier: Modifier, content: @Composable () -> Unit) {
    ZCard(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxSize().padding(start = 14.dp, top = 12.dp, bottom = 12.dp)) {
            Box(Modifier.padding(end = 14.dp)) { TileHeader(icon, tint, title) }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun ButtonsDeck(
    buttons: List<CustomButton>, connected: Boolean, editing: Boolean, actions: DashboardActions,
    modifier: Modifier, onEdit: (CustomButton) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    DeckCard("My buttons", Icons.Rounded.TouchApp, ZBlue, modifier) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(end = 14.dp)) {
            items(buttons, key = { it.id }) { b ->
                DeckTile(b.label, b.accent.color(), iconFor(b.action), enabled = editing || connected, badge = if (editing) Icons.Rounded.Edit else null) {
                    if (editing) onEdit(b) else {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        actions.onButton(b)
                    }
                }
            }
            item {
                Box(
                    Modifier.size(width = 92.dp, height = 84.dp).clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onEdit(CustomButton(actions.newButtonId(), "", Accent.BLUE, "media:play_pause")) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Add, null)
                        Text("Add", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemsDeck(
    title: String, icon: ImageVector, tint: Color, items: List<NamedItem>?, connected: Boolean,
    modifier: Modifier, empty: String, onRun: (NamedItem) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    DeckCard(title, icon, tint, modifier) {
        when {
            items == null -> Text(
                if (connected) "Loading…" else "Connect to see your PC's ${title.lowercase()}.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 14.dp),
            )
            items.isEmpty() -> Text(empty, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 14.dp))
            else -> Row(Modifier.horizontalScroll(rememberScrollState()).padding(end = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { item ->
                    DeckTile(item.name, tint, icon, connected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRun(item)
                    }
                }
            }
        }
    }
}
