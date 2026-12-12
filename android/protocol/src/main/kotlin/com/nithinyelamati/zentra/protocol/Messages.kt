package com.nithinyelamati.zentra.protocol

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.concurrent.atomic.AtomicLong

/** A parsed protocol envelope (PROTOCOL.md §5). */
data class Envelope(val id: String, val type: String, val re: String?, val payload: JsonObject)

object Envelopes {
    private val ID = Regex("^[A-Za-z0-9_-]{1,64}$")
    private val KEYS = setOf("v", "id", "type", "re", "payload")
    private val seq = AtomicLong()
    const val MAX_TEXT_FRAME = 65_536

    /** Returns (id, text). */
    fun make(type: String, payload: JsonObject = JsonObject(emptyMap()), re: String? = null): Pair<String, String> {
        val id = "p-${seq.incrementAndGet()}"
        val text = buildJsonObject {
            put("v", 1)
            put("id", id)
            put("type", type)
            if (re != null) put("re", re)
            put("payload", payload)
        }.toString()
        return id to text
    }

    fun parse(text: String): Envelope? {
        if (text.length > MAX_TEXT_FRAME) return null
        val o = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        if (!KEYS.containsAll(o.keys)) return null
        if ((o["v"] as? JsonPrimitive)?.longOrNull != 1L) return null
        val id = o.str("id")?.takeIf { ID.matches(it) } ?: return null
        val type = o.str("type") ?: return null
        val re = o.str("re")?.takeIf { ID.matches(it) }
        val payload = o["payload"] as? JsonObject ?: return null
        return Envelope(id, type, re, payload)
    }
}

internal fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
internal fun JsonObject.long(k: String): Long? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
internal fun JsonObject.double(k: String): Double? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
internal fun JsonObject.bool(k: String): Boolean? = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
internal fun JsonElement.obj(): JsonObject? = this as? JsonObject

data class Disk(val mount: String, val total: Long, val free: Long)

/** Live PC statistics (`pc.metrics`). Values the PC can't read are null, never guessed. */
data class PcMetrics(
    val cpu: Double,
    val ramUsed: Long,
    val ramTotal: Long,
    val disks: List<Disk>,
    val netRx: Long,
    val netTx: Long,
    val volume: Int?,
    val muted: Boolean?,
) {
    companion object {
        fun from(p: JsonObject): PcMetrics? {
            val cpu = p.double("cpu")?.takeIf { it in 0.0..100.0 } ?: return null
            val ramTotal = p.long("ramTotal")?.takeIf { it > 0 } ?: return null
            val ramUsed = p.long("ramUsed")?.coerceIn(0, ramTotal) ?: return null
            val disks = (p["disks"] as? JsonArray)?.mapNotNull { e ->
                val d = e.obj() ?: return@mapNotNull null
                Disk(d.str("mount") ?: return@mapNotNull null, d.long("total") ?: 0, d.long("free") ?: 0)
            } ?: emptyList()
            return PcMetrics(
                cpu, ramUsed, ramTotal, disks.take(32),
                p.long("netRx")?.coerceAtLeast(0) ?: 0, p.long("netTx")?.coerceAtLeast(0) ?: 0,
                p.long("volume")?.toInt()?.takeIf { it in 0..100 }, p.bool("muted"),
            )
        }
    }
}

data class NamedItem(val id: String, val name: String)

/** What the PC owner has approved (`pc.config`). */
data class PcConfig(val pcName: String, val apps: List<NamedItem>, val macros: List<NamedItem>) {
    companion object {
        private val ITEM_ID = Regex("^[a-z0-9-]{1,32}$")
        private fun items(e: JsonElement?): List<NamedItem> = (e as? JsonArray)?.mapNotNull { x ->
            val o = x.obj() ?: return@mapNotNull null
            val id = o.str("id")?.takeIf { ITEM_ID.matches(it) } ?: return@mapNotNull null
            NamedItem(id, o.str("name")?.take(64) ?: id)
        }?.take(64) ?: emptyList()

        fun from(p: JsonObject): PcConfig? {
            val name = p.str("pcName")?.take(64) ?: return null
            return PcConfig(name, items(p["apps"]), items(p["macros"]))
        }
    }
}

/** Commands the phone can send. Each maps to one protocol message type. */
sealed interface PcCommand {
    val type: String
    fun payload(): JsonObject

    data class SetVolume(val level: Int) : PcCommand {
        override val type = "pc.volume.set"
        override fun payload() = buildJsonObject { put("level", level.coerceIn(0, 100)) }
    }
    data class Mute(val muted: Boolean) : PcCommand {
        override val type = "pc.volume.mute"
        override fun payload() = buildJsonObject { put("muted", muted) }
    }
    data class Media(val action: String) : PcCommand {
        override val type = "pc.media"
        override fun payload() = buildJsonObject { put("action", action) }
    }
    data class LaunchApp(val appId: String) : PcCommand {
        override val type = "pc.app.launch"
        override fun payload() = buildJsonObject { put("appId", appId) }
    }
    data class RunMacro(val macroId: String) : PcCommand {
        override val type = "pc.macro.run"
        override fun payload() = buildJsonObject { put("macroId", macroId) }
    }
}

sealed interface CommandResult {
    data object Ok : CommandResult
    data class Error(val code: String, val message: String) : CommandResult
}
