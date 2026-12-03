// SPDX-FileCopyrightText: 2026 Sergio Davies <sergio.davies@gmail.com>
// SPDX-License-Identifier: CC-BY-NC-SA-4.0
package io.github.sergiodavies.hs110plugs.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.sergiodavies.hs110plugs.MAX_PLUGS
import io.github.sergiodavies.hs110plugs.PlugConfig
import io.github.sergiodavies.hs110plugs.newPlug
import io.github.sergiodavies.hs110plugs.plugsFromJson
import io.github.sergiodavies.hs110plugs.plugsToJson
import io.github.sergiodavies.hs110plugs.validAddress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    initial: List<PlugConfig>,
    initialPollSeconds: Int,
    onSave: (List<PlugConfig>, Int) -> Unit,
    onCancel: () -> Unit,
) {
    val plugs = remember {
        mutableStateListOf<PlugConfig>().apply { addAll(initial.ifEmpty { listOf(newPlug(1)) }) }
    }
    var poll by remember { mutableStateOf(initialPollSeconds.toString()) }
    var menu by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    val pollValue = poll.toIntOrNull()
    val pollOk = pollValue != null && pollValue in 3..600
    val allValid = pollOk && plugs.all { validAddress(it.address) && it.name.isNotBlank() }

    fun resize(n: Int) {
        while (plugs.size < n) plugs.add(newPlug(plugs.size + 1))
        while (plugs.size > n) plugs.removeAt(plugs.size - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, contentDescription = "Discard changes") }
                },
                actions = {
                    TextButton(
                        onClick = { if (pollValue != null) onSave(plugs.toList(), pollValue) },
                        enabled = allValid,
                    ) { Text("Save") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Copy settings as JSON") },
                                onClick = {
                                    menu = false
                                    clipboard.setText(AnnotatedString(plugsToJson(plugs)))
                                    Toast.makeText(context, "Plug list copied", Toast.LENGTH_SHORT).show()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Import JSON (e.g. from Plasma)…") },
                                onClick = { menu = false; importing = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Number of plugs", Modifier.weight(1f))
                            IconButton(onClick = { resize(plugs.size - 1) }, enabled = plugs.size > 1) {
                                Icon(Icons.Filled.Remove, contentDescription = "Fewer plugs")
                            }
                            Text("${plugs.size}", style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { resize(plugs.size + 1) }, enabled = plugs.size < MAX_PLUGS) {
                                Icon(Icons.Filled.Add, contentDescription = "More plugs")
                            }
                        }
                        OutlinedTextField(
                            value = poll,
                            onValueChange = { v -> poll = v.filter { it.isDigit() }.take(3) },
                            label = { Text("Refresh every (s)") },
                            isError = !pollOk,
                            supportingText = { if (!pollOk) Text("3 to 600 seconds") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            itemsIndexed(plugs) { i, cfg ->
                PlugEditor(
                    index = i,
                    cfg = cfg,
                    count = plugs.size,
                    onChange = { plugs[i] = it },
                    onMove = { to ->
                        if (to in plugs.indices) {
                            val item = plugs.removeAt(i)
                            plugs.add(to, item)
                        }
                    },
                    onRemove = { if (plugs.size > 1) plugs.removeAt(i) },
                )
            }
        }
    }

    if (importing) {
        ImportDialog(
            onDismiss = { importing = false },
            onImport = { list ->
                importing = false
                plugs.clear()
                plugs.addAll(list.ifEmpty { listOf(newPlug(1)) })
            },
        )
    }
}

@Composable
private fun PlugEditor(
    index: Int,
    cfg: PlugConfig,
    count: Int,
    onChange: (PlugConfig) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    var iconMenu by remember { mutableStateOf(false) }
    val addrOk = validAddress(cfg.address)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Plug ${index + 1}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(onClick = { onMove(index - 1) }, enabled = index > 0) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                }
                IconButton(onClick = { onMove(index + 1) }, enabled = index < count - 1) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                }
                IconButton(onClick = onRemove, enabled = count > 1) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove")
                }
            }
            OutlinedTextField(
                value = cfg.name,
                onValueChange = { onChange(cfg.copy(name = it)) },
                label = { Text("Name") },
                singleLine = true,
                isError = cfg.name.isBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = cfg.address,
                onValueChange = { onChange(cfg.copy(address = it.trim())) },
                label = { Text("IP address") },
                placeholder = { Text("10.0.0.9") },
                singleLine = true,
                isError = !addrOk,
                supportingText = { if (!addrOk) Text("Enter the plug's IP address or host name") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Icon", Modifier.width(96.dp))
                Box {
                    val current = plugIcon(cfg.icon)
                    OutlinedButton(onClick = { iconMenu = true }) {
                        Icon(current.vector, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(current.label)
                    }
                    DropdownMenu(expanded = iconMenu, onDismissRequest = { iconMenu = false }) {
                        PLUG_ICONS.forEach { ic ->
                            DropdownMenuItem(
                                text = { Text(ic.label) },
                                leadingIcon = { Icon(ic.vector, contentDescription = null) },
                                onClick = {
                                    iconMenu = false
                                    onChange(cfg.copy(icon = ic.key))
                                },
                            )
                        }
                    }
                }
            }
            CheckRow("Confirm before switching on", cfg.confirmOn) { onChange(cfg.copy(confirmOn = it)) }
            CheckRow("Confirm before switching off", cfg.confirmOff) { onChange(cfg.copy(confirmOff = it)) }
            OutlinedTextField(
                value = if (cfg.timerMinutes == 0) "" else cfg.timerMinutes.toString(),
                onValueChange = { v ->
                    val n = v.filter { it.isDigit() }.take(4).toIntOrNull() ?: 0
                    onChange(cfg.copy(timerMinutes = n.coerceIn(0, 1440)))
                },
                label = { Text("Switch on for (minutes)") },
                placeholder = { Text("No limit") },
                supportingText = { Text("Used by the switch. Empty = stays on until switched off.") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label)
    }
}

@Composable
private fun ImportDialog(onDismiss: () -> Unit, onImport: (List<PlugConfig>) -> Unit) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import plug list") },
        text = {
            Column {
                Text(
                    "Paste a plug list copied from this app, or the value of plugsJson from the Plasma " +
                        "widget (in ~/.config/plasma-org.kde.plasma.desktop-appletsrc). " +
                        "This replaces the current list.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; error = null },
                    label = { Text("JSON") },
                    isError = error != null,
                    supportingText = { error?.let { Text(it) } },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val raw = text.trim().removePrefix("plugsJson=")
                try {
                    onImport(plugsFromJson(raw))
                } catch (e: Exception) {
                    error = "Not a valid plug list"
                }
            }) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
