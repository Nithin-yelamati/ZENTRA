package com.nithinyelamati.zentra.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nithinyelamati.zentra.MainViewModel
import com.nithinyelamati.zentra.Screen

/** Parses "192.168.1.5" or "192.168.1.5:47800" (IPv6 as "[fe80::1]:47800"). */
private fun parseAddress(input: String): Pair<String, Int>? {
    val s = input.trim()
    if (s.isEmpty()) return null
    val m6 = Regex("^\\[([0-9a-fA-F:.%]+)](?::(\\d{1,5}))?$").find(s)
    if (m6 != null) return m6.groupValues[1] to (m6.groupValues[2].toIntOrNull() ?: 47800)
    val parts = s.split(":")
    if (parts.size > 2) return null
    val host = parts[0].takeIf { Regex("^[A-Za-z0-9.-]{1,253}$").matches(it) } ?: return null
    val port = parts.getOrNull(1)?.let { p -> p.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null } ?: 47800
    return host to port
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val found by vm.found.collectAsStateWithLifecycle()
    val searching by vm.searching.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var address by rememberSaveable { mutableStateOf("") }
    val parsed = parseAddress(address)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Row(verticalAlignment = Alignment.CenterVertically) { Mark(22.dp); Spacer(Modifier.width(10.dp)); Text("ZENTRA") } },
                navigationIcon = {
                    if (settings.pc != null) IconButton(onClick = { vm.go(Screen.DASHBOARD) }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to dashboard")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                    Text("Connect to your PC", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Open ZENTRA on your Windows PC and choose Pair a phone. Keep both devices on the same Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PCs on this network", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (searching) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                }
            }
            if (found.isEmpty()) {
                item {
                    ZCard(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconTile(Icons.Rounded.Wifi, ZBlue)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                if (searching) "Looking for PCs running ZENTRA…" else "Network search isn't running. Enter the PC's address below.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(found, key = { it.serviceName }) { pc ->
                ZCard(Modifier.widthIn(max = 560.dp).fillMaxWidth().clickable { vm.pair(pc.host, pc.port) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.Computer, ZViolet, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pc.name, style = MaterialTheme.typography.titleMedium)
                            Text("${pc.host}:${pc.port}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(onClick = { vm.pair(pc.host, pc.port) }) { Text("Pair") }
                    }
                }
            }
            item {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 12.dp)) {
                    Text("Or enter the address", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "The PC shows it in the Pair a phone window, for example 192.168.1.20:47800.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it.take(80) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            placeholder = { Text("192.168.1.20:47800") },
                            isError = address.isNotBlank() && parsed == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = { parsed?.let { vm.pair(it.first, it.second) } }),
                        )
                        Spacer(Modifier.width(10.dp))
                        Button(onClick = { parsed?.let { vm.pair(it.first, it.second) } }, enabled = parsed != null) { Text("Connect") }
                    }
                }
            }
        }
    }
}
