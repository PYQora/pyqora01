package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiEngineProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.data.matching.PyqAnalyticsEngine
import com.example.data.matching.PyqMatcher
import com.example.data.model.AdminImport
import com.example.data.model.AiExplanationResult
import com.example.data.model.Attempt
import com.example.data.model.Bookmark
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.Exam
import com.example.data.model.ExamCatalogHelper
import com.example.data.model.ExamPaper
import com.example.data.model.IdentificationPipelineResult
import com.example.data.model.MatchStatus
import com.example.data.model.MatchedPyq
import com.example.data.model.PracticeConfig
import com.example.data.model.PracticeSessionState
import com.example.data.model.Question
import com.example.data.model.QuestionReport
import com.example.data.model.StudyNote
import com.example.data.model.TopicAnalytics
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.PyqRepository
import com.example.data.seed.VerifiedCatalogSeed
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "PyqAppViewModel"
private const val STOP_TIMEOUT_MS = 5000L

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PyqAppViewModel(
    private val repository: PyqRepository,
    private val aiEngine: AiEngineProvider,
    val currentUserId: String
) : ViewModel() {

    companion object {
        const val GUEST_USER_ID = "guest_local_user"
    }

    val isGuestMode: Boolean = currentUserId == GUEST_USER_ID
    val aiProviderName: String = aiEngine.providerName

    private val guestProfileFlow = MutableStateFlow<UserProfile?>(
        if (isGuestMode) {
            UserProfile(
                id = GUEST_USER_ID,
                userId = GUEST_USER_ID,
                fullName = "Guest Student",
                email = "",
                primaryExamId = "gate_cse",
                primarySubBranch = "CSE",
                selectedExamIds = listOf("gate_cse"),
                targetExamDate = "2027",
                onboardingCompleted = true,
                planTier = "free",
                aiCallsToday = 0,
                lastAiResetDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            )
        } else null
    )
    private val guestAttemptsFlow = MutableStateFlow<List<Attempt>>(emptyList())
    private val guestBookmarksFlow = MutableStateFlow<List<Bookmark>>(emptyList())
    private val guestNotesFlow = MutableStateFlow<List<StudyNote>>(emptyList())
    private val guestChatSessionsFlow = MutableStateFlow<List<ChatSession>>(emptyList())
    private val guestChatMessagesMap = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())

    // --- REAL-TIME FIRESTORE STREAMS WITH TWO-TIER ERROR UNWRAPPING ---

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        if (isGuestMode) {
            guestProfileFlow
                .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(guestProfileFlow.value))
        } else {
            repository.observeUserProfile(currentUserId)
                .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load user profile")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
        }

    val examsState: StateFlow<UiState<List<Exam>>> =
        if (isGuestMode) {
            flowOf(UiState.Success(VerifiedCatalogSeed.buildExams()))
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(VerifiedCatalogSeed.buildExams()))
        } else {
            repository.observeActiveExams(currentUserId)
                .map<List<Exam>, UiState<List<Exam>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load exams")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
        }

    val papersState: StateFlow<UiState<List<ExamPaper>>> =
        if (isGuestMode) {
            flowOf(UiState.Success(VerifiedCatalogSeed.buildExamPapers()))
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(VerifiedCatalogSeed.buildExamPapers()))
        } else {
            repository.observeVerifiedPapers(currentUserId)
                .map<List<ExamPaper>, UiState<List<ExamPaper>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load papers")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
        }

    val questionsState: StateFlow<UiState<List<Question>>> =
        if (isGuestMode) {
            flowOf(UiState.Success(VerifiedCatalogSeed.buildQuestions()))
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(VerifiedCatalogSeed.buildQuestions()))
        } else {
            repository.observeVerifiedQuestions(currentUserId)
                .map<List<Question>, UiState<List<Question>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load verified PYQs")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
        }

    val attemptsState: StateFlow<UiState<List<Attempt>>> =
        if (isGuestMode) {
            guestAttemptsFlow
                .map<List<Attempt>, UiState<List<Attempt>>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))
        } else {
            repository.observeAttempts(currentUserId)
                .map<List<Attempt>, UiState<List<Attempt>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load attempt history")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
        }

    val bookmarksState: StateFlow<UiState<List<Bookmark>>> =
        if (isGuestMode) {
            guestBookmarksFlow
                .map<List<Bookmark>, UiState<List<Bookmark>>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))
        } else {
            repository.observeBookmarks(currentUserId)
                .map<List<Bookmark>, UiState<List<Bookmark>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load bookmarks")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
        }

    val notesState: StateFlow<UiState<List<StudyNote>>> =
        if (isGuestMode) {
            guestNotesFlow
                .map<List<StudyNote>, UiState<List<StudyNote>>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))
        } else {
            repository.observeNotes(currentUserId)
                .map<List<StudyNote>, UiState<List<StudyNote>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load study notes")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
        }

    val chatSessionsState: StateFlow<UiState<List<ChatSession>>> =
        if (isGuestMode) {
            guestChatSessionsFlow
                .map<List<ChatSession>, UiState<List<ChatSession>>> { UiState.Success(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))
        } else {
            repository.observeChatSessions(currentUserId)
                .map<List<ChatSession>, UiState<List<ChatSession>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load AI chat sessions")) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
        }

    // --- ADMIN ROLE & ADMIN STREAMS ---

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    val adminAllQuestionsState: StateFlow<UiState<List<Question>>> = _isAdmin
        .flatMapLatest { admin ->
            if (!admin) flowOf(UiState.Success(emptyList()))
            else repository.observeAllQuestionsForAdmin(currentUserId)
                .map<List<Question>, UiState<List<Question>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load admin questions")) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val adminImportsState: StateFlow<UiState<List<AdminImport>>> = _isAdmin
        .flatMapLatest { admin ->
            if (!admin) flowOf(UiState.Success(emptyList()))
            else repository.observeAdminImports(currentUserId)
                .map<List<AdminImport>, UiState<List<AdminImport>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load import logs")) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    val adminReportsState: StateFlow<UiState<List<QuestionReport>>> = _isAdmin
        .flatMapLatest { admin ->
            if (!admin) flowOf(UiState.Success(emptyList()))
            else repository.observeReportsForAdmin(currentUserId)
                .map<List<QuestionReport>, UiState<List<QuestionReport>>> { UiState.Success(it) }
                .catch { emit(unwrapFirestoreError(it, "Failed to load reported questions")) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Success(emptyList()))

    // --- ACTIVE QUESTION VIEWER & AI EXPLANATION ---

    private val _selectedQuestionList = MutableStateFlow<List<Question>>(emptyList())
    val selectedQuestionList: StateFlow<List<Question>> = _selectedQuestionList.asStateFlow()

    private val _selectedQuestionIndex = MutableStateFlow(0)
    val selectedQuestionIndex: StateFlow<Int> = _selectedQuestionIndex.asStateFlow()

    private val _explanationCache = MutableStateFlow<Map<String, AiExplanationResult>>(emptyMap())
    val explanationCache: StateFlow<Map<String, AiExplanationResult>> = _explanationCache.asStateFlow()

    private val _explanationLoading = MutableStateFlow(false)
    val explanationLoading: StateFlow<Boolean> = _explanationLoading.asStateFlow()

    private val _explanationError = MutableStateFlow<String?>(null)
    val explanationError: StateFlow<String?> = _explanationError.asStateFlow()

    // --- PHOTO UPLOAD & IDENTIFICATION PIPELINE ---

    private val _identificationState = MutableStateFlow<UiState<IdentificationPipelineResult>?>(null)
    val identificationState: StateFlow<UiState<IdentificationPipelineResult>?> = _identificationState.asStateFlow()

    private val _pipelineStepLabel = MutableStateFlow("")
    val pipelineStepLabel: StateFlow<String> = _pipelineStepLabel.asStateFlow()

    // --- PERSISTENT STREAMING AI QUESTION CHAT ---

    private val _activeChatSessionId = MutableStateFlow<String?>(null)
    val activeChatSessionId: StateFlow<String?> = _activeChatSessionId.asStateFlow()

    val activeChatMessages: StateFlow<List<ChatMessage>> = _activeChatSessionId
        .flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) flowOf(emptyList())
            else if (isGuestMode) {
                guestChatMessagesMap.map { it[sessionId].orEmpty() }
            } else repository.observeChatMessages(currentUserId, sessionId)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _streamingAssistantText = MutableStateFlow<String?>(null)
    val streamingAssistantText: StateFlow<String?> = _streamingAssistantText.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val failedChatMessageIds = mutableSetOf<String>()

    // --- PRACTICE SESSION ENGINE ---

    private val _practiceSession = MutableStateFlow<PracticeSessionState?>(null)
    val practiceSession: StateFlow<PracticeSessionState?> = _practiceSession.asStateFlow()

    private val _practiceLoading = MutableStateFlow(false)
    val practiceLoading: StateFlow<Boolean> = _practiceLoading.asStateFlow()

    private var practiceTimerJob: Job? = null

    // --- TRANSIENT FEEDBACK BANNER / SNACKBAR ---

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _adminBusy = MutableStateFlow(false)
    val adminBusy: StateFlow<Boolean> = _adminBusy.asStateFlow()

    private val _pdfImportProgress = MutableStateFlow<String?>(null)
    val pdfImportProgress: StateFlow<String?> = _pdfImportProgress.asStateFlow()

    private var autoSeedAttempted = false

    init {
        bootstrapSession()
    }

    private fun bootstrapSession() {
        if (isGuestMode) {
            _isAdmin.value = false
            return
        }
        viewModelScope.launch {
            repository.ensureUserProfileExists()
            val adminStatus = repository.checkIsAdmin(currentUserId)
            _isAdmin.value = adminStatus

            // If an authorized admin launches on a fresh empty database, seed the 15-exam catalog
            // and verified starter papers once automatically so the platform is immediately usable.
            if (adminStatus && !autoSeedAttempted) {
                autoSeedAttempted = true
                delay(1200L)
                val currentExams = (examsState.value as? UiState.Success)?.data.orEmpty()
                if (currentExams.isEmpty()) {
                    val result = repository.seedVerifiedCatalogIfAdmin()
                    result.onSuccess { msg ->
                        _feedbackMessage.value = msg
                    }
                } else {
                    repository.syncMissingCanonicalExamsIfAdmin(currentExams)
                }
            }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun showFeedback(message: String) {
        _feedbackMessage.value = message
    }

    // --- ONBOARDING & PROFILE ---

    fun saveExamOnboarding(
        primaryExamId: String?,
        primarySubBranch: String?,
        selectedExamIds: List<String>,
        targetDate: String?,
        onComplete: () -> Unit = {}
    ) {
        if (isGuestMode) {
            val cleanBranch = ExamCatalogHelper.normalizeSubBranch(primarySubBranch)
            guestProfileFlow.value = guestProfileFlow.value?.copy(
                primaryExamId = primaryExamId,
                primarySubBranch = cleanBranch,
                selectedExamIds = selectedExamIds,
                targetExamDate = targetDate,
                onboardingCompleted = true
            )
            _feedbackMessage.value = when {
                primaryExamId.isNullOrBlank() -> "Exploring all exams by category."
                !cleanBranch.isNullOrBlank() -> "Switched to exam & branch ($cleanBranch)."
                else -> "Exam preferences updated."
            }
            onComplete()
            return
        }
        viewModelScope.launch {
            repository.saveExamSelection(primaryExamId, primarySubBranch, selectedExamIds, targetDate)
                .onSuccess {
                    _feedbackMessage.value = when {
                        primaryExamId.isNullOrBlank() -> "Exploring all exams by category."
                        !primarySubBranch.isNullOrBlank() -> "Switched to exam & branch ($primarySubBranch)."
                        else -> "Exam preferences updated."
                    }
                    onComplete()
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to save exam preferences."
                }
        }
    }

    fun clearExamSelection(onComplete: () -> Unit = {}) {
        saveExamOnboarding(
            primaryExamId = null,
            primarySubBranch = null,
            selectedExamIds = emptyList(),
            targetDate = (userProfileState.value as? UiState.Success)?.data?.targetExamDate,
            onComplete = onComplete
        )
    }

    // --- QUESTION VIEWER & SIMILAR PYQs ---

    fun openQuestion(question: Question, contextList: List<Question> = listOf(question)) {
        val list = if (contextList.any { it.id == question.id }) contextList else listOf(question)
        _selectedQuestionList.value = list
        _selectedQuestionIndex.value = list.indexOfFirst { it.id == question.id }.coerceAtLeast(0)
        _explanationError.value = null
    }

    fun navigateQuestionDelta(delta: Int) {
        val list = _selectedQuestionList.value
        if (list.isEmpty()) return
        val next = (_selectedQuestionIndex.value + delta).coerceIn(0, list.lastIndex)
        _selectedQuestionIndex.value = next
        _explanationError.value = null
    }

    fun getSimilarQuestions(question: Question): List<MatchedPyq> {
        val catalog = (questionsState.value as? UiState.Success)?.data.orEmpty()
        return PyqMatcher.findSimilarQuestions(question, catalog)
    }

    fun requestAiExplanation(question: Question) {
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (!canConsumeAiCall(profile)) {
            _explanationError.value = "Daily free AI explanation limit reached (${PyqRepository.FREE_DAILY_AI_LIMIT}/day). Upgrade entitlements for higher limits."
            return
        }
        viewModelScope.launch {
            _explanationLoading.value = true
            _explanationError.value = null
            try {
                val catalog = (questionsState.value as? UiState.Success)?.data.orEmpty()
                val similar = PyqMatcher.findSimilarQuestions(question, catalog)
                val primaryMatch = if (question.verificationStatus == "verified") {
                    MatchedPyq(
                        question = question,
                        matchStatus = MatchStatus.EXACT,
                        confidencePercent = 100,
                        reason = "Opened directly from verified ${question.examShortName} ${question.year} paper."
                    )
                } else null

                val result = aiEngine.explainQuestion(
                    queryText = buildString {
                        appendLine(question.questionText)
                        if (question.options.isNotEmpty()) {
                            appendLine(question.options.joinToString("\n"))
                        }
                    },
                    primaryMatch = primaryMatch,
                    similarMatches = similar
                )
                _explanationCache.value = _explanationCache.value + (question.id to result)
                incrementAiUsageForCurrentMode(profile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI explanation error", e)
                _explanationError.value = formatExactExceptionMessage(e)
            } finally {
                _explanationLoading.value = false
            }
        }
    }

    // --- PHOTO UPLOAD & TEXT QUESTION IDENTIFICATION PIPELINE ---

    fun identifyFromPhotoOrText(
        bitmap: Bitmap?,
        typedText: String,
        examFilterId: String? = null
    ) {
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (!canConsumeAiCall(profile)) {
            _identificationState.value = UiState.Error(
                "Daily free AI limit reached (${PyqRepository.FREE_DAILY_AI_LIMIT}/day)."
            )
            return
        }
        viewModelScope.launch {
            _identificationState.value = UiState.Loading
            try {
                var visionResult = null as com.example.data.model.VisionExtractionResult?
                val queryText = if (bitmap != null) {
                    _pipelineStepLabel.value = "Running Vision OCR & equation extraction..."
                    val extracted = aiEngine.extractQuestionFromImage(bitmap)
                    visionResult = extracted
                    buildString {
                        append(extracted.extractedText)
                        if (typedText.isNotBlank()) {
                            append("\n")
                            append(typedText.trim())
                        }
                    }.trim()
                } else {
                    typedText.trim()
                }

                if (queryText.length < 5) {
                    _identificationState.value = UiState.Error(
                        "Could not extract a readable question. Try a sharper photo or type at least a few words."
                    )
                    return@launch
                }

                _pipelineStepLabel.value = "Normalizing & matching against verified PYQ database..."
                val catalog = (questionsState.value as? UiState.Success)?.data.orEmpty()
                val matches = PyqMatcher.matchQueryAgainstCatalog(queryText, catalog, examFilterId)
                val exact = matches.filter { it.matchStatus == MatchStatus.EXACT }
                val near = matches.filter { it.matchStatus == MatchStatus.NEAR }
                val concept = matches.filter { it.matchStatus == MatchStatus.CONCEPT }

                val topMatch = exact.firstOrNull() ?: near.firstOrNull()
                val topStatus = when {
                    exact.isNotEmpty() -> MatchStatus.EXACT
                    near.isNotEmpty() -> MatchStatus.NEAR
                    concept.isNotEmpty() -> MatchStatus.CONCEPT
                    else -> MatchStatus.NONE
                }

                _pipelineStepLabel.value = "Generating grounded AI explanation..."
                val explanation = aiEngine.explainQuestion(
                    queryText = queryText,
                    primaryMatch = topMatch,
                    similarMatches = (near + concept).filter { it.question.id != topMatch?.question?.id }.take(5)
                )
                incrementAiUsageForCurrentMode(profile)

                _identificationState.value = UiState.Success(
                    IdentificationPipelineResult(
                        inputQuery = queryText,
                        visionExtraction = visionResult,
                        topMatchStatus = topStatus,
                        exactMatches = exact,
                        possibleMatches = near,
                        conceptualMatches = concept,
                        aiExplanation = explanation
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Question identification pipeline failed", e)
                _identificationState.value = UiState.Error(formatExactExceptionMessage(e))
            } finally {
                _pipelineStepLabel.value = ""
            }
        }
    }

    fun clearIdentificationResult() {
        _identificationState.value = null
    }

    // --- PERSISTENT STREAMING AI QUESTION CHAT ---

    fun startOrOpenChatForQuestion(question: Question?, initialPrompt: String? = null, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            val sessions = (chatSessionsState.value as? UiState.Success)?.data.orEmpty()
            val existing = if (question != null) {
                sessions.firstOrNull { it.questionId == question.id }
            } else null

            val sessionId = if (existing != null) {
                existing.id
            } else if (isGuestMode) {
                val id = "guest_sess_${System.currentTimeMillis()}"
                val title = if (question != null) {
                    "${question.examShortName} ${question.year} • ${question.topicName}"
                } else {
                    "New PYQ Doubt Session"
                }
                val newSession = ChatSession(
                    id = id,
                    questionId = question?.id,
                    examShortName = question?.examShortName,
                    title = title,
                    questionSnapshot = question?.questionText?.take(3800),
                    lastMessagePreview = "",
                    messageCount = 0
                )
                guestChatSessionsFlow.value = listOf(newSession) + guestChatSessionsFlow.value
                id
            } else {
                val title = if (question != null) {
                    "${question.examShortName} ${question.year} • ${question.topicName}"
                } else {
                    "New PYQ Doubt Session"
                }
                repository.createChatSession(title = title, question = question)
                    .getOrElse {
                        _feedbackMessage.value = "Could not create chat session: ${it.localizedMessage}"
                        return@launch
                    }
            }
            _activeChatSessionId.value = sessionId
            _chatError.value = null
            onOpened()
            if (!initialPrompt.isNullOrBlank()) {
                sendChatMessage(initialPrompt, attachedImage = null)
            }
        }
    }

    fun selectChatSession(sessionId: String) {
        _activeChatSessionId.value = sessionId
        _chatError.value = null
    }

    private fun formatExactExceptionMessage(e: Throwable): String {
        val msg = e.message?.trim().orEmpty()
        val causeMsg = e.cause?.message?.trim().orEmpty()
        val type = e::class.java.simpleName.ifBlank { "Exception" }
        return when {
            msg.isNotBlank() && causeMsg.isNotBlank() && !msg.contains(causeMsg) -> "$msg ($causeMsg)"
            msg.isNotBlank() -> msg
            causeMsg.isNotBlank() -> "$type: $causeMsg"
            else -> "$type: Unknown error"
        }
    }

    /**
     * Produces a strictly alternating (user -> assistant) history list excluding failed
     * message IDs, error messages, consecutive same-role turns, and any trailing unanswered
     * user turn before dispatching the next prompt.
     */
    internal fun sanitizeChatHistoryForApi(messages: List<ChatMessage>): List<ChatMessage> {
        if (messages.isEmpty()) return emptyList()
        val cleaned = mutableListOf<ChatMessage>()
        for (msg in messages.takeLast(20)) {
            if (msg.id.isNotBlank() && msg.id in failedChatMessageIds) continue
            val rawRole = msg.role.trim().lowercase()
            if (rawRole == "error" || rawRole == "system") continue
            val text = msg.content.trim()
            if (text.isBlank()) continue

            val normalizedRole = if (rawRole == "assistant" || rawRole == "model") "assistant" else "user"
            val isErrorMsg = normalizedRole == "assistant" &&
                (text == "Thinking..." || text.startsWith("Error:", ignoreCase = true))
            if (isErrorMsg) {
                if (cleaned.lastOrNull()?.role == "user") {
                    cleaned.removeAt(cleaned.lastIndex)
                }
                continue
            }

            // Seed prompt ends with a model turn, so conversation history must start with "user".
            if (cleaned.isEmpty() && normalizedRole == "assistant") continue

            val last = cleaned.lastOrNull()
            if (last != null && last.role == normalizedRole) {
                if (normalizedRole == "user") {
                    // Replace/skip orphaned previous unanswered user turn so roles strictly alternate.
                    cleaned[cleaned.lastIndex] = msg.copy(role = "user", content = text)
                } else if (last.content != text) {
                    cleaned[cleaned.lastIndex] = last.copy(content = "${last.content}\n\n$text")
                }
                continue
            }
            cleaned.add(msg.copy(role = normalizedRole, content = text))
        }

        // Never leave a dangling unanswered "user" message at the end of API history.
        while (cleaned.lastOrNull()?.role == "user") {
            cleaned.removeAt(cleaned.lastIndex)
        }
        return if (cleaned.size > 10) cleaned.takeLast(10) else cleaned
    }

    fun sendChatMessage(prompt: String, attachedImage: Bitmap? = null) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank() && attachedImage == null) return
        val profile = (userProfileState.value as? UiState.Success)?.data
        if (!canConsumeAiCall(profile)) {
            _chatError.value = "Daily free AI chat limit reached (${PyqRepository.FREE_DAILY_AI_LIMIT}/day)."
            return
        }

        viewModelScope.launch {
            _chatError.value = null
            _streamingAssistantText.value = ""
            var createdSessionId: String? = null
            var persistedUserMsgId: String? = null
            try {
                var sessionId = _activeChatSessionId.value
                if (sessionId.isNullOrBlank()) {
                    if (isGuestMode) {
                        val id = "guest_sess_${System.currentTimeMillis()}"
                        val newSession = ChatSession(
                            id = id,
                            title = cleanPrompt.ifBlank { "Image Question Chat" }.take(60),
                            lastMessagePreview = "",
                            messageCount = 0
                        )
                        guestChatSessionsFlow.value = listOf(newSession) + guestChatSessionsFlow.value
                        sessionId = id
                    } else {
                        sessionId = repository.createChatSession(
                            title = cleanPrompt.ifBlank { "Image Question Chat" }.take(60)
                        ).getOrElse {
                            _chatError.value = "Failed to start session: ${formatExactExceptionMessage(it)}"
                            return@launch
                        }
                    }
                    _activeChatSessionId.value = sessionId
                }
                createdSessionId = sessionId

                val messageText = cleanPrompt.ifBlank { "Please analyze and solve the attached question image." }
                val currentHistory = sanitizeChatHistoryForApi(activeChatMessages.value)

                if (isGuestMode) {
                    val msgId = "guest_msg_${System.currentTimeMillis()}_u"
                    persistedUserMsgId = msgId
                    val userMsg = ChatMessage(
                        id = msgId,
                        role = "user",
                        content = messageText,
                        hasImage = attachedImage != null
                    )
                    val curMap = guestChatMessagesMap.value
                    guestChatMessagesMap.value = curMap + (sessionId to (curMap[sessionId].orEmpty() + userMsg))
                } else {
                    persistedUserMsgId = repository.appendChatMessage(
                        sessionId = sessionId,
                        role = "user",
                        content = messageText,
                        hasImage = attachedImage != null
                    ).onFailure {
                        Log.w(TAG, "Failed to persist user chat message", it)
                    }.getOrNull()
                }

                val activeSession = (chatSessionsState.value as? UiState.Success)?.data
                    ?.firstOrNull { it.id == sessionId }
                val catalog = (questionsState.value as? UiState.Success)?.data.orEmpty()
                val linkedQuestion = activeSession?.questionId?.let { qId ->
                    catalog.firstOrNull { it.id == qId }
                }

                var finalReply = ""
                aiEngine.streamQuestionChat(
                    questionContext = linkedQuestion,
                    fallbackSnapshot = activeSession?.questionSnapshot,
                    history = currentHistory,
                    userPrompt = messageText,
                    attachedImage = attachedImage
                ).collect { accumulated ->
                    finalReply = accumulated
                    _streamingAssistantText.value = accumulated
                }
                if (finalReply.isBlank()) {
                    throw IllegalStateException("AI returned an empty response. Please try again.")
                }
                if (isGuestMode) {
                    val replyMsg = ChatMessage(
                        id = "guest_msg_${System.currentTimeMillis()}_a",
                        role = "assistant",
                        content = finalReply,
                        hasImage = false
                    )
                    val curMap = guestChatMessagesMap.value
                    val updatedList = curMap[sessionId].orEmpty() + replyMsg
                    guestChatMessagesMap.value = curMap + (sessionId to updatedList)
                    guestChatSessionsFlow.value = guestChatSessionsFlow.value.map { sess ->
                        if (sess.id == sessionId) {
                            sess.copy(lastMessagePreview = finalReply.take(380), messageCount = updatedList.size)
                        } else sess
                    }
                } else {
                    repository.appendChatMessage(
                        sessionId = sessionId,
                        role = "assistant",
                        content = finalReply,
                        hasImage = false
                    )
                }
                incrementAiUsageForCurrentMode(profile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat streaming failed", e)
                val msgId = persistedUserMsgId
                val sId = createdSessionId
                if (!msgId.isNullOrBlank()) {
                    failedChatMessageIds.add(msgId)
                    if (!sId.isNullOrBlank()) {
                        if (isGuestMode) {
                            val curMap = guestChatMessagesMap.value
                            guestChatMessagesMap.value = curMap + (sId to curMap[sId].orEmpty().filterNot { it.id == msgId })
                        } else {
                            repository.deleteChatMessage(sId, msgId)
                        }
                    }
                }
                _chatError.value = formatExactExceptionMessage(e)
            } finally {
                _streamingAssistantText.value = null
            }
        }
    }

    // --- ATTEMPTS, BOOKMARKS, NOTES, REPORTS ---

    fun recordViewerAttempt(question: Question, selectedAnswer: String, timeTakenSec: Int = 30) {
        if (question.verificationStatus == "ai_generated") return
        val correct = isAnswerCorrect(question, selectedAnswer)
        if (isGuestMode) {
            val attempt = Attempt(
                id = "guest_att_${System.currentTimeMillis()}",
                questionId = question.id,
                examId = question.examId,
                examShortName = question.examShortName,
                subjectName = question.subjectName,
                topicName = question.topicName,
                selectedAnswer = selectedAnswer,
                correct = correct,
                timeTakenSeconds = timeTakenSec,
                practiceMode = "viewer"
            )
            guestAttemptsFlow.value = listOf(attempt) + guestAttemptsFlow.value
            return
        }
        viewModelScope.launch {
            repository.recordAttempt(
                question = question,
                selectedAnswer = selectedAnswer,
                isCorrect = correct,
                timeTakenSeconds = timeTakenSec,
                practiceMode = "viewer"
            )
        }
    }

    fun toggleBookmark(question: Question, folderTag: String = "High Yield") {
        val bookmarks = (bookmarksState.value as? UiState.Success)?.data.orEmpty()
        val exists = bookmarks.any { it.questionId == question.id }
        if (isGuestMode) {
            if (exists) {
                guestBookmarksFlow.value = bookmarks.filterNot { it.questionId == question.id }
                _feedbackMessage.value = "Removed from bookmarks."
            } else {
                val bm = Bookmark(
                    id = question.id,
                    questionId = question.id,
                    examId = question.examId,
                    examShortName = question.examShortName,
                    subjectName = question.subjectName,
                    topicName = question.topicName,
                    year = question.year,
                    questionSnippet = question.questionText.take(380),
                    folderTag = folderTag
                )
                guestBookmarksFlow.value = listOf(bm) + bookmarks
                _feedbackMessage.value = "Saved to bookmarks."
            }
            return
        }
        viewModelScope.launch {
            repository.toggleBookmark(question, currentlyBookmarked = exists, folderTag = folderTag)
                .onSuccess {
                    _feedbackMessage.value = if (exists) "Removed from bookmarks." else "Saved to bookmarks."
                }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage ?: "Failed to update bookmark."
                }
        }
    }

    fun saveStudyNote(noteId: String?, title: String, noteText: String, question: Question? = null) {
        if (isGuestMode) {
            val cleanTitle = title.trim()
            val cleanBody = noteText.trim()
            if (cleanTitle.isBlank() || cleanBody.isBlank()) {
                _feedbackMessage.value = "Enter both title and note content."
                return
            }
            val current = guestNotesFlow.value
            guestNotesFlow.value = if (!noteId.isNullOrBlank()) {
                current.map { n ->
                    if (n.id == noteId) {
                        n.copy(
                            title = cleanTitle,
                            noteText = cleanBody,
                            topicName = question?.topicName ?: n.topicName
                        )
                    } else n
                }
            } else {
                listOf(
                    StudyNote(
                        id = "guest_note_${System.currentTimeMillis()}",
                        questionId = question?.id,
                        examShortName = question?.examShortName,
                        topicName = question?.topicName,
                        title = cleanTitle,
                        noteText = cleanBody
                    )
                ) + current
            }
            _feedbackMessage.value = "Note saved locally."
            return
        }
        viewModelScope.launch {
            repository.saveNote(noteId, title, noteText, question)
                .onSuccess { _feedbackMessage.value = "Note saved." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not save note." }
        }
    }

    fun deleteStudyNote(noteId: String) {
        if (isGuestMode) {
            guestNotesFlow.value = guestNotesFlow.value.filterNot { it.id == noteId }
            _feedbackMessage.value = "Note deleted."
            return
        }
        viewModelScope.launch {
            repository.deleteNote(noteId)
                .onSuccess { _feedbackMessage.value = "Note deleted." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not delete note." }
        }
    }

    fun reportQuestion(question: Question, reason: String, details: String) {
        if (isGuestMode) {
            _feedbackMessage.value = "Sign in to submit reports."
            return
        }
        viewModelScope.launch {
            repository.submitQuestionReport(question, reason, details)
                .onSuccess { _feedbackMessage.value = "Report submitted for admin verification." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to submit report." }
        }
    }

    // --- PYQ INTELLIGENCE ANALYTICS ---

    fun computeTopicAnalytics(exam: Exam, topicName: String): TopicAnalytics {
        val verifiedQuestions = (questionsState.value as? UiState.Success)?.data.orEmpty()
        val verifiedPapers = (papersState.value as? UiState.Success)?.data.orEmpty()
        return PyqAnalyticsEngine.computeTopicAnalytics(exam, topicName, verifiedQuestions, verifiedPapers)
    }

    // --- PRACTICE ENGINE ---

    fun startPracticeSession(config: PracticeConfig) {
        practiceTimerJob?.cancel()
        if (config.aiGeneratedMode) {
            val profile = (userProfileState.value as? UiState.Success)?.data
            if (!canConsumeAiCall(profile)) {
                _feedbackMessage.value = "Daily AI quota reached for AI-generated practice."
                return
            }
            viewModelScope.launch {
                _practiceLoading.value = true
                try {
                    val exams = (examsState.value as? UiState.Success)?.data.orEmpty()
                    val examName = exams.firstOrNull { it.id == config.examId }?.shortName ?: "Competitive Exam"
                    val generated = aiEngine.generatePracticeQuestions(
                        examName = examName,
                        subjectName = if (config.subjectName.equals("All subjects", ignoreCase = true)) "Core Concepts" else config.subjectName,
                        topicName = if (config.topicName.equals("All chapters", ignoreCase = true) || config.topicName.equals("All Topics", ignoreCase = true)) "Mixed High-Yield" else config.topicName,
                        difficulty = if (config.difficultyFilter == "All") "Medium" else config.difficultyFilter,
                        count = config.questionCount.coerceIn(1, 5)
                    )
                    if (generated.isEmpty()) {
                        _feedbackMessage.value = "Could not generate AI practice questions. Please try again."
                        return@launch
                    }
                    incrementAiUsageForCurrentMode(profile)
                    launchPracticeState(config, generated, isAiGenerated = true)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _feedbackMessage.value = e.localizedMessage ?: "AI practice generation failed."
                } finally {
                    _practiceLoading.value = false
                }
            }
            return
        }

        val verified = (questionsState.value as? UiState.Success)?.data.orEmpty()
        val attempts = (attemptsState.value as? UiState.Success)?.data.orEmpty()
        val bookmarks = (bookmarksState.value as? UiState.Success)?.data.orEmpty()
        val solvedIds = attempts.map { it.questionId }.toSet()
        val incorrectIds = attempts.groupBy { it.questionId }
            .filterValues { list -> list.firstOrNull()?.correct == false }
            .keys
        val bookmarkedIds = bookmarks.map { it.questionId }.toSet()

        val filtered = verified.filter { q ->
            val branchOk = config.subBranch.isNullOrBlank() ||
                q.subBranch.isNullOrBlank() ||
                q.subBranch.equals(config.subBranch, ignoreCase = true)
            val subjectOk = config.subjectName.equals("All subjects", ignoreCase = true) ||
                config.subjectName.equals("All Subjects", ignoreCase = true) ||
                ExamCatalogHelper.subjectsMatch(q.subjectName, config.subjectName)
            val chapterOk = config.topicName.equals("All chapters", ignoreCase = true) ||
                config.topicName.equals("All Topics", ignoreCase = true) ||
                ExamCatalogHelper.chaptersMatch(q.topicName, config.topicName)
            val yearOk = config.yearFilter == null || q.year == config.yearFilter
            val diffOk = config.difficultyFilter == "All" || q.difficulty.equals(config.difficultyFilter, ignoreCase = true)
            val typeOk = config.questionTypeFilter.equals("All types", ignoreCase = true) ||
                config.questionTypeFilter == "All" ||
                q.questionType.equals(config.questionTypeFilter, ignoreCase = true)
            val statusOk = when (config.statusFilter) {
                "Unattempted" -> q.id !in solvedIds
                "Solved" -> q.id in solvedIds
                "Incorrect" -> q.id in incorrectIds
                "Bookmarked" -> q.id in bookmarkedIds
                else -> true
            }
            (config.examId.isBlank() || q.examId == config.examId) &&
                branchOk && subjectOk && chapterOk && yearOk && diffOk && typeOk && statusOk
        }.shuffled().let { list ->
            if (config.questionCount <= 0) list else list.take(config.questionCount)
        }

        if (filtered.isEmpty()) {
            _feedbackMessage.value = "No verified PYQs match those filters yet. Try broadening your selection."
            return
        }
        launchPracticeState(config, filtered, isAiGenerated = false)
    }

    fun retryIncorrectPracticeQuestions() {
        val current = _practiceSession.value ?: return
        val answeredWrong = current.questions.filter { q ->
            val ans = current.answers[q.id].orEmpty()
            ans.isNotBlank() && !isAnswerCorrect(q, ans)
        }
        val targets = if (answeredWrong.isNotEmpty()) {
            answeredWrong
        } else {
            current.questions.filter { q -> current.answers[q.id].isNullOrBlank() }
        }
        if (targets.isEmpty()) {
            _feedbackMessage.value = "All questions were answered correctly!"
            return
        }
        launchPracticeState(
            config = current.config.copy(timedMode = false, immediateFeedback = true),
            questions = targets,
            isAiGenerated = current.isAiGeneratedPractice
        )
    }

    private fun launchPracticeState(config: PracticeConfig, questions: List<Question>, isAiGenerated: Boolean) {
        val sessionId = "prac_${System.currentTimeMillis()}"
        _practiceSession.value = PracticeSessionState(
            sessionId = sessionId,
            config = config,
            questions = questions,
            isAiGeneratedPractice = isAiGenerated
        )
        practiceTimerJob?.cancel()
        practiceTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val state = _practiceSession.value ?: break
                if (state.finished) break
                val nextElapsed = state.elapsedSeconds + 1
                if (state.config.timedMode && nextElapsed >= state.config.durationMinutes * 60) {
                    finishPracticeSession()
                    break
                } else {
                    _practiceSession.value = state.copy(elapsedSeconds = nextElapsed)
                }
            }
        }
    }

    fun selectPracticeAnswer(questionId: String, answer: String, submitForFeedback: Boolean = true) {
        val state = _practiceSession.value ?: return
        if (state.finished) return
        val nextSubmitted = if (state.config.immediateFeedback && submitForFeedback) {
            state.submittedQuestionIds + questionId
        } else state.submittedQuestionIds
        _practiceSession.value = state.copy(
            answers = state.answers + (questionId to answer),
            submittedQuestionIds = nextSubmitted
        )
    }

    fun navigatePracticeIndex(index: Int) {
        val state = _practiceSession.value ?: return
        _practiceSession.value = state.copy(
            currentIndex = index.coerceIn(0, state.questions.lastIndex)
        )
    }

    fun finishPracticeSession() {
        val state = _practiceSession.value ?: return
        if (state.finished) return
        practiceTimerJob?.cancel()
        _practiceSession.value = state.copy(
            finished = true,
            submittedQuestionIds = state.questions.map { it.id }.toSet()
        )
        // Persist real PYQ attempts (skip AI-generated practice drills from PYQ official stats)
        if (!state.isAiGeneratedPractice) {
            val attemptedCount = state.questions.count { !state.answers[it.id].isNullOrBlank() }
            val perQuestionSec = if (attemptedCount > 0) {
                (state.elapsedSeconds / attemptedCount).coerceAtLeast(1)
            } else 1
            if (isGuestMode) {
                val newAttempts = state.questions.mapNotNull { q ->
                    val ans = state.answers[q.id]
                    if (ans.isNullOrBlank()) null
                    else Attempt(
                        id = "guest_att_${System.currentTimeMillis()}_${q.id}",
                        questionId = q.id,
                        examId = q.examId,
                        examShortName = q.examShortName,
                        subjectName = q.subjectName,
                        topicName = q.topicName,
                        selectedAnswer = ans,
                        correct = isAnswerCorrect(q, ans),
                        timeTakenSeconds = perQuestionSec,
                        practiceMode = if (state.config.timedMode) "timed" else "untimed",
                        sessionId = state.sessionId
                    )
                }
                if (newAttempts.isNotEmpty()) {
                    guestAttemptsFlow.value = newAttempts + guestAttemptsFlow.value
                }
            } else {
                viewModelScope.launch {
                    state.questions.forEach { q ->
                        val ans = state.answers[q.id]
                        if (!ans.isNullOrBlank()) {
                            repository.recordAttempt(
                                question = q,
                                selectedAnswer = ans,
                                isCorrect = isAnswerCorrect(q, ans),
                                timeTakenSeconds = perQuestionSec,
                                practiceMode = if (state.config.timedMode) "timed" else "untimed",
                                sessionId = state.sessionId
                            )
                        }
                    }
                }
            }
        }
    }

    fun exitPracticeSession() {
        practiceTimerJob?.cancel()
        _practiceSession.value = null
    }

    // --- ADMIN CONSOLE ACTIONS ---

    fun adminSeedCatalog() {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            repository.seedVerifiedCatalogIfAdmin()
                .onSuccess { _feedbackMessage.value = it }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Catalog seed failed." }
            _adminBusy.value = false
        }
    }

    fun adminStageQuestionForReview(question: Question) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            repository.createQuestionForReview(question)
                .onSuccess { _feedbackMessage.value = "Question staged in Review Queue (pending verification)." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Failed to stage question." }
            _adminBusy.value = false
        }
    }

    fun adminBulkImportJson(
        exam: Exam,
        subBranch: String?,
        jsonPayload: String,
        sourceName: String,
        questionTypeOverride: String? = null
    ) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            val existing = (adminAllQuestionsState.value as? UiState.Success)?.data.orEmpty()
            repository.bulkImportQuestionsJson(
                exam = exam,
                subBranch = subBranch,
                jsonPayload = jsonPayload,
                sourceName = sourceName,
                existingQuestions = existing,
                questionTypeOverride = questionTypeOverride
            )
                .onSuccess { _feedbackMessage.value = it }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Invalid JSON import format." }
            _adminBusy.value = false
        }
    }

    fun adminBulkImportNormalText(
        exam: Exam,
        subBranch: String?,
        year: Int,
        subject: String,
        topic: String,
        rawText: String,
        sourceName: String,
        questionTypeOverride: String? = null
    ) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            val existing = (adminAllQuestionsState.value as? UiState.Success)?.data.orEmpty()
            repository.bulkImportNormalTextQuestions(
                exam = exam,
                subBranch = subBranch,
                defaultYear = year,
                defaultSubject = subject,
                defaultTopic = topic,
                rawText = rawText,
                sourceName = sourceName,
                existingQuestions = existing,
                questionTypeOverride = questionTypeOverride
            )
                .onSuccess { _feedbackMessage.value = it }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not parse normal text questions." }
            _adminBusy.value = false
        }
    }

    fun adminSaveCustomExam(
        examId: String?,
        name: String,
        shortName: String,
        category: String,
        description: String,
        subjects: List<String>,
        subBranches: List<String>,
        language: String
    ) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            val nextOrder = ((examsState.value as? UiState.Success)?.data?.size ?: 15) + 1
            repository.createOrUpdateExam(
                examIdInput = examId,
                name = name,
                shortName = shortName,
                category = category,
                description = description,
                subjects = subjects,
                subBranches = subBranches,
                language = language,
                displayOrder = nextOrder.coerceAtMost(100)
            ).onSuccess { _feedbackMessage.value = it }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not save exam." }
            _adminBusy.value = false
        }
    }

    fun adminUpdateExamSubBranches(examId: String, subBranches: List<String>) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            repository.updateExamSubBranches(examId, subBranches)
                .onSuccess { _feedbackMessage.value = it }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not update sub-branches." }
            _adminBusy.value = false
        }
    }

    fun adminUpdateExamSubjects(exam: Exam, branch: String?, subjects: List<String>) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            repository.updateExamSubjects(exam, branch, subjects)
                .onSuccess { _feedbackMessage.value = it }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not update subjects." }
            _adminBusy.value = false
        }
    }

    fun adminUpdateExamSubjectChapters(exam: Exam, subjectName: String, chapters: List<String>) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            repository.updateExamSubjectChapters(exam, subjectName, chapters)
                .onSuccess { _feedbackMessage.value = it }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not update chapters." }
            _adminBusy.value = false
        }
    }

    fun adminDeleteQuestionsBulk(questionIds: List<String>) {
        if (!_isAdmin.value || questionIds.isEmpty()) return
        viewModelScope.launch {
            _adminBusy.value = true
            repository.deleteQuestionsBulk(questionIds)
                .onSuccess { count -> _feedbackMessage.value = "Deleted $count question(s) permanently." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not delete selected questions." }
            _adminBusy.value = false
        }
    }

    fun adminDeleteExam(examId: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            repository.deleteExam(examId)
                .onSuccess { _feedbackMessage.value = it }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not delete exam." }
            _adminBusy.value = false
        }
    }

    fun adminImportPdfPaper(
        context: Context,
        pdfUri: Uri,
        fileName: String,
        exam: Exam,
        subBranch: String?,
        year: Int,
        shift: String,
        maxPagesToScan: Int,
        questionTypeOverride: String? = null
    ) {
        if (!_isAdmin.value || _adminBusy.value) return
        viewModelScope.launch {
            _adminBusy.value = true
            _pdfImportProgress.value = "Opening PDF document..."
            try {
                val appContext = context.applicationContext
                val extractedAll = mutableListOf<Question>()

                val totalPages = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openFileDescriptor(pdfUri, "r")?.use { pfd ->
                        PdfRenderer(pfd).use { renderer -> renderer.pageCount }
                    } ?: 0
                }

                if (totalPages <= 0) {
                    _feedbackMessage.value = "Could not open PDF or PDF has 0 pages."
                    return@launch
                }

                val pagesToProcess = totalPages.coerceAtMost(maxPagesToScan.coerceIn(1, 60))
                val batchSize = 3
                var startPage = 0

                while (startPage < pagesToProcess) {
                    val endExclusive = (startPage + batchSize).coerceAtMost(pagesToProcess)
                    val rangeLabel = "Pages ${startPage + 1}–$endExclusive of $pagesToProcess"
                    _pdfImportProgress.value = "Reading $rangeLabel… (${extractedAll.size} Qs extracted so far)"

                    val bitmaps = withContext(Dispatchers.IO) {
                        val rendered = mutableListOf<Bitmap>()
                        appContext.contentResolver.openFileDescriptor(pdfUri, "r")?.use { pfd ->
                            PdfRenderer(pfd).use { renderer ->
                                for (p in startPage until endExclusive) {
                                    renderer.openPage(p).use { page ->
                                        val scale = (1400f / page.width.coerceAtLeast(1)).coerceIn(1.0f, 2.5f)
                                        val w = (page.width * scale).toInt().coerceAtLeast(1)
                                        val h = (page.height * scale).toInt().coerceAtLeast(1)
                                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                        Canvas(bmp).drawColor(Color.WHITE)
                                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        rendered.add(bmp)
                                    }
                                }
                            }
                        }
                        rendered
                    }

                    try {
                        val cleanTypeOverride = questionTypeOverride?.trim()?.uppercase()
                            ?.takeIf { it in listOf("MCQ", "MSQ", "NUMERICAL", "TEXT") }
                        val batchQs = aiEngine.extractQuestionsFromPdfPages(
                            exam = exam,
                            defaultYear = year,
                            defaultShift = shift,
                            sourceName = fileName,
                            pageBitmaps = bitmaps,
                            pageRangeLabel = rangeLabel
                        ).map { q ->
                            val withBranch = if (!subBranch.isNullOrBlank()) q.copy(subBranch = subBranch) else q
                            if (cleanTypeOverride != null) withBranch.copy(questionType = cleanTypeOverride) else withBranch
                        }
                        extractedAll.addAll(batchQs)
                    } finally {
                        bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                    }

                    startPage = endExclusive
                }

                if (extractedAll.isEmpty()) {
                    _feedbackMessage.value = "No readable exam questions were detected in the scanned PDF pages."
                    return@launch
                }

                _pdfImportProgress.value = "Saving ${extractedAll.size} extracted questions to Review Queue..."
                val existing = (adminAllQuestionsState.value as? UiState.Success)?.data.orEmpty()
                repository.saveExtractedPdfQuestions(
                    exam = exam,
                    sourceName = fileName,
                    extractedQuestions = extractedAll,
                    existingQuestions = existing
                ).onSuccess { msg ->
                    _feedbackMessage.value = msg
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Failed to save extracted PDF questions."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "PDF paper import failed", e)
                _feedbackMessage.value = e.localizedMessage ?: "Failed to extract questions from PDF."
            } finally {
                _pdfImportProgress.value = null
                _adminBusy.value = false
            }
        }
    }

    fun adminApproveAllPending() {
        if (!_isAdmin.value || _adminBusy.value) return
        val pendingIds = (adminAllQuestionsState.value as? UiState.Success)?.data
            .orEmpty()
            .filter { it.verificationStatus == "pending_review" }
            .map { it.id }
        if (pendingIds.isEmpty()) return
        viewModelScope.launch {
            _adminBusy.value = true
            repository.approveAllPendingQuestions(pendingIds)
                .onSuccess { count -> _feedbackMessage.value = "Approved & published $count verified PYQ(s)!" }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Bulk approval failed." }
            _adminBusy.value = false
        }
    }

    fun adminSetVerificationStatus(questionId: String, status: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repository.updateQuestionVerificationStatus(questionId, status)
                .onSuccess { _feedbackMessage.value = "Question marked as $status." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Verification update failed." }
        }
    }

    fun adminUpdateQuestionType(questionId: String, newType: String) {
        if (!_isAdmin.value) return
        val label = if (newType == "NUMERICAL") "NAT" else newType
        viewModelScope.launch {
            repository.updateQuestionType(questionId, newType)
                .onSuccess { _feedbackMessage.value = "Question type updated to $label." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not update question type." }
        }
    }

    fun adminResolveReport(reportId: String) {
        if (!_isAdmin.value) return
        viewModelScope.launch {
            repository.resolveQuestionReport(reportId, "resolved")
                .onSuccess { _feedbackMessage.value = "Report marked as resolved." }
                .onFailure { _feedbackMessage.value = it.localizedMessage ?: "Could not resolve report." }
        }
    }

    // --- HELPERS ---

    fun isAnswerCorrect(question: Question, userAnswer: String): Boolean {
        val expected = question.officialAnswer.trim().uppercase()
        val actual = userAnswer.trim().uppercase()
        if (actual.isBlank()) return false
        return when (question.questionType.trim().uppercase()) {
            "MSQ" -> {
                val sep = Regex("[,;/\\s]+")
                val expSet = expected.split(sep).map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                val actSet = actual.split(sep).map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                expSet.isNotEmpty() && expSet == actSet
            }
            "NUMERICAL", "NAT" -> {
                val actNum = actual.toDoubleOrNull()
                val rangeMatch = Regex("^(-?\\d+(?:\\.\\d+)?)\\s*(?:TO|-)\\s*(-?\\d+(?:\\.\\d+)?)$")
                    .matchEntire(expected)
                if (rangeMatch != null && actNum != null) {
                    val low = rangeMatch.groupValues[1].toDoubleOrNull()
                    val high = rangeMatch.groupValues[2].toDoubleOrNull()
                    if (low != null && high != null) {
                        val minV = minOf(low, high)
                        val maxV = maxOf(low, high)
                        return actNum in minV..maxV
                    }
                }
                val expNum = expected.toDoubleOrNull()
                if (expNum != null && actNum != null) kotlin.math.abs(expNum - actNum) <= 0.05
                else expected == actual
            }
            else -> expected == actual || actual.startsWith("$expected)")
        }
    }

    private fun incrementAiUsageForCurrentMode(profile: UserProfile?) {
        if (isGuestMode) {
            val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            val nextCount = if (profile?.lastAiResetDate == today) (profile.aiCallsToday + 1) else 1
            guestProfileFlow.value = guestProfileFlow.value?.copy(
                aiCallsToday = nextCount,
                lastAiResetDate = today
            )
        } else {
            viewModelScope.launch { repository.incrementAiUsage(profile) }
        }
    }

    private fun canConsumeAiCall(profile: UserProfile?): Boolean {
        if (_isAdmin.value) return true
        val limit = if (profile?.planTier == "premium") PyqRepository.PREMIUM_DAILY_AI_LIMIT else PyqRepository.FREE_DAILY_AI_LIMIT
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val used = if (profile?.lastAiResetDate == today) profile.aiCallsToday else 0
        return used < limit
    }

    private fun unwrapFirestoreError(error: Throwable, fallback: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, fallback, root)
        return UiState.Error(root.localizedMessage ?: fallback)
    }

    override fun onCleared() {
        super.onCleared()
        practiceTimerJob?.cancel()
    }
}
