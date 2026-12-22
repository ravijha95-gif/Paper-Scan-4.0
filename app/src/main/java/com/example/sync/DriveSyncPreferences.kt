package com.example.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.driveSyncDataStore: DataStore<Preferences> by preferencesDataStore(name = "google_drive_sync_prefs")

data class DriveSyncSettings(
    val isConnected: Boolean = false,
    val accountEmail: String? = null,
    val accountName: String? = null,
    val driveFolderId: String? = null,
    val autoSyncEnabled: Boolean = false,
    val wifiOnly: Boolean = false,
    val uploadQualityName: String = "REGULAR", // HIGH, REGULAR, LOW
    val lastSyncTimeMillis: Long = 0L
)

/**
 * Stores non-sensitive Google Drive sync preferences in DataStore.
 * OAuth access tokens are NEVER persisted here — they are managed exclusively
 * by Google Play Services AuthorizationClient.
 */
class DriveSyncPreferences(private val context: Context) {

    private object Keys {
        val IS_CONNECTED = booleanPreferencesKey("is_connected")
        val ACCOUNT_EMAIL = stringPreferencesKey("account_email")
        val ACCOUNT_NAME = stringPreferencesKey("account_name")
        val DRIVE_FOLDER_ID = stringPreferencesKey("drive_folder_id")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val WIFI_ONLY = booleanPreferencesKey("wifi_only")
        val UPLOAD_QUALITY = stringPreferencesKey("upload_quality")
        val LAST_SYNC_TIME = longPreferencesKey("last_sync_time")
    }

    val settingsFlow: Flow<DriveSyncSettings> = context.driveSyncDataStore.data.map { prefs ->
        DriveSyncSettings(
            isConnected = prefs[Keys.IS_CONNECTED] ?: false,
            accountEmail = prefs[Keys.ACCOUNT_EMAIL],
            accountName = prefs[Keys.ACCOUNT_NAME],
            driveFolderId = prefs[Keys.DRIVE_FOLDER_ID],
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: false,
            wifiOnly = prefs[Keys.WIFI_ONLY] ?: false,
            uploadQualityName = prefs[Keys.UPLOAD_QUALITY] ?: "REGULAR",
            lastSyncTimeMillis = prefs[Keys.LAST_SYNC_TIME] ?: 0L
        )
    }

    suspend fun saveConnectedAccount(email: String?, displayName: String?) {
        context.driveSyncDataStore.edit { prefs ->
            prefs[Keys.IS_CONNECTED] = true
            if (!email.isNullOrBlank()) prefs[Keys.ACCOUNT_EMAIL] = email
            if (!displayName.isNullOrBlank()) prefs[Keys.ACCOUNT_NAME] = displayName
        }
    }

    suspend fun saveDriveFolderId(folderId: String) {
        context.driveSyncDataStore.edit { prefs ->
            prefs[Keys.DRIVE_FOLDER_ID] = folderId
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.driveSyncDataStore.edit { prefs ->
            prefs[Keys.AUTO_SYNC_ENABLED] = enabled
        }
    }

    suspend fun setWifiOnly(wifiOnly: Boolean) {
        context.driveSyncDataStore.edit { prefs ->
            prefs[Keys.WIFI_ONLY] = wifiOnly
        }
    }

    suspend fun setUploadQuality(qualityName: String) {
        context.driveSyncDataStore.edit { prefs ->
            prefs[Keys.UPLOAD_QUALITY] = qualityName
        }
    }

    suspend fun setLastSyncTime(timeMillis: Long) {
        context.driveSyncDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_TIME] = timeMillis
        }
    }

    suspend fun clearConnection() {
        context.driveSyncDataStore.edit { prefs ->
            prefs[Keys.IS_CONNECTED] = false
            prefs.remove(Keys.ACCOUNT_EMAIL)
            prefs.remove(Keys.ACCOUNT_NAME)
            prefs.remove(Keys.DRIVE_FOLDER_ID)
            prefs[Keys.AUTO_SYNC_ENABLED] = false
            prefs[Keys.LAST_SYNC_TIME] = 0L
        }
    }
}
