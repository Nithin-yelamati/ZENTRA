package com.nithinyelamati.zentra.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun unhex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

class CryptoTest {
    @Test
    fun conformanceVectors() {
        val path = System.getProperty("zentra.vectors") ?: "../../communication/protocol/test-vectors.json"
        val cases = Json.parseToJsonElement(File(path).readText()).jsonObject["pairing"]!!.jsonArray
        assertTrue(cases.size >= 3)
        for (c in cases) {
            val o = c.jsonObject
            fun s(k: String) = o[k]!!.jsonPrimitive.content
            assertEquals(s("commit"), ZentraCrypto.commitment(unhex(s("nC")), s("fpC"), s("fpS")), s("label"))
            assertEquals(s("sas"), ZentraCrypto.sas(unhex(s("nC")), unhex(s("nS")), s("fpC"), s("fpS")), s("label"))
        }
    }

    @Test
    fun nonceEncodingIsStrict() {
        val n = ZentraCrypto.newNonce()
        assertTrue(ZentraCrypto.nonceFromB64u(ZentraCrypto.b64u(n))!!.contentEquals(n))
        assertNull(ZentraCrypto.nonceFromB64u("short"))
        assertNull(ZentraCrypto.nonceFromB64u(ZentraCrypto.b64u(n) + "="))
    }
}

/** Plays the PC side with the shared crypto, the way zentra-link's Responder does. */
private class FakePc(val pcFp: String, val phoneFpSeen: String) {
    val nS = ZentraCrypto.newNonce()
    var commit = ""
    var code = ""
    fun env(type: String, payload: JsonObject) = Envelopes.parse(Envelopes.make(type, payload).second)!!
    fun onHello(e: Envelope): Envelope {
        commit = e.payload["commit"]!!.jsonPrimitive.content
        return env("pair.nonce", buildJsonObject { put("name", "Nithin-PC"); put("nonce", ZentraCrypto.b64u(nS)) })
    }
    fun onReveal(e: Envelope): Boolean {
        val nC = ZentraCrypto.nonceFromB64u(e.payload["nonce"]!!.jsonPrimitive.content)!!
        if (ZentraCrypto.commitment(nC, phoneFpSeen, pcFp) != commit) return false
        code = ZentraCrypto.sas(nC, nS, phoneFpSeen, pcFp)
        return true
    }
}

class PairingClientTest {
    private val phoneFp = "a".repeat(64)
    private val pcFp = "b".repeat(64)

    private fun sends(steps: List<PairingClient.Step>) = steps.filterIsInstance<PairingClient.Step.Send>().map { Envelopes.parse(it.text)!! }

    @Test
    fun happyPathCodesMatchAndPairs() {
        val pc = FakePc(pcFp, phoneFp)
        val client = PairingClient(phoneFp, pcFp, "Vivo S1 Pro")
        val hello = Envelopes.parse(client.start().text)!!
        assertEquals("android", hello.payload["platform"]!!.jsonPrimitive.content)
        val steps = client.onMessage(pc.onHello(hello))
        assertTrue(pc.onReveal(sends(steps).single { it.type == "pair.reveal" }))
        val shown = steps.filterIsInstance<PairingClient.Step.ShowCode>().single()
        assertEquals(pc.code, shown.code)
        assertEquals("Nithin-PC", shown.pcName)
        assertEquals("pair.confirm", sends(client.confirm(true)).single().type)
        assertTrue(client.onMessage(pc.env("pair.confirm", buildJsonObject { put("accept", true) })).isEmpty())
        val done = client.onMessage(pc.env("pair.complete", buildJsonObject { put("deviceId", pcFp.take(16)) }))
        assertEquals(PairingClient.Step.Paired(pcFp.take(16), "Nithin-PC"), done.single())
    }

    @Test
    fun mitmMakesCodesDifferOrFailsCommitment() {
        // The attacker shows its own certificate to the phone, so the phone binds the wrong PC fingerprint.
        val mitmFp = "c".repeat(64)
        val pc = FakePc(pcFp, phoneFp)
        val client = PairingClient(phoneFp, mitmFp, "Vivo")
        val steps = client.onMessage(pc.onHello(Envelopes.parse(client.start().text)!!))
        // The real PC rejects the relayed commitment; and even if it didn't, the codes would differ.
        assertTrue(!pc.onReveal(sends(steps).single { it.type == "pair.reveal" }))
    }

    @Test
    fun rejectionAndWrongDeviceIdNeverPair() {
        val pc = FakePc(pcFp, phoneFp)
        val c1 = PairingClient(phoneFp, pcFp, "Vivo")
        c1.onMessage(pc.onHello(Envelopes.parse(c1.start().text)!!))
        assertTrue(c1.onMessage(pc.env("pair.confirm", buildJsonObject { put("accept", false) })).single() is PairingClient.Step.Failed)

        val pc2 = FakePc(pcFp, phoneFp)
        val c2 = PairingClient(phoneFp, pcFp, "Vivo")
        c2.onMessage(pc2.onHello(Envelopes.parse(c2.start().text)!!))
        c2.confirm(true)
        c2.onMessage(pc2.env("pair.confirm", buildJsonObject { put("accept", true) }))
        val r = c2.onMessage(pc2.env("pair.complete", buildJsonObject { put("deviceId", "0".repeat(16)) }))
        assertEquals(PairingClient.Step.Failed("device_id_mismatch"), r.single())
    }

    @Test
    fun serverErrorIsShownToTheUser() {
        val c = PairingClient(phoneFp, pcFp, "Vivo")
        c.start()
        val e = Envelopes.parse("""{"v":1,"id":"s-1","type":"error","payload":{"code":"permission_denied","message":"Pairing is off on this PC."}}""")!!
        assertEquals(PairingClient.Step.Failed("Pairing is off on this PC."), c.onMessage(e).single())
    }
}

class MessagesTest {
    @Test
    fun parsesMetricsAndConfigAndRejectsGarbage() {
        val m = PcMetrics.from(Json.parseToJsonElement("""{"cpu":12.5,"ramUsed":4,"ramTotal":16,"disks":[{"mount":"C:","total":10,"free":4}],"netRx":1200,"netTx":300,"volume":40,"muted":false}""").jsonObject)
        assertNotNull(m)
        assertEquals(40, m.volume)
        assertNull(PcMetrics.from(Json.parseToJsonElement("""{"cpu":"high"}""").jsonObject))
        val noAudio = PcMetrics.from(Json.parseToJsonElement("""{"cpu":1,"ramUsed":1,"ramTotal":2,"disks":[],"netRx":0,"netTx":0}""").jsonObject)!!
        assertNull(noAudio.volume, "missing volume stays unknown, never faked")
        val cfg = PcConfig.from(Json.parseToJsonElement("""{"pcName":"PC","apps":[{"id":"vscode","name":"VS Code"},{"id":"../bad","name":"x"}],"macros":[]}""").jsonObject)!!
        assertEquals(listOf(NamedItem("vscode", "VS Code")), cfg.apps)
        assertNull(Envelopes.parse("""{"v":2,"id":"a","type":"x","payload":{}}"""))
        assertNull(Envelopes.parse("""{"v":1,"id":"a b","type":"x","payload":{}}"""))
        assertNull(Envelopes.parse("""{"v":1,"id":"a","type":"x","payload":{},"admin":true}"""))
        assertNotEquals(Envelopes.make("pc.ack").first, Envelopes.make("pc.ack").first)
    }
}
