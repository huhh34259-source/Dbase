package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ActivityLogEntity
import com.example.data.local.BahanBakuEntity
import com.example.data.local.MutasiStokEntity
import com.example.data.local.PembelianEntity
import com.example.data.local.StockOpnameEntity
import com.example.data.local.SupplierEntity
import com.example.data.model.ApprovalStatus
import com.example.data.model.MovementType
import com.example.data.model.UserRole
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.StatusCritical
import com.example.ui.theme.StatusCriticalBg
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.StatusHealthyBg
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.util.AlertIntentHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperationsScreen(
    initialTab: Int = 0,
    userRole: UserRole,
    bahanList: List<BahanBakuEntity>,
    mutasiList: List<MutasiStokEntity>,
    pendingApprovals: List<MutasiStokEntity>,
    supplierList: List<SupplierEntity>,
    pembelianList: List<PembelianEntity>,
    opnameList: List<StockOpnameEntity>,
    activityLogs: List<ActivityLogEntity>,
    onResolveApproval: (MutasiStokEntity, Boolean) -> Unit,
    onSubmitOpname: (BahanBakuEntity, Double, String) -> Unit,
    onOpenScannerForOpname: () -> Unit,
    onAddSupplier: () -> Unit,
    onEditSupplier: (SupplierEntity) -> Unit,
    onDeleteSupplier: (SupplierEntity) -> Unit,
    onAddPurchase: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val tabs = listOf("Mutasi", "Opname", "Supplier & PO", "Log")
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")) }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        val badge = if (idx == 0 && pendingApprovals.isNotEmpty()) " (${pendingApprovals.size})" else ""
                        Text("$label$badge", maxLines = 1)
                    },
                    modifier = Modifier.testTag("ops_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> MutasiAndApprovalTab(
                userRole = userRole,
                pendingApprovals = pendingApprovals,
                mutasiList = mutasiList,
                dateFmt = dateFmt,
                onResolveApproval = onResolveApproval
            )
            1 -> StockOpnameTab(
                bahanList = bahanList,
                opnameList = opnameList,
                dateFmt = dateFmt,
                onSubmitOpname = onSubmitOpname,
                onOpenScannerForOpname = onOpenScannerForOpname
            )
            2 -> SupplierAndPurchaseTab(
                userRole = userRole,
                supplierList = supplierList,
                pembelianList = pembelianList,
                dateFmt = dateFmt,
                onAddSupplier = onAddSupplier,
                onEditSupplier = onEditSupplier,
                onDeleteSupplier = onDeleteSupplier,
                onAddPurchase = onAddPurchase
            )
            3 -> ActivityLogTab(logs = activityLogs, dateFmt = dateFmt)
        }
    }
}

