package com.example.data.local.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "users",
    indices = [
        Index(value = ["username"], unique = true),
        Index(value = ["email"], unique = true)
    ]
)
data class UserEntity(
    @PrimaryKey val id: String,
    val username: String,
    val email: String,
    val fullName: String,
    val passwordHash: String,
    val passwordSalt: String,
    val role: String, // ADMIN, MANAGER, CASHIER
    val isActive: Boolean = true,
    val activeDeviceId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "devices",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["userId"]), Index(value = ["deviceIdentifier"])]
)
data class DeviceEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val deviceName: String,
    val deviceIdentifier: String,
    val isActive: Boolean = true,
    val lastLoginAt: Long = System.currentTimeMillis(),
    val registeredAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "categories", indices = [Index(value = ["name"])])
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String = "#0B6B53",
    val isDeleted: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "units", indices = [Index(value = ["shortCode"], unique = true)])
data class UnitEntity(
    @PrimaryKey val id: String,
    val name: String,
    val shortCode: String,
    val allowDecimal: Boolean = false,
    val isDeleted: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "products",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = UnitEntity::class,
            parentColumns = ["id"],
            childColumns = ["unitId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["sku"], unique = true),
        Index(value = ["primaryBarcode"]),
        Index(value = ["categoryId"]),
        Index(value = ["unitId"]),
        Index(value = ["name"])
    ]
)
data class ProductEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sku: String,
    val primaryBarcode: String = "",
    val categoryId: String,
    val unitId: String,
    val currentPurchasePriceMinor: Long,
    val currentRetailPriceMinor: Long,
    val currencyCode: String = "AFN",
    val currentStockScaled: Long = 0L,
    val minStockScaled: Long = 5000L, // default 5.000
    val imageUri: String? = null,
    val status: String = "ACTIVE", // ACTIVE, INACTIVE
    val version: Int = 1,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(
    tableName = "product_barcodes",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["productId"]),
        Index(value = ["barcode"], unique = true)
    ]
)
data class ProductBarcodeEntity(
    @PrimaryKey val id: String,
    val productId: String,
    val barcode: String,
    val label: String = "Secondary",
    val createdAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "suppliers", indices = [Index(value = ["name"])])
data class SupplierEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val balanceMinor: Long = 0L, // Positive = amount we owe supplier
    val currencyCode: String = "AFN",
    val version: Int = 1,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
@Entity(tableName = "customers", indices = [Index(value = ["name"])])
data class CustomerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val balanceMinor: Long = 0L, // Positive = customer owes us
    val creditLimitMinor: Long = 0L,
    val currencyCode: String = "AFN",
    val version: Int = 1,
    val isDeleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
