package com.example.ui

import android.app.Activity
import android.app.Application
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.local.BahanBakuEntity
import com.example.data.local.SupplierEntity
import com.example.data.model.MovementType
import com.example.data.model.SheetConnectionState
import com.example.data.remote.GoogleAuthManager
import com.example.ui.components.AiAssistantDialog
import com.example.ui.components.BahanFormDialog
import com.example.ui.components.ColumnMappingDialog
import com.example.ui.components.PurchaseFormDialog
import com.example.ui.components.StockMovementDialog
import com.example.ui.components.SupplierFormDialog
import com.example.ui.components.SyncStatusPill
import com.example.ui.scanner.BarcodeScannerDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.OperationsScreen
import com.example.ui.screens.RackMapScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.GudangBahanTheme
import com.example.util.ReportExporter
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable object DashboardRoute
@Serializable object InventoryRoute
@Serializable object RackMapRoute
@Serializable object OperationsRoute
@Serializable object SettingsRoute

private data class TopNavItem(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private enum class ScannerPurpose {
    INVENTORY_LOOKUP,
    FORM_FIELD,
    OPNAME_LOOKUP
}

@Composable
fun GudangBahanRoot() {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            val authManager = GoogleAuthManager(app, OkHttpClient())
            authManager.attemptAutoSignIn()
        }
    }

    val user = currentUser
    if (user == null) {
        GudangBahanTheme {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        val uid = user.uid
        val firestore = remember(app) {
            FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
        }
        key(uid) {
            val vm: WarehouseViewModel = viewModel(
                key = uid,
                factory = WarehouseViewModel.Factory(app, firestore, uid)
            )
            GudangBahanApp(viewModel = vm)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GudangBahanApp(viewModel: WarehouseViewModel) {
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isDark = preferences.darkModeOverride ?: androidx.compose.foundation.isSystemInDarkTheme()

    GudangBahanTheme(darkTheme = isDark) {
        val context = LocalContext.current
        val activity = context as? Activity
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }

        val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
        val sheetState by viewModel.sheetState.collectAsStateWithLifecycle()
        val hasToken by viewModel.hasAuthorizedToken.collectAsStateWithLifecycle()
        val cloudSyncError by viewModel.cloudSyncError.collectAsStateWithLifecycle()
        val aiState by viewModel.aiState.collectAsStateWithLifecycle()
        val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
        val bahanList by viewModel.bahanList.collectAsStateWithLifecycle()
        val filteredBahan by viewModel.filteredBahan.collectAsStateWithLifecycle()
        val filterState by viewModel.filterState.collectAsStateWithLifecycle()
        val mutasiList by viewModel.mutasiList.collectAsStateWithLifecycle()
        val pendingApprovals by viewModel.pendingApprovals.collectAsStateWithLifecycle()
        val supplierList by viewModel.supplierList.collectAsStateWithLifecycle()
        val pembelianList by viewModel.pembelianList.collectAsStateWithLifecycle()
        val opnameList by viewModel.opnameList.collectAsStateWithLifecycle()
        val activityLogs by viewModel.activityLogListCompat.collectAsStateWithLifecycle()
        val userMembers by viewModel.userMembers.collectAsStateWithLifecycle()
        val dashboardSummary by viewModel.dashboardSummary.collectAsStateWithLifecycle()

        // Launchers
        val authConsentLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.StartIntentSenderForResult()
        ) { result ->
            viewModel.onAuthorizationIntentResult(result.data)
        }

        val createPdfLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri ->
            if (uri != null) {
                val bytes = viewModel.buildPdfBytes()
                ReportExporter.writeToUri(context, uri, bytes)
                viewModel.emitMessage("Laporan PDF berhasil disimpan.")
            }
        }

        val createCsvLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri != null) {
                val bytes = viewModel.buildCsvBytes()
                ReportExporter.writeToUri(context, uri, bytes)
                viewModel.emitMessage("Laporan CSV berhasil disimpan.")
            }
        }

        val createXlsxLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
        ) { uri ->
            if (uri != null) {
                val bytes = viewModel.buildXlsxBytes()
                ReportExporter.writeToUri(context, uri, bytes)
                viewModel.emitMessage("Laporan XLSX berhasil disimpan.")
            }
        }

        // Modal States
        var showScannerFor by remember { mutableStateOf<ScannerPurpose?>(null) }
        var editingBahan by remember { mutableStateOf<BahanBakuEntity?>(null) }
        var showBahanForm by remember { mutableStateOf(false) }
        var prefilledBarcode by remember { mutableStateOf("") }
        var prefilledLocation by remember { mutableStateOf<Triple<String, String, String>?>(null) }
        var movementTarget by remember { mutableStateOf<Pair<BahanBakuEntity, MovementType>?>(null) }
        var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
        var showSupplierDialog by remember { mutableStateOf(false) }
        var showPurchaseDialog by remember { mutableStateOf(false) }
        var purchasePrefillBahanId by remember { mutableStateOf<String?>(null) }
        var purchasePrefillQty by remember { mutableStateOf<Double?>(null) }
        var showColumnMapper by remember { mutableStateOf(false) }
        var showAiAssistant by remember { mutableStateOf(false) }
        var opsInitialTab by remember { mutableIntStateOf(0) }

        LaunchedEffect(Unit) {
            viewModel.messages.collect { msg ->
                snackbarHostState.showSnackbar(msg)
            }
        }

        val navItems = remember {
            listOf(
                TopNavItem(DashboardRoute, "Dashboard", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
                TopNavItem(InventoryRoute, "Bahan", Icons.Rounded.Inventory2, Icons.Outlined.Inventory2, "nav_inventory"),
                TopNavItem(RackMapRoute, "Peta Rak", Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_rack_map"),
                TopNavItem(OperationsRoute, "Operasi", Icons.Rounded.SwapHoriz, Icons.Outlined.SwapHoriz, "nav_operations"),
                TopNavItem(SettingsRoute, "Pengaturan", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
            )
        }

        val backStack by navController.currentBackStackEntryAsState()
        val currentDestination = backStack?.destination

        fun navigateTo(route: Any) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        val stamp = remember { SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()) }
        val triggerPdfExport = { createPdfLauncher.launch("Laporan_GudangBahan_${stamp.format(Date())}.pdf") }
        val triggerCsvExport = { createCsvLauncher.launch("Laporan_GudangBahan_${stamp.format(Date())}.csv") }
        val triggerXlsxExport = { createXlsxLauncher.launch("Laporan_GudangBahan_${stamp.format(Date())}.xlsx") }

        val triggerGoogleConnect = {
            if (activity != null) {
                viewModel.signInAndAuthorizeGoogle(activity, authConsentLauncher)
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.navigationBars,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        title = {
                            Text(
                                "GudangBahan",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { showAiAssistant = true },
                                modifier = Modifier.testTag("top_ai_assistant_button")
                            ) {
                                Icon(
                                    Icons.Rounded.AutoAwesome,
                                    contentDescription = "Analis Gudang AI Gemini",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            SyncStatusPill(
                                sheetState = sheetState,
                                isOnline = isOnline,
                                pendingCount = pendingSyncCount,
                                onClick = {
                                    if (!hasToken) triggerGoogleConnect()
                                    else if (sheetState is SheetConnectionState.SchemaMismatch) showColumnMapper = true
                                    else viewModel.syncNow()
                                },
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .testTag("top_sync_status_pill")
                            )
                        }
                    )
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar {
                            navItems.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(item.route) },
                                    icon = {
                                        Icon(
                                            if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label, maxLines = 1) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail {
                            navItems.forEach { item ->
                                val selected = currentDestination?.hasRoute(item.route::class) == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(item.route) },
                                    icon = {
                                        Icon(
                                            if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = item.label
                                        )
                                    },
                                    label = { Text(item.label) },
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = DashboardRoute
                        ) {
                            composable<DashboardRoute> {
                                DashboardScreen(
                                    summary = dashboardSummary,
                                    bahanList = bahanList,
                                    preferences = preferences,
                                    sheetState = sheetState,
                                    hasToken = hasToken,
                                    cloudSyncError = cloudSyncError,
                                    onConnectGoogle = triggerGoogleConnect,
                                    onSyncNow = { viewModel.syncNow() },
                                    onOpenSchemaMapper = { showColumnMapper = true },
                                    onOpenScanner = { showScannerFor = ScannerPurpose.INVENTORY_LOOKUP },
                                    onOpenAiAssistant = { showAiAssistant = true },
                                    onNavigateToInventoryLowStock = {
                                        viewModel.updateFilter { it.copy(statusFilter = InventoryStatusFilter.LOW_STOCK) }
                                        navigateTo(InventoryRoute)
                                    },
                                    onNavigateToApprovals = {
                                        opsInitialTab = 0
                                        navigateTo(OperationsRoute)
                                    },
                                    onExportPdfLocal = triggerPdfExport,
                                    onExportCsvLocal = triggerCsvExport,
                                    onExportXlsxLocal = triggerXlsxExport,
                                    onUploadDrive = { fmt -> viewModel.uploadExportToDrive(fmt) },
                                    onCreatePoFromSuggestion = { sug ->
                                        purchasePrefillBahanId = sug.materialId
                                        purchasePrefillQty = sug.recommendedQty
                                        showPurchaseDialog = true
                                    }
                                )
                            }
                            composable<InventoryRoute> {
                                InventoryScreen(
                                    allItems = bahanList,
                                    filteredItems = filteredBahan,
                                    filterState = filterState,
                                    userRole = preferences.userRole,
                                    onUpdateFilter = viewModel::updateFilter,
                                    onOpenScanner = { showScannerFor = ScannerPurpose.INVENTORY_LOOKUP },
                                    onAddNew = {
                                        editingBahan = null
                                        prefilledBarcode = ""
                                        prefilledLocation = null
                                        showBahanForm = true
                                    },
                                    onEditItem = { item ->
                                        editingBahan = item
                                        prefilledBarcode = ""
                                        prefilledLocation = null
                                        showBahanForm = true
                                    },
                                    onDeleteItem = viewModel::deleteBahan,
                                    onQuickMovement = { item, type ->
                                        movementTarget = item to type
                                    }
                                )
                            }
                            composable<RackMapRoute> {
                                RackMapScreen(
                                    items = bahanList,
                                    onAddInLocation = { g, r, b ->
                                        editingBahan = null
                                        prefilledBarcode = ""
                                        prefilledLocation = Triple(g, r, b)
                                        showBahanForm = true
                                    },
                                    onQuickMovement = { item, type ->
                                        movementTarget = item to type
                                    },
                                    onEditItem = { item ->
                                        editingBahan = item
                                        showBahanForm = true
                                    }
                                )
                            }
                            composable<OperationsRoute> {
                                OperationsScreen(
                                    initialTab = opsInitialTab,
                                    userRole = preferences.userRole,
                                    bahanList = bahanList,
                                    mutasiList = mutasiList,
                                    pendingApprovals = pendingApprovals,
                                    supplierList = supplierList,
                                    pembelianList = pembelianList,
                                    opnameList = opnameList,
                                    activityLogs = activityLogs,
                                    onResolveApproval = viewModel::resolveApproval,
                                    onSubmitOpname = viewModel::submitStockOpname,
                                    onOpenScannerForOpname = { showScannerFor = ScannerPurpose.OPNAME_LOOKUP },
                                    onAddSupplier = {
                                        editingSupplier = null
                                        showSupplierDialog = true
                                    },
                                    onEditSupplier = {
                                        editingSupplier = it
                                        showSupplierDialog = true
                                    },
                                    onDeleteSupplier = viewModel::deleteSupplier,
                                    onAddPurchase = {
                                        purchasePrefillBahanId = null
                                        purchasePrefillQty = null
                                        showPurchaseDialog = true
                                    }
                                )
                            }
                            composable<SettingsRoute> {
                                SettingsScreen(
                                    preferences = preferences,
                                    sheetState = sheetState,
                                    hasToken = hasToken,
                                    userMembers = userMembers,
                                    onConnectGoogle = triggerGoogleConnect,
                                    onSignOutGoogle = viewModel::signOutGoogle,
                                    onSaveSheetConfig = viewModel::saveSpreadsheetConfig,
                                    onSyncNow = { viewModel.syncNow() },
                                    onInitStandardTabs = viewModel::initializeStandardTabs,
                                    onOpenColumnMapper = { showColumnMapper = true },
                                    onSaveSyncPrefs = viewModel::saveSyncPreferences,
                                    onBackupDriveNow = { viewModel.backupNowToDrive() },
                                    onSwitchRole = viewModel::switchRole,
                                    onAddTeamMember = viewModel::saveUserMember,
                                    onRemoveTeamMember = viewModel::removeUserMember,
                                    onSaveThresholds = viewModel::saveThresholdsAndContacts,
                                    onExportPdf = triggerPdfExport,
                                    onExportCsv = triggerCsvExport,
                                    onExportXlsx = triggerXlsxExport,
                                    onUploadDrive = { fmt -> viewModel.uploadExportToDrive(fmt) },
                                    onToggleDarkMode = viewModel::setDarkModeOverride
                                )
                            }
                        }
                    }
                }
            }

            // Scanner Dialog
            val activeScanner = showScannerFor
            if (activeScanner != null) {
                BarcodeScannerDialog(
                    onDismiss = { showScannerFor = null },
                    onCodeDetected = { code ->
                        showScannerFor = null
                        when (activeScanner) {
                            ScannerPurpose.FORM_FIELD -> {
                                prefilledBarcode = code
                            }
                            ScannerPurpose.INVENTORY_LOOKUP, ScannerPurpose.OPNAME_LOOKUP -> {
                                val found = viewModel.findBahanByBarcode(code)
                                if (found != null) {
                                    movementTarget = found to MovementType.KELUAR
                                    viewModel.emitMessage("Ditemukan: ${found.nama}")
                                } else {
                                    editingBahan = null
                                    prefilledBarcode = code
                                    prefilledLocation = null
                                    showBahanForm = true
                                    viewModel.emitMessage("Barcode '$code' belum terdaftar — lengkapi data bahan baru.")
                                }
                            }
                        }
                    }
                )
            }

            // Bahan CRUD Dialog
            if (showBahanForm) {
                BahanFormDialog(
                    initialItem = editingBahan,
                    prefilledBarcode = prefilledBarcode,
                    prefilledLocation = prefilledLocation,
                    suppliers = supplierList,
                    onScanBarcodeClick = { showScannerFor = ScannerPurpose.FORM_FIELD },
                    onImportPhoto = viewModel::importPickedPhoto,
                    onExtractPhotoWithAi = viewModel::extractMaterialFromPhotoUri,
                    onDismiss = { showBahanForm = false },
                    onSave = { id, bc, nama, kat, stok, min, sat, gudang, rak, bin, hpp, sup, exp, foto ->
                        viewModel.saveBahan(id, bc, nama, kat, stok, min, sat, gudang, rak, bin, hpp, sup, exp, foto)
                        showBahanForm = false
                    }
                )
            }

            // Quick Stock In / Out Dialog
            val movePair = movementTarget
            if (movePair != null) {
                StockMovementDialog(
                    bahan = movePair.first,
                    type = movePair.second,
                    preferences = preferences,
                    onDismiss = { movementTarget = null },
                    onConfirm = { qty, note ->
                        viewModel.recordMovement(movePair.first, movePair.second, qty, note)
                        movementTarget = null
                    }
                )
            }

            // Supplier Dialog
            if (showSupplierDialog) {
                SupplierFormDialog(
                    initial = editingSupplier,
                    onDismiss = { showSupplierDialog = false },
                    onSave = { id, nama, kat, wa, email, alamat, lead, cat ->
                        viewModel.saveSupplier(id, nama, kat, wa, email, alamat, lead, cat)
                        showSupplierDialog = false
                    }
                )
            }

            // Purchase Dialog
            if (showPurchaseDialog) {
                PurchaseFormDialog(
                    suppliers = supplierList,
                    bahanList = bahanList,
                    preselectedBahanId = purchasePrefillBahanId,
                    preselectedQty = purchasePrefillQty,
                    onDismiss = { showPurchaseDialog = false },
                    onSave = { sup, bahan, qty, total, ref ->
                        viewModel.recordPurchase(sup, bahan, qty, total, ref)
                        showPurchaseDialog = false
                    }
                )
            }

            // Column Mapping Wizard
            if (showColumnMapper) {
                ColumnMappingDialog(
                    schemaMismatch = sheetState as? SheetConnectionState.SchemaMismatch,
                    currentMapping = preferences.columnMapping,
                    onDismiss = { showColumnMapper = false },
                    onApplyMapping = viewModel::applyColumnMapping,
                    onInitStandardTabs = viewModel::initializeStandardTabs
                )
            }

            // Gemini AI Assistant Dialog
            if (showAiAssistant) {
                AiAssistantDialog(
                    aiState = aiState,
                    onAskQuestion = viewModel::askGeminiAssistant,
                    onReset = viewModel::resetAiState,
                    onDismiss = { showAiAssistant = false }
                )
            }
        }
    }
}

private val WarehouseViewModel.activityLogListCompat
    get() = activityLogs
