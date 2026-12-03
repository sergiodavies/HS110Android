// SPDX-FileCopyrightText: 2026 Sergio Davies <sergio.davies@gmail.com>
// SPDX-License-Identifier: CC-BY-NC-SA-4.0
package io.github.sergiodavies.hs110plugs.ui

import io.github.sergiodavies.hs110plugs.PlugUi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

fun fmtMinutes(m: Int): String {
    if (m < 60) return "$m min"
    val h = m / 60
    val r = m % 60
    return if (r != 0) "$h h $r min" else "$h h"
}

fun fmtRemaining(ms: Long): String {
    val s = max(0L, Math.round(ms / 1000.0))
    return if (s < 60) "$s s" else fmtMinutes(ceil(s / 60.0).toInt())
}

fun fmtDuration(ms: Long): String {
    val m = (max(0L, ms) / 60000).toInt()
    return if (m < 1) "<1 min" else fmtMinutes(m)
}

fun fmtEnergy(wh: Double): String = when {
    wh < 10 -> String.format(Locale.getDefault(), "%.2f Wh", wh)
    wh < 1000 -> String.format(Locale.getDefault(), "%.1f Wh", wh)
    else -> String.format(Locale.getDefault(), "%.2f kWh", wh / 1000)
}

fun fmtWatts(w: Double): String = String.format(Locale.getDefault(), "%.1f W", w)

fun fmtClock(t: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(t))

/** "on for 4 h 30 min · 412 Wh measured since 18:30" (see the Plasma widget for the rules). */
fun sessionText(p: PlugUi, now: Long, pollSeconds: Int): String {
    val parts = mutableListOf<String>()
    if (p.onSince > 0) parts += "on for ${fmtDuration(now - p.onSince)}"
    val energy = p.status?.energyWh
    val base = p.baseWh
    if (energy != null && base != null) {
        val e = fmtEnergy(max(0.0, energy - base))
        val caughtStart = p.onSince > 0 && (p.baseTime - p.onSince) <= (pollSeconds + 5) * 1000L
        parts += if (caughtStart) "$e used" else "$e measured since ${fmtClock(p.baseTime)}"
    }
    return parts.joinToString(" · ")
}

fun timerText(p: PlugUi, now: Long): String = when {
    !p.timerActive -> ""
    p.timerEnd > 0 -> "off in ${fmtRemaining(p.timerEnd - now)}"
    else -> "off-timer set"
}
