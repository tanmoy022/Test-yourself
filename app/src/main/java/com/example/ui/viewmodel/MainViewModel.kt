package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.BackupManager
import com.example.data.ai.AiProviderType
import com.example.data.local.ArchiveStatusEntity
import com.example.data.local.DraftExamSessionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.ExamRuleSpec
import com.example.data.model.QuestionOrigin
import com.example.data.remote.SharedSyncState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(private val container: AppContainer) : ViewModel() {

    val themeMode: StateFlow<AppThemeMode> = container.themePreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppThemeMode.BLACK_WHITE)

    val syncLauncherIcon: StateFlow<Boolean> = container.themePreferences.syncLauncherIcon
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val lastBackupAt: StateFlow<Long> = container.themePreferences.lastBackupAt
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val aiProviderType: StateFlow<AiProviderType> = container.themePreferences.aiProviderType
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiProviderType.NONE)

    val isOnline: StateFlow<Boolean> = container.networkMonitor.isOnline
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val sharedSyncState: StateFlow<SharedSyncState> = container.firestoreRepository.syncState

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

    init {
        viewModelScope.launch {
            container.examRepository.ensureSeeded()
            // Losslessly adopt any pre-existing single-device records from prior versions.
            container.questionRepository.consolidateLegacyLocalRows()
            container.testHistoryRepository.consolidateLegacyLocalAttempts()
            container.examRepository.consolidateLegacyLocalDraft()
            container.questionRepository.refreshAllArchiveStatuses()

            val snap = container.themePreferences.getSnapshot()
            container.setSelectedAiProviderType(snap.aiProviderType)
            container.firestoreRepository.hydratePersistedState(
                lastSyncedAt = snap.lastSharedSyncAt,
                lastError = snap.lastSharedSyncError,
                lastSummary = snap.lastSharedSyncSummary
            )
            container.firestoreRepository.setOffline(!container.networkMonitor.isCurrentlyOnline())

            // Initial shared Question Bank update attempt when online (non-blocking)
            if (container.networkMonitor.isCurrentlyOnline()) {
                syncSharedQuestions(manual = false)
            }
        }

        // Sync AI provider selection into AppContainer
        viewModelScope.launch {
            container.themePreferences.aiProviderType.collect { type ->
                container.setSelectedAiProviderType(type)
            }
        }

        // Automatically check for shared question updates whenever connectivity returns
        var wasOffline = !container.networkMonitor.isCurrentlyOnline()
        viewModelScope.launch {
            container.networkMonitor.isOnline.collect { online ->
                container.firestoreRepository.setOffline(!online)
                if (online && wasOffline) {
                    syncSharedQuestions(manual = false)
                }
                wasOffline = !online
            }
        }
    }

    fun syncSharedQuestions(manual: Boolean = true) {
        if (container.firestoreRepository.syncState.value.isSyncing) return
        if (!container.networkMonitor.isCurrentlyOnline()) {
            val offlineMsg = "You are offline. Downloaded questions, bookmarks, and mock tests remain available."
            container.firestoreRepository.recordError(offlineMsg)
            viewModelScope.launch { container.themePreferences.recordSharedSyncError(offlineMsg) }
            if (manual) _statusMessage.value = offlineMsg
            return
        }

        viewModelScope.launch {
            container.firestoreRepository.setSyncing(true)
            val fetchResult = container.firestoreRepository.fetchSharedQuestions()
            fetchResult.onSuccess { remoteDocs ->
                val merge = container.questionRepository.mergeSharedQuestions(remoteDocs)
                val now = System.currentTimeMillis()
                container.firestoreRepository.recordSuccess(now, remoteDocs.size, merge.summaryMessage)
                container.themePreferences.recordSharedSyncSuccess(now, merge.summaryMessage)
                if (manual || merge.addedCount > 0 || merge.updatedCount > 0) {
                    _statusMessage.value = merge.summaryMessage
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to update shared questions."
                container.firestoreRepository.recordError(msg)
                container.themePreferences.recordSharedSyncError(msg)
                if (manual) {
                    _statusMessage.value = "Question update failed: $msg"
                }
            }
        }
    }

    fun selectAiProvider(type: AiProviderType) {
        viewModelScope.launch {
            container.themePreferences.setAiProviderType(type)
            container.setSelectedAiProviderType(type)
            _statusMessage.value = when (type) {
                AiProviderType.NONE -> "AI turned off. All offline tools remain fully active."
                AiProviderType.OPENROUTER -> "OpenRouter selected (no API key embedded yet; ready for future configuration)."
                AiProviderType.GEMINI_OPTIONAL -> "Optional Gemini AI provider enabled (requires internet & App Check)."
            }
        }
    }

    fun selectTheme(mode: AppThemeMode) {
        viewModelScope.launch {
            container.themePreferences.setThemeMode(mode)
            val autoIcon = container.themePreferences.syncLauncherIcon.first()
            if (autoIcon) {
                val switched = container.launcherIconManager.applyLauncherIcon(mode)
                _statusMessage.value = if (switched) {
                    "Theme & launcher icon set to ${mode.displayName}."
                } else {
                    "Theme changed to ${mode.displayName}. Launcher icon update was blocked by the OS."
                }
            } else {
                _statusMessage.value = "Theme updated to ${mode.displayName}."
            }
        }
    }

    fun setSyncLauncherIcon(enabled: Boolean) {
        viewModelScope.launch {
            container.themePreferences.setSyncLauncherIcon(enabled)
            if (enabled) {
                container.launcherIconManager.applyLauncherIcon(themeMode.value)
                _statusMessage.value = "Launcher icon synced with ${themeMode.value.displayName}."
            } else {
                _statusMessage.value = "Automatic launcher icon sync turned off."
            }
        }
    }

    fun exportBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            val snapshot = container.questionRepository.getAllSnapshot()
            val result = BackupManager.exportQuestionsToUri(context, uri, snapshot)
            result.onSuccess { count ->
                val ts = System.currentTimeMillis()
                container.themePreferences.setLastBackupAt(ts)
                _statusMessage.value = "Exported $count questions locally to backup JSON."
            }.onFailure { err ->
                _statusMessage.value = "Backup export failed: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun importBackup(context: Context, uri: Uri, forceOrigin: QuestionOrigin? = null) {
        viewModelScope.launch {
            val parsed = BackupManager.parseQuestionsFromUri(context, uri, forceOrigin)
            parsed.onSuccess { items ->
                if (items.isEmpty()) {
                    _statusMessage.value = "No valid MCQ entries found in the selected file."
                    return@onSuccess
                }
                val summary = container.questionRepository.importBatch(items)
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
}
