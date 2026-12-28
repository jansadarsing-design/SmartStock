package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "stock_in",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["documentNumber"], unique = true),
        Index(value = ["supplierId"]),
        Index(value = ["createdAt"])
    ]
)
data class StockInEntity(
    @PrimaryKey val id: String,
    val documentNumber: String,
    val supplierId: String? = null,
    val currencyCode: String = "AFN",
    val totalAmountMinor: Long,
    val paidAmountMinor: Long,
    val balanceDueMinor: Long,
    val paymentMethod: String = "CASH", // CASH, CREDIT, PARTIAL
    val notes: String = "",
    val status: String = "CONFIRMED",
    val createdByUserId: String,
    val deviceId: String,
    val syncStatus: String = "PENDING",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "stock_in_items",
    foreignKeys = [
        ForeignKey(
            entity = StockInEntity::class,
            parentColumns = ["id"],
            childColumns = ["stockInId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["stockInId"]),
        Index(value = ["productId"])
    ]
)
data class StockInItemEntity(
    @PrimaryKey val id: String,
    val stockInId: String,
    val productId: String,
    val productNameSnapshot: String,
    val skuSnapshot: String,
    val previousStockScaled: Long,
    val addedQuantityScaled: Long,
    val updatedTotalStockScaled: Long,
    val existingPurchasePriceMinor: Long,
    val newPurchasePriceMinor: Long,
    val existingRetailPriceMinor: Long,
    val newRetailPriceMinor: Long,
    val purchasePriceUpdated: Boolean,
    val retailPriceUpdated: Boolean,
    val lineTotalMinor: Long
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "sales",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["customerId"]),
        Index(value = ["createdAt"])
    ]
)
data class SaleEntity(
    @PrimaryKey val id: String,
    val invoiceNumber: String,
    val customerId: String? = null,
    val currencyCode: String = "AFN",
    val subtotalMinor: Long,
    val itemDiscountTotalMinor: Long,
    val invoiceDiscountMinor: Long,
    val totalAmountMinor: Long,
    val paidAmountMinor: Long,
    val balanceDueMinor: Long,
    val paymentMethod: String = "CASH", // CASH, CREDIT, CARD, PARTIAL
    val paymentStatus: String = "PAID", // PAID, PARTIAL, CREDIT
    val notes: String = "",
    val status: String = "CONFIRMED", // CONFIRMED, RETURNED
    val createdByUserId: String,
    val deviceId: String,
    val syncStatus: String = "PENDING",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["saleId"]),
        Index(value = ["productId"])
    ]
)
data class SaleItemEntity(
    @PrimaryKey val id: String,
    val saleId: String,
    val productId: String,
    val productNameSnapshot: String,
    val skuSnapshot: String,
    val quantityScaled: Long,
    val unitPriceMinor: Long,
    val costPriceSnapshotMinor: Long,
    val discountMinor: Long,
    val lineTotalMinor: Long,
    val priceOverridden: Boolean = false,
    val authorizedByUserId: String? = null
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "stock_movements",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["productId"]),
        Index(value = ["movementType"]),
        Index(value = ["createdAt"])
    ]
)
data class StockMovementEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val movementType: String, // STOCK_IN, SALE, SALE_RETURN, PURCHASE_RETURN, DAMAGED, ADJUSTMENT_IN, ADJUSTMENT_OUT
    val referenceType: String,
    val referenceId: String,
    val quantityDeltaScaled: Long, // positive adds stock, negative removes stock
    val balanceBeforeScaled: Long,
    val balanceAfterScaled: Long,
    val unitCostMinor: Long,
    val unitPriceMinor: Long,
    val notes: String = "",
    val createdByUserId: String,
    val syncStatus: String = "PENDING",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "inventory_balances",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class InventoryBalanceEntity(
    @PrimaryKey val productId: String,
    val currentStockScaled: Long = 0L,
    val totalStockInScaled: Long = 0L,
    val totalStockOutScaled: Long = 0L,
    val totalSalesReturnScaled: Long = 0L,
    val totalPurchaseReturnScaled: Long = 0L,
    val totalDamagedScaled: Long = 0L,
    val totalAdjustedScaled: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "purchase_returns",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["productId"]), Index(value = ["supplierId"]), Index(value = ["createdAt"])]
)
data class PurchaseReturnEntity(
    @PrimaryKey val id: String,
    val returnNumber: String,
    val stockInId: String? = null,
    val supplierId: String? = null,
    val productId: String,
    val quantityScaled: Long,
    val unitPriceMinor: Long,
    val totalMinor: Long,
    val currencyCode: String = "AFN",
    val reason: String = "",
    val createdByUserId: String,
    val syncStatus: String = "PENDING",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "sales_returns",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index(value = ["productId"]), Index(value = ["customerId"]), Index(value = ["createdAt"])]
)
data class SalesReturnEntity(
    @PrimaryKey val id: String,
    val returnNumber: String,
    val saleId: String? = null,
    val customerId: String? = null,
    val productId: String,
    val quantityScaled: Long,
    val unitPriceMinor: Long,
    val totalMinor: Long,
    val currencyCode: String = "AFN",
    val reason: String = "",
    val createdByUserId: String,
    val syncStatus: String = "PENDING",
    val createdAt: Long = System.currentTimeMillis()
)
