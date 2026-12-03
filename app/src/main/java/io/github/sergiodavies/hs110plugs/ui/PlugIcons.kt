// SPDX-FileCopyrightText: 2026 Sergio Davies <sergio.davies@gmail.com>
// SPDX-License-Identifier: CC-BY-NC-SA-4.0
package io.github.sergiodavies.hs110plugs.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.ui.graphics.vector.ImageVector

data class PlugIcon(val key: String, val label: String, val vector: ImageVector)

/** Keys must match ICON_KEYS in Settings.kt. */
val PLUG_ICONS = listOf(
    PlugIcon("power", "Plug", Icons.Filled.Power),
    PlugIcon("science", "Lab equipment", Icons.Filled.Science),
    PlugIcon("memory", "Board / chip", Icons.Filled.Memory),
    PlugIcon("heater", "Heater", Icons.Filled.Whatshot),
    PlugIcon("thermostat", "Thermostat", Icons.Filled.Thermostat),
    PlugIcon("fan", "Fan", Icons.Filled.Air),
    PlugIcon("snow", "Cooling", Icons.Filled.AcUnit),
    PlugIcon("light", "Light", Icons.Filled.Lightbulb),
    PlugIcon("tv", "TV / monitor", Icons.Filled.Tv),
    PlugIcon("computer", "Computer", Icons.Filled.Computer),
    PlugIcon("router", "Network", Icons.Filled.Router),
    PlugIcon("speaker", "Speaker", Icons.Filled.Speaker),
    PlugIcon("print", "Printer", Icons.Filled.Print),
    PlugIcon("coffee", "Coffee machine", Icons.Filled.Coffee),
    PlugIcon("kitchen", "Kitchen appliance", Icons.Filled.Kitchen),
    PlugIcon("bolt", "Other", Icons.Filled.Bolt),
)

fun plugIcon(key: String): PlugIcon = PLUG_ICONS.firstOrNull { it.key == key } ?: PLUG_ICONS[0]
