package com.nithinyelamati.zentra.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nithinyelamati.zentra.MainViewModel
import com.nithinyelamati.zentra.Screen
import com.nithinyelamati.zentra.protocol.LinkState
import kotlinx.coroutines.delay

@Composable
fun ZentraRoot(vm: MainViewModel) {
    val screen by vm.screen.collectAsStateWithLifecycle()
    val pairing by vm.pairing.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    BackHandler(enabled = screen == Screen.SETTINGS || (screen == Screen.CONNECT && settings.pc != null)) {
        vm.go(Screen.DASHBOARD)
    }

    when (screen) {
        Screen.CONNECT -> ConnectScreen(vm, snackbar)
        Screen.DASHBOARD -> DashboardScreen(vm, snackbar)
        Screen.SETTINGS -> SettingsScreen(vm)
    }
    if (pairing) PairingDialog(state, onConfirm = vm::confirmPairing, onClose = vm::closePairing)
}

@Composable
fun SnackHost(state: SnackbarHostState) = SnackbarHost(state)

@Composable
private fun PairingDialog(state: LinkState, onConfirm: (Boolean) -> Unit, onClose: () -> Unit) {
    // The confirm button arms after 2 s so the code is actually compared, not tapped through.
    var armed by remember(state is LinkState.Pairing && state.code != null) { mutableStateOf(false) }
    LaunchedEffect(state is LinkState.Pairing && state.code != null) {
        if (state is LinkState.Pairing && state.code != null) { delay(2000); armed = true }
    }
    if (state is LinkState.Connected) {
        LaunchedEffect(Unit) { delay(1200); onClose() }
    }
    AlertDialog(
        onDismissRequest = {},
        title = {
            Text(
                when (state) {
                    is LinkState.Pairing -> if (state.code != null) "Compare the code" else "Securing the connection"
                    is LinkState.Connected -> "Paired"
                    is LinkState.Failed -> "Pairing didn't finish"
                    else -> "Connecting to your PC"
                },
            )
        },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                when (state) {
                    is LinkState.Pairing -> {
                        val code = state.code
                        if (code != null) {
                        Text("Your PC (${state.pcName}) shows a code too. Pair only if both match.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(18.dp))
                        Text(
                            "${code.take(3)} ${code.drop(3)}",
                            fontSize = 42.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 6.sp,
                            color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        if (state.confirmed) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Waiting for you to confirm on the PC…", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                Icon(Icons.Rounded.GppMaybe, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(6.dp))
                                Text("Different codes mean something is interfering. Cancel.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        } else Progress("Setting up encryption…")
                    }
                    is LinkState.Connected -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = ZOk)
                        Spacer(Modifier.width(8.dp))
                        Text("Your phone now controls ${state.pcName}.")
                    }
                    is LinkState.Failed -> Text(state.message)
                    is LinkState.Connecting -> Progress("Reaching ${state.host}…")
                    else -> Progress("Connecting…")
                }
            }
        },
        confirmButton = {
            when {
                state is LinkState.Pairing && state.code != null && !state.confirmed ->
                    Button(onClick = { onConfirm(true) }, enabled = armed) { Text("Codes match") }
                state is LinkState.Connected -> Button(onClick = onClose) { Text("Done") }
                else -> {}
            }
        },
        dismissButton = {
            if (state !is LinkState.Connected) TextButton(onClick = onClose) { Text(if (state is LinkState.Failed) "Close" else "Cancel") }
        },
    )
}

@Composable
private fun Progress(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(text)
    }
}
