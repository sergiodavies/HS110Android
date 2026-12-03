// SPDX-FileCopyrightText: 2026 Sergio Davies <sergio.davies@gmail.com>
// SPDX-License-Identifier: CC-BY-NC-SA-4.0
package io.github.sergiodavies.hs110plugs.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.sergiodavies.hs110plugs.Action
import io.github.sergiodavies.hs110plugs.Pending
import io.github.sergiodavies.hs110plugs.PlugUi
import io.github.sergiodavies.hs110plugs.PlugsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlugsScreen(vm: PlugsViewModel, onOpenSettings: () -> Unit) {
    val plugs by vm.plugs.collectAsStateWithLifecycle()
    val pending by vm.pending.collectAsStateWithLifecycle()
    val pollSeconds by vm.pollSeconds.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // ticks once a second so on-times and countdowns move between polls
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    var timerFor by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Smart plugs") },
                actions = {
                    IconButton(onClick = { scope.launch { vm.refresh() } }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh now")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        if (plugs.isEmpty()) {
            EmptyState(Modifier.padding(padding), onOpenSettings)
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(plugs) { i, p ->
                    PlugCard(
                        p, now, pollSeconds,
                        onSwitch = { on ->
                            if (on) vm.request(i, Action.ON, p.config.timerMinutes * 60)
                            else vm.request(i, Action.OFF, 0)
                        },
                        onTimer = { timerFor = i },
                    )
                }
            }
        }
    }

    pending?.let { pd ->
        plugs.getOrNull(pd.index)?.let { p -> ConfirmDialog(pd, p.config.name, vm::confirm, vm::cancelPending) }
    }
    timerFor?.let { i ->
        plugs.getOrNull(i)?.let { p ->
            TimerSheet(
                p,
                onDismiss = { timerFor = null },
                onStart = { secs ->
                    timerFor = null
                    vm.request(i, Action.TIMER, secs)
                },
            )
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier, onOpenSettings: () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(plugIcon("power").vector, contentDescription = null, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text("No plugs configured", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text("Add the IP addresses of your plugs in the settings.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onOpenSettings) { Text("Configure…") }
    }
}

@Composable
private fun PlugCard(
    p: PlugUi,
    now: Long,
    pollSeconds: Int,
    onSwitch: (Boolean) -> Unit,
    onTimer: () -> Unit,
) {
    val st = p.status
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                plugIcon(p.config.icon).vector,
                contentDescription = null,
                modifier = Modifier.size(32.dp).alpha(if (p.on) 1f else 0.4f),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    p.config.name, style = MaterialTheme.typography.titleMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val small = MaterialTheme.typography.bodySmall
                val line1 = when {
                    st == null -> "Connecting…"
                    !st.ok -> "Unreachable – ${p.config.address}"
                    !st.on -> "Off · ${p.config.address}"
                    st.powerW != null -> "On · ${fmtWatts(st.powerW)}"
                    else -> "On"
                }
                Text(line1, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p.ok && p.on) {
                    val s = sessionText(p, now, pollSeconds)
                    if (s.isNotEmpty()) Text(s, style = small, maxLines = 2)
                }
                if (p.ok && p.timerActive) {
                    Text(
                        "⏱ " + timerText(p, now), style = small,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                if (st != null && st.error.isNotEmpty()) {
                    Text(
                        st.error, style = small, color = MaterialTheme.colorScheme.error,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (p.busy) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            IconButton(onClick = onTimer, enabled = p.ok && !p.busy) {
                Icon(
                    Icons.Filled.Timer,
                    contentDescription = if (p.on) "Switch off after…" else "Switch on for…",
                )
            }
            // shows the real state; it only moves when the plug confirms the change
            Switch(checked = p.on, onCheckedChange = onSwitch, enabled = p.ok && !p.busy)
        }
    }
}

@Composable
private fun ConfirmDialog(pd: Pending, name: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val mins = fmtMinutes(Math.round(pd.seconds / 60.0).toInt())
    val text = when (pd.action) {
        Action.ON -> if (pd.seconds > 0) "Switch on $name for $mins?" else "Switch on $name?"
        Action.OFF -> "Switch off $name?"
        Action.TIMER -> "Switch off $name in $mins?"
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (pd.action == Action.ON) "Switch on" else "Switch off") },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(if (pd.action == Action.ON) "Switch on" else "Switch off") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TimerSheet(p: PlugUi, onDismiss: () -> Unit, onStart: (Int) -> Unit) {
    var custom by remember { mutableStateOf("90") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp)) {
            Text(
                (if (p.on) "Switch off ${p.config.name} after" else "Switch on ${p.config.name} for"),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 30, 60, 120, 240).forEach { m ->
                    FilledTonalButton(onClick = { onStart(m * 60) }) { Text(fmtMinutes(m)) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = custom,
                    onValueChange = { v -> custom = v.filter { it.isDigit() }.take(4) },
                    label = { Text("Minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                val minutes = custom.toIntOrNull()
                Button(
                    onClick = { if (minutes != null) onStart(minutes * 60) },
                    enabled = minutes != null && minutes in 1..1440,
                ) { Text("Start") }
            }
            if (p.timerActive) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { onStart(0) }) { Text("Cancel timer") }
            }
        }
    }
}
