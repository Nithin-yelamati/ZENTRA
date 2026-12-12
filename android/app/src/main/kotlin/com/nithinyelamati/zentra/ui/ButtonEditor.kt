package com.nithinyelamati.zentra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nithinyelamati.zentra.data.Accent
import com.nithinyelamati.zentra.data.CustomButton
import com.nithinyelamati.zentra.protocol.PcConfig

private data class ActionOption(val action: String, val label: String, val group: String)

private fun options(config: PcConfig?): List<ActionOption> = buildList {
    add(ActionOption("media:play_pause", "Play / pause", "Media"))
    add(ActionOption("media:next", "Next track", "Media"))
    add(ActionOption("media:previous", "Previous track", "Media"))
    add(ActionOption("media:stop", "Stop", "Media"))
    add(ActionOption("volume:up", "Volume up", "Volume"))
    add(ActionOption("volume:down", "Volume down", "Volume"))
    add(ActionOption("mute:toggle", "Mute / unmute", "Volume"))
    config?.apps?.forEach { add(ActionOption("app:${it.id}", "Open ${it.name}", "Apps approved on your PC")) }
    config?.macros?.forEach { add(ActionOption("macro:${it.id}", "Run ${it.name}", "Macros from your PC")) }
}

@Composable
fun ButtonEditor(
    initial: CustomButton,
    isNew: Boolean,
    config: PcConfig?,
    onSave: (CustomButton) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var label by remember { mutableStateOf(initial.label) }
    var accent by remember { mutableStateOf(initial.accent) }
    var action by remember { mutableStateOf(initial.action) }
    val opts = options(config)
    // Keep a saved action visible even if the PC isn't connected right now.
    val all = if (opts.none { it.action == action }) opts + ActionOption(action, action.substringAfter(':'), "Saved") else opts
    val suggested = all.firstOrNull { it.action == action }?.label ?: ""

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add a button" else "Edit button") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = label, onValueChange = { label = it.take(24) }, singleLine = true,
                    label = { Text("Label") }, placeholder = { Text(suggested) }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(14.dp))
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Accent.entries.forEach { a ->
                        val selected = a == accent
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).background(a.color())
                                .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .clickable(role = Role.RadioButton) { accent = a },
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("When tapped", style = MaterialTheme.typography.labelLarge)
                var lastGroup = ""
                all.forEach { o ->
                    if (o.group != lastGroup) {
                        lastGroup = o.group
                        Text(o.group, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = action == o.action, role = Role.RadioButton) { action = o.action },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = action == o.action, onClick = null)
                        Text(o.label, modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp))
                    }
                }
                if (config == null) {
                    Text("Connect to your PC to choose approved apps and macros.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(initial.copy(label = label.trim().ifEmpty { suggested.take(24) }, accent = accent, action = action)) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
