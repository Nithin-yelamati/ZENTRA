package com.nithinyelamati.zentra.data

import android.content.Context
import com.nithinyelamati.zentra.protocol.PairedPc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

enum class ThemePref { LIGHT, DARK, SYSTEM }

/** Stats sit in the left pane of the landscape panel, controls in the right pane. */
enum class WidgetGroup { STATS, CONTROLS }

enum class Widget(val title: String, val group: WidgetGroup) {
    CPU("CPU", WidgetGroup.STATS),
    MEMORY("Memory", WidgetGroup.STATS),
    NETWORK("Network", WidgetGroup.STATS),
    STORAGE("Storage", WidgetGroup.STATS),
    MEDIA("Media", WidgetGroup.CONTROLS),
    VOLUME("Volume", WidgetGroup.CONTROLS),
    BUTTONS("My buttons", WidgetGroup.CONTROLS),
    APPS("Apps", WidgetGroup.CONTROLS),
    MACROS("Macros", WidgetGroup.CONTROLS),
}

data class WidgetSlot(val widget: Widget, val visible: Boolean)

enum class Accent { BLUE, VIOLET, TEAL, CORAL }

/**
 * A button the user placed on their dashboard. [action] is one of:
 * `media:<play_pause|next|previous|stop>`, `volume:up`, `volume:down`, `mute:toggle`,
 * `app:<id>`, `macro:<id>`. Apps and macros must still be approved on the PC.
 */
data class CustomButton(val id: String, val label: String, val accent: Accent, val action: String)

data class Settings(
    val theme: ThemePref = ThemePref.SYSTEM,
    val keepScreenOn: Boolean = true,
    /** Desk panel mode: landscape, full screen. */
    val deskMode: Boolean = true,
    val layout: List<WidgetSlot> = Widget.entries.map { WidgetSlot(it, true) },
    val buttons: List<CustomButton> = emptyList(),
    val pc: PairedPc? = null,
)

/** Small, synchronous settings store (SharedPreferences + JSON). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("zentra", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun update(f: (Settings) -> Settings) {
        val next = f(_settings.value)
        save(next)
        _settings.value = next
    }

    private fun str(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun load(): Settings {
        val d = Settings()
        val theme = sp.getString("theme", null)?.let { runCatching { ThemePref.valueOf(it) }.getOrNull() } ?: d.theme
        val saved = sp.getString("layout", null)?.let { runCatching { Json.parseToJsonElement(it) as JsonArray }.getOrNull() }
            ?.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                val w = str(o, "w")?.let { runCatching { Widget.valueOf(it) }.getOrNull() } ?: return@mapNotNull null
                WidgetSlot(w, (o["v"] as? JsonPrimitive)?.booleanOrNull ?: true)
            }?.distinctBy { it.widget } ?: emptyList()
        // Keep the saved order, and append widgets added in newer versions.
        val layout = saved + Widget.entries.filter { w -> saved.none { it.widget == w } }.map { WidgetSlot(it, true) }
        val buttons = sp.getString("buttons", null)?.let { runCatching { Json.parseToJsonElement(it) as JsonArray }.getOrNull() }
            ?.mapNotNull { e ->
                val o = e as? JsonObject ?: return@mapNotNull null
                CustomButton(
                    str(o, "id") ?: return@mapNotNull null,
                    str(o, "label") ?: return@mapNotNull null,
                    str(o, "accent")?.let { runCatching { Accent.valueOf(it) }.getOrNull() } ?: Accent.BLUE,
                    str(o, "action") ?: return@mapNotNull null,
                )
            } ?: emptyList()
        val pc = sp.getString("pc", null)?.let { runCatching { Json.parseToJsonElement(it) as JsonObject }.getOrNull() }?.let { o ->
            val host = str(o, "host") ?: return@let null
            val fp = str(o, "fp") ?: return@let null
            PairedPc(host, o["port"]?.jsonPrimitive?.intOrNull ?: 47800, fp, str(o, "name") ?: host)
        }
        return Settings(theme, sp.getBoolean("keepScreenOn", d.keepScreenOn), sp.getBoolean("deskMode", d.deskMode), layout, buttons, pc)
    }

    private fun save(s: Settings) {
        val layout = buildJsonArray { s.layout.forEach { add(buildJsonObject { put("w", it.widget.name); put("v", it.visible) }) } }
        val buttons = buildJsonArray {
            s.buttons.forEach { add(buildJsonObject { put("id", it.id); put("label", it.label); put("accent", it.accent.name); put("action", it.action) }) }
        }
        val pc = s.pc?.let { buildJsonObject { put("host", it.host); put("port", it.port); put("fp", it.fingerprint); put("name", it.name) } }
        sp.edit()
            .putString("theme", s.theme.name)
            .putBoolean("keepScreenOn", s.keepScreenOn)
            .putBoolean("deskMode", s.deskMode)
            .putString("layout", layout.toString())
            .putString("buttons", buttons.toString())
            .apply { if (pc == null) remove("pc") else putString("pc", pc.toString()) }
            .apply()
    }
}
