package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "test_yourself_prefs")

data class UserSettingsSnapshot(
    val themeMode: AppThemeMode = AppThemeMode.BLACK_WHITE,
    val syncLauncherIcon: Boolean = true,
    val lastBackupAt: Long = 0L,
    val localDirty: Boolean = false
)

/**
 * Per-UID DataStore preferences so signing out and switching Google accounts never leaks
 * themeMode, launcher-icon sync, or backup timestamps between users.
 */
class ThemePreferences(private val context: Context) {

    private object Keys {
        val LEGACY_CLAIMED_BY_UID = stringPreferencesKey("legacy_claimed_by_uid")
        fun themeMode(uid: String) = stringPreferencesKey("theme_mode_$uid")
        fun syncLauncherIcon(uid: String) = booleanPreferencesKey("sync_launcher_icon_$uid")
        fun lastBackupAt(uid: String) = longPreferencesKey("last_backup_at_$uid")
        fun settingsDirty(uid: String) = booleanPreferencesKey("settings_dirty_$uid")
    }

    private fun safeUid(uid: String?): String = uid?.trim().orEmpty()

    fun observeThemeMode(uid: String?): Flow<AppThemeMode> {
        val key = safeUid(uid)
        return context.settingsDataStore.data.map { prefs ->
            if (key.isEmpty()) AppThemeMode.BLACK_WHITE
            else AppThemeMode.fromKey(prefs[Keys.themeMode(key)])
        }
    }

    fun observeSyncLauncherIcon(uid: String?): Flow<Boolean> {
        val key = safeUid(uid)
        return context.settingsDataStore.data.map { prefs ->
            if (key.isEmpty()) true
            else prefs[Keys.syncLauncherIcon(key)] ?: true
        }
    }

    fun observeLastBackupAt(uid: String?): Flow<Long> {
        val key = safeUid(uid)
        return context.settingsDataStore.data.map { prefs ->
            if (key.isEmpty()) 0L
            else prefs[Keys.lastBackupAt(key)] ?: 0L
        }
    }

    fun observeSettingsDirty(uid: String?): Flow<Boolean> {
        val key = safeUid(uid)
        return context.settingsDataStore.data.map { prefs ->
            if (key.isEmpty()) false
            else prefs[Keys.settingsDirty(key)] ?: false
        }
    }

    suspend fun getSnapshot(uid: String): UserSettingsSnapshot {
        val key = safeUid(uid)
        val prefs = context.settingsDataStore.data.first()
        return UserSettingsSnapshot(
            themeMode = AppThemeMode.fromKey(prefs[Keys.themeMode(key)]),
            syncLauncherIcon = prefs[Keys.syncLauncherIcon(key)] ?: true,
            lastBackupAt = prefs[Keys.lastBackupAt(key)] ?: 0L,
            localDirty = prefs[Keys.settingsDirty(key)] ?: false
        )
    }

    suspend fun setThemeMode(uid: String, mode: AppThemeMode, markDirty: Boolean = true) {
        val key = safeUid(uid)
        if (key.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.themeMode(key)] = mode.storageKey
            prefs[Keys.settingsDirty(key)] = markDirty
        }
    }

    suspend fun setSyncLauncherIcon(uid: String, enabled: Boolean, markDirty: Boolean = true) {
        val key = safeUid(uid)
        if (key.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.syncLauncherIcon(key)] = enabled
            prefs[Keys.settingsDirty(key)] = markDirty
        }
    }

    suspend fun setLastBackupAt(uid: String, timestamp: Long, markDirty: Boolean = true) {
        val key = safeUid(uid)
        if (key.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.lastBackupAt(key)] = timestamp
            prefs[Keys.settingsDirty(key)] = markDirty
        }
    }

    suspend fun applyRemoteSettings(
        uid: String,
        themeMode: AppThemeMode,
        syncLauncherIcon: Boolean,
        lastBackupAt: Long
    ) {
        val key = safeUid(uid)
        if (key.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            val currentDirty = prefs[Keys.settingsDirty(key)] ?: false
            if (!currentDirty) {
                prefs[Keys.themeMode(key)] = themeMode.storageKey
                prefs[Keys.syncLauncherIcon(key)] = syncLauncherIcon
                val currentBackup = prefs[Keys.lastBackupAt(key)] ?: 0L
                if (lastBackupAt >= currentBackup) {
                    prefs[Keys.lastBackupAt(key)] = lastBackupAt
                }
            }
        }
    }

    suspend fun markSettingsClean(uid: String) {
        val key = safeUid(uid)
        if (key.isEmpty()) return
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.settingsDirty(key)] = false
        }
    }

    suspend fun getLegacyClaimedByUid(): String? =
        context.settingsDataStore.data.first()[Keys.LEGACY_CLAIMED_BY_UID]

    suspend fun markLegacyClaimedBy(uid: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LEGACY_CLAIMED_BY_UID] = uid
        }
    }
}
