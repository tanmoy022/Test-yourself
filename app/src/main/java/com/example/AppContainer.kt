package com.example

import android.content.Context
import com.example.core.LauncherIconManager
import com.example.core.NetworkMonitor
import com.example.data.ai.GeminiAiService
import com.example.data.ai.MlKitOcrService
import com.example.data.local.TestYourselfDatabase
import com.example.data.local.ThemePreferences
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.SyncCoordinator
import com.example.data.repository.ExamRepository
import com.example.data.repository.QuestionRepository
import com.example.data.repository.TestHistoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manual dependency container providing shared singletons across ViewModels.
 * Active Firebase Auth UID is tracked centrally so Room queries, DataStore keys,
 * and SyncCoordinator outbox flushes stay strictly isolated per account.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val _activeUserUid = MutableStateFlow<String?>(null)
    val activeUserUid: StateFlow<String?> = _activeUserUid.asStateFlow()

    fun setActiveUserUid(uid: String?) {
        _activeUserUid.value = uid?.takeIf { it.isNotBlank() }
    }

    val database: TestYourselfDatabase by lazy { TestYourselfDatabase.getInstance(appContext) }
    val themePreferences: ThemePreferences by lazy { ThemePreferences(appContext) }
    val launcherIconManager: LauncherIconManager by lazy { LauncherIconManager(appContext) }
    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(appContext) }
    val firestoreRepository: FirestoreRepository by lazy { FirestoreRepository(appContext) }

    val syncCoordinator: SyncCoordinator by lazy {
        SyncCoordinator(
            outboxDao = database.syncOutboxDao(),
            questionDao = database.questionDao(),
            testAttemptDao = database.testAttemptDao(),
            draftSessionDao = database.draftSessionDao(),
            themePreferences = themePreferences,
            firestoreRepository = firestoreRepository,
            networkMonitor = networkMonitor
        )
    }

    val questionRepository: QuestionRepository by lazy {
        QuestionRepository(
            questionDao = database.questionDao(),
            archiveDao = database.archiveDao(),
            activeUidFlow = activeUserUid,
            syncCoordinator = syncCoordinator
        )
    }
    val examRepository: ExamRepository by lazy {
        ExamRepository(
            examRuleDao = database.examRuleDao(),
            archiveDao = database.archiveDao(),
            draftSessionDao = database.draftSessionDao(),
            activeUidFlow = activeUserUid
        )
    }
    val testHistoryRepository: TestHistoryRepository by lazy {
        TestHistoryRepository(
            testAttemptDao = database.testAttemptDao(),
            activeUidFlow = activeUserUid,
            syncCoordinator = syncCoordinator
        )
    }

    val ocrService: MlKitOcrService by lazy { MlKitOcrService(appContext) }
    val geminiAiService: GeminiAiService by lazy { GeminiAiService() }
}
