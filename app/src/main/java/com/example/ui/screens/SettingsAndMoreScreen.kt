package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.*
import com.example.ui.SmartStockViewModel
import com.example.ui.components.CurrencyTogglePills
import com.example.ui.theme.DangerRed
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.WarningAmber

enum class MoreSubScreen {
    HUB, CUSTOMERS, SUPPLIERS, FINANCE, SYNC, BACKUP, SETTINGS, AUDIT
}

@Composable
fun MoreHubScreen(
    vm: SmartStockViewModel,
    activeSubScreen: MoreSubScreen,
    onChangeSubScreen: (MoreSubScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    when (activeSubScreen) {
        MoreSubScreen.CUSTOMERS -> PartiesScreen(vm, initialTab = 0, onBack = { onChangeSubScreen(MoreSubScreen.HUB) }, modifier = modifier)
        MoreSubScreen.SUPPLIERS -> PartiesScreen(vm, initialTab = 1, onBack = { onChangeSubScreen(MoreSubScreen.HUB) }, modifier = modifier)
        MoreSubScreen.FINANCE -> FinanceScreen(vm, onBack = { onChangeSubScreen(MoreSubScreen.HUB) }, modifier = modifier)
        MoreSubScreen.SYNC -> SyncCenterScreen(vm, onBack = { onChangeSubScreen(MoreSubScreen.HUB) }, modifier = modifier)
        MoreSubScreen.BACKUP -> BackupRestoreScreen(vm, onBack = { onChangeSubScreen(MoreSubScreen.HUB) }, modifier = modifier)
        MoreSubScreen.SETTINGS -> SettingsScreen(vm, onBack = { onChangeSubScreen(MoreSubScreen.HUB) }, modifier = modifier)
        MoreSubScreen.AUDIT -> AuditLogsScreen(vm, onBack = { onChangeSubScreen(MoreSubScreen.HUB) }, modifier = modifier)
        MoreSubScreen.HUB -> {
            val s = LocalAppStrings.current
            val user by vm.currentUser.collectAsState()
            val pendingSync by vm.pendingSyncCount.collectAsState()
            val customers by vm.customers.collectAsState()
            val suppliers by vm.suppliers.collectAsState()
            val auditLogs by vm.auditLogs.collectAsState()

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.onPrimary)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user?.fullName ?: "Admin", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${user?.email ?: ""} • ${user?.role ?: "ADMIN"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    HubTile(s.customers, "${customers.size} profiles & credit ledgers", Icons.Rounded.People, InfoBlue) {
                        onChangeSubScreen(MoreSubScreen.CUSTOMERS)
                    }
                }
                item {
                    HubTile(s.suppliers, "${suppliers.size} vendors & payable ledgers", Icons.Rounded.LocalShipping, WarningAmber) {
                        onChangeSubScreen(MoreSubScreen.SUPPLIERS)
                    }
                }
                item {
                    HubTile(s.financeAndReports, "Cash boxes, expenses & P&L reports", Icons.Rounded.Assessment, ProfitGreen) {
                        onChangeSubScreen(MoreSubScreen.FINANCE)
                    }
                }
                item {
                    HubTile(s.syncCenter, "Manual sync • $pendingSync pending", Icons.Rounded.Sync, MaterialTheme.colorScheme.primary) {
                        onChangeSubScreen(MoreSubScreen.SYNC)
                    }
                }
                item {
                    HubTile(s.backupAndRestore, "Encrypted local & cloud snapshots", Icons.Rounded.Backup, Color(0xFF7C3AED)) {
                        onChangeSubScreen(MoreSubScreen.BACKUP)
                    }
                }
                item {
                    HubTile(s.auditLogs, "${auditLogs.size} security & transaction entries", Icons.Rounded.Policy, Color(0xFF475569)) {
                        onChangeSubScreen(MoreSubScreen.AUDIT)
                    }
                }
                item {
                    HubTile(s.settings, "Pashto / Dari / English • Theme • Currency", Icons.Rounded.Settings, MaterialTheme.colorScheme.secondary) {
                        onChangeSubScreen(MoreSubScreen.SETTINGS)
                    }
                }
                item {
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { vm.logout() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("logout_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(s.logout)
                    }
                }
            }
        }
    }
}

@Composable
private fun HubTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(color.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SettingsScreen(
    vm: SmartStockViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    val prefs by vm.preferences.collectAsState()
    var storeName by remember(prefs.storeName) { mutableStateOf(prefs.storeName) }
    var rateText by remember(prefs.exchangeRateAfnPerUsdMinor) {
        mutableStateOf(MoneyMath.formatEditable(prefs.exchangeRateAfnPerUsdMinor))
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(s.settings, style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Language & RTL/LTR
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${s.language} (RTL / LTR)", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = prefs.language == lang,
                                    onClick = { vm.setLanguage(lang) },
                                    label = { Text(lang.label) },
                                    modifier = Modifier.testTag("lang_chip_${lang.code}")
                                )
                            }
                        }
                    }
                }
            }

            // Theme Mode
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.theme, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ThemeMode.LIGHT to s.lightMode,
                                ThemeMode.DARK to s.darkMode,
                                ThemeMode.SYSTEM to s.systemMode
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = prefs.themeMode == mode,
                                    onClick = { vm.setThemeMode(mode) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // Store Profile & Currency
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Store & Currency", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = storeName,
                            onValueChange = { storeName = it },
                            label = { Text("Store Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(s.defaultCurrency, style = MaterialTheme.typography.labelLarge)
                        CurrencyTogglePills(selected = prefs.defaultCurrency, onSelect = { vm.setDefaultCurrency(it) })
                        OutlinedTextField(
                            value = rateText,
                            onValueChange = { rateText = it },
                            label = { Text(s.exchangeRate) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            vm.setStoreName(storeName)
                            MoneyMath.parseToMinor(rateText)?.let { vm.setExchangeRate(it) }
                            vm.showToast("Settings saved.")
                        }) { Text(s.save) }
                    }
                }
            }

            // Single Active Device Info
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Active Registered Device", style = MaterialTheme.typography.titleMedium)
                        Text(vm.currentDeviceName(), style = MaterialTheme.typography.bodyMedium)
                        Text("ID: ${vm.currentDeviceId().take(18)}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun AuditLogsScreen(
    vm: SmartStockViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    val logs by vm.auditLogs.collectAsState()

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(s.auditLogs, style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(logs, key = { it.id }) { log ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.action, style = MaterialTheme.typography.titleSmall)
                            Text(DateFmt.dateTime(log.createdAt), style = MaterialTheme.typography.labelSmall)
                        }
                        Text("${log.entityType} • ${log.details}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
