package com.example.data.remote

import androidx.annotation.Keep
import com.example.data.local.ActivityLogEntity
import com.example.data.local.BahanBakuEntity
import com.example.data.local.MutasiStokEntity
import com.example.data.local.PembelianEntity
import com.example.data.local.StockOpnameEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.UserMemberEntity
import com.example.data.model.ApprovalStatus
import com.example.data.model.MovementType
import com.example.data.model.SyncStatus
import com.example.data.model.UserRole
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

fun sanitizeFirestoreId(rawId: String): String {
    val cleaned = rawId.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
    return cleaned.take(120).ifBlank { "DOC_${System.currentTimeMillis()}" }
}

@Keep
@IgnoreExtraProperties
data class FsMaterial(
    @DocumentId val id: String = "",
    val userId: String = "",
    val barcode: String? = null,
    val nama: String = "",
    val kategori: String = "Umum",
    val stok: Double = 0.0,
    val stokMinimum: Double = 5.0,
    val satuan: String = "kg",
    val gudang: String = "Gudang Utama",
    val rak: String = "R-01",
    val bin: String = "B-1",
    val hpp: Double = 0.0,
    val supplierName: String? = null,
    val tanggalKadaluarsa: String? = null,
    val fotoUri: String? = null,
    val syncStatus: String? = null,
    val deleted: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toEntity(): BahanBakuEntity = BahanBakuEntity(
        id = id,
        barcode = barcode.orEmpty(),
        nama = nama,
        kategori = kategori.ifBlank { "Umum" },
        stok = stok.coerceAtLeast(0.0),
        stokMinimum = stokMinimum.coerceAtLeast(0.0),
        satuan = satuan.ifBlank { "kg" },
        gudang = gudang.ifBlank { "Gudang Utama" },
        rak = rak.ifBlank { "R-01" },
        bin = bin.ifBlank { "B-1" },
        hpp = hpp.coerceAtLeast(0.0),
        supplierName = supplierName.orEmpty(),
        tanggalKadaluarsa = tanggalKadaluarsa.orEmpty(),
        fotoUri = fotoUri.orEmpty(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
        syncStatus = enumValues<SyncStatus>().firstOrNull { it.name == syncStatus }?.name ?: SyncStatus.SYNCED.name,
        isDeleted = deleted
    )
}

fun BahanBakuEntity.toFsCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
    put("userId", uid)
    put("barcode", barcode.trim().take(128).takeIf { it.isNotEmpty() })
    put("nama", nama.trim().ifBlank { "Bahan Tanpa Nama" }.take(150))
    put("kategori", kategori.trim().ifBlank { "Umum" }.take(80))
    put("stok", stok.coerceIn(0.0, 100_000_000.0))
    put("stokMinimum", stokMinimum.coerceIn(0.0, 100_000_000.0))
    put("satuan", satuan.trim().ifBlank { "kg" }.take(40))
    put("gudang", gudang.trim().ifBlank { "Gudang Utama" }.take(100))
    put("rak", rak.trim().ifBlank { "R-01" }.take(60))
    put("bin", bin.trim().ifBlank { "B-1" }.take(60))
    put("hpp", hpp.coerceIn(0.0, 100_000_000_000.0))
    put("supplierName", supplierName.trim().take(150).takeIf { it.isNotEmpty() })
    put("tanggalKadaluarsa", tanggalKadaluarsa.trim().take(40).takeIf { it.isNotEmpty() })
    put("fotoUri", fotoUri.trim().take(500).takeIf { it.isNotEmpty() })
    put("syncStatus", syncStatus.take(40).ifBlank { SyncStatus.SYNCED.name })
    put("deleted", isDeleted)
    put("createdAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

fun BahanBakuEntity.toFsUpdateMap(): Map<String, Any> = buildMap<String, Any?> {
    put("barcode", barcode.trim().take(128))
    put("nama", nama.trim().ifBlank { "Bahan Tanpa Nama" }.take(150))
    put("kategori", kategori.trim().ifBlank { "Umum" }.take(80))
    put("stok", stok.coerceIn(0.0, 100_000_000.0))
    put("stokMinimum", stokMinimum.coerceIn(0.0, 100_000_000.0))
    put("satuan", satuan.trim().ifBlank { "kg" }.take(40))
    put("gudang", gudang.trim().ifBlank { "Gudang Utama" }.take(100))
    put("rak", rak.trim().ifBlank { "R-01" }.take(60))
    put("bin", bin.trim().ifBlank { "B-1" }.take(60))
    put("hpp", hpp.coerceIn(0.0, 100_000_000_000.0))
    put("supplierName", supplierName.trim().take(150))
    put("tanggalKadaluarsa", tanggalKadaluarsa.trim().take(40))
    put("fotoUri", fotoUri.trim().take(500))
    put("syncStatus", syncStatus.take(40).ifBlank { SyncStatus.SYNCED.name })
    put("deleted", isDeleted)
    put("updatedAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

@Keep
@IgnoreExtraProperties
data class FsMovement(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bahanId: String = "",
    val bahanNama: String = "",
    val tipe: String = MovementType.MASUK.name,
    val jumlah: Double = 0.0,
    val satuan: String = "kg",
    val stokSebelum: Double = 0.0,
    val stokSesudah: Double = 0.0,
    val lokasiGudang: String = "Gudang Utama",
    val catatan: String? = null,
    val actorEmail: String = "operator",
    val actorRole: String = UserRole.STAFF.name,
    val approvalStatus: String = ApprovalStatus.APPROVED.name,
    val approvedBy: String? = null,
    val timestampMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toEntity(): MutasiStokEntity = MutasiStokEntity(
        id = id,
        bahanId = bahanId,
        bahanNama = bahanNama,
        tipe = enumValues<MovementType>().firstOrNull { it.name == tipe }?.name ?: MovementType.MASUK.name,
        jumlah = jumlah,
        satuan = satuan,
        stokSebelum = stokSebelum,
        stokSesudah = stokSesudah,
        lokasiGudang = lokasiGudang,
        catatan = catatan.orEmpty(),
        actorEmail = actorEmail,
        actorRole = enumValues<UserRole>().firstOrNull { it.name == actorRole }?.name ?: UserRole.STAFF.name,
        approvalStatus = enumValues<ApprovalStatus>().firstOrNull { it.name == approvalStatus }?.name
            ?: ApprovalStatus.APPROVED.name,
        approvedBy = approvedBy.orEmpty(),
        timestamp = if (timestampMs > 0L) timestampMs else createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        syncStatus = SyncStatus.SYNCED.name
    )
}

fun MutasiStokEntity.toFsCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
    put("userId", uid)
    put("bahanId", sanitizeFirestoreId(bahanId))
    put("bahanNama", bahanNama.trim().ifBlank { "Bahan" }.take(150))
    put("tipe", enumValues<MovementType>().firstOrNull { it.name == tipe }?.name ?: MovementType.MASUK.name)
    put("jumlah", jumlah.coerceIn(0.0, 100_000_000.0))
    put("satuan", satuan.trim().ifBlank { "kg" }.take(40))
    put("stokSebelum", stokSebelum.coerceIn(0.0, 100_000_000.0))
    put("stokSesudah", stokSesudah.coerceIn(0.0, 100_000_000.0))
    put("lokasiGudang", lokasiGudang.trim().ifBlank { "Gudang Utama" }.take(200))
    put("catatan", catatan.trim().take(500).takeIf { it.isNotEmpty() })
    put("actorEmail", actorEmail.trim().ifBlank { "operator" }.take(150))
    put("actorRole", enumValues<UserRole>().firstOrNull { it.name == actorRole }?.name ?: UserRole.STAFF.name)
    put(
        "approvalStatus",
        enumValues<ApprovalStatus>().firstOrNull { it.name == approvalStatus }?.name ?: ApprovalStatus.APPROVED.name
    )
    put("approvedBy", approvedBy.trim().take(150).takeIf { it.isNotEmpty() })
    put("timestampMs", timestamp.coerceAtLeast(0L))
    put("createdAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

fun MutasiStokEntity.toFsApprovalUpdateMap(): Map<String, Any> = buildMap<String, Any?> {
    put(
        "approvalStatus",
        enumValues<ApprovalStatus>().firstOrNull { it.name == approvalStatus }?.name ?: ApprovalStatus.APPROVED.name
    )
    put("stokSesudah", stokSesudah.coerceIn(0.0, 100_000_000.0))
    put("approvedBy", approvedBy.trim().take(150))
    put("catatan", catatan.trim().take(500))
    put("updatedAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

@Keep
@IgnoreExtraProperties
data class FsSupplier(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nama: String = "",
    val kategoriUtama: String? = null,
    val phoneWa: String? = null,
    val email: String? = null,
    val alamat: String? = null,
    val leadTimeHari: Long = 3L,
    val catatan: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toEntity(): SupplierEntity = SupplierEntity(
        id = id,
        nama = nama,
        kategoriUtama = kategoriUtama.orEmpty(),
        phoneWa = phoneWa.orEmpty(),
        email = email.orEmpty(),
        alamat = alamat.orEmpty(),
        leadTimeHari = leadTimeHari.toInt().coerceIn(1, 3650),
        catatan = catatan.orEmpty(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
        syncStatus = SyncStatus.SYNCED.name
    )
}

fun SupplierEntity.toFsCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
    put("userId", uid)
    put("nama", nama.trim().ifBlank { "Supplier" }.take(150))
    put("kategoriUtama", kategoriUtama.trim().take(100).takeIf { it.isNotEmpty() })
    put("phoneWa", phoneWa.trim().take(40).takeIf { it.isNotEmpty() })
    put("email", email.trim().take(150).takeIf { it.isNotEmpty() })
    put("alamat", alamat.trim().take(300).takeIf { it.isNotEmpty() })
    put("leadTimeHari", leadTimeHari.coerceIn(1, 3650))
    put("catatan", catatan.trim().take(500).takeIf { it.isNotEmpty() })
    put("createdAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

fun SupplierEntity.toFsUpdateMap(): Map<String, Any> = buildMap<String, Any?> {
    put("nama", nama.trim().ifBlank { "Supplier" }.take(150))
    put("kategoriUtama", kategoriUtama.trim().take(100))
    put("phoneWa", phoneWa.trim().take(40))
    put("email", email.trim().take(150))
    put("alamat", alamat.trim().take(300))
    put("leadTimeHari", leadTimeHari.coerceIn(1, 3650))
    put("catatan", catatan.trim().take(500))
    put("updatedAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

@Keep
@IgnoreExtraProperties
data class FsPurchase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val supplierId: String = "",
    val supplierNama: String = "",
    val bahanId: String = "",
    val bahanNama: String = "",
    val qty: Double = 0.0,
    val satuan: String = "kg",
    val hargaPerUnit: Double = 0.0,
    val totalHarga: Double = 0.0,
    val noReferensi: String? = null,
    val tanggalMs: Long = 0L,
    val actorEmail: String = "operator",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toEntity(): PembelianEntity = PembelianEntity(
        id = id,
        supplierId = supplierId,
        supplierNama = supplierNama,
        bahanId = bahanId,
        bahanNama = bahanNama,
        qty = qty,
        satuan = satuan,
        hargaPerUnit = hargaPerUnit,
        totalHarga = totalHarga,
        noReferensi = noReferensi.orEmpty(),
        tanggal = if (tanggalMs > 0L) tanggalMs else createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        actorEmail = actorEmail,
        syncStatus = SyncStatus.SYNCED.name
    )
}

fun PembelianEntity.toFsCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
    put("userId", uid)
    put("supplierId", sanitizeFirestoreId(supplierId))
    put("supplierNama", supplierNama.trim().ifBlank { "Supplier" }.take(150))
    put("bahanId", sanitizeFirestoreId(bahanId))
    put("bahanNama", bahanNama.trim().ifBlank { "Bahan" }.take(150))
    put("qty", qty.coerceIn(0.01, 100_000_000.0))
    put("satuan", satuan.trim().ifBlank { "kg" }.take(40))
    put("hargaPerUnit", hargaPerUnit.coerceIn(0.0, 100_000_000_000.0))
    put("totalHarga", totalHarga.coerceIn(0.0, 1_000_000_000_000.0))
    put("noReferensi", noReferensi.trim().take(100).takeIf { it.isNotEmpty() })
    put("tanggalMs", tanggal.coerceAtLeast(0L))
    put("actorEmail", actorEmail.trim().ifBlank { "operator" }.take(150))
    put("createdAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

@Keep
@IgnoreExtraProperties
data class FsOpname(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bahanId: String = "",
    val bahanNama: String = "",
    val gudang: String = "Gudang Utama",
    val rakBin: String = "R-01 / B-1",
    val stokSistem: Double = 0.0,
    val stokFisik: Double = 0.0,
    val selisih: Double = 0.0,
    val nilaiSelisih: Double = 0.0,
    val satuan: String = "kg",
    val catatan: String? = null,
    val actorEmail: String = "operator",
    val timestampMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toEntity(): StockOpnameEntity = StockOpnameEntity(
        id = id,
        bahanId = bahanId,
        bahanNama = bahanNama,
        gudang = gudang,
        rakBin = rakBin,
        stokSistem = stokSistem,
        stokFisik = stokFisik,
        selisih = selisih,
        nilaiSelisih = nilaiSelisih,
        satuan = satuan,
        catatan = catatan.orEmpty(),
        actorEmail = actorEmail,
        timestamp = if (timestampMs > 0L) timestampMs else createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        syncStatus = SyncStatus.SYNCED.name
    )
}

fun StockOpnameEntity.toFsCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
    put("userId", uid)
    put("bahanId", sanitizeFirestoreId(bahanId))
    put("bahanNama", bahanNama.trim().ifBlank { "Bahan" }.take(150))
    put("gudang", gudang.trim().ifBlank { "Gudang Utama" }.take(100))
    put("rakBin", rakBin.trim().ifBlank { "R-01 / B-1" }.take(120))
    put("stokSistem", stokSistem.coerceIn(0.0, 100_000_000.0))
    put("stokFisik", stokFisik.coerceIn(0.0, 100_000_000.0))
    put("selisih", selisih.coerceIn(-100_000_000.0, 100_000_000.0))
    put("nilaiSelisih", nilaiSelisih)
    put("satuan", satuan.trim().ifBlank { "kg" }.take(40))
    put("catatan", catatan.trim().take(500).takeIf { it.isNotEmpty() })
    put("actorEmail", actorEmail.trim().ifBlank { "operator" }.take(150))
    put("timestampMs", timestamp.coerceAtLeast(0L))
    put("createdAt", FieldValue.serverTimestamp())
    put("updatedAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

@Keep
@IgnoreExtraProperties
data class FsActivityLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorEmail: String = "operator",
    val actorRole: String = UserRole.STAFF.name,
    val action: String = "",
    val targetName: String = "",
    val detail: String? = null,
    val timestampMs: Long = 0L,
    val createdAt: Timestamp? = null
) {
    fun toEntity(): ActivityLogEntity = ActivityLogEntity(
        id = id,
        actorEmail = actorEmail,
        actorRole = enumValues<UserRole>().firstOrNull { it.name == actorRole }?.name ?: UserRole.STAFF.name,
        action = action,
        targetName = targetName,
        detail = detail.orEmpty(),
        timestamp = if (timestampMs > 0L) timestampMs else createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

fun ActivityLogEntity.toFsCreateMap(uid: String): Map<String, Any> = buildMap<String, Any?> {
    put("userId", uid)
    put("actorEmail", actorEmail.trim().ifBlank { "operator" }.take(150))
    put("actorRole", enumValues<UserRole>().firstOrNull { it.name == actorRole }?.name ?: UserRole.STAFF.name)
    put("action", action.trim().ifBlank { "AKTIVITAS" }.take(80))
    put("targetName", targetName.trim().ifBlank { "-" }.take(150))
    put("detail", detail.trim().take(500).takeIf { it.isNotEmpty() })
    put("timestampMs", timestamp.coerceAtLeast(0L))
    put("createdAt", FieldValue.serverTimestamp())
}.filterValues { it != null }.mapValues { it.value!! }

@Keep
@IgnoreExtraProperties
data class FsTeamMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberEmail: String = "",
    val displayName: String = "",
    val role: String = UserRole.STAFF.name,
    val assignedGudang: String = "Semua Gudang",
    val active: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun toEntity(): UserMemberEntity = UserMemberEntity(
        email = memberEmail,
        displayName = displayName,
        role = enumValues<UserRole>().firstOrNull { it.name == role }?.name ?: UserRole.STAFF.name,
        assignedGudang = assignedGudang,
        active = active
    )
}

fun UserMemberEntity.toFsCreateMap(uid: String): Map<String, Any> = mapOf(
    "userId" to uid,
    "memberEmail" to email.trim().take(150),
    "displayName" to displayName.trim().ifBlank { email.substringBefore("@") }.take(120),
    "role" to (enumValues<UserRole>().firstOrNull { it.name == role }?.name ?: UserRole.STAFF.name),
    "assignedGudang" to assignedGudang.trim().ifBlank { "Semua Gudang" }.take(100),
    "active" to active,
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

fun UserMemberEntity.toFsUpdateMap(): Map<String, Any> = mapOf(
    "displayName" to displayName.trim().ifBlank { email.substringBefore("@") }.take(120),
    "role" to (enumValues<UserRole>().firstOrNull { it.name == role }?.name ?: UserRole.STAFF.name),
    "assignedGudang" to assignedGudang.trim().ifBlank { "Semua Gudang" }.take(100),
    "active" to active,
    "updatedAt" to FieldValue.serverTimestamp()
)
