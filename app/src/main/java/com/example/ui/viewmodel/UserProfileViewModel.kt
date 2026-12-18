package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppPreferences
import com.example.core.OperationType
import com.example.data.model.UserProfile
import com.example.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class UserProfileViewModel(
    private val authRepository: AuthRepository,
    private val appPreferences: AppPreferences,
    private val currentUserId: String
) : ViewModel() {

    val profileState: StateFlow<UiState<UserProfile?>> =
        authRepository.observeUserProfile(currentUserId)
            .asFirestoreUiState(
                tag = TAG,
                operationType = OperationType.GET,
                path = "users/$currentUserId",
                expectedUid = currentUserId
            )
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val discordClientId: StateFlow<String> =
        appPreferences.discordClientIdFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ""
        )

    private val _busy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun saveDiscordClientId(clientId: String) {
        viewModelScope.launch {
            appPreferences.setDiscordClientId(clientId)
            _feedbackMessage.value = "Discord OAuth Client ID saved."
        }
    }

    fun launchDiscordOAuth(
        clientId: String,
        includeEmail: Boolean,
        onLaunchIntent: (Intent) -> Unit
    ) {
        viewModelScope.launch {
            _busy.value = true
            try {
                if (clientId.isNotBlank()) {
                    appPreferences.setDiscordClientId(clientId)
                }
                val activeId = clientId.trim().ifBlank { appPreferences.getDiscordClientId() }
                val intent = authRepository.buildDiscordAuthorizeIntent(
                    clientId = activeId,
                    includeEmailScope = includeEmail
                )
                onLaunchIntent(intent)
            } catch (e: Exception) {
                _feedbackMessage.value = e.localizedMessage ?: "Unable to launch Discord authorization."
            } finally {
                _busy.value = false
            }
        }
    }

    fun processDiscordCallback(uri: Uri) {
        viewModelScope.launch {
            _busy.value = true
            val result = authRepository.handleDiscordOAuthCallback(currentUserId, uri)
            _busy.value = false
            _feedbackMessage.value = result.fold(
                onSuccess = { user ->
                    "Linked Discord account @${user.username}"
                },
                onFailure = { err ->
                    err.localizedMessage ?: "Discord linking failed."
                }
            )
        }
    }

    fun syncDiscordProfile() {
        viewModelScope.launch {
            _busy.value = true
            val result = authRepository.syncDiscordProfile(currentUserId)
            _busy.value = false
            _feedbackMessage.value = result.fold(
                onSuccess = { user -> "Synced Discord profile for @${user.username}" },
                onFailure = { err -> err.localizedMessage ?: "Sync failed." }
            )
        }
    }

    fun unlinkDiscord() {
        viewModelScope.launch {
            _busy.value = true
            val result = authRepository.unlinkDiscordAccount(currentUserId)
            _busy.value = false
            _feedbackMessage.value = result.fold(
                onSuccess = { "Discord account unlinked and OAuth token revoked." },
                onFailure = { err -> err.localizedMessage ?: "Failed to unlink Discord." }
            )
        }
    }

    fun setThemePreference(theme: String) {
        viewModelScope.launch {
            val result = authRepository.updateThemePreference(currentUserId, theme)
            if (result.isFailure) {
                _feedbackMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to update theme."
            }
        }
    }

    fun deleteAccount(onDeleted: () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            val result = authRepository.deleteAccount(currentUserId)
            _busy.value = false
            result.fold(
                onSuccess = { onDeleted() },
                onFailure = { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Failed to delete account. You may need to sign in again recently."
                }
            )
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    companion object {
        private const val TAG = "UserProfileVM"
    }
}
