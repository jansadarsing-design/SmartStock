package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entities.AuditLogEntity
import com.example.data.local.entities.CashAccountEntity
import com.example.data.local.entities.CashTransactionEntity
import com.example.data.local.entities.CustomerLedgerEntity
import com.example.data.local.entities.DeletedRecordEntity
import com.example.data.local.entities.ExpenseEntity
import com.example.data.local.entities.PaymentEntity
import com.example.data.local.entities.SupplierLedgerEntity
import com.example.data.local.entities.SyncLogEntity
import com.example.data.local.entities.SyncQueueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceAndSyncDao {
    // Payments
    @Query("SELECT * FROM payments ORDER BY createdAt DESC LIMIT 200")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE partyType = :partyType AND partyId = :partyId ORDER BY createdAt DESC")
    fun observePaymentsForParty(partyType: String, partyId: String): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments")
    suspend fun getAllPaymentsSnapshot(): List<PaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: PaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayments(items: List<PaymentEntity>)

    // Ledgers
    @Query("SELECT * FROM customer_ledger WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeCustomerLedger(customerId: String): Flow<List<CustomerLedgerEntity>>

    @Query("SELECT * FROM customer_ledger")
    suspend fun getAllCustomerLedgerSnapshot(): List<CustomerLedgerEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomerLedger(entry: CustomerLedgerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomerLedgers(items: List<CustomerLedgerEntity>)

    @Query("SELECT * FROM supplier_ledger WHERE supplierId = :supplierId ORDER BY createdAt DESC")
    fun observeSupplierLedger(supplierId: String): Flow<List<SupplierLedgerEntity>>

    @Query("SELECT * FROM supplier_ledger")
    suspend fun getAllSupplierLedgerSnapshot(): List<SupplierLedgerEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSupplierLedger(entry: SupplierLedgerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupplierLedgers(items: List<SupplierLedgerEntity>)

    // Cash Accounts
    @Query("SELECT * FROM cash_accounts WHERE isActive = 1 ORDER BY isDefault DESC, currencyCode ASC")
    fun observeCashAccounts(): Flow<List<CashAccountEntity>>

    @Query("SELECT * FROM cash_accounts WHERE id = :id LIMIT 1")
    suspend fun getCashAccountById(id: String): CashAccountEntity?

    @Query("SELECT * FROM cash_accounts WHERE currencyCode = :currency AND isActive = 1 ORDER BY isDefault DESC LIMIT 1")
    suspend fun getDefaultCashAccount(currency: String): CashAccountEntity?

    @Query("SELECT * FROM cash_accounts")
    suspend fun getAllCashAccountsSnapshot(): List<CashAccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashAccount(account: CashAccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashAccounts(items: List<CashAccountEntity>)

    @Update
    suspend fun updateCashAccount(account: CashAccountEntity)

    // Cash Transactions
    @Query("SELECT * FROM cash_transactions ORDER BY createdAt DESC LIMIT 200")
    fun observeCashTransactions(): Flow<List<CashTransactionEntity>>

    @Query("SELECT * FROM cash_transactions")
    suspend fun getAllCashTransactionsSnapshot(): List<CashTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCashTransaction(tx: CashTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashTransactions(items: List<CashTransactionEntity>)

    // Expenses
    @Query("SELECT * FROM expenses ORDER BY expenseDate DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE expenseDate >= :sinceMillis ORDER BY expenseDate DESC")
    fun observeExpensesSince(sinceMillis: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpensesSnapshot(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpenses(items: List<ExpenseEntity>)

    // Sync Queue
    @Query("SELECT * FROM sync_queue ORDER BY createdAt DESC")
    fun observeSyncQueue(): Flow<List<SyncQueueEntity>>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status IN ('PENDING', 'FAILED')")
    fun observePendingSyncCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'CONFLICT'")
    fun observeConflictCount(): Flow<Int>

    @Query("SELECT * FROM sync_queue WHERE status IN ('PENDING', 'FAILED') ORDER BY createdAt ASC")
    suspend fun getPendingSyncItems(): List<SyncQueueEntity>

    @Query("SELECT * FROM sync_queue")
    suspend fun getAllSyncQueueSnapshot(): List<SyncQueueEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueueSync(item: SyncQueueEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncQueue(items: List<SyncQueueEntity>)

    @Query("UPDATE sync_queue SET status = :status, retryCount = :retryCount, lastError = :error, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSyncItemStatus(id: String, status: String, retryCount: Int, error: String?, updatedAt: Long)

    // Sync Logs
    @Query("SELECT * FROM sync_logs ORDER BY startedAt DESC LIMIT 50")
    fun observeSyncLogs(): Flow<List<SyncLogEntity>>

    @Query("SELECT * FROM sync_logs")
    suspend fun getAllSyncLogsSnapshot(): List<SyncLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSyncLog(log: SyncLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncLogs(items: List<SyncLogEntity>)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 200")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs")
    suspend fun getAllAuditLogsSnapshot(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAuditLogs(items: List<AuditLogEntity>)

    // Deleted Records
    @Query("SELECT * FROM deleted_records ORDER BY deletedAt DESC")
    suspend fun getAllDeletedRecordsSnapshot(): List<DeletedRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeletedRecord(record: DeletedRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeletedRecords(items: List<DeletedRecordEntity>)
}
