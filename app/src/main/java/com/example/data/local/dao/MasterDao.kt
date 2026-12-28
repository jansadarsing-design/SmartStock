package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entities.CategoryEntity
import com.example.data.local.entities.CustomerEntity
import com.example.data.local.entities.DeviceEntity
import com.example.data.local.entities.ProductBarcodeEntity
import com.example.data.local.entities.ProductEntity
import com.example.data.local.entities.SupplierEntity
import com.example.data.local.entities.UnitEntity
import com.example.data.local.entities.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MasterDao {
    // Users & Devices
    @Query("SELECT * FROM users WHERE (username = :identifier OR email = :identifier) LIMIT 1")
    suspend fun findUserByIdentifier(identifier: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: String): UserEntity?

    @Query("SELECT * FROM users")
    suspend fun getAllUsersSnapshot(): List<UserEntity>

    @Query("SELECT COUNT(*) FROM users")
    suspend fun getUserCount(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUsers(users: List<UserEntity>)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("SELECT * FROM devices WHERE userId = :userId ORDER BY lastLoginAt DESC")
    fun observeDevicesForUser(userId: String): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices")
    suspend fun getAllDevicesSnapshot(): List<DeviceEntity>

    @Query("UPDATE devices SET isActive = 0 WHERE userId = :userId AND deviceIdentifier != :activeDeviceIdentifier")
    suspend fun deactivateOtherDevices(userId: String, activeDeviceIdentifier: String)

    @Query("SELECT * FROM devices WHERE userId = :userId AND deviceIdentifier = :deviceIdentifier LIMIT 1")
    suspend fun findDevice(userId: String, deviceIdentifier: String): DeviceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: DeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevices(devices: List<DeviceEntity>)

    // Categories
    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun getAllCategoriesSnapshot(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<CategoryEntity>)

    // Units
    @Query("SELECT * FROM units WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeUnits(): Flow<List<UnitEntity>>

    @Query("SELECT * FROM units")
    suspend fun getAllUnitsSnapshot(): List<UnitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnit(unit: UnitEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUnits(units: List<UnitEntity>)

    // Products
    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND status = 'ACTIVE' ORDER BY name ASC")
    fun observeActiveProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isDeleted = 0 AND currentStockScaled <= minStockScaled ORDER BY currentStockScaled ASC")
    fun observeLowStockProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: String): ProductEntity?

    @Query("SELECT * FROM products WHERE (sku = :code OR primaryBarcode = :code) AND isDeleted = 0 LIMIT 1")
    suspend fun findProductByCode(code: String): ProductEntity?

    @Query("SELECT * FROM products")
    suspend fun getAllProductsSnapshot(): List<ProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(products: List<ProductEntity>)

    @Update
    suspend fun updateProduct(product: ProductEntity)

    // Barcodes
    @Query("SELECT * FROM product_barcodes WHERE productId = :productId ORDER BY createdAt DESC")
    fun observeBarcodesForProduct(productId: String): Flow<List<ProductBarcodeEntity>>

    @Query("SELECT * FROM product_barcodes WHERE barcode = :barcode LIMIT 1")
    suspend fun findBarcode(barcode: String): ProductBarcodeEntity?

    @Query("SELECT * FROM product_barcodes")
    suspend fun getAllBarcodesSnapshot(): List<ProductBarcodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBarcode(barcode: ProductBarcodeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBarcodes(barcodes: List<ProductBarcodeEntity>)

    // Suppliers
    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getSupplierById(id: String): SupplierEntity?

    @Query("SELECT * FROM suppliers")
    suspend fun getAllSuppliersSnapshot(): List<SupplierEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupplier(supplier: SupplierEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSuppliers(suppliers: List<SupplierEntity>)

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    // Customers
    @Query("SELECT * FROM customers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: String): CustomerEntity?

    @Query("SELECT * FROM customers")
    suspend fun getAllCustomersSnapshot(): List<CustomerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomer(customer: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomers(customers: List<CustomerEntity>)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)
}
