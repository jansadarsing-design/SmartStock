package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CurrencyCode
import com.example.core.DateFmt
import com.example.core.LocalAppStrings
import com.example.core.MoneyMath
import com.example.core.QtyMath
import com.example.data.local.entities.StockInEntity
import com.example.data.local.entities.StockInItemEntity
import com.example.data.local.entities.SupplierEntity
import com.example.ui.SmartStockViewModel
import com.example.ui.StockInDraftItem
import com.example.ui.components.CurrencyTogglePills
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoNumberStyle
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockInScreen(
    vm: SmartStockViewModel,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val prefs by vm.preferences.collectAsState()
    val products by vm.products.collectAsState()
    val units by vm.units.collectAsState()
    val suppliers by vm.suppliers.collectAsState()
    val cashAccounts by vm.cashAccounts.collectAsState()
    val draft by vm.stockInDraft.collectAsState()
    val stockIns by vm.stockIns.collectAsState()

    val unitMap = remember(units) { units.associateBy { it.id } }
    val supplierMap = remember(suppliers) { suppliers.associateBy { it.id } }

    var activeTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showProductPicker by remember { mutableStateOf(false) }
    var showSupplierMenu by remember { mutableStateOf(false) }
    var selectedSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var currency by remember(prefs.defaultCurrency) { mutableStateOf(prefs.defaultCurrency) }
    var paidText by remember { mutableStateOf("") }
    var paidManuallyEdited by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    var inspectingStockIn by remember { mutableStateOf<StockInEntity?>(null) }
    var inspectingItems by remember { mutableStateOf<List<StockInItemEntity>>(emptyList()) }
    val scope = rememberCoroutineScope()

    val draftTotalMinor = remember(draft) { draft.sumOf { it.lineTotalMinor } }
    LaunchedEffect(draftTotalMinor, paidManuallyEdited) {
        if (!paidManuallyEdited) {
            paidText = if (draftTotalMinor > 0L) MoneyMath.formatEditable(draftTotalMinor) else ""
        }
    }
    val paidMinor = MoneyMath.parseToMinorOrZero(paidText).coerceAtMost(draftTotalMinor)
    val balanceDueMinor = (draftTotalMinor - paidMinor).coerceAtLeast(0L)

    Column(modifier = modifier.fillMaxSize()) {
        // Header + Tabs
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.stockInTitle, style = MaterialTheme.typography.headlineSmall)
                if (activeTab == 0) {
                    FilledTonalButton(
                        onClick = { showProductPicker = true },
                        modifier = Modifier.testTag("stock_in_add_product_btn")
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.addProduct)
                    }
                }
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("${s.newStockIn} (${draft.size})") }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("${s.stockInHistory} (${stockIns.size})") }
            }
        }

        if (activeTab == 0) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Formula & Historical Safety Info Banner
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Calculate, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(
                                    text = s.stockInFormulaHint,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = s.historicPriceSafeHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                // Supplier & Currency selector
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    OutlinedButton(
                                        onClick = { showSupplierMenu = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.LocalShipping, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = selectedSupplier?.name ?: "${s.supplier}: Optional",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showSupplierMenu,
                                        onDismissRequest = { showSupplierMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("No supplier (Direct)") },
                                            onClick = {
                                                selectedSupplier = null
                                                showSupplierMenu = false
                                            }
                                        )
                                        suppliers.forEach { sup ->
                                            DropdownMenuItem(
                                                text = { Text(sup.name) },
                                                onClick = {
                                                    selectedSupplier = sup
                                                    showSupplierMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Currency", style = MaterialTheme.typography.labelLarge)
                                CurrencyTogglePills(selected = currency, onSelect = { currency = it })
                            }
                        }
                    }
                }

                if (draft.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            title = "Select products for Stock In",
                            subtitle = "Add one or more products to enter new stock quantities and optionally update purchase & retail prices.",
                            icon = Icons.Rounded.MoveToInbox
                        )
                        Button(
                            onClick = { showProductPicker = true },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.AddShoppingCart, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Choose Products", fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    items(draft, key = { it.product.id }) { item ->
                        StockInItemEditorCard(
                            item = item,
                            unitShort = unitMap[item.product.unitId]?.shortCode ?: "pcs",
                            onQtyChange = { vm.updateStockInItem(item.product.id, qtyText = it) },
                            onPurchaseChange = { vm.updateStockInItem(item.product.id, purchaseText = it) },
                            onRetailChange = { vm.updateStockInItem(item.product.id, retailText = it) },
                            onRemove = { vm.removeStockInItem(item.product.id) }
                        )
                    }

                    // Payment & Notes
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(s.total, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = MoneyMath.format(draftTotalMinor, currency.code),
                                        style = MonoNumberStyle.copy(fontSize = 18.sp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                OutlinedTextField(
                                    value = paidText,
                                    onValueChange = {
                                        paidManuallyEdited = true
                                        paidText = it
                                    },
                                    label = { Text("${s.paidAmount} (${currency.code})") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("stock_in_paid_input")
                                )
                                if (balanceDueMinor > 0L) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(s.balanceDue, color = WarningAmber, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            text = MoneyMath.format(balanceDueMinor, currency.code),
                                            style = MonoNumberStyle.copy(fontSize = 14.sp),
                                            color = WarningAmber
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    label = { Text(s.notes) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (draft.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${draft.count { it.addedQtyScaled > 0 }} items ready",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = MoneyMath.format(draftTotalMinor, currency.code),
                                style = MonoNumberStyle.copy(fontSize = 18.sp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Button(
                            onClick = {
                                val defaultCash = cashAccounts.firstOrNull { it.currencyCode == currency.code }?.id
                                vm.confirmStockIn(
                                    supplierId = selectedSupplier?.id,
                                    currencyCode = currency.code,
                                    paidAmountMinor = paidMinor,
                                    cashAccountId = defaultCash,
                                    notes = notes
                                ) {
                                    notes = ""
                                    paidManuallyEdited = false
                                    paidText = ""
                                    selectedSupplier = null
                                    activeTab = 1
                                }
                            },
                            modifier = Modifier.height(50.dp).testTag("confirm_stock_in_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.confirmStockIn, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            // History tab
            if (stockIns.isEmpty()) {
                EmptyStatePanel(
                    title = s.noData,
                    subtitle = "Confirmed Stock In documents appear here with full price & quantity snapshots.",
                    icon = Icons.Rounded.History
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(stockIns, key = { it.id }) { doc ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        inspectingItems = vm.getStockInItems(doc.id)
                                        inspectingStockIn = doc
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(doc.documentNumber, style = MonoNumberStyle.copy(fontSize = 14.sp))
                                    Text(
                                        text = "${doc.supplierId?.let { supplierMap[it]?.name } ?: "Direct"} • ${DateFmt.dateTime(doc.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusBadge(
                                            text = doc.paymentMethod,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        StatusBadge(
                                            text = doc.syncStatus,
                                            containerColor = if (doc.syncStatus == "SYNCED") ProfitGreen.copy(alpha = 0.14f) else WarningAmberBg,
                                            contentColor = if (doc.syncStatus == "SYNCED") ProfitGreen else WarningAmber
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = MoneyMath.format(doc.totalAmountMinor, doc.currencyCode),
                                        style = MonoNumberStyle.copy(fontSize = 15.sp),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (doc.balanceDueMinor > 0L) {
                                        Text(
                                            text = "Due: ${MoneyMath.format(doc.balanceDueMinor, doc.currencyCode)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = WarningAmber
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Product Picker Bottom Sheet
    if (showProductPicker) {
        ModalBottomSheet(onDismissRequest = { showProductPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Select Product for Stock In", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(s.searchProducts) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val filtered = products.filter {
                    searchQuery.isBlank() ||
                        it.name.contains(searchQuery, ignoreCase = true) ||
                        it.sku.contains(searchQuery, ignoreCase = true) ||
                        it.primaryBarcode.contains(searchQuery, ignoreCase = true)
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { p ->
                        val unitShort = unitMap[p.unitId]?.shortCode ?: "pcs"
                        val alreadyInDraft = draft.any { it.product.id == p.id }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (alreadyInDraft) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    vm.addProductToStockIn(p)
                                    showProductPicker = false
                                    searchQuery = ""
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${p.sku} • Buy ${MoneyMath.format(p.currentPurchasePriceMinor, p.currencyCode)} • Sell ${MoneyMath.format(p.currentRetailPriceMinor, p.currencyCode)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(
                                    text = QtyMath.format(p.currentStockScaled, unitShort),
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Stock In Document Details Dialog
    if (inspectingStockIn != null) {
        val doc = inspectingStockIn!!
        AlertDialog(
            onDismissRequest = { inspectingStockIn = null },
            title = { Text(doc.documentNumber, style = MonoNumberStyle.copy(fontSize = 18.sp)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(DateFmt.dateTime(doc.createdAt), style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    inspectingItems.forEach { li ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(li.productNameSnapshot, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Stock: ${QtyMath.format(li.previousStockScaled)} + ${QtyMath.format(li.addedQuantityScaled)} = ${QtyMath.format(li.updatedTotalStockScaled)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ProfitGreen
                            )
                            Text(
                                text = "Buy: ${MoneyMath.format(li.existingPurchasePriceMinor, doc.currencyCode)} → ${MoneyMath.format(li.newPurchasePriceMinor, doc.currencyCode)}" +
                                    if (li.purchasePriceUpdated) " (updated)" else " (unchanged)",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Retail: ${MoneyMath.format(li.existingRetailPriceMinor, doc.currencyCode)} → ${MoneyMath.format(li.newRetailPriceMinor, doc.currencyCode)}" +
                                    if (li.retailPriceUpdated) " (updated)" else " (unchanged)",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        HorizontalDivider()
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(s.total, fontWeight = FontWeight.Bold)
                        Text(MoneyMath.format(doc.totalAmountMinor, doc.currencyCode), style = MonoNumberStyle)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingStockIn = null }) { Text(s.close) }
            }
        )
    }
}

@Composable
private fun StockInItemEditorCard(
    item: StockInDraftItem,
    unitShort: String,
    onQtyChange: (String) -> Unit,
    onPurchaseChange: (String) -> Unit,
    onRetailChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val s = LocalAppStrings.current
    val cur = item.product.currencyCode

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Product Name + SKU/Barcode + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.product.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${s.sku}: ${item.product.sku}" +
                            if (item.product.primaryBarcode.isNotBlank()) " • ${item.product.primaryBarcode}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Rounded.Close, contentDescription = s.delete, tint = MaterialTheme.colorScheme.error)
                }
            }

            // Live Stock Calculation Strip: Current Stock + New Stock Qty = Updated Total Stock
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(s.currentStock, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            QtyMath.format(item.product.currentStockScaled, unitShort),
                            style = MonoNumberStyle.copy(fontSize = 14.sp)
                        )
                    }
                    Text("+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.newStockQty, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            QtyMath.format(item.addedQtyScaled, unitShort),
                            style = MonoNumberStyle.copy(fontSize = 14.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text("=", style = MaterialTheme.typography.titleLarge, color = ProfitGreen)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(s.updatedTotalStock, style = MaterialTheme.typography.labelSmall, color = ProfitGreen)
                        Text(
                            QtyMath.format(item.updatedTotalStockScaled, unitShort),
                            style = MonoNumberStyle.copy(fontSize = 16.sp),
                            color = ProfitGreen
                        )
                    }
                }
            }

            // New Stock Quantity input
            OutlinedTextField(
                value = item.addedQtyText,
                onValueChange = onQtyChange,
                label = { Text("${s.newStockQty} ($unitShort)") },
                placeholder = { Text("e.g. 50") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("stock_in_qty_${item.product.sku}")
            )

            // Existing vs New Purchase Price & Retail Price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${s.currentPurchasePrice}: ${MoneyMath.format(item.product.currentPurchasePriceMinor, cur)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = item.newPurchasePriceText,
                        onValueChange = onPurchaseChange,
                        label = { Text(s.newPurchasePrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("stock_in_buy_${item.product.sku}")
                    )
                    StatusBadge(
                        text = if (item.willUpdatePurchasePrice) s.priceWillUpdate else s.priceRetained,
                        containerColor = if (item.willUpdatePurchasePrice) WarningAmberBg else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (item.willUpdatePurchasePrice) WarningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${s.currentRetailPrice}: ${MoneyMath.format(item.product.currentRetailPriceMinor, cur)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = item.newRetailPriceText,
                        onValueChange = onRetailChange,
                        label = { Text(s.newRetailPrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("stock_in_sell_${item.product.sku}")
                    )
                    StatusBadge(
                        text = if (item.willUpdateRetailPrice) s.priceWillUpdate else s.priceRetained,
                        containerColor = if (item.willUpdateRetailPrice) Color(0xFFDBEAFE) else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (item.willUpdateRetailPrice) Color(0xFF1D4ED8) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Line Total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = MoneyMath.format(item.lineTotalMinor, cur),
                    style = MonoNumberStyle.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
