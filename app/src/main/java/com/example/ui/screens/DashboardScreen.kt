package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.BotInstance
import com.example.data.model.UserProfile
import com.example.ui.components.BotAvatarImage
import com.example.ui.components.StatTileCard
import com.example.ui.components.VerificationStatusPill
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DiscordBlurple
import com.example.ui.theme.LavenderGlow
import com.example.ui.theme.StatusOnline
import com.example.ui.viewmodel.UiState

@Composable
fun DashboardScreen(
    profileState: UiState<UserProfile?>,
    botsState: UiState<List<BotInstance>>,
    onConnectDiscordClick: () -> Unit,
    onOpenConnectBot: () -> Unit,
    onOpenAiStudio: () -> Unit,
    onOpenBot: (String) -> Unit,
    onNavigateToBots: () -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val bots = (botsState as? UiState.Success)?.data.orEmpty()
    val verifiedCount = bots.count { it.verificationStatus == "verified" }
    val totalGuilds = bots.sumOf { it.guildCount }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // User Identity Banner
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = MaterialTheme.shapes.large
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    val avatarModel = profile?.discordAvatarUrl ?: profile?.photoUrl
                    if (!avatarModel.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarModel,
                            contentDescription = "User avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(DiscordBlurple.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SmartToy,
                                contentDescription = "Profile",
                                tint = DiscordBlurple
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        val displayName = profile?.discordGlobalName?.takeIf { it.isNotBlank() }
                            ?: profile?.displayName
                            ?: "Bot Creator"
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (profile?.discordLinked == true && !profile.discordUsername.isNullOrBlank()) {
                            Text(
                                text = "Discord • @${profile.discordUsername}",
                                style = MaterialTheme.typography.labelMedium,
                                color = StatusOnline
                            )
                        } else {
                            Text(
                                text = "Discord OAuth2 not linked yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (profile?.discordLinked != true) {
                        Button(
                            onClick = onConnectDiscordClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DiscordBlurple,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("dashboard_link_discord_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Link,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Link Discord")
                        }
                    }
                }
            }
        }

        // Studio Stats Grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTileCard(
                    title = "Total Bots",
                    value = bots.size.toString(),
                    icon = Icons.Filled.SmartToy,
                    accentColor = DiscordBlurple,
                    modifier = Modifier.weight(1f)
                )
                StatTileCard(
                    title = "Verified Live",
                    value = verifiedCount.toString(),
                    icon = Icons.Filled.CheckCircle,
                    accentColor = StatusOnline,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatTileCard(
                    title = "Connected Servers",
                    value = totalGuilds.toString(),
                    icon = Icons.Filled.Dns,
                    accentColor = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
                StatTileCard(
                    title = "AI Copilot",
                    value = "Gemini",
                    icon = Icons.Filled.AutoAwesome,
                    accentColor = LavenderGlow,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onOpenConnectBot,
                    colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("dashboard_connect_bot_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Connect Bot")
                }
                FilledTonalButton(
                    onClick = onOpenAiStudio,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("dashboard_ai_studio_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AI Generator")
                }
            }
        }

        // Section Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Your Bots",
                    style = MaterialTheme.typography.titleLarge
                )
                if (bots.isNotEmpty()) {
                    Text(
                        text = "Manage all",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyberCyan,
                        modifier = Modifier
                            .clickable(onClick = onNavigateToBots)
                            .padding(8.dp)
                    )
                }
            }
        }

        when (botsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = botsState.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (bots.isEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_bots_1797590954817),
                                    contentDescription = "No bots connected yet",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(150.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                                Text(
                                    text = "Connect Your First Discord Bot",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Paste an official Discord Bot Token to verify it live, view invited servers, configure modules, and publish slash commands.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onOpenConnectBot,
                                    colors = ButtonDefaults.buttonColors(containerColor = DiscordBlurple),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Connect Bot Now")
                                }
                            }
                        }
                    }
                } else {
                    items(bots, key = { it.id }) { bot ->
                        BotSummaryCard(
                            bot = bot,
                            onClick = { onOpenBot(bot.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun BotSummaryCard(
    bot: BotInstance,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("bot_card_${bot.id}"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BotAvatarImage(
                avatarUrl = bot.avatarUrl,
                name = bot.name,
                sizeDp = 52
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = bot.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = bot.prefix,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                }
                Text(
                    text = "${bot.guildCount} servers • App ID ${bot.applicationId.take(10)}…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                VerificationStatusPill(status = bot.verificationStatus)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open ${bot.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
