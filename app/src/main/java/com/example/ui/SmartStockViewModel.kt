package com.example.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.AppLanguage
import com.example.core.AppPreferences
import com.example.core.CurrencyCode
import com.example.core.MoneyMath
import com.example.core.ThemeMode
import com.example.data.local.entities.*
import com.example.data.remote.CloudBackupMetaDto
import com.example.data.repository.AuthResult
import com.example.data.repository.SaleCartLineInput
import com.example.data.repository.StockInLineInput
import com.example.data.repository.SyncOutcome
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class StockInDraftItem(
    val product: ProductEntity,
    val addedQtyText: String = "",
    val newPurchasePriceText: String = "",
    val newRetailPriceText: String = ""
) {
    val addedQtyScaled: Long
        get() = com.example.core.QtyMath.parseToScaled(addedQtyText) ?: 0L

    val updatedTotalStockScaled: Long
        get() = product.currentStockScaled + addedQtyScaled

    val parsedNewPurchaseMinor: Long?
        get() = newPurchasePriceText.takeIf { it.isNotBlank() }?.let { MoneyMath.parseToMinor(it) }

    val parsedNewRetailMinor: Long?
        get() = newRetailPriceText.takeIf { it.isNotBlank() }?.let { MoneyMath.parseToMinor(it) }

    val willUpdatePurchasePrice: Boolean
        get() = parsedNewPurchaseMinor != null && parsedNewPurchaseMinor != product.currentPurchasePriceMinor

    val willUpdateRetailPrice: Boolean
        get() = parsedNewRetailMinor != null && parsedNewRetailMinor != product.currentRetailPriceMinor

    val effectivePurchaseCostMinor: Long
        get() = parsedNewPurchaseMinor ?: product.currentPurchasePriceMinor

    val lineTotalMinor: Long
        get() = MoneyMath.lineTotalMinor(addedQtyScaled, effectivePurchaseCostMinor)
}

data class PosCartItem(
    val product: ProductEntity,
    val quantityScaled: Long,
    val unitPriceMinor: Long,
    val itemDiscountMinor: Long = 0L,
    val priceOverridden: Boolean = false
) {
    val grossMinor: Long get() = MoneyMath.lineTotalMinor(quantityScaled, unitPriceMinor)
    val netMinor: Long get() = (grossMinor - itemDiscountMinor).coerceAtLeast(0L)
}

data class ReceiptData(
    val sale: SaleEntity,
    val items: List<SaleItemEntity>,
    val customerName: String
)

class SmartStockViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val authRepo = container.authRepository
    private val repo = container.inventorySalesRepository
    private val syncRepo = container.syncRepository
    private val backupRepo = container.backupRepository
    private val prefsManager = container.preferencesManager

    val preferences: StateFlow<AppPreferences> = prefsManager.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val currentUser: StateFlow<UserEntity?> = authRepo.currentUser
    val hasAnyUser: StateFlow<Boolean?> = authRepo.hasAnyUser
    val isSyncing: StateFlow<Boolean> = syncRepo.isSyncing

    val categories = repo.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val units = repo.units.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val products = repo.products.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val lowStockProducts = repo.lowStockProducts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val suppliers = repo.suppliers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customers = repo.customers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val stockIns = repo.stockIns.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sales = repo.sales.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allSaleItems = repo.allSaleItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val stockMovements = repo.stockMovements.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val inventoryBalances = repo.inventoryBalances.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val salesReturns = repo.salesReturns.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val purchaseReturns = repo.purchaseReturns.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cashAccounts = repo.cashAccounts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cashTransactions = repo.cashTransactions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val expenses = repo.expenses.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val payments = repo.payments.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val auditLogs = repo.auditLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val syncQueue = syncRepo.syncQueue.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val pendingSyncCount = syncRepo.pendingSyncCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val conflictCount = syncRepo.conflictCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val syncLogs = syncRepo.syncLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isOnline = MutableStateFlow(authRepo.isOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // Auth UI State
    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()
    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    // Stock In Draft State
    private val _stockInDraft = MutableStateFlow<List<StockInDraftItem>>(emptyList())
    val stockInDraft: StateFlow<List<StockInDraftItem>> = _stockInDraft.asStateFlow()

    // POS Cart State
    private val _posCart = MutableStateFlow<List<PosCartItem>>(emptyList())
    val posCart: StateFlow<List<PosCartItem>> = _posCart.asStateFlow()
    private val _latestReceipt = MutableStateFlow<ReceiptData?>(null)
    val latestReceipt: StateFlow<ReceiptData?> = _latestReceipt.asStateFlow()

    // Cloud Backup State
    private val _cloudBackups = MutableStateFlow<List<CloudBackupMetaDto>>(emptyList())
    val cloudBackups: StateFlow<List<CloudBackupMetaDto>> = _cloudBackups.asStateFlow()

    init {
        viewModelScope.launch {
            authRepo.restoreSession()
            _isOnline.value = authRepo.isOnline()
        }
    }

    fun refreshConnectivity() {
        _isOnline.value = authRepo.isOnline()
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun clearReceipt() {
        _latestReceipt.value = null
    }

    fun showToast(msg: String) {
        _snackbarMessage.value = msg
    }

    private fun uid(): String = currentUser.value?.id ?: "system"
    private fun role(): String = currentUser.value?.role ?: "ADMIN"
    private fun did(): String = authRepo.currentDeviceIdentifier()
    fun currentDeviceName(): String = authRepo.currentDeviceName()
    fun currentDeviceId(): String = authRepo.currentDeviceIdentifier()

    // Authentication
    fun login(identifier: String, password: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            when (val res = authRepo.login(identifier, password)) {
                is AuthResult.Success -> _snackbarMessage.value = res.message
                is AuthResult.Error -> _authError.value = res.message
            }
            _authBusy.value = false
        }
    }

    fun register(fullName: String, username: String, email: String, password: String, role: String = "ADMIN") {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            when (val res = authRepo.register(fullName, username, email, password, role)) {
                is AuthResult.Success -> _snackbarMessage.value = res.message
                is AuthResult.Error -> _authError.value = res.message
            }
            _authBusy.value = false
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepo.logout()
            _posCart.value = emptyList()
            _stockInDraft.value = emptyList()
        }
    }

    // Manual Synchronization (NEVER automatic)
    fun triggerManualSync() {
        refreshConnectivity()
        viewModelScope.launch {
            val outcome: SyncOutcome = syncRepo.runManualSync()
            _snackbarMessage.value = outcome.message
        }
    }

    fun retryConflictKeepLocal(queueItemId: String) {
        viewModelScope.launch {
            syncRepo.markConflictKeepLocal(queueItemId)
            _snackbarMessage.value = "Queued for retry keeping local record."
        }
    }

    // Stock In Draft Management
    fun addProductToStockIn(product: ProductEntity) {
        _stockInDraft.update { current ->
            if (current.any { it.product.id == product.id }) {
                current
            } else {
                current + StockInDraftItem(
                    product = product,
                    addedQtyText = "",
                    newPurchasePriceText = MoneyMath.formatEditable(product.currentPurchasePriceMinor),
                    newRetailPriceText = MoneyMath.formatEditable(product.currentRetailPriceMinor)
                )
            }
        }
    }

    fun updateStockInItem(
        productId: String,
        qtyText: String? = null,
        purchaseText: String? = null,
        retailText: String? = null
    ) {
        _stockInDraft.update { list ->
            list.map { item ->
                if (item.product.id == productId) {
                    item.copy(
                        addedQtyText = qtyText ?: item.addedQtyText,
                        newPurchasePriceText = purchaseText ?: item.newPurchasePriceText,
                        newRetailPriceText = retailText ?: item.newRetailPriceText
                    )
                } else item
            }
        }
    }

    fun removeStockInItem(productId: String) {
        _stockInDraft.update { list -> list.filterNot { it.product.id == productId } }
    }

    fun clearStockInDraft() {
        _stockInDraft.value = emptyList()
    }

    fun confirmStockIn(
        supplierId: String?,
        currencyCode: String,
        paidAmountMinor: Long,
        cashAccountId: String?,
        notes: String,
        onSuccess: (StockInEntity) -> Unit
    ) {
        val draft = _stockInDraft.value
        val validLines = draft.filter { it.addedQtyScaled > 0L }
        if (validLines.isEmpty()) {
            _snackbarMessage.value = "Enter a new stock quantity greater than 0."
            return
        }
        viewModelScope.launch {
            val inputs = validLines.map { item ->
                StockInLineInput(
                    productId = item.product.id,
                    addedQuantityScaled = item.addedQtyScaled,
                    newPurchasePriceMinor = item.parsedNewPurchaseMinor ?: item.product.currentPurchasePriceMinor,
                    newRetailPriceMinor = item.parsedNewRetailMinor ?: item.product.currentRetailPriceMinor,
                    updatePurchasePrice = item.parsedNewPurchaseMinor != null,
                    updateRetailPrice = item.parsedNewRetailMinor != null
                )
            }
            repo.confirmStockIn(
                supplierId = supplierId,
                currencyCode = currencyCode,
                lines = inputs,
                paidAmountMinor = paidAmountMinor,
                cashAccountId = cashAccountId,
                notes = notes,
                userId = uid(),
                deviceId = did()
            ).onSuccess { saved ->
                _stockInDraft.value = emptyList()
                _snackbarMessage.value = "Stock In ${saved.documentNumber} confirmed!"
                onSuccess(saved)
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Failed to confirm Stock In."
            }
        }
    }

    suspend fun getStockInItems(stockInId: String): List<StockInItemEntity> = repo.getStockInItems(stockInId)
    suspend fun getSaleItems(saleId: String): List<SaleItemEntity> = repo.getSaleItems(saleId)
    suspend fun findProductByCode(code: String): ProductEntity? = repo.findProductByCode(code)

    // POS Cart Management
    fun addToCart(product: ProductEntity) {
        _posCart.update { current ->
            val existing = current.find { it.product.id == product.id }
            if (existing != null) {
                current.map {
                    if (it.product.id == product.id) it.copy(quantityScaled = it.quantityScaled + 1000L)
                    else it
                }
            } else {
                current + PosCartItem(
                    product = product,
                    quantityScaled = 1000L,
                    unitPriceMinor = product.currentRetailPriceMinor
                )
            }
        }
    }

    fun updateCartQty(productId: String, newQtyScaled: Long) {
        if (newQtyScaled <= 0L) {
            removeFromCart(productId)
            return
        }
        _posCart.update { current ->
            current.map {
                if (it.product.id == productId) it.copy(quantityScaled = newQtyScaled) else it
            }
        }
    }

    fun updateCartPriceAndDiscount(
        productId: String,
        newUnitPriceMinor: Long,
        itemDiscountMinor: Long
    ) {
        _posCart.update { current ->
            current.map {
                if (it.product.id == productId) {
                    it.copy(
                        unitPriceMinor = newUnitPriceMinor.coerceAtLeast(0L),
                        itemDiscountMinor = itemDiscountMinor.coerceAtLeast(0L),
                        priceOverridden = newUnitPriceMinor != it.product.currentRetailPriceMinor
                    )
                } else it
            }
        }
    }

    fun removeFromCart(productId: String) {
        _posCart.update { current -> current.filterNot { it.product.id == productId } }
    }

    fun clearCart() {
        _posCart.value = emptyList()
    }

    fun confirmSale(
        customerId: String?,
        customerName: String,
        currencyCode: String,
        invoiceDiscountMinor: Long,
        paidAmountMinor: Long,
        paymentMethod: String,
        cashAccountId: String?,
        notes: String,
        allowOversell: Boolean,
        onComplete: () -> Unit
    ) {
        val cart = _posCart.value
        if (cart.isEmpty()) {
            _snackbarMessage.value = "Cart is empty."
            return
        }
        viewModelScope.launch {
            val inputs = cart.map {
                SaleCartLineInput(
                    productId = it.product.id,
                    quantityScaled = it.quantityScaled,
                    unitPriceMinor = it.unitPriceMinor,
                    itemDiscountMinor = it.itemDiscountMinor,
                    priceOverridden = it.priceOverridden
                )
            }
            repo.confirmSale(
                customerId = customerId,
                currencyCode = currencyCode,
                cartLines = inputs,
                invoiceDiscountMinor = invoiceDiscountMinor,
                paidAmountMinor = paidAmountMinor,
                paymentMethod = paymentMethod,
                cashAccountId = cashAccountId,
                notes = notes,
                allowOversellAuthorized = allowOversell,
                userId = uid(),
                userRole = role(),
                deviceId = did()
            ).onSuccess { sale ->
                val items = repo.getSaleItems(sale.id)
                _latestReceipt.value = ReceiptData(sale, items, customerName)
                _posCart.value = emptyList()
                _snackbarMessage.value = "Sale ${sale.invoiceNumber} completed!"
                onComplete()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Could not complete sale."
            }
        }
    }

    // Master Data CRUD
    fun saveProduct(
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
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.saveProduct(
                existingId, name, sku, primaryBarcode, extraBarcode, categoryId, unitId,
                purchasePriceMinor, retailPriceMinor, currencyCode, openingStockScaled, minStockScaled,
                imageUri, status, uid(), did()
            ).onSuccess {
                _snackbarMessage.value = "Product saved."
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.message ?: "Error saving product."
            }
        }
    }

    fun saveCategory(name: String, colorHex: String) {
        viewModelScope.launch {
            runCatching { repo.saveCategory(name, colorHex, uid(), did()) }
                .onSuccess { _snackbarMessage.value = "Category added." }
                .onFailure { _snackbarMessage.value = it.message }
        }
    }

    fun saveUnit(name: String, shortCode: String, allowDecimal: Boolean) {
        viewModelScope.launch {
            runCatching { repo.saveUnit(name, shortCode, allowDecimal, uid(), did()) }
                .onSuccess { _snackbarMessage.value = "Unit added." }
                .onFailure { _snackbarMessage.value = it.message }
        }
    }

    fun recordStockAdjustment(
        productId: String,
        type: String,
        qtyScaled: Long,
        reason: String,
        partyId: String? = null,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.recordStockAdjustment(productId, type, qtyScaled, reason, partyId, uid(), did())
                .onSuccess {
                    _snackbarMessage.value = "Inventory updated."
                    onDone()
                }.onFailure {
                    _snackbarMessage.value = it.message ?: "Failed to adjust inventory."
                }
        }
    }

    fun saveCustomer(
        existingId: String?,
        name: String,
        phone: String,
        email: String,
        address: String,
        creditLimitMinor: Long,
        currencyCode: String
    ) {
        viewModelScope.launch {
            runCatching {
                repo.saveCustomer(existingId, name, phone, email, address, creditLimitMinor, currencyCode, uid(), did())
            }.onSuccess {
                _snackbarMessage.value = "Customer saved."
            }.onFailure {
                _snackbarMessage.value = it.message
            }
        }
    }

    fun saveSupplier(
        existingId: String?,
        name: String,
        phone: String,
        email: String,
        address: String,
        currencyCode: String
    ) {
        viewModelScope.launch {
            runCatching {
                repo.saveSupplier(existingId, name, phone, email, address, currencyCode, uid(), did())
            }.onSuccess {
                _snackbarMessage.value = "Supplier saved."
            }.onFailure {
                _snackbarMessage.value = it.message
            }
        }
    }

    fun recordPartyPayment(
        partyType: String,
        partyId: String,
        amountMinor: Long,
        currencyCode: String,
        cashAccountId: String?,
        notes: String
    ) {
        viewModelScope.launch {
            repo.recordPartyPayment(partyType, partyId, amountMinor, currencyCode, cashAccountId, notes, uid(), did())
                .onSuccess { _snackbarMessage.value = "Payment recorded." }
                .onFailure { _snackbarMessage.value = it.message ?: "Payment failed." }
        }
    }

    fun recordExpense(category: String, amountMinor: Long, currencyCode: String, cashAccountId: String, notes: String) {
        viewModelScope.launch {
            repo.recordExpense(category, amountMinor, currencyCode, cashAccountId, notes, uid(), did())
                .onSuccess { _snackbarMessage.value = "Expense recorded." }
                .onFailure { _snackbarMessage.value = it.message ?: "Expense failed." }
        }
    }

    fun saveCashAdjustment(cashAccountId: String, isDeposit: Boolean, amountMinor: Long, description: String) {
        viewModelScope.launch {
            repo.saveCashAdjustment(cashAccountId, isDeposit, amountMinor, description, uid(), did())
                .onSuccess { _snackbarMessage.value = "Cash account updated." }
                .onFailure { _snackbarMessage.value = it.message }
        }
    }

    // Reactive ledger streams
    fun observeCustomerLedger(id: String) = repo.observeCustomerLedger(id)
    fun observeSupplierLedger(id: String) = repo.observeSupplierLedger(id)
    fun observeSalesByCustomer(id: String) = repo.observeSalesByCustomer(id)
    fun observeStockInsBySupplier(id: String) = repo.observeStockInsBySupplier(id)
    fun observePaymentsForParty(type: String, id: String) = repo.observePaymentsForParty(type, id)
    fun observeMovementsForProduct(productId: String) = repo.observeMovementsForProduct(productId)
    fun observeDevices() = currentUser.value?.id?.let { repo.observeDevices(it) } ?: flowOf(emptyList())

    // Backup & Restore
    fun exportLocalBackup(uri: Uri, passphrase: String) {
        viewModelScope.launch {
            backupRepo.exportEncryptedBackupToUri(uri, passphrase)
                .onSuccess { hashPrefix ->
                    _snackbarMessage.value = "Encrypted backup saved (SHA-256: $hashPrefix…)"
                }.onFailure {
                    _snackbarMessage.value = it.message ?: "Backup export failed."
                }
        }
    }

    fun importLocalBackup(uri: Uri, passphrase: String) {
        viewModelScope.launch {
            backupRepo.importAndRestoreBackupFromUri(uri, passphrase)
                .onSuccess { count ->
                    _snackbarMessage.value = "Restored $count core records securely."
                }.onFailure {
                    _snackbarMessage.value = it.message ?: "Backup restore failed."
                }
        }
    }

    fun uploadCloudBackup(passphrase: String) {
        viewModelScope.launch {
            backupRepo.uploadCloudBackup(passphrase)
                .onSuccess {
                    _snackbarMessage.value = "Cloud backup uploaded (${it.fileName})."
                    refreshCloudBackups()
                }.onFailure {
                    _snackbarMessage.value = it.message ?: "Cloud backup failed."
                }
        }
    }

    fun refreshCloudBackups() {
        viewModelScope.launch {
            backupRepo.listCloudBackups()
                .onSuccess { _cloudBackups.value = it }
                .onFailure { _snackbarMessage.value = it.message }
        }
    }

    fun restoreCloudBackup(backupId: String, passphrase: String) {
        viewModelScope.launch {
            backupRepo.restoreFromCloudBackup(backupId, passphrase)
                .onSuccess { _snackbarMessage.value = "Restored $it records from cloud backup." }
                .onFailure { _snackbarMessage.value = it.message ?: "Cloud restore failed." }
        }
    }

    // Preferences
    fun setLanguage(language: AppLanguage) { viewModelScope.launch { prefsManager.setLanguage(language) } }
    fun setThemeMode(mode: ThemeMode) { viewModelScope.launch { prefsManager.setThemeMode(mode) } }
    fun setDefaultCurrency(currency: CurrencyCode) { viewModelScope.launch { prefsManager.setDefaultCurrency(currency) } }
    fun setExchangeRate(rateMinor: Long) { viewModelScope.launch { prefsManager.setExchangeRate(rateMinor) } }
    fun setStoreName(name: String) { viewModelScope.launch { prefsManager.setStoreName(name) } }
    fun setServerUrl(url: String) {
        viewModelScope.launch {
            val cleaned = url.trim()
            if (cleaned.isNotEmpty() && !com.example.data.remote.ApiClientFactory.isValidHttpsServerUrl(cleaned)) {
                _snackbarMessage.value = "Only valid HTTPS URLs are allowed (e.g., https://api.example.com)."
                return@launch
            }
            prefsManager.setServerBaseUrl(cleaned)
            _snackbarMessage.value = if (cleaned.isEmpty()) "Server URL cleared." else "HTTPS server URL saved."
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return SmartStockViewModel(container) as T
            }
        }
    }
}
