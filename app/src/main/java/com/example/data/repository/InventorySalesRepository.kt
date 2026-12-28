package com.example.data.repository

import androidx.room.withTransaction
import com.example.core.IdGen
import com.example.core.MoneyMath
import com.example.core.QtyMath
import com.example.data.local.SmartStockDatabase
import com.example.data.local.entities.AuditLogEntity
import com.example.data.local.entities.CashAccountEntity
import com.example.data.local.entities.CashTransactionEntity
import com.example.data.local.entities.CategoryEntity
import com.example.data.local.entities.CustomerEntity
import com.example.data.local.entities.CustomerLedgerEntity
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
import com.example.data.local.entities.SyncQueueEntity
import com.example.data.local.entities.UnitEntity
import com.example.data.remote.ApiClientFactory
import kotlinx.coroutines.flow.Flow

data class StockInLineInput(
    val productId: String,
    val addedQuantityScaled: Long,
    val newPurchasePriceMinor: Long,
    val newRetailPriceMinor: Long,
    val updatePurchasePrice: Boolean,
    val updateRetailPrice: Boolean
)

data class SaleCartLineInput(
    val productId: String,
    val quantityScaled: Long,
    val unitPriceMinor: Long,
    val itemDiscountMinor: Long,
    val priceOverridden: Boolean = false
)

