package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.ai.AiProviderType
import com.example.data.model.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "test_yourself_prefs")

data class LocalSettingsSnapshot(
    val themeMode: AppThemeMode = AppThemeMode.BLACK_WHITE,
    val syncLauncherIcon: Boolean = true,
    val lastBackupAt: Long = 0L,
    val lastSharedSyncAt: Long = 0L,
    val lastSharedSyncError: String? = null,
    val lastSharedSyncSummary: String = "",
    val aiProviderType: AiProviderType = AiProviderType.NONE
)

/**
 * Strictly local device preferences stored via Jetpack DataStore.
 * No personal settings or sync timestamps are ever uploaded or shared.
 */
class ThemePreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("local_theme_mode")
        val SYNC_LAUNCHER_ICON = booleanPreferencesKey("local_sync_launcher_icon")
        val LAST_BACKUP_AT = longPreferencesKey("local_last_backup_at")
        val LAST_SHARED_SYNC_AT = longPreferencesKey("shared_last_sync_at")
        val LAST_SHARED_SYNC_ERROR = stringPreferencesKey("shared_last_sync_error")
        val LAST_SHARED_SYNC_SUMMARY = stringPreferencesKey("shared_last_sync_summary")
        val AI_PROVIDER_TYPE = stringPreferencesKey("optional_ai_provider_type")
    }

    val themeMode: Flow<AppThemeMode> = context.settingsDataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val syncLauncherIcon: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.SYNC_LAUNCHER_ICON] ?: true
    }

    val lastBackupAt: Flow<Long> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.LAST_BACKUP_AT] ?: 0L
    }

    val lastSharedSyncAt: Flow<Long> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.LAST_SHARED_SYNC_AT] ?: 0L
    }

    val lastSharedSyncError: Flow<String?> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.LAST_SHARED_SYNC_ERROR]?.takeIf { it.isNotBlank() }
    }

    val lastSharedSyncSummary: Flow<String> = context.settingsDataStore.data.map { prefs ->
        prefs[Keys.LAST_SHARED_SYNC_SUMMARY].orEmpty()
    }

    val aiProviderType: Flow<AiProviderType> = context.settingsDataStore.data.map { prefs ->
        AiProviderType.fromStorageKey(prefs[Keys.AI_PROVIDER_TYPE])
    }

    suspend fun getSnapshot(): LocalSettingsSnapshot {
        val prefs = context.settingsDataStore.data.first()
        return LocalSettingsSnapshot(
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            syncLauncherIcon = prefs[Keys.SYNC_LAUNCHER_ICON] ?: true,
            lastBackupAt = prefs[Keys.LAST_BACKUP_AT] ?: 0L,
            lastSharedSyncAt = prefs[Keys.LAST_SHARED_SYNC_AT] ?: 0L,
            lastSharedSyncError = prefs[Keys.LAST_SHARED_SYNC_ERROR]?.takeIf { it.isNotBlank() },
            lastSharedSyncSummary = prefs[Keys.LAST_SHARED_SYNC_SUMMARY].orEmpty(),
            aiProviderType = AiProviderType.fromStorageKey(prefs[Keys.AI_PROVIDER_TYPE])
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.storageKey
        }
    }

    suspend fun setSyncLauncherIcon(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.SYNC_LAUNCHER_ICON] = enabled
        }
    }

    suspend fun setLastBackupAt(timestamp: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_AT] = timestamp
        }
    }

    suspend fun setAiProviderType(type: AiProviderType) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AI_PROVIDER_TYPE] = type.storageKey
        }
    }

    suspend fun recordSharedSyncSuccess(timestamp: Long, summary: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_SHARED_SYNC_AT] = timestamp
            prefs.remove(Keys.LAST_SHARED_SYNC_ERROR)
            prefs[Keys.LAST_SHARED_SYNC_SUMMARY] = summary
        }
    }

    suspend fun recordSharedSyncError(errorMessage: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_SHARED_SYNC_ERROR] = errorMessage
        }
    }
}
