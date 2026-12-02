package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.local.UserMemberEntity
import com.example.data.model.SheetConnectionState
import com.example.data.model.UserRole
import com.example.ui.theme.StatusCritical
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    sheetState: SheetConnectionState,
    hasToken: Boolean,
    userMembers: List<UserMemberEntity>,
    onConnectGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onSaveSheetConfig: (urlOrId: String, tab: String) -> Unit,
    onSyncNow: () -> Unit,
    onInitStandardTabs: () -> Unit,
    onOpenColumnMapper: () -> Unit,
    onSaveSyncPrefs: (autoSync: Boolean, autoBackup: Boolean) -> Unit,
    onBackupDriveNow: () -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onAddTeamMember: (email: String, name: String, role: UserRole, gudang: String) -> Unit,
    onRemoveTeamMember: (email: String) -> Unit,
    onSaveThresholds: (qty: Double, value: Double, wa: String, email: String) -> Unit,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit,
    onExportXlsx: () -> Unit,
    onUploadDrive: (String) -> Unit,
    onToggleDarkMode: (Boolean?) -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")) }
    var sheetInput by remember(preferences.spreadsheetId) { mutableStateOf(preferences.spreadsheetId) }
    var tabInput by remember(preferences.activeSheetTab) { mutableStateOf(preferences.activeSheetTab) }

    var newMemberEmail by remember { mutableStateOf("") }
    var newMemberName by remember { mutableStateOf("") }
    var newMemberRole by remember { mutableStateOf(UserRole.STAFF) }

    var qtyThreshold by remember(preferences.largeOutThresholdQty) {
        mutableStateOf(preferences.largeOutThresholdQty.toLong().toString())
    }
    var valThreshold by remember(preferences.largeOutThresholdValue) {
        mutableStateOf(preferences.largeOutThresholdValue.toLong().toString())
    }
    var managerWa by remember(preferences.managerWaNumber) { mutableStateOf(preferences.managerWaNumber) }
    var managerEmail by remember(preferences.managerEmail) { mutableStateOf(preferences.managerEmail) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Google Account & OAuth Permissions
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Akun Google & Izin Sheets/Drive", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (preferences.userEmail.isNotBlank()) {
                            "Masuk sebagai: ${preferences.userName} (${preferences.userEmail})\nStatus API: ${if (hasToken) "Terotorisasi (Sheets & Drive)" else "Perlu refresh otorisasi"}"
                        } else {
                            "Belum terhubung ke akun Google. Masuk untuk membaca & menulis ke Google Sheets dan Drive."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onConnectGoogle,
                            modifier = Modifier.testTag("settings_google_connect_button")
                        ) {
                            Text(if (hasToken) "Otorisasi Ulang" else "Login & Izin Google")
                        }
                        if (preferences.userEmail.isNotBlank() || hasToken) {
                            OutlinedButton(onClick = onSignOutGoogle) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Keluar")
                            }
                        }
                    }
                }
            }
        }

        // 2. Google Sheets Database Config & Schema Handling
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.TableView, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Database Utama Google Sheets", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Status: " + when (sheetState) {
                            is SheetConnectionState.Connected -> "Terhubung ke '${sheetState.spreadsheetTitle}' (${sheetState.rowCount} baris)"
                            is SheetConnectionState.AccessDenied -> "Akses Ditolak (403) — cek izin Editor"
                            is SheetConnectionState.NotFound -> "Spreadsheet Tidak Ditemukan (404)"
                            is SheetConnectionState.SchemaMismatch -> "Struktur Kolom Berbeda (${sheetState.detectedHeaders.size} kolom)"
                            is SheetConnectionState.OfflineCached -> "Offline (${sheetState.pendingCount} antrean lokal)"
                            is SheetConnectionState.Syncing -> "Menyinkronkan..."
                            else -> "Siap dihubungkan"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = sheetInput,
                        onValueChange = { sheetInput = it },
                        label = { Text("URL atau Spreadsheet ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tabInput,
                        onValueChange = { tabInput = it },
                        label = { Text("Nama Tab Sheet Utama") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSaveSheetConfig(sheetInput, tabInput) }) {
                            Text("Simpan & Hubungkan")
                        }
                        FilledTonalButton(onClick = onSyncNow) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sync")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenColumnMapper, modifier = Modifier.weight(1f)) {
                            Text("Pemetaan Kolom")
                        }
                        OutlinedButton(onClick = onInitStandardTabs, modifier = Modifier.weight(1f)) {
                            Text("Buat Tab Standar")
                        }
                    }
                }
            }
        }

        // 3. Auto-Sync & Backup Otomatis ke Drive
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("Mode Offline & Backup Google Drive", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Sync saat Online", style = MaterialTheme.typography.bodyMedium)
                            Text("Antrean offline otomatis terkirim saat internet kembali.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = preferences.autoSyncEnabled,
                            onCheckedChange = { onSaveSyncPrefs(it, preferences.autoBackupDriveEnabled) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Backup Otomatis ke Drive", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (preferences.lastBackupTimestamp > 0L)
                                    "Terakhir: ${dateFmt.format(Date(preferences.lastBackupTimestamp))}"
                                else "Belum pernah backup ke Drive",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.autoBackupDriveEnabled,
                            onCheckedChange = { onSaveSyncPrefs(preferences.autoSyncEnabled, it) }
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onBackupDriveNow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("backup_drive_now_button")
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup Penuh (XLSX) ke Google Drive Sekarang")
                    }
                }
            }
        }

        // 4. Multi-User Admin / Staff Role & Team
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Peran Pengguna & Tim (Admin / Staff)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UserRole.entries.forEach { r ->
                            FilterChip(
                                selected = preferences.userRole == r,
                                onClick = { onSwitchRole(r) },
                                label = { Text("Mode ${r.label}") },
                                modifier = Modifier.testTag("role_chip_${r.name}")
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Admin dapat menyetujui stok keluar besar, menghapus item, dan mengatur tim. Staff dapat menginput stok, opname, dan mengajukan stok keluar.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (preferences.userRole == UserRole.ADMIN) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newMemberEmail,
                            onValueChange = { newMemberEmail = it },
                            label = { Text("Email Google Anggota") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newMemberName,
                                onValueChange = { newMemberName = it },
                                label = { Text("Nama") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = newMemberRole == UserRole.ADMIN,
                                onClick = {
                                    newMemberRole = if (newMemberRole == UserRole.ADMIN) UserRole.STAFF else UserRole.ADMIN
                                },
                                label = { Text(newMemberRole.label) }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = {
                                if (newMemberEmail.isNotBlank()) {
                                    onAddTeamMember(newMemberEmail, newMemberName, newMemberRole, "Semua Gudang")
                                    newMemberEmail = ""
                                    newMemberName = ""
                                }
                            },
                            enabled = newMemberEmail.isNotBlank()
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tambah / Ubah Anggota")
                        }
                    }
                }
            }
        }

        items(userMembers, key = { it.email }) { member ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(member.displayName, style = MaterialTheme.typography.titleSmall)
                        Text("${member.email} • ${member.role}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (preferences.userRole == UserRole.ADMIN) {
                        IconButton(onClick = { onRemoveTeamMember(member.email) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus Anggota", tint = StatusCritical)
                        }
                    }
                }
            }
        }

        // 5. Approval Thresholds & Notification Contacts
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Batas Approval Stok Keluar & Kontak Alert", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyThreshold,
                            onValueChange = { qtyThreshold = it },
                            label = { Text("Batas Qty Besar") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = valThreshold,
                            onValueChange = { valThreshold = it },
                            label = { Text("Batas Nilai (Rp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = managerWa,
                        onValueChange = { managerWa = it },
                        label = { Text("Nomor WhatsApp Manajer (cth: 0812...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = managerEmail,
                        onValueChange = { managerEmail = it },
                        label = { Text("Email Notifikasi Manajer") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = {
                        onSaveThresholds(
                            qtyThreshold.toDoubleOrNull() ?: 50.0,
                            valThreshold.toDoubleOrNull() ?: 5_000_000.0,
                            managerWa,
                            managerEmail
                        )
                    }) {
                        Text("Simpan Pengaturan Alert")
                    }
                }
            }
        }

        // 6. Export Center & Theme
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Ekspor & Tampilan Aplikasi", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onExportPdf, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF")
                        }
                        FilledTonalButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
                            Text("CSV")
                        }
                        FilledTonalButton(onClick = onExportXlsx, modifier = Modifier.weight(1f)) {
                            Text("XLSX")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onUploadDrive("PDF") }, modifier = Modifier.weight(1f)) {
                            Text("Upload PDF Drive")
                        }
                        OutlinedButton(onClick = { onUploadDrive("XLSX") }, modifier = Modifier.weight(1f)) {
                            Text("Upload XLSX Drive")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preferences.darkModeOverride == null,
                            onClick = { onToggleDarkMode(null) },
                            label = { Text("Tema Sistem") }
                        )
                        FilterChip(
                            selected = preferences.darkModeOverride == false,
                            onClick = { onToggleDarkMode(false) },
                            label = { Text("Terang") }
                        )
                        FilterChip(
                            selected = preferences.darkModeOverride == true,
                            onClick = { onToggleDarkMode(true) },
                            label = { Text("Gelap") }
                        )
                    }
                }
            }
        }
    }
}
