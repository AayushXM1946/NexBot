package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.BotCommand
import com.example.data.model.CommandOption
import com.example.data.repository.BotRepository
import com.example.ui.components.DiscordEmbedPreviewCard
import com.example.ui.theme.DiscordBlurple

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandBuilderDialog(
    initialCommand: BotCommand,
    botName: String,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (BotCommand) -> Unit
) {
    var name by remember { mutableStateOf(initialCommand.name) }
    var description by remember { mutableStateOf(initialCommand.description) }
    var commandType by remember { mutableStateOf(initialCommand.commandType) }
    var enabled by remember { mutableStateOf(initialCommand.enabled) }
    var ephemeral by remember { mutableStateOf(initialCommand.ephemeral) }
    var permission by remember { mutableStateOf(initialCommand.requiredPermission) }
    var cooldown by remember { mutableStateOf(initialCommand.cooldownSeconds.toString()) }
    var responseText by remember { mutableStateOf(initialCommand.responseText) }
    var useEmbed by remember { mutableStateOf(initialCommand.useEmbed) }
    var embedTitle by remember { mutableStateOf(initialCommand.embedTitle) }
    var embedDescription by remember { mutableStateOf(initialCommand.embedDescription) }
    var embedColorHex by remember { mutableStateOf(initialCommand.embedColorHex.ifBlank { "#5865F2" }) }
    var embedFooter by remember { mutableStateOf(initialCommand.embedFooter) }

    val options = remember { mutableStateListOf<CommandOption>().apply { addAll(initialCommand.options) } }
    var newOptName by remember { mutableStateOf("") }
    var newOptDesc by remember { mutableStateOf("") }
    var newOptType by remember { mutableStateOf("STRING") }
    var newOptRequired by remember { mutableStateOf(false) }

    val normalizedName = name.trim().lowercase().replace(" ", "_")
    val isNameValid = BotRepository.SLASH_NAME_REGEX.matches(normalizedName)
    val isDescValid = description.trim().length in 1..100

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Text(if (initialCommand.id.isBlank()) "New Slash Command" else "Edit /${initialCommand.name}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    label = { Text("Command Name (lowercase, no spaces)") },
                    prefix = { Text("/") },
                    isError = name.isNotEmpty() && !isNameValid,
                    supportingText = {
                        if (name.isNotEmpty() && !isNameValid) {
                            Text("Use 1-32 lowercase letters, numbers, '-' or '_'")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("command_name_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(100) },
                    label = { Text("Discord Slash Description (1-100 chars)") },
                    isError = description.isNotEmpty() && !isDescValid,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("command_description_input")
                )

                Text("Command Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("slash", "prefix", "hybrid").forEach { type ->
                        FilterChip(
                            selected = commandType == type,
                            onClick = { commandType = type },
                            label = { Text(type.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                Text("Required Permission", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("everyone", "moderator", "administrator", "owner").forEach { perm ->
                        FilterChip(
                            selected = permission == perm,
                            onClick = { permission = perm },
                            label = { Text(perm.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enabled", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ephemeral Reply (Private)", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = ephemeral, onCheckedChange = { ephemeral = it })
                }

                OutlinedTextField(
                    value = cooldown,
                    onValueChange = { cooldown = it.filter { c -> c.isDigit() } },
                    label = { Text("Cooldown (seconds)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = responseText,
                    onValueChange = { responseText = it.take(2000) },
                    label = { Text("Text Response") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("command_response_input")
                )

                // Slash Command Options
                Text("Slash Arguments (${options.size}/10)", style = MaterialTheme.typography.titleSmall)
                options.forEachIndexed { idx, opt ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${opt.name} (${opt.type}${if (opt.required) ", required" else ""})",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                Text(opt.description, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { options.removeAt(idx) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove option")
                            }
                        }
                    }
                }
                if (options.size < 10) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = newOptName,
                                onValueChange = { newOptName = it.take(32) },
                                label = { Text("Option Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = newOptDesc,
                                onValueChange = { newOptDesc = it.take(100) },
                                label = { Text("Option Description") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("STRING", "INTEGER", "USER", "CHANNEL", "ROLE", "BOOLEAN").forEach { t ->
                                    FilterChip(
                                        selected = newOptType == t,
                                        onClick = { newOptType = t },
                                        label = { Text(t, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = newOptRequired, onCheckedChange = { newOptRequired = it })
                                    Text("Required", style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(
                                    onClick = {
                                        val cleanOpt = newOptName.trim().lowercase().replace(" ", "_")
                                        if (BotRepository.SLASH_NAME_REGEX.matches(cleanOpt)) {
                                            options.add(
                                                CommandOption(
                                                    name = cleanOpt,
                                                    description = newOptDesc.trim().ifBlank { "Option parameter" },
                                                    type = newOptType,
                                                    required = newOptRequired
                                                )
                                            )
                                            newOptName = ""
                                            newOptDesc = ""
                                            newOptRequired = false
                                        }
                                    }
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Option")
                                }
                            }
                        }
                    }
                }

                // Rich Embed Config
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Attach Rich Embed", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = useEmbed, onCheckedChange = { useEmbed = it })
                }

                if (useEmbed) {
                    OutlinedTextField(
                        value = embedTitle,
                        onValueChange = { embedTitle = it.take(256) },
                        label = { Text("Embed Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = embedDescription,
                        onValueChange = { embedDescription = it.take(2000) },
                        label = { Text("Embed Description") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("#5865F2", "#38BDF8", "#22C55E", "#F59E0B", "#EF4444").forEach { hex ->
                            FilterChip(
                                selected = embedColorHex == hex,
                                onClick = { embedColorHex = hex },
                                label = { Text(hex, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = embedFooter,
                        onValueChange = { embedFooter = it.take(256) },
                        label = { Text("Embed Footer") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    DiscordEmbedPreviewCard(
                        title = embedTitle.ifBlank { "/$normalizedName" },
                        description = embedDescription.ifBlank { responseText },
                        colorHex = embedColorHex,
                        footer = embedFooter,
                        botName = botName,
                        ephemeral = ephemeral
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initialCommand.copy(
                            name = normalizedName,
                            description = description.trim(),
                            commandType = commandType,
                            enabled = enabled,
                            ephemeral = ephemeral,
                            requiredPermission = permission,
                            cooldownSeconds = cooldown.toLongOrNull() ?: 0L,
                            responseText = responseText,
                            useEmbed = useEmbed,
                            embedTitle = embedTitle,
                            embedDescription = embedDescription,
                            embedColorHex = embedColorHex,
                            embedFooter = embedFooter,
                            options = options.toList(),
                            syncedToDiscord = false
                        )
                    )
                },
                enabled = !isBusy && isNameValid && isDescValid,
                colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                modifier = Modifier.testTag("save_command_button")
            ) {
                Text("Save Command")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
        }
    )
}
