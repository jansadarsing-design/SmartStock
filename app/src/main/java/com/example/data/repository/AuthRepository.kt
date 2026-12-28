package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.core.IdGen
import com.example.core.PasswordHasher
import com.example.core.PreferencesManager
import com.example.core.SecureTokenStore
import com.example.data.local.SmartStockDatabase
import com.example.data.local.entities.AuditLogEntity
import com.example.data.local.entities.DeviceEntity
import com.example.data.local.entities.UserEntity
import com.example.data.remote.ApiClientFactory
import com.example.data.remote.AuthLoginRequest
import com.example.data.remote.AuthRegisterRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

sealed class AuthResult {
    data class Success(val user: UserEntity, val message: String = "") : AuthResult()
    data class Error(val message: String) : AuthResult()
}

class AuthRepository(
    private val context: Context,
    private val db: SmartStockDatabase,
    private val tokenStore: SecureTokenStore,
    private val prefsManager: PreferencesManager
) {
    private val masterDao = db.masterDao()
    private val finDao = db.financeAndSyncDao()

    private val _currentUser = MutableStateFlow<UserEntity?>(null)
    val currentUser: StateFlow<UserEntity?> = _currentUser.asStateFlow()

    private val _hasAnyUser = MutableStateFlow<Boolean?>(null)
    val hasAnyUser: StateFlow<Boolean?> = _hasAnyUser.asStateFlow()

    fun currentDeviceIdentifier(): String = tokenStore.getPersistentDeviceId()

    fun currentDeviceName(): String =
        "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

    fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun restoreSession() {
        val count = masterDao.getUserCount()
        _hasAnyUser.value = count > 0
        val savedUserId = tokenStore.getUserId()
        if (savedUserId != null) {
            val user = masterDao.getUserById(savedUserId)
            val thisDeviceId = currentDeviceIdentifier()
            if (user != null && user.isActive &&
                (user.activeDeviceId == null || user.activeDeviceId == thisDeviceId)
            ) {
                _currentUser.value = user
            } else {
                tokenStore.clearSession()
                _currentUser.value = null
            }
        } else {
            _currentUser.value = null
        }
    }

    suspend fun login(identifierRaw: String, password: String): AuthResult {
        val identifier = identifierRaw.trim()
        if (identifier.isEmpty() || password.length < 4) {
            return AuthResult.Error("Please enter valid username/email and password.")
        }

        val prefs = prefsManager.preferences.first()
        val deviceId = currentDeviceIdentifier()
        val deviceName = currentDeviceName()

        // If HTTPS PHP server URL is configured and device is online, authenticate remotely first
        if (prefs.serverBaseUrl.isNotBlank() && isOnline()) {
            val api = ApiClientFactory.create(prefs.serverBaseUrl)
            if (api != null) {
                try {
                    val response = api.login(
                        AuthLoginRequest(identifier, password, deviceId, deviceName)
                    )
                    if (response.isSuccessful && response.body() != null) {
                        val dto = response.body()!!
                        val salt = PasswordHasher.generateSalt()
                        val hash = PasswordHasher.hash(password, salt)
                        val existing = masterDao.getUserById(dto.userId)
                        val user = UserEntity(
                            id = dto.userId,
                            username = dto.username,
                            email = dto.email,
                            fullName = dto.fullName,
                            passwordHash = hash,
                            passwordSalt = salt,
                            role = dto.role,
                            isActive = true,
                            activeDeviceId = dto.activeDeviceId,
                            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        masterDao.upsertUsers(listOf(user))
                        registerSingleActiveDevice(user.id, deviceId, deviceName)
                        tokenStore.saveSession(user.id, deviceId, dto.accessToken, dto.refreshToken)
                        _currentUser.value = user
                        _hasAnyUser.value = true
                        logAudit(user.id, "LOGIN_ONLINE", "USER", user.id, "Online login verified", deviceId)
                        return AuthResult.Success(user, "Signed in online")
                    } else if (response.code() == 401 || response.code() == 403) {
                        return AuthResult.Error("Invalid credentials or account active on another device.")
                    }
                } catch (_: Exception) {
                    // Fall through to offline verification for previously authenticated users
                }
            }
        }

        // Offline authentication for previously registered/authenticated users
        val localUser = masterDao.findUserByIdentifier(identifier)
            ?: return AuthResult.Error("Account not found locally. Register or connect to server.")
        if (!localUser.isActive) {
            return AuthResult.Error("This user account is disabled.")
        }
        if (!PasswordHasher.verify(password, localUser.passwordSalt, localUser.passwordHash)) {
            return AuthResult.Error("Incorrect password.")
        }
        // Single active device restriction check
        val enforcedDevice = localUser.activeDeviceId
        if (enforcedDevice != null && enforcedDevice != deviceId) {
            return AuthResult.Error("Account is locked to another active device.")
        }

        val updated = localUser.copy(activeDeviceId = deviceId, updatedAt = System.currentTimeMillis())
        masterDao.updateUser(updated)
        registerSingleActiveDevice(updated.id, deviceId, deviceName)
        val access = tokenStore.getAccessToken() ?: "offline-${IdGen.uuid()}"
        val refresh = tokenStore.getRefreshToken() ?: "refresh-${IdGen.uuid()}"
        tokenStore.saveSession(updated.id, deviceId, access, refresh)
        _currentUser.value = updated
        _hasAnyUser.value = true
        logAudit(updated.id, "LOGIN_OFFLINE", "USER", updated.id, "Offline session unlocked", deviceId)
        return AuthResult.Success(updated, if (isOnline()) "Signed in locally" else "Signed in offline")
    }

    suspend fun register(
        fullNameRaw: String,
        usernameRaw: String,
        emailRaw: String,
        password: String,
        role: String = "ADMIN"
    ): AuthResult {
        val fullName = fullNameRaw.trim()
        val username = usernameRaw.trim().lowercase()
        val email = emailRaw.trim().lowercase()

        if (fullName.length < 2) return AuthResult.Error("Enter your full name.")
        if (username.length < 3 || username.contains(" ")) return AuthResult.Error("Username must be at least 3 chars without spaces.")
        if (!email.contains("@") || !email.contains(".")) return AuthResult.Error("Enter a valid email address.")
        if (password.length < 6) return AuthResult.Error("Password must be at least 6 characters.")

        if (masterDao.findUserByIdentifier(username) != null || masterDao.findUserByIdentifier(email) != null) {
            return AuthResult.Error("Username or email already exists.")
        }

        val prefs = prefsManager.preferences.first()
        val deviceId = currentDeviceIdentifier()
        val deviceName = currentDeviceName()
        val safeRole = if (masterDao.getUserCount() == 0) "ADMIN" else role.uppercase()

        var remoteAccess = "local-${IdGen.uuid()}"
        var remoteRefresh = "refresh-${IdGen.uuid()}"
        var remoteUserId = IdGen.uuid()

        if (prefs.serverBaseUrl.isNotBlank() && isOnline()) {
            val api = ApiClientFactory.create(prefs.serverBaseUrl)
            if (api != null) {
                try {
                    val res = api.register(
                        AuthRegisterRequest(username, email, fullName, password, safeRole, deviceId, deviceName)
                    )
                    if (res.isSuccessful && res.body() != null) {
                        val dto = res.body()!!
                        remoteUserId = dto.userId
                        remoteAccess = dto.accessToken
                        remoteRefresh = dto.refreshToken
                    } else if (res.code() == 409) {
                        return AuthResult.Error("Account already exists on server.")
                    }
                } catch (_: Exception) {
                    // Proceed with local workspace creation
                }
            }
        }

        val salt = PasswordHasher.generateSalt()
        val hash = PasswordHasher.hash(password, salt)
        val user = UserEntity(
            id = remoteUserId,
            username = username,
            email = email,
            fullName = fullName,
            passwordHash = hash,
            passwordSalt = salt,
            role = safeRole,
            isActive = true,
            activeDeviceId = deviceId
        )
        masterDao.insertUser(user)
        registerSingleActiveDevice(user.id, deviceId, deviceName)
        tokenStore.saveSession(user.id, deviceId, remoteAccess, remoteRefresh)
        _currentUser.value = user
        _hasAnyUser.value = true
        logAudit(user.id, "REGISTER", "USER", user.id, "Registered role=$safeRole on $deviceName", deviceId)
        return AuthResult.Success(user, "Account created")
    }

    suspend fun logout() {
        val user = _currentUser.value
        if (user != null) {
            logAudit(user.id, "LOGOUT", "USER", user.id, "User signed out", currentDeviceIdentifier())
            // Release single active device lock so user can re-login on another device if desired
            masterDao.updateUser(user.copy(activeDeviceId = null, updatedAt = System.currentTimeMillis()))
        }
        tokenStore.clearSession()
        _currentUser.value = null
    }

    private suspend fun registerSingleActiveDevice(userId: String, deviceId: String, deviceName: String) {
        masterDao.deactivateOtherDevices(userId, deviceId)
        val existing = masterDao.findDevice(userId, deviceId)
        val now = System.currentTimeMillis()
        masterDao.upsertDevice(
            DeviceEntity(
                id = existing?.id ?: IdGen.uuid(),
                userId = userId,
                deviceName = deviceName,
                deviceIdentifier = deviceId,
                isActive = true,
                lastLoginAt = now,
                registeredAt = existing?.registeredAt ?: now
            )
        )
    }

    private suspend fun logAudit(
        userId: String,
        action: String,
        entityType: String,
        entityId: String,
        details: String,
        deviceId: String
    ) {
        finDao.insertAuditLog(
            AuditLogEntity(
                id = IdGen.uuid(),
                userId = userId,
                action = action,
                entityType = entityType,
                entityId = entityId,
                details = details,
                deviceId = deviceId
            )
        )
    }
}
