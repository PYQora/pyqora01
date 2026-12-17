package com.example

import android.content.Context
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ai.FirebaseAiEngineProvider
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOutUser
import com.example.data.model.UiState
import com.example.data.repository.PyqRepository
import com.example.ui.components.LoadingStateView
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AiChatAndScanScreen
import com.example.ui.screens.ExamOnboardingScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.IntelligenceScreen
import com.example.ui.screens.PracticeScreen
import com.example.ui.screens.ProfileAndLibraryScreen
import com.example.ui.screens.QuestionViewerScreen
import com.example.ui.screens.SplashAndAuthScreen
import com.example.ui.theme.PyqCopilotTheme
import com.example.ui.viewmodel.PyqAppViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private enum class MainTab(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    HOME("Home", Icons.Rounded.Home, "nav_home"),
    EXPLORE("Explore", Icons.Rounded.Explore, "nav_explore"),
    AI_CHAT("Ask AI", Icons.Rounded.Forum, "nav_ai_chat"),
    PRACTICE("Practice", Icons.Rounded.FitnessCenter, "nav_practice"),
    PROFILE("Profile", Icons.Rounded.Person, "nav_profile")
}

private sealed interface OverlayRoute {
    data object None : OverlayRoute
    data object QuestionViewer : OverlayRoute
    data class Intelligence(val examId: String? = null, val topicName: String? = null) : OverlayRoute
    data object EditExams : OverlayRoute
    data object AdminConsole : OverlayRoute
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // CRITICAL: Initialize Firebase App Check BEFORE enableEdgeToEdge / setContent / Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val prefs = getSharedPreferences("pyqora_prefs", Context.MODE_PRIVATE)

        setContent {
            val systemDark = isSystemInDarkTheme()
            var savedThemeMode by remember { mutableStateOf(prefs.getString("theme_mode", null)) }
            val isDarkTheme = when (savedThemeMode) {
                "dark" -> true
                "light" -> false
                else -> systemDark
            }

            DisposableEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            PyqCopilotTheme(darkTheme = isDarkTheme) {
                PyqCopilotRoot(
                    isDarkTheme = isDarkTheme,
                    onSetDarkTheme = { dark ->
                        val mode = if (dark) "dark" else "light"
                        savedThemeMode = mode
                        prefs.edit().putString("theme_mode", mode).apply()
                    }
                )
            }
        }
    }
}

