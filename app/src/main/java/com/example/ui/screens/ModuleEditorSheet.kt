package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.BotModuleConfig
import com.example.data.model.BotModuleType
import com.example.ui.components.DiscordEmbedPreviewCard
import com.example.ui.theme.DiscordBlurple

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModuleEditorDialog(
    module: BotModuleConfig,
    botName: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (BotModuleConfig) -> Unit
) {
    val moduleType = BotModuleType.fromId(module.moduleType)
    var enabled by remember { mutableStateOf(module.enabled) }
    val settings = remember { mutableStateMapOf<String, String>().apply { putAll(module.settings) } }
    val listItems = remember { mutableStateListOf<String>().apply { addAll(module.listItems) } }
    var newListItem by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("${moduleType.title} Settings") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Module", style = MaterialTheme.typography.titleSmall)
                        Text(
                            moduleType.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        modifier = Modifier.testTag("module_enable_switch")
                    )
                }

                when (moduleType) {
                    BotModuleType.MODERATION -> {
                        ModuleBooleanRow(
                            label = "Anti-Spam Protection",
                            checked = settings["antiSpam"] == "true",
                            onCheckedChange = { settings["antiSpam"] = it.toString() }
                        )
                        ModuleBooleanRow(
                            label = "Anti-Invite & Link Filter",
                            checked = settings["antiLink"] == "true",
                            onCheckedChange = { settings["antiLink"] = it.toString() }
                        )
                        ModuleBooleanRow(
                            label = "Anti-Raid Lockdown",
                            checked = settings["antiRaid"] == "true",
                            onCheckedChange = { settings["antiRaid"] = it.toString() }
                        )
                        OutlinedTextField(
                            value = settings["slowmodeSeconds"] ?: "5",
                            onValueChange = { settings["slowmodeSeconds"] = it.filter { c -> c.isDigit() } },
                            label = { Text("Default Slowmode (seconds)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["warnThreshold"] ?: "3",
                            onValueChange = { settings["warnThreshold"] = it.filter { c -> c.isDigit() } },
                            label = { Text("Auto-Timeout Warn Threshold") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["logChannel"] ?: "#mod-logs",
                            onValueChange = { settings["logChannel"] = it },
                            label = { Text("Moderation Log Channel") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ListEditorSection(
                            title = "Filtered Words & Domains",
                            items = listItems,
                            newItem = newListItem,
                            onNewItemChange = { newListItem = it },
                            onAdd = {
                                if (newListItem.isNotBlank() && listItems.size < 30) {
                                    listItems.add(newListItem.trim())
                                    newListItem = ""
                                }
                            },
                            onRemove = { listItems.remove(it) }
                        )
                    }

                    BotModuleType.WELCOME -> {
                        OutlinedTextField(
                            value = settings["channelName"] ?: "#welcome",
                            onValueChange = { settings["channelName"] = it },
                            label = { Text("Welcome Channel") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["welcomeMessage"] ?: "",
                            onValueChange = { settings["welcomeMessage"] = it },
                            label = { Text("Welcome Message ({user}, {server}, {member_count})") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["goodbyeMessage"] ?: "",
                            onValueChange = { settings["goodbyeMessage"] = it },
                            label = { Text("Goodbye Message") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ModuleBooleanRow(
                            label = "Send as Rich Embed",
                            checked = settings["useEmbed"] != "false",
                            onCheckedChange = { settings["useEmbed"] = it.toString() }
                        )
                        Text("Embed Accent Color", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("#5865F2", "#38BDF8", "#22C55E", "#A78BFA", "#F59E0B").forEach { hex ->
                                FilterChip(
                                    selected = (settings["embedColor"] ?: "#5865F2") == hex,
                                    onClick = { settings["embedColor"] = hex },
                                    label = { Text(hex, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        if (settings["useEmbed"] != "false") {
                            DiscordEmbedPreviewCard(
                                title = "Welcome to Our Server!",
                                description = (settings["welcomeMessage"] ?: "Welcome {user}!")
                                    .replace("{user}", "@Alex")
                                    .replace("{server}", "NexBot Community")
                                    .replace("{member_count}", "428"),
                                colorHex = settings["embedColor"] ?: "#5865F2",
                                footer = "Joined ${settings["channelName"] ?: "#welcome"}",
                                botName = botName
                            )
                        }
                        ListEditorSection(
                            title = "Autoroles on Join",
                            items = listItems,
                            newItem = newListItem,
                            onNewItemChange = { newListItem = it },
                            onAdd = {
                                if (newListItem.isNotBlank() && listItems.size < 30) {
                                    listItems.add(newListItem.trim())
                                    newListItem = ""
                                }
                            },
                            onRemove = { listItems.remove(it) }
                        )
                    }

                    BotModuleType.LEVELING -> {
                        OutlinedTextField(
                            value = settings["xpPerMessage"] ?: "20",
                            onValueChange = { settings["xpPerMessage"] = it.filter { c -> c.isDigit() } },
                            label = { Text("XP Per Message") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["cooldownSeconds"] ?: "60",
                            onValueChange = { settings["cooldownSeconds"] = it.filter { c -> c.isDigit() } },
                            label = { Text("XP Cooldown (seconds)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["levelUpChannel"] ?: "#bot-commands",
                            onValueChange = { settings["levelUpChannel"] = it },
                            label = { Text("Level-Up Announcement Channel") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ModuleBooleanRow(
                            label = "Announce Level-Ups",
                            checked = settings["announceLevelUp"] != "false",
                            onCheckedChange = { settings["announceLevelUp"] = it.toString() }
                        )
                    }

                    BotModuleType.ECONOMY -> {
                        OutlinedTextField(
                            value = settings["currencyName"] ?: "NexCoins",
                            onValueChange = { settings["currencyName"] = it },
                            label = { Text("Currency Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["currencySymbol"] ?: "◈",
                            onValueChange = { settings["currencySymbol"] = it.take(4) },
                            label = { Text("Symbol") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["dailyReward"] ?: "100",
                            onValueChange = { settings["dailyReward"] = it.filter { c -> c.isDigit() } },
                            label = { Text("Daily Reward") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["weeklyReward"] ?: "750",
                            onValueChange = { settings["weeklyReward"] = it.filter { c -> c.isDigit() } },
                            label = { Text("Weekly Reward") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ListEditorSection(
                            title = "Shop Rewards",
                            items = listItems,
                            newItem = newListItem,
                            onNewItemChange = { newListItem = it },
                            onAdd = {
                                if (newListItem.isNotBlank() && listItems.size < 30) {
                                    listItems.add(newListItem.trim())
                                    newListItem = ""
                                }
                            },
                            onRemove = { listItems.remove(it) }
                        )
                    }

                    BotModuleType.TICKETS -> {
                        OutlinedTextField(
                            value = settings["panelTitle"] ?: "Need Help? Open a Ticket",
                            onValueChange = { settings["panelTitle"] = it },
                            label = { Text("Ticket Panel Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["buttonLabel"] ?: "Create Ticket",
                            onValueChange = { settings["buttonLabel"] = it },
                            label = { Text("Panel Button Label") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["staffRole"] ?: "@Support",
                            onValueChange = { settings["staffRole"] = it },
                            label = { Text("Assigned Staff Role") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        ModuleBooleanRow(
                            label = "Save Ticket Transcripts",
                            checked = settings["saveTranscripts"] != "false",
                            onCheckedChange = { settings["saveTranscripts"] = it.toString() }
                        )
                        ListEditorSection(
                            title = "Ticket Categories",
                            items = listItems,
                            newItem = newListItem,
                            onNewItemChange = { newListItem = it },
                            onAdd = {
                                if (newListItem.isNotBlank() && listItems.size < 30) {
                                    listItems.add(newListItem.trim())
                                    newListItem = ""
                                }
                            },
                            onRemove = { listItems.remove(it) }
                        )
                    }

                    BotModuleType.GIVEAWAYS -> {
                        OutlinedTextField(
                            value = settings["defaultDurationHours"] ?: "24",
                            onValueChange = { settings["defaultDurationHours"] = it.filter { c -> c.isDigit() } },
                            label = { Text("Default Duration (hours)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = settings["defaultWinners"] ?: "1",
                            onValueChange = { settings["defaultWinners"] = it.filter { c -> c.isDigit() } },
                            label = { Text("Default Winner Count") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val computedSummary = buildModuleSummary(moduleType, enabled, settings, listItems)
                    onSave(
                        module.copy(
                            enabled = enabled,
                            summary = computedSummary,
                            settings = settings.toMap(),
                            listItems = listItems.toList()
                        )
                    )
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                modifier = Modifier.testTag("save_module_button")
            ) {
                Text("Save Module")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
        }
    )
}

@Composable
private fun ModuleBooleanRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListEditorSection(
    title: String,
    items: List<String>,
    newItem: String,
    onNewItemChange: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newItem,
                onValueChange = onNewItemChange,
                placeholder = { Text("Add entry...") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = "Add")
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { item ->
                InputChip(
                    selected = false,
                    onClick = { onRemove(item) },
                    label = { Text(item, style = MaterialTheme.typography.bodySmall) },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Remove $item",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }
    }
}

private fun buildModuleSummary(
    type: BotModuleType,
    enabled: Boolean,
    settings: Map<String, String>,
    listItems: List<String>
): String {
    if (!enabled) return "Disabled • Saved configuration ready"
    return when (type) {
        BotModuleType.MODERATION ->
            "Slowmode ${settings["slowmodeSeconds"] ?: "5"}s • ${listItems.size} word filters"
        BotModuleType.WELCOME ->
            "Active in ${settings["channelName"] ?: "#welcome"} • ${listItems.size} autoroles"
        BotModuleType.LEVELING ->
            "${settings["xpPerMessage"] ?: "20"} XP/msg (${settings["cooldownSeconds"] ?: "60"}s cooldown)"
        BotModuleType.ECONOMY ->
            "${settings["currencyName"] ?: "Coins"} • Daily ${settings["dailyReward"] ?: "100"}"
        BotModuleType.TICKETS ->
            "${listItems.size} categories • ${settings["staffRole"] ?: "@Support"}"
        BotModuleType.GIVEAWAYS ->
            "${settings["defaultDurationHours"] ?: "24"}h duration • ${settings["defaultWinners"] ?: "1"} winner(s)"
    }.take(250)
}
