package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entities.InventoryBalanceEntity
import com.example.data.local.entities.PurchaseReturnEntity
import com.example.data.local.entities.SaleEntity
import com.example.data.local.entities.SaleItemEntity
import com.example.data.local.entities.SalesReturnEntity
import com.example.data.local.entities.StockInEntity
import com.example.data.local.entities.StockInItemEntity
import com.example.data.local.entities.StockMovementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    // Stock In
    @Query("SELECT * FROM stock_in ORDER BY createdAt DESC")
    fun observeStockIns(): Flow<List<StockInEntity>>

    @Query("SELECT * FROM stock_in WHERE supplierId = :supplierId ORDER BY createdAt DESC")
    fun observeStockInsBySupplier(supplierId: String): Flow<List<StockInEntity>>

    @Query("SELECT * FROM stock_in_items WHERE stockInId = :stockInId")
    suspend fun getStockInItems(stockInId: String): List<StockInItemEntity>

    @Query("SELECT * FROM stock_in")
    suspend fun getAllStockInsSnapshot(): List<StockInEntity>

    @Query("SELECT * FROM stock_in_items")
    suspend fun getAllStockInItemsSnapshot(): List<StockInItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockIn(stockIn: StockInEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStockIns(items: List<StockInEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockInItems(items: List<StockInItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStockInItems(items: List<StockInItemEntity>)

    // Sales
    @Query("SELECT * FROM sales ORDER BY createdAt DESC")
    fun observeSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales WHERE createdAt >= :sinceMillis ORDER BY createdAt DESC")
    fun observeSalesSince(sinceMillis: Long): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeSalesByCustomer(customerId: String): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getSaleItems(saleId: String): List<SaleItemEntity>

    @Query("SELECT * FROM sale_items")
    fun observeAllSaleItems(): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sales")
    suspend fun getAllSalesSnapshot(): List<SaleEntity>

    @Query("SELECT * FROM sale_items")
    suspend fun getAllSaleItemsSnapshot(): List<SaleItemEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSales(items: List<SaleEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSaleItems(items: List<SaleItemEntity>)

    // Stock Movements
    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 300")
    fun observeStockMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements WHERE productId = :productId ORDER BY createdAt DESC")
    fun observeMovementsForProduct(productId: String): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements")
    suspend fun getAllStockMovementsSnapshot(): List<StockMovementEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockMovement(movement: StockMovementEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStockMovements(items: List<StockMovementEntity>)

    // Inventory Balances
    @Query("SELECT * FROM inventory_balances")
    fun observeInventoryBalances(): Flow<List<InventoryBalanceEntity>>

    @Query("SELECT * FROM inventory_balances WHERE productId = :productId LIMIT 1")
    suspend fun getInventoryBalance(productId: String): InventoryBalanceEntity?

    @Query("SELECT * FROM inventory_balances")
    suspend fun getAllInventoryBalancesSnapshot(): List<InventoryBalanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInventoryBalance(balance: InventoryBalanceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInventoryBalances(items: List<InventoryBalanceEntity>)

    // Returns
    @Query("SELECT * FROM purchase_returns ORDER BY createdAt DESC")
    fun observePurchaseReturns(): Flow<List<PurchaseReturnEntity>>

    @Query("SELECT * FROM sales_returns ORDER BY createdAt DESC")
    fun observeSalesReturns(): Flow<List<SalesReturnEntity>>

    @Query("SELECT * FROM purchase_returns")
    suspend fun getAllPurchaseReturnsSnapshot(): List<PurchaseReturnEntity>

    @Query("SELECT * FROM sales_returns")
    suspend fun getAllSalesReturnsSnapshot(): List<SalesReturnEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchaseReturn(ret: PurchaseReturnEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPurchaseReturns(items: List<PurchaseReturnEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSalesReturn(ret: SalesReturnEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSalesReturns(items: List<SalesReturnEntity>)

    // Sync status updates
    @Query("UPDATE stock_in SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun markStockInSynced(id: String)

    @Query("UPDATE sales SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun markSaleSynced(id: String)

    @Query("UPDATE stock_movements SET syncStatus = 'SYNCED' WHERE id = :id")
    suspend fun markMovementSynced(id: String)
}
