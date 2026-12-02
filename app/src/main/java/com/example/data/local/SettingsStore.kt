package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ColumnMapping
import com.example.data.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gudang_settings")

data class AppPreferences(
    val spreadsheetId: String = DEFAULT_SPREADSHEET_ID,
    val activeSheetTab: String = "BahanBaku",
    val userEmail: String = "",
    val userName: String = "",
    val userPhotoUrl: String = "",
    val userRole: UserRole = UserRole.ADMIN,
    val autoSyncEnabled: Boolean = true,
    val autoBackupDriveEnabled: Boolean = true,
    val lastSyncTimestamp: Long = 0L,
    val lastBackupTimestamp: Long = 0L,
    val lastBackupDriveUrl: String = "",
    val largeOutThresholdQty: Double = 50.0,
    val largeOutThresholdValue: Double = 5_000_000.0,
    val managerWaNumber: String = "",
    val managerEmail: String = "",
    val darkModeOverride: Boolean? = null,
    val columnMapping: ColumnMapping = ColumnMapping()
) {
    companion object {
        const val DEFAULT_SPREADSHEET_ID = "1rFgxDWYniOzGEOYvPpWJXjRPcqlhwUPogEEtyciw_fc"
        const val DEFAULT_SPREADSHEET_URL =
            "https://docs.google.com/spreadsheets/d/1rFgxDWYniOzGEOYvPpWJXjRPcqlhwUPogEEtyciw_fc/edit?usp=drivesdk"
    }
}

class SettingsStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val SPREADSHEET_ID = stringPreferencesKey("spreadsheet_id")
        val ACTIVE_TAB = stringPreferencesKey("active_sheet_tab")
        val USER_EMAIL = stringPreferencesKey("user_email")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_PHOTO = stringPreferencesKey("user_photo")
        val USER_ROLE = stringPreferencesKey("user_role")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
        val AUTO_BACKUP_DRIVE = booleanPreferencesKey("auto_backup_drive")
        val LAST_SYNC = longPreferencesKey("last_sync")
        val LAST_BACKUP = longPreferencesKey("last_backup")
        val LAST_BACKUP_URL = stringPreferencesKey("last_backup_url")
        val LARGE_OUT_QTY = doublePreferencesKey("large_out_qty")
        val LARGE_OUT_VALUE = doublePreferencesKey("large_out_value")
        val MANAGER_WA = stringPreferencesKey("manager_wa")
        val MANAGER_EMAIL = stringPreferencesKey("manager_email")
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val COLUMN_MAPPING = stringPreferencesKey("column_mapping")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val roleStr = prefs[Keys.USER_ROLE] ?: UserRole.ADMIN.name
        val role = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.ADMIN)
        val mappingStr = prefs[Keys.COLUMN_MAPPING]
        val mapping = if (mappingStr.isNullOrBlank()) {
            ColumnMapping()
        } else {
            runCatching { json.decodeFromString<ColumnMapping>(mappingStr) }
                .getOrDefault(ColumnMapping())
        }
        val darkOverride = when (prefs[Keys.DARK_MODE]) {
            "true" -> true
            "false" -> false
            else -> null
        }

        AppPreferences(
            spreadsheetId = prefs[Keys.SPREADSHEET_ID]?.ifBlank { AppPreferences.DEFAULT_SPREADSHEET_ID }
                ?: AppPreferences.DEFAULT_SPREADSHEET_ID,
            activeSheetTab = prefs[Keys.ACTIVE_TAB] ?: "BahanBaku",
            userEmail = prefs[Keys.USER_EMAIL] ?: "",
            userName = prefs[Keys.USER_NAME] ?: "",
            userPhotoUrl = prefs[Keys.USER_PHOTO] ?: "",
            userRole = role,
            autoSyncEnabled = prefs[Keys.AUTO_SYNC] ?: true,
            autoBackupDriveEnabled = prefs[Keys.AUTO_BACKUP_DRIVE] ?: true,
            lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L,
            lastBackupTimestamp = prefs[Keys.LAST_BACKUP] ?: 0L,
            lastBackupDriveUrl = prefs[Keys.LAST_BACKUP_URL] ?: "",
            largeOutThresholdQty = prefs[Keys.LARGE_OUT_QTY] ?: 50.0,
            largeOutThresholdValue = prefs[Keys.LARGE_OUT_VALUE] ?: 5_000_000.0,
            managerWaNumber = prefs[Keys.MANAGER_WA] ?: "",
            managerEmail = prefs[Keys.MANAGER_EMAIL] ?: "",
            darkModeOverride = darkOverride,
            columnMapping = mapping
        )
    }

    suspend fun updateGoogleUser(email: String, name: String, photoUrl: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_EMAIL] = email
            prefs[Keys.USER_NAME] = name
            prefs[Keys.USER_PHOTO] = photoUrl
        }
    }

    suspend fun clearGoogleUser() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.USER_EMAIL)
            prefs.remove(Keys.USER_NAME)
            prefs.remove(Keys.USER_PHOTO)
        }
    }

    suspend fun setUserRole(role: UserRole) {
        context.dataStore.edit { it[Keys.USER_ROLE] = role.name }
    }

    suspend fun setSpreadsheetConfig(spreadsheetIdOrUrl: String, tabName: String) {
        val extracted = extractSpreadsheetId(spreadsheetIdOrUrl)
        context.dataStore.edit { prefs ->
            prefs[Keys.SPREADSHEET_ID] = extracted
            if (tabName.isNotBlank()) {
                prefs[Keys.ACTIVE_TAB] = tabName.trim()
            }
        }
    }

    suspend fun setColumnMapping(mapping: ColumnMapping) {
        context.dataStore.edit {
            it[Keys.COLUMN_MAPPING] = json.encodeToString(mapping)
        }
    }

    suspend fun setSyncSettings(autoSync: Boolean, autoBackupDrive: Boolean) {
        context.dataStore.edit {
            it[Keys.AUTO_SYNC] = autoSync
            it[Keys.AUTO_BACKUP_DRIVE] = autoBackupDrive
        }
    }

    suspend fun recordSyncTime(timestamp: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC] = timestamp }
    }

    suspend fun recordBackup(timestamp: Long, driveUrl: String) {
        context.dataStore.edit {
            it[Keys.LAST_BACKUP] = timestamp
            it[Keys.LAST_BACKUP_URL] = driveUrl
        }
    }

    suspend fun setThresholdsAndContacts(
        largeQty: Double,
        largeValue: Double,
        waNumber: String,
        email: String
    ) {
        context.dataStore.edit {
            it[Keys.LARGE_OUT_QTY] = largeQty
            it[Keys.LARGE_OUT_VALUE] = largeValue
            it[Keys.MANAGER_WA] = waNumber.trim()
            it[Keys.MANAGER_EMAIL] = email.trim()
        }
    }

    suspend fun setDarkModeOverride(override: Boolean?) {
        context.dataStore.edit {
            if (override == null) it.remove(Keys.DARK_MODE)
            else it[Keys.DARK_MODE] = override.toString()
        }
    }

    companion object {
        fun extractSpreadsheetId(input: String): String {
            val trimmed = input.trim()
            val regex = Regex("/spreadsheets/d/([a-zA-Z0-9-_]+)")
            val match = regex.find(trimmed)
            return match?.groupValues?.getOrNull(1) ?: trimmed.ifBlank {
                AppPreferences.DEFAULT_SPREADSHEET_ID
            }
        }
    }
}
