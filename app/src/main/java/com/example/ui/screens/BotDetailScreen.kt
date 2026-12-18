package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BotCommand
import com.example.data.model.BotInstance
import com.example.data.model.BotModuleConfig
import com.example.data.model.BotModuleType
import com.example.data.model.ConfigSnapshot
import com.example.data.model.DiscordSlashCommandResponse
import com.example.data.repository.BotRepository
import com.example.ui.components.BotAvatarImage
import com.example.ui.components.VerificationStatusPill
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DiscordBlurple
import com.example.ui.theme.StatusOnline
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BotDetailScreen(
    botState: UiState<BotInstance?>,
    modulesState: UiState<List<BotModuleConfig>>,
    commandsState: UiState<List<BotCommand>>,
    snapshotsState: UiState<List<ConfigSnapshot>>,
    liveDiscordCommands: List<DiscordSlashCommandResponse>,
    isBusy: Boolean,
    userId: String,
    onBack: () -> Unit,
    onReverify: (BotInstance) -> Unit,
    onRotateToken: (BotInstance, String) -> Unit,
    onUpdateIdentity: (name: String, desc: String, prefix: String, status: String, actType: String, actText: String) -> Unit,
    onSaveModule: (BotModuleConfig) -> Unit,
    onSaveCommand: (BotCommand, () -> Unit) -> Unit,
    onDeleteCommand: (String) -> Unit,
    onPublishCommands: (BotInstance, List<BotCommand>) -> Unit,
    onFetchLiveCommands: (BotInstance) -> Unit,
    onCreateSnapshot: (BotInstance, String, List<BotModuleConfig>, List<BotCommand>) -> Unit,
    onExportJson: (BotInstance, List<BotModuleConfig>, List<BotCommand>) -> String,
    onImportJson: (String) -> Unit,
    onDeleteBot: () -> Unit
) {
    val bot = (botState as? UiState.Success)?.data
    val modules = (modulesState as? UiState.Success)?.data.orEmpty()
    val commands = (commandsState as? UiState.Success)?.data.orEmpty()
    val snapshots = (snapshotsState as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingModule by remember { mutableStateOf<BotModuleConfig?>(null) }
    var editingCommand by remember { mutableStateOf<BotCommand?>(null) }
    var showRotateTokenDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf<String?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showSnapshotDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = bot?.name ?: "Bot Studio",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("bot_detail_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (bot != null) {
                        IconButton(onClick = { onReverify(bot) }, enabled = !isBusy) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Verify with Discord")
                        }
                        IconButton(onClick = { showDeleteConfirm = true }, enabled = !isBusy) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Delete bot",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (botState is UiState.Loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        if (bot == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = (botState as? UiState.Error)?.message ?: "Bot not found.",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val tabs = listOf("Overview", "Identity", "Modules", "Commands")
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, maxLines = 1) },
                        modifier = Modifier.testTag("bot_tab_${label.lowercase()}")
                    )
                }
            }

            when (selectedTab) {
                0 -> BotOverviewTab(
                    bot = bot,
                    modules = modules,
                    commands = commands,
                    snapshots = snapshots,
                    isBusy = isBusy,
                    onReverify = { onReverify(bot) },
                    onRotateToken = { showRotateTokenDialog = true },
                    onSaveSnapshot = { showSnapshotDialog = true },
                    onExportConfig = { showExportDialog = onExportJson(bot, modules, commands) },
                    onImportConfig = { showImportDialog = true }
                )

                1 -> BotIdentityTab(
                    bot = bot,
                    isBusy = isBusy,
                    onSaveIdentity = onUpdateIdentity
                )

                2 -> BotModulesTab(
                    bot = bot,
                    modules = modules,
                    userId = userId,
                    onToggleQuick = { mod, checked ->
                        onSaveModule(mod.copy(enabled = checked))
                    },
                    onEditModule = { editingModule = it }
                )

                3 -> BotCommandsTab(
                    bot = bot,
                    commands = commands,
                    liveCommands = liveDiscordCommands,
                    isBusy = isBusy,
                    onNewCommand = {
                        editingCommand = BotCommand(
                            userId = userId,
                            botId = bot.id,
                            name = "",
                            description = "",
                            embedFooter = "${bot.name} • NexBot"
                        )
                    },
                    onEditCommand = { editingCommand = it },
                    onDeleteCommand = onDeleteCommand,
                    onPublishToDiscord = { onPublishCommands(bot, commands) },
                    onRefreshLiveCommands = { onFetchLiveCommands(bot) }
                )
            }
        }
    }

    editingModule?.let { mod ->
        ModuleEditorDialog(
            module = mod,
            botName = bot?.name ?: "NexBot",
            isBusy = isBusy,
            onDismiss = { editingModule = null },
            onSave = { updated ->
                onSaveModule(updated)
                editingModule = null
            }
        )
    }

    editingCommand?.let { cmd ->
        CommandBuilderDialog(
            initialCommand = cmd,
            botName = bot?.name ?: "NexBot",
            isBusy = isBusy,
            onDismiss = { editingCommand = null },
            onSave = { updated ->
                onSaveCommand(updated) { editingCommand = null }
            }
        )
    }

    if (showRotateTokenDialog && bot != null) {
        var newToken by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRotateTokenDialog = false },
            title = { Text("Rotate / Update Bot Token") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the refreshed token from Discord Developer Portal for ${bot.name}. It will be verified and encrypted in Android Keystore.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = newToken,
                        onValueChange = { newToken = it },
                        label = { Text("New Bot Token") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRotateToken(bot, newToken)
                        showRotateTokenDialog = false
                    },
                    enabled = newToken.trim().length >= 20
                ) { Text("Verify & Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRotateTokenDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSnapshotDialog && bot != null) {
        var label by remember { mutableStateOf("Config Backup") }
        AlertDialog(
            onDismissRequest = { showSnapshotDialog = false },
            title = { Text("Save Version Snapshot") },
            text = {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(100) },
                    label = { Text("Snapshot Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateSnapshot(bot, label, modules, commands)
                        showSnapshotDialog = false
                    }
                ) { Text("Save Snapshot") }
            },
            dismissButton = {
                TextButton(onClick = { showSnapshotDialog = false }) { Text("Cancel") }
            }
        )
    }

    showExportDialog?.let { exportedJson ->
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { showExportDialog = null },
            title = { Text("Bot Configuration JSON") },
            text = {
                OutlinedTextField(
                    value = exportedJson,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 12,
                    textStyle = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(exportedJson))
                        showExportDialog = null
                    }
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy JSON")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = null }) { Text("Close") }
            }
        )
    }

    if (showImportDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Bot Configuration JSON") },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    label = { Text("Paste exported NexBot JSON") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportJson(jsonInput)
                        showImportDialog = false
                    },
                    enabled = jsonInput.trim().startsWith("{")
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm && bot != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${bot.name}?") },
            text = { Text("This deletes the bot workspace, module configs, and encrypted device token.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteBot()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotOverviewTab(
    bot: BotInstance,
    modules: List<BotModuleConfig>,
    commands: List<BotCommand>,
    snapshots: List<ConfigSnapshot>,
    isBusy: Boolean,
    onReverify: () -> Unit,
    onRotateToken: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onExportConfig: () -> Unit,
    onImportConfig: () -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BotAvatarImage(bot.avatarUrl, bot.name, sizeDp = 60)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bot.name, style = MaterialTheme.typography.titleLarge)
                            Text("App ID: ${bot.applicationId}", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                            Text("Token: ${bot.tokenHint} (Keystore AES-GCM)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    VerificationStatusPill(status = bot.verificationStatus)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onReverify,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verify Live")
                        }
                        OutlinedButton(
                            onClick = onRotateToken,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Rotate Token")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val invite = BotRepository.buildBotInviteUrl(bot.applicationId, 274877975558L)
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(invite)))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Invite ${bot.name} to a Discord Server")
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Invited Servers (${bot.guildCount})", style = MaterialTheme.typography.titleMedium)
                    if (bot.guildNames.isEmpty()) {
                        Text(
                            "No guilds detected yet. Invite your bot to a server and tap Verify Live.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            bot.guildNames.forEach { guild ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Text(
                                        text = guild,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Configuration Backups & Portability", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Export your bot's modules (${modules.size}) and commands (${commands.size}) for a 24/7 Node.js/discord.js runtime, or save a cloud snapshot.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onSaveSnapshot, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Snapshot")
                        }
                        OutlinedButton(onClick = onExportConfig, modifier = Modifier.weight(1f)) {
                            Text("Export JSON")
                        }
                        OutlinedButton(onClick = onImportConfig, modifier = Modifier.weight(1f)) {
                            Text("Import")
                        }
                    }
                    if (snapshots.isNotEmpty()) {
                        Text("Recent Snapshots", style = MaterialTheme.typography.labelMedium)
                        snapshots.take(3).forEach { snap ->
                            Text(
                                text = "• ${snap.label} (${snap.moduleCount} modules, ${snap.commandCount} cmds)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BotIdentityTab(
    bot: BotInstance,
    isBusy: Boolean,
    onSaveIdentity: (String, String, String, String, String, String) -> Unit
) {
    var name by remember(bot.id, bot.name) { mutableStateOf(bot.name) }
    var description by remember(bot.id, bot.description) { mutableStateOf(bot.description) }
    var prefix by remember(bot.id, bot.prefix) { mutableStateOf(bot.prefix) }
    var presenceStatus by remember(bot.id, bot.presenceStatus) { mutableStateOf(bot.presenceStatus) }
    var activityType by remember(bot.id, bot.activityType) { mutableStateOf(bot.activityType) }
    var activityText by remember(bot.id, bot.activityText) { mutableStateOf(bot.activityText) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Customize your bot's studio identity, command prefix, and presence template.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(100) },
            label = { Text("Bot Display Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = description,
            onValueChange = { description = it.take(400) },
            label = { Text("Bot Bio / Description") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = prefix,
            onValueChange = { prefix = it.take(10) },
            label = { Text("Legacy Prefix") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Presence Status", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("online", "idle", "dnd", "invisible").forEach { st ->
                FilterChip(
                    selected = presenceStatus == st,
                    onClick = { presenceStatus = st },
                    label = { Text(st.uppercase()) }
                )
            }
        }

        Text("Activity Type", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("playing", "watching", "listening", "competing", "none").forEach { act ->
                FilterChip(
                    selected = activityType == act,
                    onClick = { activityType = act },
                    label = { Text(act.replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        if (activityType != "none") {
            OutlinedTextField(
                value = activityText,
                onValueChange = { activityText = it.take(128) },
                label = { Text("Activity Text") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            onClick = { onSaveIdentity(name, description, prefix, presenceStatus, activityType, activityText) },
            enabled = !isBusy && name.isNotBlank() && prefix.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("save_bot_identity_button")
        ) {
            Text("Save Identity & Presence")
        }
    }
}

@Composable
private fun BotModulesTab(
    bot: BotInstance,
    modules: List<BotModuleConfig>,
    userId: String,
    onToggleQuick: (BotModuleConfig, Boolean) -> Unit,
    onEditModule: (BotModuleConfig) -> Unit
) {
    val byType = remember(modules) { modules.associateBy { it.moduleType } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(BotModuleType.entries, key = { it.id }) { type ->
            val mod = byType[type.id] ?: BotModuleConfig(
                id = type.id,
                userId = userId,
                botId = bot.id,
                moduleType = type.id,
                enabled = false,
                summary = type.defaultSummary
            )
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEditModule(mod) }
                    .testTag("module_card_${type.id}"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                ),
                border = BorderStroke(
                    1.dp,
                    if (mod.enabled) DiscordBlurple.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(type.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = mod.summary.ifBlank { type.subtitle },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                Icons.Filled.Tune,
                                contentDescription = null,
                                tint = CyberCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("Tap to configure", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                        }
                    }
                    Switch(
                        checked = mod.enabled,
                        onCheckedChange = { onToggleQuick(mod, it) },
                        modifier = Modifier.testTag("module_switch_${type.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun BotCommandsTab(
    bot: BotInstance,
    commands: List<BotCommand>,
    liveCommands: List<DiscordSlashCommandResponse>,
    isBusy: Boolean,
    onNewCommand: () -> Unit,
    onEditCommand: (BotCommand) -> Unit,
    onDeleteCommand: (String) -> Unit,
    onPublishToDiscord: () -> Unit,
    onRefreshLiveCommands: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onNewCommand,
                    colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("new_command_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Command")
                }
                FilledTonalButton(
                    onClick = onPublishToDiscord,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("publish_commands_button")
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Publish Live")
                }
            }
        }

        if (commands.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = "No commands created yet. Tap New Command or generate one in AI Studio.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(commands, key = { it.id }) { cmd ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditCommand(cmd) }
                        .testTag("command_card_${cmd.name}"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "/${cmd.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CyberCyan
                                )
                                Surface(
                                    color = if (cmd.syncedToDiscord) StatusOnline.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (cmd.syncedToDiscord) "Synced" else "Draft",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (cmd.syncedToDiscord) StatusOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = cmd.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${cmd.options.size} options • ${cmd.requiredPermission} • ${cmd.cooldownSeconds}s cooldown",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onEditCommand(cmd) }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit /${cmd.name}")
                        }
                        IconButton(onClick = { onDeleteCommand(cmd.id) }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Delete /${cmd.name}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Live on Discord (${liveCommands.size})", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = onRefreshLiveCommands) { Text("Fetch Live") }
                    }
                    if (liveCommands.isEmpty()) {
                        Text(
                            text = "Tap Fetch Live to inspect currently registered global slash commands on Discord for ${bot.name}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        liveCommands.forEach { live ->
                            Text(
                                text = "• /${live.name} — ${live.description}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
