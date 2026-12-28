package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.example.ui.SmartStockViewModel
import com.example.ui.components.CurrencyTogglePills
import com.example.ui.components.MetricCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedBg
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.MonoNumberStyle
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.WarningAmber

@Composable
fun FinanceScreen(
    vm: SmartStockViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    val prefs by vm.preferences.collectAsState()
    val cashAccounts by vm.cashAccounts.collectAsState()
    val cashTxs by vm.cashTransactions.collectAsState()
    val expenses by vm.expenses.collectAsState()
    val sales by vm.sales.collectAsState()
    val saleItems by vm.allSaleItems.collectAsState()
    val customers by vm.customers.collectAsState()
    val suppliers by vm.suppliers.collectAsState()

    val rate = prefs.exchangeRateAfnPerUsdMinor
    val revenueAfn = remember(sales, rate) {
        sales.sumOf { MoneyMath.convertCurrency(it.totalAmountMinor, it.currencyCode, "AFN", rate) }
    }
    val saleCurrencyMap = remember(sales) { sales.associate { it.id to it.currencyCode } }
    val cogsAfn = remember(saleItems, saleCurrencyMap, rate) {
        saleItems.sumOf { item ->
            val rawCost = MoneyMath.lineTotalMinor(item.quantityScaled, item.costPriceSnapshotMinor)
            MoneyMath.convertCurrency(rawCost, saleCurrencyMap[item.saleId] ?: "AFN", "AFN", rate)
        }
    }
    val expenseTotalAfn = remember(expenses, rate) {
        expenses.sumOf { MoneyMath.convertCurrency(it.amountMinor, it.currencyCode, "AFN", rate) }
    }
    val grossProfitAfn = revenueAfn - cogsAfn
    val netProfitAfn = grossProfitAfn - expenseTotalAfn
    val receivablesAfn = customers.sumOf { it.balanceMinor.coerceAtLeast(0L) }
    val payablesAfn = suppliers.sumOf { it.balanceMinor.coerceAtLeast(0L) }

    var showExpenseDialog by remember { mutableStateOf(false) }
    var cashAdjustTarget by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // (id, isDeposit)

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(s.financeAndReports, style = MaterialTheme.typography.titleLarge)
            }
            FilledTonalButton(onClick = { showExpenseDialog = true }, modifier = Modifier.padding(end = 8.dp)) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.expenses)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Profit & Loss Report Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${s.profitAndLoss} (AFN eq.)", style = MaterialTheme.typography.titleMedium)
                        FinanceLine(s.revenue, MoneyMath.format(revenueAfn, "AFN"), ProfitGreen)
                        FinanceLine(s.costOfGoods, "-${MoneyMath.format(cogsAfn, "AFN")}", MaterialTheme.colorScheme.onSurfaceVariant)
                        FinanceLine(s.grossProfit, MoneyMath.format(grossProfitAfn, "AFN"), InfoBlue)
                        FinanceLine(s.expenses, "-${MoneyMath.format(expenseTotalAfn, "AFN")}", DangerRed)
                        HorizontalDivider()
                        FinanceLine(
                            s.netProfit,
                            MoneyMath.format(netProfitAfn, "AFN"),
                            if (netProfitAfn >= 0L) ProfitGreen else DangerRed,
                            bold = true
                        )
                        Text(
                            text = "Exchange Rate: $1 USD = ${MoneyMath.format(rate, "AFN")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Receivables vs Payables
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = s.receivables,
                        value = MoneyMath.format(receivablesAfn, "AFN"),
                        icon = Icons.Rounded.TrendingUp,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = s.payables,
                        value = MoneyMath.format(payablesAfn, "AFN"),
                        icon = Icons.Rounded.TrendingDown,
                        accentColor = WarningAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Cash Accounts
            item { Text(s.cashAccounts, style = MaterialTheme.typography.titleMedium) }
            items(cashAccounts, key = { it.id }) { acc ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(acc.name, style = MaterialTheme.typography.titleSmall)
                                Text(acc.currencyCode, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = MoneyMath.format(acc.balanceMinor, acc.currencyCode),
                                style = MonoNumberStyle.copy(fontSize = 18.sp),
                                color = ProfitGreen
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { cashAdjustTarget = acc.id to true }, modifier = Modifier.weight(1f)) {
                                Text("Deposit")
                            }
                            OutlinedButton(onClick = { cashAdjustTarget = acc.id to false }, modifier = Modifier.weight(1f)) {
                                Text("Withdraw")
                            }
                        }
                    }
                }
            }

            // Recent Expenses
            item { Text("${s.expenses} (${expenses.size})", style = MaterialTheme.typography.titleMedium) }
            items(expenses.take(10), key = { it.id }) { exp ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exp.category, style = MaterialTheme.typography.titleSmall)
                            Text("${DateFmt.dateTime(exp.expenseDate)} • ${exp.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusBadge(
                            text = "-${MoneyMath.format(exp.amountMinor, exp.currencyCode)}",
                            containerColor = DangerRedBg,
                            contentColor = DangerRed
                        )
                    }
                }
            }

            // Cash Transactions Ledger
            item { Text("Cash Transactions (${cashTxs.size})", style = MaterialTheme.typography.titleMedium) }
            items(cashTxs.take(12), key = { it.id }) { ct ->
                val isPos = ct.amountMinor >= 0L
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ct.txType, style = MaterialTheme.typography.labelLarge)
                            Text("${DateFmt.dateTime(ct.createdAt)} • ${ct.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = (if (isPos) "+" else "") + MoneyMath.format(ct.amountMinor, ct.currencyCode),
                            style = MonoNumberStyle.copy(fontSize = 13.sp),
                            color = if (isPos) ProfitGreen else DangerRed
                        )
                    }
                }
            }
        }
    }

    if (showExpenseDialog) {
        var cat by remember { mutableStateOf("Rent") }
        var amount by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var cur by remember { mutableStateOf(CurrencyCode.AFN) }
        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text(s.addExpense) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Rent", "Electricity", "Transport", "Salary").forEach { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    OutlinedTextField(value = cat, onValueChange = { cat = it }, label = { Text("Category") }, singleLine = true)
                    CurrencyTogglePills(selected = cur, onSelect = { cur = it })
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(s.notes) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyMath.parseToMinorOrZero(amount)
                    val accId = cashAccounts.firstOrNull { it.currencyCode == cur.code }?.id ?: cashAccounts.firstOrNull()?.id
                    if (amt > 0L && accId != null) {
                        vm.recordExpense(cat, amt, cur.code, accId, notes)
                        showExpenseDialog = false
                    }
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text(s.cancel) } }
        )
    }

    if (cashAdjustTarget != null) {
        val (accId, isDeposit) = cashAdjustTarget!!
        var amount by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cashAdjustTarget = null },
            title = { Text(if (isDeposit) "Cash Deposit" else "Cash Withdrawal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyMath.parseToMinorOrZero(amount)
                    if (amt > 0L) {
                        vm.saveCashAdjustment(accId, isDeposit, amt, desc)
                        cashAdjustTarget = null
                    }
                }) { Text(s.confirm) }
            },
            dismissButton = { TextButton(onClick = { cashAdjustTarget = null }) { Text(s.cancel) } }
        )
    }
}

@Composable
private fun FinanceLine(label: String, value: String, color: androidx.compose.ui.graphics.Color, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
        Text(value, style = MonoNumberStyle.copy(fontSize = if (bold) 17.sp else 14.sp), color = color)
    }
}
