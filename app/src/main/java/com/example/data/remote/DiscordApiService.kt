package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.DiscordApplicationDto
import com.example.data.model.DiscordGuildDto
import com.example.data.model.DiscordSlashCommandRequest
import com.example.data.model.DiscordSlashCommandResponse
import com.example.data.model.DiscordTokenResponse
import com.example.data.model.DiscordUserDto
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

interface DiscordApiService {

    @FormUrlEncoded
    @POST("oauth2/token")
    suspend fun exchangeOAuthCode(
        @Field("client_id") clientId: String,
        @Field("grant_type") grantType: String = "authorization_code",
        @Field("code") code: String,
        @Field("redirect_uri") redirectUri: String,
        @Field("code_verifier") codeVerifier: String
    ): Response<DiscordTokenResponse>

    @FormUrlEncoded
    @POST("oauth2/token")
    suspend fun refreshOAuthToken(
        @Field("client_id") clientId: String,
        @Field("grant_type") grantType: String = "refresh_token",
        @Field("refresh_token") refreshToken: String
    ): Response<DiscordTokenResponse>

    @FormUrlEncoded
    @POST("oauth2/token/revoke")
    suspend fun revokeOAuthToken(
        @Field("client_id") clientId: String,
        @Field("token") token: String
    ): Response<Unit>

    @GET("users/@me")
    suspend fun getCurrentUser(
        @Header("Authorization") authHeader: String
    ): Response<DiscordUserDto>

    @GET("oauth2/applications/@me")
    suspend fun getCurrentApplication(
        @Header("Authorization") authHeader: String
    ): Response<DiscordApplicationDto>

    @GET("users/@me/guilds")
    suspend fun getCurrentUserGuilds(
        @Header("Authorization") authHeader: String
    ): Response<List<DiscordGuildDto>>

    @GET("applications/{applicationId}/commands")
    suspend fun getGlobalCommands(
        @Header("Authorization") authHeader: String,
        @Path("applicationId") applicationId: String
    ): Response<List<DiscordSlashCommandResponse>>

    @PUT("applications/{applicationId}/commands")
    suspend fun bulkOverwriteGlobalCommands(
        @Header("Authorization") authHeader: String,
        @Path("applicationId") applicationId: String,
        @Body commands: List<DiscordSlashCommandRequest>
    ): Response<List<DiscordSlashCommandResponse>>

    companion object {
        private const val BASE_URL = "https://discord.com/api/v10/"

        fun create(): DiscordApiService {
            val logging = HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) {
                    HttpLoggingInterceptor.Level.BASIC
                } else {
                    HttpLoggingInterceptor.Level.NONE
                }
                // Never log Authorization headers or tokens
                redactHeader("Authorization")
                redactHeader("Cookie")
            }

            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(DiscordApiService::class.java)
        }
    }
}