@Composable
private fun PyqCopilotRoot(
    isDarkTheme: Boolean,
    onSetDarkTheme: (Boolean) -> Unit
) {
    val authFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var isGuestMode by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(currentUser) {
        if (currentUser != null) {
            isGuestMode = false
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        if (currentUser == null && !isGuestMode) {
            SplashAndAuthScreen(
                onAuthSuccess = { /* AuthStateListener transitions automatically */ },
                onContinueAsGuest = { isGuestMode = true }
            )
        } else {
            val uid = currentUser?.uid ?: PyqAppViewModel.GUEST_USER_ID
            key(uid) {
                val appContext = LocalContext.current.applicationContext
                val vm: PyqAppViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            PyqAppViewModel(
                                repository = PyqRepository(appContext),
                                aiEngine = FirebaseAiEngineProvider(),
                                currentUserId = uid
                            )
                        }
                    }
                )
                AuthenticatedPyqShell(
                    viewModel = vm,
                    isDarkTheme = isDarkTheme,
                    onSetDarkTheme = onSetDarkTheme,
                    onExitGuest = { isGuestMode = false }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedPyqShell(
    viewModel: PyqAppViewModel,
    isDarkTheme: Boolean,
    onSetDarkTheme: (Boolean) -> Unit,
    onExitGuest: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val examsState by viewModel.examsState.collectAsStateWithLifecycle()
    val questionsState by viewModel.questionsState.collectAsStateWithLifecycle()
    val attemptsState by viewModel.attemptsState.collectAsStateWithLifecycle()
    val bookmarksState by viewModel.bookmarksState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val chatSessionsState by viewModel.chatSessionsState.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val selectedQuestionList by viewModel.selectedQuestionList.collectAsStateWithLifecycle()
    val selectedQuestionIndex by viewModel.selectedQuestionIndex.collectAsStateWithLifecycle()
    val explanationCache by viewModel.explanationCache.collectAsStateWithLifecycle()
    val explanationLoading by viewModel.explanationLoading.collectAsStateWithLifecycle()
    val explanationError by viewModel.explanationError.collectAsStateWithLifecycle()

    val activeChatSessionId by viewModel.activeChatSessionId.collectAsStateWithLifecycle()
    val activeChatMessages by viewModel.activeChatMessages.collectAsStateWithLifecycle()
    val streamingAssistantText by viewModel.streamingAssistantText.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val identificationState by viewModel.identificationState.collectAsStateWithLifecycle()
    val pipelineStepLabel by viewModel.pipelineStepLabel.collectAsStateWithLifecycle()

    val practiceSession by viewModel.practiceSession.collectAsStateWithLifecycle()
    val practiceLoading by viewModel.practiceLoading.collectAsStateWithLifecycle()

    val adminAllQuestionsState by viewModel.adminAllQuestionsState.collectAsStateWithLifecycle()
    val adminImportsState by viewModel.adminImportsState.collectAsStateWithLifecycle()
    val adminReportsState by viewModel.adminReportsState.collectAsStateWithLifecycle()
    val adminBusy by viewModel.adminBusy.collectAsStateWithLifecycle()
    val pdfImportProgress by viewModel.pdfImportProgress.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        if (!feedbackMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(feedbackMessage!!)
            viewModel.clearFeedback()
        }
    }

    val exams = (examsState as? UiState.Success)?.data.orEmpty()
    val questions = (questionsState as? UiState.Success)?.data.orEmpty()
    val attempts = (attemptsState as? UiState.Success)?.data.orEmpty()
    val bookmarks = (bookmarksState as? UiState.Success)?.data.orEmpty()
    val notes = (notesState as? UiState.Success)?.data.orEmpty()
    val chatSessions = (chatSessionsState as? UiState.Success)?.data.orEmpty()

    // Wait briefly for user profile on initial sign-in
    if (profileState is UiState.Loading) {
        Scaffold(contentWindowInsets = WindowInsets.safeDrawing) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                LoadingStateView(label = "Syncing your PYQora workspace...")
            }
        }
        return
    }

    val profile = (profileState as? UiState.Success)?.data

    // Mandatory Exam Onboarding for first-time users
    if (profile != null && !profile.onboardingCompleted) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                ExamOnboardingScreen(
                    exams = exams,
                    existingProfile = profile,
                    onSaveSelection = { primaryId, primarySubBranch, selectedIds, targetDate ->
                        viewModel.saveExamOnboarding(primaryId, primarySubBranch, selectedIds, targetDate)
                    }
                )
            }
        }
        return
    }

    var currentTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var aiInitialModeTab by rememberSaveable { mutableIntStateOf(0) }
    var profileInitialSubTab by rememberSaveable { mutableIntStateOf(0) }
    var exploreInitialSubject by rememberSaveable { mutableStateOf<String?>(null) }
    var overlay by remember { mutableStateOf<OverlayRoute>(OverlayRoute.None) }

    val openQuestionViewer = { q: com.example.data.model.Question, list: List<com.example.data.model.Question> ->
        viewModel.openQuestion(q, list)
        overlay = OverlayRoute.QuestionViewer
    }

    val activeTab = MainTab.entries.getOrElse(currentTabIndex) { MainTab.HOME }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail && overlay == OverlayRoute.None) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            MainTab.entries.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = currentTabIndex == idx,
                                    onClick = {
                                        if (idx == MainTab.PROFILE.ordinal) profileInitialSubTab = 0
                                        if (idx == MainTab.EXPLORE.ordinal) exploreInitialSubject = null
                                        currentTabIndex = idx
                                    },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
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
                if (useNavigationRail && overlay == OverlayRoute.None) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        MainTab.entries.forEachIndexed { idx, tab ->
                            NavigationRailItem(
                                selected = currentTabIndex == idx,
                                onClick = {
                                    if (idx == MainTab.PROFILE.ordinal) profileInitialSubTab = 0
                                    if (idx == MainTab.EXPLORE.ordinal) exploreInitialSubject = null
                                    currentTabIndex = idx
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (val currentOverlay = overlay) {
                        OverlayRoute.QuestionViewer -> {
                            val activeQ = selectedQuestionList.getOrNull(selectedQuestionIndex)
                            val isBookmarked = activeQ != null && bookmarks.any { it.questionId == activeQ.id }
                            val similar = remember(activeQ?.id, questions) {
                                if (activeQ != null) viewModel.getSimilarQuestions(activeQ) else emptyList()
                            }
                            QuestionViewerScreen(
                                questionList = selectedQuestionList,
                                currentIndex = selectedQuestionIndex,
                                isBookmarked = isBookmarked,
                                aiExplanation = activeQ?.let { explanationCache[it.id] },
                                isExplanationLoading = explanationLoading,
                                explanationError = explanationError,
                                similarQuestions = similar,
                                checkAnswerCorrect = viewModel::isAnswerCorrect,
                                onBack = { overlay = OverlayRoute.None },
                                onNavigateDelta = viewModel::navigateQuestionDelta,
                                onToggleBookmark = { viewModel.toggleBookmark(it) },
                                onRecordAttempt = { q, ans -> viewModel.recordViewerAttempt(q, ans) },
                                onRequestAiExplanation = viewModel::requestAiExplanation,
                                onDiscussWithAi = { q ->
                                    viewModel.startOrOpenChatForQuestion(q) {
                                        overlay = OverlayRoute.None
                                        aiInitialModeTab = 0
                                        currentTabIndex = MainTab.AI_CHAT.ordinal
                                    }
                                },
                                onSaveNote = { title, body, q -> viewModel.saveStudyNote(null, title, body, q) },
                                onSubmitReport = viewModel::reportQuestion,
                                onOpenSimilarQuestion = { simQ ->
                                    viewModel.openQuestion(simQ, listOf(simQ))
                                }
                            )
                        }

                        is OverlayRoute.Intelligence -> {
                            IntelligenceScreen(
                                exams = exams,
                                questions = questions,
                                initialExamId = currentOverlay.examId ?: profile?.primaryExamId,
                                initialTopicName = currentOverlay.topicName,
                                computeAnalytics = viewModel::computeTopicAnalytics,
                                onOpenQuestion = openQuestionViewer,
                                onPracticeTopic = { cfg ->
                                    overlay = OverlayRoute.None
                                    currentTabIndex = MainTab.PRACTICE.ordinal
                                    viewModel.startPracticeSession(cfg)
                                },
                                onBack = { overlay = OverlayRoute.None }
                            )
                        }

                        OverlayRoute.EditExams -> {
                            ExamOnboardingScreen(
                                exams = exams,
                                existingProfile = profile,
                                onSaveSelection = { primaryId, primarySubBranch, selectedIds, targetDate ->
                                    viewModel.saveExamOnboarding(primaryId, primarySubBranch, selectedIds, targetDate) {
                                        exploreInitialSubject = null
                                        overlay = OverlayRoute.None
                                    }
                                },
                                onCancel = { overlay = OverlayRoute.None }
                            )
                        }

                        OverlayRoute.AdminConsole -> {
                            AdminDashboardScreen(
                                isAdmin = isAdmin,
                                isBusy = adminBusy,
                                pdfImportProgress = pdfImportProgress,
                                exams = exams,
                                allQuestions = (adminAllQuestionsState as? UiState.Success)?.data.orEmpty(),
                                imports = (adminImportsState as? UiState.Success)?.data.orEmpty(),
                                reports = (adminReportsState as? UiState.Success)?.data.orEmpty(),
                                onSeedCatalog = viewModel::adminSeedCatalog,
                                onImportPdfPaper = { uri, fileName, exam, subBranch, year, shift, maxPages, questionTypeOverride ->
                                    viewModel.adminImportPdfPaper(context, uri, fileName, exam, subBranch, year, shift, maxPages, questionTypeOverride)
                                },
                                onStageQuestion = viewModel::adminStageQuestionForReview,
                                onBulkImportJson = viewModel::adminBulkImportJson,
                                onBulkImportNormalText = viewModel::adminBulkImportNormalText,
                                onSaveCustomExam = viewModel::adminSaveCustomExam,
                                onUpdateExamSubBranches = viewModel::adminUpdateExamSubBranches,
                                onUpdateExamSubjects = viewModel::adminUpdateExamSubjects,
                                onUpdateExamSubjectChapters = viewModel::adminUpdateExamSubjectChapters,
                                onDeleteExam = viewModel::adminDeleteExam,
                                onSetVerificationStatus = viewModel::adminSetVerificationStatus,
                                onUpdateQuestionType = viewModel::adminUpdateQuestionType,
                                onApproveAllPending = viewModel::adminApproveAllPending,
                                onDeleteQuestionsBulk = viewModel::adminDeleteQuestionsBulk,
                                onResolveReport = viewModel::adminResolveReport,
                                onBack = { overlay = OverlayRoute.None }
                            )
                        }

                        OverlayRoute.None -> {
                            when (activeTab) {
                                MainTab.HOME -> {
                                    HomeDashboardScreen(
                                        profile = profile,
                                        exams = exams,
                                        questions = questions,
                                        attempts = attempts,
                                        bookmarks = bookmarks,
                                        isAdmin = isAdmin,
                                        onOpenQuickSearch = { currentTabIndex = MainTab.EXPLORE.ordinal },
                                        onOpenScanPhoto = {
                                            aiInitialModeTab = 1
                                            currentTabIndex = MainTab.AI_CHAT.ordinal
                                        },
                                        onOpenAiChat = {
                                            aiInitialModeTab = 0
                                            currentTabIndex = MainTab.AI_CHAT.ordinal
                                        },
                                        onOpenExplore = {
                                            exploreInitialSubject = null
                                            currentTabIndex = MainTab.EXPLORE.ordinal
                                        },
                                        onOpenSubjectInExplore = { subjectName ->
                                            exploreInitialSubject = subjectName
                                            currentTabIndex = MainTab.EXPLORE.ordinal
                                        },
                                        onOpenIntelligence = {
                                            overlay = OverlayRoute.Intelligence(examId = profile?.primaryExamId)
                                        },
                                        onOpenPractice = { currentTabIndex = MainTab.PRACTICE.ordinal },
                                        onOpenBookmarks = {
                                            profileInitialSubTab = 1
                                            currentTabIndex = MainTab.PROFILE.ordinal
                                        },
                                        onOpenNotes = {
                                            profileInitialSubTab = 2
                                            currentTabIndex = MainTab.PROFILE.ordinal
                                        },
                                        onChangeExam = { overlay = OverlayRoute.EditExams },
                                        onSelectExamDirectly = { examId, branch ->
                                            viewModel.saveExamOnboarding(
                                                primaryExamId = examId,
                                                primarySubBranch = branch,
                                                selectedExamIds = listOf(examId),
                                                targetDate = profile?.targetExamDate
                                            ) {
                                                exploreInitialSubject = null
                                            }
                                        },
                                        onBrowseAllExams = {
                                            viewModel.clearExamSelection {
                                                exploreInitialSubject = null
                                            }
                                        },
                                        onOpenQuestion = openQuestionViewer,
                                        onOpenAdminConsole = { overlay = OverlayRoute.AdminConsole }
                                    )
                                }

                                MainTab.EXPLORE -> {
                                    ExploreScreen(
                                        exams = exams,
                                        questions = questions,
                                        attempts = attempts,
                                        activeExamId = profile?.primaryExamId,
                                        activeSubBranch = profile?.primarySubBranch,
                                        initialSubjectFilter = exploreInitialSubject,
                                        onChangeExam = { overlay = OverlayRoute.EditExams },
                                        onSelectExamDirectly = { examId, branch ->
                                            viewModel.saveExamOnboarding(
                                                primaryExamId = examId,
                                                primarySubBranch = branch,
                                                selectedExamIds = listOf(examId),
                                                targetDate = profile?.targetExamDate
                                            ) {
                                                exploreInitialSubject = null
                                            }
                                        },
                                        onBrowseAllExams = {
                                            viewModel.clearExamSelection {
                                                exploreInitialSubject = null
                                            }
                                        },
                                        onOpenQuestion = openQuestionViewer,
                                        onStartChapterPractice = { cfg ->
                                            currentTabIndex = MainTab.PRACTICE.ordinal
                                            viewModel.startPracticeSession(cfg)
                                        },
                                        onOpenTopicIntelligence = { examId, topic ->
                                            overlay = OverlayRoute.Intelligence(examId = examId, topicName = topic)
                                        }
                                    )
                                }

                                MainTab.AI_CHAT -> {
                                    AiChatAndScanScreen(
                                        initialModeTab = aiInitialModeTab,
                                        chatSessions = chatSessions,
                                        activeSessionId = activeChatSessionId,
                                        activeMessages = activeChatMessages,
                                        streamingReply = streamingAssistantText,
                                        chatError = chatError,
                                        identificationState = identificationState,
                                        pipelineStepLabel = pipelineStepLabel,
                                        onSelectSession = viewModel::selectChatSession,
                                        onCreateNewSession = { viewModel.startOrOpenChatForQuestion(null) },
                                        onSendChatMessage = viewModel::sendChatMessage,
                                        onRunIdentify = { bmp, txt ->
                                            viewModel.identifyFromPhotoOrText(bmp, txt, profile?.primaryExamId)
                                        },
                                        onClearIdentify = viewModel::clearIdentificationResult,
                                        onOpenMatchedQuestion = { q -> openQuestionViewer(q, listOf(q)) }
                                    )
                                }

                                MainTab.PRACTICE -> {
                                    PracticeScreen(
                                        exams = exams,
                                        questions = questions,
                                        attempts = attempts,
                                        bookmarks = bookmarks,
                                        defaultExamId = profile?.primaryExamId,
                                        defaultSubBranch = profile?.primarySubBranch,
                                        session = practiceSession,
                                        isLoading = practiceLoading,
                                        explanationCache = explanationCache,
                                        isExplanationLoading = explanationLoading,
                                        explanationError = explanationError,
                                        checkAnswerCorrect = viewModel::isAnswerCorrect,
                                        onRequestAiExplanation = viewModel::requestAiExplanation,
                                        onDiscussWithAi = { q ->
                                            viewModel.startOrOpenChatForQuestion(q) {
                                                aiInitialModeTab = 0
                                                currentTabIndex = MainTab.AI_CHAT.ordinal
                                            }
                                        },
                                        onStartPractice = viewModel::startPracticeSession,
                                        onSelectAnswer = viewModel::selectPracticeAnswer,
                                        onNavigateIndex = viewModel::navigatePracticeIndex,
                                        onFinishSession = viewModel::finishPracticeSession,
                                        onRetryIncorrect = viewModel::retryIncorrectPracticeQuestions,
                                        onExitSession = viewModel::exitPracticeSession,
                                        onOpenQuestion = openQuestionViewer
                                    )
                                }

                                MainTab.PROFILE -> {
                                    ProfileAndLibraryScreen(
                                        initialSubTab = profileInitialSubTab,
                                        profile = profile,
                                        exams = exams,
                                        questions = questions,
                                        attempts = attempts,
                                        bookmarks = bookmarks,
                                        notes = notes,
                                        isAdmin = isAdmin,
                                        isDarkTheme = isDarkTheme,
                                        onSetDarkTheme = onSetDarkTheme,
                                        onChangeExamPreferences = { overlay = OverlayRoute.EditExams },
                                        onSelectSubBranch = { examId, branch ->
                                            viewModel.saveExamOnboarding(
                                                primaryExamId = examId,
                                                primarySubBranch = branch,
                                                selectedExamIds = listOf(examId),
                                                targetDate = profile?.targetExamDate
                                            ) {
                                                exploreInitialSubject = null
                                            }
                                        },
                                        onOpenIntelligence = {
                                            overlay = OverlayRoute.Intelligence(examId = profile?.primaryExamId)
                                        },
                                        onOpenAdminConsole = { overlay = OverlayRoute.AdminConsole },
                                        onOpenQuestion = openQuestionViewer,
                                        onRemoveBookmark = { q -> viewModel.toggleBookmark(q) },
                                        onSaveNote = { id, title, body -> viewModel.saveStudyNote(id, title, body) },
                                        onDeleteNote = viewModel::deleteStudyNote,
                                        onSignOut = {
                                            if (viewModel.isGuestMode) {
                                                onExitGuest()
                                            } else {
                                                signOutUser(
                                                    credentialManager = credentialManager,
                                                    scope = scope
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
