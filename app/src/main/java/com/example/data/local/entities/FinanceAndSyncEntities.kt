package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "payments",
    indices = [Index(value = ["partyType", "partyId"]), Index(value = ["createdAt"])]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val partyType: String, // CUSTOMER, SUPPLIER
    val partyId: String?,
    val referenceType: String, // SALE, STOCK_IN, SETTLEMENT
    val referenceId: String,
    val amountMinor: Long,
    val currencyCode: String = "AFN",
    val paymentMethod: String = "CASH",
    val cashAccountId: String? = null,
    val notes: String = "",
    val createdByUserId: String,
    val syncStatus: String = "PENDING",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "customer_ledger",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["customerId"]), Index(value = ["createdAt"])]
)
data class CustomerLedgerEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val entryType: String, // SALE_CREDIT, PAYMENT, RETURN, OPENING
    val referenceId: String,
    val debitMinor: Long, // increases customer receivable
    val creditMinor: Long, // decreases customer receivable
    val balanceAfterMinor: Long,
    val currencyCode: String = "AFN",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "supplier_ledger",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["supplierId"]), Index(value = ["createdAt"])]
)
data class SupplierLedgerEntity(
    @PrimaryKey val id: String,
    val supplierId: String,
    val entryType: String, // PURCHASE_CREDIT, PAYMENT, RETURN, OPENING
    val referenceId: String,
    val debitMinor: Long, // increases amount we owe supplier
    val creditMinor: Long, // decreases amount we owe supplier
    val balanceAfterMinor: Long,
    val currencyCode: String = "AFN",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "cash_accounts")
data class CashAccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val currencyCode: String = "AFN",
    val balanceMinor: Long = 0L,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "cash_transactions",
    foreignKeys = [
        ForeignKey(
            entity = CashAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["cashAccountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["cashAccountId"]), Index(value = ["createdAt"])]
)
data class CashTransactionEntity(
    @PrimaryKey val id: String,
    val cashAccountId: String,
    val txType: String, // SALE_IN, STOCK_IN_OUT, CUSTOMER_PAYMENT, SUPPLIER_PAYMENT, EXPENSE, DEPOSIT, WITHDRAWAL, RETURN_REFUND
    val referenceType: String,
    val referenceId: String,
    val amountMinor: Long, // signed (+ inflow, - outflow)
    val balanceAfterMinor: Long,
    val currencyCode: String = "AFN",
    val description: String = "",
    val createdByUserId: String,
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = CashAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["cashAccountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["cashAccountId"]), Index(value = ["expenseDate"])]
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val category: String,
    val amountMinor: Long,
    val currencyCode: String = "AFN",
    val cashAccountId: String,
    val notes: String = "",
    val expenseDate: Long = System.currentTimeMillis(),
    val createdByUserId: String,
    val syncStatus: String = "PENDING",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "sync_queue",
    indices = [
        Index(value = ["idempotencyKey"], unique = true),
        Index(value = ["status"]),
        Index(value = ["createdAt"])
    ]
)
data class SyncQueueEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val operation: String, // CREATE, UPDATE, DELETE
    val payloadJson: String,
    val idempotencyKey: String,
    val status: String = "PENDING", // PENDING, SYNCED, FAILED, CONFLICT
    val retryCount: Int = 0,
    val lastError: String? = null,
    val version: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "sync_logs", indices = [Index(value = ["startedAt"])])
data class SyncLogEntity(
    @PrimaryKey val id: String,
    val startedAt: Long,
    val completedAt: Long,
    val status: String, // SUCCESS, PARTIAL, FAILED, OFFLINE
    val uploadedCount: Int = 0,
    val downloadedCount: Int = 0,
    val conflictCount: Int = 0,
    val message: String = ""
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "audit_logs", indices = [Index(value = ["createdAt"]), Index(value = ["entityType"])])
data class AuditLogEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val details: String,
    val deviceId: String,
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "deleted_records", indices = [Index(value = ["entityType", "entityId"])])
data class DeletedRecordEntity(
    @PrimaryKey val id: String,
    val entityType: String,
    val entityId: String,
    val deletedByUserId: String,
    val deletedAt: Long = System.currentTimeMillis(),
    val synced: Boolean = false
)
