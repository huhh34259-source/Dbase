package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Warehouse
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BahanBakuEntity
import com.example.data.model.ExpiryHealth
import com.example.data.model.MovementType
import com.example.ui.theme.StatusCritical
import com.example.ui.theme.StatusCriticalBg
import com.example.ui.theme.StatusHealthy
import com.example.ui.theme.StatusHealthyBg
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.util.AlertIntentHelper

@Composable
fun RackMapScreen(
    items: List<BahanBakuEntity>,
    onAddInLocation: (gudang: String, rak: String, bin: String) -> Unit,
    onQuickMovement: (BahanBakuEntity, MovementType) -> Unit,
    onEditItem: (BahanBakuEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val warehouses = remember(items) {
        val base = listOf("Gudang Utama", "Gudang Dingin", "Gudang Kering")
        (items.map { it.gudang.ifBlank { "Gudang Utama" } } + base).distinct()
    }
    var selectedWarehouse by remember(warehouses) { mutableStateOf(warehouses.first()) }
    val warehouseItems = remember(items, selectedWarehouse) {
        items.filter { it.gudang.equals(selectedWarehouse, ignoreCase = true) }
    }

    val racks = remember(warehouseItems) {
        val defaults = listOf("R-01", "R-02", "R-03", "R-04")
        (warehouseItems.map { it.rak.ifBlank { "R-01" } } + defaults).distinct().sorted()
    }
    val bins = remember(warehouseItems) {
        val defaults = listOf("B-1", "B-2", "B-3", "B-4")
        (warehouseItems.map { it.bin.ifBlank { "B-1" } } + defaults).distinct().sorted()
    }

    var selectedRack by remember(racks) { mutableStateOf(racks.first()) }
    var selectedBin by remember(bins) { mutableStateOf(bins.first()) }

    val selectedCellItems = remember(warehouseItems, selectedRack, selectedBin) {
        warehouseItems.filter {
            it.rak.equals(selectedRack, ignoreCase = true) &&
                it.bin.equals(selectedBin, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warehouse, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Peta Rak Visual Multi-Gudang", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Ketuk sel Rak/Bin untuk melihat isi & kelola stok langsung.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Warehouse Selector
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                warehouses.forEach { wh ->
                    val count = items.count { it.gudang.equals(wh, ignoreCase = true) }
                    FilterChip(
                        selected = selectedWarehouse == wh,
                        onClick = { selectedWarehouse = wh },
                        label = { Text("$wh ($count)") }
                    )
                }
            }
        }

        // Color Legend
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MapLegendChip(StatusHealthy, "Aman")
                MapLegendChip(StatusWarning, "Menipis / Hampir Exp")
                MapLegendChip(StatusCritical, "Expired")
                MapLegendChip(MaterialTheme.colorScheme.outline, "Kosong")
            }
        }

        // Visual Rack-Bin Matrix
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Denah $selectedWarehouse", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(10.dp))

                    // Column headers (Bins)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(modifier = Modifier.width(52.dp))
                        bins.forEach { bin ->
                            Text(
                                text = bin,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))

                    racks.forEach { rack ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = rack,
                                modifier = Modifier.width(52.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            bins.forEach { bin ->
                                val cellItems = warehouseItems.filter {
                                    it.rak.equals(rack, ignoreCase = true) &&
                                        it.bin.equals(bin, ignoreCase = true)
                                }
                                val hasExpired = cellItems.any { it.expiryHealth() == ExpiryHealth.EXPIRED }
                                val hasWarning = cellItems.any {
                                    it.isLowStock || it.expiryHealth() == ExpiryHealth.EXPIRING_SOON
                                }
                                val isSelected = selectedRack == rack && selectedBin == bin

                                val (bg, fg) = when {
                                    cellItems.isEmpty() -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f) to MaterialTheme.colorScheme.onSurfaceVariant
                                    hasExpired -> StatusCriticalBg to StatusCritical
                                    hasWarning -> StatusWarningBg to Color(0xFF92400E)
                                    else -> StatusHealthyBg to Color(0xFF065F46)
                                }

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedRack = rack
                                            selectedBin = bin
                                        }
                                        .testTag("rack_cell_${rack}_${bin}"),
                                    color = bg,
                                    shape = RoundedCornerShape(10.dp),
                                    border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
                                ) {
                                    Column(
                                        modifier = Modifier.padding(4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = if (cellItems.isEmpty()) "-" else "${cellItems.size} item",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (cellItems.isNotEmpty()) {
                                            Text(
                                                text = cellItems.first().nama,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = fg,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected Bin Inspector
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Isi Slot $selectedWarehouse • $selectedRack / $selectedBin",
                    style = MaterialTheme.typography.titleMedium
                )
                Button(
                    onClick = { onAddInLocation(selectedWarehouse, selectedRack, selectedBin) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("add_in_bin_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah Di Sini")
                }
            }
        }

        if (selectedCellItems.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        "Slot $selectedRack / $selectedBin masih kosong.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(selectedCellItems, key = { it.id }) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditItem(item) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.nama, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Stok: ${AlertIntentHelper.formatQty(item.stok)} ${item.satuan} • HPP ${AlertIntentHelper.formatRupiah(item.hpp)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.isLowStock) StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { onQuickMovement(item, MovementType.MASUK) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("+Masuk", style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { onQuickMovement(item, MovementType.KELUAR) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("-Keluar", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapLegendChip(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}
