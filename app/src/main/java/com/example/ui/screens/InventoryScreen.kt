package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.BahanBakuEntity
import com.example.data.model.ExpiryHealth
import com.example.data.model.MovementType
import com.example.data.model.SyncStatus
import com.example.data.model.UserRole
import com.example.ui.InventoryFilterState
import com.example.ui.InventorySortOption
import com.example.ui.InventoryStatusFilter
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.SlateTealPrimary
import com.example.ui.theme.StatusCritical
import com.example.ui.theme.StatusCriticalBg
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.StatusHealthyBg
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.util.AlertIntentHelper

@Composable
fun InventoryScreen(
    allItems: List<BahanBakuEntity>,
    filteredItems: List<BahanBakuEntity>,
    filterState: InventoryFilterState,
    userRole: UserRole,
    onUpdateFilter: ((InventoryFilterState) -> InventoryFilterState) -> Unit,
    onOpenScanner: () -> Unit,
    onAddNew: () -> Unit,
    onEditItem: (BahanBakuEntity) -> Unit,
    onDeleteItem: (BahanBakuEntity) -> Unit,
    onQuickMovement: (BahanBakuEntity, MovementType) -> Unit,
    modifier: Modifier = Modifier
) {
    val categories = remember(allItems) {
        listOf("Semua") + allItems.map { it.kategori.ifBlank { "Umum" } }.distinct().sorted()
    }
    val warehouses = remember(allItems) {
        listOf("Semua") + allItems.map { it.gudang.ifBlank { "Gudang Utama" } }.distinct().sorted()
    }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddNew,
                containerColor = AmberAccent,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_bahan_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Tambah Bahan Baku")
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = inner.calculateBottomPadding())
        ) {
            // Search + Scan + Sort Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = filterState.query,
                    onValueChange = { q -> onUpdateFilter { it.copy(query = q) } },
                    placeholder = { Text("Cari nama, SKU, barcode, rak...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inventory_search_input")
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onOpenScanner,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .testTag("inventory_scan_button")
                ) {
                    Icon(
                        Icons.Rounded.QrCodeScanner,
                        contentDescription = "Scan Barcode",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(Icons.Rounded.Sort, contentDescription = "Urutkan")
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        InventorySortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.label) },
                                onClick = {
                                    onUpdateFilter { it.copy(sortOption = opt) }
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // Status Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InventoryStatusFilter.entries.forEach { status ->
                    FilterChip(
                        selected = filterState.statusFilter == status,
                        onClick = { onUpdateFilter { it.copy(statusFilter = status) } },
                        label = { Text(status.label) }
                    )
                }
            }

            // Category & Warehouse Filter Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                warehouses.forEach { wh ->
                    FilterChip(
                        selected = filterState.selectedWarehouse == wh,
                        onClick = { onUpdateFilter { it.copy(selectedWarehouse = wh) } },
                        label = { Text(if (wh == "Semua") "Gudang: Semua" else wh) }
                    )
                }
                categories.drop(1).forEach { cat ->
                    FilterChip(
                        selected = filterState.selectedCategory == cat,
                        onClick = {
                            onUpdateFilter {
                                it.copy(selectedCategory = if (it.selectedCategory == cat) "Semua" else cat)
                            }
                        },
                        label = { Text(cat) }
                    )
                }
            }

            // Inventory Count Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Menampilkan ${filteredItems.size} dari ${allItems.size} bahan",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Urut: ${filterState.sortOption.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (filteredItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Rounded.Inventory2,
                            contentDescription = null,
                            modifier = Modifier.size(54.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (allItems.isEmpty()) "Belum ada data bahan baku" else "Tidak ada hasil yang cocok",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (allItems.isEmpty()) "Tekan tombol + untuk menambah bahan atau sinkronkan dari Google Sheets."
                            else "Ubah kata kunci pencarian atau filter kategori/lokasi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        BahanInventoryCard(
                            item = item,
                            canDelete = userRole == UserRole.ADMIN,
                            onEdit = { onEditItem(item) },
                            onDelete = { onDeleteItem(item) },
                            onStockIn = { onQuickMovement(item, MovementType.MASUK) },
                            onStockOut = { onQuickMovement(item, MovementType.KELUAR) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BahanInventoryCard(
    item: BahanBakuEntity,
    canDelete: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStockIn: () -> Unit,
    onStockOut: () -> Unit
) {
    val expHealth = item.expiryHealth()
    val daysExp = item.daysUntilExpiry()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("bahan_card_${item.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                if (item.fotoUri.isNotBlank()) {
                    AsyncImage(
                        model = item.fotoUri,
                        contentDescription = "Foto ${item.nama}",
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            item.nama.take(2).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            item.nama,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (item.syncStatus != SyncStatus.SYNCED.name) {
                            Surface(
                                color = StatusWarningBg,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    "Antre Sync",
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF92400E)
                                )
                            }
                        }
                    }

                    Text(
                        "${item.kategori} • SKU: ${item.id}" +
                            if (item.barcode.isNotBlank()) " • BC: ${item.barcode}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.LocationOn,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = SlateTealPrimary
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            item.locationCode,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Stock, HPP, Expiry Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = if (item.isLowStock) StatusWarningBg else StatusHealthyBg,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            "${AlertIntentHelper.formatQty(item.stok)} ${item.satuan}" +
                                if (item.isLowStock) " (Min ${AlertIntentHelper.formatQty(item.stokMinimum)})" else "",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (item.isLowStock) Color(0xFF92400E) else Color(0xFF065F46),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (expHealth != ExpiryHealth.NO_EXPIRY) {
                        val (bg, fg, label) = when (expHealth) {
                            ExpiryHealth.EXPIRED -> Triple(StatusCriticalBg, StatusCritical, "EXPIRED")
                            ExpiryHealth.EXPIRING_SOON -> Triple(StatusWarningBg, StatusWarning, "Exp ${daysExp ?: 0}h lagi")
                            else -> Triple(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, "Exp ${item.tanggalKadaluarsa}")
                        }
                        Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                label,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = fg,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Text(
                    "${AlertIntentHelper.formatRupiah(item.hpp)}/${item.satuan}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(10.dp))

            // Quick Actions Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onStockIn)
                        .testTag("btn_stock_in_${item.id}"),
                    color = StatusHealthy.copy(alpha = 0.12f)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = StatusHealthy, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Masuk", style = MaterialTheme.typography.labelLarge, color = StatusHealthy)
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onStockOut)
                        .testTag("btn_stock_out_${item.id}"),
                    color = AmberAccent.copy(alpha = 0.14f)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Keluar", style = MaterialTheme.typography.labelLarge, color = AmberAccent)
                    }
                }

                IconButton(onClick = onEdit, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Bahan", tint = MaterialTheme.colorScheme.primary)
                }

                if (canDelete) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus Bahan", tint = StatusCritical)
                    }
                }
            }
        }
    }
}
