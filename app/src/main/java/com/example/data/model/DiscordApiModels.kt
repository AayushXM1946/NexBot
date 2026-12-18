package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DiscordTokenResponse(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "token_type") val tokenType: String,
    @Json(name = "expires_in") val expiresIn: Long,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "scope") val scope: String = ""
)

@JsonClass(generateAdapter = true)
data class DiscordUserDto(
    val id: String,
    val username: String,
    @Json(name = "global_name") val globalName: String? = null,
    val avatar: String? = null,
    val discriminator: String? = null,
    val bot: Boolean? = null,
    val email: String? = null,
    val verified: Boolean? = null
) {
    fun avatarCdnUrl(): String {
        return if (!avatar.isNullOrBlank()) {
            val ext = if (avatar.startsWith("a_")) "gif" else "png"
            "https://cdn.discordapp.com/avatars/$id/$avatar.$ext?size=256"
        } else {
            val index = (id.toLongOrNull() ?: 0L).let { ((it ushr 22) % 6).toInt() }
            "https://cdn.discordapp.com/embed/avatars/$index.png"
        }
    }
}

@JsonClass(generateAdapter = true)
data class DiscordApplicationDto(
    val id: String,
    val name: String,
    val description: String = "",
    val icon: String? = null,
    @Json(name = "bot_public") val botPublic: Boolean? = null,
    @Json(name = "bot_require_code_grant") val botRequireCodeGrant: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class DiscordGuildDto(
    val id: String,
    val name: String,
    val icon: String? = null,
    val owner: Boolean? = null,
    val permissions: String? = null
)

@JsonClass(generateAdapter = true)
data class DiscordSlashCommandOptionRequest(
    val name: String,
    val description: String,
    val type: Int,
    val required: Boolean
)

@JsonClass(generateAdapter = true)
data class DiscordSlashCommandRequest(
    val name: String,
    val description: String,
    val type: Int = 1,
    val options: List<DiscordSlashCommandOptionRequest>? = null
)

@JsonClass(generateAdapter = true)
data class DiscordSlashCommandResponse(
    val id: String,
    @Json(name = "application_id") val applicationId: String,
    val name: String,
    val description: String
)

@JsonClass(generateAdapter = true)
data class DiscordApiErrorDto(
    val message: String? = null,
    val code: Int? = null
)
