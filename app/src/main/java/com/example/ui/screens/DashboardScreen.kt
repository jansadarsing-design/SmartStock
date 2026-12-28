package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.DateFmt
import com.example.core.LocalAppStrings
import com.example.core.MoneyMath
import com.example.core.QtyMath
import com.example.ui.SmartStockViewModel
import com.example.ui.components.ConnectivitySyncPill
import com.example.ui.components.MetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedBg
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.MonoNumberStyle
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@Composable
fun DashboardScreen(
    vm: SmartStockViewModel,
    onNavigatePos: () -> Unit,
    onNavigateStockIn: () -> Unit,
    onNavigateInventory: () -> Unit,
    onNavigateFinance: () -> Unit,
    onNavigateSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val prefs by vm.preferences.collectAsState()
    val user by vm.currentUser.collectAsState()
    val isOnline by vm.isOnline.collectAsState()
    val isSyncing by vm.isSyncing.collectAsState()
    val pendingSync by vm.pendingSyncCount.collectAsState()
    val products by vm.products.collectAsState()
    val lowStock by vm.lowStockProducts.collectAsState()
    val sales by vm.sales.collectAsState()
    val cashAccounts by vm.cashAccounts.collectAsState()
    val movements by vm.stockMovements.collectAsState()
    val customers by vm.customers.collectAsState()
    val suppliers by vm.suppliers.collectAsState()
    val units by vm.units.collectAsState()

    val unitMap = remember(units) { units.associateBy { it.id } }
    val productMap = remember(products) { products.associateBy { it.id } }
    val startOfToday = remember { DateFmt.startOfTodayMillis() }

    val todaySales = remember(sales, startOfToday) {
        sales.filter { it.createdAt >= startOfToday }
    }
    val todayRevenueAfn = remember(todaySales, prefs.exchangeRateAfnPerUsdMinor) {
        todaySales.sumOf {
            MoneyMath.convertCurrency(it.totalAmountMinor, it.currencyCode, "AFN", prefs.exchangeRateAfnPerUsdMinor)
        }
    }
    val cashAfn = cashAccounts.filter { it.currencyCode == "AFN" }.sumOf { it.balanceMinor }
    val cashUsd = cashAccounts.filter { it.currencyCode == "USD" }.sumOf { it.balanceMinor }
    val totalReceivables = customers.sumOf { it.balanceMinor.coerceAtLeast(0L) }
    val totalPayables = suppliers.sumOf { it.balanceMinor.coerceAtLeast(0L) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_store_banner_1798437880481)
    } else null

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top Header + Connectivity & Manual Sync Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = prefs.storeName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${user?.fullName ?: "Admin"} • ${user?.role ?: "ADMIN"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ConnectivitySyncPill(
                    isOnline = isOnline,
                    pendingCount = pendingSync,
                    isSyncing = isSyncing,
                    onSyncClick = { vm.triggerManualSync() }
                )
            }
        }

        // Hero Banner Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(22.dp))
            ) {
                AsyncImage(
                    model = R.drawable.img_store_banner_1798437880481,
                    contentDescription = "Store dashboard banner",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF042B22).copy(alpha = 0.88f), Color(0xFF042B22).copy(alpha = 0.45f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = s.todaySales,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        StatusBadge(
                            text = "${todaySales.size} invoices",
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White
                        )
                    }
                    Column {
                        Text(
                            text = MoneyMath.format(todayRevenueAfn, "AFN"),
                            style = MonoNumberStyle.copy(fontSize = 26.sp),
                            color = Color.White
                        )
                        Text(
                            text = "${products.size} active products • ${if (pendingSync > 0) "$pendingSync unsynced" else "All local records saved"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFC4F2DF)
                        )
                    }
                }
            }
        }

        // KPI Grid (2 x 2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = "${s.cashBalance} (AFN)",
                        value = MoneyMath.format(cashAfn, "AFN"),
                        subtitle = "USD: ${MoneyMath.format(cashUsd, "USD")}",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = ProfitGreen,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateFinance
                    )
                    MetricCard(
                        title = s.lowStockAlerts,
                        value = "${lowStock.size}",
                        subtitle = "Below min threshold",
                        icon = Icons.Rounded.WarningAmber,
                        accentColor = if (lowStock.isNotEmpty()) DangerRed else ProfitGreen,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateInventory
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        title = s.receivables,
                        value = MoneyMath.format(totalReceivables, "AFN"),
                        subtitle = "${customers.size} customers",
                        icon = Icons.Rounded.TrendingUp,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateFinance
                    )
                    MetricCard(
                        title = s.payables,
                        value = MoneyMath.format(totalPayables, "AFN"),
                        subtitle = "Sync queue: $pendingSync",
                        icon = Icons.Rounded.Sync,
                        accentColor = WarningAmber,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateSync
                    )
                }
            }
        }

        // Quick Actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = s.quickActions)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        label = s.navStockIn,
                        icon = Icons.Rounded.MoveToInbox,
                        color = MaterialTheme.colorScheme.primary,
                        onClick = onNavigateStockIn,
                        modifier = Modifier.weight(1f).testTag("quick_stock_in")
                    )
                    QuickActionTile(
                        label = s.navPos,
                        icon = Icons.Rounded.PointOfSale,
                        color = Color(0xFFB45309),
                        onClick = onNavigatePos,
                        modifier = Modifier.weight(1f).testTag("quick_pos")
                    )
                    QuickActionTile(
                        label = s.navInventory,
                        icon = Icons.Rounded.Inventory2,
                        color = Color(0xFF1D4ED8),
                        onClick = onNavigateInventory,
                        modifier = Modifier.weight(1f).testTag("quick_inventory")
                    )
                    QuickActionTile(
                        label = s.financeAndReports,
                        icon = Icons.Rounded.Assessment,
                        color = Color(0xFF0F766E),
                        onClick = onNavigateFinance,
                        modifier = Modifier.weight(1f).testTag("quick_finance")
                    )
                }
            }
        }

        // Low Stock Alert Strip
        if (lowStock.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "${s.lowStockAlerts} (${lowStock.size})",
                    actionLabel = s.navStockIn,
                    onAction = onNavigateStockIn
                )
            }
            items(lowStock.take(4), key = { "low-${it.id}" }) { product ->
                val unitShort = unitMap[product.unitId]?.shortCode ?: "pcs"
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            vm.addProductToStockIn(product)
                            onNavigateStockIn()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(DangerRedBg, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Warning, null, tint = DangerRed, modifier = Modifier.size(20.dp))
                            }
                            Column {
                                Text(product.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "SKU: ${product.sku} • Min: ${QtyMath.format(product.minStockScaled, unitShort)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusBadge(
                            text = QtyMath.format(product.currentStockScaled, unitShort),
                            containerColor = DangerRedBg,
                            contentColor = DangerRed
                        )
                    }
                }
            }
        }

        // Recent Stock Movements
        item {
            SectionHeader(
                title = "Recent Stock Activity",
                actionLabel = s.movementsTab,
                onAction = onNavigateInventory
            )
        }
        items(movements.take(6), key = { "mov-${it.id}" }) { mov ->
            val p = productMap[mov.productId]
            val unitShort = p?.let { unitMap[it.unitId]?.shortCode } ?: ""
            val isIn = mov.quantityDeltaScaled >= 0L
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
                        Text(
                            text = p?.name ?: mov.movementType,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${mov.movementType} • ${DateFmt.dateTime(mov.createdAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusBadge(
                        text = (if (isIn) "+" else "") + QtyMath.format(mov.quantityDeltaScaled, unitShort),
                        containerColor = if (isIn) ProfitGreen.copy(alpha = 0.14f) else WarningAmberBg,
                        contentColor = if (isIn) ProfitGreen else WarningAmber
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(color.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(20.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
