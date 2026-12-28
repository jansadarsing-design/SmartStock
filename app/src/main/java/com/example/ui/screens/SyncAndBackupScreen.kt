package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.DateFmt
import com.example.core.LocalAppStrings
import com.example.ui.SmartStockViewModel
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DangerRedBg
import com.example.ui.theme.ProfitGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg

@Composable
fun SyncCenterScreen(
    vm: SmartStockViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    val prefs by vm.preferences.collectAsState()
    val isOnline by vm.isOnline.collectAsState()
    val isSyncing by vm.isSyncing.collectAsState()
    val queue by vm.syncQueue.collectAsState()
    val logs by vm.syncLogs.collectAsState()

    var serverUrlInput by remember(prefs.serverBaseUrl) { mutableStateOf(prefs.serverBaseUrl) }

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
            Text(s.syncCenter, style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isOnline) "Network: ${s.online}" else "Network: ${s.offline}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            StatusBadge(
                                text = "${queue.count { it.status == "PENDING" || it.status == "FAILED" }} queued",
                                containerColor = WarningAmberBg,
                                contentColor = WarningAmber
                            )
                        }
                        Text(s.manualSyncOnlyHint, style = MaterialTheme.typography.bodySmall)
                        if (prefs.lastSyncAt > 0L) {
                            Text("Last sync: ${DateFmt.dateTime(prefs.lastSyncAt)}", style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = { vm.triggerManualSync() },
                            enabled = !isSyncing,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sync_center_sync_btn"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(if (isSyncing) s.syncing else "Run Manual Sync Now", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.serverUrl, style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = serverUrlInput,
                            onValueChange = { serverUrlInput = it },
                            placeholder = { Text("https://api.yourdomain.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilledTonalButton(onClick = { vm.setServerUrl(serverUrlInput) }) {
                            Text("Save HTTPS Endpoint")
                        }
                    }
                }
            }

            item { Text("Sync Queue (${queue.size})", style = MaterialTheme.typography.titleMedium) }
            if (queue.isEmpty()) {
                item { EmptyStatePanel(title = "Queue is clear", icon = Icons.Rounded.CloudDone) }
            } else {
                items(queue.take(20), key = { it.id }) { q ->
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${q.entityType} • ${q.operation}", style = MaterialTheme.typography.titleSmall)
                                Text("v${q.version} • ${DateFmt.dateTime(q.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!q.lastError.isNullOrBlank()) {
                                    Text(q.lastError, style = MaterialTheme.typography.labelSmall, color = DangerRed)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                StatusBadge(
                                    text = q.status,
                                    containerColor = when (q.status) {
                                        "SYNCED" -> ProfitGreen.copy(alpha = 0.14f)
                                        "CONFLICT" -> DangerRedBg
                                        else -> WarningAmberBg
                                    },
                                    contentColor = when (q.status) {
                                        "SYNCED" -> ProfitGreen
                                        "CONFLICT" -> DangerRed
                                        else -> WarningAmber
                                    }
                                )
                                if (q.status == "CONFLICT") {
                                    TextButton(onClick = { vm.retryConflictKeepLocal(q.id) }) {
                                        Text("Keep Local", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Text("Sync Logs (${logs.size})", style = MaterialTheme.typography.titleMedium) }
            items(logs.take(10), key = { it.id }) { log ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.status, style = MaterialTheme.typography.titleSmall)
                            Text(DateFmt.dateTime(log.completedAt), style = MaterialTheme.typography.labelSmall)
                        }
                        Text(log.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun BackupRestoreScreen(
    vm: SmartStockViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    val prefs by vm.preferences.collectAsState()
    val cloudBackups by vm.cloudBackups.collectAsState()

    var passphrase by remember { mutableStateOf("") }
    var pendingCloudRestoreId by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) vm.exportLocalBackup(uri, passphrase)
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) vm.importLocalBackup(uri, passphrase)
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_backup_vault_1798437881543)
    } else null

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
            Text(s.backupAndRestore, style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AsyncImage(
                    model = R.drawable.img_backup_vault_1798437881543,
                    contentDescription = "Encrypted backup vault illustration",
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(18.dp))
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("AES-256-GCM Encryption Passphrase", style = MaterialTheme.typography.titleSmall)
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Backup Passphrase (min 4 chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (prefs.lastBackupAt > 0L) {
                            Text("Last backup: ${DateFmt.dateTime(prefs.lastBackupAt)}", style = MaterialTheme.typography.labelSmall, color = ProfitGreen)
                        }
                    }
                }
            }

            // Local Encrypted Backup
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(s.localBackup, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Exports all 26 tables as an AES-256 encrypted JSON snapshot with SHA-256 checksum verification.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    if (passphrase.length < 4) vm.showToast("Enter a backup passphrase (min 4 chars).")
                                    else exportLauncher.launch("smartstock_backup_${System.currentTimeMillis()}.ssb.json")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.exportBackup)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (passphrase.length < 4) vm.showToast("Enter your backup passphrase first.")
                                    else importLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.importBackup)
                            }
                        }
                    }
                }
            }

            // Cloud Backup
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(s.cloudBackup, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Separate from normal sync. Uploads complete encrypted snapshots to your configured HTTPS PHP API server.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { vm.uploadCloudBackup(passphrase) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Upload Snapshot")
                            }
                            OutlinedButton(
                                onClick = { vm.refreshCloudBackups() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Refresh List")
                            }
                        }
                    }
                }
            }

            items(cloudBackups, key = { it.backupId }) { b ->
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.fileName, style = MaterialTheme.typography.titleSmall)
                            Text("${DateFmt.dateTime(b.createdAt)} • SHA: ${b.checksumSha256.take(10)}", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(onClick = { pendingCloudRestoreId = b.backupId }) {
                            Text("Restore")
                        }
                    }
                }
            }
        }
    }

    if (pendingCloudRestoreId != null) {
        AlertDialog(
            onDismissRequest = { pendingCloudRestoreId = null },
            title = { Text("Restore Cloud Snapshot?") },
            text = { Text("Integrity will be verified via SHA-256 and decrypted using the passphrase above.") },
            confirmButton = {
                Button(onClick = {
                    vm.restoreCloudBackup(pendingCloudRestoreId!!, passphrase)
                    pendingCloudRestoreId = null
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { pendingCloudRestoreId = null }) { Text(s.cancel) } }
        )
    }
}
