package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ActivityLogEntity
import com.example.data.local.AppDatabase
import com.example.data.local.AppPreferences
import com.example.data.local.BahanBakuEntity
import com.example.data.local.MutasiStokEntity
import com.example.data.local.PembelianEntity
import com.example.data.local.SettingsStore
import com.example.data.local.StockOpnameEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.UserMemberEntity
import com.example.data.model.ApprovalStatus
import com.example.data.model.CategoryChartEntry
import com.example.data.model.ColumnMapping
import com.example.data.model.DailyMovementEntry
import com.example.data.model.DashboardSummary
import com.example.data.model.ExpiryHealth
import com.example.data.model.MovementType
import com.example.data.model.ReorderSuggestion
import com.example.data.model.SheetConnectionState
import com.example.data.model.SyncStatus
import com.example.data.model.UserRole
import com.example.data.remote.AiExtractedMaterial
import com.example.data.remote.AiStreamEvent
import com.example.data.remote.AuthorizationOutcome
import com.example.data.remote.FirestoreCloudSync
import com.example.data.remote.GeminiInventoryAssistant
import com.example.data.remote.GoogleAuthManager
import com.example.data.remote.GoogleSheetsDriveClient
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.SheetsApiResult
import com.example.data.repository.WarehouseRepository
import com.example.util.AlertIntentHelper
import com.example.util.ReportExporter
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class InventoryStatusFilter(val label: String) {
    ALL("Semua"),
    LOW_STOCK("Stok Menipis"),
    EXPIRING("Expired / Segera"),
    PENDING_SYNC("Antre Sync")
}

enum class InventorySortOption(val label: String) {
    NAME_ASC("Nama A-Z"),
    STOCK_ASC("Stok Terendah"),
    VALUE_DESC("Nilai HPP Tertinggi"),
    EXPIRY_ASC("Expired Terdekat")
}

