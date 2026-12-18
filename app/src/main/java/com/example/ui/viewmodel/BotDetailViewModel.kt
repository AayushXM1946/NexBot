package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.OperationType
import com.example.data.model.BotCommand
import com.example.data.model.BotInstance
import com.example.data.model.BotModuleConfig
import com.example.data.model.ConfigSnapshot
import com.example.data.model.DiscordSlashCommandResponse
import com.example.data.repository.BotRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BotDetailViewModel(
    private val botRepository: BotRepository,
    private val currentUserId: String,
    private val botId: String
) : ViewModel() {

    val botState: StateFlow<UiState<BotInstance?>> =
        botRepository.observeBot(currentUserId, botId)
            .asFirestoreUiState(TAG, OperationType.GET, "users/$currentUserId/bots/$botId", currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val modulesState: StateFlow<UiState<List<BotModuleConfig>>> =
        botRepository.observeModules(currentUserId, botId)
            .asFirestoreUiState(TAG, OperationType.LIST, "users/$currentUserId/bots/$botId/modules", currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val commandsState: StateFlow<UiState<List<BotCommand>>> =
        botRepository.observeCommands(currentUserId, botId)
            .asFirestoreUiState(TAG, OperationType.LIST, "users/$currentUserId/bots/$botId/commands", currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val snapshotsState: StateFlow<UiState<List<ConfigSnapshot>>> =
        botRepository.observeSnapshots(currentUserId, botId)
            .asFirestoreUiState(TAG, OperationType.LIST, "users/$currentUserId/bots/$botId/snapshots", currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _busy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private val _liveDiscordCommands = MutableStateFlow<List<DiscordSlashCommandResponse>>(emptyList())
    val liveDiscordCommands: StateFlow<List<DiscordSlashCommandResponse>> = _liveDiscordCommands.asStateFlow()

    fun reverify(bot: BotInstance) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.reverifyBot(currentUserId, bot)
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { "Verified live with Discord: ${it.guildCount} servers." },
                onFailure = { it.localizedMessage ?: "Verification failed." }
            )
        }
    }

    fun rotateToken(bot: BotInstance, newToken: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.rotateBotToken(currentUserId, bot, newToken)
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { "Bot token rotated and re-encrypted on device." },
                onFailure = { it.localizedMessage ?: "Token rotation failed." }
            )
        }
    }

    fun updateIdentity(
        name: String,
        description: String,
        prefix: String,
        presenceStatus: String,
        activityType: String,
        activityText: String
    ) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.updateBotIdentity(
                userId = currentUserId,
                botId = botId,
                name = name,
                description = description,
                prefix = prefix,
                presenceStatus = presenceStatus,
                activityType = activityType,
                activityText = activityText
            )
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { "Bot identity & presence configuration saved." },
                onFailure = { it.localizedMessage ?: "Failed to save bot identity." }
            )
        }
    }

    fun saveModule(module: BotModuleConfig) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.saveModuleConfig(currentUserId, botId, module)
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { "Saved ${module.moduleType} module configuration." },
                onFailure = { it.localizedMessage ?: "Failed to save module." }
            )
        }
    }

    fun saveCommand(command: BotCommand, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.saveCommand(currentUserId, botId, command)
            _busy.value = false
            result.fold(
                onSuccess = {
                    _feedback.value = "Saved /${command.name.trim().lowercase()} command."
                    onSaved()
                },
                onFailure = { err ->
                    _feedback.value = err.localizedMessage ?: "Failed to save command."
                }
            )
        }
    }

    fun deleteCommand(commandId: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.deleteCommand(currentUserId, botId, commandId)
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { "Command deleted." },
                onFailure = { it.localizedMessage ?: "Failed to delete command." }
            )
        }
    }

    fun publishCommands(bot: BotInstance, commands: List<BotCommand>) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.publishCommandsToDiscord(currentUserId, bot, commands)
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { count -> "Published $count global slash commands to Discord API!" },
                onFailure = { it.localizedMessage ?: "Failed to publish slash commands." }
            )
            fetchLiveCommands(bot)
        }
    }

    fun fetchLiveCommands(bot: BotInstance) {
        viewModelScope.launch {
            val result = botRepository.fetchLiveDiscordCommands(currentUserId, bot)
            result.onSuccess { _liveDiscordCommands.value = it }
        }
    }

    fun createSnapshot(
        bot: BotInstance,
        label: String,
        modules: List<BotModuleConfig>,
        commands: List<BotCommand>
    ) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.saveSnapshot(currentUserId, bot, label, modules, commands)
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { "Backup snapshot saved to cloud." },
                onFailure = { it.localizedMessage ?: "Failed to save snapshot." }
            )
        }
    }

    fun exportConfigJson(
        bot: BotInstance,
        modules: List<BotModuleConfig>,
        commands: List<BotCommand>
    ): String = botRepository.exportBotConfigJson(bot, modules, commands)

    fun importConfigJson(rawJson: String) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.importBotConfigJson(currentUserId, botId, rawJson)
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { "Configuration imported and applied." },
                onFailure = { it.localizedMessage ?: "Invalid JSON configuration." }
            )
        }
    }

    fun deleteBot(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.deleteBot(currentUserId, botId)
            _busy.value = false
            result.fold(
                onSuccess = { onDeleted() },
                onFailure = { _feedback.value = it.localizedMessage ?: "Failed to delete bot." }
            )
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    companion object {
        private const val TAG = "BotDetailVM"
    }
}
