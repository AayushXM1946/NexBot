package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.BotInstance
import com.example.data.repository.GeneratedCommandDraft
import com.example.data.repository.GeneratedEmbedDraft
import com.example.data.repository.GeneratedWelcomeModDraft
import com.example.ui.components.DiscordEmbedPreviewCard
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DiscordBlurple
import com.example.ui.theme.LavenderGlow
import com.example.ui.viewmodel.AiGeneratorUiState
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiStudioScreen(
    botsState: UiState<List<BotInstance>>,
    commandState: AiGeneratorUiState<GeneratedCommandDraft>,
    embedState: AiGeneratorUiState<GeneratedEmbedDraft>,
    welcomeModState: AiGeneratorUiState<GeneratedWelcomeModDraft>,
    onGenerateCommand: (goal: String, botName: String) -> Unit,
    onGenerateEmbed: (topic: String, botName: String) -> Unit,
    onGenerateWelcomeMod: (vibe: String, botName: String) -> Unit,
    onApplyCommand: (BotInstance, GeneratedCommandDraft) -> Unit,
    onApplyEmbed: (BotInstance, GeneratedEmbedDraft) -> Unit,
    onApplyWelcomeMod: (BotInstance, GeneratedWelcomeModDraft) -> Unit
) {
    val bots = (botsState as? UiState.Success)?.data.orEmpty()
    var selectedBotId by remember(bots) { mutableStateOf(bots.firstOrNull()?.id ?: "") }
    val selectedBot = bots.firstOrNull { it.id == selectedBotId } ?: bots.firstOrNull()
    val targetBotName = selectedBot?.name ?: "NexBot"

    var selectedTab by remember { mutableIntStateOf(0) }
    var commandGoal by remember { mutableStateOf("") }
    var embedTopic by remember { mutableStateOf("") }
    var communityVibe by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        // Target Bot Picker
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = LavenderGlow, modifier = Modifier.size(18.dp))
                    Text("AI Bot Architect", style = MaterialTheme.typography.titleMedium)
                }
                if (bots.isEmpty()) {
                    Text(
                        "Connect a bot in My Bots to apply AI-generated commands and module configs directly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        bots.forEach { bot ->
                            FilterChip(
                                selected = selectedBot?.id == bot.id,
                                onClick = { selectedBotId = bot.id },
                                label = { Text(bot.name) }
                            )
                        }
                    }
                }
            }
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
            listOf("Command AI", "Embed AI", "Welcome & Mod").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, maxLines = 1) },
                    modifier = Modifier.testTag("ai_tab_$idx")
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    Text(
                        "Describe a slash command and NexBot will generate valid Discord options, cooldowns, permissions, and an embed response.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = commandGoal,
                        onValueChange = { commandGoal = it },
                        label = { Text("What should this command do?") },
                        placeholder = { Text("e.g., Timeout a member with duration and reason and log it") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_command_prompt_input")
                    )
                    Button(
                        onClick = { onGenerateCommand(commandGoal, targetBotName) },
                        enabled = commandState !is AiGeneratorUiState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("ai_generate_command_button")
                    ) {
                        if (commandState is AiGeneratorUiState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generate Slash Command")
                        }
                    }

                    when (commandState) {
                        is AiGeneratorUiState.Error -> AiErrorBanner(commandState.message)
                        is AiGeneratorUiState.Success -> {
                            val draft = commandState.data
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("/${draft.name}", style = MaterialTheme.typography.titleLarge, color = CyberCyan)
                                    Text(draft.description, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Permission: ${draft.requiredPermission} • Cooldown: ${draft.cooldownSeconds}s • ${draft.options.size} options",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (draft.useEmbed) {
                                        DiscordEmbedPreviewCard(
                                            title = draft.embedTitle,
                                            description = draft.embedDescription.ifBlank { draft.responseText },
                                            colorHex = draft.embedColorHex,
                                            footer = draft.embedFooter,
                                            botName = targetBotName,
                                            ephemeral = draft.ephemeral
                                        )
                                    }
                                    if (selectedBot != null) {
                                        Button(
                                            onClick = { onApplyCommand(selectedBot, draft) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("ai_apply_command_button")
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Apply to ${selectedBot.name}")
                                        }
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }

                1 -> {
                    Text(
                        "Design a polished Discord rich embed for server rules, patch notes, announcements, or verification panels.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = embedTopic,
                        onValueChange = { embedTopic = it },
                        label = { Text("Embed Topic") },
                        placeholder = { Text("e.g., Community rules & verification guidelines for a gaming Discord") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_embed_prompt_input")
                    )
                    Button(
                        onClick = { onGenerateEmbed(embedTopic, targetBotName) },
                        enabled = embedState !is AiGeneratorUiState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("ai_generate_embed_button")
                    ) {
                        if (embedState is AiGeneratorUiState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generate Rich Embed")
                        }
                    }

                    when (embedState) {
                        is AiGeneratorUiState.Error -> AiErrorBanner(embedState.message)
                        is AiGeneratorUiState.Success -> {
                            val draft = embedState.data
                            DiscordEmbedPreviewCard(
                                title = draft.title,
                                description = draft.description,
                                colorHex = draft.colorHex,
                                footer = draft.footer,
                                botName = targetBotName
                            )
                            if (selectedBot != null) {
                                Button(
                                    onClick = { onApplyEmbed(selectedBot, draft) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save as /${draft.suggestedCommandName} on ${selectedBot.name}")
                                }
                            }
                        }
                        else -> Unit
                    }
                }

                else -> {
                    Text(
                        "Generate a matching Welcome/Goodbye template plus Auto-Moderation filter presets tailored to your community.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = communityVibe,
                        onValueChange = { communityVibe = it },
                        label = { Text("Community Style & Rules") },
                        placeholder = { Text("e.g., Friendly indie developer & AI builders server") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_welcome_prompt_input")
                    )
                    Button(
                        onClick = { onGenerateWelcomeMod(communityVibe, targetBotName) },
                        enabled = welcomeModState !is AiGeneratorUiState.Loading,
                        colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("ai_generate_welcome_button")
                    ) {
                        if (welcomeModState is AiGeneratorUiState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generate Welcome & Auto-Mod")
                        }
                    }

                    when (welcomeModState) {
                        is AiGeneratorUiState.Error -> AiErrorBanner(welcomeModState.message)
                        is AiGeneratorUiState.Success -> {
                            val draft = welcomeModState.data
                            DiscordEmbedPreviewCard(
                                title = "Welcome to Our Server!",
                                description = draft.welcomeMessage,
                                colorHex = draft.embedColorHex,
                                footer = "Recommended slowmode: ${draft.slowmodeSeconds}s",
                                botName = targetBotName
                            )
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Moderation Advice", style = MaterialTheme.typography.titleSmall)
                                    Text(draft.moderationAdvice, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "Filter Keywords: ${draft.suggestedAutoModWords.joinToString(", ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberCyan
                                    )
                                    if (selectedBot != null) {
                                        Button(
                                            onClick = { onApplyWelcomeMod(selectedBot, draft) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Apply to ${selectedBot.name} Modules")
                                        }
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun AiErrorBanner(message: String) {
    Surface(
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(12.dp)
        )
    }
}
