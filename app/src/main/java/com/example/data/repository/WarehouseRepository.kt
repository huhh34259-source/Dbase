package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.BahanBakuEntity
import com.example.data.local.MutasiStokEntity
import com.example.data.local.PembelianEntity
import com.example.data.local.PendingSyncEntity
import com.example.data.local.SettingsStore
import com.example.data.local.StockOpnameEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.UserMemberEntity
import com.example.data.model.ApprovalStatus
import com.example.data.model.ColumnMapping
import com.example.data.model.MovementType
import com.example.data.model.SheetConnectionState
import com.example.data.model.SyncStatus
import com.example.data.model.UserRole
import com.example.data.remote.FirestoreCloudSync
import com.example.data.remote.GoogleAuthManager
import com.example.data.remote.GoogleSheetsDriveClient
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.SheetsApiResult
import com.example.data.remote.sanitizeFirestoreId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class WarehouseRepository(
    private val context: Context,
    private val db: AppDatabase,
    private val settingsStore: SettingsStore,
    private val authManager: GoogleAuthManager,
    private val apiClient: GoogleSheetsDriveClient,
    private val networkMonitor: NetworkMonitor,
    private val firestoreSync: FirestoreCloudSync,
    private val currentUserId: String
) {
    val bahanFlow: Flow<List<BahanBakuEntity>> = db.bahanBakuDao().observeAllActive()
    val mutasiFlow: Flow<List<MutasiStokEntity>> = db.mutasiStokDao().observeAll()
    val pendingApprovalsFlow: Flow<List<MutasiStokEntity>> = db.mutasiStokDao().observePendingApprovals()
    val supplierFlow: Flow<List<SupplierEntity>> = db.supplierDao().observeAll()
    val pembelianFlow: Flow<List<PembelianEntity>> = db.pembelianDao().observeAll()
    val opnameFlow: Flow<List<StockOpnameEntity>> = db.stockOpnameDao().observeAll()
    val activityLogFlow: Flow<List<ActivityLogEntity>> = db.activityLogDao().observeRecent()
    val userMembersFlow: Flow<List<UserMemberEntity>> = db.userMemberDao().observeAll()
    val pendingSyncCountFlow: Flow<Int> = db.pendingSyncDao().observeCount()
    val preferencesFlow: Flow<AppPreferences> = settingsStore.preferencesFlow
    val isOnlineFlow: Flow<Boolean> = networkMonitor.isOnlineFlow

    private val _sheetState = MutableStateFlow<SheetConnectionState>(SheetConnectionState.Idle)
    val sheetState: StateFlow<SheetConnectionState> = _sheetState.asStateFlow()

    companion object {
        val STANDARD_TABS = listOf(
            "BahanBaku", "MutasiStok", "Supplier", "Pembelian", "StockOpname", "ActivityLog", "Users"
        )
    }

    fun observeCloudMaterials(): Flow<Result<List<BahanBakuEntity>>> =
        firestoreSync.observeMaterials(currentUserId)

    fun observeCloudMovements(): Flow<Result<List<MutasiStokEntity>>> =
        firestoreSync.observeMovements(currentUserId)

    fun observeCloudSuppliers(): Flow<Result<List<SupplierEntity>>> =
        firestoreSync.observeSuppliers(currentUserId)

    fun observeCloudPurchases(): Flow<Result<List<PembelianEntity>>> =
        firestoreSync.observePurchases(currentUserId)

    fun observeCloudOpnames(): Flow<Result<List<StockOpnameEntity>>> =
        firestoreSync.observeOpnames(currentUserId)

    fun observeCloudActivityLogs(): Flow<Result<List<ActivityLogEntity>>> =
        firestoreSync.observeActivityLogs(currentUserId)

    fun observeCloudTeamMembers(): Flow<Result<List<UserMemberEntity>>> =
        firestoreSync.observeTeamMembers(currentUserId)

    suspend fun mergeRemoteMaterialsFromFirestore(remote: List<BahanBakuEntity>) {
        if (remote.isEmpty()) return
        val localMap = db.bahanBakuDao().getAllActiveOnce().associateBy { it.id }
        val toSave = remote.filter { item ->
            val local = localMap[item.id]
            local == null || local.syncStatus == SyncStatus.SYNCED.name || item.updatedAt >= local.updatedAt
        }
        if (toSave.isNotEmpty()) {
            db.bahanBakuDao().upsertAll(toSave)
        }
    }

    suspend fun mergeRemoteMovementsFromFirestore(remote: List<MutasiStokEntity>) {
        if (remote.isNotEmpty()) db.mutasiStokDao().upsertAll(remote)
    }

    suspend fun mergeRemoteSuppliersFromFirestore(remote: List<SupplierEntity>) {
        if (remote.isNotEmpty()) db.supplierDao().upsertAll(remote)
    }

    suspend fun mergeRemotePurchasesFromFirestore(remote: List<PembelianEntity>) {
        if (remote.isNotEmpty()) db.pembelianDao().upsertAll(remote)
    }

    suspend fun mergeRemoteOpnamesFromFirestore(remote: List<StockOpnameEntity>) {
        if (remote.isNotEmpty()) db.stockOpnameDao().upsertAll(remote)
    }

    suspend fun mergeRemoteLogsFromFirestore(remote: List<ActivityLogEntity>) {
        if (remote.isNotEmpty()) db.activityLogDao().upsertAll(remote)
    }

    suspend fun mergeRemoteMembersFromFirestore(remote: List<UserMemberEntity>) {
        if (remote.isNotEmpty()) db.userMemberDao().upsertAll(remote)
    }

    suspend fun copyPhotoToInternalStorage(uri: Uri): String = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        val file = File(dir, "bahan_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        Uri.fromFile(file).toString()
    }

    suspend fun upsertBahan(item: BahanBakuEntity, isNew: Boolean): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            val updated = item.copy(
                updatedAt = System.currentTimeMillis(),
                syncStatus = if (isNew) SyncStatus.PENDING_CREATE.name else SyncStatus.PENDING_UPDATE.name
            )
            db.bahanBakuDao().upsert(updated)
            db.pendingSyncDao().enqueue(
                PendingSyncEntity(
                    id = "BAHAN_${updated.id}",
                    entityType = "BAHAN",
                    operation = "UPSERT",
                    payloadJson = updated.id
                )
            )
            val fsRes = firestoreSync.upsertMaterial(updated)
            logActivity(
                prefs = prefs,
                action = if (isNew) "TAMBAH_BAHAN" else "UBAH_BAHAN",
                targetName = updated.nama,
                detail = "${updated.stok} ${updated.satuan} di ${updated.locationCode}"
            )
            tryAutoSyncIfEnabled()
            fsRes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteBahan(item: BahanBakuEntity): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            val deleted = item.copy(
                isDeleted = true,
                updatedAt = System.currentTimeMillis(),
                syncStatus = SyncStatus.PENDING_DELETE.name
            )
            db.bahanBakuDao().upsert(deleted)
            db.pendingSyncDao().enqueue(
                PendingSyncEntity(
                    id = "BAHAN_DEL_${item.id}",
                    entityType = "BAHAN",
                    operation = "DELETE",
                    payloadJson = item.id
                )
            )
            val fsRes = firestoreSync.softDeleteMaterial(deleted)
            logActivity(
                prefs = prefs,
                action = "HAPUS_BAHAN",
                targetName = item.nama,
                detail = "Dihapus dari ${item.locationCode}"
            )
            tryAutoSyncIfEnabled()
            fsRes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordStockMovement(
        bahan: BahanBakuEntity,
        type: MovementType,
        qty: Double,
        note: String
    ): Result<MutasiStokEntity> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            val isLargeOut = type == MovementType.KELUAR && (
                qty >= prefs.largeOutThresholdQty || (qty * bahan.hpp) >= prefs.largeOutThresholdValue
            )
            val requiresApproval = isLargeOut && prefs.userRole == UserRole.STAFF

            if (type == MovementType.KELUAR && qty > bahan.stok) {
                return Result.failure(IllegalArgumentException("Stok saat ini (${bahan.stok} ${bahan.satuan}) tidak mencukupi."))
            }

            val newStock = when {
                requiresApproval -> bahan.stok
                type == MovementType.MASUK -> bahan.stok + qty
                type == MovementType.KELUAR -> (bahan.stok - qty).coerceAtLeast(0.0)
                else -> qty
            }

            val approval = if (requiresApproval) ApprovalStatus.PENDING_APPROVAL else ApprovalStatus.APPROVED
            val mutasi = MutasiStokEntity(
                id = "MUT-${UUID.randomUUID().toString().take(8).uppercase()}",
                bahanId = bahan.id,
                bahanNama = bahan.nama,
                tipe = type.name,
                jumlah = qty,
                satuan = bahan.satuan,
                stokSebelum = bahan.stok,
                stokSesudah = newStock,
                lokasiGudang = bahan.locationCode,
                catatan = note,
                actorEmail = prefs.userEmail.ifBlank { "local-user" },
                actorRole = prefs.userRole.name,
                approvalStatus = approval.name,
                approvedBy = if (approval == ApprovalStatus.APPROVED) prefs.userEmail.ifBlank { "Admin" } else "",
                timestamp = System.currentTimeMillis(),
                syncStatus = SyncStatus.PENDING_CREATE.name
            )

            db.mutasiStokDao().upsert(mutasi)
            firestoreSync.upsertMovement(mutasi)
            if (!requiresApproval) {
                val updatedBahan = bahan.copy(
                    stok = newStock,
                    updatedAt = System.currentTimeMillis(),
                    syncStatus = SyncStatus.PENDING_UPDATE.name
                )
                db.bahanBakuDao().upsert(updatedBahan)
                db.pendingSyncDao().enqueue(
                    PendingSyncEntity(id = "BAHAN_${bahan.id}", entityType = "BAHAN", operation = "UPSERT", payloadJson = bahan.id)
                )
                firestoreSync.upsertMaterial(updatedBahan)
            }
            db.pendingSyncDao().enqueue(
                PendingSyncEntity(id = "MUT_${mutasi.id}", entityType = "MUTASI", operation = "UPSERT", payloadJson = mutasi.id)
            )

            logActivity(
                prefs = prefs,
                action = if (requiresApproval) "AJUKAN_STOK_KELUAR_BESAR" else type.name,
                targetName = bahan.nama,
                detail = "$qty ${bahan.satuan} (${if (requiresApproval) "Menunggu Approval Admin" else "$newStock ${bahan.satuan}"})"
            )
            tryAutoSyncIfEnabled()
            Result.success(mutasi)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resolveLargeOutApproval(mutasi: MutasiStokEntity, approve: Boolean): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            if (prefs.userRole != UserRole.ADMIN) {
                return Result.failure(IllegalStateException("Hanya Admin yang dapat menyetujui stok keluar besar."))
            }
            val bahan = db.bahanBakuDao().getById(mutasi.bahanId)
                ?: return Result.failure(IllegalStateException("Data bahan tidak ditemukan."))

            if (approve) {
                if (mutasi.jumlah > bahan.stok) {
                    return Result.failure(IllegalArgumentException("Stok terkini (${bahan.stok}) tidak mencukupi lagi."))
                }
                val updatedStock = (bahan.stok - mutasi.jumlah).coerceAtLeast(0.0)
                val updatedBahan = bahan.copy(
                    stok = updatedStock,
                    updatedAt = System.currentTimeMillis(),
                    syncStatus = SyncStatus.PENDING_UPDATE.name
                )
                val updatedMutasi = mutasi.copy(
                    approvalStatus = ApprovalStatus.APPROVED.name,
                    stokSesudah = updatedStock,
                    approvedBy = prefs.userEmail.ifBlank { "Admin" },
                    syncStatus = SyncStatus.PENDING_UPDATE.name
                )
                db.bahanBakuDao().upsert(updatedBahan)
                db.mutasiStokDao().upsert(updatedMutasi)
                firestoreSync.upsertMaterial(updatedBahan)
                firestoreSync.upsertMovement(updatedMutasi)
            } else {
                val rejectedMutasi = mutasi.copy(
                    approvalStatus = ApprovalStatus.REJECTED.name,
                    approvedBy = prefs.userEmail.ifBlank { "Admin" },
                    syncStatus = SyncStatus.PENDING_UPDATE.name
                )
                db.mutasiStokDao().upsert(rejectedMutasi)
                firestoreSync.upsertMovement(rejectedMutasi)
            }

            db.pendingSyncDao().enqueue(
                PendingSyncEntity(id = "MUT_${mutasi.id}", entityType = "MUTASI", operation = "UPSERT", payloadJson = mutasi.id)
            )
            db.pendingSyncDao().enqueue(
                PendingSyncEntity(id = "BAHAN_${bahan.id}", entityType = "BAHAN", operation = "UPSERT", payloadJson = bahan.id)
            )
            logActivity(
                prefs = prefs,
                action = if (approve) "APPROVE_STOK_KELUAR" else "TOLAK_STOK_KELUAR",
                targetName = mutasi.bahanNama,
                detail = "${mutasi.jumlah} ${mutasi.satuan} oleh ${mutasi.actorEmail}"
            )
            tryAutoSyncIfEnabled()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveSupplier(supplier: SupplierEntity): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            val updated = supplier.copy(
                updatedAt = System.currentTimeMillis(),
                syncStatus = SyncStatus.PENDING_UPDATE.name
            )
            db.supplierDao().upsert(updated)
            db.pendingSyncDao().enqueue(
                PendingSyncEntity(id = "SUP_${updated.id}", entityType = "SUPPLIER", operation = "UPSERT", payloadJson = updated.id)
            )
            val fsRes = firestoreSync.upsertSupplier(updated)
            logActivity(prefs, "SIMPAN_SUPPLIER", updated.nama, updated.phoneWa.ifBlank { updated.email })
            tryAutoSyncIfEnabled()
            fsRes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteSupplier(supplier: SupplierEntity): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            db.supplierDao().deleteById(supplier.id)
            db.pendingSyncDao().enqueue(
                PendingSyncEntity(id = "SUP_${supplier.id}", entityType = "SUPPLIER", operation = "UPSERT", payloadJson = supplier.id)
            )
            val fsRes = firestoreSync.deleteSupplier(supplier.id)
            logActivity(prefs, "HAPUS_SUPPLIER", supplier.nama, "")
            tryAutoSyncIfEnabled()
            fsRes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recordPurchase(
        supplier: SupplierEntity,
        bahan: BahanBakuEntity,
        qty: Double,
        totalHarga: Double,
        noReferensi: String
    ): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            val unitPrice = if (qty > 0.0) totalHarga / qty else bahan.hpp
            val totalOldVal = (bahan.stok.coerceAtLeast(0.0)) * bahan.hpp
            val newTotalQty = bahan.stok + qty
            val weightedHpp = if (newTotalQty > 0.0) (totalOldVal + totalHarga) / newTotalQty else unitPrice

            val purchase = PembelianEntity(
                id = "PO-${UUID.randomUUID().toString().take(8).uppercase()}",
                supplierId = supplier.id,
                supplierNama = supplier.nama,
                bahanId = bahan.id,
                bahanNama = bahan.nama,
                qty = qty,
                satuan = bahan.satuan,
                hargaPerUnit = unitPrice,
                totalHarga = totalHarga,
                noReferensi = noReferensi,
                tanggal = System.currentTimeMillis(),
                actorEmail = prefs.userEmail.ifBlank { "local-user" },
                syncStatus = SyncStatus.PENDING_CREATE.name
            )
            db.pembelianDao().upsert(purchase)
            firestoreSync.addPurchase(purchase)

            val updatedBahan = bahan.copy(
                stok = newTotalQty,
                hpp = weightedHpp,
                supplierName = supplier.nama,
                updatedAt = System.currentTimeMillis(),
                syncStatus = SyncStatus.PENDING_UPDATE.name
            )
            db.bahanBakuDao().upsert(updatedBahan)
            firestoreSync.upsertMaterial(updatedBahan)

            val mutasi = MutasiStokEntity(
                id = "MUT-${UUID.randomUUID().toString().take(8).uppercase()}",
                bahanId = bahan.id,
                bahanNama = bahan.nama,
                tipe = MovementType.MASUK.name,
                jumlah = qty,
                satuan = bahan.satuan,
                stokSebelum = bahan.stok,
                stokSesudah = newTotalQty,
                lokasiGudang = bahan.locationCode,
                catatan = "Pembelian ${supplier.nama} ${if (noReferensi.isNotBlank()) "($noReferensi)" else ""}",
                actorEmail = prefs.userEmail.ifBlank { "local-user" },
                actorRole = prefs.userRole.name,
                approvalStatus = ApprovalStatus.APPROVED.name,
                approvedBy = prefs.userEmail.ifBlank { "System" },
                timestamp = System.currentTimeMillis(),
                syncStatus = SyncStatus.PENDING_CREATE.name
            )
            db.mutasiStokDao().upsert(mutasi)
            firestoreSync.upsertMovement(mutasi)

            db.pendingSyncDao().enqueue(PendingSyncEntity(id = "PO_${purchase.id}", entityType = "PEMBELIAN", operation = "UPSERT", payloadJson = purchase.id))
            db.pendingSyncDao().enqueue(PendingSyncEntity(id = "BAHAN_${bahan.id}", entityType = "BAHAN", operation = "UPSERT", payloadJson = bahan.id))
            db.pendingSyncDao().enqueue(PendingSyncEntity(id = "MUT_${mutasi.id}", entityType = "MUTASI", operation = "UPSERT", payloadJson = mutasi.id))

            logActivity(prefs, "PEMBELIAN_MASUK", bahan.nama, "+$qty ${bahan.satuan} dari ${supplier.nama}")
            tryAutoSyncIfEnabled()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitStockOpname(
        bahan: BahanBakuEntity,
        stokFisik: Double,
        catatan: String
    ): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            val selisih = stokFisik - bahan.stok
            val nilaiSelisih = selisih * bahan.hpp
            val opname = StockOpnameEntity(
                id = "OPN-${UUID.randomUUID().toString().take(8).uppercase()}",
                bahanId = bahan.id,
                bahanNama = bahan.nama,
                gudang = bahan.gudang,
                rakBin = "${bahan.rak} / ${bahan.bin}",
                stokSistem = bahan.stok,
                stokFisik = stokFisik,
                selisih = selisih,
                nilaiSelisih = nilaiSelisih,
                satuan = bahan.satuan,
                catatan = catatan,
                actorEmail = prefs.userEmail.ifBlank { "local-user" },
                timestamp = System.currentTimeMillis(),
                syncStatus = SyncStatus.PENDING_CREATE.name
            )
            db.stockOpnameDao().upsert(opname)
            firestoreSync.addOpname(opname)

            if (selisih != 0.0) {
                val updatedBahan = bahan.copy(
                    stok = stokFisik,
                    updatedAt = System.currentTimeMillis(),
                    syncStatus = SyncStatus.PENDING_UPDATE.name
                )
                db.bahanBakuDao().upsert(updatedBahan)
                firestoreSync.upsertMaterial(updatedBahan)

                val mutasi = MutasiStokEntity(
                    id = "MUT-${UUID.randomUUID().toString().take(8).uppercase()}",
                    bahanId = bahan.id,
                    bahanNama = bahan.nama,
                    tipe = MovementType.OPNAME.name,
                    jumlah = kotlin.math.abs(selisih),
                    satuan = bahan.satuan,
                    stokSebelum = bahan.stok,
                    stokSesudah = stokFisik,
                    lokasiGudang = bahan.locationCode,
                    catatan = "Stock Opname (${if (selisih >= 0) "+" else ""}$selisih): $catatan",
                    actorEmail = prefs.userEmail.ifBlank { "local-user" },
                    actorRole = prefs.userRole.name,
                    approvalStatus = ApprovalStatus.APPROVED.name,
                    approvedBy = prefs.userEmail.ifBlank { "Opname" },
                    timestamp = System.currentTimeMillis(),
                    syncStatus = SyncStatus.PENDING_CREATE.name
                )
                db.mutasiStokDao().upsert(mutasi)
                firestoreSync.upsertMovement(mutasi)
                db.pendingSyncDao().enqueue(PendingSyncEntity(id = "MUT_${mutasi.id}", entityType = "MUTASI", operation = "UPSERT", payloadJson = mutasi.id))
                db.pendingSyncDao().enqueue(PendingSyncEntity(id = "BAHAN_${bahan.id}", entityType = "BAHAN", operation = "UPSERT", payloadJson = bahan.id))
            }

            db.pendingSyncDao().enqueue(PendingSyncEntity(id = "OPN_${opname.id}", entityType = "OPNAME", operation = "UPSERT", payloadJson = opname.id))
            logActivity(prefs, "STOCK_OPNAME", bahan.nama, "Sistem ${bahan.stok} -> Fisik $stokFisik (${if (selisih >= 0) "+" else ""}$selisih ${bahan.satuan})")
            tryAutoSyncIfEnabled()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertUserMember(member: UserMemberEntity): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            db.userMemberDao().upsert(member)
            if (member.email.equals(prefs.userEmail, ignoreCase = true)) {
                val role = runCatching { UserRole.valueOf(member.role) }.getOrDefault(UserRole.STAFF)
                settingsStore.setUserRole(role)
            }
            db.pendingSyncDao().enqueue(PendingSyncEntity(id = "USER_${member.email}", entityType = "USER", operation = "UPSERT", payloadJson = member.email))
            val fsRes = firestoreSync.upsertTeamMember(member)
            logActivity(prefs, "ATUR_USER", member.displayName, "Role: ${member.role}")
            tryAutoSyncIfEnabled()
            fsRes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeUserMember(email: String): Result<Unit> {
        return try {
            val prefs = settingsStore.preferencesFlow.first()
            db.userMemberDao().deleteByEmail(email)
            val fsRes = firestoreSync.deleteTeamMember(email)
            logActivity(prefs, "HAPUS_USER", email, "")
            tryAutoSyncIfEnabled()
            fsRes
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun logActivity(
        prefs: AppPreferences,
        action: String,
        targetName: String,
        detail: String
    ) {
        val log = ActivityLogEntity(
            id = "LOG-${UUID.randomUUID().toString().take(8).uppercase()}",
            actorEmail = prefs.userEmail.ifBlank { "offline-operator" },
            actorRole = prefs.userRole.name,
            action = action,
            targetName = targetName,
            detail = detail,
            timestamp = System.currentTimeMillis()
        )
        db.activityLogDao().insert(log)
        firestoreSync.addActivityLog(log)
    }

    suspend fun tryAutoSyncIfEnabled() {
        val prefs = settingsStore.preferencesFlow.first()
        val token = authManager.cachedAccessToken
        if (prefs.autoSyncEnabled && !token.isNullOrBlank() && networkMonitor.isCurrentlyOnline()) {
            syncWithGoogleSheets(forceOverrideMapping = false)
        } else {
            val pending = db.pendingSyncDao().getAllOnce().size
            if (!networkMonitor.isCurrentlyOnline()) {
                _sheetState.value = SheetConnectionState.OfflineCached(pending, "Mode Offline — perubahan tersimpan lokal")
            }
        }
    }

    suspend fun syncWithGoogleSheets(forceOverrideMapping: Boolean = false) {
        val prefs = settingsStore.preferencesFlow.first()
        val token = authManager.cachedAccessToken
        val pendingCount = db.pendingSyncDao().getAllOnce().size

        if (!networkMonitor.isCurrentlyOnline()) {
            _sheetState.value = SheetConnectionState.OfflineCached(pendingCount, "Perangkat sedang offline")
            return
        }
        if (token.isNullOrBlank()) {
            _sheetState.value = SheetConnectionState.AuthRequired("Masuk & beri izin Google Sheets / Drive untuk sinkronisasi.")
            return
        }

        _sheetState.value = SheetConnectionState.Syncing

        val metaResult = apiClient.getSpreadsheetMetadata(token, prefs.spreadsheetId)
        val metadata = when (metaResult) {
            is SheetsApiResult.Success -> metaResult.data
            is SheetsApiResult.HttpError -> {
                _sheetState.value = mapHttpErrorToState(metaResult.code, metaResult.message, prefs.spreadsheetId)
                return
            }
            is SheetsApiResult.NetworkError -> {
                _sheetState.value = SheetConnectionState.OfflineCached(pendingCount, metaResult.message)
                return
            }
        }

        val targetTab = when {
            metadata.sheetTabs.any { it.equals(prefs.activeSheetTab, ignoreCase = true) } ->
                metadata.sheetTabs.first { it.equals(prefs.activeSheetTab, ignoreCase = true) }
            metadata.sheetTabs.isNotEmpty() -> metadata.sheetTabs.first()
            else -> "Sheet1"
        }

        val readResult = apiClient.readRange(token, prefs.spreadsheetId, "'$targetTab'!A1:Z1000")
        val remoteRows = when (readResult) {
            is SheetsApiResult.Success -> readResult.data
            is SheetsApiResult.HttpError -> {
                _sheetState.value = mapHttpErrorToState(readResult.code, readResult.message, prefs.spreadsheetId)
                return
            }
            is SheetsApiResult.NetworkError -> {
                _sheetState.value = SheetConnectionState.OfflineCached(pendingCount, readResult.message)
                return
            }
        }

        var activeMapping = prefs.columnMapping
        if (remoteRows.isEmpty()) {
            apiClient.writeRange(token, prefs.spreadsheetId, "'$targetTab'!A1:O1", listOf(ColumnMapping.CANONICAL_HEADERS))
            activeMapping = ColumnMapping()
            settingsStore.setColumnMapping(activeMapping)
        } else if (!forceOverrideMapping) {
            val headers = remoteRows.first()
            val isCanonical = headers.size >= 5 &&
                headers.getOrNull(2)?.contains("Nama", ignoreCase = true) == true &&
                headers.getOrNull(4)?.contains("Stok", ignoreCase = true) == true

            if (!isCanonical) {
                val (confident, detected) = GoogleSheetsDriveClient.detectColumnMapping(headers)
                if (!confident) {
                    _sheetState.value = SheetConnectionState.SchemaMismatch(
                        spreadsheetTitle = metadata.title,
                        activeTab = targetTab,
                        availableTabs = metadata.sheetTabs,
                        detectedHeaders = headers,
                        currentMapping = detected
                    )
                    return
                } else {
                    activeMapping = detected
                    settingsStore.setColumnMapping(detected)
                }
            }
        }

        val localItems = db.bahanBakuDao().getAllActiveOnce().associateBy { it.id }.toMutableMap()
        if (remoteRows.size > 1) {
            val remoteParsed = parseBahanRows(remoteRows.drop(1), activeMapping)
            remoteParsed.forEach { remoteItem ->
                val local = localItems[remoteItem.id]
                if (local == null || local.syncStatus == SyncStatus.SYNCED.name) {
                    localItems[remoteItem.id] = remoteItem.copy(syncStatus = SyncStatus.SYNCED.name)
                }
            }
        }

        val mergedList = localItems.values.filter { !it.isDeleted }.sortedBy { it.nama }
        val rowsToWrite = buildList {
            add(ColumnMapping.CANONICAL_HEADERS)
            mergedList.forEach { item ->
                add(
                    listOf(
                        item.id,
                        item.barcode,
                        item.nama,
                        item.kategori,
                        item.stok.toString(),
                        item.stokMinimum.toString(),
                        item.satuan,
                        item.gudang,
                        item.rak,
                        item.bin,
                        item.hpp.toString(),
                        item.supplierName,
                        item.tanggalKadaluarsa,
                        item.fotoUri,
                        item.updatedAt.toString()
                    )
                )
            }
        }

        apiClient.createTabsIfMissing(token, prefs.spreadsheetId, metadata.sheetTabs, STANDARD_TABS)

        apiClient.clearRange(token, prefs.spreadsheetId, "'$targetTab'!A1:O2000")
        val writeRes = apiClient.writeRange(token, prefs.spreadsheetId, "'$targetTab'!A1:O${rowsToWrite.size}", rowsToWrite)
        if (writeRes is SheetsApiResult.HttpError) {
            _sheetState.value = mapHttpErrorToState(writeRes.code, writeRes.message, prefs.spreadsheetId)
            return
        }

        val syncedItems = mergedList.map { it.copy(syncStatus = SyncStatus.SYNCED.name) }
        db.bahanBakuDao().clearSyncedActive()
        db.bahanBakuDao().upsertAll(syncedItems)

        // Mirror synced items to Firestore as well
        syncedItems.forEach { item ->
            firestoreSync.upsertMaterial(item)
        }

        pushSecondaryTables(token, prefs.spreadsheetId)

        db.pendingSyncDao().clearAll()
        val now = System.currentTimeMillis()
        settingsStore.recordSyncTime(now)
        settingsStore.setSpreadsheetConfig(prefs.spreadsheetId, targetTab)

        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
        _sheetState.value = SheetConnectionState.Connected(
            spreadsheetTitle = metadata.title,
            activeTab = targetTab,
            rowCount = syncedItems.size,
            lastSyncedLabel = timeFmt
        )
    }

    suspend fun initializeStandardTabsAndHeaders(): SheetsApiResult<String> {
        val prefs = settingsStore.preferencesFlow.first()
        val token = authManager.cachedAccessToken
            ?: return SheetsApiResult.HttpError(401, "Belum login / belum ada izin Google Sheets.")
        val meta = apiClient.getSpreadsheetMetadata(token, prefs.spreadsheetId)
        return when (meta) {
            is SheetsApiResult.Success -> {
                apiClient.createTabsIfMissing(token, prefs.spreadsheetId, meta.data.sheetTabs, STANDARD_TABS)
                apiClient.writeRange(token, prefs.spreadsheetId, "'BahanBaku'!A1:O1", listOf(ColumnMapping.CANONICAL_HEADERS))
                settingsStore.setSpreadsheetConfig(prefs.spreadsheetId, "BahanBaku")
                settingsStore.setColumnMapping(ColumnMapping())
                syncWithGoogleSheets(forceOverrideMapping = true)
                SheetsApiResult.Success("Tab standar berhasil dibuat & disinkronkan.")
            }
            is SheetsApiResult.HttpError -> meta
            is SheetsApiResult.NetworkError -> meta
        }
    }

    private suspend fun pushSecondaryTables(token: String, spreadsheetId: String) {
        val mutasi = db.mutasiStokDao().getAllOnce().take(500)
        if (mutasi.isNotEmpty()) {
            val rows = listOf(
                listOf("ID", "Bahan ID", "Nama Bahan", "Tipe", "Jumlah", "Satuan", "Stok Sebelum", "Stok Sesudah", "Lokasi", "Catatan", "User", "Role", "Status Approval", "Approved By", "Timestamp")
            ) + mutasi.map {
                listOf(it.id, it.bahanId, it.bahanNama, it.tipe, it.jumlah.toString(), it.satuan, it.stokSebelum.toString(), it.stokSesudah.toString(), it.lokasiGudang, it.catatan, it.actorEmail, it.actorRole, it.approvalStatus, it.approvedBy, it.timestamp.toString())
            }
            apiClient.writeRange(token, spreadsheetId, "'MutasiStok'!A1:O${rows.size}", rows)
        }

        val suppliers = db.supplierDao().getAllOnce()
        if (suppliers.isNotEmpty()) {
            val rows = listOf(
                listOf("ID", "Nama Supplier", "Kategori", "WhatsApp", "Email", "Alamat", "Lead Time (Hari)", "Catatan")
            ) + suppliers.map {
                listOf(it.id, it.nama, it.kategoriUtama, it.phoneWa, it.email, it.alamat, it.leadTimeHari.toString(), it.catatan)
            }
            apiClient.writeRange(token, spreadsheetId, "'Supplier'!A1:H${rows.size}", rows)
        }

        val pembelian = db.pembelianDao().getAllOnce().take(500)
        if (pembelian.isNotEmpty()) {
            val rows = listOf(
                listOf("ID", "Supplier", "Bahan", "Qty", "Satuan", "Harga/Unit", "Total Harga", "No Referensi", "Tanggal", "Operator")
            ) + pembelian.map {
                listOf(it.id, it.supplierNama, it.bahanNama, it.qty.toString(), it.satuan, it.hargaPerUnit.toString(), it.totalHarga.toString(), it.noReferensi, it.tanggal.toString(), it.actorEmail)
            }
            apiClient.writeRange(token, spreadsheetId, "'Pembelian'!A1:J${rows.size}", rows)
        }

        val opnames = db.stockOpnameDao().getAllOnce().take(500)
        if (opnames.isNotEmpty()) {
            val rows = listOf(
                listOf("ID", "Bahan", "Gudang", "Rak/Bin", "Stok Sistem", "Stok Fisik", "Selisih", "Nilai Selisih", "Satuan", "Catatan", "Operator", "Timestamp")
            ) + opnames.map {
                listOf(it.id, it.bahanNama, it.gudang, it.rakBin, it.stokSistem.toString(), it.stokFisik.toString(), it.selisih.toString(), it.nilaiSelisih.toString(), it.satuan, it.catatan, it.actorEmail, it.timestamp.toString())
            }
            apiClient.writeRange(token, spreadsheetId, "'StockOpname'!A1:L${rows.size}", rows)
        }

        val logs = db.activityLogDao().getAllOnce().take(300)
        if (logs.isNotEmpty()) {
            val rows = listOf(
                listOf("ID", "Email", "Role", "Aksi", "Target", "Detail", "Timestamp")
            ) + logs.map {
                listOf(it.id, it.actorEmail, it.actorRole, it.action, it.targetName, it.detail, it.timestamp.toString())
            }
            apiClient.writeRange(token, spreadsheetId, "'ActivityLog'!A1:G${rows.size}", rows)
        }

        val users = db.userMemberDao().getAllOnce()
        if (users.isNotEmpty()) {
            val rows = listOf(
                listOf("Email", "Nama", "Role", "Gudang Tugas", "Aktif")
            ) + users.map {
                listOf(it.email, it.displayName, it.role, it.assignedGudang, it.active.toString())
            }
            apiClient.writeRange(token, spreadsheetId, "'Users'!A1:E${rows.size}", rows)
        }
    }

    private fun parseBahanRows(rows: List<List<String>>, m: ColumnMapping): List<BahanBakuEntity> {
        fun cell(r: List<String>, idx: Int): String = if (idx in r.indices) r[idx].trim() else ""
        fun num(r: List<String>, idx: Int, default: Double = 0.0): Double {
            val raw = cell(r, idx).replace("Rp", "", ignoreCase = true)
                .replace(".", "")
                .replace(",", ".")
                .trim()
            return raw.toDoubleOrNull() ?: default
        }

        return rows.mapIndexedNotNull { index, row ->
            val nama = cell(row, m.namaCol)
            if (nama.isBlank()) return@mapIndexedNotNull null
            val rawId = sanitizeFirestoreId(cell(row, m.idCol).ifBlank { "BHN-${index + 1}" })
            BahanBakuEntity(
                id = rawId,
                barcode = cell(row, m.barcodeCol),
                nama = nama,
                kategori = cell(row, m.kategoriCol).ifBlank { "Umum" },
                stok = num(row, m.stokCol, 0.0),
                stokMinimum = num(row, m.stokMinimumCol, 5.0),
                satuan = cell(row, m.satuanCol).ifBlank { "kg" },
                gudang = cell(row, m.gudangCol).ifBlank { "Gudang Utama" },
                rak = cell(row, m.rakCol).ifBlank { "R-01" },
                bin = cell(row, m.binCol).ifBlank { "B-1" },
                hpp = num(row, m.hppCol, 0.0),
                supplierName = cell(row, m.supplierCol),
                tanggalKadaluarsa = cell(row, m.kadaluarsaCol),
                fotoUri = cell(row, m.fotoUriCol),
                updatedAt = cell(row, m.updatedAtCol).toLongOrNull() ?: System.currentTimeMillis(),
                syncStatus = SyncStatus.SYNCED.name
            )
        }
    }

    private fun mapHttpErrorToState(code: Int, msg: String, spreadsheetId: String): SheetConnectionState {
        return when (code) {
            401 -> SheetConnectionState.AuthRequired("Sesi token Google berakhir ($msg). Silakan otorisasi ulang.")
            403 -> SheetConnectionState.AccessDenied(
                spreadsheetId = spreadsheetId,
                detail = "Akses ke Google Sheet ditolak ($msg). Pastikan akun Google Anda memiliki izin Editor pada spreadsheet ini."
            )
            404 -> SheetConnectionState.NotFound(
                spreadsheetId = spreadsheetId,
                detail = "Spreadsheet ID tidak ditemukan ($msg). Periksa kembali URL/ID Spreadsheet di Pengaturan."
            )
            else -> SheetConnectionState.OfflineCached(0, "Error Google Sheets ($code): $msg")
        }
    }

    suspend fun uploadReportToDrive(fileName: String, mimeType: String, bytes: ByteArray): Result<String> {
        val token = authManager.cachedAccessToken
            ?: return Result.failure(IllegalStateException("Belum login & otorisasi Google Drive."))
        if (!networkMonitor.isCurrentlyOnline()) {
            return Result.failure(IllegalStateException("Perangkat offline. Upload ke Drive butuh koneksi internet."))
        }
        val folderId = when (val f = apiClient.findOrCreateDriveFolder(token, "GudangBahan Exports")) {
            is SheetsApiResult.Success -> f.data
            is SheetsApiResult.HttpError -> return Result.failure(IllegalStateException("Gagal akses Drive: ${f.message}"))
            is SheetsApiResult.NetworkError -> return Result.failure(IllegalStateException(f.message))
        }
        return when (val up = apiClient.uploadFileToDrive(token, fileName, mimeType, bytes, folderId)) {
            is SheetsApiResult.Success -> Result.success(up.data)
            is SheetsApiResult.HttpError -> Result.failure(IllegalStateException("Upload Drive gagal: ${up.message}"))
            is SheetsApiResult.NetworkError -> Result.failure(IllegalStateException(up.message))
        }
    }

    suspend fun backupAllToDrive(xlsxBytes: ByteArray): Result<String> {
        val prefs = settingsStore.preferencesFlow.first()
        val token = authManager.cachedAccessToken
            ?: return Result.failure(IllegalStateException("Belum login & otorisasi Google Drive."))
        if (!networkMonitor.isCurrentlyOnline()) {
            return Result.failure(IllegalStateException("Perangkat sedang offline."))
        }
        val folderId = when (val f = apiClient.findOrCreateDriveFolder(token, "GudangBahan Backups")) {
            is SheetsApiResult.Success -> f.data
            is SheetsApiResult.HttpError -> return Result.failure(IllegalStateException(f.message))
            is SheetsApiResult.NetworkError -> return Result.failure(IllegalStateException(f.message))
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val fileName = "Backup_GudangBahan_$stamp.xlsx"
        return when (val up = apiClient.uploadFileToDrive(
            accessToken = token,
            fileName = fileName,
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            bytes = xlsxBytes,
            folderId = folderId
        )) {
            is SheetsApiResult.Success -> {
                settingsStore.recordBackup(System.currentTimeMillis(), up.data)
                logActivity(prefs, "BACKUP_DRIVE", fileName, "Backup otomatis/manual ke Google Drive")
                Result.success(up.data)
            }
            is SheetsApiResult.HttpError -> Result.failure(IllegalStateException(up.message))
            is SheetsApiResult.NetworkError -> Result.failure(IllegalStateException(up.message))
        }
    }
}
