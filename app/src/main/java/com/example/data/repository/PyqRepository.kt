package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.matching.PyqMatcher
import com.example.data.model.AdminImport
import com.example.data.model.Attempt
import com.example.data.model.Bookmark
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.Exam
import com.example.data.model.ExamCatalogHelper
import com.example.data.model.ExamPaper
import com.example.data.model.Question
import com.example.data.model.QuestionReport
import com.example.data.model.StudyNote
import com.example.data.model.UserProfile
import com.example.data.seed.VerifiedCatalogSeed
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PyqRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        private const val BOOTSTRAPPED_ADMIN_EMAIL = "hatkeboyzktr012@gmail.com"
        const val FREE_DAILY_AI_LIMIT = 15
        const val PREMIUM_DAILY_AI_LIMIT = 200
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    suspend fun checkIsAdmin(uid: String): Boolean {
        val currentUser = auth.currentUser
        if (currentUser != null &&
            currentUser.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) &&
            currentUser.isEmailVerified
        ) {
            return true
        }
        return try {
            val doc = db.collection("admins").document(uid).get().await()
            doc.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    // --- USER PROFILE & ONBOARDING ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error -> logFlowError(error, OperationType.GET, path, userId); throw error }
        )
    }

    suspend fun ensureUserProfileExists(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val user = auth.currentUser!!
            val pendingName = com.example.data.firebase.PendingAuthProfile.fullName
                ?.trim()
                ?.takeIf { it.isNotBlank() }
            val resolvedName = (
                pendingName
                    ?: user.displayName?.takeIf { it.isNotBlank() }
                    ?: user.phoneNumber?.takeIf { it.isNotBlank() }
                    ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: "Student"
                ).take(120)

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to resolvedName,
                    "email" to (user.email ?: "").take(200),
                    "avatarUrl" to user.photoUrl?.toString()?.take(600),
                    "selectedExamIds" to emptyList<String>(),
                    "onboardingCompleted" to false,
                    "planTier" to "free",
                    "aiCallsToday" to 0,
                    "lastAiResetDate" to todayDateKey(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
                com.example.data.firebase.PendingAuthProfile.fullName = null
            } else if (pendingName != null && (snap.getString("fullName").isNullOrBlank() || snap.getString("fullName") == "Student")) {
                docRef.update(
                    mapOf(
                        "fullName" to pendingName.take(120),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                com.example.data.firebase.PendingAuthProfile.fullName = null
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveExamSelection(
        primaryExamId: String?,
        primarySubBranch: String?,
        selectedExamIds: List<String>,
        targetExamDate: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val cleanExamId = primaryExamId?.trim()?.takeIf { it.isNotEmpty() }?.take(128)
            val cleanList = if (cleanExamId != null) {
                (selectedExamIds + cleanExamId).filter { it.isNotBlank() }.distinct().take(15)
            } else {
                emptyList()
            }
            val cleanBranch = if (cleanExamId != null) {
                primarySubBranch?.trim()?.takeIf { it.isNotEmpty() }?.take(80)
            } else null
            val updates = mutableMapOf<String, Any>(
                "primaryExamId" to (cleanExamId ?: FieldValue.delete()),
                "primarySubBranch" to (cleanBranch ?: FieldValue.delete()),
                "selectedExamIds" to cleanList,
                "onboardingCompleted" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!targetExamDate.isNullOrBlank()) {
                updates["targetExamDate"] = targetExamDate.take(40)
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementAiUsage(profile: UserProfile?): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val today = todayDateKey()
            val newCount = if (profile?.lastAiResetDate == today) {
                (profile.aiCallsToday + 1).coerceAtMost(1000)
            } else {
                1
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "aiCallsToday" to newCount,
                    "lastAiResetDate" to today,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- EXAMS, PAPERS & QUESTIONS (Rule-Aligned Queries) ---

    fun observeActiveExams(userId: String): Flow<List<Exam>> = flow {
        val path = "exams"
        emitAll(
            db.collection(path)
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Exam::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayOrder }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    fun observeVerifiedPapers(userId: String): Flow<List<ExamPaper>> = flow {
        val path = "exam_papers"
        emitAll(
            db.collection(path)
                .whereEqualTo("verificationStatus", "verified")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ExamPaper::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.year }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    fun observeVerifiedQuestions(userId: String): Flow<List<Question>> = flow {
        val path = "questions"
        emitAll(
            db.collection(path)
                .whereEqualTo("verificationStatus", "verified")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Question::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<Question> { it.year }.thenBy { it.questionNumber })
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    fun observeAllQuestionsForAdmin(userId: String): Flow<List<Question>> = flow {
        val path = "questions"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Question::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    fun observeAdminImports(userId: String): Flow<List<AdminImport>> = flow {
        val path = "admin_imports"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminImport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    fun observeReportsForAdmin(userId: String): Flow<List<QuestionReport>> = flow {
        val path = "question_reports"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(QuestionReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    // --- PRIVATE USER COLLECTIONS: ATTEMPTS, BOOKMARKS, NOTES, CHATS ---

    fun observeAttempts(userId: String): Flow<List<Attempt>> = flow {
        val path = "users/$userId/attempts"
        emitAll(
            db.collection("users").document(userId).collection("attempts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Attempt::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.attemptedAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    suspend fun recordAttempt(
        question: Question,
        selectedAnswer: String,
        isCorrect: Boolean,
        timeTakenSeconds: Int,
        practiceMode: String,
        sessionId: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("attempts").document()
        return try {
            val payload = mapOf(
                "questionId" to question.id.take(128),
                "examId" to question.examId.take(128),
                "examShortName" to question.examShortName.take(30),
                "subjectName" to question.subjectName.take(100),
                "topicName" to question.topicName.take(120),
                "selectedAnswer" to selectedAnswer.take(500),
                "correct" to isCorrect,
                "timeTakenSeconds" to timeTakenSeconds.coerceIn(0, 7200),
                "practiceMode" to practiceMode,
                "sessionId" to sessionId?.take(128),
                "attemptedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeBookmarks(userId: String): Flow<List<Bookmark>> = flow {
        val path = "users/$userId/bookmarks"
        emitAll(
            db.collection("users").document(userId).collection("bookmarks")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Bookmark::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    suspend fun toggleBookmark(question: Question, currentlyBookmarked: Boolean, folderTag: String = "High Yield"): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("bookmarks").document(question.id)
        return try {
            if (currentlyBookmarked) {
                docRef.delete().await()
            } else {
                val payload = mapOf(
                    "questionId" to question.id.take(128),
                    "examId" to question.examId.take(128),
                    "examShortName" to question.examShortName.take(30),
                    "subjectName" to question.subjectName.take(100),
                    "topicName" to question.topicName.take(120),
                    "year" to question.year.coerceIn(1950, 2035),
                    "questionSnippet" to question.questionText.take(380),
                    "folderTag" to folderTag.ifBlank { "General" }.take(60),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeNotes(userId: String): Flow<List<StudyNote>> = flow {
        val path = "users/$userId/notes"
        emitAll(
            db.collection("users").document(userId).collection("notes")
                .snapshots()
                .map { snap ->
                    snap.toObjects(StudyNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    suspend fun saveNote(
        noteId: String?,
        title: String,
        noteText: String,
        question: Question? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val trimmedTitle = title.trim().take(160)
        val trimmedBody = noteText.trim().take(5000)
        if (trimmedTitle.isBlank() || trimmedBody.isBlank()) {
            return Result.failure(IllegalArgumentException("Note title and content cannot be empty."))
        }
        val notesCol = db.collection("users").document(uid).collection("notes")
        return try {
            if (noteId.isNullOrBlank()) {
                val docRef = notesCol.document()
                val payload = mapOf(
                    "questionId" to question?.id?.take(128),
                    "examShortName" to question?.examShortName?.take(30),
                    "topicName" to question?.topicName?.take(120),
                    "title" to trimmedTitle,
                    "noteText" to trimmedBody,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(payload).await()
            } else {
                notesCol.document(noteId).update(
                    mapOf(
                        "title" to trimmedTitle,
                        "noteText" to trimmedBody,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/notes")
            Result.failure(e)
        }
    }

    suspend fun deleteNote(noteId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("notes").document(noteId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- PERSISTENT AI CHAT SESSIONS ---

    fun observeChatSessions(userId: String): Flow<List<ChatSession>> = flow {
        val path = "users/$userId/chat_sessions"
        emitAll(
            db.collection("users").document(userId).collection("chat_sessions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    fun observeChatMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$userId/chat_sessions/$sessionId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("chat_sessions").document(sessionId)
                .collection("messages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, userId); throw error }
        )
    }

    suspend fun createChatSession(
        title: String,
        question: Question? = null,
        snapshotText: String? = null
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("users").document(uid).collection("chat_sessions").document()
        return try {
            val payload = mapOf(
                "questionId" to question?.id?.take(128),
                "examShortName" to question?.examShortName?.take(30),
                "title" to title.trim().ifBlank { "PYQ Discussion" }.take(160),
                "questionSnapshot" to (question?.questionText ?: snapshotText)?.take(4000),
                "lastMessagePreview" to "Session started",
                "messageCount" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun appendChatMessage(
        sessionId: String,
        role: String,
        content: String,
        hasImage: Boolean = false
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val sessionRef = db.collection("users").document(uid).collection("chat_sessions").document(sessionId)
        val msgRef = sessionRef.collection("messages").document()
        return try {
            val msgPayload = mapOf(
                "role" to role,
                "content" to content.take(12000),
                "hasImage" to hasImage,
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()
            sessionRef.update(
                mapOf(
                    "lastMessagePreview" to content.replace("\n", " ").take(200),
                    "messageCount" to FieldValue.increment(1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(msgRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteChatMessage(sessionId: String, messageId: String): Result<Unit> {
        if (sessionId.isBlank() || messageId.isBlank()) return Result.success(Unit)
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val sessionRef = db.collection("users").document(uid).collection("chat_sessions").document(sessionId)
        val msgRef = sessionRef.collection("messages").document(messageId)
        return try {
            msgRef.delete().await()
            val snap = sessionRef.get().await()
            val currentCount = snap.getLong("messageCount") ?: 0L
            if (currentCount > 0L) {
                sessionRef.update(
                    mapOf(
                        "messageCount" to (currentCount - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, msgRef.path)
            Result.failure(e)
        }
    }

    // --- QUESTION REPORTING ---

    suspend fun submitQuestionReport(question: Question, reason: String, details: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("question_reports").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "questionId" to question.id.take(128),
                "examShortName" to question.examShortName.take(30),
                "reason" to reason.trim().take(120),
                "details" to details.trim().take(1000),
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- ADMIN OPERATIONS (RBAC Enforced in Firestore Rules) ---

    suspend fun seedVerifiedCatalogIfAdmin(): Result<String> {
        val uid = requireUserId()
        return try {
            val exams = VerifiedCatalogSeed.buildExams()
            val papers = VerifiedCatalogSeed.buildExamPapers()
            val questions = VerifiedCatalogSeed.buildQuestions()

            val batch = db.batch()
            exams.forEach { exam ->
                val ref = db.collection("exams").document(exam.id)
                batch.set(
                    ref,
                    mapOf(
                        "name" to exam.name,
                        "shortName" to exam.shortName,
                        "category" to exam.category,
                        "description" to exam.description,
                        "active" to exam.active,
                        "subjects" to exam.subjects,
                        "subBranches" to exam.subBranches,
                        "branchSubjects" to exam.branchSubjects,
                        "language" to exam.language.takeIf { it in listOf("English", "Hindi", "Bilingual") }.orEmpty().ifBlank { "English" },
                        "yearsAvailable" to exam.yearsAvailable,
                        "verifiedPaperCount" to exam.verifiedPaperCount,
                        "verifiedQuestionCount" to exam.verifiedQuestionCount,
                        "displayOrder" to exam.displayOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            papers.forEach { paper ->
                val ref = db.collection("exam_papers").document(paper.id)
                batch.set(
                    ref,
                    mapOf(
                        "examId" to paper.examId,
                        "examShortName" to paper.examShortName,
                        "year" to paper.year,
                        "shift" to paper.shift,
                        "paperCode" to paper.paperCode,
                        "sourceName" to paper.sourceName,
                        "licenceInfo" to paper.licenceInfo,
                        "questionCount" to paper.questionCount,
                        "verificationStatus" to paper.verificationStatus,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            questions.forEach { q ->
                val ref = db.collection("questions").document(q.id)
                batch.set(ref, questionToCreateMap(q))
            }
            val importRef = db.collection("admin_imports").document()
            batch.set(
                importRef,
                mapOf(
                    "adminUid" to uid,
                    "sourceName" to "Verified Official Multi-Exam Starter Archive",
                    "format" to "SEED",
                    "examId" to "multi_exam",
                    "totalRecords" to questions.size,
                    "importedCount" to questions.size,
                    "duplicateSkippedCount" to 0,
                    "status" to "completed",
                    "notes" to "Initialized 15 exam categories, ${papers.size} verified papers, and ${questions.size} verified PYQs.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success("Initialized ${exams.size} exams, ${papers.size} papers & ${questions.size} verified PYQs.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "exams/questions")
            Result.failure(e)
        }
    }

    suspend fun createQuestionForReview(question: Question): Result<String> {
        val uid = requireUserId()
        val docRef = db.collection("questions").document()
        return try {
            // Never automatically publish unverified extracted/manual questions without review
            val staged = question.copy(
                normalizedText = PyqMatcher.normalizeText(question.questionText),
                verificationStatus = "pending_review"
            )
            docRef.set(questionToCreateMap(staged)).await()

            val importRef = db.collection("admin_imports").document()
            importRef.set(
                mapOf(
                    "adminUid" to uid,
                    "sourceName" to staged.sourceReference.ifBlank { "Manual Admin Entry" }.take(200),
                    "format" to "MANUAL",
                    "examId" to staged.examId.take(128),
                    "totalRecords" to 1,
                    "importedCount" to 1,
                    "duplicateSkippedCount" to 0,
                    "status" to "pending_review",
                    "notes" to "Staged in verification queue (${staged.examShortName} ${staged.year}).",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createOrUpdateExam(
        examIdInput: String?,
        name: String,
        shortName: String,
        category: String,
        description: String,
        subjects: List<String>,
        subBranches: List<String>,
        language: String,
        displayOrder: Int = 20
    ): Result<String> {
        requireUserId()
        val cleanName = name.trim().take(120)
        val cleanShort = shortName.trim().take(30)
        if (cleanName.isBlank() || cleanShort.isBlank()) {
            return Result.failure(IllegalArgumentException("Exam name and short name are required."))
        }
        val cleanLang = if (language in listOf("English", "Hindi", "Bilingual")) language else "English"
        val cleanSubjects = ExamCatalogHelper.deduplicateSubjects(subjects).take(40)
        val cleanBranches = subBranches.map { ExamCatalogHelper.cleanLabel(it) }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(25)
        val docId = examIdInput?.trim()?.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]{1,128}$")) }
            ?: ("exam_" + cleanShort.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "custom" } + "_" + (System.currentTimeMillis() % 100000))

        val ref = db.collection("exams").document(docId)
        return try {
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "name" to cleanName,
                        "shortName" to cleanShort,
                        "category" to category.trim().ifBlank { "Competitive Exam" }.take(60),
                        "description" to description.trim().take(500),
                        "subjects" to cleanSubjects,
                        "subBranches" to cleanBranches,
                        "language" to cleanLang,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success("Updated exam '$cleanShort'.")
            } else {
                ref.set(
                    mapOf(
                        "name" to cleanName,
                        "shortName" to cleanShort,
                        "category" to category.trim().ifBlank { "Competitive Exam" }.take(60),
                        "description" to description.trim().take(500),
                        "active" to true,
                        "subjects" to cleanSubjects,
                        "subBranches" to cleanBranches,
                        "language" to cleanLang,
                        "yearsAvailable" to emptyList<Int>(),
                        "verifiedPaperCount" to 0,
                        "verifiedQuestionCount" to 0,
                        "displayOrder" to displayOrder.coerceIn(0, 100),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success("Added exam '$cleanShort' ($cleanLang).")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateExamSubBranches(examId: String, subBranches: List<String>): Result<String> {
        requireUserId()
        val cleanBranches = subBranches.map { ExamCatalogHelper.cleanLabel(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .take(25)
        val ref = db.collection("exams").document(examId)
        return try {
            ref.update(
                mapOf(
                    "subBranches" to cleanBranches,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(
                if (cleanBranches.isEmpty()) "Removed all sub-branches (exam opens directly)."
                else "Updated sub-branches (${cleanBranches.joinToString(", ")})."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateExamSubjects(
        exam: Exam,
        branch: String?,
        subjects: List<String>
    ): Result<String> {
        requireUserId()
        val cleanSubjects = ExamCatalogHelper.deduplicateSubjects(subjects).take(40)
        val cleanBranch = branch?.trim()?.takeIf { it.isNotEmpty() }
        val ref = db.collection("exams").document(exam.id)
        return try {
            if (cleanBranch == null) {
                ref.update(
                    mapOf(
                        "subjects" to cleanSubjects,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success("Updated ${exam.shortName} subjects (${cleanSubjects.size}).")
            } else {
                val updatedMap = exam.branchSubjects.toMutableMap()
                updatedMap[cleanBranch] = cleanSubjects
                ref.update(
                    mapOf(
                        "branchSubjects" to updatedMap,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success("Updated ${exam.shortName} ($cleanBranch) subjects (${cleanSubjects.size}).")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateExamSubjectChapters(
        exam: Exam,
        subjectName: String,
        chapters: List<String>
    ): Result<String> {
        requireUserId()
        val cleanSubject = ExamCatalogHelper.cleanLabel(subjectName)
        if (cleanSubject.isBlank()) {
            return Result.failure(IllegalArgumentException("Select a valid subject first."))
        }
        val cleanChapters = ExamCatalogHelper.deduplicateChapters(chapters).take(80)
        val mapKey = ExamCatalogHelper.sanitizeFirestoreMapKey(cleanSubject)
        val ref = db.collection("exams").document(exam.id)
        return try {
            val updatedMap = exam.subjectChapters
                .filterKeys { !ExamCatalogHelper.subjectsMatch(it, cleanSubject) }
                .toMutableMap()
            if (cleanChapters.isNotEmpty()) {
                updatedMap[mapKey] = cleanChapters
            }
            ref.update(
                mapOf(
                    "subjectChapters" to updatedMap,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success("Updated chapters for $cleanSubject (${cleanChapters.size}).")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    /**
     * Non-destructively ensures newly added canonical exams (Class 11 & Class 9 Entrance)
     * and GATE branch-specific subjects exist in Firestore without overwriting admin customizations.
     */
    suspend fun syncMissingCanonicalExamsIfAdmin(existingExams: List<Exam>): Result<Unit> {
        if (auth.currentUser?.uid == null) return Result.success(Unit)
        return try {
            val seedExams = VerifiedCatalogSeed.buildExams()
            val existingById = existingExams.associateBy { it.id }
            val batch = db.batch()
            var ops = 0

            listOf("class_11_entrance", "class_9_entrance").forEach { reqId ->
                if (reqId !in existingById) {
                    val exam = seedExams.firstOrNull { it.id == reqId } ?: return@forEach
                    val ref = db.collection("exams").document(exam.id)
                    batch.set(
                        ref,
                        mapOf(
                            "name" to exam.name,
                            "shortName" to exam.shortName,
                            "category" to exam.category,
                            "description" to exam.description,
                            "active" to exam.active,
                            "subjects" to exam.subjects,
                            "subBranches" to exam.subBranches,
                            "branchSubjects" to exam.branchSubjects,
                            "language" to exam.language,
                            "yearsAvailable" to exam.yearsAvailable,
                            "verifiedPaperCount" to exam.verifiedPaperCount,
                            "verifiedQuestionCount" to exam.verifiedQuestionCount,
                            "displayOrder" to exam.displayOrder,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    ops++
                }
            }

            val existingGate = existingById["gate_cse"]
            if (existingGate != null) {
                val needsBranches = existingGate.branchSubjects.isEmpty() || existingGate.subBranches.none { it.equals("EEE", ignoreCase = true) }
                val needsBeuInSubjects = existingGate.subjects.none { ExamCatalogHelper.subjectsMatch(it, "BEU") }
                val needsBeuInBranches = ExamCatalogHelper.defaultGateBranchSubjects.keys.any { branchKey ->
                    val existingList = existingGate.branchSubjects[branchKey]
                    existingList == null || existingList.none { ExamCatalogHelper.subjectsMatch(it, "BEU") }
                }
                if (needsBranches || needsBeuInSubjects || needsBeuInBranches) {
                    val mergedBranches = (existingGate.subBranches + listOf("CSE", "ECE", "EEE", "EE", "ME", "CE", "DA")).distinct().take(25)
                    val mergedSubjects = ExamCatalogHelper.deduplicateSubjects(existingGate.subjects + listOf("BEU"))
                    val mergedMap = (ExamCatalogHelper.defaultGateBranchSubjects.keys + existingGate.branchSubjects.keys).associateWith { key ->
                        val cur = existingGate.branchSubjects[key]
                        val def = ExamCatalogHelper.defaultGateBranchSubjects[key].orEmpty()
                        if (cur.isNullOrEmpty()) def else ExamCatalogHelper.deduplicateSubjects(cur + if (key in ExamCatalogHelper.defaultGateBranchSubjects) listOf("BEU") else emptyList())
                    }
                    batch.update(
                        db.collection("exams").document("gate_cse"),
                        mapOf(
                            "subjects" to mergedSubjects,
                            "subBranches" to mergedBranches,
                            "branchSubjects" to mergedMap,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    ops++
                }
            }

            if (ops > 0) {
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    suspend fun deleteExam(examId: String): Result<String> {
        requireUserId()
        val ref = db.collection("exams").document(examId)
        return try {
            ref.delete().await()
            Result.success("Exam removed from catalog.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun bulkImportNormalTextQuestions(
        exam: Exam,
        subBranch: String?,
        defaultYear: Int,
        defaultSubject: String,
        defaultTopic: String,
        rawText: String,
        sourceName: String,
        existingQuestions: List<Question>,
        questionTypeOverride: String? = null
    ): Result<String> {
        val uid = requireUserId()
        val parsed = parseNormalTextQuestions(
            rawText = rawText,
            exam = exam,
            subBranch = subBranch,
            defaultYear = defaultYear,
            defaultSubject = defaultSubject,
            defaultTopic = defaultTopic,
            sourceName = sourceName,
            questionTypeOverride = questionTypeOverride
        )
        if (parsed.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("No valid questions found. Format each block with Q:, options A) B) C) D), and Ans:.")
            )
        }
        return try {
            val seen = existingQuestions.map { it.normalizedText }.toMutableSet()
            val toWrite = mutableListOf<Question>()
            var duplicates = 0
            parsed.forEach { q ->
                val norm = PyqMatcher.normalizeText(q.questionText)
                if (norm in seen) {
                    duplicates++
                } else {
                    seen.add(norm)
                    toWrite.add(q.copy(normalizedText = norm, verificationStatus = "pending_review"))
                }
            }
            toWrite.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { q ->
                    batch.set(db.collection("questions").document(), questionToCreateMap(q))
                }
                batch.commit().await()
            }
            db.collection("admin_imports").document().set(
                mapOf(
                    "adminUid" to uid,
                    "sourceName" to sourceName.ifBlank { "Normal Text Paste" }.take(200),
                    "format" to "TEXT",
                    "examId" to exam.id,
                    "totalRecords" to parsed.size,
                    "importedCount" to toWrite.size,
                    "duplicateSkippedCount" to duplicates,
                    "status" to "pending_review",
                    "notes" to "Normal text import staged ${toWrite.size} question(s) in Review Queue ($duplicates skipped).",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success("Staged ${toWrite.size} question(s) from normal text ($duplicates duplicate(s) skipped).")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "questions")
            Result.failure(e)
        }
    }

    private fun normalizeQuestionType(
        rawType: String?,
        options: List<String>,
        officialAnswer: String
    ): String {
        val clean = rawType?.trim()?.uppercase(Locale.US).orEmpty()
        return when (clean) {
            "MCQ", "SINGLE", "SINGLE_CHOICE", "SINGLE CHOICE" -> "MCQ"
            "MSQ", "MULTI", "MULTIPLE", "MULTI_SELECT", "MULTIPLE CHOICE" -> "MSQ"
            "NAT", "NUMERICAL", "NUMERIC", "INTEGER", "NUM", "NUMERICAL ANSWER TYPE" -> "NUMERICAL"
            "TEXT", "SUBJECTIVE", "DESCRIPTIVE", "SHORT_ANSWER", "SHORT ANSWER" -> "TEXT"
            else -> when {
                options.isEmpty() -> "NUMERICAL"
                Regex("^[A-F](\\s*[,;/]\\s*[A-F])+$", RegexOption.IGNORE_CASE).matches(officialAnswer.trim()) -> "MSQ"
                else -> "MCQ"
            }
        }
    }

    private fun parseNormalTextQuestions(
        rawText: String,
        exam: Exam,
        subBranch: String?,
        defaultYear: Int,
        defaultSubject: String,
        defaultTopic: String,
        sourceName: String,
        questionTypeOverride: String? = null
    ): List<Question> {
        val cleaned = rawText.replace("\r\n", "\n").trim()
        if (cleaned.isBlank()) return emptyList()

        // Split into blocks by blank lines or leading Q1./Q:/प्रश्न markers
        val lines = cleaned.lines()
        val blocks = mutableListOf<MutableList<String>>()
        val qStartRegex = Regex("^(?:Q\\.?\\s*\\d*[:.)]|\\d+[:.)]|प्रश्न\\s*\\d*[:.)])\\s*", RegexOption.IGNORE_CASE)

        var current = mutableListOf<String>()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                if (current.isNotEmpty()) {
                    blocks.add(current)
                    current = mutableListOf()
                }
            } else if (qStartRegex.containsMatchIn(line) && current.isNotEmpty()) {
                blocks.add(current)
                current = mutableListOf(line)
            } else {
                current.add(line)
            }
        }
        if (current.isNotEmpty()) blocks.add(current)

        val optionRegex = Regex("^\\(?([A-Da-d])\\)?[.):\\-]\\s*(.+)$")
        val ansRegex = Regex("^(?:Ans|Answer|Key|उत्तर)\\s*[:\\-]\\s*(.+)$", RegexOption.IGNORE_CASE)
        val expRegex = Regex("^(?:Exp|Explanation|Solution|Sol|व्याख्या)\\s*[:\\-]\\s*(.+)$", RegexOption.IGNORE_CASE)
        val subjRegex = Regex("^(?:Subject|विषय)\\s*[:\\-]\\s*(.+)$", RegexOption.IGNORE_CASE)
        val topicRegex = Regex("^(?:Topic|Chapter|अध्याय)\\s*[:\\-]\\s*(.+)$", RegexOption.IGNORE_CASE)
        val yearRegex = Regex("^(?:Year|वर्ष)\\s*[:\\-]\\s*(\\d{4})$", RegexOption.IGNORE_CASE)
        val typeRegex = Regex("^(?:Type|QuestionType|प्रकार)\\s*[:\\-]\\s*(.+)$", RegexOption.IGNORE_CASE)

        val normalizedOverride = questionTypeOverride?.trim()?.uppercase(Locale.US)
            ?.takeIf { it.isNotEmpty() && it != "AUTO" }

        val result = mutableListOf<Question>()
        blocks.forEachIndexed { idx, blockLines ->
            val stemParts = mutableListOf<String>()
            val options = mutableListOf<String>()
            var ans = "A"
            var exp = ""
            var subj = defaultSubject.ifBlank { exam.subjects.firstOrNull() ?: "General" }
            var topic = defaultTopic.ifBlank { "General" }
            var year = defaultYear.coerceIn(1950, 2035)
            var inlineType: String? = null

            blockLines.forEach { line ->
                val optMatch = optionRegex.matchEntire(line)
                val ansMatch = ansRegex.matchEntire(line)
                val expMatch = expRegex.matchEntire(line)
                val subjMatch = subjRegex.matchEntire(line)
                val topicMatch = topicRegex.matchEntire(line)
                val yearMatch = yearRegex.matchEntire(line)
                val typeMatch = typeRegex.matchEntire(line)

                when {
                    ansMatch != null -> ans = ansMatch.groupValues[1].trim().take(500)
                    expMatch != null -> exp = expMatch.groupValues[1].trim().take(5000)
                    subjMatch != null -> subj = subjMatch.groupValues[1].trim().take(100)
                    topicMatch != null -> topic = topicMatch.groupValues[1].trim().take(120)
                    yearMatch != null -> year = yearMatch.groupValues[1].toIntOrNull()?.coerceIn(1950, 2035) ?: year
                    typeMatch != null -> inlineType = typeMatch.groupValues[1].trim()
                    optMatch != null -> {
                        val letter = optMatch.groupValues[1].uppercase(Locale.US)
                        val body = optMatch.groupValues[2].trim()
                        options.add("$letter) $body")
                    }
                    else -> {
                        val stripped = line.replace(qStartRegex, "").trim()
                        if (stripped.isNotEmpty()) stemParts.add(stripped)
                    }
                }
            }
            val stem = stemParts.joinToString(" ").trim()
            if (stem.length >= 5) {
                val cleanBranch = subBranch?.trim()?.takeIf { it.isNotEmpty() }
                val knownSubjects = ExamCatalogHelper.resolvedSubjects(exam, cleanBranch)
                val canonicalSubj = ExamCatalogHelper.resolveCanonicalSubjectName(subj, knownSubjects).take(100)
                val cleanTopic = ExamCatalogHelper.cleanLabel(topic).ifBlank { "General" }.take(120)
                val resolvedType = normalizeQuestionType(normalizedOverride ?: inlineType, options, ans)
                result.add(
                    Question(
                        examId = exam.id,
                        examShortName = exam.shortName,
                        paperId = "${exam.id}_${year}_text",
                        year = year,
                        shift = "Normal Text Import",
                        subBranch = cleanBranch,
                        subjectName = canonicalSubj,
                        topicName = cleanTopic,
                        questionNumber = idx + 1,
                        questionText = stem.take(4000),
                        normalizedText = PyqMatcher.normalizeText(stem).take(4000),
                        questionType = resolvedType,
                        difficulty = "Medium",
                        options = options.take(6),
                        officialAnswer = ans.ifBlank { "A" },
                        verifiedSolution = exp,
                        conceptTags = listOf(topic),
                        importantFormulas = emptyList(),
                        verificationStatus = "pending_review",
                        sourceReference = sourceName.ifBlank { "Admin Normal Text Import" }.take(300)
                    )
                )
            }
        }
        return result
    }

    suspend fun bulkImportQuestionsJson(
        exam: Exam,
        subBranch: String?,
        jsonPayload: String,
        sourceName: String,
        existingQuestions: List<Question>,
        questionTypeOverride: String? = null
    ): Result<String> {
        val uid = requireUserId()
        return try {
            val trimmed = jsonPayload.trim()
            val parsedRoot = JSONTokener(trimmed).nextValue()
            val array = when (parsedRoot) {
                is JSONArray -> parsedRoot
                is JSONObject -> parsedRoot.optJSONArray("questions")
                    ?: parsedRoot.optJSONArray("data")
                    ?: parsedRoot.optJSONArray("items")
                    ?: throw IllegalArgumentException("JSON object must contain a \"questions\" array.")
                else -> throw IllegalArgumentException("JSON file must contain an array of questions or a {\"questions\": [...]} object.")
            }

            val normalizedOverride = questionTypeOverride?.trim()?.uppercase(Locale.US)
                ?.takeIf { it.isNotEmpty() && it != "AUTO" }

            val seenFingerprints = existingQuestions.map { it.normalizedText }.toMutableSet()
            val toWrite = mutableListOf<Question>()
            var duplicates = 0

            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val text = obj.optString("questionText", obj.optString("question", "")).trim()
                if (text.length < 6) continue
                val norm = PyqMatcher.normalizeText(text)
                if (norm in seenFingerprints) {
                    duplicates++
                    continue
                }
                seenFingerprints.add(norm)
                val optionsArr = obj.optJSONArray("options")
                val options = if (optionsArr != null) {
                    (0 until optionsArr.length()).mapNotNull { idx ->
                        optionsArr.optString(idx, "").trim().takeIf { it.isNotEmpty() }
                    }.take(6)
                } else emptyList()
                val branchFromJson = obj.optString("subBranch", "").trim().takeIf { it.isNotEmpty() }
                    ?: subBranch?.trim()?.takeIf { it.isNotEmpty() }
                val knownSubjects = ExamCatalogHelper.resolvedSubjects(exam, branchFromJson)
                val rawSubject = obj.optString("subjectName", obj.optString("subject", knownSubjects.firstOrNull() ?: "General"))
                val subjectName = ExamCatalogHelper.resolveCanonicalSubjectName(rawSubject, knownSubjects)
                    .ifBlank { "General" }.take(100)
                val topicName = ExamCatalogHelper.cleanLabel(
                    obj.optString("topicName", obj.optString("topic", "General"))
                ).ifBlank { "General" }.take(120)
                val officialAnswer = extractOfficialAnswer(obj).ifBlank { "A" }.take(500)
                val verifiedSolution = obj.optString(
                    "verifiedSolution",
                    obj.optString("explanation", obj.optString("solution", ""))
                ).trim().take(5000)
                val rawJsonType = obj.optString("questionType", obj.optString("type", ""))
                val resolvedType = normalizeQuestionType(
                    rawType = normalizedOverride ?: rawJsonType,
                    options = options,
                    officialAnswer = officialAnswer
                )
                val finalOptions = if (normalizedOverride == "NUMERICAL" || normalizedOverride == "TEXT") {
                    emptyList()
                } else {
                    options
                }

                toWrite.add(
                    Question(
                        examId = exam.id,
                        examShortName = exam.shortName,
                        paperId = "${exam.id}_${obj.optInt("year", 2024).coerceIn(1950, 2035)}_import",
                        year = obj.optInt("year", 2024).coerceIn(1950, 2035),
                        shift = obj.optString("shift", "JSON File Import").take(80),
                        subBranch = branchFromJson?.take(80),
                        subjectName = subjectName,
                        topicName = topicName,
                        questionNumber = obj.optInt("questionNumber", i + 1).coerceIn(1, 500),
                        questionText = text.take(4000),
                        normalizedText = norm.take(4000),
                        questionType = resolvedType,
                        difficulty = obj.optString("difficulty", "Medium")
                            .takeIf { it in listOf("Easy", "Medium", "Hard") } ?: "Medium",
                        options = finalOptions,
                        officialAnswer = officialAnswer,
                        verifiedSolution = verifiedSolution,
                        conceptTags = listOf(topicName.take(60)),
                        importantFormulas = emptyList(),
                        verificationStatus = "pending_review",
                        sourceReference = sourceName.ifBlank { "Admin JSON File Import" }.take(300)
                    )
                )
            }

            val typeNote = normalizedOverride?.let {
                val label = if (it == "NUMERICAL") "NAT (Numerical)" else it
                " [Type: $label]"
            }.orEmpty()
            val importAuditMap = mapOf(
                "adminUid" to uid,
                "sourceName" to sourceName.ifBlank { "JSON File Import" }.take(200),
                "format" to "JSON",
                "examId" to exam.id,
                "totalRecords" to array.length(),
                "importedCount" to toWrite.size,
                "duplicateSkippedCount" to duplicates,
                "status" to "pending_review",
                "notes" to "Staged ${toWrite.size} record(s) from JSON file$typeNote; skipped $duplicates duplicate(s).",
                "createdAt" to FieldValue.serverTimestamp()
            )

            if (toWrite.isEmpty()) {
                val batch = db.batch()
                batch.set(db.collection("admin_imports").document(), importAuditMap)
                batch.commit().await()
            } else {
                val chunks = toWrite.chunked(400)
                chunks.forEachIndexed { chunkIdx, chunk ->
                    val batch = db.batch()
                    chunk.forEach { q ->
                        batch.set(db.collection("questions").document(), questionToCreateMap(q))
                    }
                    if (chunkIdx == chunks.lastIndex) {
                        batch.set(db.collection("admin_imports").document(), importAuditMap)
                    }
                    batch.commit().await()
                }
            }
            Result.success("Staged ${toWrite.size} question(s) in Review Queue ($duplicates duplicate(s) skipped).")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "questions")
            Result.failure(e)
        }
    }

    suspend fun saveExtractedPdfQuestions(
        exam: Exam,
        sourceName: String,
        extractedQuestions: List<Question>,
        existingQuestions: List<Question>
    ): Result<String> {
        val uid = requireUserId()
        return try {
            val seenFingerprints = existingQuestions.map { it.normalizedText }.toMutableSet()
            val toWrite = mutableListOf<Question>()
            var duplicates = 0

            extractedQuestions.forEach { q ->
                val norm = q.normalizedText.ifBlank { PyqMatcher.normalizeText(q.questionText) }
                if (q.questionText.length < 10) return@forEach
                if (norm in seenFingerprints) {
                    duplicates++
                } else {
                    seenFingerprints.add(norm)
                    toWrite.add(q.copy(normalizedText = norm, verificationStatus = "pending_review"))
                }
            }

            // Write in Firestore batches <= 400 docs each
            toWrite.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { q ->
                    val ref = db.collection("questions").document()
                    batch.set(ref, questionToCreateMap(q))
                }
                batch.commit().await()
            }

            // Log audit record (format = OCR_REVIEW matches firestore.rules allowlist)
            db.collection("admin_imports").document().set(
                mapOf(
                    "adminUid" to uid,
                    "sourceName" to sourceName.ifBlank { "PYQ PDF Upload" }.take(200),
                    "format" to "OCR_REVIEW",
                    "examId" to exam.id,
                    "totalRecords" to extractedQuestions.size,
                    "importedCount" to toWrite.size,
                    "duplicateSkippedCount" to duplicates,
                    "status" to "pending_review",
                    "notes" to "AI PDF extraction staged ${toWrite.size} question(s) in Review Queue ($duplicates duplicate(s) skipped).",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success("Extracted & staged ${toWrite.size} question(s) in Review Queue ($duplicates duplicate(s) skipped).")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "questions")
            Result.failure(e)
        }
    }

    suspend fun approveAllPendingQuestions(pendingQuestionIds: List<String>): Result<Int> {
        if (pendingQuestionIds.isEmpty()) return Result.success(0)
        return try {
            pendingQuestionIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { qId ->
                    val ref = db.collection("questions").document(qId)
                    batch.update(
                        ref,
                        mapOf(
                            "verificationStatus" to "verified",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(pendingQuestionIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "questions")
            Result.failure(e)
        }
    }

    private fun extractOfficialAnswer(obj: JSONObject): String {
        val rawVal = when {
            obj.has("officialAnswer") && !obj.isNull("officialAnswer") -> obj.opt("officialAnswer")
            obj.has("answer") && !obj.isNull("answer") -> obj.opt("answer")
            obj.has("correctAnswer") && !obj.isNull("correctAnswer") -> obj.opt("correctAnswer")
            else -> null
        }
        return when (rawVal) {
            is JSONArray -> (0 until rawVal.length())
                .mapNotNull { idx -> rawVal.optString(idx, "").trim().takeIf { it.isNotEmpty() } }
                .joinToString(", ")
            is JSONObject -> {
                val minVal = rawVal.optString("min", "").trim()
                val maxVal = rawVal.optString("max", "").trim()
                if (minVal.isNotEmpty() && maxVal.isNotEmpty()) "$minVal to $maxVal"
                else rawVal.optString("value", "").trim()
            }
            else -> rawVal?.toString()?.trim().orEmpty()
        }
    }

    suspend fun updateQuestionType(questionId: String, newType: String): Result<Unit> {
        val docRef = db.collection("questions").document(questionId)
        val normalized = when (newType.trim().uppercase(Locale.US)) {
            "NAT", "NUMERICAL" -> "NUMERICAL"
            "MSQ" -> "MSQ"
            "TEXT" -> "TEXT"
            else -> "MCQ"
        }
        return try {
            docRef.update(
                mapOf(
                    "questionType" to normalized,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateQuestionVerificationStatus(questionId: String, newStatus: String): Result<Unit> {
        val docRef = db.collection("questions").document(questionId)
        return try {
            require(newStatus in listOf("verified", "pending_review", "rejected", "draft"))
            docRef.update(
                mapOf(
                    "verificationStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteQuestionsBulk(questionIds: List<String>): Result<Int> {
        requireUserId()
        val uniqueIds = questionIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (uniqueIds.isEmpty()) return Result.success(0)
        return try {
            uniqueIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { qId ->
                    batch.delete(db.collection("questions").document(qId))
                }
                batch.commit().await()
            }
            Result.success(uniqueIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "questions")
            Result.failure(e)
        }
    }

    suspend fun resolveQuestionReport(reportId: String, newStatus: String = "resolved"): Result<Unit> {
        val docRef = db.collection("question_reports").document(reportId)
        return try {
            docRef.update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    private fun questionToCreateMap(q: Question): Map<String, Any> {
        return mapOf(
            "examId" to q.examId.take(128),
            "examShortName" to q.examShortName.take(30),
            "paperId" to q.paperId.take(128),
            "year" to q.year.coerceIn(1950, 2035),
            "shift" to q.shift.take(80),
            "subBranch" to q.subBranch?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
            "subjectName" to q.subjectName.take(100),
            "topicName" to q.topicName.take(120),
            "questionNumber" to q.questionNumber.coerceIn(1, 500),
            "questionText" to q.questionText.take(4000),
            "normalizedText" to q.normalizedText.ifBlank { PyqMatcher.normalizeText(q.questionText) }.take(4000),
            "questionType" to q.questionType,
            "difficulty" to q.difficulty,
            "options" to q.options.take(6),
            "officialAnswer" to q.officialAnswer.take(500),
            "verifiedSolution" to q.verifiedSolution.take(5000),
            "conceptTags" to q.conceptTags.take(15),
            "importantFormulas" to q.importantFormulas.take(15),
            "verificationStatus" to q.verificationStatus,
            "sourceReference" to q.sourceReference.ifBlank { "Verified Archive" }.take(300),
            "imageUrl" to q.imageUrl?.take(600),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
