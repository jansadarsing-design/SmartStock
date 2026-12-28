package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.data.local.entities.CustomerEntity
import com.example.data.local.entities.ProductEntity
import com.example.ui.PosCartItem
import com.example.ui.ReceiptData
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    vm: SmartStockViewModel,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    val prefs by vm.preferences.collectAsState()
    val user by vm.currentUser.collectAsState()
    val products by vm.products.collectAsState()
    val categories by vm.categories.collectAsState()
    val units by vm.units.collectAsState()
    val customers by vm.customers.collectAsState()
    val cashAccounts by vm.cashAccounts.collectAsState()
    val cart by vm.posCart.collectAsState()
    val receipt by vm.latestReceipt.collectAsState()

    val unitMap = remember(units) { units.associateBy { it.id } }
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var showBarcodeDialog by remember { mutableStateOf(false) }
    var barcodeInput by remember { mutableStateOf("") }
    var showCartSheet by remember { mutableStateOf(false) }
    var editingCartItem by remember { mutableStateOf<PosCartItem?>(null) }

    // Checkout form state
    var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var showCustomerMenu by remember { mutableStateOf(false) }
    var currency by remember(prefs.defaultCurrency) { mutableStateOf(prefs.defaultCurrency) }
    var invoiceDiscountText by remember { mutableStateOf("") }
    var paidText by remember { mutableStateOf("") }
    var paidEdited by remember { mutableStateOf(false) }
    var paymentMethod by remember { mutableStateOf("CASH") } // CASH, CREDIT, PARTIAL, CARD
    var allowOversell by remember { mutableStateOf(false) }
    var saleNotes by remember { mutableStateOf("") }

    val cartSubtotal = remember(cart) { cart.sumOf { it.grossMinor } }
    val cartItemDiscounts = remember(cart) { cart.sumOf { it.itemDiscountMinor } }
    val invoiceDiscountMinor = MoneyMath.parseToMinorOrZero(invoiceDiscountText)
    val cartTotal = ((cartSubtotal - cartItemDiscounts) - invoiceDiscountMinor).coerceAtLeast(0L)

    LaunchedEffect(cartTotal, paymentMethod, paidEdited) {
        if (!paidEdited) {
            paidText = when (paymentMethod) {
                "CREDIT" -> "0"
                else -> if (cartTotal > 0L) MoneyMath.formatEditable(cartTotal) else ""
            }
        }
    }
    val paidMinor = MoneyMath.parseToMinorOrZero(paidText).coerceAtMost(cartTotal)
    val balanceDue = (cartTotal - paidMinor).coerceAtLeast(0L)

    val filteredProducts = remember(products, searchQuery, selectedCategoryId) {
        products.filter { p ->
            p.status == "ACTIVE" &&
                (selectedCategoryId == null || p.categoryId == selectedCategoryId) &&
                (searchQuery.isBlank() ||
                    p.name.contains(searchQuery, ignoreCase = true) ||
                    p.sku.contains(searchQuery, ignoreCase = true) ||
                    p.primaryBarcode.contains(searchQuery, ignoreCase = true))
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top Search & Barcode Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(s.searchProducts, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("pos_search_input")
                )
                FilledTonalIconButton(
                    onClick = { showBarcodeDialog = true },
                    modifier = Modifier.testTag("pos_barcode_button")
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = s.barcodeLookup)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategoryId == null,
                        onClick = { selectedCategoryId = null },
                        label = { Text("All") }
                    )
                }
                items(categories, key = { it.id }) { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id },
                        label = { Text(cat.name) }
                    )
                }
            }
        }

        // Product Grid
        if (filteredProducts.isEmpty()) {
            EmptyStatePanel(
                title = s.noData,
                subtitle = "Try clearing your search filter or add products in Inventory.",
                icon = Icons.Rounded.SearchOff,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 158.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredProducts, key = { it.id }) { p ->
                    val inCart = cart.find { it.product.id == p.id }
                    val unitShort = unitMap[p.unitId]?.shortCode ?: "pcs"
                    val outOfStock = p.currentStockScaled <= 0L
                    val lowStock = p.currentStockScaled <= p.minStockScaled

                    PosProductTile(
                        product = p,
                        unitShort = unitShort,
                        qtyInCartScaled = inCart?.quantityScaled ?: 0L,
                        isOutOfStock = outOfStock,
                        isLowStock = lowStock,
                        onTap = {
                            if (outOfStock && !allowOversell) {
                                vm.showToast("${p.name} is out of stock.")
                            } else {
                                vm.addToCart(p)
                            }
                        }
                    )
                }
            }
        }

        // Sticky Bottom Cart Bar
        Surface(
            color = MaterialTheme.colorScheme.primary,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = cart.isNotEmpty()) { showCartSheet = true }
                .testTag("pos_cart_bar")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Badge(containerColor = MaterialTheme.colorScheme.tertiary) {
                        Text(
                            text = "${cart.size}",
                            color = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (cart.isEmpty()) "Tap products to start sale" else "${s.cart} (${cart.size} items)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        if (cart.isNotEmpty()) {
                            Text(
                                text = "Tap to adjust, discount & checkout",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
                Text(
                    text = MoneyMath.format(cartTotal, currency.code),
                    style = MonoNumberStyle.copy(fontSize = 18.sp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }

    // Barcode Lookup Dialog
    if (showBarcodeDialog) {
        AlertDialog(
            onDismissRequest = { showBarcodeDialog = false },
            title = { Text(s.barcodeLookup) },
            text = {
                OutlinedTextField(
                    value = barcodeInput,
                    onValueChange = { barcodeInput = it },
                    label = { Text("Enter or scan barcode / SKU") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val found = vm.findProductByCode(barcodeInput)
                        if (found != null) {
                            vm.addToCart(found)
                            vm.showToast("Added ${found.name}")
                            barcodeInput = ""
                            showBarcodeDialog = false
                        } else {
                            vm.showToast("No product matched '$barcodeInput'")
                        }
                    }
                }) { Text("Add to Cart") }
            },
            dismissButton = {
                TextButton(onClick = { showBarcodeDialog = false }) { Text(s.cancel) }
            }
        )
    }

    // Full Cart & Checkout Modal Bottom Sheet
    if (showCartSheet) {
        ModalBottomSheet(onDismissRequest = { showCartSheet = false }) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${s.cart} (${cart.size})", style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = { vm.clearCart(); showCartSheet = false }) {
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                items(cart, key = { it.product.id }) { line ->
                    val unitShort = unitMap[line.product.unitId]?.shortCode ?: "pcs"
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(line.product.name, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "${MoneyMath.format(line.unitPriceMinor, line.product.currencyCode)} / $unitShort" +
                                            if (line.priceOverridden) " • Override" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (line.priceOverridden) WarningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = MoneyMath.format(line.netMinor, line.product.currencyCode),
                                    style = MonoNumberStyle.copy(fontSize = 14.sp)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { vm.updateCartQty(line.product.id, line.quantityScaled - 1000L) }) {
                                        Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Decrease quantity")
                                    }
                                    Text(
                                        text = QtyMath.format(line.quantityScaled),
                                        style = MonoNumberStyle.copy(fontSize = 15.sp),
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                    IconButton(onClick = { vm.updateCartQty(line.product.id, line.quantityScaled + 1000L) }) {
                                        Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Increase quantity")
                                    }
                                }
                                TextButton(onClick = { editingCartItem = line }) {
                                    Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Price / Disc")
                                }
                            }
                        }
                    }
                }

                // Customer, Currency & Payment
                item {
                    HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box {
                            OutlinedButton(
                                onClick = { showCustomerMenu = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Person, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(selectedCustomer?.name ?: s.walkInCustomer)
                            }
                            DropdownMenu(
                                expanded = showCustomerMenu,
                                onDismissRequest = { showCustomerMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(s.walkInCustomer) },
                                    onClick = { selectedCustomer = null; showCustomerMenu = false }
                                )
                                customers.forEach { c ->
                                    DropdownMenuItem(
                                        text = { Text(c.name) },
                                        onClick = { selectedCustomer = c; showCustomerMenu = false }
                                    )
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

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("CASH" to s.cash, "CREDIT" to s.credit, "PARTIAL" to s.partial).forEach { (key, label) ->
                                FilterChip(
                                    selected = paymentMethod == key,
                                    onClick = {
                                        paymentMethod = key
                                        paidEdited = key == "PARTIAL"
                                        if (key == "CREDIT") paidText = "0"
                                        if (key == "CASH") paidText = MoneyMath.formatEditable(cartTotal)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = invoiceDiscountText,
                                onValueChange = { invoiceDiscountText = it },
                                label = { Text(s.invoiceDiscount) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = paidText,
                                onValueChange = { paidEdited = true; paidText = it },
                                label = { Text(s.paidAmount) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (user?.role == "ADMIN" || user?.role == "MANAGER") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Authorize oversell (Manager)", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = allowOversell, onCheckedChange = { allowOversell = it })
                            }
                        }

                        // Totals Summary
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SummaryRow(s.subtotal, MoneyMath.format(cartSubtotal, currency.code))
                                if (cartItemDiscounts + invoiceDiscountMinor > 0L) {
                                    SummaryRow("Discounts", "-${MoneyMath.format(cartItemDiscounts + invoiceDiscountMinor, currency.code)}")
                                }
                                HorizontalDivider()
                                SummaryRow(s.total, MoneyMath.format(cartTotal, currency.code), bold = true)
                                if (balanceDue > 0L) {
                                    SummaryRow(s.balanceDue, MoneyMath.format(balanceDue, currency.code), highlightWarning = true)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                val defaultCash = cashAccounts.firstOrNull { it.currencyCode == currency.code }?.id
                                vm.confirmSale(
                                    customerId = selectedCustomer?.id,
                                    customerName = selectedCustomer?.name ?: s.walkInCustomer,
                                    currencyCode = currency.code,
                                    invoiceDiscountMinor = invoiceDiscountMinor,
                                    paidAmountMinor = paidMinor,
                                    paymentMethod = paymentMethod,
                                    cashAccountId = defaultCash,
                                    notes = saleNotes,
                                    allowOversell = allowOversell
                                ) {
                                    showCartSheet = false
                                    invoiceDiscountText = ""
                                    paidEdited = false
                                    paidText = ""
                                    saleNotes = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("pos_checkout_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.PointOfSale, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("${s.checkout} • ${MoneyMath.format(cartTotal, currency.code)}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Edit Price / Item Discount Dialog
    if (editingCartItem != null) {
        val item = editingCartItem!!
        var priceText by remember(item) { mutableStateOf(MoneyMath.formatEditable(item.unitPriceMinor)) }
        var discText by remember(item) { mutableStateOf(MoneyMath.formatEditable(item.itemDiscountMinor)) }
        val canOverride = user?.role == "ADMIN" || user?.role == "MANAGER"
        AlertDialog(
            onDismissRequest = { editingCartItem = null },
            title = { Text(item.product.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        enabled = canOverride,
                        label = { Text(if (canOverride) "Selling Price (Authorized)" else "Selling Price (Manager only)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = discText,
                        onValueChange = { discText = it },
                        label = { Text(s.itemDiscount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val newPrice = if (canOverride) {
                        MoneyMath.parseToMinor(priceText) ?: item.unitPriceMinor
                    } else item.unitPriceMinor
                    val newDisc = MoneyMath.parseToMinorOrZero(discText)
                    vm.updateCartPriceAndDiscount(item.product.id, newPrice, newDisc)
                    editingCartItem = null
                }) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { editingCartItem = null }) { Text(s.cancel) }
            }
        )
    }

    // Receipt Dialog with Print / Share
    if (receipt != null) {
        ReceiptDialog(
            storeName = prefs.storeName,
            receipt = receipt!!,
            onShare = { text ->
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(sendIntent, s.shareReceipt))
            },
            onDismiss = { vm.clearReceipt() }
        )
    }
}

@Composable
private fun PosProductTile(
    product: ProductEntity,
    unitShort: String,
    qtyInCartScaled: Long,
    isOutOfStock: Boolean,
    isLowStock: Boolean,
    onTap: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(
            width = if (qtyInCartScaled > 0L) 2.dp else 1.dp,
            color = if (qtyInCartScaled > 0L) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onTap)
            .testTag("pos_product_${product.sku}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!product.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = product.imageUri,
                        contentDescription = product.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.Inventory2,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (qtyInCartScaled > 0L) {
                    StatusBadge(
                        text = "×${QtyMath.format(qtyInCartScaled)}",
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    StatusBadge(
                        text = QtyMath.format(product.currentStockScaled, unitShort),
                        containerColor = when {
                            isOutOfStock -> DangerRedBg
                            isLowStock -> WarningAmberBg
                            else -> ProfitGreen.copy(alpha = 0.14f)
                        },
                        contentColor = when {
                            isOutOfStock -> DangerRed
                            isLowStock -> WarningAmber
                            else -> ProfitGreen
                        }
                    )
                }
            }
            Text(
                text = product.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                minLines = 2
            )
            Text(
                text = MoneyMath.format(product.currentRetailPriceMinor, product.currencyCode),
                style = MonoNumberStyle.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, bold: Boolean = false, highlightWarning: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (highlightWarning) WarningAmber else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = value,
            style = MonoNumberStyle.copy(fontSize = if (bold) 16.sp else 13.sp),
            color = if (highlightWarning) WarningAmber else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ReceiptDialog(
    storeName: String,
    receipt: ReceiptData,
    onShare: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val shareText = remember(receipt, storeName) {
        buildString {
            appendLine("=== $storeName ===")
            appendLine("Invoice: ${receipt.sale.invoiceNumber}")
            appendLine("Date: ${DateFmt.dateTime(receipt.sale.createdAt)}")
            appendLine("Customer: ${receipt.customerName}")
            appendLine("----------------------------")
            receipt.items.forEach {
                appendLine("${it.productNameSnapshot}")
                appendLine("  ${QtyMath.format(it.quantityScaled)} x ${MoneyMath.format(it.unitPriceMinor, receipt.sale.currencyCode)} = ${MoneyMath.format(it.lineTotalMinor, receipt.sale.currencyCode)}")
            }
            appendLine("----------------------------")
            appendLine("Total: ${MoneyMath.format(receipt.sale.totalAmountMinor, receipt.sale.currencyCode)}")
            appendLine("Paid: ${MoneyMath.format(receipt.sale.paidAmountMinor, receipt.sale.currencyCode)}")
            if (receipt.sale.balanceDueMinor > 0L) {
                appendLine("Balance Due: ${MoneyMath.format(receipt.sale.balanceDueMinor, receipt.sale.currencyCode)}")
            }
            appendLine("Payment: ${receipt.sale.paymentMethod} (${receipt.sale.paymentStatus})")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text(s.receipt) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(receipt.sale.invoiceNumber, style = MonoNumberStyle.copy(fontSize = 15.sp))
                Text("${receipt.customerName} • ${DateFmt.dateTime(receipt.sale.createdAt)}", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                receipt.items.forEach { item ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${item.productNameSnapshot} ×${QtyMath.format(item.quantityScaled)}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            MoneyMath.format(item.lineTotalMinor, receipt.sale.currencyCode),
                            style = MonoNumberStyle.copy(fontSize = 12.sp)
                        )
                    }
                }
                HorizontalDivider()
                SummaryRow(s.total, MoneyMath.format(receipt.sale.totalAmountMinor, receipt.sale.currencyCode), bold = true)
                SummaryRow(s.paidAmount, MoneyMath.format(receipt.sale.paidAmountMinor, receipt.sale.currencyCode))
                if (receipt.sale.balanceDueMinor > 0L) {
                    SummaryRow(s.balanceDue, MoneyMath.format(receipt.sale.balanceDueMinor, receipt.sale.currencyCode), highlightWarning = true)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onShare(shareText) }) {
                Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.shareReceipt)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        }
    )
}
