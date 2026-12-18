package com.example.data.repository

import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.core.AppPreferences
import com.example.core.CryptoVault
import com.example.core.OperationType
import com.example.core.PendingOAuthSession
import com.example.core.handleFirestoreError
import com.example.data.model.DiscordUserDto
import com.example.data.model.UserProfile
import com.example.data.remote.DiscordApiService
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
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
import java.security.MessageDigest
import java.security.SecureRandom

class AuthRepository(
    private val db: FirebaseFirestore,
    private val discordApi: DiscordApiService,
    private val cryptoVault: CryptoVault,
    private val appPreferences: AppPreferences,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing cloud account data.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user mismatch." }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots().map { snapshot ->
                snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
        )
    }

    suspend fun ensureUserProfile(firebaseUser: FirebaseUser): Result<Unit> {
        val uid = firebaseUser.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to firebaseUser.email?.take(200),
                    "displayName" to (firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Bot Creator").take(100),
                    "photoUrl" to firebaseUser.photoUrl?.toString()?.take(500),
                    "discordLinked" to false,
                    "accountStatus" to "active",
                    "themePreference" to "dark",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastLoginAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "lastLoginAt" to FieldValue.serverTimestamp(),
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

    suspend fun updateThemePreference(userId: String, theme: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            require(theme in listOf("dark", "light", "system")) { "Invalid theme preference" }
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            db.collection("users").document(userId).update(
                mapOf(
                    "themePreference" to theme,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            appPreferences.setThemePreference(theme)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun buildDiscordAuthorizeIntent(
        clientId: String,
        includeEmailScope: Boolean
    ): Intent {
        val cleanClientId = clientId.trim()
        require(cleanClientId.isNotBlank()) { "Discord Application Client ID is required." }

        val state = generateRandomUrlSafe(32)
        val codeVerifier = generateRandomUrlSafe(64)
        val codeChallenge = computeCodeChallengeS256(codeVerifier)

        appPreferences.savePendingOAuthSession(
            PendingOAuthSession(
                state = state,
                codeVerifier = codeVerifier,
                clientId = cleanClientId,
                includeEmailScope = includeEmailScope,
                createdAtMs = System.currentTimeMillis()
            )
        )

        val scope = if (includeEmailScope) "identify email" else "identify"
        val authUri = Uri.Builder()
            .scheme("https")
            .authority("discord.com")
            .path("oauth2/authorize")
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", cleanClientId)
            .appendQueryParameter("scope", scope)
            .appendQueryParameter("state", state)
            .appendQueryParameter("redirect_uri", BuildConfig.DISCORD_REDIRECT_URI)
            .appendQueryParameter("code_challenge", codeChallenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("prompt", "consent")
            .build()

        return Intent(Intent.ACTION_VIEW, authUri)
    }

    suspend fun handleDiscordOAuthCallback(
        userId: String,
        callbackUri: Uri
    ): Result<DiscordUserDto> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }

            val oauthError = callbackUri.getQueryParameter("error")
            if (!oauthError.isNullOrBlank()) {
                appPreferences.clearPendingOAuthSession()
                val description = callbackUri.getQueryParameter("error_description")
                val friendly = when (oauthError) {
                    "access_denied" -> "Discord authorization was cancelled."
                    else -> description ?: "Discord authorization failed ($oauthError)."
                }
                return Result.failure(IllegalStateException(friendly))
            }

            val code = callbackUri.getQueryParameter("code")
            val returnedState = callbackUri.getQueryParameter("state")
            if (code.isNullOrBlank() || returnedState.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("Missing authorization code or state from Discord callback."))
            }

            val pending = appPreferences.consumePendingOAuthSession()
                ?: return Result.failure(IllegalStateException("No active Discord login session found. Please try again."))

            if (pending.state != returnedState) {
                return Result.failure(SecurityException("OAuth2 state mismatch. Possible CSRF attempt rejected."))
            }

            if (System.currentTimeMillis() - pending.createdAtMs > 10 * 60 * 1000L) {
                return Result.failure(IllegalStateException("Discord login session expired. Please try again."))
            }

            val tokenResponse = discordApi.exchangeOAuthCode(
                clientId = pending.clientId,
                code = code,
                redirectUri = BuildConfig.DISCORD_REDIRECT_URI,
                codeVerifier = pending.codeVerifier
            )

            if (!tokenResponse.isSuccessful || tokenResponse.body() == null) {
                val errBody = tokenResponse.errorBody()?.string().orEmpty()
                Log.w(TAG, "Discord OAuth token exchange failed: HTTP ${tokenResponse.code()}")
                return Result.failure(
                    IllegalStateException(
                        "Discord token exchange failed (HTTP ${tokenResponse.code()}). Ensure Public Client is enabled and redirect URI ${BuildConfig.DISCORD_REDIRECT_URI} is registered in Discord Developer Portal. $errBody"
                    )
                )
            }

            val tokenBody = tokenResponse.body()!!
            val userResponse = discordApi.getCurrentUser("Bearer ${tokenBody.accessToken}")
            if (!userResponse.isSuccessful || userResponse.body() == null) {
                return Result.failure(
                    IllegalStateException("Failed to fetch Discord profile (HTTP ${userResponse.code()}).")
                )
            }

            val discordUser = userResponse.body()!!
            cryptoVault.saveDiscordOAuthTokens(
                userId = userId,
                accessToken = tokenBody.accessToken,
                refreshToken = tokenBody.refreshToken,
                expiresInSeconds = tokenBody.expiresIn
            )

            val updates = mutableMapOf<String, Any>(
                "discordUserId" to discordUser.id.take(64),
                "discordUsername" to discordUser.username.ifBlank { "discord_user" }.take(100),
                "discordGlobalName" to (discordUser.globalName?.takeIf { it.isNotBlank() } ?: discordUser.username.ifBlank { "Discord User" }).take(100),
                "discordAvatarUrl" to discordUser.avatarCdnUrl().take(500),
                "discordLinked" to true,
                "discordLinkedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!discordUser.email.isNullOrBlank() && discordUser.verified == true) {
                updates["discordVerifiedEmail"] = discordUser.email.take(200)
            }

            db.collection("users").document(userId).update(updates).await()
            Result.success(discordUser)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncDiscordProfile(userId: String): Result<DiscordUserDto> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }

            var accessToken = cryptoVault.getDiscordAccessToken(userId)
            val refreshToken = cryptoVault.getDiscordRefreshToken(userId)
            val clientId = appPreferences.getDiscordClientId()

            if ((accessToken.isNullOrBlank() || cryptoVault.isDiscordTokenExpired(userId)) &&
                !refreshToken.isNullOrBlank() &&
                clientId.isNotBlank()
            ) {
                val refreshed = discordApi.refreshOAuthToken(
                    clientId = clientId,
                    refreshToken = refreshToken
                )
                if (refreshed.isSuccessful && refreshed.body() != null) {
                    val body = refreshed.body()!!
                    cryptoVault.saveDiscordOAuthTokens(
                        userId = userId,
                        accessToken = body.accessToken,
                        refreshToken = body.refreshToken,
                        expiresInSeconds = body.expiresIn
                    )
                    accessToken = body.accessToken
                }
            }

            if (accessToken.isNullOrBlank()) {
                return Result.failure(IllegalStateException("Discord session expired or unavailable. Please re-link Discord."))
            }

            val response = discordApi.getCurrentUser("Bearer $accessToken")
            if (!response.isSuccessful || response.body() == null) {
                return Result.failure(IllegalStateException("Discord profile sync failed (HTTP ${response.code()})."))
            }

            val discordUser = response.body()!!
            val updates = mutableMapOf<String, Any>(
                "discordUserId" to discordUser.id.take(64),
                "discordUsername" to discordUser.username.ifBlank { "discord_user" }.take(100),
                "discordGlobalName" to (discordUser.globalName?.takeIf { it.isNotBlank() } ?: discordUser.username.ifBlank { "Discord User" }).take(100),
                "discordAvatarUrl" to discordUser.avatarCdnUrl().take(500),
                "discordLinked" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!discordUser.email.isNullOrBlank() && discordUser.verified == true) {
                updates["discordVerifiedEmail"] = discordUser.email.take(200)
            }
            db.collection("users").document(userId).update(updates).await()
            Result.success(discordUser)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unlinkDiscordAccount(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }

            val clientId = appPreferences.getDiscordClientId()
            val accessToken = cryptoVault.getDiscordAccessToken(userId)
            if (clientId.isNotBlank() && !accessToken.isNullOrBlank()) {
                try {
                    discordApi.revokeOAuthToken(clientId = clientId, token = accessToken)
                } catch (e: Exception) {
                    Log.w(TAG, "Non-fatal Discord token revoke error: ${e.message}")
                }
            }
            cryptoVault.clearDiscordOAuthTokens(userId)

            db.collection("users").document(userId).update(
                mapOf(
                    "discordLinked" to false,
                    "discordUserId" to FieldValue.delete(),
                    "discordUsername" to FieldValue.delete(),
                    "discordGlobalName" to FieldValue.delete(),
                    "discordAvatarUrl" to FieldValue.delete(),
                    "discordVerifiedEmail" to FieldValue.delete(),
                    "discordLinkedAt" to FieldValue.delete(),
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

    suspend fun deleteAccount(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val currentUser = auth.currentUser
                ?: throw IllegalStateException("No signed-in user to delete.")
            check(currentUser.uid == userId) { "Authenticated user mismatch." }

            val botsSnap = db.collection("users").document(userId).collection("bots").get().await()
            for (botDoc in botsSnap.documents) {
                val botRef = botDoc.reference
                val modules = botRef.collection("modules").get().await()
                modules.documents.forEach { it.reference.delete().await() }
                val commands = botRef.collection("commands").get().await()
                commands.documents.forEach { it.reference.delete().await() }
                val snapshots = botRef.collection("snapshots").get().await()
                snapshots.documents.forEach { it.reference.delete().await() }
                botRef.delete().await()
            }
            db.collection("users").document(userId).delete().await()
            cryptoVault.clearUserVault(userId)
            currentUser.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun computeCodeChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    companion object {
        private const val TAG = "AuthRepository"
    }
}
