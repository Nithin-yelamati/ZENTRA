package com.nithinyelamati.zentra.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nithinyelamati.zentra.BuildConfig
import com.nithinyelamati.zentra.MainViewModel
import com.nithinyelamati.zentra.Screen
import com.nithinyelamati.zentra.data.ThemePref

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var confirmForget by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = { vm.go(Screen.DASHBOARD) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val w = Modifier.widthIn(max = 600.dp).fillMaxWidth()
            ZCard(w) {
                Column(Modifier.padding(16.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(ThemePref.LIGHT to "Light", ThemePref.DARK to "Dark", ThemePref.SYSTEM to "System").forEach { (t, label) ->
                            FilterChip(selected = settings.theme == t, onClick = { vm.setTheme(t) }, label = { Text(label) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Desk panel mode", style = MaterialTheme.typography.bodyLarge)
                            Text("Landscape and full screen, for a phone lying sideways on your desk.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.deskMode, onCheckedChange = vm::setDeskMode)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Keep screen on while connected", style = MaterialTheme.typography.bodyLarge)
                            Text("Useful when the phone sits on your desk as a panel.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = settings.keepScreenOn, onCheckedChange = vm::setKeepScreenOn)
                    }
                }
            }
            ZCard(w) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Your PC", style = MaterialTheme.typography.titleMedium)
                    val pc = settings.pc
                    if (pc == null) {
                        Text("No PC paired.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Info("Name", pc.name)
                        Info("Address", "${pc.host}:${pc.port}")
                        Info("PC ID", pc.fingerprint.take(16))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.go(Screen.CONNECT) }) { Text(if (pc == null) "Pair a PC" else "Pair a different PC") }
                        if (pc != null) TextButton(onClick = { confirmForget = true }) { Text("Forget this PC", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
            ZCard(w) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("This phone", style = MaterialTheme.typography.titleMedium)
                    Info("Phone ID", vm.phoneId)
                    Text("Matches the ID shown for this phone in ZENTRA on your PC. Its key is stored in Android's secure keystore.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text("ZENTRA ${BuildConfig.VERSION_NAME}, open source under the MIT licence", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (confirmForget) {
        AlertDialog(
            onDismissRequest = { confirmForget = false },
            title = { Text("Forget this PC?") },
            text = { Text("This phone stops connecting to it. To revoke the phone on the PC as well, remove it under Phones in ZENTRA on the PC.") },
            confirmButton = { TextButton(onClick = { confirmForget = false; vm.forgetPc() }) { Text("Forget", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(min = 90.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
