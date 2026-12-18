package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for storing sensitive
 * Discord Bot tokens and Discord OAuth2 tokens strictly on-device.
 * Raw tokens are NEVER synced to Firestore or written to logs.
 */
class CryptoVault(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "nexbot_crypto_vault",
        Context.MODE_PRIVATE
    )

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64:$dataB64"
    }

    private fun decrypt(encoded: String): String? {
        return try {
            val parts = encoded.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt vaulted secret", e)
            null
        }
    }

    fun saveBotToken(userId: String, botId: String, rawToken: String) {
        prefs.edit().putString(botKey(userId, botId), encrypt(rawToken.trim())).apply()
    }

    fun getBotToken(userId: String, botId: String): String? {
        val encoded = prefs.getString(botKey(userId, botId), null) ?: return null
        return decrypt(encoded)
    }

    fun deleteBotToken(userId: String, botId: String) {
        prefs.edit().remove(botKey(userId, botId)).apply()
    }

    fun saveDiscordOAuthTokens(
        userId: String,
        accessToken: String,
        refreshToken: String?,
        expiresInSeconds: Long
    ) {
        val expiresAtMs = System.currentTimeMillis() + (expiresInSeconds * 1000L)
        val editor = prefs.edit()
            .putString(oauthAccessKey(userId), encrypt(accessToken))
            .putLong(oauthExpiryKey(userId), expiresAtMs)
        if (!refreshToken.isNullOrBlank()) {
            editor.putString(oauthRefreshKey(userId), encrypt(refreshToken))
        }
        editor.apply()
    }

    fun getDiscordAccessToken(userId: String): String? {
        val encoded = prefs.getString(oauthAccessKey(userId), null) ?: return null
        return decrypt(encoded)
    }

    fun getDiscordRefreshToken(userId: String): String? {
        val encoded = prefs.getString(oauthRefreshKey(userId), null) ?: return null
        return decrypt(encoded)
    }

    fun isDiscordTokenExpired(userId: String): Boolean {
        val expiresAt = prefs.getLong(oauthExpiryKey(userId), 0L)
        return expiresAt > 0L && System.currentTimeMillis() >= (expiresAt - 60_000L)
    }

    fun clearDiscordOAuthTokens(userId: String) {
        prefs.edit()
            .remove(oauthAccessKey(userId))
            .remove(oauthRefreshKey(userId))
            .remove(oauthExpiryKey(userId))
            .apply()
    }

    fun clearUserVault(userId: String) {
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith("${userId}_") }
            .forEach { editor.remove(it) }
        editor.apply()
    }

    private fun botKey(userId: String, botId: String) = "${userId}_bot_token_$botId"
    private fun oauthAccessKey(userId: String) = "${userId}_discord_access"
    private fun oauthRefreshKey(userId: String) = "${userId}_discord_refresh"
    private fun oauthExpiryKey(userId: String) = "${userId}_discord_expiry"

    companion object {
        private const val TAG = "CryptoVault"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nexbot_aes_gcm_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"

        fun createTokenHint(rawToken: String): String {
            val trimmed = rawToken.trim()
            return if (trimmed.length <= 4) {
                "••••"
            } else {
                "••••${trimmed.takeLast(4)}"
            }
        }
    }
}