class InventorySalesRepository(
    private val db: SmartStockDatabase
) {
    private val master = db.masterDao()
    private val tx = db.transactionDao()
    private val fin = db.financeAndSyncDao()
    private val moshi = ApiClientFactory.moshi

    // Reactive streams
    val categories: Flow<List<CategoryEntity>> = master.observeCategories()
    val units: Flow<List<UnitEntity>> = master.observeUnits()
    val products: Flow<List<ProductEntity>> = master.observeProducts()
    val lowStockProducts: Flow<List<ProductEntity>> = master.observeLowStockProducts()
    val suppliers: Flow<List<SupplierEntity>> = master.observeSuppliers()
    val customers: Flow<List<CustomerEntity>> = master.observeCustomers()
    val stockIns: Flow<List<StockInEntity>> = tx.observeStockIns()
    val sales: Flow<List<SaleEntity>> = tx.observeSales()
    val allSaleItems: Flow<List<SaleItemEntity>> = tx.observeAllSaleItems()
    val stockMovements: Flow<List<StockMovementEntity>> = tx.observeStockMovements()
    val inventoryBalances: Flow<List<InventoryBalanceEntity>> = tx.observeInventoryBalances()
    val salesReturns: Flow<List<SalesReturnEntity>> = tx.observeSalesReturns()
    val purchaseReturns: Flow<List<PurchaseReturnEntity>> = tx.observePurchaseReturns()
    val payments: Flow<List<PaymentEntity>> = fin.observePayments()
    val cashAccounts: Flow<List<CashAccountEntity>> = fin.observeCashAccounts()
    val cashTransactions: Flow<List<CashTransactionEntity>> = fin.observeCashTransactions()
    val expenses: Flow<List<ExpenseEntity>> = fin.observeExpenses()
    val auditLogs: Flow<List<AuditLogEntity>> = fin.observeAuditLogs()

    fun observeCustomerLedger(customerId: String) = fin.observeCustomerLedger(customerId)
    fun observeSupplierLedger(supplierId: String) = fin.observeSupplierLedger(supplierId)
    fun observeSalesByCustomer(customerId: String) = tx.observeSalesByCustomer(customerId)
    fun observeStockInsBySupplier(supplierId: String) = tx.observeStockInsBySupplier(supplierId)
    fun observePaymentsForParty(partyType: String, partyId: String) = fin.observePaymentsForParty(partyType, partyId)
    fun observeMovementsForProduct(productId: String) = tx.observeMovementsForProduct(productId)
    fun observeBarcodesForProduct(productId: String) = master.observeBarcodesForProduct(productId)
    fun observeDevices(userId: String) = master.observeDevicesForUser(userId)

    suspend fun getSaleItems(saleId: String) = tx.getSaleItems(saleId)
    suspend fun getStockInItems(stockInId: String) = tx.getStockInItems(stockInId)

    suspend fun findProductByCode(code: String): ProductEntity? {
        val cleaned = code.trim()
        if (cleaned.isEmpty()) return null
        val direct = master.findProductByCode(cleaned)
        if (direct != null) return direct
        val extra = master.findBarcode(cleaned)
        return extra?.let { master.getProductById(it.productId) }
    }

    suspend fun saveCategory(name: String, colorHex: String, userId: String, deviceId: String) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Category name is required" }
        db.withTransaction {
            val entity = CategoryEntity(id = IdGen.uuid(), name = clean, colorHex = colorHex)
            master.upsertCategory(entity)
            enqueue("CATEGORY", entity.id, "CREATE", moshi.adapter(CategoryEntity::class.java).toJson(entity), 1)
            audit(userId, "CATEGORY_CREATE", "CATEGORY", entity.id, clean, deviceId)
        }
    }

    suspend fun saveUnit(name: String, shortCode: String, allowDecimal: Boolean, userId: String, deviceId: String) {
        val cleanName = name.trim()
        val cleanCode = shortCode.trim()
        require(cleanName.isNotEmpty() && cleanCode.isNotEmpty()) { "Unit name and code required" }
        db.withTransaction {
            val entity = UnitEntity(id = IdGen.uuid(), name = cleanName, shortCode = cleanCode, allowDecimal = allowDecimal)
            master.upsertUnit(entity)
            enqueue("UNIT", entity.id, "CREATE", moshi.adapter(UnitEntity::class.java).toJson(entity), 1)
            audit(userId, "UNIT_CREATE", "UNIT", entity.id, "$cleanName ($cleanCode)", deviceId)
        }
    }

    suspend fun saveProduct(
        existingId: String?,
        name: String,
        sku: String,
        primaryBarcode: String,
        extraBarcode: String,
        categoryId: String,
        unitId: String,
        purchasePriceMinor: Long,
        retailPriceMinor: Long,
        currencyCode: String,
        openingStockScaled: Long,
        minStockScaled: Long,
        imageUri: String?,
        status: String,
        userId: String,
        deviceId: String
    ): Result<ProductEntity> = runCatching {
        val cleanName = name.trim()
        val cleanSku = sku.trim().uppercase()
        require(cleanName.isNotEmpty()) { "Product name is required" }
        require(cleanSku.isNotEmpty()) { "SKU is required" }
        require(purchasePriceMinor >= 0L && retailPriceMinor >= 0L) { "Prices cannot be negative" }

        db.withTransaction {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { master.getProductById(it) }
            val product = if (existing == null) {
                ProductEntity(
                    id = IdGen.uuid(),
                    name = cleanName,
                    sku = cleanSku,
                    primaryBarcode = primaryBarcode.trim(),
                    categoryId = categoryId,
                    unitId = unitId,
                    currentPurchasePriceMinor = purchasePriceMinor,
                    currentRetailPriceMinor = retailPriceMinor,
                    currencyCode = currencyCode,
                    currentStockScaled = openingStockScaled.coerceAtLeast(0L),
                    minStockScaled = minStockScaled.coerceAtLeast(0L),
                    imageUri = imageUri,
                    status = status,
                    version = 1,
                    createdAt = now,
                    updatedAt = now
                )
            } else {
                // Historical transaction prices remain untouched; only current product info/prices update
                existing.copy(
                    name = cleanName,
                    sku = cleanSku,
                    primaryBarcode = primaryBarcode.trim(),
                    categoryId = categoryId,
                    unitId = unitId,
                    currentPurchasePriceMinor = purchasePriceMinor,
                    currentRetailPriceMinor = retailPriceMinor,
                    currencyCode = currencyCode,
                    minStockScaled = minStockScaled.coerceAtLeast(0L),
                    imageUri = imageUri ?: existing.imageUri,
                    status = status,
                    version = existing.version + 1,
                    updatedAt = now
                )
            }
            master.upsertProduct(product)

            if (extraBarcode.isNotBlank()) {
                master.upsertBarcode(
                    ProductBarcodeEntity(
                        id = IdGen.uuid(),
                        productId = product.id,
                        barcode = extraBarcode.trim(),
                        label = "Additional"
                    )
                )
            }

            if (existing == null) {
                val initStock = openingStockScaled.coerceAtLeast(0L)
                tx.upsertInventoryBalance(
                    InventoryBalanceEntity(
                        productId = product.id,
                        currentStockScaled = initStock,
                        totalStockInScaled = initStock,
                        updatedAt = now
                    )
                )
                if (initStock > 0L) {
                    tx.insertStockMovement(
                        StockMovementEntity(
                            id = IdGen.uuid(),
                            productId = product.id,
                            movementType = "STOCK_IN",
                            referenceType = "OPENING",
                            referenceId = product.id,
                            quantityDeltaScaled = initStock,
                            balanceBeforeScaled = 0L,
                            balanceAfterScaled = initStock,
                            unitCostMinor = purchasePriceMinor,
                            unitPriceMinor = retailPriceMinor,
                            notes = "Initial opening stock",
                            createdByUserId = userId,
                            createdAt = now
                        )
                    )
                }
            }

            enqueue(
                "PRODUCT",
                product.id,
                if (existing == null) "CREATE" else "UPDATE",
                moshi.adapter(ProductEntity::class.java).toJson(product),
                product.version
            )
            audit(
                userId,
                if (existing == null) "PRODUCT_CREATE" else "PRODUCT_UPDATE",
                "PRODUCT",
                product.id,
                "${product.name} (${product.sku})",
                deviceId
            )
            product
        }
    }

    /**
     * CRITICAL ATOMIC STOCK IN TRANSACTION:
     * 1. Save Stock In document.
     * 2. Save individual entries with old/new purchase & retail prices and stock snapshots.
     * 3. Updated Total Stock = Current Stock + New Stock Quantity.
     * 4. Update current product purchase/retail price ONLY when user explicitly supplied a new price.
     * 5. Never mutate historical sales/purchases.
     * 6. Create Stock Movement records.
     * 7. Update Inventory Balances.
     * 8. Update Supplier Ledger when applicable.
     * 9. Record Payment & Cash Transaction when applicable.
     * 10. Enqueue for Manual Sync + write Audit Log.
     */
    suspend fun confirmStockIn(
        supplierId: String?,
        currencyCode: String,
        lines: List<StockInLineInput>,
        paidAmountMinor: Long,
        cashAccountId: String?,
        notes: String,
        userId: String,
        deviceId: String
    ): Result<StockInEntity> = runCatching {
        require(lines.isNotEmpty()) { "Add at least one product to Stock In." }
        lines.forEach {
            require(it.addedQuantityScaled > 0L) { "Stock quantity must be greater than zero." }
            require(it.newPurchasePriceMinor >= 0L && it.newRetailPriceMinor >= 0L) { "Prices cannot be negative." }
        }

        db.withTransaction {
            val now = System.currentTimeMillis()
            val stockInId = IdGen.uuid()
            val docNum = IdGen.docNumber("SI")

            var totalAmountMinor = 0L
            val itemsToInsert = mutableListOf<StockInItemEntity>()

            for (line in lines) {
                val product = master.getProductById(line.productId)
                    ?: error("Product not found: ${line.productId}")

                val previousStock = product.currentStockScaled
                val updatedTotalStock = Math.addExact(previousStock, line.addedQuantityScaled)

                val existingPurchase = product.currentPurchasePriceMinor
                val existingRetail = product.currentRetailPriceMinor

                val applyNewPurchase = line.updatePurchasePrice && line.newPurchasePriceMinor != existingPurchase
                val applyNewRetail = line.updateRetailPrice && line.newRetailPriceMinor != existingRetail

                val finalPurchaseForProduct = if (applyNewPurchase) line.newPurchasePriceMinor else existingPurchase
                val finalRetailForProduct = if (applyNewRetail) line.newRetailPriceMinor else existingRetail
                val entryPurchaseCost = if (line.updatePurchasePrice) line.newPurchasePriceMinor else existingPurchase
                val lineTotal = MoneyMath.lineTotalMinor(line.addedQuantityScaled, entryPurchaseCost)
                totalAmountMinor = Math.addExact(totalAmountMinor, lineTotal)

                itemsToInsert.add(
                    StockInItemEntity(
                        id = IdGen.uuid(),
                        stockInId = stockInId,
                        productId = product.id,
                        productNameSnapshot = product.name,
                        skuSnapshot = product.sku,
                        previousStockScaled = previousStock,
                        addedQuantityScaled = line.addedQuantityScaled,
                        updatedTotalStockScaled = updatedTotalStock,
                        existingPurchasePriceMinor = existingPurchase,
                        newPurchasePriceMinor = finalPurchaseForProduct,
                        existingRetailPriceMinor = existingRetail,
                        newRetailPriceMinor = finalRetailForProduct,
                        purchasePriceUpdated = applyNewPurchase,
                        retailPriceUpdated = applyNewRetail,
                        lineTotalMinor = lineTotal
                    )
                )

                val updatedProduct = product.copy(
                    currentStockScaled = updatedTotalStock,
                    currentPurchasePriceMinor = finalPurchaseForProduct,
                    currentRetailPriceMinor = finalRetailForProduct,
                    version = product.version + 1,
                    updatedAt = now
                )
                master.updateProduct(updatedProduct)

                val balance = tx.getInventoryBalance(product.id) ?: InventoryBalanceEntity(productId = product.id)
                tx.upsertInventoryBalance(
                    balance.copy(
                        currentStockScaled = updatedTotalStock,
                        totalStockInScaled = balance.totalStockInScaled + line.addedQuantityScaled,
                        updatedAt = now
                    )
                )

                tx.insertStockMovement(
                    StockMovementEntity(
                        id = IdGen.uuid(),
                        productId = product.id,
                        movementType = "STOCK_IN",
                        referenceType = "STOCK_IN",
                        referenceId = stockInId,
                        quantityDeltaScaled = line.addedQuantityScaled,
                        balanceBeforeScaled = previousStock,
                        balanceAfterScaled = updatedTotalStock,
                        unitCostMinor = entryPurchaseCost,
                        unitPriceMinor = finalRetailForProduct,
                        notes = buildString {
                            append("Stock In $docNum")
                            if (applyNewPurchase) append(" • Cost updated")
                            if (applyNewRetail) append(" • Retail updated")
                        },
                        createdByUserId = userId,
                        createdAt = now
                    )
                )
            }

            val safePaid = paidAmountMinor.coerceIn(0L, totalAmountMinor)
            val balanceDue = totalAmountMinor - safePaid
            val payMethod = when {
                safePaid == 0L -> "CREDIT"
                safePaid >= totalAmountMinor -> "CASH"
                else -> "PARTIAL"
            }

            val stockIn = StockInEntity(
                id = stockInId,
                documentNumber = docNum,
                supplierId = supplierId,
                currencyCode = currencyCode,
                totalAmountMinor = totalAmountMinor,
                paidAmountMinor = safePaid,
                balanceDueMinor = balanceDue,
                paymentMethod = payMethod,
                notes = notes.trim(),
                status = "CONFIRMED",
                createdByUserId = userId,
                deviceId = deviceId,
                syncStatus = "PENDING",
                createdAt = now
            )

            tx.insertStockIn(stockIn)
            tx.insertStockInItems(itemsToInsert)

            if (supplierId != null && balanceDue > 0L) {
                val supplier = master.getSupplierById(supplierId)
                if (supplier != null) {
                    val newBal = supplier.balanceMinor + balanceDue
                    master.updateSupplier(supplier.copy(balanceMinor = newBal, version = supplier.version + 1, updatedAt = now))
                    fin.insertSupplierLedger(
                        SupplierLedgerEntity(
                            id = IdGen.uuid(),
                            supplierId = supplierId,
                            entryType = "PURCHASE_CREDIT",
                            referenceId = stockInId,
                            debitMinor = balanceDue,
                            creditMinor = 0L,
                            balanceAfterMinor = newBal,
                            currencyCode = currencyCode,
                            notes = "Stock In $docNum balance due",
                            createdAt = now
                        )
                    )
                }
            }

            if (safePaid > 0L) {
                val resolvedCash = cashAccountId?.let { fin.getCashAccountById(it) }
                    ?: fin.getDefaultCashAccount(currencyCode)
                fin.insertPayment(
                    PaymentEntity(
                        id = IdGen.uuid(),
                        partyType = "SUPPLIER",
                        partyId = supplierId,
                        referenceType = "STOCK_IN",
                        referenceId = stockInId,
                        amountMinor = safePaid,
                        currencyCode = currencyCode,
                        paymentMethod = "CASH",
                        cashAccountId = resolvedCash?.id,
                        notes = "Stock In $docNum payment",
                        createdByUserId = userId,
                        createdAt = now
                    )
                )
                if (resolvedCash != null) {
                    val newCashBal = resolvedCash.balanceMinor - safePaid
                    fin.updateCashAccount(resolvedCash.copy(balanceMinor = newCashBal, updatedAt = now))
                    fin.insertCashTransaction(
                        CashTransactionEntity(
                            id = IdGen.uuid(),
                            cashAccountId = resolvedCash.id,
                            txType = "STOCK_IN_OUT",
                            referenceType = "STOCK_IN",
                            referenceId = stockInId,
                            amountMinor = -safePaid,
                            balanceAfterMinor = newCashBal,
                            currencyCode = currencyCode,
                            description = "Stock In $docNum",
                            createdByUserId = userId,
                            createdAt = now
                        )
                    )
                }
            }

            enqueue("STOCK_IN", stockIn.id, "CREATE", moshi.adapter(StockInEntity::class.java).toJson(stockIn), 1)
            audit(
                userId,
                "STOCK_IN_CONFIRMED",
                "STOCK_IN",
                stockIn.id,
                "$docNum (${itemsToInsert.size} items, total ${MoneyMath.format(totalAmountMinor, currencyCode)})",
                deviceId
            )
            stockIn
        }
    }

    /**
     * ATOMIC RETAIL SALE / POS CHECKOUT:
     * Prevents overselling unless authorized, records exact historical cost & retail snapshots,
     * updates stock, movements, inventory balances, customer ledger, payment, cash box, sync queue, and audit log.
     */
    suspend fun confirmSale(
        customerId: String?,
        currencyCode: String,
        cartLines: List<SaleCartLineInput>,
        invoiceDiscountMinor: Long,
        paidAmountMinor: Long,
        paymentMethod: String,
        cashAccountId: String?,
        notes: String,
        allowOversellAuthorized: Boolean,
        userId: String,
        userRole: String,
        deviceId: String
    ): Result<SaleEntity> = runCatching {
        require(cartLines.isNotEmpty()) { "Cart is empty." }
        val isManagerOrAdmin = userRole.equals("ADMIN", ignoreCase = true) || userRole.equals("MANAGER", ignoreCase = true)

        db.withTransaction {
            val now = System.currentTimeMillis()
            val saleId = IdGen.uuid()
            val invoiceNum = IdGen.docNumber("INV")

            var subtotal = 0L
            var itemDiscountTotal = 0L
            val saleItems = mutableListOf<SaleItemEntity>()

            for (line in cartLines) {
                require(line.quantityScaled > 0L) { "Sale quantity must be greater than zero." }
                val product = master.getProductById(line.productId)
                    ?: error("Product not found.")

                if (line.quantityScaled > product.currentStockScaled && !(allowOversellAuthorized && isManagerOrAdmin)) {
                    error("Insufficient stock for ${product.name}. Available: ${QtyMath.format(product.currentStockScaled)}")
                }

                val gross = MoneyMath.lineTotalMinor(line.quantityScaled, line.unitPriceMinor)
                val safeItemDisc = line.itemDiscountMinor.coerceIn(0L, gross)
                val netLine = gross - safeItemDisc

                subtotal = Math.addExact(subtotal, gross)
                itemDiscountTotal = Math.addExact(itemDiscountTotal, safeItemDisc)

                saleItems.add(
                    SaleItemEntity(
                        id = IdGen.uuid(),
                        saleId = saleId,
                        productId = product.id,
                        productNameSnapshot = product.name,
                        skuSnapshot = product.sku,
                        quantityScaled = line.quantityScaled,
                        unitPriceMinor = line.unitPriceMinor,
                        costPriceSnapshotMinor = product.currentPurchasePriceMinor,
                        discountMinor = safeItemDisc,
                        lineTotalMinor = netLine,
                        priceOverridden = line.priceOverridden,
                        authorizedByUserId = if (line.priceOverridden) userId else null
                    )
                )

                val before = product.currentStockScaled
                val after = before - line.quantityScaled
                master.updateProduct(
                    product.copy(
                        currentStockScaled = after,
                        version = product.version + 1,
                        updatedAt = now
                    )
                )

                val bal = tx.getInventoryBalance(product.id) ?: InventoryBalanceEntity(productId = product.id)
                tx.upsertInventoryBalance(
                    bal.copy(
                        currentStockScaled = after,
                        totalStockOutScaled = bal.totalStockOutScaled + line.quantityScaled,
                        updatedAt = now
                    )
                )

                tx.insertStockMovement(
                    StockMovementEntity(
                        id = IdGen.uuid(),
                        productId = product.id,
                        movementType = "SALE",
                        referenceType = "SALE",
                        referenceId = saleId,
                        quantityDeltaScaled = -line.quantityScaled,
                        balanceBeforeScaled = before,
                        balanceAfterScaled = after,
                        unitCostMinor = product.currentPurchasePriceMinor,
                        unitPriceMinor = line.unitPriceMinor,
                        notes = "Retail Sale $invoiceNum",
                        createdByUserId = userId,
                        createdAt = now
                    )
                )
            }

            val afterItemDisc = (subtotal - itemDiscountTotal).coerceAtLeast(0L)
            val safeInvoiceDisc = invoiceDiscountMinor.coerceIn(0L, afterItemDisc)
            val totalAmount = afterItemDisc - safeInvoiceDisc
            val safePaid = paidAmountMinor.coerceIn(0L, totalAmount)
            val balanceDue = totalAmount - safePaid
            val payStatus = when {
                balanceDue == 0L -> "PAID"
                safePaid == 0L -> "CREDIT"
                else -> "PARTIAL"
            }

            if (balanceDue > 0L && customerId == null) {
                error("Select a customer for credit or partial payment sales.")
            }

            val sale = SaleEntity(
                id = saleId,
                invoiceNumber = invoiceNum,
                customerId = customerId,
                currencyCode = currencyCode,
                subtotalMinor = subtotal,
                itemDiscountTotalMinor = itemDiscountTotal,
                invoiceDiscountMinor = safeInvoiceDisc,
                totalAmountMinor = totalAmount,
                paidAmountMinor = safePaid,
                balanceDueMinor = balanceDue,
                paymentMethod = paymentMethod,
                paymentStatus = payStatus,
                notes = notes.trim(),
                status = "CONFIRMED",
                createdByUserId = userId,
                deviceId = deviceId,
                syncStatus = "PENDING",
                createdAt = now
            )

            tx.insertSale(sale)
            tx.insertSaleItems(saleItems)

            if (balanceDue > 0L && customerId != null) {
                val customer = master.getCustomerById(customerId)
                if (customer != null) {
                    val newBal = customer.balanceMinor + balanceDue
                    master.updateCustomer(customer.copy(balanceMinor = newBal, version = customer.version + 1, updatedAt = now))
                    fin.insertCustomerLedger(
                        CustomerLedgerEntity(
                            id = IdGen.uuid(),
                            customerId = customerId,
                            entryType = "SALE_CREDIT",
                            referenceId = saleId,
                            debitMinor = balanceDue,
                            creditMinor = 0L,
                            balanceAfterMinor = newBal,
                            currencyCode = currencyCode,
                            notes = "Invoice $invoiceNum credit balance",
                            createdAt = now
                        )
                    )
                }
            }

            if (safePaid > 0L) {
                val cashAcc = cashAccountId?.let { fin.getCashAccountById(it) }
                    ?: fin.getDefaultCashAccount(currencyCode)
                fin.insertPayment(
                    PaymentEntity(
                        id = IdGen.uuid(),
                        partyType = "CUSTOMER",
                        partyId = customerId,
                        referenceType = "SALE",
                        referenceId = saleId,
                        amountMinor = safePaid,
                        currencyCode = currencyCode,
                        paymentMethod = paymentMethod,
                        cashAccountId = cashAcc?.id,
                        notes = "Invoice $invoiceNum payment",
                        createdByUserId = userId,
                        createdAt = now
                    )
                )
                if (cashAcc != null) {
                    val newCashBal = cashAcc.balanceMinor + safePaid
                    fin.updateCashAccount(cashAcc.copy(balanceMinor = newCashBal, updatedAt = now))
                    fin.insertCashTransaction(
                        CashTransactionEntity(
                            id = IdGen.uuid(),
                            cashAccountId = cashAcc.id,
                            txType = "SALE_IN",
                            referenceType = "SALE",
                            referenceId = saleId,
                            amountMinor = safePaid,
                            balanceAfterMinor = newCashBal,
                            currencyCode = currencyCode,
                            description = "Sale $invoiceNum",
                            createdByUserId = userId,
                            createdAt = now
                        )
                    )
                }
            }

            enqueue("SALE", sale.id, "CREATE", moshi.adapter(SaleEntity::class.java).toJson(sale), 1)
            audit(userId, "SALE_CONFIRMED", "SALE", sale.id, "$invoiceNum (${MoneyMath.format(totalAmount, currencyCode)})", deviceId)
            sale
        }
    }

    suspend fun recordStockAdjustment(
        productId: String,
        type: String, // DAMAGED, ADJUSTMENT_IN, ADJUSTMENT_OUT, SALE_RETURN, PURCHASE_RETURN
        quantityScaled: Long,
        reason: String,
        partyId: String? = null,
        userId: String,
        deviceId: String
    ): Result<Unit> = runCatching {
        require(quantityScaled > 0L) { "Quantity must be greater than zero." }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val product = master.getProductById(productId) ?: error("Product not found.")
            val isIncrease = type == "ADJUSTMENT_IN" || type == "SALE_RETURN"
            val delta = if (isIncrease) quantityScaled else -quantityScaled
            val before = product.currentStockScaled
            val after = before + delta
            if (!isIncrease && after < 0L) {
                error("Cannot reduce stock below zero (available: ${QtyMath.format(before)})")
            }

            master.updateProduct(product.copy(currentStockScaled = after, version = product.version + 1, updatedAt = now))
            val bal = tx.getInventoryBalance(productId) ?: InventoryBalanceEntity(productId = productId)
            tx.upsertInventoryBalance(
                bal.copy(
                    currentStockScaled = after,
                    totalDamagedScaled = if (type == "DAMAGED") bal.totalDamagedScaled + quantityScaled else bal.totalDamagedScaled,
                    totalSalesReturnScaled = if (type == "SALE_RETURN") bal.totalSalesReturnScaled + quantityScaled else bal.totalSalesReturnScaled,
                    totalPurchaseReturnScaled = if (type == "PURCHASE_RETURN") bal.totalPurchaseReturnScaled + quantityScaled else bal.totalPurchaseReturnScaled,
                    totalAdjustedScaled = if (type.startsWith("ADJUSTMENT")) bal.totalAdjustedScaled + delta else bal.totalAdjustedScaled,
                    updatedAt = now
                )
            )

            val refId = IdGen.uuid()
            when (type) {
                "SALE_RETURN" -> {
                    val total = MoneyMath.lineTotalMinor(quantityScaled, product.currentRetailPriceMinor)
                    tx.insertSalesReturn(
                        SalesReturnEntity(
                            id = refId,
                            returnNumber = IdGen.docNumber("SR"),
                            customerId = partyId,
                            productId = productId,
                            quantityScaled = quantityScaled,
                            unitPriceMinor = product.currentRetailPriceMinor,
                            totalMinor = total,
                            currencyCode = product.currencyCode,
                            reason = reason.trim(),
                            createdByUserId = userId,
                            createdAt = now
                        )
                    )
                    if (partyId != null) {
                        master.getCustomerById(partyId)?.let { c ->
                            val newBal = c.balanceMinor - total
                            master.updateCustomer(c.copy(balanceMinor = newBal, updatedAt = now))
                            fin.insertCustomerLedger(
                                CustomerLedgerEntity(
                                    id = IdGen.uuid(),
                                    customerId = partyId,
                                    entryType = "RETURN",
                                    referenceId = refId,
                                    debitMinor = 0L,
                                    creditMinor = total,
                                    balanceAfterMinor = newBal,
                                    currencyCode = product.currencyCode,
                                    notes = "Sales Return: ${reason.trim()}",
                                    createdAt = now
                                )
                            )
                        }
                    }
                }
                "PURCHASE_RETURN" -> {
                    val total = MoneyMath.lineTotalMinor(quantityScaled, product.currentPurchasePriceMinor)
                    tx.insertPurchaseReturn(
                        PurchaseReturnEntity(
                            id = refId,
                            returnNumber = IdGen.docNumber("PR"),
                            supplierId = partyId,
                            productId = productId,
                            quantityScaled = quantityScaled,
                            unitPriceMinor = product.currentPurchasePriceMinor,
                            totalMinor = total,
                            currencyCode = product.currencyCode,
                            reason = reason.trim(),
                            createdByUserId = userId,
                            createdAt = now
                        )
                    )
                    if (partyId != null) {
                        master.getSupplierById(partyId)?.let { s ->
                            val newBal = s.balanceMinor - total
                            master.updateSupplier(s.copy(balanceMinor = newBal, updatedAt = now))
                            fin.insertSupplierLedger(
                                SupplierLedgerEntity(
                                    id = IdGen.uuid(),
                                    supplierId = partyId,
                                    entryType = "RETURN",
                                    referenceId = refId,
                                    debitMinor = 0L,
                                    creditMinor = total,
                                    balanceAfterMinor = newBal,
                                    currencyCode = product.currencyCode,
                                    notes = "Purchase Return: ${reason.trim()}",
                                    createdAt = now
                                )
                            )
                        }
                    }
                }
            }

            val movement = StockMovementEntity(
                id = IdGen.uuid(),
                productId = productId,
                movementType = type,
                referenceType = type,
                referenceId = refId,
                quantityDeltaScaled = delta,
                balanceBeforeScaled = before,
                balanceAfterScaled = after,
                unitCostMinor = product.currentPurchasePriceMinor,
                unitPriceMinor = product.currentRetailPriceMinor,
                notes = reason.trim().ifEmpty { type },
                createdByUserId = userId,
                createdAt = now
            )
            tx.insertStockMovement(movement)
            enqueue("STOCK_MOVEMENT", movement.id, "CREATE", moshi.adapter(StockMovementEntity::class.java).toJson(movement), 1)
            audit(userId, "STOCK_$type", "PRODUCT", productId, "${QtyMath.format(delta)} • ${reason.trim()}", deviceId)
        }
    }

    suspend fun saveCustomer(
        existingId: String?,
        name: String,
        phone: String,
        email: String,
        address: String,
        creditLimitMinor: Long,
        currencyCode: String,
        userId: String,
        deviceId: String
    ) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Customer name is required." }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { master.getCustomerById(it) }
            val entity = existing?.copy(
                name = clean,
                phone = phone.trim(),
                email = email.trim(),
                address = address.trim(),
                creditLimitMinor = creditLimitMinor,
                currencyCode = currencyCode,
                version = existing.version + 1,
                updatedAt = now
            ) ?: CustomerEntity(
                id = IdGen.uuid(),
                name = clean,
                phone = phone.trim(),
                email = email.trim(),
                address = address.trim(),
                creditLimitMinor = creditLimitMinor,
                currencyCode = currencyCode,
                createdAt = now,
                updatedAt = now
            )
            master.upsertCustomer(entity)
            enqueue("CUSTOMER", entity.id, if (existing == null) "CREATE" else "UPDATE", moshi.adapter(CustomerEntity::class.java).toJson(entity), entity.version)
            audit(userId, if (existing == null) "CUSTOMER_CREATE" else "CUSTOMER_UPDATE", "CUSTOMER", entity.id, clean, deviceId)
        }
    }

    suspend fun saveSupplier(
        existingId: String?,
        name: String,
        phone: String,
        email: String,
        address: String,
        currencyCode: String,
        userId: String,
        deviceId: String
    ) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Supplier name is required." }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { master.getSupplierById(it) }
            val entity = existing?.copy(
                name = clean,
                phone = phone.trim(),
                email = email.trim(),
                address = address.trim(),
                currencyCode = currencyCode,
                version = existing.version + 1,
                updatedAt = now
            ) ?: SupplierEntity(
                id = IdGen.uuid(),
                name = clean,
                phone = phone.trim(),
                email = email.trim(),
                address = address.trim(),
                currencyCode = currencyCode,
                createdAt = now,
                updatedAt = now
            )
            master.upsertSupplier(entity)
            enqueue("SUPPLIER", entity.id, if (existing == null) "CREATE" else "UPDATE", moshi.adapter(SupplierEntity::class.java).toJson(entity), entity.version)
            audit(userId, if (existing == null) "SUPPLIER_CREATE" else "SUPPLIER_UPDATE", "SUPPLIER", entity.id, clean, deviceId)
        }
    }

    suspend fun recordPartyPayment(
        partyType: String, // CUSTOMER or SUPPLIER
        partyId: String,
        amountMinor: Long,
        currencyCode: String,
        cashAccountId: String?,
        notes: String,
        userId: String,
        deviceId: String
    ): Result<Unit> = runCatching {
        require(amountMinor > 0L) { "Payment amount must be greater than zero." }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val payId = IdGen.uuid()
            val cashAcc = cashAccountId?.let { fin.getCashAccountById(it) }
                ?: fin.getDefaultCashAccount(currencyCode)

            val payment = PaymentEntity(
                id = payId,
                partyType = partyType,
                partyId = partyId,
                referenceType = "SETTLEMENT",
                referenceId = partyId,
                amountMinor = amountMinor,
                currencyCode = currencyCode,
                paymentMethod = "CASH",
                cashAccountId = cashAcc?.id,
                notes = notes.trim(),
                createdByUserId = userId,
                createdAt = now
            )
            fin.insertPayment(payment)

            if (partyType == "CUSTOMER") {
                val c = master.getCustomerById(partyId) ?: error("Customer not found")
                val newBal = c.balanceMinor - amountMinor
                master.updateCustomer(c.copy(balanceMinor = newBal, version = c.version + 1, updatedAt = now))
                fin.insertCustomerLedger(
                    CustomerLedgerEntity(
                        id = IdGen.uuid(),
                        customerId = partyId,
                        entryType = "PAYMENT",
                        referenceId = payId,
                        debitMinor = 0L,
                        creditMinor = amountMinor,
                        balanceAfterMinor = newBal,
                        currencyCode = currencyCode,
                        notes = notes.trim().ifEmpty { "Payment received" },
                        createdAt = now
                    )
                )
                if (cashAcc != null) {
                    val newCash = cashAcc.balanceMinor + amountMinor
                    fin.updateCashAccount(cashAcc.copy(balanceMinor = newCash, updatedAt = now))
                    fin.insertCashTransaction(
                        CashTransactionEntity(
                            id = IdGen.uuid(),
                            cashAccountId = cashAcc.id,
                            txType = "CUSTOMER_PAYMENT",
                            referenceType = "PAYMENT",
                            referenceId = payId,
                            amountMinor = amountMinor,
                            balanceAfterMinor = newCash,
                            currencyCode = currencyCode,
                            description = "Payment from ${c.name}",
                            createdByUserId = userId,
                            createdAt = now
                        )
                    )
                }
            } else {
                val s = master.getSupplierById(partyId) ?: error("Supplier not found")
                val newBal = s.balanceMinor - amountMinor
                master.updateSupplier(s.copy(balanceMinor = newBal, version = s.version + 1, updatedAt = now))
                fin.insertSupplierLedger(
                    SupplierLedgerEntity(
                        id = IdGen.uuid(),
                        supplierId = partyId,
                        entryType = "PAYMENT",
                        referenceId = payId,
                        debitMinor = 0L,
                        creditMinor = amountMinor,
                        balanceAfterMinor = newBal,
                        currencyCode = currencyCode,
                        notes = notes.trim().ifEmpty { "Payment made" },
                        createdAt = now
                    )
                )
                if (cashAcc != null) {
                    val newCash = cashAcc.balanceMinor - amountMinor
                    fin.updateCashAccount(cashAcc.copy(balanceMinor = newCash, updatedAt = now))
                    fin.insertCashTransaction(
                        CashTransactionEntity(
                            id = IdGen.uuid(),
                            cashAccountId = cashAcc.id,
                            txType = "SUPPLIER_PAYMENT",
                            referenceType = "PAYMENT",
                            referenceId = payId,
                            amountMinor = -amountMinor,
                            balanceAfterMinor = newCash,
                            currencyCode = currencyCode,
                            description = "Payment to ${s.name}",
                            createdByUserId = userId,
                            createdAt = now
                        )
                    )
                }
            }

            enqueue("PAYMENT", payId, "CREATE", moshi.adapter(PaymentEntity::class.java).toJson(payment), 1)
            audit(userId, "${partyType}_PAYMENT", partyType, partyId, MoneyMath.format(amountMinor, currencyCode), deviceId)
        }
    }

    suspend fun recordExpense(
        category: String,
        amountMinor: Long,
        currencyCode: String,
        cashAccountId: String,
        notes: String,
        userId: String,
        deviceId: String
    ): Result<Unit> = runCatching {
        require(category.isNotBlank()) { "Expense category is required." }
        require(amountMinor > 0L) { "Expense amount must be greater than zero." }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val cashAcc = fin.getCashAccountById(cashAccountId) ?: error("Cash account not found.")
            val expId = IdGen.uuid()
            val expense = ExpenseEntity(
                id = expId,
                category = category.trim(),
                amountMinor = amountMinor,
                currencyCode = currencyCode,
                cashAccountId = cashAccountId,
                notes = notes.trim(),
                expenseDate = now,
                createdByUserId = userId,
                createdAt = now
            )
            fin.insertExpense(expense)
            val newBal = cashAcc.balanceMinor - amountMinor
            fin.updateCashAccount(cashAcc.copy(balanceMinor = newBal, updatedAt = now))
            fin.insertCashTransaction(
                CashTransactionEntity(
                    id = IdGen.uuid(),
                    cashAccountId = cashAccountId,
                    txType = "EXPENSE",
                    referenceType = "EXPENSE",
                    referenceId = expId,
                    amountMinor = -amountMinor,
                    balanceAfterMinor = newBal,
                    currencyCode = currencyCode,
                    description = "${category.trim()}: ${notes.trim()}",
                    createdByUserId = userId,
                    createdAt = now
                )
            )
            enqueue("EXPENSE", expId, "CREATE", moshi.adapter(ExpenseEntity::class.java).toJson(expense), 1)
            audit(userId, "EXPENSE_CREATE", "EXPENSE", expId, "$category ${MoneyMath.format(amountMinor, currencyCode)}", deviceId)
        }
    }

    suspend fun saveCashAdjustment(
        cashAccountId: String,
        isDeposit: Boolean,
        amountMinor: Long,
        description: String,
        userId: String,
        deviceId: String
    ): Result<Unit> = runCatching {
        require(amountMinor > 0L) { "Amount must be greater than zero." }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val cashAcc = fin.getCashAccountById(cashAccountId) ?: error("Cash account not found.")
            val signed = if (isDeposit) amountMinor else -amountMinor
            val newBal = cashAcc.balanceMinor + signed
            fin.updateCashAccount(cashAcc.copy(balanceMinor = newBal, updatedAt = now))
            fin.insertCashTransaction(
                CashTransactionEntity(
                    id = IdGen.uuid(),
                    cashAccountId = cashAccountId,
                    txType = if (isDeposit) "DEPOSIT" else "WITHDRAWAL",
                    referenceType = "CASH_ADJUST",
                    referenceId = cashAccountId,
                    amountMinor = signed,
                    balanceAfterMinor = newBal,
                    currencyCode = cashAcc.currencyCode,
                    description = description.trim().ifEmpty { if (isDeposit) "Cash deposit" else "Cash withdrawal" },
                    createdByUserId = userId,
                    createdAt = now
                )
            )
            audit(userId, if (isDeposit) "CASH_DEPOSIT" else "CASH_WITHDRAW", "CASH_ACCOUNT", cashAccountId, MoneyMath.format(amountMinor, cashAcc.currencyCode), deviceId)
        }
    }

    private suspend fun enqueue(entityType: String, entityId: String, operation: String, payloadJson: String, version: Int) {
        val now = System.currentTimeMillis()
        fin.enqueueSync(
            SyncQueueEntity(
                id = IdGen.uuid(),
                entityType = entityType,
                entityId = entityId,
                operation = operation,
                payloadJson = payloadJson,
                idempotencyKey = "$entityType-$entityId-$operation-v$version",
                status = "PENDING",
                version = version,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    private suspend fun audit(userId: String, action: String, entityType: String, entityId: String, details: String, deviceId: String) {
        fin.insertAuditLog(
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
