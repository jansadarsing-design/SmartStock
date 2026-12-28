package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.core.BackupCrypto
import com.example.core.IdGen
import com.example.core.PreferencesManager
import com.example.core.SecureTokenStore
import com.example.core.Sha256
import com.example.data.local.SmartStockDatabase
import com.example.data.local.entities.*
import com.example.data.remote.ApiClientFactory
import com.example.data.remote.CloudBackupMetaDto
import com.example.data.remote.CloudBackupUploadRequest
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

@JsonClass(generateAdapter = true)
data class DatabaseSnapshot(
    val schemaVersion: Int = 1,
    val createdAt: Long,
    val users: List<UserEntity> = emptyList(),
    val devices: List<DeviceEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val units: List<UnitEntity> = emptyList(),
    val products: List<ProductEntity> = emptyList(),
    val productBarcodes: List<ProductBarcodeEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val stockIns: List<StockInEntity> = emptyList(),
    val stockInItems: List<StockInItemEntity> = emptyList(),
    val sales: List<SaleEntity> = emptyList(),
    val saleItems: List<SaleItemEntity> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val inventoryBalances: List<InventoryBalanceEntity> = emptyList(),
    val purchaseReturns: List<PurchaseReturnEntity> = emptyList(),
    val salesReturns: List<SalesReturnEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val customerLedgers: List<CustomerLedgerEntity> = emptyList(),
    val supplierLedgers: List<SupplierLedgerEntity> = emptyList(),
    val cashAccounts: List<CashAccountEntity> = emptyList(),
    val cashTransactions: List<CashTransactionEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val syncQueue: List<SyncQueueEntity> = emptyList(),
    val syncLogs: List<SyncLogEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val deletedRecords: List<DeletedRecordEntity> = emptyList()
)

@JsonClass(generateAdapter = true)
data class EncryptedBackupEnvelope(
    val format: String = "SMARTSTOCK_ENC_BACKUP_V1",
    val checksumSha256: String,
    val createdAt: Long,
    val encryptedPayload: String
)

/**
 * Separate Backup & Restore Engine (completely independent of manual Sync).
 * Supports encrypted local backup files (AES-256-GCM + SHA-256 integrity checksum)
 * via Android Storage Access Framework and cloud backup snapshots via PHP HTTPS API.
 */
