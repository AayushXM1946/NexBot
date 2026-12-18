package com.example.data.repository

import android.util.Log
import com.example.core.CryptoVault
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.BotCommand
import com.example.data.model.BotInstance
import com.example.data.model.BotModuleConfig
import com.example.data.model.BotModuleType
import com.example.data.model.CommandOption
import com.example.data.model.ConfigSnapshot
import com.example.data.model.DiscordSlashCommandOptionRequest
import com.example.data.model.DiscordSlashCommandRequest
import com.example.data.model.DiscordSlashCommandResponse
import com.example.data.remote.DiscordApiService
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

class BotRepository(
    private val db: FirebaseFirestore,
    private val discordApi: DiscordApiService,
    private val cryptoVault: CryptoVault,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing bot configurations.")
        check(uid == expectedUserId) { "Authenticated user mismatch." }
        return uid
    }

    fun observeBots(userId: String): Flow<List<BotInstance>> = flow {
        requireUserId(userId)
        emitAll(
            db.collection("users").document(userId).collection("bots")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BotInstance::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
        )
    }

    fun observeBot(userId: String, botId: String): Flow<BotInstance?> = flow {
        requireUserId(userId)
        emitAll(
            db.collection("users").document(userId)
                .collection("bots").document(botId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        BotInstance::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
        )
    }

    fun observeModules(userId: String, botId: String): Flow<List<BotModuleConfig>> = flow {
        requireUserId(userId)
        emitAll(
            db.collection("users").document(userId)
                .collection("bots").document(botId)
                .collection("modules")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BotModuleConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
        )
    }

    fun observeCommands(userId: String, botId: String): Flow<List<BotCommand>> = flow {
        requireUserId(userId)
        emitAll(
            db.collection("users").document(userId)
                .collection("bots").document(botId)
                .collection("commands")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BotCommand::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name }
                }
        )
    }

    fun observeSnapshots(userId: String, botId: String): Flow<List<ConfigSnapshot>> = flow {
        requireUserId(userId)
        emitAll(
            db.collection("users").document(userId)
                .collection("bots").document(botId)
                .collection("snapshots")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ConfigSnapshot::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )
    }

    suspend fun connectBotWithToken(
        userId: String,
        rawToken: String,
        prefix: String = "!"
    ): Result<BotInstance> {
        val cleanToken = rawToken.trim().removePrefix("Bot ").trim()
        val cleanPrefix = prefix.trim().ifBlank { "!" }.take(10)
        var docPath = "users/$userId/bots"
        return try {
            requireUserId(userId)
            require(cleanToken.length >= 20) { "Please paste a valid Discord bot token." }

            val authHeader = "Bot $cleanToken"
            val botUserResp = discordApi.getCurrentUser(authHeader)
            if (!botUserResp.isSuccessful || botUserResp.body() == null) {
                return Result.failure(
                    IllegalArgumentException("Discord rejected this bot token (HTTP ${botUserResp.code()}). Verify the token in Discord Developer Portal.")
                )
            }
            val botUser = botUserResp.body()!!
            if (botUser.bot != true) {
                return Result.failure(
                    IllegalArgumentException("This token belongs to a user account, not an official Discord Bot account. Self-bots are prohibited.")
                )
            }

            val appResp = discordApi.getCurrentApplication(authHeader)
            val appDto = if (appResp.isSuccessful) appResp.body() else null
            val guildsResp = discordApi.getCurrentUserGuilds(authHeader)
            val guilds = if (guildsResp.isSuccessful) guildsResp.body().orEmpty() else emptyList()

            val applicationId = (appDto?.id ?: botUser.id).take(64)
            val botDocRef = db.collection("users").document(userId).collection("bots").document()
            val botId = botDocRef.id
            docPath = botDocRef.path

            val tokenHint = CryptoVault.createTokenHint(cleanToken)
            val guildNames = guilds.take(25).map { it.name.take(100) }
            val botPayload = mapOf(
                "userId" to userId,
                "applicationId" to applicationId,
                "discordBotUserId" to botUser.id.take(64),
                "name" to (botUser.globalName?.takeIf { it.isNotBlank() } ?: botUser.username.ifBlank { "Discord Bot" }).take(100),
                "description" to (appDto?.description?.takeIf { it.isNotBlank() } ?: "Custom Discord bot managed in NexBot Studio").take(400),
                "avatarUrl" to botUser.avatarCdnUrl().take(500),
                "tokenHint" to tokenHint,
                "prefix" to cleanPrefix,
                "presenceStatus" to "online",
                "activityType" to "watching",
                "activityText" to "${guilds.size} servers",
                "guildCount" to guilds.size.toLong(),
                "guildNames" to guildNames,
                "verificationStatus" to "verified",
                "lastVerifiedAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            botDocRef.set(botPayload).await()

            // Store raw bot token ONLY inside hardware-backed Android Keystore
            cryptoVault.saveBotToken(userId, botId, cleanToken)

            // Initialize default modular configurations
            seedDefaultModulesAndCommands(userId, botId, botUser.username)

            val createdInstance = BotInstance(
                id = botId,
                userId = userId,
                applicationId = applicationId,
                discordBotUserId = botUser.id,
                name = botUser.globalName?.takeIf { it.isNotBlank() } ?: botUser.username.ifBlank { "Discord Bot" },
                description = appDto?.description.orEmpty(),
                avatarUrl = botUser.avatarCdnUrl(),
                tokenHint = tokenHint,
                prefix = cleanPrefix,
                presenceStatus = "online",
                activityType = "watching",
                activityText = "${guilds.size} servers",
                guildCount = guilds.size.toLong(),
                guildNames = guildNames,
                verificationStatus = "verified"
            )
            Result.success(createdInstance)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun seedDefaultModulesAndCommands(
        userId: String,
        botId: String,
        botName: String
    ) {
        val botRef = db.collection("users").document(userId).collection("bots").document(botId)
        val defaults = listOf(
            BotModuleConfig(
                userId = userId,
                botId = botId,
                moduleType = BotModuleType.MODERATION.id,
                enabled = true,
                summary = "Anti-spam & link filter enabled",
                settings = mapOf(
                    "antiSpam" to "true",
                    "antiLink" to "true",
                    "antiRaid" to "false",
                    "slowmodeSeconds" to "5",
                    "warnThreshold" to "3",
                    "logChannel" to "#mod-logs"
                ),
                listItems = listOf("discord.gg", "free-nitro")
            ),
            BotModuleConfig(
                userId = userId,
                botId = botId,
                moduleType = BotModuleType.WELCOME.id,
                enabled = true,
                summary = "Welcome embed active in #welcome",
                settings = mapOf(
                    "channelName" to "#welcome",
                    "welcomeMessage" to "Welcome {user} to {server}! You are member #{member_count}.",
                    "goodbyeMessage" to "{user} has left {server}.",
                    "useEmbed" to "true",
                    "embedColor" to "#5865F2"
                ),
                listItems = listOf("Member")
            ),
            BotModuleConfig(
                userId = userId,
                botId = botId,
                moduleType = BotModuleType.LEVELING.id,
                enabled = false,
                summary = "15-25 XP per message (60s cooldown)",
                settings = mapOf(
                    "xpPerMessage" to "20",
                    "cooldownSeconds" to "60",
                    "levelUpChannel" to "#bot-commands",
                    "announceLevelUp" to "true"
                ),
                listItems = emptyList()
            ),
            BotModuleConfig(
                userId = userId,
                botId = botId,
                moduleType = BotModuleType.ECONOMY.id,
                enabled = false,
                summary = "NexCoins currency with 100 daily reward",
                settings = mapOf(
                    "currencyName" to "NexCoins",
                    "currencySymbol" to "◈",
                    "dailyReward" to "100",
                    "weeklyReward" to "750"
                ),
                listItems = listOf("VIP Role - 500", "Custom Color - 250")
            ),
            BotModuleConfig(
                userId = userId,
                botId = botId,
                moduleType = BotModuleType.TICKETS.id,
                enabled = false,
                summary = "Support tickets in #support-desk",
                settings = mapOf(
                    "panelTitle" to "Need Help? Open a Ticket",
                    "buttonLabel" to "Create Ticket",
                    "staffRole" to "@Support",
                    "saveTranscripts" to "true"
                ),
                listItems = listOf("General Support", "Bug Report", "Billing")
            ),
            BotModuleConfig(
                userId = userId,
                botId = botId,
                moduleType = BotModuleType.GIVEAWAYS.id,
                enabled = false,
                summary = "24h default giveaway duration",
                settings = mapOf(
                    "defaultDurationHours" to "24",
                    "defaultWinners" to "1",
                    "embedColor" to "#38BDF8"
                ),
                listItems = emptyList()
            )
        )

        for (mod in defaults) {
            val payload = mapOf(
                "userId" to userId,
                "botId" to botId,
                "moduleType" to mod.moduleType,
                "enabled" to mod.enabled,
                "summary" to mod.summary,
                "settings" to mod.settings,
                "listItems" to mod.listItems,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            botRef.collection("modules").document(mod.moduleType).set(payload).await()
        }

        val starterCommands = listOf(
            mapOf(
                "userId" to userId,
                "botId" to botId,
                "name" to "ping",
                "description" to "Check $botName latency and API status",
                "commandType" to "slash",
                "enabled" to true,
                "ephemeral" to true,
                "requiredPermission" to "everyone",
                "cooldownSeconds" to 3L,
                "responseText" to "Pong! $botName is connected and responsive.",
                "useEmbed" to true,
                "embedTitle" to "System Status",
                "embedDescription" to "$botName is operational across all shards.",
                "embedColorHex" to "#22C55E",
                "embedFooter" to "Powered by NexBot Studio",
                "options" to emptyList<Map<String, Any>>(),
                "syncedToDiscord" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            mapOf(
                "userId" to userId,
                "botId" to botId,
                "name" to "server_info",
                "description" to "Show community stats and member overview",
                "commandType" to "slash",
                "enabled" to true,
                "ephemeral" to false,
                "requiredPermission" to "everyone",
                "cooldownSeconds" to 10L,
                "responseText" to "Here is the latest overview for this server.",
                "useEmbed" to true,
                "embedTitle" to "Server Overview",
                "embedDescription" to "Members: {member_count} • Boost Tier: {boost_tier}",
                "embedColorHex" to "#5865F2",
                "embedFooter" to botName,
                "options" to emptyList<Map<String, Any>>(),
                "syncedToDiscord" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )

        for (cmd in starterCommands) {
            botRef.collection("commands").document().set(cmd).await()
        }
    }

    suspend fun reverifyBot(userId: String, bot: BotInstance): Result<BotInstance> {
        val path = "users/$userId/bots/${bot.id}"
        return try {
            requireUserId(userId)
            val rawToken = cryptoVault.getBotToken(userId, bot.id)
                ?: run {
                    db.collection("users").document(userId)
                        .collection("bots").document(bot.id)
                        .update(
                            mapOf(
                                "verificationStatus" to "token_missing",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    return Result.failure(
                        IllegalStateException("Bot token is not stored on this device. Rotate or re-enter the token to verify.")
                    )
                }

            val authHeader = "Bot $rawToken"
            val botUserResp = discordApi.getCurrentUser(authHeader)
            if (!botUserResp.isSuccessful || botUserResp.body() == null) {
                db.collection("users").document(userId)
                    .collection("bots").document(bot.id)
                    .update(
                        mapOf(
                            "verificationStatus" to "error",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                return Result.failure(
                    IllegalStateException("Discord API returned HTTP ${botUserResp.code()}. Token may have been revoked.")
                )
            }

            val botUser = botUserResp.body()!!
            val guildsResp = discordApi.getCurrentUserGuilds(authHeader)
            val guilds = if (guildsResp.isSuccessful) guildsResp.body().orEmpty() else emptyList()
            val guildNames = guilds.take(25).map { it.name.take(100) }

            db.collection("users").document(userId)
                .collection("bots").document(bot.id)
                .update(
                    mapOf(
                        "name" to (botUser.globalName?.takeIf { it.isNotBlank() } ?: botUser.username.ifBlank { bot.name }).take(100),
                        "avatarUrl" to botUser.avatarCdnUrl().take(500),
                        "guildCount" to guilds.size.toLong(),
                        "guildNames" to guildNames,
                        "verificationStatus" to "verified",
                        "lastVerifiedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            Result.success(
                bot.copy(
                    name = botUser.globalName?.takeIf { it.isNotBlank() } ?: botUser.username.ifBlank { bot.name },
                    avatarUrl = botUser.avatarCdnUrl(),
                    guildCount = guilds.size.toLong(),
                    guildNames = guildNames,
                    verificationStatus = "verified"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rotateBotToken(userId: String, bot: BotInstance, newRawToken: String): Result<Unit> {
        val path = "users/$userId/bots/${bot.id}"
        return try {
            requireUserId(userId)
            val cleanToken = newRawToken.trim().removePrefix("Bot ").trim()
            require(cleanToken.length >= 20) { "Invalid bot token format." }

            val userResp = discordApi.getCurrentUser("Bot $cleanToken")
            if (!userResp.isSuccessful || userResp.body() == null) {
                return Result.failure(IllegalArgumentException("Discord rejected the new token (HTTP ${userResp.code()})."))
            }
            val verifiedUser = userResp.body()!!
            if (verifiedUser.id != bot.discordBotUserId) {
                return Result.failure(
                    IllegalArgumentException("Token belongs to a different bot (${verifiedUser.username}). Connect it as a new bot instead.")
                )
            }

            cryptoVault.saveBotToken(userId, bot.id, cleanToken)
            db.collection("users").document(userId)
                .collection("bots").document(bot.id)
                .update(
                    mapOf(
                        "tokenHint" to CryptoVault.createTokenHint(cleanToken),
                        "verificationStatus" to "verified",
                        "lastVerifiedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBotIdentity(
        userId: String,
        botId: String,
        name: String,
        description: String,
        prefix: String,
        presenceStatus: String,
        activityType: String,
        activityText: String
    ): Result<Unit> {
        val path = "users/$userId/bots/$botId"
        return try {
            requireUserId(userId)
            require(name.trim().isNotEmpty()) { "Bot display name cannot be empty." }
            require(prefix.trim().isNotEmpty()) { "Prefix cannot be empty." }
            db.collection("users").document(userId)
                .collection("bots").document(botId)
                .update(
                    mapOf(
                        "name" to name.trim().take(100),
                        "description" to description.trim().take(400),
                        "prefix" to prefix.trim().take(10),
                        "presenceStatus" to presenceStatus,
                        "activityType" to activityType,
                        "activityText" to activityText.trim().take(128),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBot(userId: String, botId: String): Result<Unit> {
        val path = "users/$userId/bots/$botId"
        return try {
            requireUserId(userId)
            val botRef = db.collection("users").document(userId).collection("bots").document(botId)
            botRef.collection("modules").get().await().documents.forEach { it.reference.delete().await() }
            botRef.collection("commands").get().await().documents.forEach { it.reference.delete().await() }
            botRef.collection("snapshots").get().await().documents.forEach { it.reference.delete().await() }
            botRef.delete().await()
            cryptoVault.deleteBotToken(userId, botId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveModuleConfig(
        userId: String,
        botId: String,
        module: BotModuleConfig
    ): Result<Unit> {
        val path = "users/$userId/bots/$botId/modules/${module.moduleType}"
        return try {
            requireUserId(userId)
            val docRef = db.collection("users").document(userId)
                .collection("bots").document(botId)
                .collection("modules").document(module.moduleType)
            val existing = docRef.get().await()
            val sanitizedSettings = module.settings.entries
                .take(25)
                .associate { it.key.take(64) to it.value.take(500) }
            val sanitizedList = module.listItems.take(30).map { it.take(100) }

            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "enabled" to module.enabled,
                        "summary" to module.summary.take(250),
                        "settings" to sanitizedSettings,
                        "listItems" to sanitizedList,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to userId,
                        "botId" to botId,
                        "moduleType" to module.moduleType,
                        "enabled" to module.enabled,
                        "summary" to module.summary.take(250),
                        "settings" to sanitizedSettings,
                        "listItems" to sanitizedList,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCommand(
        userId: String,
        botId: String,
        command: BotCommand
    ): Result<String> {
        val cleanName = command.name.trim().lowercase().replace(" ", "_")
        val path = "users/$userId/bots/$botId/commands/${command.id.ifBlank { "new" }}"
        return try {
            requireUserId(userId)
            require(SLASH_NAME_REGEX.matches(cleanName)) {
                "Command name must be 1-32 lowercase letters, numbers, '-' or '_'."
            }
            require(command.description.trim().length in 1..100) {
                "Description must be between 1 and 100 characters."
            }

            val optionsPayload = command.options.take(10).map { opt ->
                mapOf(
                    "name" to opt.name.trim().lowercase().replace(" ", "_").take(32),
                    "description" to opt.description.trim().ifBlank { "Option value" }.take(100),
                    "type" to opt.type,
                    "required" to opt.required
                )
            }

            val commandsCol = db.collection("users").document(userId)
                .collection("bots").document(botId)
                .collection("commands")

            if (command.id.isBlank()) {
                val docRef = commandsCol.document()
                val payload = mapOf(
                    "userId" to userId,
                    "botId" to botId,
                    "name" to cleanName,
                    "description" to command.description.trim().take(100),
                    "commandType" to command.commandType,
                    "enabled" to command.enabled,
                    "ephemeral" to command.ephemeral,
                    "requiredPermission" to command.requiredPermission,
                    "cooldownSeconds" to command.cooldownSeconds.coerceIn(0L, 86400L),
                    "responseText" to command.responseText.take(2000),
                    "useEmbed" to command.useEmbed,
                    "embedTitle" to command.embedTitle.take(256),
                    "embedDescription" to command.embedDescription.take(2000),
                    "embedColorHex" to command.embedColorHex.take(16),
                    "embedFooter" to command.embedFooter.take(256),
                    "options" to optionsPayload,
                    "syncedToDiscord" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = commandsCol.document(command.id)
                val updatePayload = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "description" to command.description.trim().take(100),
                    "commandType" to command.commandType,
                    "enabled" to command.enabled,
                    "ephemeral" to command.ephemeral,
                    "requiredPermission" to command.requiredPermission,
                    "cooldownSeconds" to command.cooldownSeconds.coerceIn(0L, 86400L),
                    "responseText" to command.responseText.take(2000),
                    "useEmbed" to command.useEmbed,
                    "embedTitle" to command.embedTitle.take(256),
                    "embedDescription" to command.embedDescription.take(2000),
                    "embedColorHex" to command.embedColorHex.take(16),
                    "embedFooter" to command.embedFooter.take(256),
                    "options" to optionsPayload,
                    "syncedToDiscord" to command.syncedToDiscord,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                command.discordCommandId?.takeIf { it.isNotBlank() }?.let {
                    updatePayload["discordCommandId"] = it.take(64)
                }
                docRef.update(updatePayload).await()
                Result.success(command.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCommand(userId: String, botId: String, commandId: String): Result<Unit> {
        val path = "users/$userId/bots/$botId/commands/$commandId"
        return try {
            requireUserId(userId)
            db.collection("users").document(userId)
                .collection("bots").document(botId)
                .collection("commands").document(commandId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun publishCommandsToDiscord(
        userId: String,
        bot: BotInstance,
        commands: List<BotCommand>
    ): Result<Int> {
        val path = "users/$userId/bots/${bot.id}/commands"
        return try {
            requireUserId(userId)
            val rawToken = cryptoVault.getBotToken(userId, bot.id)
                ?: return Result.failure(
                    IllegalStateException("Bot token missing on this device. Rotate/re-enter the token first to publish commands.")
                )

            val publishable = commands.filter { it.enabled && (it.commandType == "slash" || it.commandType == "hybrid") }
            val payload = publishable.map { cmd ->
                val mappedOptions = cmd.options.map { opt ->
                    DiscordSlashCommandOptionRequest(
                        name = opt.name.trim().lowercase().replace(" ", "_").take(32),
                        description = opt.description.trim().ifBlank { "Parameter" }.take(100),
                        type = optionTypeToInt(opt.type),
                        required = opt.required
                    )
                }.ifEmpty { null }

                DiscordSlashCommandRequest(
                    name = cmd.name.trim().lowercase().take(32),
                    description = cmd.description.trim().ifBlank { "Command" }.take(100),
                    type = 1,
                    options = mappedOptions
                )
            }

            val response = discordApi.bulkOverwriteGlobalCommands(
                authHeader = "Bot $rawToken",
                applicationId = bot.applicationId,
                commands = payload
            )

            if (!response.isSuccessful || response.body() == null) {
                val errBody = response.errorBody()?.string().orEmpty()
                Log.w(TAG, "Discord command publish failed: HTTP ${response.code()}")
                return Result.failure(
                    IllegalStateException("Discord rejected slash commands (HTTP ${response.code()}): $errBody")
                )
            }

            val publishedDtos = response.body()!!
            val byName = publishedDtos.associateBy { it.name }
            val colRef = db.collection("users").document(userId)
                .collection("bots").document(bot.id)
                .collection("commands")

            for (cmd in commands) {
                val matched = byName[cmd.name.lowercase()]
                if (matched != null) {
                    colRef.document(cmd.id).update(
                        mapOf(
                            "syncedToDiscord" to true,
                            "discordCommandId" to matched.id,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else if (cmd.syncedToDiscord) {
                    colRef.document(cmd.id).update(
                        mapOf(
                            "syncedToDiscord" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(publishedDtos.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchLiveDiscordCommands(
        userId: String,
        bot: BotInstance
    ): Result<List<DiscordSlashCommandResponse>> {
        return try {
            requireUserId(userId)
            val rawToken = cryptoVault.getBotToken(userId, bot.id)
                ?: return Result.failure(IllegalStateException("Bot token missing on this device."))
            val resp = discordApi.getGlobalCommands("Bot $rawToken", bot.applicationId)
            if (!resp.isSuccessful || resp.body() == null) {
                Result.failure(IllegalStateException("Discord returned HTTP ${resp.code()}"))
            } else {
                Result.success(resp.body()!!)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun exportBotConfigJson(
        bot: BotInstance,
        modules: List<BotModuleConfig>,
        commands: List<BotCommand>
    ): String {
        val root = JSONObject().apply {
            put("schemaVersion", 1)
            put("botName", bot.name)
            put("applicationId", bot.applicationId)
            put("prefix", bot.prefix)
            put("presenceStatus", bot.presenceStatus)
            put("activityType", bot.activityType)
            put("activityText", bot.activityText)
            put("modules", JSONArray().apply {
                modules.forEach { mod ->
                    put(JSONObject().apply {
                        put("moduleType", mod.moduleType)
                        put("enabled", mod.enabled)
                        put("summary", mod.summary)
                        put("settings", JSONObject(mod.settings))
                        put("listItems", JSONArray(mod.listItems))
                    })
                }
            })
            put("commands", JSONArray().apply {
                commands.forEach { cmd ->
                    put(JSONObject().apply {
                        put("name", cmd.name)
                        put("description", cmd.description)
                        put("commandType", cmd.commandType)
                        put("enabled", cmd.enabled)
                        put("ephemeral", cmd.ephemeral)
                        put("requiredPermission", cmd.requiredPermission)
                        put("cooldownSeconds", cmd.cooldownSeconds)
                        put("responseText", cmd.responseText)
                        put("useEmbed", cmd.useEmbed)
                        put("embedTitle", cmd.embedTitle)
                        put("embedDescription", cmd.embedDescription)
                        put("embedColorHex", cmd.embedColorHex)
                        put("embedFooter", cmd.embedFooter)
                    })
                }
            })
        }
        return root.toString(2)
    }

    suspend fun saveSnapshot(
        userId: String,
        bot: BotInstance,
        label: String,
        modules: List<BotModuleConfig>,
        commands: List<BotCommand>
    ): Result<Unit> {
        val path = "users/$userId/bots/${bot.id}/snapshots"
        return try {
            requireUserId(userId)
            val json = exportBotConfigJson(bot, modules, commands).take(50000)
            db.collection("users").document(userId)
                .collection("bots").document(bot.id)
                .collection("snapshots")
                .document()
                .set(
                    mapOf(
                        "userId" to userId,
                        "botId" to bot.id,
                        "label" to label.trim().ifBlank { "Snapshot" }.take(100),
                        "moduleCount" to modules.size.toLong(),
                        "commandCount" to commands.size.toLong(),
                        "configJson" to json,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun importBotConfigJson(
        userId: String,
        botId: String,
        rawJson: String
    ): Result<Unit> {
        val path = "users/$userId/bots/$botId"
        return try {
            requireUserId(userId)
            val json = JSONObject(rawJson)
            val prefix = json.optString("prefix", "!").take(10).ifBlank { "!" }
            val presence = json.optString("presenceStatus", "online")
                .takeIf { it in listOf("online", "idle", "dnd", "invisible") } ?: "online"
            val activityType = json.optString("activityType", "playing")
                .takeIf { it in listOf("playing", "watching", "listening", "competing", "none") } ?: "playing"
            val activityText = json.optString("activityText", "").take(128)

            db.collection("users").document(userId)
                .collection("bots").document(botId)
                .update(
                    mapOf(
                        "prefix" to prefix,
                        "presenceStatus" to presence,
                        "activityType" to activityType,
                        "activityText" to activityText,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            val modulesArr = json.optJSONArray("modules")
            if (modulesArr != null) {
                for (i in 0 until modulesArr.length()) {
                    val mObj = modulesArr.getJSONObject(i)
                    val moduleType = mObj.optString("moduleType")
                    if (moduleType in BotModuleType.entries.map { it.id }) {
                        val settingsMap = mutableMapOf<String, String>()
                        val sObj = mObj.optJSONObject("settings")
                        if (sObj != null) {
                            val keys = sObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                settingsMap[k] = sObj.optString(k)
                            }
                        }
                        val listArr = mObj.optJSONArray("listItems")
                        val listItems = mutableListOf<String>()
                        if (listArr != null) {
                            for (j in 0 until listArr.length()) {
                                listItems.add(listArr.optString(j))
                            }
                        }
                        saveModuleConfig(
                            userId = userId,
                            botId = botId,
                            module = BotModuleConfig(
                                userId = userId,
                                botId = botId,
                                moduleType = moduleType,
                                enabled = mObj.optBoolean("enabled", false),
                                summary = mObj.optString("summary", ""),
                                settings = settingsMap,
                                listItems = listItems
                            )
                        )
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun optionTypeToInt(type: String): Int = when (type.uppercase()) {
        "INTEGER" -> 4
        "BOOLEAN" -> 5
        "USER" -> 6
        "CHANNEL" -> 7
        "ROLE" -> 8
        else -> 3 // STRING
    }

    companion object {
        private const val TAG = "BotRepository"
        val SLASH_NAME_REGEX = Regex("^[a-z0-9_\\-]{1,32}$")

        fun buildBotInviteUrl(applicationId: String, permissionBitmask: Long): String {
            return "https://discord.com/oauth2/authorize?client_id=$applicationId&permissions=$permissionBitmask&scope=bot%20applications.commands"
        }
    }
}