@Composable
private fun MutasiAndApprovalTab(
    userRole: UserRole,
    pendingApprovals: List<MutasiStokEntity>,
    mutasiList: List<MutasiStokEntity>,
    dateFmt: SimpleDateFormat,
    onResolveApproval: (MutasiStokEntity, Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (pendingApprovals.isNotEmpty()) {
            item {
                Text(
                    "Menunggu Approval Stok Keluar Besar (${pendingApprovals.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = StatusWarning
                )
            }
            items(pendingApprovals, key = { "appr_${it.id}" }) { mut ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = StatusWarningBg.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(mut.bahanNama, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Ajuan keluar: ${AlertIntentHelper.formatQty(mut.jumlah)} ${mut.satuan} oleh ${mut.actorEmail}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (mut.catatan.isNotBlank()) {
                            Text("Catatan: ${mut.catatan}", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(8.dp))
                        if (userRole == UserRole.ADMIN) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onResolveApproval(mut, true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusHealthy),
                                    modifier = Modifier.testTag("approve_btn_${mut.id}")
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Setujui")
                                }
                                OutlinedButton(
                                    onClick = { onResolveApproval(mut, false) },
                                    modifier = Modifier.testTag("reject_btn_${mut.id}")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = StatusCritical)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Tolak", color = StatusCritical)
                                }
                            }
                        } else {
                            Text(
                                "Login sebagai Admin untuk menyetujui permintaan stok keluar besar ini.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF92400E)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Riwayat Mutasi Stok (${mutasiList.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (mutasiList.isEmpty()) {
            item {
                Text(
                    "Belum ada transaksi mutasi stok masuk/keluar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(mutasiList, key = { it.id }) { m ->
                val isMasuk = m.tipe == MovementType.MASUK.name
                val badgeBg = when (m.approvalStatus) {
                    ApprovalStatus.PENDING_APPROVAL.name -> StatusWarningBg
                    ApprovalStatus.REJECTED.name -> StatusCriticalBg
                    else -> if (isMasuk) StatusHealthyBg else StatusWarningBg
                }
                val badgeFg = when (m.approvalStatus) {
                    ApprovalStatus.PENDING_APPROVAL.name -> Color(0xFF92400E)
                    ApprovalStatus.REJECTED.name -> StatusCritical
                    else -> if (isMasuk) Color(0xFF065F46) else Color(0xFF92400E)
                }

                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.bahanNama, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${m.tipe} • ${AlertIntentHelper.formatQty(m.stokSebelum)} -> ${AlertIntentHelper.formatQty(m.stokSesudah)} ${m.satuan}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "${dateFmt.format(Date(m.timestamp))} • ${m.actorEmail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                "${if (isMasuk) "+" else "-"}${AlertIntentHelper.formatQty(m.jumlah)} ${m.satuan}",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = badgeFg,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StockOpnameTab(
    bahanList: List<BahanBakuEntity>,
    opnameList: List<StockOpnameEntity>,
    dateFmt: SimpleDateFormat,
    onSubmitOpname: (BahanBakuEntity, Double, String) -> Unit,
    onOpenScannerForOpname: () -> Unit
) {
    var selectedBahan by remember(bahanList) { mutableStateOf(bahanList.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }
    var fisikText by remember { mutableStateOf("") }
    var catatan by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.FactCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Input Stock Opname", style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(onClick = onOpenScannerForOpname) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan Opname")
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    if (bahanList.isEmpty()) {
                        Text(
                            "Tambahkan data bahan baku terlebih dahulu untuk melakukan Stock Opname.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded }
                        ) {
                            OutlinedTextField(
                                value = selectedBahan?.let { "${it.nama} (${it.rak}/${it.bin})" } ?: "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Pilih Bahan Baku") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )
                            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                bahanList.forEach { item ->
                                    DropdownMenuItem(
                                        text = { Text("${item.nama} • Sistem: ${AlertIntentHelper.formatQty(item.stok)} ${item.satuan}") },
                                        onClick = {
                                            selectedBahan = item
                                            fisikText = AlertIntentHelper.formatQty(item.stok)
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        val current = selectedBahan
                        if (current != null) {
                            val fisikVal = fisikText.toDoubleOrNull()
                            val diff = if (fisikVal != null) fisikVal - current.stok else 0.0
                            Text(
                                "Stok Sistem: ${AlertIntentHelper.formatQty(current.stok)} ${current.satuan} • Lokasi: ${current.locationCode}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = fisikText,
                                onValueChange = { fisikText = it },
                                label = { Text("Stok Fisik Aktual (${current.satuan})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("opname_fisik_input")
                            )
                            if (fisikVal != null) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Selisih: ${if (diff >= 0) "+" else ""}${AlertIntentHelper.formatQty(diff)} ${current.satuan} (${AlertIntentHelper.formatRupiah(diff * current.hpp)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (diff == 0.0) StatusHealthy else AmberAccent
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = catatan,
                                onValueChange = { catatan = it },
                                label = { Text("Catatan Selisih / Kondisi") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    val v = fisikText.toDoubleOrNull() ?: return@Button
                                    onSubmitOpname(current, v, catatan)
                                    fisikText = ""
                                    catatan = ""
                                },
                                enabled = fisikText.toDoubleOrNull() != null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("opname_submit_button")
                            ) {
                                Text("Simpan & Sesuaikan Stok")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Riwayat Stock Opname (${opnameList.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(opnameList, key = { it.id }) { op ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(op.bahanNama, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Sistem: ${AlertIntentHelper.formatQty(op.stokSistem)} -> Fisik: ${AlertIntentHelper.formatQty(op.stokFisik)} ${op.satuan}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "${dateFmt.format(Date(op.timestamp))} • ${op.gudang} ${op.rakBin}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "${if (op.selisih >= 0) "+" else ""}${AlertIntentHelper.formatQty(op.selisih)} ${op.satuan}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (op.selisih == 0.0) StatusHealthy else StatusWarning,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SupplierAndPurchaseTab(
    userRole: UserRole,
    supplierList: List<SupplierEntity>,
    pembelianList: List<PembelianEntity>,
    dateFmt: SimpleDateFormat,
    onAddSupplier: () -> Unit,
    onEditSupplier: (SupplierEntity) -> Unit,
    onDeleteSupplier: (SupplierEntity) -> Unit,
    onAddPurchase: () -> Unit
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddSupplier,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_supplier_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Supplier Baru")
                }
                FilledTonalButton(
                    onClick = onAddPurchase,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_purchase_button")
                ) {
                    Icon(Icons.Rounded.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Catat Pembelian")
                }
            }
        }

        item {
            Text("Daftar Supplier (${supplierList.size})", style = MaterialTheme.typography.titleMedium)
        }

        if (supplierList.isEmpty()) {
            item {
                Text(
                    "Belum ada supplier terdaftar. Tambahkan supplier untuk melacak HPP & reorder.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(supplierList, key = { it.id }) { sup ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditSupplier(sup) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.LocalShipping, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sup.nama, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${sup.kategoriUtama.ifBlank { "Umum" }} • Lead time ${sup.leadTimeHari}h",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (sup.phoneWa.isNotBlank() || sup.email.isNotBlank()) {
                                Text(
                                    listOf(sup.phoneWa, sup.email).filter { it.isNotBlank() }.joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        if (sup.phoneWa.isNotBlank()) {
                            IconButton(onClick = {
                                AlertIntentHelper.sendWhatsApp(context, sup.phoneWa, "Halo ${sup.nama}, ")
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "WA Supplier", tint = StatusHealthy)
                            }
                        }
                        if (sup.email.isNotBlank()) {
                            IconButton(onClick = {
                                AlertIntentHelper.sendEmail(context, sup.email, "Order Bahan Baku", "Halo ${sup.nama},\n")
                            }) {
                                Icon(Icons.Rounded.Email, contentDescription = "Email Supplier")
                            }
                        }
                        if (userRole == UserRole.ADMIN) {
                            IconButton(onClick = { onDeleteSupplier(sup) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus Supplier", tint = StatusCritical)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("Riwayat Pembelian & Update HPP (${pembelianList.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(pembelianList, key = { it.id }) { po ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${po.bahanNama} (+${AlertIntentHelper.formatQty(po.qty)} ${po.satuan})", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${po.supplierNama} • ${AlertIntentHelper.formatRupiah(po.hargaPerUnit)}/${po.satuan}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "${dateFmt.format(Date(po.tanggal))} ${if (po.noReferensi.isNotBlank()) "• Ref: ${po.noReferensi}" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        AlertIntentHelper.formatRupiah(po.totalHarga),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityLogTab(logs: List<ActivityLogEntity>, dateFmt: SimpleDateFormat) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Log Aktivitas Multi-User (${logs.size})", style = MaterialTheme.typography.titleMedium)
            }
        }
        items(logs, key = { it.id }) { log ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(log.action, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            dateFmt.format(Date(log.timestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text("${log.targetName} — ${log.detail}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Oleh: ${log.actorEmail} (${log.actorRole})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
