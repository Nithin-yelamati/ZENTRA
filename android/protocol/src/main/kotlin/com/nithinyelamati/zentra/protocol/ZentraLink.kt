package com.nithinyelamati.zentra.protocol

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509KeyManager

/** A PC the phone has paired with; [fingerprint] is pinned for every later connection. */
data class PairedPc(val host: String, val port: Int, val fingerprint: String, val name: String)

sealed interface LinkState {
    data object Disconnected : LinkState
    data class Connecting(val host: String) : LinkState
    /** [code] is null until the handshake has produced it. */
    data class Pairing(val pcName: String, val code: String?, val confirmed: Boolean = false) : LinkState
    data class Connected(val pcName: String) : LinkState
    data class Reconnecting(val pcName: String, val retryInMs: Long, val reason: String) : LinkState
    data class Failed(val message: String, val needsPairing: Boolean = false) : LinkState
}

/**
 * The phone's connection to its PC: mutual TLS + WebSocket (PROTOCOL.md §3), pairing via
 * [PairingClient], then live metrics/config and acknowledged commands. Reconnects with
 * exponential backoff (1 s … 30 s) while a paired PC is selected.
 */
class ZentraLink(
    private val keyManager: X509KeyManager,
    ownCertDer: ByteArray,
    private val deviceName: String,
    private val scope: CoroutineScope,
) {
    val ownFingerprint: String = ZentraCrypto.fingerprint(ownCertDer)

    private val _state = MutableStateFlow<LinkState>(LinkState.Disconnected)
    val state: StateFlow<LinkState> = _state.asStateFlow()
    private val _metrics = MutableStateFlow<PcMetrics?>(null)
    val metrics: StateFlow<PcMetrics?> = _metrics.asStateFlow()
    private val _config = MutableStateFlow<PcConfig?>(null)
    val config: StateFlow<PcConfig?> = _config.asStateFlow()

    private val lock = Any()
    private var socket: WebSocket? = null
    private var generation = 0
    private var target: PairedPc? = null
    private var attempt = 0
    private var reconnectJob: Job? = null
    private var pairing: PairingClient? = null
    private var pairTarget: Triple<String, Int, String>? = null // host, port, server fingerprint
    private var onPaired: ((PairedPc) -> Unit)? = null
    private val pending = ConcurrentHashMap<String, CompletableDeferred<CommandResult>>()

    private fun client(trust: PinningTrustManager): OkHttpClient {
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(arrayOf(keyManager), arrayOf(trust), SecureRandom())
        return OkHttpClient.Builder()
            .sslSocketFactory(ctx.socketFactory, trust)
            // Identity is the pinned certificate fingerprint, not a hostname (ADR-002).
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    private fun stopLocked() {
        reconnectJob?.cancel()
        reconnectJob = null
        generation++
        socket?.close(1000, null)
        socket = null
        pairing = null
        failPending("Disconnected")
    }

    /** Start pairing with an unknown PC at host:port. */
    fun pair(host: String, port: Int, onPaired: (PairedPc) -> Unit) {
        synchronized(lock) {
            stopLocked()
            target = null
            this.onPaired = onPaired
        }
        _metrics.value = null
        _config.value = null
        _state.value = LinkState.Connecting(host)
        open(host, port, PinningTrustManager(null), pairingMode = true)
    }

    /** The phone user's answer after comparing the codes. */
    fun confirmPairing(accept: Boolean) {
        val (pc, ws) = synchronized(lock) { pairing to socket }
        if (pc == null || ws == null) return
        val st = _state.value
        if (accept && st is LinkState.Pairing) _state.value = st.copy(confirmed = true)
        handleSteps(ws, pc.confirm(accept))
    }

    /** Connect (and keep reconnecting) to an already-paired PC. */
    fun connect(pc: PairedPc) {
        synchronized(lock) {
            stopLocked()
            target = pc
            attempt = 0
        }
        _state.value = LinkState.Connecting(pc.host)
        open(pc.host, pc.port, PinningTrustManager(pc.fingerprint), pairingMode = false)
    }

    fun disconnect() {
        synchronized(lock) {
            stopLocked()
            target = null
        }
        _state.value = LinkState.Disconnected
    }

    suspend fun command(cmd: PcCommand): CommandResult {
        val ws = synchronized(lock) { socket }
        if (ws == null || _state.value !is LinkState.Connected) {
            return CommandResult.Error("offline", "Not connected to your PC")
        }
        val (id, text) = Envelopes.make(cmd.type, cmd.payload())
        val d = CompletableDeferred<CommandResult>()
        pending[id] = d
        if (!ws.send(text)) {
            pending.remove(id)
            return CommandResult.Error("offline", "Not connected to your PC")
        }
        return withTimeoutOrNull(10_000) { d.await() } ?: run {
            pending.remove(id)
            CommandResult.Error("timeout", "Your PC didn't respond")
        }
    }

    private fun failPending(why: String) {
        pending.keys.toList().forEach { pending.remove(it)?.complete(CommandResult.Error("offline", why)) }
    }

    private fun open(host: String, port: Int, trust: PinningTrustManager, pairingMode: Boolean) {
        val gen: Int
        synchronized(lock) { gen = ++generation }
        val h = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
        val request = Request.Builder().url("https://$h:$port/v1/ws").build()
        val ws = client(trust).newWebSocket(request, Listener(gen, trust, pairingMode, host, port))
        synchronized(lock) { if (gen == generation) socket = ws else ws.cancel() }
    }

    private fun handleSteps(ws: WebSocket, steps: List<PairingClient.Step>) {
        for (step in steps) when (step) {
            is PairingClient.Step.Send -> ws.send(step.text)
            is PairingClient.Step.ShowCode -> _state.value = LinkState.Pairing(step.pcName, step.code)
            is PairingClient.Step.Paired -> {
                val (host, port, fp) = synchronized(lock) { pairTarget } ?: return
                val pc = PairedPc(host, port, fp, step.pcName)
                val cb = synchronized(lock) {
                    pairing = null
                    target = pc
                    attempt = 0
                    onPaired
                }
                // The PC moves this same TLS session into a control session (its certificate is
                // the one now pinned), so no reconnect is needed.
                _state.value = LinkState.Connected(step.pcName)
                cb?.invoke(pc)
            }
            is PairingClient.Step.Failed -> {
                synchronized(lock) { pairing = null }
                _state.value = LinkState.Failed(friendly(step.reason))
                ws.close(1000, null)
            }
        }
    }

    private fun friendly(reason: String): String = when (reason) {
        "rejected" -> "Pairing was cancelled. Nothing was paired."
        "commit_mismatch", "device_id_mismatch" -> "Pairing failed a security check. Something may be interfering with your network."
        "timeout" -> "Pairing timed out. Try again."
        "busy" -> "The PC is already pairing with another device."
        "protocol" -> "Pairing failed because of an unexpected message."
        else -> reason
    }

    private inner class Listener(
        private val gen: Int,
        private val trust: PinningTrustManager,
        private val pairingMode: Boolean,
        private val host: String,
        private val port: Int,
    ) : WebSocketListener() {
        private fun current() = synchronized(lock) { gen == generation }

        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (!current()) return webSocket.cancel()
            synchronized(lock) { attempt = 0 }
            if (pairingMode) {
                val serverFp = trust.seenFp ?: run {
                    _state.value = LinkState.Failed("The PC didn't present a certificate")
                    webSocket.close(1000, null)
                    return
                }
                val pc = PairingClient(ownFingerprint, serverFp, deviceName)
                synchronized(lock) {
                    pairing = pc
                    pairTarget = Triple(host, port, serverFp)
                }
                _state.value = LinkState.Pairing(host, null)
                webSocket.send(pc.start().text)
            } else {
                _state.value = LinkState.Connected(_config.value?.pcName ?: synchronized(lock) { target?.name } ?: host)
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (!current()) return
            val env = Envelopes.parse(text) ?: return
            val pc = synchronized(lock) { pairing }
            if (pc != null) {
                handleSteps(webSocket, pc.onMessage(env))
                if (synchronized(lock) { pairing } != null || _state.value is LinkState.Failed) return
            }
            when (env.type) {
                "pc.metrics" -> PcMetrics.from(env.payload)?.let { _metrics.value = it }
                "pc.config" -> PcConfig.from(env.payload)?.let {
                    _config.value = it
                    if (_state.value is LinkState.Connected) _state.value = LinkState.Connected(it.pcName)
                }
                "pc.ack" -> env.re?.let { pending.remove(it)?.complete(CommandResult.Ok) }
                "error" -> env.re?.let {
                    pending.remove(it)?.complete(
                        CommandResult.Error(env.payload.str("code") ?: "error", env.payload.str("message") ?: "The PC refused the command"),
                    )
                }
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(1000, null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (current()) dropped(code, reason)
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            if (current()) dropped(null, rootMessage(t))
        }
    }

    private fun rootMessage(t: Throwable): String {
        var c: Throwable = t
        while (c.cause != null && c.cause !== c) c = c.cause!!
        return when (c) {
            is java.net.ConnectException, is java.net.SocketTimeoutException -> "Can't reach the PC. Is ZENTRA running and on the same Wi-Fi?"
            is java.net.UnknownHostException -> "Can't find that address"
            else -> c.message ?: "Connection failed"
        }
    }

    private fun dropped(code: Int?, reason: String) {
        failPending("Connection lost")
        val wasPairing: Boolean
        val pc: PairedPc?
        synchronized(lock) {
            wasPairing = pairing != null
            pairing = null
            socket = null
            pc = target
        }
        when {
            wasPairing -> _state.value = LinkState.Failed(
                if (code == 4401 && reason.isNotBlank()) reason else "The connection to the PC closed during pairing. $reason".trim(),
            )
            _state.value is LinkState.Failed && pc == null -> Unit // pairing already reported its result
            code == 4403 -> {
                synchronized(lock) { target = null }
                _state.value = LinkState.Failed("This PC removed your phone. Pair again to reconnect.", needsPairing = true)
            }
            code == 4401 -> {
                synchronized(lock) { target = null }
                _state.value = LinkState.Failed("This PC no longer recognises your phone. Pair again.", needsPairing = true)
            }
            pc != null -> scheduleReconnect(pc, reason)
            else -> _state.value = LinkState.Disconnected
        }
    }

    private fun scheduleReconnect(pc: PairedPc, reason: String) {
        val wait = synchronized(lock) {
            val w = (1000L shl attempt.coerceAtMost(5)).coerceAtMost(30_000L)
            attempt++
            w
        }
        _state.value = LinkState.Reconnecting(pc.name, wait, reason)
        val job = scope.launch {
            delay(wait)
            val still = synchronized(lock) { target == pc }
            if (still) open(pc.host, pc.port, PinningTrustManager(pc.fingerprint), pairingMode = false)
        }
        synchronized(lock) {
            reconnectJob?.cancel()
            reconnectJob = job
        }
    }
}
