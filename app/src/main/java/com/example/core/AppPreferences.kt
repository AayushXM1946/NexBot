package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "nexbot_prefs")

data class PendingOAuthSession(
    val state: String,
    val codeVerifier: String,
    val clientId: String,
    val includeEmailScope: Boolean,
    val createdAtMs: Long
)

class AppPreferences(private val context: Context) {

    private val appContext = context.applicationContext

    val discordClientIdFlow: Flow<String> = appContext.dataStore.data.map { prefs ->
        prefs[KEY_DISCORD_CLIENT_ID]?.takeIf { it.isNotBlank() }
            ?: BuildConfig.DISCORD_CLIENT_ID.takeIf { it.isNotBlank() }
            ?: ""
    }

    val themePreferenceFlow: Flow<String> = appContext.dataStore.data.map { prefs ->
        prefs[KEY_THEME_PREFERENCE] ?: "dark"
    }

    suspend fun getDiscordClientId(): String = discordClientIdFlow.first()

    suspend fun setDiscordClientId(clientId: String) {
        appContext.dataStore.edit { prefs ->
            prefs[KEY_DISCORD_CLIENT_ID] = clientId.trim()
        }
    }

    suspend fun setThemePreference(theme: String) {
        appContext.dataStore.edit { prefs ->
            prefs[KEY_THEME_PREFERENCE] = theme
        }
    }

    suspend fun savePendingOAuthSession(session: PendingOAuthSession) {
        appContext.dataStore.edit { prefs ->
            prefs[KEY_OAUTH_STATE] = session.state
            prefs[KEY_OAUTH_VERIFIER] = session.codeVerifier
            prefs[KEY_OAUTH_CLIENT_ID] = session.clientId
            prefs[KEY_OAUTH_INCLUDE_EMAIL] = session.includeEmailScope
            prefs[KEY_OAUTH_CREATED_AT] = session.createdAtMs
        }
    }

    suspend fun consumePendingOAuthSession(): PendingOAuthSession? {
        val prefs = appContext.dataStore.data.first()
        val state = prefs[KEY_OAUTH_STATE] ?: return null
        val verifier = prefs[KEY_OAUTH_VERIFIER] ?: return null
        val clientId = prefs[KEY_OAUTH_CLIENT_ID] ?: return null
        val includeEmail = prefs[KEY_OAUTH_INCLUDE_EMAIL] ?: false
        val createdAt = prefs[KEY_OAUTH_CREATED_AT] ?: 0L

        clearPendingOAuthSession()
        return PendingOAuthSession(
            state = state,
            codeVerifier = verifier,
            clientId = clientId,
            includeEmailScope = includeEmail,
            createdAtMs = createdAt
        )
    }

    suspend fun clearPendingOAuthSession() {
        appContext.dataStore.edit { prefs ->
            prefs.remove(KEY_OAUTH_STATE)
            prefs.remove(KEY_OAUTH_VERIFIER)
            prefs.remove(KEY_OAUTH_CLIENT_ID)
            prefs.remove(KEY_OAUTH_INCLUDE_EMAIL)
            prefs.remove(KEY_OAUTH_CREATED_AT)
        }
    }

    companion object {
        private val KEY_DISCORD_CLIENT_ID = stringPreferencesKey("discord_client_id")
        private val KEY_THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        private val KEY_OAUTH_STATE = stringPreferencesKey("pending_oauth_state")
        private val KEY_OAUTH_VERIFIER = stringPreferencesKey("pending_oauth_verifier")
        private val KEY_OAUTH_CLIENT_ID = stringPreferencesKey("pending_oauth_client_id")
        private val KEY_OAUTH_INCLUDE_EMAIL = booleanPreferencesKey("pending_oauth_email")
        private val KEY_OAUTH_CREATED_AT = longPreferencesKey("pending_oauth_created_at")
    }
}