class BackupRepository(
    private val context: Context,
    private val db: SmartStockDatabase,
    private val tokenStore: SecureTokenStore,
    private val prefsManager: PreferencesManager,
    private val authRepo: AuthRepository
) {
    private val master = db.masterDao()
    private val tx = db.transactionDao()
    private val fin = db.financeAndSyncDao()
    private val moshi = ApiClientFactory.moshi

    suspend fun createSnapshot(): DatabaseSnapshot = withContext(Dispatchers.IO) {
        DatabaseSnapshot(
            schemaVersion = 1,
            createdAt = System.currentTimeMillis(),
            users = master.getAllUsersSnapshot(),
            devices = master.getAllDevicesSnapshot(),
            categories = master.getAllCategoriesSnapshot(),
            units = master.getAllUnitsSnapshot(),
            products = master.getAllProductsSnapshot(),
            productBarcodes = master.getAllBarcodesSnapshot(),
            suppliers = master.getAllSuppliersSnapshot(),
            customers = master.getAllCustomersSnapshot(),
            stockIns = tx.getAllStockInsSnapshot(),
            stockInItems = tx.getAllStockInItemsSnapshot(),
            sales = tx.getAllSalesSnapshot(),
            saleItems = tx.getAllSaleItemsSnapshot(),
            stockMovements = tx.getAllStockMovementsSnapshot(),
            inventoryBalances = tx.getAllInventoryBalancesSnapshot(),
            purchaseReturns = tx.getAllPurchaseReturnsSnapshot(),
            salesReturns = tx.getAllSalesReturnsSnapshot(),
            payments = fin.getAllPaymentsSnapshot(),
            customerLedgers = fin.getAllCustomerLedgerSnapshot(),
            supplierLedgers = fin.getAllSupplierLedgerSnapshot(),
            cashAccounts = fin.getAllCashAccountsSnapshot(),
            cashTransactions = fin.getAllCashTransactionsSnapshot(),
            expenses = fin.getAllExpensesSnapshot(),
            syncQueue = fin.getAllSyncQueueSnapshot(),
            syncLogs = fin.getAllSyncLogsSnapshot(),
            auditLogs = fin.getAllAuditLogsSnapshot(),
            deletedRecords = fin.getAllDeletedRecordsSnapshot()
        )
    }

    suspend fun exportEncryptedBackupToUri(uri: Uri, passphrase: String): Result<String> = runCatching {
        require(passphrase.length >= 4) { "Backup passphrase must be at least 4 characters." }
        withContext(Dispatchers.IO) {
            val snapshot = createSnapshot()
            val plainJson = moshi.adapter(DatabaseSnapshot::class.java).toJson(snapshot)
            val checksum = Sha256.hex(plainJson)
            val encrypted = BackupCrypto.encrypt(plainJson, passphrase)
            val envelope = EncryptedBackupEnvelope(
                checksumSha256 = checksum,
                createdAt = snapshot.createdAt,
                encryptedPayload = encrypted
            )
            val fileContent = moshi.adapter(EncryptedBackupEnvelope::class.java).toJson(envelope)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(fileContent.toByteArray(StandardCharsets.UTF_8))
            } ?: error("Unable to open backup destination.")
            prefsManager.setLastBackupAt(snapshot.createdAt)
            checksum.take(12).uppercase()
        }
    }

    suspend fun importAndRestoreBackupFromUri(uri: Uri, passphrase: String): Result<Int> = runCatching {
        require(passphrase.length >= 4) { "Enter the backup passphrase." }
        withContext(Dispatchers.IO) {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input, StandardCharsets.UTF_8)).readText()
            } ?: error("Unable to read backup file.")

            val envelope = moshi.adapter(EncryptedBackupEnvelope::class.java).fromJson(raw)
                ?: error("Invalid SmartStock backup format.")
            require(envelope.format == "SMARTSTOCK_ENC_BACKUP_V1") { "Unsupported backup file format." }

            val decryptedJson = try {
                BackupCrypto.decrypt(envelope.encryptedPayload, passphrase)
            } catch (_: Exception) {
                error("Incorrect passphrase or corrupted backup file.")
            }

            val computedChecksum = Sha256.hex(decryptedJson)
            require(computedChecksum.equals(envelope.checksumSha256, ignoreCase = true)) {
                "Backup integrity check failed (SHA-256 mismatch)."
            }

            val snapshot = moshi.adapter(DatabaseSnapshot::class.java).fromJson(decryptedJson)
                ?: error("Backup contents could not be parsed.")

            restoreSnapshotAtomically(snapshot)
        }
    }

    private suspend fun restoreSnapshotAtomically(snapshot: DatabaseSnapshot): Int {
        db.withTransaction {
            if (snapshot.users.isNotEmpty()) master.upsertUsers(snapshot.users)
            if (snapshot.devices.isNotEmpty()) master.upsertDevices(snapshot.devices)
            if (snapshot.categories.isNotEmpty()) master.upsertCategories(snapshot.categories)
            if (snapshot.units.isNotEmpty()) master.upsertUnits(snapshot.units)
            if (snapshot.products.isNotEmpty()) master.upsertProducts(snapshot.products)
            if (snapshot.productBarcodes.isNotEmpty()) master.upsertBarcodes(snapshot.productBarcodes)
            if (snapshot.suppliers.isNotEmpty()) master.upsertSuppliers(snapshot.suppliers)
            if (snapshot.customers.isNotEmpty()) master.upsertCustomers(snapshot.customers)
            if (snapshot.stockIns.isNotEmpty()) tx.upsertStockIns(snapshot.stockIns)
            if (snapshot.stockInItems.isNotEmpty()) tx.upsertStockInItems(snapshot.stockInItems)
            if (snapshot.sales.isNotEmpty()) tx.upsertSales(snapshot.sales)
            if (snapshot.saleItems.isNotEmpty()) tx.upsertSaleItems(snapshot.saleItems)
            if (snapshot.stockMovements.isNotEmpty()) tx.upsertStockMovements(snapshot.stockMovements)
            if (snapshot.inventoryBalances.isNotEmpty()) tx.upsertInventoryBalances(snapshot.inventoryBalances)
            if (snapshot.purchaseReturns.isNotEmpty()) tx.upsertPurchaseReturns(snapshot.purchaseReturns)
            if (snapshot.salesReturns.isNotEmpty()) tx.upsertSalesReturns(snapshot.salesReturns)
            if (snapshot.payments.isNotEmpty()) fin.upsertPayments(snapshot.payments)
            if (snapshot.customerLedgers.isNotEmpty()) fin.upsertCustomerLedgers(snapshot.customerLedgers)
            if (snapshot.supplierLedgers.isNotEmpty()) fin.upsertSupplierLedgers(snapshot.supplierLedgers)
            if (snapshot.cashAccounts.isNotEmpty()) fin.upsertCashAccounts(snapshot.cashAccounts)
            if (snapshot.cashTransactions.isNotEmpty()) fin.upsertCashTransactions(snapshot.cashTransactions)
            if (snapshot.expenses.isNotEmpty()) fin.upsertExpenses(snapshot.expenses)
            if (snapshot.syncQueue.isNotEmpty()) fin.upsertSyncQueue(snapshot.syncQueue)
            if (snapshot.syncLogs.isNotEmpty()) fin.upsertSyncLogs(snapshot.syncLogs)
            if (snapshot.auditLogs.isNotEmpty()) fin.upsertAuditLogs(snapshot.auditLogs)
            if (snapshot.deletedRecords.isNotEmpty()) fin.upsertDeletedRecords(snapshot.deletedRecords)
        }
        return snapshot.products.size + snapshot.sales.size + snapshot.stockIns.size
    }

    suspend fun uploadCloudBackup(passphrase: String): Result<CloudBackupMetaDto> = runCatching {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters." }
        val prefs = prefsManager.preferences.first()
        require(authRepo.isOnline()) { "Internet connection is required for cloud backup." }
        require(prefs.serverBaseUrl.isNotBlank()) { "Configure your HTTPS server URL in Settings first." }
        val api = ApiClientFactory.create(prefs.serverBaseUrl) ?: error("Invalid HTTPS server URL.")
        val token = tokenStore.getAccessToken() ?: error("Sign in online to upload cloud backup.")

        val snapshot = createSnapshot()
        val json = moshi.adapter(DatabaseSnapshot::class.java).toJson(snapshot)
        val checksum = Sha256.hex(json)
        val encrypted = BackupCrypto.encrypt(json, passphrase)
        val id = IdGen.uuid()
        val res = api.uploadBackup(
            "Bearer $token",
            CloudBackupUploadRequest(
                backupId = id,
                fileName = "smartstock_backup_${snapshot.createdAt}.ssb",
                checksumSha256 = checksum,
                encryptedPayload = encrypted,
                createdAt = snapshot.createdAt
            )
        )
        if (!res.isSuccessful || res.body() == null) {
            error("Cloud upload failed (HTTP ${res.code()}).")
        }
        prefsManager.setLastBackupAt(snapshot.createdAt)
        res.body()!!
    }

    suspend fun listCloudBackups(): Result<List<CloudBackupMetaDto>> = runCatching {
        val prefs = prefsManager.preferences.first()
        require(authRepo.isOnline()) { "Device is offline." }
        require(prefs.serverBaseUrl.isNotBlank()) { "Configure your HTTPS server URL in Settings." }
        val api = ApiClientFactory.create(prefs.serverBaseUrl) ?: error("Invalid HTTPS server URL.")
        val token = tokenStore.getAccessToken() ?: error("Sign in online to view cloud backups.")
        val res = api.listBackups("Bearer $token")
        if (!res.isSuccessful || res.body() == null) error("Unable to fetch cloud backups (HTTP ${res.code()}).")
        res.body()!!
    }

    suspend fun restoreFromCloudBackup(backupId: String, passphrase: String): Result<Int> = runCatching {
        val prefs = prefsManager.preferences.first()
        require(authRepo.isOnline()) { "Device is offline." }
        val api = ApiClientFactory.create(prefs.serverBaseUrl) ?: error("Invalid HTTPS server URL.")
        val token = tokenStore.getAccessToken() ?: error("Sign in online first.")
        val res = api.downloadBackup("Bearer $token", backupId)
        val dto = res.body() ?: error("Backup download failed (HTTP ${res.code()}).")
        val decrypted = BackupCrypto.decrypt(dto.encryptedPayload, passphrase)
        require(Sha256.hex(decrypted).equals(dto.checksumSha256, ignoreCase = true)) {
            "Cloud backup integrity verification failed."
        }
        val snapshot = moshi.adapter(DatabaseSnapshot::class.java).fromJson(decrypted)
            ?: error("Could not parse cloud backup.")
        restoreSnapshotAtomically(snapshot)
    }
}
