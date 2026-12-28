package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.CurrencyCode
import com.example.core.DateFmt
import com.example.core.LocalAppStrings
import com.example.core.MoneyMath
import com.example.core.QtyMath
import com.example.data.local.entities.ProductEntity
import com.example.ui.SmartStockViewModel
import com.example.ui.components.CurrencyTogglePills
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedBg
import com.example.ui.theme.MonoNumberStyle
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@Composable
fun InventoryScreen(
    vm: SmartStockViewModel,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val products by vm.products.collectAsState()
    val lowStock by vm.lowStockProducts.collectAsState()
    val categories by vm.categories.collectAsState()
    val units by vm.units.collectAsState()
    val movements by vm.stockMovements.collectAsState()
    val balances by vm.inventoryBalances.collectAsState()
    val salesReturns by vm.salesReturns.collectAsState()
    val purchaseReturns by vm.purchaseReturns.collectAsState()

    val catMap = remember(categories) { categories.associateBy { it.id } }
    val unitMap = remember(units) { units.associateBy { it.id } }
    val balMap = remember(balances) { balances.associateBy { it.productId } }
    val prodMap = remember(products) { products.associateBy { it.id } }

    var activeTab by remember { mutableIntStateOf(0) } // 0: Products, 1: Movements, 2: Alerts, 3: Returns/Adj
    var search by remember { mutableStateOf("") }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showProductForm by remember { mutableStateOf(false) }
    var showAdjustmentDialog by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var adjustmentPreselectedProduct by remember { mutableStateOf<ProductEntity?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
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
                Text(s.navInventory, style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = { showCategoryDialog = true }) {
                        Icon(Icons.Rounded.Category, contentDescription = s.category)
                    }
                    FilledTonalButton(
                        onClick = { editingProduct = null; showProductForm = true },
                        modifier = Modifier.testTag("add_product_button")
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.addProduct)
                    }
                }
            }
            TabRow(selectedTabIndex = activeTab) {
                Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text(s.productsTab, maxLines = 1) })
                Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text(s.movementsTab, maxLines = 1) })
                Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("${s.alertsTab}(${lowStock.size})", maxLines = 1) })
                Tab(selected = activeTab == 3, onClick = { activeTab = 3 }, text = { Text(s.adjustmentsTab, maxLines = 1) })
            }
        }

        when (activeTab) {
            0, 2 -> {
                val baseList = if (activeTab == 2) lowStock else products
                val filtered = baseList.filter {
                    search.isBlank() ||
                        it.name.contains(search, ignoreCase = true) ||
                        it.sku.contains(search, ignoreCase = true) ||
                        it.primaryBarcode.contains(search, ignoreCase = true)
                }
                Column(modifier = Modifier.fillMaxSize()) {
                    if (activeTab == 0) {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text(s.searchProducts) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    if (filtered.isEmpty()) {
                        EmptyStatePanel(
                            title = if (activeTab == 2) "All stock levels healthy!" else s.noData,
                            icon = if (activeTab == 2) Icons.Rounded.Verified else Icons.Rounded.Inventory2
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { p ->
                                val unitShort = unitMap[p.unitId]?.shortCode ?: "pcs"
                                val bal = balMap[p.productIdOrId()]
                                val isLow = p.currentStockScaled <= p.minStockScaled
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isLow) DangerRed.copy(alpha = 0.35f)
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { editingProduct = p; showProductForm = true }
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                if (!p.imageUri.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = p.imageUri,
                                                        contentDescription = p.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                                                    )
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(Icons.Rounded.Inventory2, null, tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                }
                                                Column {
                                                    Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        text = "${p.sku} • ${catMap[p.categoryId]?.name ?: ""}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            StatusBadge(
                                                text = QtyMath.format(p.currentStockScaled, unitShort),
                                                containerColor = if (isLow) DangerRedBg else ProfitGreen.copy(alpha = 0.14f),
                                                contentColor = if (isLow) DangerRed else ProfitGreen
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Buy ${MoneyMath.format(p.currentPurchasePriceMinor, p.currencyCode)} • Sell ${MoneyMath.format(p.currentRetailPriceMinor, p.currencyCode)}",
                                                style = MonoNumberStyle.copy(fontSize = 12.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            TextButton(
                                                onClick = {
                                                    adjustmentPreselectedProduct = p
                                                    showAdjustmentDialog = true
                                                }
                                            ) {
                                                Text("Adjust", style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                        if (bal != null) {
                                            Text(
                                                text = "In: ${QtyMath.format(bal.totalStockInScaled)} • Out: ${QtyMath.format(bal.totalStockOutScaled)} • Damaged: ${QtyMath.format(bal.totalDamagedScaled)} • Min: ${QtyMath.format(p.minStockScaled)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                if (movements.isEmpty()) {
                    EmptyStatePanel(title = s.noData, icon = Icons.Rounded.SwapVert)
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(movements, key = { it.id }) { m ->
                            val prod = prodMap[m.productId]
                            val unitShort = prod?.let { unitMap[it.unitId]?.shortCode } ?: ""
                            val isPos = m.quantityDeltaScaled >= 0L
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod?.name ?: m.productId, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "${m.movementType} • ${DateFmt.dateTime(m.createdAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Bal: ${QtyMath.format(m.balanceBeforeScaled)} → ${QtyMath.format(m.balanceAfterScaled)} $unitShort • ${m.notes}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatusBadge(
                                        text = (if (isPos) "+" else "") + QtyMath.format(m.quantityDeltaScaled, unitShort),
                                        containerColor = if (isPos) ProfitGreen.copy(alpha = 0.14f) else WarningAmberBg,
                                        contentColor = if (isPos) ProfitGreen else WarningAmber
                                    )
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Button(
                            onClick = {
                                adjustmentPreselectedProduct = products.firstOrNull()
                                showAdjustmentDialog = true
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Record Return / Damaged / Adjustment")
                        }
                    }
                    item { Text("Sales Returns (${salesReturns.size})", style = MaterialTheme.typography.titleMedium) }
                    items(salesReturns, key = { it.id }) { sr ->
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("${sr.returnNumber} • ${prodMap[sr.productId]?.name ?: ""}", style = MaterialTheme.typography.titleSmall)
                                    Text(sr.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("+${QtyMath.format(sr.quantityScaled)}", style = MonoNumberStyle.copy(fontSize = 14.sp), color = ProfitGreen)
                            }
                        }
                    }
                    item { Text("Purchase Returns (${purchaseReturns.size})", style = MaterialTheme.typography.titleMedium) }
                    items(purchaseReturns, key = { it.id }) { pr ->
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text("${pr.returnNumber} • ${prodMap[pr.productId]?.name ?: ""}", style = MaterialTheme.typography.titleSmall)
                                    Text(pr.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("-${QtyMath.format(pr.quantityScaled)}", style = MonoNumberStyle.copy(fontSize = 14.sp), color = DangerRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProductForm) {
        ProductEditorDialog(
            existing = editingProduct,
            categories = categories,
            units = units,
            onDismiss = { showProductForm = false },
            onSave = { name, sku, barcode, extraBarcode, catId, unitId, buy, sell, cur, initStock, minStock, imgUri, status ->
                vm.saveProduct(
                    existingId = editingProduct?.id,
                    name = name,
                    sku = sku,
                    primaryBarcode = barcode,
                    extraBarcode = extraBarcode,
                    categoryId = catId,
                    unitId = unitId,
                    purchasePriceMinor = buy,
                    retailPriceMinor = sell,
                    currencyCode = cur,
                    openingStockScaled = initStock,
                    minStockScaled = minStock,
                    imageUri = imgUri,
                    status = status
                ) {
                    showProductForm = false
                }
            }
        )
    }

    if (showAdjustmentDialog && products.isNotEmpty()) {
        val customers by vm.customers.collectAsState()
        val suppliers by vm.suppliers.collectAsState()
        AdjustmentDialog(
            products = products,
            initialProduct = adjustmentPreselectedProduct ?: products.first(),
            onDismiss = { showAdjustmentDialog = false },
            onConfirm = { prodId, type, qtyScaled, reason ->
                val party = when (type) {
                    "SALE_RETURN" -> customers.firstOrNull { it.id != "cus-walkin" }?.id
                    "PURCHASE_RETURN" -> suppliers.firstOrNull()?.id
                    else -> null
                }
                vm.recordStockAdjustment(prodId, type, qtyScaled, reason, party) {
                    showAdjustmentDialog = false
                }
            }
        )
    }

    if (showCategoryDialog) {
        var catName by remember { mutableStateOf("") }
        var unitName by remember { mutableStateOf("") }
        var unitCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("${s.category} & ${s.unit}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = catName, onValueChange = { catName = it }, label = { Text("New Category Name") }, singleLine = true)
                    Button(onClick = { if (catName.isNotBlank()) { vm.saveCategory(catName, "#0B6B53"); catName = "" } }) {
                        Text("Add Category")
                    }
                    HorizontalDivider()
                    OutlinedTextField(value = unitName, onValueChange = { unitName = it }, label = { Text("New Unit Name (e.g. Bottle)") }, singleLine = true)
                    OutlinedTextField(value = unitCode, onValueChange = { unitCode = it }, label = { Text("Short Code (e.g. btl)") }, singleLine = true)
                    Button(onClick = { if (unitName.isNotBlank() && unitCode.isNotBlank()) { vm.saveUnit(unitName, unitCode, false); unitName = ""; unitCode = "" } }) {
                        Text("Add Unit")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCategoryDialog = false }) { Text(s.close) } }
        )
    }
}

private fun ProductEntity.productIdOrId(): String = this.id

@Composable
private fun ProductEditorDialog(
    existing: ProductEntity?,
    categories: List<com.example.data.local.entities.CategoryEntity>,
    units: List<com.example.data.local.entities.UnitEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, Long, Long, String, Long, Long, String?, String) -> Unit
) {
    val s = LocalAppStrings.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sku by remember { mutableStateOf(existing?.sku ?: "") }
    var barcode by remember { mutableStateOf(existing?.primaryBarcode ?: "") }
    var extraBarcode by remember { mutableStateOf("") }
    var catId by remember { mutableStateOf(existing?.categoryId ?: categories.firstOrNull()?.id.orEmpty()) }
    var unitId by remember { mutableStateOf(existing?.unitId ?: units.firstOrNull()?.id.orEmpty()) }
    var buyText by remember { mutableStateOf(existing?.let { MoneyMath.formatEditable(it.currentPurchasePriceMinor) } ?: "") }
    var sellText by remember { mutableStateOf(existing?.let { MoneyMath.formatEditable(it.currentRetailPriceMinor) } ?: "") }
    var currency by remember { mutableStateOf(CurrencyCode.fromCode(existing?.currencyCode)) }
    var initStockText by remember { mutableStateOf(existing?.let { QtyMath.formatEditable(it.currentStockScaled) } ?: "0") }
    var minStockText by remember { mutableStateOf(existing?.let { QtyMath.formatEditable(it.minStockScaled) } ?: "5") }
    var status by remember { mutableStateOf(existing?.status ?: "ACTIVE") }
    var imageUri by remember { mutableStateOf<String?>(existing?.imageUri) }

    // Zero-permission Android Photo Picker
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) imageUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) s.addProduct else s.editProduct) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Rounded.Image, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (imageUri == null) "Pick Image" else "Change Image")
                    }
                    if (!imageUri.isNullOrBlank()) {
                        AsyncImage(
                            model = imageUri,
                            contentDescription = "Selected product image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name *") }, singleLine = true)
                OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("${s.sku} *") }, singleLine = true)
                OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text(s.barcode) }, singleLine = true)
                OutlinedTextField(value = extraBarcode, onValueChange = { extraBarcode = it }, label = { Text("Additional Barcode (optional)") }, singleLine = true)
                CurrencyTogglePills(selected = currency, onSelect = { currency = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyText,
                        onValueChange = { buyText = it },
                        label = { Text("Buy Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellText,
                        onValueChange = { sellText = it },
                        label = { Text("Retail Price") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existing == null) {
                        OutlinedTextField(
                            value = initStockText,
                            onValueChange = { initStockText = it },
                            label = { Text("Opening Stock") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = minStockText,
                        onValueChange = { minStockText = it },
                        label = { Text(s.minStock) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(s.category, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.take(3).forEach { cat ->
                        FilterChip(selected = catId == cat.id, onClick = { catId = cat.id }, label = { Text(cat.name, maxLines = 1) })
                    }
                }
                Text(s.unit, style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    units.take(4).forEach { u ->
                        FilterChip(selected = unitId == u.id, onClick = { unitId = u.id }, label = { Text(u.shortCode) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = status == "ACTIVE", onClick = { status = "ACTIVE" }, label = { Text(s.active) })
                    FilterChip(selected = status == "INACTIVE", onClick = { status = "INACTIVE" }, label = { Text(s.inactive) })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    name, sku, barcode, extraBarcode, catId, unitId,
                    MoneyMath.parseToMinorOrZero(buyText),
                    MoneyMath.parseToMinorOrZero(sellText),
                    currency.code,
                    QtyMath.parseToScaled(initStockText) ?: 0L,
                    QtyMath.parseToScaled(minStockText) ?: 5000L,
                    imageUri,
                    status
                )
            }) { Text(s.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

@Composable
private fun AdjustmentDialog(
    products: List<ProductEntity>,
    initialProduct: ProductEntity,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Long, String) -> Unit
) {
    var selectedProduct by remember { mutableStateOf(initialProduct) }
    var type by remember { mutableStateOf("DAMAGED") }
    var qtyText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }

    val types = listOf(
        "DAMAGED" to "Damaged",
        "ADJUSTMENT_IN" to "Adj +",
        "ADJUSTMENT_OUT" to "Adj −",
        "SALE_RETURN" to "Sale Return",
        "PURCHASE_RETURN" to "Purch Return"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Inventory Adjustment") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box {
                    OutlinedButton(onClick = { showMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(selectedProduct.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        products.forEach { p ->
                            DropdownMenuItem(text = { Text("${p.name} (${QtyMath.format(p.currentStockScaled)})") }, onClick = { selectedProduct = p; showMenu = false })
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    types.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { (k, label) ->
                                FilterChip(selected = type == k, onClick = { type = k }, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason / Notes") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val qty = QtyMath.parseToScaled(qtyText) ?: 0L
                if (qty > 0L) onConfirm(selectedProduct.id, type, qty, reason)
            }) { Text("Confirm") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
