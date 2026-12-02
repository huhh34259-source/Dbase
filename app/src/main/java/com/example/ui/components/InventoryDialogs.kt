package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AppPreferences
import com.example.data.local.BahanBakuEntity
import com.example.data.local.SupplierEntity
import com.example.data.model.ColumnMapping
import com.example.data.model.MovementType
import com.example.data.model.SheetConnectionState
import com.example.data.model.UserRole
import com.example.data.remote.AiExtractedMaterial
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.util.AlertIntentHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BahanFormDialog(
    initialItem: BahanBakuEntity?,
    prefilledBarcode: String = "",
    prefilledLocation: Triple<String, String, String>? = null,
    suppliers: List<SupplierEntity>,
    onScanBarcodeClick: () -> Unit,
    onImportPhoto: suspend (Uri) -> String,
    onExtractPhotoWithAi: (suspend (Uri) -> Result<AiExtractedMaterial>)? = null,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        barcode: String,
        nama: String,
        kategori: String,
        stok: Double,
        stokMin: Double,
        satuan: String,
        gudang: String,
        rak: String,
        bin: String,
        hpp: Double,
        supplier: String,
        kadaluarsa: String,
        fotoUri: String
    ) -> Unit
) {
    val scope = rememberCoroutineScope()
    var barcode by remember(prefilledBarcode, initialItem) {
        mutableStateOf(prefilledBarcode.ifBlank { initialItem?.barcode ?: "" })
    }
    var nama by remember(initialItem) { mutableStateOf(initialItem?.nama ?: "") }
    var kategori by remember(initialItem) { mutableStateOf(initialItem?.kategori ?: "Bahan Kering") }
    var stok by remember(initialItem) {
        mutableStateOf(initialItem?.let { AlertIntentHelper.formatQty(it.stok) } ?: "0")
    }
    var stokMin by remember(initialItem) {
        mutableStateOf(initialItem?.let { AlertIntentHelper.formatQty(it.stokMinimum) } ?: "10")
    }
    var satuan by remember(initialItem) { mutableStateOf(initialItem?.satuan ?: "kg") }
    var gudang by remember(initialItem, prefilledLocation) {
        mutableStateOf(prefilledLocation?.first ?: initialItem?.gudang ?: "Gudang Utama")
    }
    var rak by remember(initialItem, prefilledLocation) {
        mutableStateOf(prefilledLocation?.second ?: initialItem?.rak ?: "R-01")
    }
    var bin by remember(initialItem, prefilledLocation) {
        mutableStateOf(prefilledLocation?.third ?: initialItem?.bin ?: "B-1")
    }
    var hpp by remember(initialItem) {
        mutableStateOf(initialItem?.hpp?.toLong()?.toString() ?: "0")
    }
    var supplier by remember(initialItem) { mutableStateOf(initialItem?.supplierName ?: "") }
    var kadaluarsa by remember(initialItem) { mutableStateOf(initialItem?.tanggalKadaluarsa ?: "") }
    var fotoUri by remember(initialItem) { mutableStateOf(initialItem?.fotoUri ?: "") }
    var lastPickedUri by remember { mutableStateOf<Uri?>(null) }
    var isExtractingAi by remember { mutableStateOf(false) }
    var aiStatusNote by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            lastPickedUri = uri
            scope.launch {
                fotoUri = onImportPhoto(uri)
            }
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = dateState.selectedDateMillis
                    if (millis != null) {
                        kadaluarsa = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
                    }
                    showDatePicker = false
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialItem == null) "Tambah Bahan Baku" else "Edit Bahan Baku")
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Photo Picker + Gemini AI Extraction Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (fotoUri.isNotBlank()) {
                        AsyncImage(
                            model = fotoUri,
                            contentDescription = "Foto Bahan",
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("pick_photo_button")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (fotoUri.isBlank()) "Pilih Foto" else "Ganti Foto")
                    }
                    val activeUri = lastPickedUri ?: fotoUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    if (onExtractPhotoWithAi != null && activeUri != null) {
                        OutlinedButton(
                            onClick = {
                                isExtractingAi = true
                                aiStatusNote = null
                                scope.launch {
                                    val res = onExtractPhotoWithAi(activeUri)
                                    isExtractingAi = false
                                    res.onSuccess { extracted ->
                                        if (extracted.nama.isNotBlank()) nama = extracted.nama
                                        if (extracted.kategori.isNotBlank()) kategori = extracted.kategori
                                        if (extracted.satuan.isNotBlank()) satuan = extracted.satuan
                                        if (extracted.stokPerkiraan > 0.0) {
                                            stok = AlertIntentHelper.formatQty(extracted.stokPerkiraan)
                                        }
                                        if (extracted.supplierName.isNotBlank()) supplier = extracted.supplierName
                                        if (extracted.tanggalKadaluarsa.isNotBlank()) kadaluarsa = extracted.tanggalKadaluarsa
                                        aiStatusNote = "Data bahan berhasil diisi otomatis oleh Gemini AI."
                                    }.onFailure { err ->
                                        aiStatusNote = "AI gagal membaca foto: ${err.localizedMessage ?: "Coba foto lebih jelas"}"
                                    }
                                }
                            },
                            enabled = !isExtractingAi,
                            modifier = Modifier.testTag("ai_extract_photo_button")
                        ) {
                            if (isExtractingAi) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("Isi AI")
                        }
                    }
                }
                if (!aiStatusNote.isNullOrBlank()) {
                    Text(
                        aiStatusNote.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                OutlinedTextField(
                    value = nama,
                    onValueChange = { nama = it },
                    label = { Text("Nama Bahan Baku *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("form_nama_input")
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text("Barcode / QR") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("form_barcode_input")
                    )
                    IconButton(onClick = onScanBarcodeClick) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan Barcode")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = kategori,
                        onValueChange = { kategori = it },
                        label = { Text("Kategori") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = satuan,
                        onValueChange = { satuan = it },
                        label = { Text("Satuan (kg/pcs)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.75f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stok,
                        onValueChange = { stok = it },
                        label = { Text("Stok Awal") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("form_stok_input")
                    )
                    OutlinedTextField(
                        value = stokMin,
                        onValueChange = { stokMin = it },
                        label = { Text("Stok Min") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = gudang,
                    onValueChange = { gudang = it },
                    label = { Text("Lokasi Gudang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rak,
                        onValueChange = { rak = it },
                        label = { Text("Rak (cth: R-01)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = bin,
                        onValueChange = { bin = it },
                        label = { Text("Bin (cth: B-1)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hpp,
                        onValueChange = { hpp = it },
                        label = { Text("HPP / Satuan (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = kadaluarsa,
                        onValueChange = { kadaluarsa = it },
                        label = { Text("Kadaluarsa") },
                        placeholder = { Text("yyyy-MM-dd") },
                        trailingIcon = {
                            IconButton(onClick = { showDatePicker = true }) {
                                Icon(Icons.Rounded.CalendarMonth, contentDescription = "Pilih Tanggal")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                }

                var supExpanded by remember { mutableStateOf(false) }
                if (suppliers.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = supExpanded,
                        onExpandedChange = { supExpanded = !supExpanded }
                    ) {
                        OutlinedTextField(
                            value = supplier,
                            onValueChange = { supplier = it },
                            label = { Text("Supplier Utama") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(supExpanded) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = supExpanded, onDismissRequest = { supExpanded = false }) {
                            suppliers.forEach { sup ->
                                DropdownMenuItem(
                                    text = { Text(sup.nama) },
                                    onClick = {
                                        supplier = sup.nama
                                        supExpanded = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = supplier,
                        onValueChange = { supplier = it },
                        label = { Text("Supplier Utama") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initialItem?.id,
                        barcode,
                        nama,
                        kategori,
                        stok.toDoubleOrNull() ?: 0.0,
                        stokMin.toDoubleOrNull() ?: 5.0,
                        satuan,
                        gudang,
                        rak,
                        bin,
                        hpp.toDoubleOrNull() ?: 0.0,
                        supplier,
                        kadaluarsa,
                        fotoUri
                    )
                },
                enabled = nama.isNotBlank(),
                modifier = Modifier.testTag("form_save_bahan_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun StockMovementDialog(
    bahan: BahanBakuEntity,
    type: MovementType,
    preferences: AppPreferences,
    onDismiss: () -> Unit,
    onConfirm: (qty: Double, note: String) -> Unit
) {
    var qtyText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val qtyVal = qtyText.toDoubleOrNull() ?: 0.0
    val isLargeOut = type == MovementType.KELUAR && (
        qtyVal >= preferences.largeOutThresholdQty || (qtyVal * bahan.hpp) >= preferences.largeOutThresholdValue
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${type.label}: ${bahan.nama}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Stok saat ini: ${AlertIntentHelper.formatQty(bahan.stok)} ${bahan.satuan} (${bahan.locationCode})",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Jumlah (${bahan.satuan})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("movement_qty_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Catatan / No. Produksi / SPK") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isLargeOut && preferences.userRole == UserRole.STAFF) {
                    Surface(color = StatusWarningBg, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            "Jumlah melebihi batas stok keluar besar. Transaksi akan masuk antrean Approval Admin sebelum stok dipotong.",
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusWarning
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (qtyVal > 0.0) onConfirm(qtyVal, note) },
                enabled = qtyVal > 0.0,
                modifier = Modifier.testTag("movement_confirm_button")
            ) {
                Text("Catat ${type.label}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun SupplierFormDialog(
    initial: SupplierEntity?,
    onDismiss: () -> Unit,
    onSave: (id: String?, nama: String, kat: String, wa: String, email: String, alamat: String, lead: Int, cat: String) -> Unit
) {
    var nama by remember(initial) { mutableStateOf(initial?.nama ?: "") }
    var kat by remember(initial) { mutableStateOf(initial?.kategoriUtama ?: "") }
    var wa by remember(initial) { mutableStateOf(initial?.phoneWa ?: "") }
    var email by remember(initial) { mutableStateOf(initial?.email ?: "") }
    var alamat by remember(initial) { mutableStateOf(initial?.alamat ?: "") }
    var lead by remember(initial) { mutableStateOf((initial?.leadTimeHari ?: 3).toString()) }
    var cat by remember(initial) { mutableStateOf(initial?.catatan ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Tambah Supplier" else "Edit Supplier") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = nama, onValueChange = { nama = it }, label = { Text("Nama Supplier *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = kat, onValueChange = { kat = it }, label = { Text("Kategori Produk") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = wa, onValueChange = { wa = it }, label = { Text("No WhatsApp") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = alamat, onValueChange = { alamat = it }, label = { Text("Alamat") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = lead,
                    onValueChange = { lead = it },
                    label = { Text("Lead Time Pengiriman (hari)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = cat, onValueChange = { cat = it }, label = { Text("Catatan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(initial?.id, nama, kat, wa, email, alamat, lead.toIntOrNull() ?: 3, cat) },
                enabled = nama.isNotBlank()
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseFormDialog(
    suppliers: List<SupplierEntity>,
    bahanList: List<BahanBakuEntity>,
    preselectedBahanId: String? = null,
    preselectedQty: Double? = null,
    onDismiss: () -> Unit,
    onSave: (SupplierEntity, BahanBakuEntity, qty: Double, totalHarga: Double, ref: String) -> Unit
) {
    var selectedSup by remember(suppliers) { mutableStateOf(suppliers.firstOrNull()) }
    var selectedBahan by remember(bahanList, preselectedBahanId) {
        mutableStateOf(
            bahanList.firstOrNull { it.id == preselectedBahanId } ?: bahanList.firstOrNull()
        )
    }
    var qtyText by remember(preselectedQty) {
        mutableStateOf(preselectedQty?.let { AlertIntentHelper.formatQty(it) } ?: "")
    }
    var totalHargaText by remember(selectedBahan, preselectedQty) {
        val est = if (preselectedQty != null && selectedBahan != null) {
            (preselectedQty * selectedBahan!!.hpp).toLong().toString()
        } else ""
        mutableStateOf(est)
    }
    var ref by remember { mutableStateOf("") }
    var supExpanded by remember { mutableStateOf(false) }
    var bhnExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Pembelian Bahan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bahanList.isEmpty() || suppliers.isEmpty()) {
                    Text(
                        "Pastikan minimal ada 1 Bahan Baku dan 1 Supplier sebelum mencatat pembelian.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    ExposedDropdownMenuBox(expanded = supExpanded, onExpandedChange = { supExpanded = !supExpanded }) {
                        OutlinedTextField(
                            value = selectedSup?.nama ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Supplier") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(supExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = supExpanded, onDismissRequest = { supExpanded = false }) {
                            suppliers.forEach { s ->
                                DropdownMenuItem(text = { Text(s.nama) }, onClick = { selectedSup = s; supExpanded = false })
                            }
                        }
                    }

                    ExposedDropdownMenuBox(expanded = bhnExpanded, onExpandedChange = { bhnExpanded = !bhnExpanded }) {
                        OutlinedTextField(
                            value = selectedBahan?.let { "${it.nama} (${it.satuan})" } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Bahan Baku") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(bhnExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = bhnExpanded, onDismissRequest = { bhnExpanded = false }) {
                            bahanList.forEach { b ->
                                DropdownMenuItem(text = { Text(b.nama) }, onClick = { selectedBahan = b; bhnExpanded = false })
                            }
                        }
                    }

                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("Jumlah Beli (${selectedBahan?.satuan ?: "unit"})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = totalHargaText,
                        onValueChange = { totalHargaText = it },
                        label = { Text("Total Harga Beli (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val q = qtyText.toDoubleOrNull() ?: 0.0
                    val t = totalHargaText.toDoubleOrNull() ?: 0.0
                    if (q > 0 && t > 0) {
                        Text(
                            "Harga/unit baru: ${AlertIntentHelper.formatRupiah(t / q)} (HPP rata-rata otomatis dihitung ulang)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = ref,
                        onValueChange = { ref = it },
                        label = { Text("No Invoice / PO (opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            val s = selectedSup
            val b = selectedBahan
            val q = qtyText.toDoubleOrNull() ?: 0.0
            val t = totalHargaText.toDoubleOrNull() ?: 0.0
            Button(
                onClick = { if (s != null && b != null) onSave(s, b, q, t, ref) },
                enabled = s != null && b != null && q > 0.0 && t >= 0.0
            ) { Text("Simpan Pembelian") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
fun ColumnMappingDialog(
    schemaMismatch: SheetConnectionState.SchemaMismatch?,
    currentMapping: ColumnMapping,
    onDismiss: () -> Unit,
    onApplyMapping: (ColumnMapping) -> Unit,
    onInitStandardTabs: () -> Unit
) {
    val headers = schemaMismatch?.detectedHeaders ?: emptyList()
    var mapping by remember(currentMapping, schemaMismatch) {
        mutableStateOf(schemaMismatch?.currentMapping ?: currentMapping)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pemetaan Kolom Google Sheet") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    if (headers.isNotEmpty())
                        "Header ditemukan di '${schemaMismatch?.activeTab}': ${headers.mapIndexed { i, h -> "$i:$h" }.joinToString(", ")}"
                    else
                        "Atur indeks kolom (mulai dari 0 = Kolom A) jika sheet Anda memiliki urutan kolom berbeda.",
                    style = MaterialTheme.typography.bodySmall
                )

                MappingIndexRow("Nama Bahan *", mapping.namaCol, headers) { mapping = mapping.copy(namaCol = it) }
                MappingIndexRow("Stok *", mapping.stokCol, headers) { mapping = mapping.copy(stokCol = it) }
                MappingIndexRow("Kategori", mapping.kategoriCol, headers) { mapping = mapping.copy(kategoriCol = it) }
                MappingIndexRow("Satuan", mapping.satuanCol, headers) { mapping = mapping.copy(satuanCol = it) }
                MappingIndexRow("Gudang", mapping.gudangCol, headers) { mapping = mapping.copy(gudangCol = it) }
                MappingIndexRow("Rak", mapping.rakCol, headers) { mapping = mapping.copy(rakCol = it) }
                MappingIndexRow("Bin", mapping.binCol, headers) { mapping = mapping.copy(binCol = it) }
                MappingIndexRow("HPP (Rp)", mapping.hppCol, headers) { mapping = mapping.copy(hppCol = it) }
                MappingIndexRow("Supplier", mapping.supplierCol, headers) { mapping = mapping.copy(supplierCol = it) }
                MappingIndexRow("Kadaluarsa", mapping.kadaluarsaCol, headers) { mapping = mapping.copy(kadaluarsaCol = it) }
                MappingIndexRow("Barcode", mapping.barcodeCol, headers) { mapping = mapping.copy(barcodeCol = it) }

                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        onInitStandardTabs()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Atau Buat Tab Standar 'BahanBaku' Otomatis")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onApplyMapping(mapping)
                onDismiss()
            }) { Text("Terapkan & Sync") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun MappingIndexRow(
    fieldLabel: String,
    currentIndex: Int,
    headers: List<String>,
    onChange: (Int) -> Unit
) {
    var text by remember(currentIndex) { mutableStateOf(currentIndex.toString()) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(fieldLabel, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            val headerName = headers.getOrNull(currentIndex) ?: "Kolom #${currentIndex + 1}"
            Text(headerName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                it.toIntOrNull()?.let { idx -> if (idx >= 0) onChange(idx) }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.width(72.dp)
        )
    }
}
