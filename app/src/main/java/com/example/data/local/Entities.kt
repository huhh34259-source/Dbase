package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.ApprovalStatus
import com.example.data.model.ExpiryHealth
import com.example.data.model.MovementType
import com.example.data.model.SyncStatus
import com.example.data.model.UserRole
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

@Entity(tableName = "bahan_baku")
data class BahanBakuEntity(
    @PrimaryKey val id: String,
    val barcode: String = "",
    val nama: String,
    val kategori: String,
    val stok: Double,
    val stokMinimum: Double,
    val satuan: String,
    val gudang: String,
    val rak: String,
    val bin: String,
    val hpp: Double = 0.0,
    val supplierName: String = "",
    val tanggalKadaluarsa: String = "", // yyyy-MM-dd or empty
    val fotoUri: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.SYNCED.name,
    val isDeleted: Boolean = false
) {
    val isLowStock: Boolean
        get() = !isDeleted && stok <= stokMinimum

    val totalValue: Double
        get() = stok * hpp

    val locationCode: String
        get() = "$gudang • $rak / $bin"

    fun expiryHealth(): ExpiryHealth {
        val days = daysUntilExpiry() ?: return ExpiryHealth.NO_EXPIRY
        return when {
            days < 0 -> ExpiryHealth.EXPIRED
            days <= 14 -> ExpiryHealth.EXPIRING_SOON
            else -> ExpiryHealth.HEALTHY
        }
    }

    fun daysUntilExpiry(): Long? {
        if (tanggalKadaluarsa.isBlank()) return null
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val expDate = fmt.parse(tanggalKadaluarsa.trim()) ?: return null
            val todayCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffMillis = expDate.time - todayCal.timeInMillis
            TimeUnit.MILLISECONDS.toDays(diffMillis)
        } catch (_: Exception) {
            null
        }
    }
}

@Entity(tableName = "mutasi_stok")
data class MutasiStokEntity(
    @PrimaryKey val id: String,
    val bahanId: String,
    val bahanNama: String,
    val tipe: String = MovementType.MASUK.name,
    val jumlah: Double,
    val satuan: String,
    val stokSebelum: Double,
    val stokSesudah: Double,
    val lokasiGudang: String,
    val catatan: String = "",
    val actorEmail: String = "",
    val actorRole: String = UserRole.STAFF.name,
    val approvalStatus: String = ApprovalStatus.APPROVED.name,
    val approvedBy: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE.name
)

@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey val id: String,
    val nama: String,
    val kategoriUtama: String = "",
    val phoneWa: String = "",
    val email: String = "",
    val alamat: String = "",
    val leadTimeHari: Int = 3,
    val catatan: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE.name
)

@Entity(tableName = "pembelian")
data class PembelianEntity(
    @PrimaryKey val id: String,
    val supplierId: String,
    val supplierNama: String,
    val bahanId: String,
    val bahanNama: String,
    val qty: Double,
    val satuan: String,
    val hargaPerUnit: Double,
    val totalHarga: Double,
    val noReferensi: String = "",
    val tanggal: Long = System.currentTimeMillis(),
    val actorEmail: String = "",
    val syncStatus: String = SyncStatus.PENDING_CREATE.name
)

@Entity(tableName = "stock_opname")
data class StockOpnameEntity(
    @PrimaryKey val id: String,
    val bahanId: String,
    val bahanNama: String,
    val gudang: String,
    val rakBin: String,
    val stokSistem: Double,
    val stokFisik: Double,
    val selisih: Double,
    val nilaiSelisih: Double,
    val satuan: String,
    val catatan: String = "",
    val actorEmail: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE.name
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey val id: String,
    val actorEmail: String,
    val actorRole: String,
    val action: String,
    val targetName: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.PENDING_CREATE.name
)

@Entity(tableName = "user_members")
data class UserMemberEntity(
    @PrimaryKey val email: String,
    val displayName: String,
    val role: String = UserRole.STAFF.name,
    val assignedGudang: String = "Semua Gudang",
    val active: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "pending_sync_queue")
data class PendingSyncEntity(
    @PrimaryKey val id: String,
    val entityType: String, // BAHAN, MUTASI, SUPPLIER, PEMBELIAN, OPNAME, LOG, USER
    val operation: String,  // UPSERT, DELETE
    val payloadJson: String,
    val createdAt: Long = System.currentTimeMillis(),
    val retryCount: Int = 0
)
