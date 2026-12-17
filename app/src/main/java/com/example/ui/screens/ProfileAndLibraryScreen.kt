package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.Attempt
import com.example.data.model.Bookmark
import com.example.data.model.Exam
import com.example.data.model.ExamCatalogHelper
import com.example.data.model.Question
import com.example.data.model.StudyNote
import com.example.data.model.UserProfile
import com.example.data.repository.PyqRepository
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatMetricCard
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.LocalPyqColors
import com.example.ui.theme.VerifiedEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfileAndLibraryScreen(
    initialSubTab: Int = 0, // 0 = Profile Menu, 1 = Bookmarks, 2 = Notes, 3 = History, 4 = My Progress
    profile: UserProfile?,
    exams: List<Exam>,
    questions: List<Question>,
    attempts: List<Attempt>,
    bookmarks: List<Bookmark>,
    notes: List<StudyNote>,
    isAdmin: Boolean,
    isDarkTheme: Boolean,
    onSetDarkTheme: (Boolean) -> Unit,
    onChangeExamPreferences: () -> Unit,
    onSelectSubBranch: (examId: String, branch: String) -> Unit,
    onOpenIntelligence: () -> Unit,
    onOpenAdminConsole: () -> Unit,
    onOpenQuestion: (Question, List<Question>) -> Unit,
    onRemoveBookmark: (Question) -> Unit,
    onSaveNote: (noteId: String?, title: String, noteText: String) -> Unit,
    onDeleteNote: (noteId: String) -> Unit,
    onSignOut: () -> Unit
) {
    val pyqColors = LocalPyqColors.current
    val isGuest = profile?.userId == com.example.ui.viewmodel.PyqAppViewModel.GUEST_USER_ID
    var activeView by rememberSaveable(initialSubTab) { mutableIntStateOf(initialSubTab.coerceIn(0, 4)) }
    var bookmarkExamFilter by rememberSaveable { mutableStateOf("All") }
    var noteSearch by rememberSaveable { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<StudyNote?>(null) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showPlanDialog by remember { mutableStateOf(false) }

    if (activeView != 0) {
        BackHandler { activeView = 0 }
    }

    val activeExam = remember(exams, profile?.primaryExamId) {
        if (profile?.primaryExamId.isNullOrBlank()) null
        else exams.firstOrNull { it.id == profile?.primaryExamId }
    }
    val examId = activeExam?.id.orEmpty()
    val examShort = activeExam?.shortName ?: "All Exams"
    val availableBranches = remember(activeExam) { ExamCatalogHelper.resolvedSubBranches(activeExam) }
    val activeSubBranch = profile?.primarySubBranch?.takeIf { b ->
        b.isNotBlank() && availableBranches.any { it.equals(b, ignoreCase = true) }
    }
    val examDisplay = if (!activeSubBranch.isNullOrBlank()) "$examShort • $activeSubBranch" else examShort
    val targetYear = profile?.targetExamDate?.take(4)?.ifBlank { "2027" } ?: "2027"

    var showAllProgressSubjects by rememberSaveable(examId, activeSubBranch) { mutableStateOf(false) }

    val examQuestions = remember(questions, examId, activeSubBranch) {
        questions.filter { q ->
            ExamCatalogHelper.matchesExamAndBranch(q, examId.takeIf { it.isNotBlank() }, activeSubBranch)
        }
    }
    val examAttempts = remember(attempts, examId) {
        if (examId.isBlank()) attempts else attempts.filter { it.examId == examId }
    }
    val solvedIds = remember(examAttempts) { examAttempts.map { it.questionId }.toSet() }

    val totalAttempts = examAttempts.size
    val correctAttempts = examAttempts.count { it.correct }
    val accuracyPercent = if (totalAttempts > 0) (correctAttempts * 100) / totalAttempts else 0

    val resolvedSubjects = remember(activeExam, activeSubBranch) {
        ExamCatalogHelper.resolvedSubjects(activeExam, activeSubBranch)
    }

    val subjectBreakdown = remember(resolvedSubjects, examQuestions, examAttempts, solvedIds) {
        val subjects = (resolvedSubjects + examQuestions.map { it.subjectName })
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        subjects.map { subj ->
            val subjQs = examQuestions.filter { it.subjectName.equals(subj, ignoreCase = true) }
            val subjSolved = subjQs.count { it.id in solvedIds }
            val subjAtts = examAttempts.filter { it.subjectName.equals(subj, ignoreCase = true) }
            val acc = if (subjAtts.isNotEmpty()) (subjAtts.count { it.correct } * 100) / subjAtts.size else null
            ProfileSubjectStat(subj, subjSolved, subjQs.size, acc)
        }
    }

    val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val usedAiToday = if (profile?.lastAiResetDate == todayKey) profile.aiCallsToday else 0
    val dailyLimit = if (profile?.planTier == "premium") PyqRepository.PREMIUM_DAILY_AI_LIMIT else PyqRepository.FREE_DAILY_AI_LIMIT

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            // Top bar matching Panel 8
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (activeView != 0) {
                    IconButton(onClick = { activeView = 0 }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Profile")
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }

                Text(
                    text = when (activeView) {
                        1 -> "Bookmarks"
                        2 -> "My Notes"
                        3 -> "Practice History"
                        4 -> "My $examShort Progress"
                        else -> "Profile"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                if (activeView == 0 && isAdmin) {
                    IconButton(
                        onClick = onOpenAdminConsole,
                        modifier = Modifier.testTag("profile_open_admin_button")
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Admin Console")
                    }
                } else {
                    Spacer(Modifier.size(48.dp))
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (activeView) {
                    // MAIN PROFILE MENU (Exact Panel 8 Layout)
                    0 -> {
                        // User Identity Row
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(onClick = onChangeExamPreferences)
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!profile?.avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = profile?.avatarUrl,
                                        contentDescription = "Profile photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(62.dp)
                                            .clip(CircleShape)
                                            .background(pyqColors.cobaltContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Person,
                                            contentDescription = "Profile avatar",
                                            tint = pyqColors.onCobaltContainer,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile?.fullName?.ifBlank { "PYQora Aspirant" } ?: "PYQora Aspirant",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = if (isGuest) "Guest Mode (Local only) • $examDisplay • $targetYear" else "$examDisplay • $targetYear",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Change Exam",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Graphical Active Exam & Branch Banner Card
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(onClick = onChangeExamPreferences)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(112.dp)
                                ) {
                                    Image(
                                        painter = painterResource(
                                            id = activeExam?.let { ExamCatalogHelper.thumbnailFor(it) }
                                                ?: R.drawable.img_cat_central
                                        ),
                                        contentDescription = "Active exam banner",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(
                                                        Color.Black.copy(alpha = 0.80f),
                                                        Color.Black.copy(alpha = 0.52f),
                                                        Color.Black.copy(alpha = 0.25f)
                                                    )
                                                )
                                            )
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (activeExam != null) {
                                                    ExamCatalogHelper.categoryGroupFor(activeExam).label
                                                } else {
                                                    "All Exams Catalog Mode"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = examDisplay,
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = if (activeExam != null) {
                                                    "${resolvedSubjects.size} subjects • ${examQuestions.size} PYQs"
                                                } else {
                                                    "Tap to choose a primary exam & branch"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.88f)
                                            )
                                        }
                                        Surface(
                                            color = Color.White.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = "Change",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Sub-Branch Selector (Exclusive to Profile — updates subjects across the whole app)
                        if (activeExam != null && availableBranches.isNotEmpty()) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${activeExam.shortName} Sub-Branch",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = activeSubBranch ?: "Select branch",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(availableBranches, key = { it }) { branch ->
                                                val selected = branch.equals(activeSubBranch, ignoreCase = true)
                                                FilterChip(
                                                    selected = selected,
                                                    onClick = {
                                                        if (!selected) {
                                                            onSelectSubBranch(activeExam.id, branch)
                                                        }
                                                    },
                                                    label = {
                                                        Text(
                                                            text = branch,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                        )
                                                    },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                                    ),
                                                    modifier = Modifier.testTag("profile_sub_branch_${branch.lowercase().replace(" ", "_")}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Appearance: Light & Dark Mode Toggle
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Appearance",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (!isDarkTheme) MaterialTheme.colorScheme.primary else pyqColors.subtleSurface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (!isDarkTheme) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onSetDarkTheme(false) }
                                                .testTag("profile_theme_light")
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.LightMode,
                                                    contentDescription = "Light Mode",
                                                    tint = if (!isDarkTheme) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "Light",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (!isDarkTheme) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isDarkTheme) MaterialTheme.colorScheme.primary else pyqColors.subtleSurface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isDarkTheme) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onSetDarkTheme(true) }
                                                .testTag("profile_theme_dark")
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DarkMode,
                                                    contentDescription = "Dark Mode",
                                                    tint = if (isDarkTheme) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "Dark",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isDarkTheme) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Plan / Entitlement Card
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(pyqColors.amberContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.WorkspacePremium,
                                                contentDescription = "Plan",
                                                tint = pyqColors.onAmberContainer,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (profile?.planTier == "premium") "PYQora Premium" else "Study Plan & Daily AI Quota",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = if (isAdmin) {
                                                    "Admin account • Unlimited AI explanations, OCR scans & catalog tools."
                                                } else {
                                                    "Daily AI usage: $usedAiToday / $dailyLimit queries today."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    LinearProgressIndicator(
                                        progress = { (usedAiToday.toFloat() / dailyLimit.toFloat()).coerceIn(0f, 1f) },
                                        color = MaterialTheme.colorScheme.primary,
                                        trackColor = pyqColors.progressTrack,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = { showPlanDialog = true },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(46.dp)
                                            .testTag("profile_plan_button")
                                    ) {
                                        Text(
                                            text = if (profile?.planTier == "premium") "View Plan Details" else "View Plan & Quotas",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        // Clean Menu List matching Panel 8
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column {
                                    ProfileMenuRow(
                                        icon = Icons.Rounded.BarChart,
                                        label = "My Progress",
                                        trailingText = "$examShort • ${solvedIds.size}/${examQuestions.size}",
                                        onClick = { activeView = 4 },
                                        testTag = "profile_menu_progress"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                    ProfileMenuRow(
                                        icon = Icons.Rounded.BookmarkBorder,
                                        label = "Bookmarks",
                                        trailingText = "${bookmarks.size}",
                                        onClick = { activeView = 1 },
                                        testTag = "profile_menu_bookmarks"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                    ProfileMenuRow(
                                        icon = Icons.Rounded.Description,
                                        label = "My Notes",
                                        trailingText = "${notes.size}",
                                        onClick = { activeView = 2 },
                                        testTag = "profile_menu_notes"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                    ProfileMenuRow(
                                        icon = Icons.Rounded.History,
                                        label = "Practice History",
                                        trailingText = "${examAttempts.size}",
                                        onClick = { activeView = 3 },
                                        testTag = "profile_menu_history"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                    ProfileMenuRow(
                                        icon = Icons.Rounded.TrendingUp,
                                        label = "PYQ Intelligence ($examShort)",
                                        trailingText = null,
                                        onClick = onOpenIntelligence,
                                        testTag = "profile_menu_intelligence"
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                    ProfileMenuRow(
                                        icon = Icons.Rounded.Tune,
                                        label = "Change Exam & Branch",
                                        trailingText = examDisplay,
                                        onClick = onChangeExamPreferences,
                                        testTag = "profile_change_exam_button"
                                    )
                                    if (isAdmin) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                        ProfileMenuRow(
                                            icon = Icons.Rounded.AdminPanelSettings,
                                            label = "Admin Dataset Console",
                                            trailingText = "Admin",
                                            onClick = onOpenAdminConsole,
                                            testTag = "profile_menu_admin"
                                        )
                                    }
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                                    ProfileMenuRow(
                                        icon = Icons.AutoMirrored.Rounded.Logout,
                                        label = if (isGuest) "Sign In to Sync" else "Logout",
                                        trailingText = null,
                                        tint = if (isGuest) MaterialTheme.colorScheme.primary else ErrorCoral,
                                        onClick = onSignOut,
                                        testTag = "profile_sign_out_button"
                                    )
                                }
                            }
                        }
                    }

                    // SUB-VIEW 4: MY PROGRESS (Subject-wise Progress Bars + Real Accuracy)
                    4 -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StatMetricCard(
                                    title = "$examShort Solved",
                                    value = "${solvedIds.size}/${examQuestions.size}",
                                    subtitle = "$totalAttempts attempts",
                                    icon = Icons.Rounded.CheckCircle,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f)
                                )
                                StatMetricCard(
                                    title = "Accuracy",
                                    value = if (totalAttempts == 0) "—" else "$accuracyPercent%",
                                    subtitle = "$correctAttempts right",
                                    icon = Icons.Rounded.TrendingUp,
                                    accentColor = pyqColors.emeraldAccent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "$examDisplay Subject-wise Progress",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val displayedProgress = if (showAllProgressSubjects || subjectBreakdown.size <= 3) {
                                        subjectBreakdown
                                    } else {
                                        subjectBreakdown.take(3)
                                    }
                                    val primaryColor = MaterialTheme.colorScheme.primary
                                    displayedProgress.forEachIndexed { idx, stat ->
                                        val barColor = when (idx % 4) {
                                            0 -> primaryColor
                                            1 -> pyqColors.emeraldAccent
                                            2 -> pyqColors.neutralAccent
                                            else -> pyqColors.amberAccent
                                        }
                                        val ratio = if (stat.total > 0) stat.solved.toFloat() / stat.total.toFloat() else 0f
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(stat.subject, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                                                Text(
                                                    text = "${stat.solved}/${stat.total} (${(ratio * 100).toInt()}%)" +
                                                        (stat.accuracy?.let { " • $it% acc" } ?: ""),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = barColor,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            LinearProgressIndicator(
                                                progress = { ratio.coerceIn(0f, 1f) },
                                                color = barColor,
                                                trackColor = pyqColors.progressTrack,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                            )
                                        }
                                    }
                                    if (subjectBreakdown.size > 3) {
                                        TextButton(
                                            onClick = { showAllProgressSubjects = !showAllProgressSubjects },
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text(
                                                text = if (showAllProgressSubjects) "Show less" else "See more (${subjectBreakdown.size - 3} more)",
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // SUB-VIEW 1: BOOKMARKS
                    1 -> {
                        item {
                            val examNames = listOf("All") + bookmarks.map { it.examShortName }.filter { it.isNotBlank() }.distinct()
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(examNames, key = { it }) { examName ->
                                    FilterChip(
                                        selected = bookmarkExamFilter == examName,
                                        onClick = { bookmarkExamFilter = examName },
                                        label = { Text(examName) }
                                    )
                                }
                            }
                        }
                        val filteredBookmarks = bookmarks.filter {
                            bookmarkExamFilter == "All" || it.examShortName == bookmarkExamFilter
                        }
                        if (filteredBookmarks.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.Bookmarks,
                                    title = "No Bookmarked Questions",
                                    subtitle = "Tap the bookmark icon on any PYQ to save it for revision."
                                )
                            }
                        } else {
                            items(filteredBookmarks, key = { it.id }) { bm ->
                                val linkedQ = questions.firstOrNull { it.id == bm.questionId }
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = linkedQ != null) {
                                            if (linkedQ != null) onOpenQuestion(linkedQ, listOf(linkedQ))
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${bm.examShortName} ${bm.year} • ${bm.topicName}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = bm.questionSnippet,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (linkedQ != null) {
                                            IconButton(onClick = { onRemoveBookmark(linkedQ) }) {
                                                Icon(Icons.Rounded.BookmarkRemove, contentDescription = "Remove bookmark", tint = ErrorCoral)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // SUB-VIEW 2: MY NOTES
                    2 -> {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = noteSearch,
                                    onValueChange = { noteSearch = it },
                                    placeholder = { Text("Search personal notes...") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("notes_search_input")
                                )
                                Button(
                                    onClick = {
                                        editingNote = null
                                        showNoteDialog = true
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(54.dp)
                                        .testTag("add_note_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "New note")
                                }
                            }
                        }

                        val filteredNotes = notes.filter {
                            noteSearch.isBlank() ||
                                it.title.contains(noteSearch, ignoreCase = true) ||
                                it.noteText.contains(noteSearch, ignoreCase = true)
                        }
                        if (filteredNotes.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.EditNote,
                                    title = "No Study Notes Yet",
                                    subtitle = "Save formulas, shortcuts, and mistakes from questions or tap + to add one."
                                )
                            }
                        } else {
                            items(filteredNotes, key = { it.id }) { note ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(note.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                if (!note.examShortName.isNullOrBlank()) {
                                                    Text(
                                                        text = "${note.examShortName} • ${note.topicName.orEmpty()}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                            IconButton(onClick = {
                                                editingNote = note
                                                showNoteDialog = true
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Edit note")
                                            }
                                            IconButton(onClick = { onDeleteNote(note.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = ErrorCoral)
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(note.noteText, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }

                    // SUB-VIEW 3: PRACTICE HISTORY
                    3 -> {
                        if (examAttempts.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Rounded.History,
                                    title = "No $examShort Practice History Yet",
                                    subtitle = "Solved PYQs and timed sessions for $examShort will appear here."
                                )
                            }
                        } else {
                            items(examAttempts.take(40), key = { it.id }) { att ->
                                val linkedQ = questions.firstOrNull { it.id == att.questionId }
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = linkedQ != null) {
                                            if (linkedQ != null) onOpenQuestion(linkedQ, listOf(linkedQ))
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${att.subjectName} • ${att.topicName}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "Answered: ${att.selectedAnswer} • ${att.practiceMode} • ${att.timeTakenSeconds}s",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = if (att.correct) "Correct" else "Incorrect",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (att.correct) VerifiedEmerald else ErrorCoral
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showPlanDialog) {
        AlertDialog(
            onDismissRequest = { showPlanDialog = false },
            title = { Text("PYQora Plans & Quotas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Current Tier: ${profile?.planTier?.uppercase() ?: "FREE"}",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text("• Free Plan: ${PyqRepository.FREE_DAILY_AI_LIMIT} daily AI explanations, Vision OCR scans & chats, unlimited verified PYQ archive access.")
                    Text("• Premium Plan: ${PyqRepository.PREMIUM_DAILY_AI_LIMIT} daily AI explanations, unlimited AI practice drills, and priority vision analysis.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlanDialog = false }) { Text("Close") }
            }
        )
    }

    if (showNoteDialog) {
        var title by remember(editingNote?.id) { mutableStateOf(editingNote?.title.orEmpty()) }
        var body by remember(editingNote?.id) { mutableStateOf(editingNote?.noteText.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text(if (editingNote == null) "New Study Note" else "Edit Study Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Formula / Key Takeaway") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank() && body.isNotBlank()) {
                            onSaveNote(editingNote?.id, title.trim(), body.trim())
                            showNoteDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    label: String,
    trailingText: String?,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = tint,
            modifier = Modifier.weight(1f)
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

private data class ProfileSubjectStat(
    val subject: String,
    val solved: Int,
    val total: Int,
    val accuracy: Int?
)
