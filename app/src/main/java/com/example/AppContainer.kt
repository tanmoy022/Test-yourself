package com.example

import android.content.Context
import com.example.core.LauncherIconManager
import com.example.core.NetworkMonitor
import com.example.data.ai.AiProvider
import com.example.data.ai.AiProviderType
import com.example.data.ai.DisabledAiProvider
import com.example.data.ai.GeminiAiService
import com.example.data.ai.MlKitOcrService
import com.example.data.ai.OpenRouterAiProvider
import com.example.data.ai.OpenRouterConfig
import com.example.data.local.LOCAL_OWNER_UID
import com.example.data.local.TestYourselfDatabase
import com.example.data.local.ThemePreferences
import com.example.data.remote.FirestoreRepository
import com.example.data.repository.ExamRepository
import com.example.data.repository.QuestionRepository
import com.example.data.repository.TestHistoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manual dependency container providing shared singletons across ViewModels.
 *
 * Architecture:
 * - No user authentication or account required.
 * - Personal data (bookmarks, attempts, results, drafts, settings) stays strictly local in Room/DataStore.
 * - Firestore client is read-only against the central `/sharedQuestions` database.
 * - AI provider is strictly optional (defaults to Off / Local Only; ready for future OpenRouter integration).
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: TestYourselfDatabase by lazy { TestYourselfDatabase.getInstance(appContext) }
    val themePreferences: ThemePreferences by lazy { ThemePreferences(appContext) }
    val launcherIconManager: LauncherIconManager by lazy { LauncherIconManager(appContext) }
    val networkMonitor: NetworkMonitor by lazy { NetworkMonitor(appContext) }
    val firestoreRepository: FirestoreRepository by lazy { FirestoreRepository(appContext) }

    val questionRepository: QuestionRepository by lazy {
        QuestionRepository(
            questionDao = database.questionDao(),
            archiveDao = database.archiveDao(),
            localOwnerId = LOCAL_OWNER_UID
        )
    }
    val examRepository: ExamRepository by lazy {
        ExamRepository(
            examRuleDao = database.examRuleDao(),
            archiveDao = database.archiveDao(),
            draftSessionDao = database.draftSessionDao(),
            localOwnerId = LOCAL_OWNER_UID
        )
    }
    val testHistoryRepository: TestHistoryRepository by lazy {
        TestHistoryRepository(
            testAttemptDao = database.testAttemptDao(),
            localOwnerId = LOCAL_OWNER_UID
        )
    }

    val ocrService: MlKitOcrService by lazy { MlKitOcrService(appContext) }

    private val disabledAiProvider by lazy { DisabledAiProvider() }
    private val openRouterAiProvider by lazy { OpenRouterAiProvider(configProvider = { OpenRouterConfig() }) }
    private val optionalGeminiAiProvider by lazy { GeminiAiService() }

    private val _selectedAiProviderType = MutableStateFlow(AiProviderType.NONE)
    val selectedAiProviderType: StateFlow<AiProviderType> = _selectedAiProviderType.asStateFlow()

    fun setSelectedAiProviderType(type: AiProviderType) {
        _selectedAiProviderType.value = type
    }

    val activeAiProvider: AiProvider
        get() = when (_selectedAiProviderType.value) {
            AiProviderType.NONE -> disabledAiProvider
            AiProviderType.OPENROUTER -> openRouterAiProvider
            AiProviderType.GEMINI_OPTIONAL -> optionalGeminiAiProvider
        }
}
