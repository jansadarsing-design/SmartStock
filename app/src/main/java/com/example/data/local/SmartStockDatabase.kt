package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.core.IdGen
import com.example.core.QtyMath
import com.example.data.local.dao.FinanceAndSyncDao
import com.example.data.local.dao.MasterDao
import com.example.data.local.dao.TransactionDao
import com.example.data.local.entities.AuditLogEntity
import com.example.data.local.entities.CashAccountEntity
import com.example.data.local.entities.CashTransactionEntity
import com.example.data.local.entities.CategoryEntity
import com.example.data.local.entities.CustomerEntity
import com.example.data.local.entities.CustomerLedgerEntity
import com.example.data.local.entities.DeletedRecordEntity
import com.example.data.local.entities.DeviceEntity
import com.example.data.local.entities.ExpenseEntity
import com.example.data.local.entities.InventoryBalanceEntity
import com.example.data.local.entities.PaymentEntity
import com.example.data.local.entities.ProductBarcodeEntity
import com.example.data.local.entities.ProductEntity
import com.example.data.local.entities.PurchaseReturnEntity
import com.example.data.local.entities.SaleEntity
import com.example.data.local.entities.SaleItemEntity
import com.example.data.local.entities.SalesReturnEntity
import com.example.data.local.entities.StockInEntity
import com.example.data.local.entities.StockInItemEntity
import com.example.data.local.entities.StockMovementEntity
import com.example.data.local.entities.SupplierEntity
import com.example.data.local.entities.SupplierLedgerEntity
import com.example.data.local.entities.SyncLogEntity
import com.example.data.local.entities.SyncQueueEntity
import com.example.data.local.entities.UnitEntity
import com.example.data.local.entities.UserEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        UserEntity::class,
        DeviceEntity::class,
        CategoryEntity::class,
        UnitEntity::class,
        ProductEntity::class,
        ProductBarcodeEntity::class,
        SupplierEntity::class,
        CustomerEntity::class,
        StockInEntity::class,
        StockInItemEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        StockMovementEntity::class,
        InventoryBalanceEntity::class,
        PurchaseReturnEntity::class,
        SalesReturnEntity::class,
        PaymentEntity::class,
        CustomerLedgerEntity::class,
        SupplierLedgerEntity::class,
        CashAccountEntity::class,
        CashTransactionEntity::class,
        ExpenseEntity::class,
        SyncQueueEntity::class,
        SyncLogEntity::class,
        AuditLogEntity::class,
        DeletedRecordEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SmartStockDatabase : RoomDatabase() {
    abstract fun masterDao(): MasterDao
    abstract fun transactionDao(): TransactionDao
    abstract fun financeAndSyncDao(): FinanceAndSyncDao

    companion object {
        const val DB_NAME = "smartstock_offline.db"

        @Volatile
        private var INSTANCE: SmartStockDatabase? = null

        fun getInstance(context: Context): SmartStockDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): SmartStockDatabase {
            lateinit var db: SmartStockDatabase
            db = Room.databaseBuilder(context, SmartStockDatabase::class.java, DB_NAME)
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedInitialData(db)
                        }
                    }

                    override fun onOpen(sqliteDb: SupportSQLiteDatabase) {
                        super.onOpen(sqliteDb)
                        sqliteDb.execSQL("PRAGMA foreign_keys = ON;")
                    }
                })
                .build()
            return db
        }

        /**
         * Seeds essential retail reference data (units, categories, cash accounts) and a small
         * starter catalog with balanced Stock In movements so every module can be explored immediately.
         */
        suspend fun seedInitialData(db: SmartStockDatabase) {
            val master = db.masterDao()
            val tx = db.transactionDao()
            val fin = db.financeAndSyncDao()
            if (master.getAllUnitsSnapshot().isNotEmpty()) return

            db.withTransaction {
                val now = System.currentTimeMillis()
                val unitPcs = UnitEntity(id = "unit-pcs", name = "Piece", shortCode = "pcs", allowDecimal = false, updatedAt = now)
                val unitKg = UnitEntity(id = "unit-kg", name = "Kilogram", shortCode = "kg", allowDecimal = true, updatedAt = now)
                val unitBox = UnitEntity(id = "unit-box", name = "Box", shortCode = "box", allowDecimal = false, updatedAt = now)
                val unitPack = UnitEntity(id = "unit-pack", name = "Pack", shortCode = "pack", allowDecimal = false, updatedAt = now)
                val unitL = UnitEntity(id = "unit-l", name = "Liter", shortCode = "L", allowDecimal = true, updatedAt = now)
                val unitCtn = UnitEntity(id = "unit-ctn", name = "Carton", shortCode = "ctn", allowDecimal = false, updatedAt = now)
                master.upsertUnits(listOf(unitPcs, unitKg, unitBox, unitPack, unitL, unitCtn))

                val catGrocery = CategoryEntity(id = "cat-grocery", name = "Groceries", colorHex = "#0B6B53", updatedAt = now)
                val catBeverage = CategoryEntity(id = "cat-bev", name = "Beverages", colorHex = "#1D4ED8", updatedAt = now)
                val catHousehold = CategoryEntity(id = "cat-home", name = "Household", colorHex = "#B45309", updatedAt = now)
                val catPersonal = CategoryEntity(id = "cat-care", name = "Personal Care", colorHex = "#7C3AED", updatedAt = now)
                val catElec = CategoryEntity(id = "cat-elec", name = "Electronics", colorHex = "#0F766E", updatedAt = now)
                master.upsertCategories(listOf(catGrocery, catBeverage, catHousehold, catPersonal, catElec))

                val cashAfn = CashAccountEntity(
                    id = "cash-afn-main",
                    name = "Main Cash Box (AFN)",
                    currencyCode = "AFN",
                    balanceMinor = 5000000L, // 50,000 AFN opening float
                    isDefault = true,
                    updatedAt = now
                )
                val cashUsd = CashAccountEntity(
                    id = "cash-usd-main",
                    name = "Main Cash Box (USD)",
                    currencyCode = "USD",
                    balanceMinor = 50000L, // $500.00 opening float
                    isDefault = true,
                    updatedAt = now
                )
                fin.upsertCashAccounts(listOf(cashAfn, cashUsd))

                val supplier1 = SupplierEntity(
                    id = "sup-kabul-wholesale",
                    name = "Kabul Wholesale Traders",
                    phone = "+93 70 112 2334",
                    address = "Mandawi Market, Kabul",
                    currencyCode = "AFN",
                    createdAt = now,
                    updatedAt = now
                )
                val supplier2 = SupplierEntity(
                    id = "sup-herat-foods",
                    name = "Herat Foods Import Co.",
                    phone = "+93 79 445 6677",
                    address = "Herat Trade Center",
                    currencyCode = "USD",
                    createdAt = now,
                    updatedAt = now
                )
                master.upsertSuppliers(listOf(supplier1, supplier2))

                val customer1 = CustomerEntity(
                    id = "cus-walkin",
                    name = "Walk-in Customer",
                    phone = "",
                    address = "Counter Sale",
                    currencyCode = "AFN",
                    createdAt = now,
                    updatedAt = now
                )
                val customer2 = CustomerEntity(
                    id = "cus-ahmad-mart",
                    name = "Ahmad Mini Mart",
                    phone = "+93 78 556 7788",
                    address = "Karte 4, Kabul",
                    creditLimitMinor = 10000000L,
                    currencyCode = "AFN",
                    createdAt = now,
                    updatedAt = now
                )
                master.upsertCustomers(listOf(customer1, customer2))

                // Starter products (prices in minor units: 100 = 1.00 AFN/USD, stock scaled by 1000)
                val starterProducts = listOf(
                    ProductEntity(
                        id = "prod-oil-5l",
                        name = "Cooking Oil 5L",
                        sku = "GRO-OIL-5L",
                        primaryBarcode = "6260100100011",
                        categoryId = catGrocery.id,
                        unitId = unitPcs.id,
                        currentPurchasePriceMinor = 52000L, // 520 AFN
                        currentRetailPriceMinor = 60000L,   // 600 AFN
                        currencyCode = "AFN",
                        currentStockScaled = QtyMath.fromWhole(100),
                        minStockScaled = QtyMath.fromWhole(15),
                        createdAt = now,
                        updatedAt = now
                    ),
                    ProductEntity(
                        id = "prod-rice-10kg",
                        name = "Basmati Rice 10kg",
                        sku = "GRO-RIC-10",
                        primaryBarcode = "6260100100028",
                        categoryId = catGrocery.id,
                        unitId = unitPack.id,
                        currentPurchasePriceMinor = 98000L, // 980 AFN
                        currentRetailPriceMinor = 112000L,  // 1,120 AFN
                        currencyCode = "AFN",
                        currentStockScaled = QtyMath.fromWhole(48),
                        minStockScaled = QtyMath.fromWhole(10),
                        createdAt = now,
                        updatedAt = now
                    ),
                    ProductEntity(
                        id = "prod-tea-1kg",
                        name = "Green Tea 1kg",
                        sku = "BEV-TEA-1K",
                        primaryBarcode = "6260100100035",
                        categoryId = catBeverage.id,
                        unitId = unitPack.id,
                        currentPurchasePriceMinor = 41000L, // 410 AFN
                        currentRetailPriceMinor = 49000L,   // 490 AFN
                        currencyCode = "AFN",
                        currentStockScaled = QtyMath.fromWhole(6), // Low stock alert demo
                        minStockScaled = QtyMath.fromWhole(10),
                        createdAt = now,
                        updatedAt = now
                    ),
                    ProductEntity(
                        id = "prod-sugar-5kg",
                        name = "White Sugar 5kg",
                        sku = "GRO-SUG-5K",
                        primaryBarcode = "6260100100042",
                        categoryId = catGrocery.id,
                        unitId = unitPack.id,
                        currentPurchasePriceMinor = 31000L,
                        currentRetailPriceMinor = 36000L,
                        currencyCode = "AFN",
                        currentStockScaled = QtyMath.fromWhole(62),
                        minStockScaled = QtyMath.fromWhole(12),
                        createdAt = now,
                        updatedAt = now
                    ),
                    ProductEntity(
                        id = "prod-water-ctn",
                        name = "Mineral Water 12×500ml",
                        sku = "BEV-WTR-12",
                        primaryBarcode = "6260100100059",
                        categoryId = catBeverage.id,
                        unitId = unitCtn.id,
                        currentPurchasePriceMinor = 11000L,
                        currentRetailPriceMinor = 14000L,
                        currencyCode = "AFN",
                        currentStockScaled = QtyMath.fromWhole(4), // Low stock alert
                        minStockScaled = QtyMath.fromWhole(8),
                        createdAt = now,
                        updatedAt = now
                    ),
                    ProductEntity(
                        id = "prod-detergent",
                        name = "Laundry Detergent 2kg",
                        sku = "HOM-DET-2K",
                        primaryBarcode = "6260100100066",
                        categoryId = catHousehold.id,
                        unitId = unitBox.id,
                        currentPurchasePriceMinor = 21500L,
                        currentRetailPriceMinor = 26000L,
                        currencyCode = "AFN",
                        currentStockScaled = QtyMath.fromWhole(35),
                        minStockScaled = QtyMath.fromWhole(10),
                        createdAt = now,
                        updatedAt = now
                    ),
                    ProductEntity(
                        id = "prod-soap-pack",
                        name = "Bath Soap Pack (4pcs)",
                        sku = "CAR-SOP-4P",
                        primaryBarcode = "6260100100073",
                        categoryId = catPersonal.id,
                        unitId = unitPack.id,
                        currentPurchasePriceMinor = 12500L,
                        currentRetailPriceMinor = 16000L,
                        currencyCode = "AFN",
                        currentStockScaled = QtyMath.fromWhole(80),
                        minStockScaled = QtyMath.fromWhole(15),
                        createdAt = now,
                        updatedAt = now
                    ),
                    ProductEntity(
                        id = "prod-led-bulb",
                        name = "LED Bulb 15W Warm",
                        sku = "ELC-LED-15",
                        primaryBarcode = "6260100100080",
                        categoryId = catElec.id,
                        unitId = unitPcs.id,
                        currentPurchasePriceMinor = 9500L,
                        currentRetailPriceMinor = 13500L,
                        currencyCode = "AFN",
                        currentStockScaled = QtyMath.fromWhole(5), // Low stock alert
                        minStockScaled = QtyMath.fromWhole(12),
                        createdAt = now,
                        updatedAt = now
                    )
                )
                master.upsertProducts(starterProducts)

                starterProducts.forEach { p ->
                    tx.upsertInventoryBalance(
                        InventoryBalanceEntity(
                            productId = p.id,
                            currentStockScaled = p.currentStockScaled,
                            totalStockInScaled = p.currentStockScaled,
                            updatedAt = now
                        )
                    )
                    tx.insertStockMovement(
                        StockMovementEntity(
                            id = IdGen.uuid(),
                            productId = p.id,
                            movementType = "STOCK_IN",
                            referenceType = "OPENING",
                            referenceId = "OPENING-INIT",
                            quantityDeltaScaled = p.currentStockScaled,
                            balanceBeforeScaled = 0L,
                            balanceAfterScaled = p.currentStockScaled,
                            unitCostMinor = p.currentPurchasePriceMinor,
                            unitPriceMinor = p.currentRetailPriceMinor,
                            notes = "Opening inventory balance",
                            createdByUserId = "system",
                            syncStatus = "SYNCED",
                            createdAt = now
                        )
                    )
                }

                fin.insertAuditLog(
                    AuditLogEntity(
                        id = IdGen.uuid(),
                        userId = "system",
                        action = "DB_INITIALIZED",
                        entityType = "SYSTEM",
                        entityId = "v1",
                        details = "SmartStock offline database initialized with opening catalog and cash boxes",
                        deviceId = "local",
                        createdAt = now
                    )
                )
            }
        }
    }
}
