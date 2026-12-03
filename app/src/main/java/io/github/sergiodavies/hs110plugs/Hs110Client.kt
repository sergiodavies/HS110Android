// SPDX-FileCopyrightText: 2026 Sergio Davies <sergio.davies@gmail.com>
// SPDX-License-Identifier: CC-BY-NC-SA-4.0
package io.github.sergiodavies.hs110plugs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

/** The plug's own off/on countdown rule (TP-Link "count_down" module). */
data class Countdown(val delay: Int?, val remain: Int?, val act: Int?)

data class PlugStatus(
    val address: String,
    val ok: Boolean,
    val on: Boolean = false,
    /** Seconds since the relay closed (only while on). */
    val onTimeSec: Long? = null,
    val powerW: Double? = null,
    /** Plug's cumulative energy meter, Wh. */
    val energyWh: Double? = null,
    val countdown: Countdown? = null,
    val alias: String = "",
    val error: String = "",
)

/**
 * TP-Link Smart Home protocol as documented by softScheck
 * (github.com/softScheck/tplink-smartplug): JSON over TCP port 9999, XOR "autokey"
 * cipher with initial key 171, 4-byte big-endian length prefix.
 * Same behaviour as the Plasma widget's hs110.py.
 */
object Hs110Client {
    private const val PORT = 9999
    private const val TIMEOUT_MS = 2000

    fun encrypt(text: String): ByteArray {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val n = bytes.size
        val out = ByteArray(4 + n)
        out[0] = (n ushr 24).toByte()
        out[1] = (n ushr 16).toByte()
        out[2] = (n ushr 8).toByte()
        out[3] = n.toByte()
        var key = 171
        for (i in bytes.indices) {
            key = key xor (bytes[i].toInt() and 0xFF)
            out[4 + i] = key.toByte()
        }
        return out
    }

    fun decrypt(data: ByteArray): String {
        var key = 171
        val out = ByteArray(data.size)
        for (i in data.indices) {
            val b = data[i].toInt() and 0xFF
            out[i] = (key xor b).toByte()
            key = b
        }
        return String(out, Charsets.UTF_8)
    }

    private fun query(ip: String, cmd: JSONObject): JSONObject = Socket().use { s ->
        s.connect(InetSocketAddress(ip, PORT), TIMEOUT_MS)
        s.soTimeout = TIMEOUT_MS
        val os = s.getOutputStream()
        os.write(encrypt(cmd.toString()))
        os.flush()
        val input = DataInputStream(s.getInputStream())
        val len = input.readInt()
        if (len < 0 || len > 1_000_000) throw IOException("bad reply length $len")
        val buf = ByteArray(len)
        input.readFully(buf)
        JSONObject(decrypt(buf))
    }

    private fun cmd(module: String, method: String, args: JSONObject = JSONObject()): JSONObject =
        JSONObject().put(module, JSONObject().put(method, args))

    private fun check(reply: JSONObject, module: String, method: String) {
        val err = reply.optJSONObject(module)?.optJSONObject(method)?.optInt("err_code", 0) ?: 0
        if (err != 0) throw IOException("$module.$method returned err_code $err")
    }

    private fun JSONObject.intOrNull(key: String): Int? =
        if (has(key) && !isNull(key)) optInt(key) else null

    // ---------- countdown ----------
    private fun getCountdown(ip: String): Countdown? {
        val rules = query(ip, cmd("count_down", "get_rules"))
            .optJSONObject("count_down")?.optJSONObject("get_rules")
            ?.optJSONArray("rule_list") ?: return null
        for (i in 0 until rules.length()) {
            val r = rules.optJSONObject(i) ?: continue
            if (r.optInt("enable", 0) != 0)
                return Countdown(r.intOrNull("delay"), r.intOrNull("remain"), r.intOrNull("act"))
        }
        return null
    }

    private fun clearCountdown(ip: String) =
        check(query(ip, cmd("count_down", "delete_all_rules")), "count_down", "delete_all_rules")

    private fun armCountdown(ip: String, seconds: Int) {
        // The HS110 keeps a single countdown rule: clear before adding.
        clearCountdown(ip)
        val rule = JSONObject()
            .put("enable", 1).put("delay", seconds).put("act", 0).put("name", "android app")
        check(query(ip, cmd("count_down", "add_rule", rule)), "count_down", "add_rule")
        if (getCountdown(ip) == null) throw IOException("plug did not keep the countdown rule")
    }

    private fun relay(ip: String, on: Boolean) {
        val args = JSONObject().put("state", if (on) 1 else 0)
        check(query(ip, cmd("system", "set_relay_state", args)), "system", "set_relay_state")
    }

    // ---------- status ----------
    fun statusBlocking(ip: String): PlugStatus {
        val info = try {
            query(ip, cmd("system", "get_sysinfo"))
                .getJSONObject("system").getJSONObject("get_sysinfo")
        } catch (e: Exception) {
            return PlugStatus(ip, ok = false, error = e.message ?: e.javaClass.simpleName)
        }
        val on = info.optInt("relay_state", 0) != 0
        val onTime = if (on && info.has("on_time")) info.optLong("on_time") else null
        var power: Double? = null
        var energy: Double? = null
        try {
            val rt = query(ip, cmd("emeter", "get_realtime"))
                .getJSONObject("emeter").getJSONObject("get_realtime")
            if (rt.has("power_mw")) {                    // HS110 hw v2+
                power = rt.optDouble("power_mw") / 1000.0
                energy = rt.optDouble("total_wh", 0.0)
            } else if (rt.has("power")) {                // HS110 hw v1 (W, kWh)
                power = rt.optDouble("power")
                energy = rt.optDouble("total", 0.0) * 1000.0
            }
        } catch (_: Exception) {
            // plug without a meter (HS100)
        }
        val countdown = try { getCountdown(ip) } catch (_: Exception) { null }
        return PlugStatus(
            address = ip, ok = true, on = on, onTimeSec = onTime, powerW = power,
            energyWh = energy, countdown = countdown, alias = info.optString("alias", ""),
        )
    }

    private suspend fun withStatus(ip: String, block: () -> Unit): PlugStatus =
        withContext(Dispatchers.IO) {
            try {
                block()
                statusBlocking(ip)
            } catch (e: Exception) {
                statusBlocking(ip).copy(error = e.message ?: e.javaClass.simpleName)
            }
        }

    suspend fun statusAll(ips: List<String>): List<PlugStatus> = coroutineScope {
        ips.map { ip -> async(Dispatchers.IO) { statusBlocking(ip) } }.awaitAll()
    }

    /** Switch on; if [seconds] > 0 the plug's own countdown switches it off again. */
    suspend fun switchOn(ip: String, seconds: Int): PlugStatus = withStatus(ip) {
        relay(ip, true)
        if (seconds > 0) {
            try {
                armCountdown(ip, seconds)
            } catch (e: Exception) {
                // never leave a plug on indefinitely when a time limit was asked for
                relay(ip, false)
                throw e
            }
        } else {
            runCatching { clearCountdown(ip) }
        }
    }

    /** Cancel any countdown and switch off. */
    suspend fun switchOff(ip: String): PlugStatus = withStatus(ip) {
        runCatching { clearCountdown(ip) }
        relay(ip, false)
    }

    /** (Re)arm the off-countdown on a running plug; 0 cancels it. */
    suspend fun setTimer(ip: String, seconds: Int): PlugStatus = withStatus(ip) {
        if (seconds > 0) armCountdown(ip, seconds) else clearCountdown(ip)
    }
}
