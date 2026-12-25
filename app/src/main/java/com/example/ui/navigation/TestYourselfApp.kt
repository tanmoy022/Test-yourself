package com.example.ui.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.AppContainer
import com.example.data.model.AppThemeMode
import com.example.data.model.QuestionOrigin
import com.example.ui.screens.AiGeneratorScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ExamScreen
import com.example.ui.screens.HistoryAndAnalyticsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MockTestsHubScreen
import com.example.ui.screens.PastQuestionsScreen
import com.example.ui.screens.QuestionBankScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.signOutGoogle
import com.example.ui.theme.TestYourselfTheme
import com.example.ui.viewmodel.AiGeneratorViewModel
import com.example.ui.viewmodel.AppViewModelFactory
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.MockTestViewModel
import com.example.ui.viewmodel.QuestionBankViewModel
import com.example.ui.viewmodel.ScannerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private data class TopLevelNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

private val topLevelItems = listOf(
    TopLevelNavItem(Routes.HOME, "Home", Icons.Outlined.Home, Icons.Rounded.Home),
    TopLevelNavItem(Routes.SCANNER, "Scan", Icons.Outlined.DocumentScanner, Icons.Rounded.DocumentScanner),
    TopLevelNavItem(Routes.MOCK_TESTS, "Mocks", Icons.Outlined.Quiz, Icons.Rounded.Quiz),
    TopLevelNavItem(Routes.QUESTION_BANK, "Bank", Icons.Outlined.LibraryBooks, Icons.Rounded.LibraryBooks),
    TopLevelNavItem(Routes.SETTINGS, "Settings", Icons.Outlined.Settings, Icons.Rounded.Settings)
)

@Composable
fun TestYourselfApp(container: AppContainer) {
    val auth = remember { Firebase.auth }
    var currentUid by remember {
        val initial = auth.currentUser?.uid
        container.setActiveUserUid(initial)
        mutableStateOf(initial)
    }
    val signedOutThemeMode by container.themePreferences.observeThemeMode(null)
        .collectAsStateWithLifecycle(initialValue = AppThemeMode.BLACK_WHITE)

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val nextUid = firebaseAuth.currentUser?.uid
            container.setActiveUserUid(nextUid)
            currentUid = nextUid
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val activeUid = currentUid
    if (activeUid == null) {
        TestYourselfTheme(themeMode = signedOutThemeMode) {
            AuthScreen(
                onSignedIn = {
                    val nextUid = auth.currentUser?.uid
                    container.setActiveUserUid(nextUid)
                    currentUid = nextUid
                }
            )
        }
        return
    }

    key(activeUid) {
        val accountStoreOwner = remember(activeUid) {
            object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
        }
        DisposableEffect(accountStoreOwner) {
            onDispose { accountStoreOwner.viewModelStore.clear() }
        }
        CompositionLocalProvider(LocalViewModelStoreOwner provides accountStoreOwner) {
            AuthenticatedTestYourselfApp(container = container, currentUid = activeUid)
        }
    }
}

