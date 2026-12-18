package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BotCommand
import com.example.data.model.BotInstance
import com.example.data.model.BotModuleConfig
import com.example.data.model.BotModuleType
import com.example.data.repository.AiStudioRepository
import com.example.data.repository.BotRepository
import com.example.data.repository.GeneratedCommandDraft
import com.example.data.repository.GeneratedEmbedDraft
import com.example.data.repository.GeneratedWelcomeModDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface AiGeneratorUiState<out T> {
    data object Idle : AiGeneratorUiState<Nothing>
    data object Loading : AiGeneratorUiState<Nothing>
    data class Success<T>(val data: T) : AiGeneratorUiState<T>
    data class Error(val message: String) : AiGeneratorUiState<Nothing>
}

class AiStudioViewModel(
    private val aiRepository: AiStudioRepository,
    private val botRepository: BotRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _commandState = MutableStateFlow<AiGeneratorUiState<GeneratedCommandDraft>>(AiGeneratorUiState.Idle)
    val commandState: StateFlow<AiGeneratorUiState<GeneratedCommandDraft>> = _commandState.asStateFlow()

    private val _embedState = MutableStateFlow<AiGeneratorUiState<GeneratedEmbedDraft>>(AiGeneratorUiState.Idle)
    val embedState: StateFlow<AiGeneratorUiState<GeneratedEmbedDraft>> = _embedState.asStateFlow()

    private val _welcomeModState = MutableStateFlow<AiGeneratorUiState<GeneratedWelcomeModDraft>>(AiGeneratorUiState.Idle)
    val welcomeModState: StateFlow<AiGeneratorUiState<GeneratedWelcomeModDraft>> = _welcomeModState.asStateFlow()

    private val _applyMessage = MutableStateFlow<String?>(null)
    val applyMessage: StateFlow<String?> = _applyMessage.asStateFlow()

    fun generateCommand(goal: String, botName: String) {
        if (goal.isBlank()) {
            _commandState.value = AiGeneratorUiState.Error("Describe what you want this slash command to do.")
            return
        }
        viewModelScope.launch {
            _commandState.value = AiGeneratorUiState.Loading
            val res = aiRepository.generateSlashCommand(goal.trim(), botName.ifBlank { "NexBot" })
            _commandState.value = res.fold(
                onSuccess = { AiGeneratorUiState.Success(it) },
                onFailure = { AiGeneratorUiState.Error(it.localizedMessage ?: "AI command generation failed.") }
            )
        }
    }

    fun generateEmbed(topic: String, botName: String) {
        if (topic.isBlank()) {
            _embedState.value = AiGeneratorUiState.Error("Describe the embed announcement or card topic.")
            return
        }
        viewModelScope.launch {
            _embedState.value = AiGeneratorUiState.Loading
            val res = aiRepository.generateEmbedDesign(topic.trim(), botName.ifBlank { "NexBot" })
            _embedState.value = res.fold(
                onSuccess = { AiGeneratorUiState.Success(it) },
                onFailure = { AiGeneratorUiState.Error(it.localizedMessage ?: "AI embed generation failed.") }
            )
        }
    }

    fun generateWelcomeAndMod(vibe: String, botName: String) {
        if (vibe.isBlank()) {
            _welcomeModState.value = AiGeneratorUiState.Error("Describe your Discord server's theme or community style.")
            return
        }
        viewModelScope.launch {
            _welcomeModState.value = AiGeneratorUiState.Loading
            val res = aiRepository.generateWelcomeAndModeration(vibe.trim(), botName.ifBlank { "NexBot" })
            _welcomeModState.value = res.fold(
                onSuccess = { AiGeneratorUiState.Success(it) },
                onFailure = { AiGeneratorUiState.Error(it.localizedMessage ?: "AI welcome generation failed.") }
            )
        }
    }

    fun applyCommandDraftToBot(bot: BotInstance, draft: GeneratedCommandDraft) {
        viewModelScope.launch {
            val cmd = draft.toBotCommand(currentUserId, bot.id)
            val res = botRepository.saveCommand(currentUserId, bot.id, cmd)
            _applyMessage.value = res.fold(
                onSuccess = { "Applied /${cmd.name} to ${bot.name}. Open Command Builder to publish to Discord." },
                onFailure = { it.localizedMessage ?: "Failed to save AI command." }
            )
        }
    }

    fun applyEmbedDraftToBot(bot: BotInstance, draft: GeneratedEmbedDraft) {
        viewModelScope.launch {
            val cmdName = draft.suggestedCommandName
                .lowercase()
                .replace(Regex("[^a-z0-9_-]"), "_")
                .take(32)
                .ifBlank { "embed_card" }
            val cmd = BotCommand(
                userId = currentUserId,
                botId = bot.id,
                name = cmdName,
                description = draft.title.take(100).ifBlank { "Send ${draft.title} embed" },
                commandType = "slash",
                enabled = true,
                ephemeral = false,
                requiredPermission = "moderator",
                cooldownSeconds = 5L,
                responseText = "",
                useEmbed = true,
                embedTitle = draft.title.take(256),
                embedDescription = draft.description.take(2000),
                embedColorHex = draft.colorHex.take(16).ifBlank { "#5865F2" },
                embedFooter = draft.footer.take(256),
                options = emptyList(),
                syncedToDiscord = false
            )
            val res = botRepository.saveCommand(currentUserId, bot.id, cmd)
            _applyMessage.value = res.fold(
                onSuccess = { "Saved embed as /$cmdName on ${bot.name}." },
                onFailure = { it.localizedMessage ?: "Failed to save embed command." }
            )
        }
    }

    fun applyWelcomeAndModDraftToBot(bot: BotInstance, draft: GeneratedWelcomeModDraft) {
        viewModelScope.launch {
            val welcomeResult = botRepository.saveModuleConfig(
                userId = currentUserId,
                botId = bot.id,
                module = BotModuleConfig(
                    userId = currentUserId,
                    botId = bot.id,
                    moduleType = BotModuleType.WELCOME.id,
                    enabled = true,
                    summary = "AI-crafted welcome & goodbye embeds",
                    settings = mapOf(
                        "channelName" to "#welcome",
                        "welcomeMessage" to draft.welcomeMessage,
                        "goodbyeMessage" to draft.goodbyeMessage,
                        "useEmbed" to "true",
                        "embedColor" to draft.embedColorHex
                    ),
                    listItems = listOf("Member")
                )
            )
            val modResult = botRepository.saveModuleConfig(
                userId = currentUserId,
                botId = bot.id,
                module = BotModuleConfig(
                    userId = currentUserId,
                    botId = bot.id,
                    moduleType = BotModuleType.MODERATION.id,
                    enabled = true,
                    summary = "AI auto-mod (${draft.slowmodeSeconds}s slowmode, ${draft.suggestedAutoModWords.size} filters)",
                    settings = mapOf(
                        "antiSpam" to "true",
                        "antiLink" to "true",
                        "antiRaid" to "true",
                        "slowmodeSeconds" to draft.slowmodeSeconds.toString(),
                        "warnThreshold" to "3",
                        "logChannel" to "#mod-logs"
                    ),
                    listItems = draft.suggestedAutoModWords.take(30)
                )
            )
            _applyMessage.value = if (welcomeResult.isSuccess && modResult.isSuccess) {
                "Applied Welcome & Moderation configs to ${bot.name}."
            } else {
                "Partially applied configs. Check module settings."
            }
        }
    }

    fun clearApplyMessage() {
        _applyMessage.value = null
    }
}
