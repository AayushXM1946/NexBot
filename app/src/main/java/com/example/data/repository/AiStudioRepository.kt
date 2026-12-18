package com.example.data.repository

import android.util.Log
import com.example.data.model.BotCommand
import com.example.data.model.CommandOption
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class GeneratedCommandDraft(
    val name: String,
    val description: String,
    val responseText: String,
    val ephemeral: Boolean,
    val requiredPermission: String,
    val cooldownSeconds: Long,
    val useEmbed: Boolean,
    val embedTitle: String,
    val embedDescription: String,
    val embedColorHex: String,
    val embedFooter: String,
    val options: List<CommandOption>
) {
    fun toBotCommand(userId: String, botId: String): BotCommand = BotCommand(
        userId = userId,
        botId = botId,
        name = name.lowercase().replace(Regex("[^a-z0-9_-]"), "_").take(32).ifBlank { "custom_cmd" },
        description = description.take(100).ifBlank { "Generated slash command" },
        commandType = "slash",
        enabled = true,
        ephemeral = ephemeral,
        requiredPermission = requiredPermission,
        cooldownSeconds = cooldownSeconds,
        responseText = responseText.take(2000),
        useEmbed = useEmbed,
        embedTitle = embedTitle.take(256),
        embedDescription = embedDescription.take(2000),
        embedColorHex = embedColorHex.take(16).ifBlank { "#5865F2" },
        embedFooter = embedFooter.take(256),
        options = options.take(10),
        syncedToDiscord = false
    )
}

data class GeneratedEmbedDraft(
    val title: String,
    val description: String,
    val colorHex: String,
    val footer: String,
    val suggestedCommandName: String
)

data class GeneratedWelcomeModDraft(
    val welcomeMessage: String,
    val goodbyeMessage: String,
    val embedColorHex: String,
    val suggestedAutoModWords: List<String>,
    val slowmodeSeconds: Int,
    val moderationAdvice: String
)

class AiStudioRepository {

