// SPDX-FileCopyrightText: 2026 Sergio Davies <sergio.davies@gmail.com>
// SPDX-License-Identifier: CC-BY-NC-SA-4.0
package io.github.sergiodavies.hs110plugs

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One plug's settings. Same fields as the Plasma widget's plugsJson. */
data class PlugConfig(
    val name: String,
    val address: String,
    val icon: String = "power",
    val confirmOn: Boolean = false,
    val confirmOff: Boolean = false,
    /** Default on-time when switched on with the switch, minutes (0 = no limit). */
    val timerMinutes: Int = 0,
)

const val MAX_PLUGS = 16
private val ADDRESS_RE = Regex("^[0-9A-Za-z.:\\-]+$")

fun validAddress(a: String): Boolean = ADDRESS_RE.matches(a.trim())

fun newPlug(n: Int) = PlugConfig(name = "Plug $n", address = "")

/** Same JSON format as the Plasma widget, so the two can share a configuration. */
fun plugsToJson(list: List<PlugConfig>): String {
    val arr = JSONArray()
    for (p in list) {
        arr.put(
            JSONObject()
                .put("name", p.name)
                .put("address", p.address.trim())
                .put("icon", p.icon)
                .put("confirmOn", p.confirmOn)
                .put("confirmOff", p.confirmOff)
                .put("timer", p.timerMinutes),
        )
    }
    return arr.toString()
}

/** Parses a plug list; Plasma icon names are mapped to the app's icons. Throws on bad JSON. */
fun plugsFromJson(json: String): List<PlugConfig> {
    val arr = JSONArray(json)
    val out = mutableListOf<PlugConfig>()
    for (i in 0 until minOf(arr.length(), MAX_PLUGS)) {
        val o = arr.optJSONObject(i) ?: continue
        out += PlugConfig(
            name = o.optString("name", "Plug ${i + 1}").ifBlank { "Plug ${i + 1}" },
            address = o.optString("address", "").trim(),
            icon = iconKeyFor(o.optString("icon", "")),
            confirmOn = o.optBoolean("confirmOn", false),
            confirmOff = o.optBoolean("confirmOff", false),
            timerMinutes = o.optInt("timer", 0).coerceIn(0, 1440),
        )
    }
    return out
}

/** Icon keys understood by the app (see ui/PlugIcons.kt). */
val ICON_KEYS = listOf(
    "power", "science", "memory", "heater", "thermostat", "fan", "snow", "light",
    "tv", "computer", "router", "speaker", "print", "coffee", "kitchen", "bolt",
)

/** Accepts the app's own keys and the Breeze icon names used by the Plasma widget. */
fun iconKeyFor(name: String): String = when {
    name in ICON_KEYS -> name
    name == "cpu" -> "memory"
    name.startsWith("temperature") -> "heater"
    name.startsWith("video-display") || name.startsWith("tv") -> "tv"
    name.startsWith("computer") -> "computer"
    name.startsWith("network") -> "router"
    name.contains("light") -> "light"
    name.startsWith("audio") -> "speaker"
    name.startsWith("printer") -> "print"
    else -> "power"
}

/** Energy baseline of the current on-period, kept across app restarts. */
data class Baseline(val baseWh: Double, val baseTime: Long, val onSince: Long)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val baselines = context.getSharedPreferences("baselines", Context.MODE_PRIVATE)

    fun loadPlugs(): List<PlugConfig> =
        try { plugsFromJson(prefs.getString("plugsJson", "[]") ?: "[]") } catch (_: Exception) { emptyList() }

    var pollSeconds: Int
        get() = prefs.getInt("pollSeconds", 15).coerceIn(3, 600)
        set(v) { prefs.edit().putInt("pollSeconds", v.coerceIn(3, 600)).apply() }

    fun savePlugs(list: List<PlugConfig>) {
        prefs.edit().putString("plugsJson", plugsToJson(list)).apply()
    }

    fun loadBaseline(address: String): Baseline? {
        val s = baselines.getString(address, null) ?: return null
        val f = s.split(';')
        return try { Baseline(f[0].toDouble(), f[1].toLong(), f[2].toLong()) } catch (_: Exception) { null }
    }

    fun saveBaseline(address: String, b: Baseline) {
        baselines.edit().putString(address, "${b.baseWh};${b.baseTime};${b.onSince}").apply()
    }

    fun clearBaseline(address: String) {
        baselines.edit().remove(address).apply()
    }
}
