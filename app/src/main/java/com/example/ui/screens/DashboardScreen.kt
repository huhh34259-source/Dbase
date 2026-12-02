package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Approval
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShoppingCartCheckout
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AppPreferences
import com.example.data.local.BahanBakuEntity
import com.example.data.model.DashboardSummary
import com.example.data.model.ReorderSuggestion
import com.example.data.model.SheetConnectionState
import com.example.ui.components.CategoryValueBarChart
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.WeeklyMovementChart
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.SlateTealPrimary
import com.example.ui.theme.StatusCritical
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusWarning
import com.example.util.AlertIntentHelper

@Composable
fun DashboardScreen(
    summary: DashboardSummary,
    bahanList: List<BahanBakuEntity>,
    preferences: AppPreferences,
    sheetState: SheetConnectionState,
    hasToken: Boolean,
    cloudSyncError: String? = null,
    onConnectGoogle: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenSchemaMapper: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onNavigateToInventoryLowStock: () -> Unit,
    onNavigateToApprovals: () -> Unit,
    onExportPdfLocal: () -> Unit,
    onExportCsvLocal: () -> Unit,
    onExportXlsxLocal: () -> Unit,
    onUploadDrive: (String) -> Unit,
    onCreatePoFromSuggestion: (ReorderSuggestion) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner + Google Sheets Connection Status
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = SlateTealPrimary)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_warehouse_hero_1796214863437),
                        contentDescription = "Ilustrasi gudang bahan baku",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp),
                        contentScale = ContentScale.Crop,
                        alpha = 0.24f
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        SlateTealPrimary.copy(alpha = 0.94f),
                                        SlateTealPrimary.copy(alpha = 0.65f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "GudangBahan Control",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (preferences.userEmail.isNotBlank()) {
                                        "${preferences.userName.ifBlank { preferences.userEmail }} • ${preferences.userRole.label}"
                                    } else {
                                        "Mode Lokal • Hubungkan Google untuk sync Sheets"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                            FilledTonalButton(
                                onClick = onOpenScanner,
                                modifier = Modifier.testTag("dashboard_scan_button")
                            ) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan")
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!hasToken) {
                                Button(
                                    onClick = onConnectGoogle,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent),
                                    modifier = Modifier.testTag("dashboard_google_login_button")
                                ) {
                                    Text("Sync Google Sheets")
                                }
                            } else {
                                Button(
                                    onClick = onSyncNow,
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberAccent),
                                    modifier = Modifier.testTag("dashboard_sync_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sinkronkan Sheets")
                                }
                            }
                            FilledTonalButton(
                                onClick = onOpenAiAssistant,
                                modifier = Modifier.testTag("dashboard_ai_assistant_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("AI Gemini")
                            }
                        }
                    }
                }
            }
        }

        // Firestore Cloud Sync Error Banner (if any)
        if (!cloudSyncError.isNullOrBlank()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        text = "Peringatan Cloud Firestore: $cloudSyncError",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // Error / Handling Banner if Sheet inaccessible or schema mismatch
        if (sheetState is SheetConnectionState.AccessDenied ||
            sheetState is SheetConnectionState.NotFound ||
            sheetState is SheetConnectionState.SchemaMismatch
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            when (sheetState) {
                                is SheetConnectionState.AccessDenied -> "Sheet Tidak Dapat Diakses (403)"
                                is SheetConnectionState.NotFound -> "Spreadsheet Tidak Ditemukan (404)"
                                is SheetConnectionState.SchemaMismatch -> "Struktur Kolom Sheet Berbeda"
                                else -> ""
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when (sheetState) {
                                is SheetConnectionState.AccessDenied -> sheetState.detail
                                is SheetConnectionState.NotFound -> sheetState.detail
                                is SheetConnectionState.SchemaMismatch ->
                                    "Header ditemukan di '${sheetState.activeTab}': ${sheetState.detectedHeaders.joinToString(", ")}. Sesuaikan mapping kolom atau buat tab standar."
                                else -> ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (sheetState is SheetConnectionState.SchemaMismatch) {
                                Button(onClick = onOpenSchemaMapper) {
                                    Text("Buka Pemetaan Kolom")
                                }
                            } else {
                                Button(onClick = onConnectGoogle) {
                                    Text("Ganti Akun / Izin")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2x2 KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Total Nilai HPP",
                        value = AlertIntentHelper.formatRupiah(summary.totalInventoryValue),
                        subtitle = "${summary.totalSku} SKU aktif",
                        icon = Icons.Rounded.Inventory2,
                        accentColor = SlateTealPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Stok Menipis",
                        value = "${summary.lowStockCount}",
                        subtitle = if (summary.lowStockCount > 0) "Perlu reorder" else "Stok aman",
                        icon = Icons.Rounded.WarningAmber,
                        accentColor = if (summary.lowStockCount > 0) StatusWarning else StatusHealthy,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToInventoryLowStock
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Expired / Segera",
                        value = "${summary.expiredCount + summary.expiringSoonCount}",
                        subtitle = "${summary.expiredCount} lewat • ${summary.expiringSoonCount} <=14h",
                        icon = Icons.Rounded.NotificationsActive,
                        accentColor = if (summary.expiredCount > 0) StatusCritical else StatusInfo,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToInventoryLowStock
                    )
                    KpiMetricCard(
                        title = "Approval & Sync",
                        value = "${summary.pendingApprovalCount}",
                        subtitle = "${summary.pendingSyncCount} antre sync offline",
                        icon = Icons.Rounded.Approval,
                        accentColor = AmberAccent,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToApprovals
                    )
                }
            }
        }

        // Instant Export + Google Drive Actions
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Ekspor Laporan Instan & Drive", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Unduh PDF/CSV/XLSX langsung ke perangkat atau unggah otomatis ke Google Drive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onExportPdfLocal,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF")
                        }
                        FilledTonalButton(
                            onClick = onExportCsvLocal,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_csv_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("CSV")
                        }
                        FilledTonalButton(
                            onClick = onExportXlsxLocal,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_xlsx_button")
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("XLSX")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onUploadDrive("PDF") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF ke Drive")
                        }
                        OutlinedButton(
                            onClick = { onUploadDrive("XLSX") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("XLSX ke Drive")
                        }
                    }
                }
            }
        }

        // Category Value Chart
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Distribusi Nilai Inventaris per Kategori", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    CategoryValueBarChart(entries = summary.categoryBreakdown)
                }
            }
        }

        // 7-Day Stock Movement Chart
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Pergerakan Stok 7 Hari Terakhir", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    WeeklyMovementChart(days = summary.dailyMovements)
                }
            }
        }

        // WA / Email Alert Broadcast Card
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Notifikasi Peringatan Stok & Expired", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Kirim ringkasan stok menipis & kadaluarsa langsung ke WhatsApp atau Email manajer gudang.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val msg = AlertIntentHelper.buildLowStockAndExpiryMessage(bahanList)
                                AlertIntentHelper.sendWhatsApp(context, preferences.managerWaNumber, msg)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim WA")
                        }
                        OutlinedButton(
                            onClick = {
                                val msg = AlertIntentHelper.buildLowStockAndExpiryMessage(bahanList)
                                AlertIntentHelper.sendEmail(
                                    context,
                                    preferences.managerEmail,
                                    "Peringatan Stok & Kadaluarsa GudangBahan",
                                    msg
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Email")
                        }
                    }
                }
            }
        }

        // Reorder Suggestions
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ShoppingCartCheckout, contentDescription = null, tint = AmberAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("Saran Reorder Otomatis", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (summary.reorderSuggestions.isEmpty()) {
                        Text(
                            "Semua stok bahan berada di atas batas minimum. Belum ada kebutuhan reorder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        summary.reorderSuggestions.take(6).forEach { sug ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sug.nama, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Sisa ${AlertIntentHelper.formatQty(sug.currentStock)} / Min ${AlertIntentHelper.formatQty(sug.minStock)} ${sug.satuan}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (sug.urgencyLevel == 2) StatusCritical else StatusWarning
                                        )
                                        Text(
                                            "Saran pesan: ${AlertIntentHelper.formatQty(sug.recommendedQty)} ${sug.satuan} (${AlertIntentHelper.formatRupiah(sug.estimatedCost)}) • ${sug.supplierName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        FilledTonalButton(
                                            onClick = {
                                                AlertIntentHelper.sendWhatsApp(
                                                    context,
                                                    sug.supplierPhone,
                                                    AlertIntentHelper.buildReorderMessage(sug)
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("WA", style = MaterialTheme.typography.labelSmall)
                                        }
                                        FilledTonalButton(
                                            onClick = { onCreatePoFromSuggestion(sug) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.Rounded.AddShoppingCart, contentDescription = "Catat Pembelian", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
