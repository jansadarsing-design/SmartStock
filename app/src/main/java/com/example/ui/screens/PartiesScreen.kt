package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CurrencyCode
import com.example.core.DateFmt
import com.example.core.LocalAppStrings
import com.example.core.MoneyMath
import com.example.data.local.entities.CustomerEntity
import com.example.data.local.entities.SupplierEntity
import com.example.ui.SmartStockViewModel
import com.example.ui.components.CurrencyTogglePills
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusBadge
import com.example.ui.theme.MonoNumberStyle
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@Composable
fun PartiesScreen(
    vm: SmartStockViewModel,
    initialTab: Int = 0,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    val customers by vm.customers.collectAsState()
    val suppliers by vm.suppliers.collectAsState()
    val cashAccounts by vm.cashAccounts.collectAsState()

    var activeTab by remember { mutableIntStateOf(initialTab) }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var selectedSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var payTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // (type, id, name)

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Text("${s.customers} & ${s.suppliers}", style = MaterialTheme.typography.titleLarge)
                }
                FilledTonalButton(onClick = { showAddDialog = true }, modifier = Modifier.padding(end = 8.dp)) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                SegmentedButton(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("${s.customers} (${customers.size})") }
                SegmentedButton(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("${s.suppliers} (${suppliers.size})") }
            }
        }

        if (activeTab == 0) {
            if (customers.isEmpty()) {
                EmptyStatePanel(title = s.noData, icon = Icons.Rounded.People)
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(customers, key = { it.id }) { c ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth().clickable { selectedCustomer = c }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = listOf(c.phone, c.address).filter { it.isNotBlank() }.joinToString(" • ").ifEmpty { "Retail Customer" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = MoneyMath.format(c.balanceMinor, c.currencyCode),
                                        style = MonoNumberStyle.copy(fontSize = 15.sp),
                                        color = if (c.balanceMinor > 0L) WarningAmber else ProfitGreen
                                    )
                                    TextButton(onClick = { payTarget = Triple("CUSTOMER", c.id, c.name) }) {
                                        Text(s.recordPayment, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (suppliers.isEmpty()) {
                EmptyStatePanel(title = s.noData, icon = Icons.Rounded.LocalShipping)
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(suppliers, key = { it.id }) { sup ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth().clickable { selectedSupplier = sup }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sup.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = listOf(sup.phone, sup.address).filter { it.isNotBlank() }.joinToString(" • ").ifEmpty { "Supplier" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = MoneyMath.format(sup.balanceMinor, sup.currencyCode),
                                        style = MonoNumberStyle.copy(fontSize = 15.sp),
                                        color = if (sup.balanceMinor > 0L) WarningAmber else ProfitGreen
                                    )
                                    TextButton(onClick = { payTarget = Triple("SUPPLIER", sup.id, sup.name) }) {
                                        Text(s.recordPayment, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var creditLimit by remember { mutableStateOf("") }
        var cur by remember { mutableStateOf(CurrencyCode.AFN) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(if (activeTab == 0) "New Customer" else "New Supplier") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true)
                    if (activeTab == 0) {
                        OutlinedTextField(
                            value = creditLimit,
                            onValueChange = { creditLimit = it },
                            label = { Text("Credit Limit") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true
                        )
                    }
                    CurrencyTogglePills(selected = cur, onSelect = { cur = it })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        if (activeTab == 0) {
                            vm.saveCustomer(null, name, phone, email, address, MoneyMath.parseToMinorOrZero(creditLimit), cur.code)
                        } else {
                            vm.saveSupplier(null, name, phone, email, address, cur.code)
                        }
                        showAddDialog = false
                    }
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text(s.cancel) } }
        )
    }

    if (payTarget != null) {
        val (type, id, partyName) = payTarget!!
        var amountText by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var cur by remember { mutableStateOf(CurrencyCode.AFN) }
        AlertDialog(
            onDismissRequest = { payTarget = null },
            title = { Text("${s.recordPayment}: $partyName") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrencyTogglePills(selected = cur, onSelect = { cur = it })
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(s.notes) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyMath.parseToMinorOrZero(amountText)
                    val cashId = cashAccounts.firstOrNull { it.currencyCode == cur.code }?.id
                    if (amt > 0L) {
                        vm.recordPartyPayment(type, id, amt, cur.code, cashId, notes)
                        payTarget = null
                    }
                }) { Text(s.confirm) }
            },
            dismissButton = { TextButton(onClick = { payTarget = null }) { Text(s.cancel) } }
        )
    }

    if (selectedCustomer != null) {
        val c = selectedCustomer!!
        val ledger by vm.observeCustomerLedger(c.id).collectAsState(initial = emptyList())
        val salesHistory by vm.observeSalesByCustomer(c.id).collectAsState(initial = emptyList())
        AlertDialog(
            onDismissRequest = { selectedCustomer = null },
            title = { Text("${c.name} • ${s.ledger}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Balance: ${MoneyMath.format(c.balanceMinor, c.currencyCode)}", style = MonoNumberStyle.copy(fontSize = 15.sp))
                    Text("Sales invoices: ${salesHistory.size}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    if (ledger.isEmpty()) {
                        Text(s.noData, style = MaterialTheme.typography.bodySmall)
                    } else {
                        ledger.take(10).forEach { entry ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.entryType, style = MaterialTheme.typography.labelMedium)
                                    Text("${DateFmt.dateTime(entry.createdAt)} • ${entry.notes}", style = MaterialTheme.typography.bodySmall)
                                }
                                StatusBadge(
                                    text = if (entry.debitMinor > 0L) "+${MoneyMath.format(entry.debitMinor, entry.currencyCode)}"
                                    else "-${MoneyMath.format(entry.creditMinor, entry.currencyCode)}",
                                    containerColor = if (entry.debitMinor > 0L) WarningAmberBg else ProfitGreen.copy(alpha = 0.14f),
                                    contentColor = if (entry.debitMinor > 0L) WarningAmber else ProfitGreen
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedCustomer = null }) { Text(s.close) } }
        )
    }

    if (selectedSupplier != null) {
        val sup = selectedSupplier!!
        val ledger by vm.observeSupplierLedger(sup.id).collectAsState(initial = emptyList())
        val purchases by vm.observeStockInsBySupplier(sup.id).collectAsState(initial = emptyList())
        AlertDialog(
            onDismissRequest = { selectedSupplier = null },
            title = { Text("${sup.name} • ${s.ledger}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Payable Balance: ${MoneyMath.format(sup.balanceMinor, sup.currencyCode)}", style = MonoNumberStyle.copy(fontSize = 15.sp))
                    Text("Stock In docs: ${purchases.size}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    if (ledger.isEmpty()) {
                        Text(s.noData, style = MaterialTheme.typography.bodySmall)
                    } else {
                        ledger.take(10).forEach { entry ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.entryType, style = MaterialTheme.typography.labelMedium)
                                    Text("${DateFmt.dateTime(entry.createdAt)} • ${entry.notes}", style = MaterialTheme.typography.bodySmall)
                                }
                                StatusBadge(
                                    text = if (entry.debitMinor > 0L) "+${MoneyMath.format(entry.debitMinor, entry.currencyCode)}"
                                    else "-${MoneyMath.format(entry.creditMinor, entry.currencyCode)}",
                                    containerColor = if (entry.debitMinor > 0L) WarningAmberBg else ProfitGreen.copy(alpha = 0.14f),
                                    contentColor = if (entry.debitMinor > 0L) WarningAmber else ProfitGreen
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedSupplier = null }) { Text(s.close) } }
        )
    }
}