data class InventoryFilterState(
    val query: String = "",
    val selectedCategory: String = "Semua",
    val selectedWarehouse: String = "Semua",
    val statusFilter: InventoryStatusFilter = InventoryStatusFilter.ALL,
    val sortOption: InventorySortOption = InventorySortOption.NAME_ASC
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

class WarehouseViewModel(
    private val app: Application,
    private val firestore: FirebaseFirestore,
    val currentUserId: String
) : ViewModel() {

    private val db = AppDatabase.getInstance(app)
    private val settingsStore = SettingsStore(app)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    private val authManager = GoogleAuthManager(app, httpClient)
    private val apiClient = GoogleSheetsDriveClient(httpClient)
    private val networkMonitor = NetworkMonitor(app)
    private val firestoreSync = FirestoreCloudSync(firestore)
    private val geminiAssistant = GeminiInventoryAssistant()
    private val repository = WarehouseRepository(
        context = app,
        db = db,
        settingsStore = settingsStore,
        authManager = authManager,
        apiClient = apiClient,
        networkMonitor = networkMonitor,
        firestoreSync = firestoreSync,
        currentUserId = currentUserId
    )

    val preferences: StateFlow<AppPreferences> = repository.preferencesFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences()
    )
    val isOnline: StateFlow<Boolean> = repository.isOnlineFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    val sheetState: StateFlow<SheetConnectionState> = repository.sheetState.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), SheetConnectionState.Idle
    )
    val bahanList: StateFlow<List<BahanBakuEntity>> = repository.bahanFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val mutasiList: StateFlow<List<MutasiStokEntity>> = repository.mutasiFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val pendingApprovals: StateFlow<List<MutasiStokEntity>> = repository.pendingApprovalsFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val supplierList: StateFlow<List<SupplierEntity>> = repository.supplierFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val pembelianList: StateFlow<List<PembelianEntity>> = repository.pembelianFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val opnameList: StateFlow<List<StockOpnameEntity>> = repository.opnameFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val activityLogs: StateFlow<List<ActivityLogEntity>> = repository.activityLogFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val userMembers: StateFlow<List<UserMemberEntity>> = repository.userMembersFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCountFlow.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 0
    )

    private val _filterState = MutableStateFlow(InventoryFilterState())
    val filterState: StateFlow<InventoryFilterState> = _filterState.asStateFlow()

    val filteredBahan: StateFlow<List<BahanBakuEntity>> = combine(bahanList, _filterState) { items, filter ->
        val q = filter.query.trim().lowercase()
        items.filter { item ->
            val matchesQuery = q.isBlank() ||
                item.nama.lowercase().contains(q) ||
                item.id.lowercase().contains(q) ||
                item.barcode.lowercase().contains(q) ||
                item.supplierName.lowercase().contains(q) ||
                item.rak.lowercase().contains(q) ||
                item.bin.lowercase().contains(q)
            val matchesCat = filter.selectedCategory == "Semua" ||
                item.kategori.equals(filter.selectedCategory, ignoreCase = true)
            val matchesGudang = filter.selectedWarehouse == "Semua" ||
                item.gudang.equals(filter.selectedWarehouse, ignoreCase = true)
            val matchesStatus = when (filter.statusFilter) {
                InventoryStatusFilter.ALL -> true
                InventoryStatusFilter.LOW_STOCK -> item.isLowStock
                InventoryStatusFilter.EXPIRING -> item.expiryHealth() == ExpiryHealth.EXPIRED ||
                    item.expiryHealth() == ExpiryHealth.EXPIRING_SOON
                InventoryStatusFilter.PENDING_SYNC -> item.syncStatus != SyncStatus.SYNCED.name
            }
            matchesQuery && matchesCat && matchesGudang && matchesStatus
        }.let { list ->
            when (filter.sortOption) {
                InventorySortOption.NAME_ASC -> list.sortedBy { it.nama.lowercase() }
                InventorySortOption.STOCK_ASC -> list.sortedBy { it.stok }
                InventorySortOption.VALUE_DESC -> list.sortedByDescending { it.totalValue }
                InventorySortOption.EXPIRY_ASC -> list.sortedBy { it.daysUntilExpiry() ?: Long.MAX_VALUE }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardSummary: StateFlow<DashboardSummary> = combine(
        bahanList, mutasiList, supplierList, pendingApprovals, pendingSyncCount
    ) { items, mutasi, suppliers, approvals, pendingSync ->
        val supplierMap = suppliers.associateBy { it.nama.lowercase() }
        val totalVal = items.sumOf { it.totalValue }
        val lowItems = items.filter { it.isLowStock }
        val expSoon = items.count { it.expiryHealth() == ExpiryHealth.EXPIRING_SOON }
        val expired = items.count { it.expiryHealth() == ExpiryHealth.EXPIRED }

        val catGroups = items.groupBy { it.kategori.ifBlank { "Umum" } }
            .map { (cat, list) ->
                CategoryChartEntry(
                    category = cat,
                    itemCount = list.size,
                    totalValue = list.sumOf { it.totalValue }
                )
            }.sortedByDescending { it.totalValue }

        val dayFmt = SimpleDateFormat("dd/MM", Locale.getDefault())
        val cal = Calendar.getInstance()
        val days = (6 downTo 0).map { offset ->
            val c = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -offset) }
            c.set(Calendar.HOUR_OF_DAY, 0)
            c.set(Calendar.MINUTE, 0)
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
            val start = c.timeInMillis
            val end = start + TimeUnit.DAYS.toMillis(1)
            val dayMutasi = mutasi.filter {
                it.timestamp in start until end && it.approvalStatus == ApprovalStatus.APPROVED.name
            }
            DailyMovementEntry(
                dayLabel = dayFmt.format(Date(start)),
                masukQty = dayMutasi.filter { it.tipe == MovementType.MASUK.name }.sumOf { it.jumlah },
                keluarQty = dayMutasi.filter { it.tipe == MovementType.KELUAR.name }.sumOf { it.jumlah }
            )
        }

        val suggestions = lowItems.map { item ->
            val targetStock = (item.stokMinimum * 2.0).coerceAtLeast(item.stokMinimum + 5.0)
            val recQty = (targetStock - item.stok).coerceAtLeast(1.0)
            val sup = supplierMap[item.supplierName.lowercase()]
            val urgency = if (item.stok <= 0.0 || item.stok <= item.stokMinimum * 0.5) 2 else 1
            ReorderSuggestion(
                materialId = item.id,
                nama = item.nama,
                kategori = item.kategori,
                currentStock = item.stok,
                minStock = item.stokMinimum,
                satuan = item.satuan,
                recommendedQty = recQty,
                estimatedCost = recQty * item.hpp,
                supplierName = item.supplierName.ifBlank { sup?.nama ?: "Belum ditentukan" },
                supplierPhone = sup?.phoneWa ?: "",
                supplierEmail = sup?.email ?: "",
                urgencyLevel = urgency
            )
        }.sortedByDescending { it.urgencyLevel }

        DashboardSummary(
            totalSku = items.size,
            totalUnits = items.sumOf { it.stok },
            totalInventoryValue = totalVal,
            lowStockCount = lowItems.size,
            expiringSoonCount = expSoon,
            expiredCount = expired,
            pendingSyncCount = pendingSync,
            pendingApprovalCount = approvals.size,
            categoryBreakdown = catGroups,
            dailyMovements = days,
            reorderSuggestions = suggestions
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardSummary())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _hasAuthorizedToken = MutableStateFlow(false)
    val hasAuthorizedToken: StateFlow<Boolean> = _hasAuthorizedToken.asStateFlow()

    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private var aiJob: Job? = null
    private val cloudListenerJobs = mutableListOf<Job>()

    init {
        syncUserProfileFromFirebaseAuth()
        startFirestoreRealtimeSync()

        viewModelScope.launch {
            isOnline.collect { online ->
                if (online && _hasAuthorizedToken.value && preferences.value.autoSyncEnabled) {
                    repository.tryAutoSyncIfEnabled()
                }
            }
        }
    }

    private fun syncUserProfileFromFirebaseAuth() {
        val user = Firebase.auth.currentUser ?: return
        val email = user.email.orEmpty()
        if (email.isNotBlank()) {
            viewModelScope.launch {
                val name = user.displayName.orEmpty().ifBlank { email.substringBefore("@") }
                val photo = user.photoUrl?.toString().orEmpty()
                settingsStore.updateGoogleUser(email, name, photo)
            }
        }
    }

    private fun startFirestoreRealtimeSync() {
        fun <T> launchStream(
            flow: kotlinx.coroutines.flow.Flow<Result<List<T>>>,
            onSuccess: suspend (List<T>) -> Unit
        ) {
            val job = viewModelScope.launch {
                flow
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        _cloudSyncError.value = rootError.localizedMessage ?: "Gagal sinkronisasi Firestore."
                    }
                    .collect { result ->
                        result.onSuccess { items ->
                            _cloudSyncError.value = null
                            onSuccess(items)
                        }.onFailure { err ->
                            _cloudSyncError.value = err.localizedMessage ?: "Sinkronisasi cloud tertunda."
                        }
                    }
            }
            cloudListenerJobs.add(job)
        }

        launchStream(repository.observeCloudMaterials()) { repository.mergeRemoteMaterialsFromFirestore(it) }
        launchStream(repository.observeCloudMovements()) { repository.mergeRemoteMovementsFromFirestore(it) }
        launchStream(repository.observeCloudSuppliers()) { repository.mergeRemoteSuppliersFromFirestore(it) }
        launchStream(repository.observeCloudPurchases()) { repository.mergeRemotePurchasesFromFirestore(it) }
        launchStream(repository.observeCloudOpnames()) { repository.mergeRemoteOpnamesFromFirestore(it) }
        launchStream(repository.observeCloudActivityLogs()) { repository.mergeRemoteLogsFromFirestore(it) }
        launchStream(repository.observeCloudTeamMembers()) { repository.mergeRemoteMembersFromFirestore(it) }
    }

    override fun onCleared() {
        super.onCleared()
        cloudListenerJobs.forEach { it.cancel() }
        cloudListenerJobs.clear()
        aiJob?.cancel()
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun updateFilter(transform: (InventoryFilterState) -> InventoryFilterState) {
        _filterState.value = transform(_filterState.value)
    }

    fun findBahanByBarcode(code: String): BahanBakuEntity? {
        val clean = code.trim()
        return bahanList.value.firstOrNull {
            it.barcode.equals(clean, ignoreCase = true) || it.id.equals(clean, ignoreCase = true)
        }
    }

    fun askGeminiAssistant(question: String) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            geminiAssistant.streamInventoryQuestion(
                question = cleanQuestion,
                summary = dashboardSummary.value,
                items = bahanList.value,
                recentMovements = mutasiList.value
            ).collect { event ->
                when (event) {
                    is AiStreamEvent.Chunk -> _aiState.value = AiUiState.Streaming(event.accumulatedText)
                    is AiStreamEvent.Completed -> _aiState.value = AiUiState.Success(event.finalText)
                    is AiStreamEvent.Error -> _aiState.value = AiUiState.Error(event.message)
                }
            }
        }
    }

    fun resetAiState() {
        aiJob?.cancel()
        _aiState.value = AiUiState.Idle
    }

    suspend fun extractMaterialFromPhotoUri(uri: Uri): Result<AiExtractedMaterial> {
        return try {
            val bitmap = withContext(Dispatchers.IO) { decodeScaledBitmap(uri) }
                ?: return Result.failure(IllegalStateException("Gagal membaca gambar terpilih."))
            geminiAssistant.extractMaterialFromPhoto(bitmap)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("WarehouseViewModel", "Photo extraction error", e)
            Result.failure(e)
        }
    }

    private fun decodeScaledBitmap(uri: Uri): Bitmap? {
        val resolver = app.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sample = 1
        while (maxDim / sample > 1280) sample *= 2
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
    }

    fun signInAndAuthorizeGoogle(
        activity: Activity,
        consentLauncher: ActivityResultLauncher<IntentSenderRequest>
    ) {
        viewModelScope.launch {
            val existingUser = Firebase.auth.currentUser
            val email = if (existingUser?.email.isNullOrBlank()) {
                val signInRes = authManager.signInWithGoogle(activity)
                val account = signInRes.getOrNull()
                if (account != null) {
                    settingsStore.updateGoogleUser(account.email, account.displayName, account.photoUrl)
                    val existingMember = userMembers.value.firstOrNull { it.email.equals(account.email, ignoreCase = true) }
                    if (existingMember != null) {
                        val role = runCatching { UserRole.valueOf(existingMember.role) }.getOrDefault(UserRole.STAFF)
                        settingsStore.setUserRole(role)
                    } else {
                        val assignedRole = if (userMembers.value.isEmpty()) UserRole.ADMIN else UserRole.STAFF
                        settingsStore.setUserRole(assignedRole)
                        repository.upsertUserMember(
                            UserMemberEntity(
                                email = account.email,
                                displayName = account.displayName,
                                role = assignedRole.name
                            )
                        )
                    }
                    emitMessage("Masuk sebagai ${account.email}")
                    account.email
                } else {
                    emitMessage("Melanjutkan ke otorisasi Google Sheets & Drive...")
                    preferences.value.userEmail
                }
            } else {
                existingUser.email
            }

            requestGoogleScopes(activity, email, consentLauncher)
        }
    }

    fun requestGoogleScopes(
        activity: Activity,
        email: String?,
        consentLauncher: ActivityResultLauncher<IntentSenderRequest>
    ) {
        viewModelScope.launch {
            when (val outcome = authManager.requestSheetsAndDriveAuthorization(activity, email, consentLauncher)) {
                is AuthorizationOutcome.Authorized -> onTokenGranted(outcome.accessToken)
                is AuthorizationOutcome.ResolutionLaunched -> Unit
                is AuthorizationOutcome.Error -> emitMessage(outcome.message)
            }
        }
    }

    fun onAuthorizationIntentResult(data: Intent?) {
        viewModelScope.launch {
            val res = authManager.parseAuthorizationIntentResult(data)
            res.onSuccess { token ->
                onTokenGranted(token)
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Otorisasi dibatalkan.")
            }
        }
    }

    private suspend fun onTokenGranted(token: String) {
        _hasAuthorizedToken.value = true
        val info = authManager.fetchUserInfo(token)
        if (info != null && info.email.isNotBlank()) {
            settingsStore.updateGoogleUser(info.email, info.displayName, info.photoUrl)
        }
        emitMessage("Izin Google Sheets & Drive aktif. Menyinkronkan data...")
        repository.syncWithGoogleSheets()
        val low = dashboardSummary.value.lowStockCount
        val exp = dashboardSummary.value.expiredCount + dashboardSummary.value.expiringSoonCount
        AlertIntentHelper.postLocalStockNotification(app, low, exp)
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            // Cancel Firestore listeners before auth.signOut() to avoid PERMISSION_DENIED teardown races
            cloudListenerJobs.forEach { it.cancel() }
            cloudListenerJobs.clear()
            authManager.signOut()
            _hasAuthorizedToken.value = false
            settingsStore.clearGoogleUser()
            emitMessage("Berhasil keluar dari akun Google.")
        }
    }

    fun syncNow(forceOverrideMapping: Boolean = false) {
        viewModelScope.launch {
            repository.syncWithGoogleSheets(forceOverrideMapping = forceOverrideMapping)
            val prefs = settingsStore.preferencesFlow.first()
            if (prefs.autoBackupDriveEnabled &&
                _hasAuthorizedToken.value &&
                System.currentTimeMillis() - prefs.lastBackupTimestamp > TimeUnit.HOURS.toMillis(12)
            ) {
                backupNowToDrive(silent = true)
            }
        }
    }

    fun initializeStandardTabs() {
        viewModelScope.launch {
            when (val res = repository.initializeStandardTabsAndHeaders()) {
                is SheetsApiResult.Success -> emitMessage(res.data)
                is SheetsApiResult.HttpError -> emitMessage("Gagal inisialisasi (${res.code}): ${res.message}")
                is SheetsApiResult.NetworkError -> emitMessage(res.message)
            }
        }
    }

    fun applyColumnMapping(mapping: ColumnMapping) {
        viewModelScope.launch {
            settingsStore.setColumnMapping(mapping)
            repository.syncWithGoogleSheets(forceOverrideMapping = true)
        }
    }

    fun saveSpreadsheetConfig(urlOrId: String, tabName: String) {
        viewModelScope.launch {
            settingsStore.setSpreadsheetConfig(urlOrId, tabName)
            emitMessage("Konfigurasi Spreadsheet disimpan.")
            if (_hasAuthorizedToken.value) repository.syncWithGoogleSheets()
        }
    }

    fun saveBahan(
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
    ) {
        viewModelScope.launch {
            val isNew = existingId.isNullOrBlank()
            val id = existingId ?: "BHN-${UUID.randomUUID().toString().take(6).uppercase()}"
            val entity = BahanBakuEntity(
                id = id,
                barcode = barcode.trim(),
                nama = nama.trim(),
                kategori = kategori.trim().ifBlank { "Umum" },
                stok = stok,
                stokMinimum = stokMin,
                satuan = satuan.trim().ifBlank { "kg" },
                gudang = gudang.trim().ifBlank { "Gudang Utama" },
                rak = rak.trim().ifBlank { "R-01" },
                bin = bin.trim().ifBlank { "B-1" },
                hpp = hpp,
                supplierName = supplier.trim(),
                tanggalKadaluarsa = kadaluarsa.trim(),
                fotoUri = fotoUri
            )
            repository.upsertBahan(entity, isNew = isNew)
                .onFailure { emitMessage("Tersimpan lokal; sync cloud gagal: ${it.localizedMessage}") }
            emitMessage(if (isNew) "Bahan '${entity.nama}' ditambahkan." else "Bahan '${entity.nama}' diperbarui.")
        }
    }

    fun deleteBahan(item: BahanBakuEntity) {
        viewModelScope.launch {
            repository.deleteBahan(item)
                .onFailure { emitMessage("Dihapus lokal; sync cloud gagal: ${it.localizedMessage}") }
            emitMessage("Bahan '${item.nama}' dihapus.")
        }
    }

    suspend fun importPickedPhoto(uri: Uri): String {
        return repository.copyPhotoToInternalStorage(uri)
    }

    fun recordMovement(bahan: BahanBakuEntity, type: MovementType, qty: Double, note: String) {
        viewModelScope.launch {
            val res = repository.recordStockMovement(bahan, type, qty, note)
            res.onSuccess { mut ->
                if (mut.approvalStatus == ApprovalStatus.PENDING_APPROVAL.name) {
                    emitMessage("Stok keluar besar diajukan & menunggu approval Admin.")
                } else {
                    emitMessage("${type.label} ${AlertIntentHelper.formatQty(qty)} ${bahan.satuan} dicatat.")
                }
            }.onFailure { err ->
                emitMessage(err.localizedMessage ?: "Gagal mencatat mutasi stok.")
            }
        }
    }

    fun resolveApproval(mutasi: MutasiStokEntity, approve: Boolean) {
        viewModelScope.launch {
            repository.resolveLargeOutApproval(mutasi, approve)
                .onSuccess {
                    emitMessage(if (approve) "Stok keluar disetujui." else "Permintaan stok keluar ditolak.")
                }
                .onFailure {
                    emitMessage(it.localizedMessage ?: "Gagal memproses approval.")
                }
        }
    }

    fun saveSupplier(
        existingId: String?,
        nama: String,
        kategori: String,
        phoneWa: String,
        email: String,
        alamat: String,
        leadTimeHari: Int,
        catatan: String
    ) {
        viewModelScope.launch {
            val entity = SupplierEntity(
                id = existingId ?: "SUP-${UUID.randomUUID().toString().take(6).uppercase()}",
                nama = nama.trim(),
                kategoriUtama = kategori.trim(),
                phoneWa = phoneWa.trim(),
                email = email.trim(),
                alamat = alamat.trim(),
                leadTimeHari = leadTimeHari.coerceAtLeast(1),
                catatan = catatan.trim()
            )
            repository.saveSupplier(entity)
                .onFailure { emitMessage("Tersimpan lokal; sync cloud gagal: ${it.localizedMessage}") }
            emitMessage("Supplier '${entity.nama}' tersimpan.")
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            repository.deleteSupplier(supplier)
                .onFailure { emitMessage("Dihapus lokal; sync cloud gagal: ${it.localizedMessage}") }
            emitMessage("Supplier '${supplier.nama}' dihapus.")
        }
    }

    fun recordPurchase(
        supplier: SupplierEntity,
        bahan: BahanBakuEntity,
        qty: Double,
        totalHarga: Double,
        noReferensi: String
    ) {
        viewModelScope.launch {
            repository.recordPurchase(supplier, bahan, qty, totalHarga, noReferensi)
                .onFailure { emitMessage("Tersimpan lokal; sync cloud gagal: ${it.localizedMessage}") }
            emitMessage("Pembelian +${AlertIntentHelper.formatQty(qty)} ${bahan.satuan} dicatat & HPP diperbarui.")
        }
    }

    fun submitStockOpname(bahan: BahanBakuEntity, stokFisik: Double, catatan: String) {
        viewModelScope.launch {
            repository.submitStockOpname(bahan, stokFisik, catatan)
                .onFailure { emitMessage("Tersimpan lokal; sync cloud gagal: ${it.localizedMessage}") }
            emitMessage("Stock Opname '${bahan.nama}' tersimpan.")
        }
    }

    fun switchRole(role: UserRole) {
        viewModelScope.launch {
            settingsStore.setUserRole(role)
            emitMessage("Mode pengguna aktif: ${role.label}")
        }
    }

    fun saveUserMember(email: String, name: String, role: UserRole, gudang: String) {
        viewModelScope.launch {
            repository.upsertUserMember(
                UserMemberEntity(
                    email = email.trim(),
                    displayName = name.trim().ifBlank { email.substringBefore("@") },
                    role = role.name,
                    assignedGudang = gudang.ifBlank { "Semua Gudang" }
                )
            ).onFailure { emitMessage("Tersimpan lokal; sync cloud gagal: ${it.localizedMessage}") }
            emitMessage("Anggota tim '$email' diperbarui sebagai ${role.label}.")
        }
    }

    fun removeUserMember(email: String) {
        viewModelScope.launch {
            repository.removeUserMember(email)
            emitMessage("Anggota '$email' dihapus.")
        }
    }

    fun saveSyncPreferences(autoSync: Boolean, autoBackupDrive: Boolean) {
        viewModelScope.launch {
            settingsStore.setSyncSettings(autoSync, autoBackupDrive)
        }
    }

    fun saveThresholdsAndContacts(largeQty: Double, largeValue: Double, wa: String, email: String) {
        viewModelScope.launch {
            settingsStore.setThresholdsAndContacts(largeQty, largeValue, wa, email)
            emitMessage("Pengaturan approval & kontak alert disimpan.")
        }
    }

    fun setDarkModeOverride(override: Boolean?) {
        viewModelScope.launch {
            settingsStore.setDarkModeOverride(override)
        }
    }

    fun buildPdfBytes(): ByteArray = ReportExporter.generatePdfBytes(bahanList.value, mutasiList.value)

    fun buildCsvBytes(): ByteArray = ReportExporter.generateCsvBytes(bahanList.value)

    fun buildXlsxBytes(): ByteArray = ReportExporter.generateXlsxBytes(
        bahanList.value, mutasiList.value, supplierList.value, pembelianList.value, opnameList.value
    )

    fun uploadExportToDrive(format: String) {
        viewModelScope.launch {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
            val (fileName, mime, bytes) = when (format.uppercase()) {
                "PDF" -> Triple(
                    "Laporan_GudangBahan_$stamp.pdf",
                    "application/pdf",
                    buildPdfBytes()
                )
                "CSV" -> Triple(
                    "Laporan_GudangBahan_$stamp.csv",
                    "text/csv",
                    buildCsvBytes()
                )
                else -> Triple(
                    "Laporan_GudangBahan_$stamp.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    buildXlsxBytes()
                )
            }
            repository.uploadReportToDrive(fileName, mime, bytes)
                .onSuccess { emitMessage("Berhasil diunggah ke Google Drive: $fileName") }
                .onFailure { err -> emitMessage(err.localizedMessage ?: "Gagal unggah ke Drive.") }
        }
    }

    fun backupNowToDrive(silent: Boolean = false) {
        viewModelScope.launch {
            val bytes = buildXlsxBytes()
            repository.backupAllToDrive(bytes)
                .onSuccess {
                    if (!silent) emitMessage("Backup penuh berhasil disimpan ke Google Drive.")
                }
                .onFailure { err ->
                    if (!silent) emitMessage(err.localizedMessage ?: "Gagal backup ke Drive.")
                }
        }
    }

    class Factory(
        private val app: Application,
        private val firestore: FirebaseFirestore,
        private val currentUserId: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WarehouseViewModel(app, firestore, currentUserId) as T
        }
    }
}
