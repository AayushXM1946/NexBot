package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String? = null,
    val displayName: String = "Bot Creator",
    val photoUrl: String? = null,
    val discordUserId: String? = null,
    val discordUsername: String? = null,
    val discordGlobalName: String? = null,
    val discordAvatarUrl: String? = null,
    val discordVerifiedEmail: String? = null,
    val discordLinked: Boolean = false,
    val discordLinkedAt: Timestamp? = null,
    val accountStatus: String = "active",
    val themePreference: String = "dark",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val lastLoginAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BotInstance(
    @DocumentId val id: String = "",
    val userId: String = "",
    val applicationId: String = "",
    val discordBotUserId: String = "",
    val name: String = "",
    val description: String = "",
    val avatarUrl: String? = null,
    val tokenHint: String = "••••",
    val prefix: String = "!",
    val presenceStatus: String = "online",
    val activityType: String = "playing",
    val activityText: String = "",
    val guildCount: Long = 0L,
    val guildNames: List<String> = emptyList(),
    val verificationStatus: String = "verified",
    val lastVerifiedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BotModuleConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val botId: String = "",
    val moduleType: String = "moderation",
    val enabled: Boolean = false,
    val summary: String = "",
    val settings: Map<String, String> = emptyMap(),
    val listItems: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommandOption(
    val name: String = "",
    val description: String = "",
    val type: String = "STRING",
    val required: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class BotCommand(
    @DocumentId val id: String = "",
    val userId: String = "",
    val botId: String = "",
    val name: String = "",
    val description: String = "",
    val commandType: String = "slash",
    val enabled: Boolean = true,
    val ephemeral: Boolean = false,
    val requiredPermission: String = "everyone",
    val cooldownSeconds: Long = 0L,
    val responseText: String = "",
    val useEmbed: Boolean = false,
    val embedTitle: String = "",
    val embedDescription: String = "",
    val embedColorHex: String = "#5865F2",
    val embedFooter: String = "",
    val options: List<CommandOption> = emptyList(),
    val syncedToDiscord: Boolean = false,
    val discordCommandId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConfigSnapshot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val botId: String = "",
    val label: String = "",
    val moduleCount: Long = 0L,
    val commandCount: Long = 0L,
    val configJson: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class BotModuleType(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultSummary: String
) {
    MODERATION(
        id = "moderation",
        title = "Moderation",
        subtitle = "Auto-mod filters, slowmode, warnings & logs",
        defaultSummary = "Anti-spam, link protection & warning logs"
    ),
    WELCOME(
        id = "welcome",
        title = "Welcome & Goodbye",
        subtitle = "Greeting embeds, join roles & departure cards",
        defaultSummary = "Custom greeting embeds & auto-role assignment"
    ),
    LEVELING(
        id = "leveling",
        title = "Leveling & XP",
        subtitle = "XP rates, rank cards & role milestone rewards",
        defaultSummary = "Message XP tracking & rank notifications"
    ),
    ECONOMY(
        id = "economy",
        title = "Economy",
        subtitle = "Virtual currency, daily claims & shop items",
        defaultSummary = "Server currency, daily bonuses & reward shop"
    ),
    TICKETS(
        id = "tickets",
        title = "Support Tickets",
        subtitle = "Ticket panels, staff roles & transcripts",
        defaultSummary = "Panel categories, staff routing & logs"
    ),
    GIVEAWAYS(
        id = "giveaways",
        title = "Giveaways",
        subtitle = "Timed drops, winner rolls & entry rules",
        defaultSummary = "Automated raffles & winner selection"
    );

    companion object {
        fun fromId(id: String): BotModuleType =
            entries.firstOrNull { it.id == id } ?: MODERATION
    }
}
