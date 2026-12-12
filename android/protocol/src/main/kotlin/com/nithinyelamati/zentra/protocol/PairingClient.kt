package com.nithinyelamati.zentra.protocol

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The phone's side of pairing (PROTOCOL.md §4) as a pure state machine. The phone is the
 * initiator ("client"): it commits to its nonce before it sees the PC's.
 */
class PairingClient(
    private val ownFp: String,
    private val serverFp: String,
    private val deviceName: String,
    private val nC: ByteArray = ZentraCrypto.newNonce(),
) {
    sealed interface Step {
        data class Send(val text: String) : Step
        data class ShowCode(val code: String, val pcName: String) : Step
        data class Paired(val deviceId: String, val pcName: String) : Step
        data class Failed(val reason: String) : Step
    }

    var code: String? = null
        private set
    var pcName: String = ""
        private set
    private var localAccept: Boolean? = null
    private var remoteAccept: Boolean? = null
    private var deviceId: String? = null
    private var finished = false

    val isFinished get() = finished

    fun start(): Step.Send = Step.Send(
        Envelopes.make(
            "pair.hello",
            buildJsonObject {
                put("name", deviceName.take(64).ifBlank { "Android phone" })
                put("platform", "android")
                put("commit", ZentraCrypto.commitment(nC, ownFp, serverFp))
            },
        ).second,
    )

    private fun fail(reason: String): List<Step> {
        finished = true
        return listOf(Step.Failed(reason))
    }

    fun onMessage(env: Envelope): List<Step> {
        if (finished) return emptyList()
        val p = env.payload
        return when (env.type) {
            "pair.nonce" -> {
                if (code != null) return fail("protocol")
                val nS = p.str("nonce")?.let(ZentraCrypto::nonceFromB64u) ?: return fail("protocol")
                pcName = p.str("name")?.take(64) ?: "PC"
                val c = ZentraCrypto.sas(nC, nS, ownFp, serverFp)
                code = c
                val reveal = Envelopes.make("pair.reveal", buildJsonObject { put("nonce", ZentraCrypto.b64u(nC)) }).second
                listOf(Step.Send(reveal), Step.ShowCode(c, pcName))
            }
            "pair.confirm" -> {
                if (code == null) return fail("protocol")
                val accept = p.bool("accept") ?: return fail("protocol")
                remoteAccept = accept
                if (!accept) fail("rejected") else check()
            }
            "pair.complete" -> {
                if (remoteAccept != true) return fail("protocol")
                deviceId = p.str("deviceId")
                check()
            }
            "pair.abort" -> fail(p.str("reason") ?: "aborted")
            "error" -> fail(p.str("message") ?: p.str("code") ?: "error")
            else -> emptyList()
        }
    }

    /** The phone user's answer after comparing codes. */
    fun confirm(accept: Boolean): List<Step> {
        if (finished || code == null || localAccept != null) return emptyList()
        localAccept = accept
        val send = Step.Send(Envelopes.make("pair.confirm", buildJsonObject { put("accept", accept) }).second)
        return if (!accept) listOf(send) + fail("rejected") else listOf(send) + check()
    }

    private fun check(): List<Step> {
        val id = deviceId
        if (localAccept != true || remoteAccept != true || id == null) return emptyList()
        if (id != ZentraCrypto.deviceId(serverFp)) return fail("device_id_mismatch")
        finished = true
        return listOf(Step.Paired(id, pcName))
    }
}