@Composable
private fun AuthenticatedTestYourselfApp(
    container: AppContainer,
    currentUid: String
) {
    val factory = remember(container) { AppViewModelFactory(container) }
    val mainVm: MainViewModel = viewModel(factory = factory)
    val scannerVm: ScannerViewModel = viewModel(factory = factory)
    val aiVm: AiGeneratorViewModel = viewModel(factory = factory)
    val bankVm: QuestionBankViewModel = viewModel(factory = factory)
    val mockVm: MockTestViewModel = viewModel(factory = factory)

    LaunchedEffect(currentUid) {
        mainVm.startCloudSyncForUser(currentUid)
    }

    val themeMode by mainVm.themeMode.collectAsStateWithLifecycle()
    val syncLauncherIcon by mainVm.syncLauncherIcon.collectAsStateWithLifecycle()
    val lastBackupAt by mainVm.lastBackupAt.collectAsStateWithLifecycle()
    val isOnline by mainVm.isOnline.collectAsStateWithLifecycle()
    val cloudSyncState by mainVm.cloudSyncState.collectAsStateWithLifecycle()
    val approvedCount by mainVm.approvedCount.collectAsStateWithLifecycle()
    val authenticPastCount by mainVm.authenticPastCount.collectAsStateWithLifecycle()
    val bookmarkCount by mainVm.bookmarkCount.collectAsStateWithLifecycle()
    val attemptCount by mainVm.attemptCount.collectAsStateWithLifecycle()
    val recentAttempts by mainVm.recentAttempts.collectAsStateWithLifecycle()
    val officialRules by mainVm.officialRules.collectAsStateWithLifecycle()
    val archiveStatuses by mainVm.archiveStatuses.collectAsStateWithLifecycle()
    val activeDraft by mainVm.activeDraft.collectAsStateWithLifecycle()
    val statusMessage by mainVm.statusMessage.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    val scannerState by scannerVm.uiState.collectAsStateWithLifecycle()
    val aiState by aiVm.uiState.collectAsStateWithLifecycle()
    val bankFilter by bankVm.filterState.collectAsStateWithLifecycle()
    val bankQuestions by bankVm.filteredQuestions.collectAsStateWithLifecycle()
    val allApproved by bankVm.allApproved.collectAsStateWithLifecycle()
    val bankFeedback by bankVm.feedbackMessage.collectAsStateWithLifecycle()
    val mockConfig by mockVm.config.collectAsStateWithLifecycle()
    val examSession by mockVm.session.collectAsStateWithLifecycle()
    val lastResult by mockVm.lastResult.collectAsStateWithLifecycle()
    val mockNotice by mockVm.notice.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Routes.HOME
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainVm.clearStatusMessage()
    }

    LaunchedEffect(bankFeedback) {
        val msg = bankFeedback ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        bankVm.clearFeedback()
    }

    LaunchedEffect(mockNotice, currentRoute) {
        val msg = mockNotice ?: return@LaunchedEffect
        if (currentRoute != Routes.MOCK_TESTS) {
            snackbarHostState.showSnackbar(msg)
            mockVm.clearNotice()
        }
    }

    // Auto-navigate to Result when timer auto-submits an active exam
    LaunchedEffect(examSession.isActive, currentRoute, lastResult?.attempt?.id) {
        if (!examSession.isActive && currentRoute == Routes.EXAM && lastResult != null) {
            navController.navigate(Routes.RESULT) {
                popUpTo(Routes.EXAM) { inclusive = true }
            }
        }
    }

    val navigateTo: (String) -> Unit = { route ->
        if (route == Routes.BOOKMARKS) {
            bankVm.setBookmarksOnly(true)
        } else if (route == Routes.QUESTION_BANK) {
            bankVm.setBookmarksOnly(false)
        }
        navController.navigate(route) {
            launchSingleTop = true
        }
    }

    val showChrome = currentRoute != Routes.EXAM

    TestYourselfTheme(themeMode = themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (showChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        topLevelItems.forEach { item ->
                            val selected = currentRoute == item.route ||
                                (item.route == Routes.QUESTION_BANK && currentRoute == Routes.BOOKMARKS)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.icon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }

                Scaffold(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        if (showChrome && !useRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                topLevelItems.forEach { item ->
                                    val selected = currentRoute == item.route ||
                                        (item.route == Routes.QUESTION_BANK && currentRoute == Routes.BOOKMARKS)
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateTo(item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.icon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label) },
                                        modifier = Modifier.testTag("nav_${item.label.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                themeMode = themeMode,
                                isOnline = isOnline,
                                approvedCount = approvedCount,
                                authenticPastCount = authenticPastCount,
                                bookmarkCount = bookmarkCount,
                                attemptCount = attemptCount,
                                archiveStatuses = archiveStatuses,
                                recentAttempts = recentAttempts,
                                activeDraft = activeDraft,
                                onNavigate = navigateTo,
                                onResumeDraft = {
                                    mockVm.resumeDraftIfPresent {
                                        navController.navigate(Routes.EXAM) { launchSingleTop = true }
                                    }
                                },
                                onDiscardDraft = { mockVm.discardDraft() },
                                onOpenAttempt = { attempt ->
                                    mockVm.loadAttemptForReview(attempt) {
                                        navController.navigate(Routes.RESULT) { launchSingleTop = true }
                                    }
                                },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.SCANNER) {
                            ScannerScreen(
                                uiState = scannerState,
                                isOnline = isOnline,
                                onAddPages = scannerVm::addPages,
                                onRemovePage = scannerVm::removePage,
                                onRotatePage = scannerVm::rotatePage,
                                onMovePage = scannerVm::movePage,
                                onToggleAiVision = scannerVm::setUseAiVision,
                                onProcessBatch = scannerVm::processBatchPages,
                                onClearAll = scannerVm::clearAll,
                                onDismissError = scannerVm::dismissError,
                                onSendToAiGenerator = { text, warnings ->
                                    aiVm.loadFromScanner(text, warnings)
                                    navController.navigate(Routes.AI_GENERATOR) { launchSingleTop = true }
                                },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.AI_GENERATOR) {
                            AiGeneratorScreen(
                                uiState = aiState,
                                isOnline = isOnline,
                                onUpdateSourceText = aiVm::updateSourceText,
                                onUpdateUniversity = aiVm::updateUniversity,
                                onUpdateUnit = aiVm::updateUnit,
                                onUpdateSubject = aiVm::updateSubject,
                                onUpdateCount = aiVm::updateCount,
                                onGenerate = aiVm::generateMcqs,
                                onReverify = aiVm::reverifyDraft,
                                onRegenerate = aiVm::regenerateSingleDraft,
                                onUpdateDraft = aiVm::updateDraft,
                                onApproveDraft = aiVm::approveDraft,
                                onApproveAll = aiVm::approveAllDrafts,
                                onRejectDraft = aiVm::removeDraft,
                                onSaveManualQuestion = aiVm::saveManualQuestion,
                                onClearMessages = aiVm::clearMessages,
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.QUESTION_BANK) {
                            QuestionBankScreen(
                                questions = bankQuestions,
                                filterState = bankFilter,
                                onSearchChange = bankVm::setSearch,
                                onUniversityFilter = bankVm::setUniversity,
                                onOriginFilter = bankVm::setOrigin,
                                onVerificationFilter = bankVm::setVerification,
                                onBookmarksOnly = bankVm::setBookmarksOnly,
                                onSortChange = bankVm::setSortOrder,
                                onClearFilters = bankVm::clearFilters,
                                onToggleBookmark = bankVm::toggleBookmark,
                                onUpdateQuestion = bankVm::updateQuestion,
                                onDeleteQuestion = bankVm::deleteQuestion,
                                onNavigateToScanner = { navigateTo(Routes.SCANNER) },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.BOOKMARKS) {
                            val bookmarked = remember(allApproved) { allApproved.filter { it.isBookmarked } }
                            QuestionBankScreen(
                                questions = bookmarked,
                                filterState = bankFilter.copy(bookmarksOnly = true),
                                titleOverride = "Bookmarks",
                                onSearchChange = bankVm::setSearch,
                                onUniversityFilter = bankVm::setUniversity,
                                onOriginFilter = bankVm::setOrigin,
                                onVerificationFilter = bankVm::setVerification,
                                onBookmarksOnly = { if (!it) navigateTo(Routes.QUESTION_BANK) },
                                onSortChange = bankVm::setSortOrder,
                                onClearFilters = bankVm::clearFilters,
                                onToggleBookmark = bankVm::toggleBookmark,
                                onUpdateQuestion = bankVm::updateQuestion,
                                onDeleteQuestion = bankVm::deleteQuestion,
                                onNavigateToScanner = { navigateTo(Routes.SCANNER) },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.PAST_QUESTIONS) {
                            PastQuestionsScreen(
                                archiveStatuses = archiveStatuses,
                                officialRules = officialRules,
                                onImportAuthenticJson = { uri ->
                                    mainVm.importBackup(context, uri, forceOrigin = QuestionOrigin.AUTHENTIC_PAST)
                                },
                                onNavigateToScanner = { navigateTo(Routes.SCANNER) },
                                onStartPaperMock = { rule ->
                                    mockVm.startReadyMadePaperMock(rule) {
                                        navController.navigate(Routes.EXAM) { launchSingleTop = true }
                                    }
                                },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.MOCK_TESTS) {
                            MockTestsHubScreen(
                                config = mockConfig,
                                officialRules = officialRules,
                                archiveStatuses = archiveStatuses,
                                approvedCount = approvedCount,
                                notice = mockNotice,
                                onClearNotice = mockVm::clearNotice,
                                onUpdateUniversity = mockVm::updateUniversity,
                                onUpdateUnit = mockVm::updateUnit,
                                onUpdateCycle = mockVm::updateCycle,
                                onUpdateSubject = mockVm::updateSubject,
                                onUpdateQuestionCount = mockVm::updateQuestionCount,
                                onUpdateSourceMode = mockVm::updateSourceMode,
                                onUpdateDurationMode = mockVm::updateDurationMode,
                                onUpdateManualMinutes = mockVm::updateManualMinutes,
                                onStartCustomMock = { rule ->
                                    mockVm.startCustomMock(rule) {
                                        navController.navigate(Routes.EXAM) { launchSingleTop = true }
                                    }
                                },
                                onStartPaperMock = { rule ->
                                    mockVm.startReadyMadePaperMock(rule) {
                                        navController.navigate(Routes.EXAM) { launchSingleTop = true }
                                    }
                                },
                                onStartAiPractice = { rule, count ->
                                    mockVm.startAiPracticeMock(rule, count) {
                                        navController.navigate(Routes.EXAM) { launchSingleTop = true }
                                    }
                                },
                                onNavigateToArchive = { navigateTo(Routes.PAST_QUESTIONS) },
                                onNavigateToAiGenerator = { navigateTo(Routes.AI_GENERATOR) },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.EXAM) {
                            ExamScreen(
                                session = examSession,
                                onSelectAnswer = mockVm::selectAnswer,
                                onToggleReview = mockVm::toggleMarkForReview,
                                onJumpToQuestion = mockVm::jumpToQuestion,
                                onSubmitExam = {
                                    mockVm.submitExam(autoSubmitted = false) {
                                        navController.navigate(Routes.RESULT) {
                                            popUpTo(Routes.EXAM) { inclusive = true }
                                        }
                                    }
                                },
                                onExitAndKeepDraft = {
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable(Routes.RESULT) {
                            ResultScreen(
                                result = lastResult,
                                onGoHome = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.HOME) { inclusive = true }
                                    }
                                },
                                onTakeAnotherMock = { navigateTo(Routes.MOCK_TESTS) },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.HISTORY) {
                            HistoryAndAnalyticsScreen(
                                attempts = recentAttempts,
                                showAnalyticsHeader = false,
                                onOpenAttempt = { attempt ->
                                    mockVm.loadAttemptForReview(attempt) {
                                        navController.navigate(Routes.RESULT) { launchSingleTop = true }
                                    }
                                },
                                onDeleteAttempt = mockVm::deleteAttempt,
                                onGoToMocks = { navigateTo(Routes.MOCK_TESTS) },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.ANALYTICS) {
                            HistoryAndAnalyticsScreen(
                                attempts = recentAttempts,
                                showAnalyticsHeader = true,
                                onOpenAttempt = { attempt ->
                                    mockVm.loadAttemptForReview(attempt) {
                                        navController.navigate(Routes.RESULT) { launchSingleTop = true }
                                    }
                                },
                                onDeleteAttempt = mockVm::deleteAttempt,
                                onGoToMocks = { navigateTo(Routes.MOCK_TESTS) },
                                contentPadding = innerPadding
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                themeMode = themeMode,
                                syncLauncherIcon = syncLauncherIcon,
                                isOnline = isOnline,
                                approvedCount = approvedCount,
                                lastBackupAt = lastBackupAt,
                                cloudSyncState = cloudSyncState,
                                onSelectTheme = mainVm::selectTheme,
                                onSetSyncLauncherIcon = mainVm::setSyncLauncherIcon,
                                onExportBackup = { uri -> mainVm.exportBackup(context, uri) },
                                onImportBackup = { uri -> mainVm.importBackup(context, uri) },
                                onSyncNow = mainVm::syncNow,
                                onClaimLegacyData = mainVm::claimLegacyData,
                                onSignOut = {
                                    mainVm.stopCloudSync()
                                    container.setActiveUserUid(null)
                                    coroutineScope.launch {
                                        signOutGoogle(context)
                                    }
                                },
                                contentPadding = innerPadding
                            )
                        }
                    }
                }
            }
        }
    }
}
