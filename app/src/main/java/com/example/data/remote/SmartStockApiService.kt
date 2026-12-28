package com.example.data.remote

import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query
import java.net.URI
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class AuthLoginRequest(
    val identifier: String,
    val password: String,
    val deviceIdentifier: String,
    val deviceName: String
)

@JsonClass(generateAdapter = true)
data class AuthRegisterRequest(
    val username: String,
    val email: String,
    val fullName: String,
    val password: String,
    val role: String,
    val deviceIdentifier: String,
    val deviceName: String
)

@JsonClass(generateAdapter = true)
data class AuthTokenResponse(
    val userId: String,
    val username: String,
    val email: String,
    val fullName: String,
    val role: String,
    val accessToken: String,
    val refreshToken: String,
    val activeDeviceId: String
)

@JsonClass(generateAdapter = true)
data class SyncPushItemDto(
    val id: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val idempotencyKey: String,
    val version: Int
)

@JsonClass(generateAdapter = true)
data class SyncPushRequest(
    val deviceId: String,
    val items: List<SyncPushItemDto>
)

@JsonClass(generateAdapter = true)
data class SyncPushResultDto(
    val syncedIds: List<String> = emptyList(),
    val duplicateIds: List<String> = emptyList(),
    val conflictIds: List<String> = emptyList(),
    val failedIds: List<String> = emptyList(),
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class SyncPullResponse(
    val serverTimestamp: Long = 0L,
    val changes: List<SyncPushItemDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CloudBackupUploadRequest(
    val backupId: String,
    val fileName: String,
    val checksumSha256: String,
    val encryptedPayload: String,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class CloudBackupMetaDto(
    val backupId: String,
    val fileName: String,
    val checksumSha256: String,
    val sizeBytes: Long,
    val createdAt: Long
)

@JsonClass(generateAdapter = true)
data class CloudBackupDownloadDto(
    val backupId: String,
    val checksumSha256: String,
    val encryptedPayload: String
)

/**
 * Plain PHP REST API (MariaDB) client contract.
 * All mutations use Bearer authentication and Idempotency-Key headers.
 */
interface SmartStockApiService {
    @POST("api/auth/login.php")
    suspend fun login(@Body request: AuthLoginRequest): Response<AuthTokenResponse>

    @POST("api/auth/register.php")
    suspend fun register(@Body request: AuthRegisterRequest): Response<AuthTokenResponse>

    @POST("api/sync/push.php")
    suspend fun pushSync(
        @Header("Authorization") bearer: String,
        @Header("Idempotency-Key") batchKey: String,
        @Body request: SyncPushRequest
    ): Response<SyncPushResultDto>

    @GET("api/sync/pull.php")
    suspend fun pullSync(
        @Header("Authorization") bearer: String,
        @Query("since") sinceTimestamp: Long
    ): Response<SyncPullResponse>

    @POST("api/backups/upload.php")
    suspend fun uploadBackup(
        @Header("Authorization") bearer: String,
        @Body request: CloudBackupUploadRequest
    ): Response<CloudBackupMetaDto>

    @GET("api/backups/list.php")
    suspend fun listBackups(
        @Header("Authorization") bearer: String
    ): Response<List<CloudBackupMetaDto>>

    @GET("api/backups/download.php")
    suspend fun downloadBackup(
        @Header("Authorization") bearer: String,
        @Query("id") backupId: String
    ): Response<CloudBackupDownloadDto>
}

object ApiClientFactory {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun isValidHttpsServerUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase() ?: return false
            val host = uri.host?.lowercase() ?: return false
            if (scheme != "https") return false
            if (host == "169.254.169.254") return false
            true
        } catch (_: Exception) {
            false
        }
    }

    fun create(baseUrl: String): SmartStockApiService? {
        if (!isValidHttpsServerUrl(baseUrl)) return null
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.NONE // Never log auth headers or payloads in prod
        }
        val okHttp = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SmartStockApiService::class.java)
    }
}
