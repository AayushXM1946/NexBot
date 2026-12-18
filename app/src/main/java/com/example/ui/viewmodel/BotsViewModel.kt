package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.OperationType
import com.example.data.model.BotInstance
import com.example.data.repository.BotRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BotsViewModel(
    private val botRepository: BotRepository,
    private val currentUserId: String
) : ViewModel() {

    val botsState: StateFlow<UiState<List<BotInstance>>> =
        botRepository.observeBots(currentUserId)
            .asFirestoreUiState(
                tag = TAG,
                operationType = OperationType.LIST,
                path = "users/$currentUserId/bots",
                expectedUid = currentUserId
            )
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val _busy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    fun connectBot(rawToken: String, prefix: String, onConnected: (BotInstance) -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.connectBotWithToken(currentUserId, rawToken, prefix)
            _busy.value = false
            result.fold(
                onSuccess = { bot ->
                    _feedback.value = "Connected ${bot.name} (${bot.guildCount} servers verified)."
                    onConnected(bot)
                },
                onFailure = { err ->
                    _feedback.value = err.localizedMessage ?: "Failed to verify bot token."
                }
            )
        }
    }

    fun reverifyBot(bot: BotInstance) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.reverifyBot(currentUserId, bot)
            _busy.value = false
            _feedback.value = result.fold(
                onSuccess = { updated -> "Verified ${updated.name}: ${updated.guildCount} servers." },
                onFailure = { err -> err.localizedMessage ?: "Verification failed." }
            )
        }
    }

    fun deleteBot(botId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            _busy.value = true
            val result = botRepository.deleteBot(currentUserId, botId)
            _busy.value = false
            result.fold(
                onSuccess = {
                    _feedback.value = "Bot removed from NexBot Studio."
                    onDeleted()
                },
                onFailure = { err ->
                    _feedback.value = err.localizedMessage ?: "Failed to delete bot."
                }
            )
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    companion object {
        private const val TAG = "BotsVM"
    }
}
