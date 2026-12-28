package com.example.data.repository

import com.example.core.IdGen
import com.example.core.PreferencesManager
import com.example.core.SecureTokenStore
import com.example.data.local.SmartStockDatabase
import com.example.data.local.entities.SyncLogEntity
import com.example.data.local.entities.SyncQueueEntity
import com.example.data.remote.ApiClientFactory
import com.example.data.remote.SyncPushItemDto
import com.example.data.remote.SyncPushRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

data class SyncOutcome(
    val status: String,
    val message: String,
    val uploaded: Int = 0,
    val downloaded: Int = 0,
    val conflicts: Int = 0
)

/**
 * Manual Synchronization Engine.
 * NEVER runs automatically in the background; executes strictly when the user presses Sync.
 * Preserves unsynchronized local transactions and prevents duplicates via UUID idempotency keys.
 */
class SyncRepository(
    private val db: SmartStockDatabase,
    private val authRepo: AuthRepository,
    private val tokenStore: SecureTokenStore,
    private val prefsManager: PreferencesManager
) {
    private val fin = db.financeAndSyncDao()
    private val tx = db.transactionDao()

    val syncQueue: Flow<List<SyncQueueEntity>> = fin.observeSyncQueue()
    val pendingSyncCount: Flow<Int> = fin.observePendingSyncCount()
    val conflictCount: Flow<Int> = fin.observeConflictCount()
    val syncLogs: Flow<List<SyncLogEntity>> = fin.observeSyncLogs()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    suspend fun runManualSync(): SyncOutcome {
        if (_isSyncing.value) return SyncOutcome("BUSY", "Synchronization already in progress.")
        _isSyncing.value = true
        val startedAt = System.currentTimeMillis()
        try {
            val prefs = prefsManager.preferences.first()
            val pending = fin.getPendingSyncItems()

            if (!authRepo.isOnline()) {
                val msg = "Device is offline. ${pending.size} local records safely queued."
                fin.insertSyncLog(
                    SyncLogEntity(
                        id = IdGen.uuid(),
                        startedAt = startedAt,
                        completedAt = System.currentTimeMillis(),
                        status = "OFFLINE",
                        message = msg
                    )
                )
                return SyncOutcome("OFFLINE", msg)
            }

            if (prefs.serverBaseUrl.isBlank()) {
                val msg = "No HTTPS server URL configured yet. ${pending.size} local changes preserved safely."
                fin.insertSyncLog(
                    SyncLogEntity(
                        id = IdGen.uuid(),
                        startedAt = startedAt,
                        completedAt = System.currentTimeMillis(),
                        status = "OFFLINE",
                        message = msg
                    )
                )
                return SyncOutcome("NO_SERVER", msg)
            }

            val api = ApiClientFactory.create(prefs.serverBaseUrl)
                ?: return SyncOutcome("FAILED", "Invalid server URL. Only HTTPS servers are permitted.")

            val token = tokenStore.getAccessToken()
                ?: return SyncOutcome("FAILED", "Authentication token missing. Please sign in online.")

            val bearer = "Bearer $token"
            val deviceId = authRepo.currentDeviceIdentifier()
            var uploaded = 0
            var conflicts = 0

            if (pending.isNotEmpty()) {
                val batchKey = IdGen.uuid()
                val req = SyncPushRequest(
                    deviceId = deviceId,
                    items = pending.map {
                        SyncPushItemDto(
                            id = it.id,
                            entityType = it.entityType,
                            entityId = it.entityId,
                            operation = it.operation,
                            payloadJson = it.payloadJson,
                            idempotencyKey = it.idempotencyKey,
                            version = it.version
                        )
                    }
                )
                val pushRes = api.pushSync(bearer, batchKey, req)
                if (!pushRes.isSuccessful || pushRes.body() == null) {
                    val errMsg = "Server returned HTTP ${pushRes.code()}. All local changes kept intact."
                    val now = System.currentTimeMillis()
                    pending.forEach { item ->
                        fin.updateSyncItemStatus(item.id, "FAILED", item.retryCount + 1, errMsg, now)
                    }
                    fin.insertSyncLog(
                        SyncLogEntity(
                            id = IdGen.uuid(),
                            startedAt = startedAt,
                            completedAt = now,
                            status = "FAILED",
                            message = errMsg
                        )
                    )
                    return SyncOutcome("FAILED", errMsg)
                }

                val body = pushRes.body()!!
                val now = System.currentTimeMillis()
                val syncedSet = (body.syncedIds + body.duplicateIds).toSet()
                val conflictSet = body.conflictIds.toSet()
                val failedSet = body.failedIds.toSet()

                pending.forEach { item ->
                    when (item.id) {
                        in syncedSet -> {
                            fin.updateSyncItemStatus(item.id, "SYNCED", item.retryCount, null, now)
                            if (item.entityType == "STOCK_IN") tx.markStockInSynced(item.entityId)
                            if (item.entityType == "SALE") tx.markSaleSynced(item.entityId)
                            if (item.entityType == "STOCK_MOVEMENT") tx.markMovementSynced(item.entityId)
                            uploaded++
                        }
                        in conflictSet -> {
                            fin.updateSyncItemStatus(item.id, "CONFLICT", item.retryCount, "Server version conflict — local preserved", now)
                            conflicts++
                        }
                        in failedSet -> {
                            fin.updateSyncItemStatus(item.id, "FAILED", item.retryCount + 1, body.message.ifEmpty { "Rejected" }, now)
                        }
                    }
                }
            }

            // Pull server changes since last sync (never overwrites pending local records)
            val pullRes = api.pullSync(bearer, prefs.lastSyncAt)
            val downloaded = if (pullRes.isSuccessful && pullRes.body() != null) {
                pullRes.body()!!.changes.size
            } else {
                0
            }

            val completedAt = System.currentTimeMillis()
            val status = when {
                conflicts > 0 -> "PARTIAL"
                else -> "SUCCESS"
            }
            val msg = "Uploaded $uploaded, pulled $downloaded, conflicts $conflicts."
            prefsManager.setLastSyncAt(completedAt)
            fin.insertSyncLog(
                SyncLogEntity(
                    id = IdGen.uuid(),
                    startedAt = startedAt,
                    completedAt = completedAt,
                    status = status,
                    uploadedCount = uploaded,
                    downloadedCount = downloaded,
                    conflictCount = conflicts,
                    message = msg
                )
            )
            return SyncOutcome(status, msg, uploaded, downloaded, conflicts)
        } catch (e: Exception) {
            val msg = "Sync failed: ${e.message ?: "Network error"}. Local data preserved."
            fin.insertSyncLog(
                SyncLogEntity(
                    id = IdGen.uuid(),
                    startedAt = startedAt,
                    completedAt = System.currentTimeMillis(),
                    status = "FAILED",
                    message = msg
                )
            )
            return SyncOutcome("FAILED", msg)
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun markConflictKeepLocal(queueItemId: String) {
        val now = System.currentTimeMillis()
        fin.updateSyncItemStatus(queueItemId, "PENDING", 0, "Marked retry keeping local version", now)
    }
}
