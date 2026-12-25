package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.BackupManager
import com.example.data.local.ArchiveStatusEntity
import com.example.data.local.DraftExamSessionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.ExamRuleSpec
import com.example.data.model.QuestionOrigin
import com.example.data.remote.CloudSyncState
import com.example.data.remote.OutboxEntityTypes
import com.example.data.remote.OutboxOperations
import com.example.data.remote.OutboxPayloadCodec
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(private val container: AppContainer) : ViewModel() {

    val themeMode: StateFlow<AppThemeMode> = container.activeUserUid
        .flatMapLatest { uid -> container.themePreferences.observeThemeMode(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppThemeMode.BLACK_WHITE)

    val syncLauncherIcon: StateFlow<Boolean> = container.activeUserUid
        .flatMapLatest { uid -> container.themePreferences.observeSyncLauncherIcon(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val lastBackupAt: StateFlow<Long> = container.activeUserUid
        .flatMapLatest { uid -> container.themePreferences.observeLastBackupAt(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val isOnline: StateFlow<Boolean> = container.networkMonitor.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val cloudSyncState: StateFlow<CloudSyncState> = container.firestoreRepository.syncState

    val approvedCount: StateFlow<Int> = container.questionRepository.approvedCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingReviewCount: StateFlow<Int> = container.questionRepository.pendingCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val bookmarkCount: StateFlow<Int> = container.questionRepository.bookmarkCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val authenticPastCount: StateFlow<Int> = container.questionRepository.totalAuthenticCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val attemptCount: StateFlow<Int> = container.testHistoryRepository.attemptCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recentAttempts: StateFlow<List<TestAttemptEntity>> = container.testHistoryRepository.attempts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val officialRules: StateFlow<List<ExamRuleSpec>> = container.examRepository.allRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archiveStatuses: StateFlow<List<ArchiveStatusEntity>> = container.examRepository.archiveStatus
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeDraft: StateFlow<DraftExamSessionEntity?> = container.examRepository.activeDraft
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var activeSyncUid: String? = null
    private var settingsListenerJob: Job? = null
    private var questionsListenerJob: Job? = null
    private var attemptsListenerJob: Job? = null
    private var connectivitySyncJob: Job? = null
    private var outboxCountJob: Job? = null

    init {
        viewModelScope.launch {
            container.examRepository.ensureSeeded()
        }
    }

    fun startCloudSyncForUser(uid: String) {
        if (activeSyncUid == uid) return
        stopCloudSync()
        activeSyncUid = uid
        container.setActiveUserUid(uid)
        container.firestoreRepository.refreshAuthIdentity()
        container.firestoreRepository.setOffline(!container.networkMonitor.isCurrentlyOnline())

        viewModelScope.launch {
            container.questionRepository.refreshAllArchiveStatusesForUser(uid)
            val legacyCount = container.syncCoordinator.countUnclaimedLegacyRecords()
            container.firestoreRepository.setLegacyRecordCount(legacyCount)
            container.syncCoordinator.refreshPendingCount(uid)
            if (container.networkMonitor.isCurrentlyOnline()) {
                container.syncCoordinator.flushOutbox(uid)
            }
        }

        // Observe durable outbox count live
        outboxCountJob = viewModelScope.launch {
            container.database.syncOutboxDao().observePendingCountForUser(uid).collect { count ->
                container.firestoreRepository.setPendingOutboxCount(count)
            }
        }

        // Automatically flush queued offline writes whenever connectivity returns
        var wasOffline = !container.networkMonitor.isCurrentlyOnline()
        connectivitySyncJob = viewModelScope.launch {
            container.networkMonitor.isOnline.collect { online ->
                container.firestoreRepository.setOffline(!online)
                if (online && wasOffline) {
                    val report = container.syncCoordinator.flushOutbox(uid)
                    if (report.succeededCount > 0) {
                        _statusMessage.value = "Back online — synced ${report.succeededCount} pending change(s)."
                    } else if (report.failedCount > 0 && report.firstError != null) {
                        _statusMessage.value = "Auto-sync error: ${report.firstError}"
                    }
                }
                wasOffline = !online
            }
        }

        // User settings listener (respects localDirty so unsynced local theme choices are never overwritten)
        settingsListenerJob = viewModelScope.launch {
            container.firestoreRepository.observeUserSettings(uid).collect { (remote, isFromCache) ->
                if (remote != null) {
                    val mode = AppThemeMode.fromKey(remote.themeMode)
                    container.themePreferences.applyRemoteSettings(
                        uid = uid,
                        themeMode = mode,
                        syncLauncherIcon = remote.syncLauncherIcon,
                        lastBackupAt = remote.lastBackupAt
                    )
                } else if (!isFromCache) {
                    // Brand-new account: queue neutral/per-UID defaults only (never another account's prefs).
                    val snap = container.themePreferences.getSnapshot(uid)
                    container.syncCoordinator.enqueueOutbox(
                        ownerUid = uid,
                        entityType = OutboxEntityTypes.SETTINGS,
                        entityKey = uid,
                        operation = OutboxOperations.UPSERT,
                        payloadJson = OutboxPayloadCodec.encodeSettings(
                            snap.themeMode,
                            snap.syncLauncherIcon,
                            snap.lastBackupAt
                        )
                    )
                    container.syncCoordinator.flushOutbox(uid)
                }
            }
        }

        questionsListenerJob = viewModelScope.launch {
            container.firestoreRepository.observeQuestions(uid).collect { batch ->
                container.questionRepository.mergeRemoteQuestions(uid, batch)
            }
        }

        attemptsListenerJob = viewModelScope.launch {
            container.firestoreRepository.observeTestAttempts(uid).collect { batch ->
                container.testHistoryRepository.mergeRemoteAttempts(uid, batch)
            }
        }
    }

    fun stopCloudSync() {
        settingsListenerJob?.cancel()
        questionsListenerJob?.cancel()
        attemptsListenerJob?.cancel()
        connectivitySyncJob?.cancel()
        outboxCountJob?.cancel()
        settingsListenerJob = null
        questionsListenerJob = null
        attemptsListenerJob = null
        connectivitySyncJob = null
        outboxCountJob = null
        activeSyncUid = null
        container.firestoreRepository.clearSessionState()
    }

    fun claimLegacyData() {
        val uid = activeSyncUid ?: container.activeUserUid.value ?: return
        viewModelScope.launch {
            val claimed = container.syncCoordinator.claimLegacyRecordsForUser(uid)
            if (claimed == 0) {
                _statusMessage.value = "No unclaimed pre-migration records available."
                return@launch
            }
            container.questionRepository.refreshAllArchiveStatusesForUser(uid)
            val report = container.syncCoordinator.flushOutbox(uid)
            _statusMessage.value = when {
                report.failedCount > 0 -> "Imported $claimed legacy record(s) locally. Sync failed for ${report.failedCount}: ${report.firstError}"
                report.remainingPendingCount > 0 -> "Imported $claimed legacy record(s) locally (${report.remainingPendingCount} queued offline)."
                else -> "Imported and synced $claimed legacy record(s) into your account."
            }
        }
    }

    fun syncNow() {
        val uid = activeSyncUid ?: container.activeUserUid.value
        if (uid.isNullOrBlank()) {
            _statusMessage.value = "Sign in with Google to sync with Firestore."
            return
        }
        viewModelScope.launch {
            container.syncCoordinator.queueAllDirtyLocalRecords(uid)
            val report = container.syncCoordinator.flushOutbox(uid)
            _statusMessage.value = when {
                report.failedCount > 0 -> "Sync finished with ${report.failedCount} error(s): ${report.firstError}"
                report.remainingPendingCount > 0 -> "Offline — ${report.remainingPendingCount} change(s) queued for automatic sync."
                report.succeededCount > 0 -> "Cloud sync complete (${report.succeededCount} change(s) synced to Firestore)."
                else -> "Everything is already up to date with Firestore."
            }
        }
    }

    fun selectTheme(mode: AppThemeMode) {
        val uid = activeSyncUid ?: container.activeUserUid.value ?: return
        viewModelScope.launch {
            container.themePreferences.setThemeMode(uid, mode, markDirty = true)
            val snap = container.themePreferences.getSnapshot(uid)
            container.syncCoordinator.enqueueOutbox(
                ownerUid = uid,
                entityType = OutboxEntityTypes.SETTINGS,
                entityKey = uid,
                operation = OutboxOperations.UPSERT,
                payloadJson = OutboxPayloadCodec.encodeSettings(mode, snap.syncLauncherIcon, snap.lastBackupAt)
            )
            val report = container.syncCoordinator.flushOutbox(uid)
            val syncNote = when {
                report.failedCount > 0 -> " (Cloud sync failed: ${report.firstError})"
                report.remainingPendingCount > 0 -> " (Queued for sync)"
                else -> ""
            }
            if (syncLauncherIcon.value) {
                val switched = container.launcherIconManager.applyLauncherIcon(mode)
                _statusMessage.value = if (switched) {
                    "Theme & launcher icon set to ${mode.displayName}.$syncNote"
                } else {
                    "Theme changed to ${mode.displayName}. Launcher icon update was blocked by the OS.$syncNote"
                }
            } else {
                _statusMessage.value = "Theme updated to ${mode.displayName}.$syncNote"
            }
        }
    }

    fun setSyncLauncherIcon(enabled: Boolean) {
        val uid = activeSyncUid ?: container.activeUserUid.value ?: return
        viewModelScope.launch {
            container.themePreferences.setSyncLauncherIcon(uid, enabled, markDirty = true)
            val snap = container.themePreferences.getSnapshot(uid)
            container.syncCoordinator.enqueueOutbox(
                ownerUid = uid,
                entityType = OutboxEntityTypes.SETTINGS,
                entityKey = uid,
                operation = OutboxOperations.UPSERT,
                payloadJson = OutboxPayloadCodec.encodeSettings(snap.themeMode, enabled, snap.lastBackupAt)
            )
            val report = container.syncCoordinator.flushOutbox(uid)
            val syncNote = if (report.failedCount > 0) " (Sync failed: ${report.firstError})" else ""
            if (enabled) {
                container.launcherIconManager.applyLauncherIcon(themeMode.value)
                _statusMessage.value = "Launcher icon synced with ${themeMode.value.displayName}.$syncNote"
            } else {
                _statusMessage.value = "Automatic launcher icon sync turned off.$syncNote"
            }
        }
    }

    fun exportBackup(context: Context, uri: Uri) {
        val uid = activeSyncUid ?: container.activeUserUid.value ?: return
        viewModelScope.launch {
            val snapshot = container.questionRepository.getAllSnapshot(uid)
            val result = BackupManager.exportQuestionsToUri(context, uri, snapshot)
            result.onSuccess { count ->
                val ts = System.currentTimeMillis()
                container.themePreferences.setLastBackupAt(uid, ts, markDirty = true)
                val snap = container.themePreferences.getSnapshot(uid)
                container.syncCoordinator.enqueueOutbox(
                    ownerUid = uid,
                    entityType = OutboxEntityTypes.SETTINGS,
                    entityKey = uid,
                    operation = OutboxOperations.UPSERT,
                    payloadJson = OutboxPayloadCodec.encodeSettings(snap.themeMode, snap.syncLauncherIcon, ts)
                )
                container.syncCoordinator.flushOutbox(uid)
                _statusMessage.value = "Exported $count questions to backup JSON."
            }.onFailure { err ->
                _statusMessage.value = "Backup export failed: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun importBackup(context: Context, uri: Uri, forceOrigin: QuestionOrigin? = null) {
        val uid = activeSyncUid ?: container.activeUserUid.value ?: return
        viewModelScope.launch {
            val parsed = BackupManager.parseQuestionsFromUri(context, uri, forceOrigin)
            parsed.onSuccess { items ->
                if (items.isEmpty()) {
                    _statusMessage.value = "No valid MCQ entries found in the selected file."
                    return@onSuccess
                }
                val summary = container.questionRepository.importBatch(items, uid)
                _statusMessage.value = summary.message
            }.onFailure { err ->
                _statusMessage.value = "Import failed: ${err.localizedMessage ?: "Invalid JSON format"}"
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showStatus(message: String) {
        _statusMessage.value = message
    }

    override fun onCleared() {
        stopCloudSync()
        super.onCleared()
    }
}
