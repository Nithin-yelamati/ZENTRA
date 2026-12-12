package com.nithinyelamati.zentra

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nithinyelamati.zentra.data.Accent
import com.nithinyelamati.zentra.data.CustomButton
import com.nithinyelamati.zentra.data.ThemePref
import com.nithinyelamati.zentra.data.Widget
import com.nithinyelamati.zentra.protocol.CommandResult
import com.nithinyelamati.zentra.protocol.LinkState
import com.nithinyelamati.zentra.protocol.PcCommand
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

enum class Screen { CONNECT, DASHBOARD, SETTINGS }

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val graph = (app as ZentraApp).graph
    private val link = graph.link
    private val prefs = graph.prefs
    private val discovery = graph.discovery

    val state = link.state
    val metrics = link.metrics
    val config = link.config
    val settings = prefs.settings
    val found = discovery.pcs
    val searching = discovery.searching
    val phoneId = link.ownFingerprint.take(16)

    private val _screen = MutableStateFlow(if (prefs.settings.value.pc == null) Screen.CONNECT else Screen.DASHBOARD)
    val screen = _screen.asStateFlow()
    /** True while the pairing dialog is shown (only for a pairing the user started). */
    private val _pairing = MutableStateFlow(false)
    val pairing = _pairing.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var stopJob: Job? = null

    /** The last minute of samples, for the CPU and network graphs. */
    private val _cpuHistory = MutableStateFlow<List<Float>>(emptyList())
    val cpuHistory = _cpuHistory.asStateFlow()
    private val _netHistory = MutableStateFlow<List<Pair<Long, Long>>>(emptyList())
    val netHistory = _netHistory.asStateFlow()

    init {
        viewModelScope.launch {
            link.metrics.collect { m ->
                if (m != null) {
                    _cpuHistory.value = (_cpuHistory.value + m.cpu.toFloat()).takeLast(60)
                    _netHistory.value = (_netHistory.value + (m.netRx to m.netTx)).takeLast(60)
                }
            }
        }
    }

    fun onStart() {
        stopJob?.cancel()
        if (_screen.value == Screen.CONNECT) discovery.start()
        val pc = settings.value.pc ?: return
        val st = state.value
        if (!_pairing.value && (st is LinkState.Disconnected || (st is LinkState.Failed && !st.needsPairing))) link.connect(pc)
    }

    /** Leaving the app: stop discovery now, drop the connection after 30 s to save battery. */
    fun onStop() {
        discovery.stop()
        stopJob = viewModelScope.launch {
            delay(30_000)
            if (!_pairing.value) link.disconnect()
        }
    }

    fun go(s: Screen) {
        _screen.value = s
        if (s == Screen.CONNECT) discovery.start() else discovery.stop()
    }

    fun pair(host: String, port: Int) {
        discovery.stop()
        _pairing.value = true
        link.pair(host.trim(), port) { pc ->
            prefs.update { it.copy(pc = pc) }
            _screen.value = Screen.DASHBOARD
        }
    }

    fun confirmPairing(accept: Boolean) = link.confirmPairing(accept)

    fun closePairing() {
        val st = state.value
        _pairing.value = false
        if (st is LinkState.Pairing || st is LinkState.Connecting) link.confirmPairing(false)
        if (st !is LinkState.Connected) {
            val pc = settings.value.pc
            if (pc != null) link.connect(pc) else link.disconnect()
            if (_screen.value == Screen.CONNECT) discovery.start()
        }
    }

    fun reconnect() {
        settings.value.pc?.let { link.connect(it) }
    }

    fun send(cmd: PcCommand) {
        viewModelScope.launch {
            val r = link.command(cmd)
            if (r is CommandResult.Error) _messages.emit(r.message)
        }
    }

    fun setVolume(level: Int) = send(PcCommand.SetVolume(level))

    fun volumeStep(delta: Int) {
        val v = metrics.value?.volume ?: return toast("Volume isn't available on this PC")
        send(PcCommand.SetVolume((v + delta).coerceIn(0, 100)))
    }

    fun toggleMute() {
        val m = metrics.value?.muted ?: return toast("Volume isn't available on this PC")
        send(PcCommand.Mute(!m))
    }

    fun runButton(b: CustomButton) {
        val (kind, arg) = b.action.split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        when (kind) {
            "media" -> send(PcCommand.Media(arg))
            "volume" -> volumeStep(if (arg == "up") 5 else -5)
            "mute" -> toggleMute()
            "app" -> if (config.value?.apps?.any { it.id == arg } == true) send(PcCommand.LaunchApp(arg))
                else toast("${b.label}: that app is no longer approved on your PC")
            "macro" -> if (config.value?.macros?.any { it.id == arg } == true) send(PcCommand.RunMacro(arg))
                else toast("${b.label}: that macro no longer exists on your PC")
        }
    }

    private fun toast(msg: String) {
        _messages.tryEmit(msg)
    }

    fun saveButton(b: CustomButton) = prefs.update { s ->
        val exists = s.buttons.any { it.id == b.id }
        s.copy(buttons = if (exists) s.buttons.map { if (it.id == b.id) b else it } else s.buttons + b)
    }

    fun newButtonId(): String = UUID.randomUUID().toString().take(8)

    fun deleteButton(id: String) = prefs.update { s -> s.copy(buttons = s.buttons.filterNot { it.id == id }) }

    fun moveWidget(w: Widget, delta: Int) = prefs.update { s ->
        val l = s.layout.toMutableList()
        val i = l.indexOfFirst { it.widget == w }
        val j = i + delta
        if (i < 0 || j !in l.indices) return@update s
        l[i] = l[j].also { l[j] = l[i] }
        s.copy(layout = l)
    }

    fun setWidgetVisible(w: Widget, visible: Boolean) = prefs.update { s ->
        s.copy(layout = s.layout.map { if (it.widget == w) it.copy(visible = visible) else it })
    }

    fun setTheme(t: ThemePref) = prefs.update { it.copy(theme = t) }

    fun setKeepScreenOn(on: Boolean) = prefs.update { it.copy(keepScreenOn = on) }

    fun setDeskMode(on: Boolean) = prefs.update { it.copy(deskMode = on) }

    fun forgetPc() {
        link.disconnect()
        prefs.update { it.copy(pc = null) }
        go(Screen.CONNECT)
    }

    companion object {
        val ACCENTS = Accent.entries
    }
}
