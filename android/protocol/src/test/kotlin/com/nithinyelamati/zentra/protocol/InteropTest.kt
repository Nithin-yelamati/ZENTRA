package com.nithinyelamati.zentra.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import java.io.File
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/**
 * Runs the real phone-side client against a real zentra-link server (Rust), started by CI
 * with `cargo run --example interop-server`. Skipped when those env vars aren't set.
 */
class InteropTest {
    private val port = System.getenv("ZENTRA_INTEROP_PORT")?.toIntOrNull()
    private val serverFp = System.getenv("ZENTRA_INTEROP_FP")
    private val p12 = System.getenv("ZENTRA_CLIENT_P12")

    @Test
    fun pairsWithRustServerThenControlsAndReconnectsPinned() = runBlocking {
        assumeTrue("no interop server configured", port != null && serverFp != null && p12 != null)
        val ks = KeyStore.getInstance("PKCS12").apply { File(p12!!).inputStream().use { load(it, "zentra".toCharArray()) } }
        val alias = ks.aliases().toList().first()
        val cert = ks.getCertificate(alias) as X509Certificate
        val km = SingleKeyManager(alias, ks.getKey(alias, "zentra".toCharArray()) as PrivateKey, arrayOf(cert))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val link = ZentraLink(km, cert.encoded, "Kotlin interop", scope)

        var paired: PairedPc? = null
        link.pair("127.0.0.1", port!!) { paired = it }
        val code = withTimeout(15_000) { link.state.first { it is LinkState.Pairing && it.code != null } } as LinkState.Pairing
        println("code shown on phone: ${code.code}")
        link.confirmPairing(true)
        withTimeout(15_000) { link.state.first { it is LinkState.Connected } }
        assertEquals(serverFp, paired?.fingerprint, "pinned fingerprint must be the server's")

        val cfg = withTimeout(10_000) { link.config.first { it != null } }
        assertEquals("Interop-PC", cfg!!.pcName)
        val m = withTimeout(10_000) { link.metrics.first { it != null } }
        assertNotNull(m)
        assertEquals(CommandResult.Ok, link.command(PcCommand.SetVolume(30)))
        val refused = link.command(PcCommand.LaunchApp("not-approved"))
        assertIs<CommandResult.Error>(refused)
        assertEquals("permission_denied", refused.code)
        println("PASS pair + metrics + config + commands")

        // Reconnect as an already-paired phone, with the pin enforced.
        link.disconnect()
        link.connect(paired!!)
        withTimeout(15_000) { link.state.first { it is LinkState.Connected } }
        assertEquals(CommandResult.Ok, link.command(PcCommand.Media("play_pause")))
        println("PASS pinned reconnect")

        // A wrong pin must never connect.
        link.connect(paired!!.copy(fingerprint = "0".repeat(64)))
        val bad = withTimeout(15_000) { link.state.first { it is LinkState.Reconnecting } } as LinkState.Reconnecting
        println("PASS wrong pin refused: ${bad.reason}")
        link.disconnect()
    }
}
