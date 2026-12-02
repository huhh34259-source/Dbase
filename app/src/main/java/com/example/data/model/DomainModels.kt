package com.example.data.model

import kotlinx.serialization.Serializable

enum class UserRole(val label: String) {
    ADMIN("Admin"),
    STAFF("Staff")
}

enum class SyncStatus(val label: String) {
    SYNCED("Tersinkron"),
    PENDING_CREATE("Antre Tambah"),
    PENDING_UPDATE("Antre Ubah"),
    PENDING_DELETE("Antre Hapus")
}

enum class MovementType(val label: String) {
    MASUK("Stok Masuk"),
    KELUAR("Stok Keluar"),
    OPNAME("Stock Opname"),
    ADJUSTMENT("Penyesuaian")
}

enum class ApprovalStatus(val label: String) {
    APPROVED("Disetujui"),
    PENDING_APPROVAL("Menunggu Approval"),
    REJECTED("Ditolak")
}

enum class ExpiryHealth {
    NO_EXPIRY,
    HEALTHY,
    EXPIRING_SOON,
    EXPIRED
}

sealed interface SheetConnectionState {
    data object Idle : SheetConnectionState
    data object Syncing : SheetConnectionState
    data class Connected(
        val spreadsheetTitle: String,
        val activeTab: String,
        val rowCount: Int,
        val lastSyncedLabel: String
    ) : SheetConnectionState

    data class AuthRequired(val reason: String) : SheetConnectionState
    data class AccessDenied(val spreadsheetId: String, val detail: String) : SheetConnectionState
    data class NotFound(val spreadsheetId: String, val detail: String) : SheetConnectionState
    data class SchemaMismatch(
        val spreadsheetTitle: String,
        val activeTab: String,
        val availableTabs: List<String>,
        val detectedHeaders: List<String>,
        val currentMapping: ColumnMapping
    ) : SheetConnectionState

    data class OfflineCached(val pendingCount: Int, val reason: String) : SheetConnectionState
}

@Serializable
data class ColumnMapping(
    val idCol: Int = 0,
    val barcodeCol: Int = 1,
    val namaCol: Int = 2,
    val kategoriCol: Int = 3,
    val stokCol: Int = 4,
    val stokMinimumCol: Int = 5,
    val satuanCol: Int = 6,
    val gudangCol: Int = 7,
    val rakCol: Int = 8,
    val binCol: Int = 9,
    val hppCol: Int = 10,
    val supplierCol: Int = 11,
    val kadaluarsaCol: Int = 12,
    val fotoUriCol: Int = 13,
    val updatedAtCol: Int = 14
) {
    companion object {
        val CANONICAL_HEADERS = listOf(
            "ID", "Barcode", "Nama Bahan", "Kategori", "Stok",
            "Stok Minimum", "Satuan", "Gudang", "Rak", "Bin",
            "HPP (Rp)", "Supplier", "Tanggal Kadaluarsa", "Foto URI", "Updated At"
        )
    }
}

data class ReorderSuggestion(
    val materialId: String,
    val nama: String,
    val kategori: String,
    val currentStock: Double,
    val minStock: Double,
    val satuan: String,
    val recommendedQty: Double,
    val estimatedCost: Double,
    val supplierName: String,
    val supplierPhone: String,
    val supplierEmail: String,
    val urgencyLevel: Int // 2 = Critical (<=50% min or 0), 1 = Warning (<= min)
)

data class CategoryChartEntry(
    val category: String,
    val itemCount: Int,
    val totalValue: Double
)

data class DailyMovementEntry(
    val dayLabel: String,
    val masukQty: Double,
    val keluarQty: Double
)

data class DashboardSummary(
    val totalSku: Int = 0,
    val totalUnits: Double = 0.0,
    val totalInventoryValue: Double = 0.0,
    val lowStockCount: Int = 0,
    val expiringSoonCount: Int = 0,
    val expiredCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val pendingApprovalCount: Int = 0,
    val categoryBreakdown: List<CategoryChartEntry> = emptyList(),
    val dailyMovements: List<DailyMovementEntry> = emptyList(),
    val reorderSuggestions: List<ReorderSuggestion> = emptyList()
)

data class GoogleAccountInfo(
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val isSignedIn: Boolean = false,
    val hasSheetsDriveScope: Boolean = false
)
