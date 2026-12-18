package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BotInstance
import com.example.data.repository.BotRepository
import com.example.ui.components.BotAvatarImage
import com.example.ui.components.VerificationStatusPill
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DiscordBlurple
import com.example.ui.viewmodel.UiState

@Composable
fun BotsScreen(
    botsState: UiState<List<BotInstance>>,
    isBusy: Boolean,
    showConnectModalInitially: Boolean = false,
    onDismissInitialModal: () -> Unit = {},
    onConnectBot: (token: String, prefix: String, onDone: (BotInstance) -> Unit) -> Unit,
    onReverifyBot: (BotInstance) -> Unit,
    onDeleteBot: (String) -> Unit,
    onOpenBot: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var showConnectDialog by remember(showConnectModalInitially) { mutableStateOf(showConnectModalInitially) }
    var showCreateGuideDialog by remember { mutableStateOf(false) }
    var botToDelete by remember { mutableStateOf<BotInstance?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { showConnectDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("bots_connect_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Connect Bot")
            }
            FilledTonalButton(
                onClick = { showCreateGuideDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("bots_create_guide_button")
            ) {
                Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Create Guide")
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search bots by name or App ID") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("bots_search_input")
        )

        Spacer(modifier = Modifier.height(8.dp))

        when (botsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.padding(16.dp)) {
                    Text(botsState.message, color = MaterialTheme.colorScheme.error)
                }
            }
            is UiState.Success -> {
                val filtered = remember(botsState.data, searchQuery) {
                    if (searchQuery.isBlank()) botsState.data
                    else botsState.data.filter {
                        it.name.contains(searchQuery, ignoreCase = true) ||
                            it.applicationId.contains(searchQuery, ignoreCase = true)
                    }
                }
                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (botsState.data.isEmpty()) "No bots connected yet" else "No matching bots",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Use Connect Bot to verify a Discord bot token or open Create Guide to set up a new application.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filtered, key = { it.id }) { bot ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenBot(bot.id) }
                                    .testTag("bot_list_item_${bot.id}"),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        BotAvatarImage(avatarUrl = bot.avatarUrl, name = bot.name, sizeDp = 50)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = bot.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "App ID: ${bot.applicationId}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = CyberCyan
                                            )
                                            Text(
                                                text = "${bot.guildCount} servers • Token ${bot.tokenHint}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        VerificationStatusPill(status = bot.verificationStatus)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onReverifyBot(bot) },
                                                enabled = !isBusy
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Refresh,
                                                    contentDescription = "Verify live with Discord"
                                                )
                                            }
                                            IconButton(
                                                onClick = { botToDelete = bot },
                                                enabled = !isBusy
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.DeleteOutline,
                                                    contentDescription = "Delete bot",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConnectDialog) {
        ConnectBotDialog(
            isBusy = isBusy,
            onDismiss = {
                showConnectDialog = false
                onDismissInitialModal()
            },
            onConfirm = { token, prefix ->
                onConnectBot(token, prefix) { created ->
                    showConnectDialog = false
                    onDismissInitialModal()
                    onOpenBot(created.id)
                }
            }
        )
    }

    if (showCreateGuideDialog) {
        CreateBotGuideDialog(
            onDismiss = { showCreateGuideDialog = false },
            onReadyToConnect = {
                showCreateGuideDialog = false
                showConnectDialog = true
            }
        )
    }

    botToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { botToDelete = null },
            title = { Text("Delete ${target.name}?") },
            text = {
                Text("This removes ${target.name}, its module configs, command drafts, and on-device encrypted token from NexBot Studio. Your Discord application in the Developer Portal is untouched.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteBot(target.id)
                        botToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { botToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ConnectBotDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (token: String, prefix: String) -> Unit
) {
    var tokenInput by remember { mutableStateOf("") }
    var prefixInput by remember { mutableStateOf("!") }
    var revealToken by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Key, contentDescription = null, tint = CyberCyan)
                Text("Connect Existing Bot")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "NexBot verifies your token directly against Discord's official API, fetches your bot profile and invited servers, and encrypts the token strictly in Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Discord Bot Token") },
                    placeholder = { Text("Paste official Bot token...") },
                    singleLine = true,
                    visualTransformation = if (revealToken) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealToken = !revealToken }) {
                            Icon(
                                imageVector = if (revealToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (revealToken) "Hide token" else "Show token"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_bot_token_input")
                )
                OutlinedTextField(
                    value = prefixInput,
                    onValueChange = { prefixInput = it.take(10) },
                    label = { Text("Default Prefix") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_bot_prefix_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(tokenInput, prefixInput) },
                enabled = !isBusy && tokenInput.trim().length >= 20,
                colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                modifier = Modifier.testTag("connect_bot_submit_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("Verify & Connect")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
        }
    )
}

@Composable
fun CreateBotGuideDialog(
    onDismiss: () -> Unit,
    onReadyToConnect: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var appId by remember { mutableStateOf("") }

    val permissions = remember {
        listOf(
            "Send Messages" to 2048L,
            "Embed Links" to 16384L,
            "Manage Messages" to 8192L,
            "Kick Members" to 2L,
            "Ban Members" to 4L,
            "Manage Roles" to 268435456L,
            "Manage Channels" to 16L,
            "Read Message History" to 65536L
        )
    }
    val selectedPerms = remember {
        mutableStateMapOf(
            "Send Messages" to true,
            "Embed Links" to true,
            "Read Message History" to true
        )
    }
    val bitmask = permissions.sumOf { (label, bit) -> if (selectedPerms[label] == true) bit else 0L }
    val inviteUrl = if (appId.isNotBlank()) BotRepository.buildBotInviteUrl(appId.trim(), bitmask) else ""

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create & Invite Discord Bot") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Discord requires creating applications inside the official Developer Portal:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("1. Open Discord Developer Portal → New Application", style = MaterialTheme.typography.bodySmall)
                        Text("2. Go to Bot tab → Reset Token & copy it", style = MaterialTheme.typography.bodySmall)
                        Text("3. Copy Application ID from General Information", style = MaterialTheme.typography.bodySmall)
                    }
                }
                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://discord.com/developers/applications"))
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open Developer Portal")
                }

                Text("Invite Permission Calculator", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = appId,
                    onValueChange = { appId = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Application ID (Optional for Invite URL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                permissions.forEach { (label, _) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedPerms[label] = !(selectedPerms[label] ?: false) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = selectedPerms[label] == true,
                            onCheckedChange = { selectedPerms[label] = it }
                        )
                        Text(label, style = MaterialTheme.typography.bodySmall)
                    }
                }

                Text(
                    text = "Calculated Bitmask: $bitmask",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )

                if (inviteUrl.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(inviteUrl)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy Invite")
                        }
                        Button(
                            onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(inviteUrl))) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Invite Bot")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onReadyToConnect,
                colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple)
            ) {
                Text("I Have My Token")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