    private val commandSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Lowercase Discord slash command name, 1-32 chars, only a-z, 0-9, _ or -"),
            "description" to Schema.string(description = "Clear Discord slash command description, 1-100 chars"),
            "responseText" to Schema.string(description = "Direct text message reply template"),
            "ephemeral" to Schema.boolean(description = "Whether the reply is visible only to the invoker"),
            "requiredPermission" to Schema.enumeration(
                values = listOf("everyone", "moderator", "administrator", "owner"),
                description = "Minimum role tier"
            ),
            "cooldownSeconds" to Schema.integer(description = "Recommended cooldown in seconds (0-300)"),
            "useEmbed" to Schema.boolean(description = "Whether to render a rich Discord embed"),
            "embedTitle" to Schema.string(description = "Embed card title"),
            "embedDescription" to Schema.string(description = "Embed card markdown body"),
            "embedColorHex" to Schema.string(description = "Hex color like #5865F2 or #22C55E"),
            "embedFooter" to Schema.string(description = "Short footer text"),
            "options" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Lowercase option name"),
                        "description" to Schema.string(description = "Option description"),
                        "type" to Schema.enumeration(
                            values = listOf("STRING", "INTEGER", "BOOLEAN", "USER", "CHANNEL", "ROLE"),
                            description = "Discord slash option type"
                        ),
                        "required" to Schema.boolean(description = "Whether option is required")
                    )
                ),
                description = "0 to 4 slash command options"
            )
        )
    )

    private val embedSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Rich Discord embed title"),
            "description" to Schema.string(description = "Rich Discord embed description with clean formatting and placeholders"),
            "colorHex" to Schema.string(description = "Hex accent color like #5865F2"),
            "footer" to Schema.string(description = "Footer text"),
            "suggestedCommandName" to Schema.string(description = "Lowercase slash command name to send this embed")
        )
    )

    private val welcomeModSchema = Schema.obj(
        properties = mapOf(
            "welcomeMessage" to Schema.string(description = "Warm Discord welcome message using {user}, {server}, {member_count}"),
            "goodbyeMessage" to Schema.string(description = "Concise goodbye message using {user} and {server}"),
            "embedColorHex" to Schema.string(description = "Hex color like #38BDF8"),
            "suggestedAutoModWords" to Schema.array(
                items = Schema.string(),
                description = "5-10 unsafe spam/scam filter keywords or invite tokens"
            ),
            "slowmodeSeconds" to Schema.integer(description = "Recommended slowmode seconds (0-30)"),
            "moderationAdvice" to Schema.string(description = "1-2 sentence practical moderation rule recommendation")
        )
    )

    private fun buildModel(modelName: String, level: ThinkingLevel, schema: Schema): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are NexBot Architect, an expert Discord bot designer. " +
                        "Always adhere strictly to Discord slash command limits (lowercase names ^[a-z0-9_-]{1,32}$), " +
                        "never suggest self-bots or unsafe token handling, and produce practical, ready-to-publish Discord bot configs."
                )
            }
        )
    }

    private val primaryCommandModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, commandSchema) }
    private val fallbackCommandModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, commandSchema) }

    private val primaryEmbedModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, embedSchema) }
    private val fallbackEmbedModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, embedSchema) }

    private val primaryWelcomeModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, welcomeModSchema) }
    private val fallbackWelcomeModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, welcomeModSchema) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        suspend fun collectStream(model: GenerativeModel): String {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            return buffer.toString()
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { collectStream(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary AI model transient failure; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { collectStream(fallback) }
    }

    suspend fun generateSlashCommand(userGoal: String, botName: String): Result<GeneratedCommandDraft> {
        return try {
            val prompt = "Bot name: $botName\nUser goal: $userGoal\nGenerate a complete Discord slash command configuration."
            val rawJson = streamJsonWithFallback(primaryCommandModel, fallbackCommandModel, prompt)
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response."))
            }
            val json = JSONObject(rawJson)
            val optsArr = json.optJSONArray("options")
            val options = if (optsArr != null) {
                (0 until optsArr.length()).map { i ->
                    val o = optsArr.getJSONObject(i)
                    CommandOption(
                        name = o.optString("name", "arg").lowercase().replace(" ", "_").take(32),
                        description = o.optString("description", "Parameter").take(100),
                        type = o.optString("type", "STRING"),
                        required = o.optBoolean("required", false)
                    )
                }
            } else emptyList()

            Result.success(
                GeneratedCommandDraft(
                    name = json.optString("name", "custom_cmd"),
                    description = json.optString("description", "Custom Discord command"),
                    responseText = json.optString("responseText", "Done!"),
                    ephemeral = json.optBoolean("ephemeral", false),
                    requiredPermission = json.optString("requiredPermission", "everyone"),
                    cooldownSeconds = json.optLong("cooldownSeconds", 3L),
                    useEmbed = json.optBoolean("useEmbed", true),
                    embedTitle = json.optString("embedTitle", ""),
                    embedDescription = json.optString("embedDescription", ""),
                    embedColorHex = json.optString("embedColorHex", "#5865F2"),
                    embedFooter = json.optString("embedFooter", "$botName • NexBot"),
                    options = options
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI command generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateEmbedDesign(topic: String, botName: String): Result<GeneratedEmbedDraft> {
        return try {
            val prompt = "Bot name: $botName\nEmbed topic/purpose: $topic\nDesign a polished Discord rich embed."
            val rawJson = streamJsonWithFallback(primaryEmbedModel, fallbackEmbedModel, prompt)
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response."))
            }
            val json = JSONObject(rawJson)
            Result.success(
                GeneratedEmbedDraft(
                    title = json.optString("title", "Announcement"),
                    description = json.optString("description", ""),
                    colorHex = json.optString("colorHex", "#5865F2"),
                    footer = json.optString("footer", "$botName • NexBot Studio"),
                    suggestedCommandName = json.optString("suggestedCommandName", "announce")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI embed generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateWelcomeAndModeration(communityVibe: String, botName: String): Result<GeneratedWelcomeModDraft> {
        return try {
            val prompt = "Bot name: $botName\nCommunity style/vibe: $communityVibe\nGenerate tailored welcome/goodbye messages and safe auto-moderation recommendations."
            val rawJson = streamJsonWithFallback(primaryWelcomeModel, fallbackWelcomeModel, prompt)
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response."))
            }
            val json = JSONObject(rawJson)
            val wordsArr = json.optJSONArray("suggestedAutoModWords")
            val words = if (wordsArr != null) {
                (0 until wordsArr.length()).map { wordsArr.getString(it) }
            } else emptyList()

            Result.success(
                GeneratedWelcomeModDraft(
                    welcomeMessage = json.optString("welcomeMessage", "Welcome {user} to {server}!"),
                    goodbyeMessage = json.optString("goodbyeMessage", "{user} left {server}."),
                    embedColorHex = json.optString("embedColorHex", "#38BDF8"),
                    suggestedAutoModWords = words,
                    slowmodeSeconds = json.optInt("slowmodeSeconds", 5),
                    moderationAdvice = json.optString("moderationAdvice", "Enable anti-spam and invite link filtering.")
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI welcome/mod generation failed", e)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "AiStudioRepository"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
