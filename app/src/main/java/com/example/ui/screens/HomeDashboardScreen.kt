package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.example.R
import com.example.data.model.Attempt
import com.example.data.model.Bookmark
import com.example.data.model.Exam
import com.example.data.model.ExamCatalogHelper
import com.example.data.model.Question
import com.example.data.model.UserProfile
import com.example.data.seed.VerifiedCatalogSeed
import com.example.ui.components.CategoryFilterStrip
import com.example.ui.components.CategorySectionHeader
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GraphicalBranchPickerDialog
import com.example.ui.components.GraphicalExamCard
import com.example.ui.theme.LocalPyqColors
import com.example.ui.theme.PyqSemanticColors
import com.example.ui.theme.VerifiedEmeraldDark

@Composable
fun HomeDashboardScreen(
    profile: UserProfile?,
    exams: List<Exam>,
    questions: List<Question>,
    attempts: List<Attempt>,
    bookmarks: List<Bookmark>,
    isAdmin: Boolean,
    onOpenQuickSearch: () -> Unit,
    onOpenScanPhoto: () -> Unit,
    onOpenAiChat: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenSubjectInExplore: (String) -> Unit,
    onOpenIntelligence: () -> Unit,
    onOpenPractice: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenNotes: () -> Unit,
    onChangeExam: () -> Unit,
    onSelectExamDirectly: (examId: String, branch: String?) -> Unit,
    onBrowseAllExams: () -> Unit,
    onOpenQuestion: (Question, List<Question>) -> Unit,
    onOpenAdminConsole: () -> Unit
) {
    val pyqColors = LocalPyqColors.current

    // Merge canonical 11th & 9th entrance exams gracefully if Firestore hasn't synced yet
    val catalogExams = remember(exams) {
        val base = if (exams.isNotEmpty()) exams else VerifiedCatalogSeed.buildExams()
        val ids = base.map { it.id }.toSet()
        val extras = VerifiedCatalogSeed.buildExams().filter { it.id in setOf("class_11_entrance", "class_9_entrance") && it.id !in ids }
        base + extras
    }

    // If user skipped exam selection (primaryExamId == null), do NOT force a default exam;
    // show the full categorized graphical exam catalog instead!
    val activeExam = remember(catalogExams, profile?.primaryExamId) {
        val pid = profile?.primaryExamId?.trim()
        if (pid.isNullOrBlank()) null else catalogExams.firstOrNull { it.id == pid }
    }
    val examBranches = remember(activeExam) { ExamCatalogHelper.resolvedSubBranches(activeExam) }
    val activeSubBranch = remember(profile?.primarySubBranch, examBranches) {
        profile?.primarySubBranch?.takeIf { branch ->
            branch.isNotBlank() && examBranches.any { it.equals(branch, ignoreCase = true) }
        }?.let { b -> examBranches.firstOrNull { it.equals(b, ignoreCase = true) } ?: b }
    }

    var branchDialogExam by remember { mutableStateOf<Exam?>(null) }

    val greetingName = profile?.fullName?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() } ?: "Aspirant"

    // =========================================================================
    // MODE A: ALL EXAMS CATALOG HUB (When user skipped onboarding or tapped "All Exams")
    // =========================================================================
    if (activeExam == null) {
        var selectedCategoryId by rememberSaveable { mutableStateOf<String?>(null) }
        var catalogSearch by rememberSaveable { mutableStateOf("") }

        val selectedCategory = remember(selectedCategoryId) {
            ExamCatalogHelper.canonicalCategories.firstOrNull { it.id == selectedCategoryId }
        }
        val availableCategories = remember(catalogExams) {
            ExamCatalogHelper.canonicalCategories.filter { cat ->
                catalogExams.any { ExamCatalogHelper.categoryGroupFor(it) == cat }
            }
        }
        val filteredExams = remember(catalogExams, selectedCategory, catalogSearch) {
            val q = catalogSearch.trim().lowercase()
            catalogExams.filter { exam ->
                val catOk = selectedCategory == null || ExamCatalogHelper.categoryGroupFor(exam) == selectedCategory
                val qOk = q.isBlank() ||
                    exam.name.lowercase().contains(q) ||
                    exam.shortName.lowercase().contains(q) ||
                    exam.category.lowercase().contains(q) ||
                    ExamCatalogHelper.resolvedSubBranches(exam).any { it.lowercase().contains(q) }
                catOk && qOk
            }
        }
        val groupedExams = remember(filteredExams) {
            ExamCatalogHelper.canonicalCategories.mapNotNull { cat ->
                val list = filteredExams.filter { ExamCatalogHelper.categoryGroupFor(it) == cat }
                if (list.isEmpty()) null else cat to list
            }
        }
        val questionCountByExam = remember(questions) {
            questions.groupingBy { it.examId }.eachCount()
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Top Bar
                item {
                    HomeTopBar(
                        pillText = "All Exams",
                        isAdmin = isAdmin,
                        onOpenIntelligence = onOpenIntelligence,
                        onOpenAdminConsole = onOpenAdminConsole
                    )
                }

                // Greeting + Search
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Hello, $greetingName",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Explore all exams by category — tap any exam card to open its subjects & PYQs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = catalogSearch,
                            onValueChange = { catalogSearch = it },
                            placeholder = { Text("Search JEE, GATE, NEET, UPSC, 11th, 9th...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (catalogSearch.isNotBlank()) {
                                    IconButton(onClick = { catalogSearch = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                } else {
                                    IconButton(onClick = onOpenScanPhoto, modifier = Modifier.testTag("home_scan_photo_chip")) {
                                        Icon(Icons.Rounded.CameraAlt, contentDescription = "Scan question photo", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_catalog_search_input")
                        )
                    }
                }

                // 4 Quick Action Tiles
                item {
                    HomeQuickActionRow(
                        pyqColors = pyqColors,
                        onOpenAiChat = onOpenAiChat,
                        onOpenPractice = onOpenPractice,
                        onOpenBookmarks = onOpenBookmarks,
                        onOpenNotes = onOpenNotes
                    )
                }

                // Category Filter Strip
                item {
                    CategoryFilterStrip(
                        categories = availableCategories,
                        selectedCategory = selectedCategory,
                        onSelectCategory = { selectedCategoryId = it?.id }
                    )
                }

                // Categorized PW Skills / Udemy-style Graphical Exam Grid
                groupedExams.forEach { (category, catExams) ->
                    item(key = "home_cat_header_${category.id}") {
                        CategorySectionHeader(
                            group = category,
                            examCount = catExams.size
                        )
                    }

                    val rows = catExams.chunked(2)
                    rows.forEachIndexed { rowIdx, pair ->
                        item(key = "home_cat_row_${category.id}_$rowIdx") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                pair.forEach { exam ->
                                    val liveCount = questionCountByExam[exam.id] ?: exam.verifiedQuestionCount
                                    GraphicalExamCard(
                                        exam = exam,
                                        selected = false,
                                        liveQuestionCount = liveCount,
                                        onClick = {
                                            val branches = ExamCatalogHelper.resolvedSubBranches(exam)
                                            if (branches.isNotEmpty()) {
                                                branchDialogExam = exam
                                            } else {
                                                onSelectExamDirectly(exam.id, null)
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        testTag = "home_catalog_exam_${exam.id}"
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(14.dp)) }
            }
        }

        branchDialogExam?.let { exam ->
            GraphicalBranchPickerDialog(
                exam = exam,
                initialBranch = null,
                onConfirm = { chosenBranch ->
                    branchDialogExam = null
                    onSelectExamDirectly(exam.id, chosenBranch)
                },
                onDismiss = { branchDialogExam = null }
            )
        }
        return
    }

    // =========================================================================
    // MODE B: PERSONALIZED ACTIVE EXAM WORKSPACE
    // =========================================================================
    val examQuestions = remember(questions, activeExam.id, activeSubBranch) {
        questions.filter { q -> ExamCatalogHelper.matchesExamAndBranch(q, activeExam.id, activeSubBranch) }
    }
    val examAttempts = remember(attempts, activeExam.id) {
        attempts.filter { it.examId == activeExam.id }
    }
    val solvedQuestionIds = remember(examAttempts) {
        examAttempts.map { it.questionId }.toSet()
    }

    val totalExamQuestions = examQuestions.size
    val solvedCount = examQuestions.count { it.id in solvedQuestionIds }
    val overallProgress = if (totalExamQuestions > 0) {
        solvedCount.toFloat() / totalExamQuestions.toFloat()
    } else 0f
    val overallPercent = (overallProgress * 100).toInt()

    // Branch-aware subject resolution: strictly changes whenever Exam OR Branch changes, never repeats!
    val subjectProgressList = remember(activeExam, activeSubBranch, examQuestions, solvedQuestionIds) {
        val baseSubjects = ExamCatalogHelper.resolvedSubjects(activeExam, activeSubBranch)
        val questionSubjects = examQuestions.map { it.subjectName }
        val orderedSubjects = ExamCatalogHelper.deduplicateSubjects(baseSubjects + questionSubjects)

        orderedSubjects.map { subject ->
            val subjQs = examQuestions.filter { ExamCatalogHelper.subjectsMatch(it.subjectName, subject) }
            val subjSolved = subjQs.count { it.id in solvedQuestionIds }
            SubjectProgressItem(
                subjectName = subject,
                solvedCount = subjSolved,
                totalCount = subjQs.size
            )
        }
    }
    var showAllSubjects by rememberSaveable(activeExam.id, activeSubBranch) { mutableStateOf(false) }
    val visibleSubjects = remember(subjectProgressList, showAllSubjects) {
        if (showAllSubjects || subjectProgressList.size <= 4) subjectProgressList
        else subjectProgressList.take(4)
    }

    val chapterPracticeCards = remember(examQuestions, solvedQuestionIds) {
        examQuestions.groupBy { it.topicName }
            .map { (topic, list) ->
                val latestYear = list.maxOfOrNull { it.year } ?: 2024
                ChapterContinueCardData(
                    topicName = topic,
                    subjectName = list.first().subjectName,
                    examShortName = list.first().examShortName,
                    latestYear = latestYear,
                    solvedCount = list.count { it.id in solvedQuestionIds },
                    totalCount = list.size,
                    questions = list
                )
            }
            .sortedWith(
                compareByDescending<ChapterContinueCardData> { it.solvedCount > 0 && it.solvedCount < it.totalCount }
                    .thenByDescending { it.totalCount }
            )
            .take(5)
    }

    val examShort = activeExam.shortName
    val examDisplay = if (!activeSubBranch.isNullOrBlank()) "$examShort • $activeSubBranch" else examShort
    val targetLabel = profile?.targetExamDate?.take(4)?.ifBlank { "2027" } ?: "2027"
    val categoryGroup = remember(activeExam) { ExamCatalogHelper.categoryGroupFor(activeExam) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Bar
            item {
                HomeTopBar(
                    pillText = examDisplay,
                    isAdmin = isAdmin,
                    onOpenIntelligence = onOpenIntelligence,
                    onOpenAdminConsole = onOpenAdminConsole
                )
            }

            // Graphical Active Exam Hero Banner (PW Skills / Udemy Style with Category Thumbnail)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                    ) {
                        Image(
                            painter = painterResource(id = categoryGroup.thumbnailRes),
                            contentDescription = "${activeExam.name} cover",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color.Black.copy(alpha = 0.42f),
                                            0.55f to Color.Black.copy(alpha = 0.58f),
                                            1.0f to Color.Black.copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.18f),
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = "${categoryGroup.shortLabel} • Target $targetLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Hello, $greetingName",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                        Text(
                                            text = examDisplay,
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "$overallPercent%",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = VerifiedEmeraldDark
                                    )
                                }

                                LinearProgressIndicator(
                                    progress = { overallProgress.coerceIn(0f, 1f) },
                                    color = VerifiedEmeraldDark,
                                    trackColor = Color.White.copy(alpha = 0.25f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(7.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$solvedCount of $totalExamQuestions verified PYQs solved",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.88f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Graphical 2-Column Subject Cards (dynamically reflects active exam + branch!)
            if (subjectProgressList.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$examDisplay Subjects (${subjectProgressList.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (subjectProgressList.size > 4) {
                            TextButton(
                                onClick = { showAllSubjects = !showAllSubjects },
                                modifier = Modifier.testTag("home_subjects_see_more")
                            ) {
                                Text(
                                    text = if (showAllSubjects) "Show less" else "See all (${subjectProgressList.size})",
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = if (showAllSubjects) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                val subjectRows = visibleSubjects.chunked(2)
                subjectRows.forEachIndexed { rowIdx, pair ->
                    item(key = "home_subj_row_${activeExam.id}_${activeSubBranch.orEmpty()}_$rowIdx") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEachIndexed { colIdx, subj ->
                                val visual = chapterCardVisual(subj.subjectName, rowIdx * 2 + colIdx, pyqColors)
                                val ratio = if (subj.totalCount > 0) subj.solvedCount.toFloat() / subj.totalCount.toFloat() else 0f
                                val pct = (ratio * 100).toInt()

                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { onOpenSubjectInExplore(subj.subjectName) }
                                        .testTag("home_subject_progress_${subj.subjectName.lowercase().replace(" ", "_")}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(visual.bg),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = visual.icon,
                                                    contentDescription = subj.subjectName,
                                                    tint = visual.tint,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Text(
                                                text = if (subj.totalCount > 0) "$pct%" else "0 PYQs",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (subj.totalCount > 0) visual.tint else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = subj.subjectName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        LinearProgressIndicator(
                                            progress = { ratio.coerceIn(0f, 1f) },
                                            color = visual.tint,
                                            trackColor = pyqColors.progressTrack,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                        )
                                        Text(
                                            text = if (subj.totalCount > 0) "${subj.solvedCount}/${subj.totalCount} solved" else "Tap to explore",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Quick Search Pill
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = pyqColors.subtleSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenQuickSearch)
                        .testTag("home_quick_search_bar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search PYQs",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Search $examDisplay PYQs by topic, concept...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onOpenScanPhoto,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("home_scan_photo_chip")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = "Scan question photo",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 4 Quick Action Tiles
            item {
                HomeQuickActionRow(
                    pyqColors = pyqColors,
                    onOpenAiChat = onOpenAiChat,
                    onOpenPractice = onOpenPractice,
                    onOpenBookmarks = onOpenBookmarks,
                    onOpenNotes = onOpenNotes
                )
            }

            // Continue Practice section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Continue Practice",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(onClick = onOpenExplore) {
                        Text("See All", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (chapterPracticeCards.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Explore,
                        title = "$examDisplay Papers Pending Import",
                        subtitle = "Subjects for $examDisplay are ready above. Verified historical papers will appear here once imported. You can switch your Exam or Branch anytime from Profile.",
                        actionLabel = if (isAdmin) "Open Admin Console" else null,
                        onAction = if (isAdmin) onOpenAdminConsole else null
                    )
                }
            } else {
                items(chapterPracticeCards, key = { "${it.subjectName}_${it.topicName}" }) { card ->
                    val progress = if (card.totalCount > 0) {
                        card.solvedCount.toFloat() / card.totalCount.toFloat()
                    } else 0f
                    val visual = chapterCardVisual(card.subjectName, 0, pyqColors)

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                card.questions.firstOrNull()?.let { firstQ ->
                                    onOpenQuestion(firstQ, card.questions)
                                }
                            }
                            .testTag("continue_chapter_${card.topicName.lowercase().replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(visual.bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = visual.icon,
                                    contentDescription = card.subjectName,
                                    tint = visual.tint,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${card.topicName} - ${card.examShortName} ${card.latestYear}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${card.solvedCount}/${card.totalCount} questions • ${card.subjectName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { progress.coerceIn(0f, 1f) },
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = pyqColors.progressTrack,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Open chapter",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun HomeTopBar(
    pillText: String,
    isAdmin: Boolean,
    onOpenIntelligence: () -> Unit,
    onOpenAdminConsole: () -> Unit
) {
    val pyqColors = LocalPyqColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            color = pyqColors.cobaltContainer,
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.testTag("home_active_exam_badge")
        ) {
            Text(
                text = pillText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = pyqColors.onCobaltContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.pyqora_logo),
                contentDescription = "PYQora Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
            )
            Text(
                text = "PYQora",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onOpenIntelligence,
                modifier = Modifier.testTag("home_intelligence_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = "PYQ Trends & Intelligence",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            if (isAdmin) {
                IconButton(
                    onClick = onOpenAdminConsole,
                    modifier = Modifier.testTag("home_admin_console_card")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = "Admin Console",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeQuickActionRow(
    pyqColors: PyqSemanticColors,
    onOpenAiChat: () -> Unit,
    onOpenPractice: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenNotes: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PastelQuickActionTile(
            icon = Icons.Rounded.Forum,
            label = "Ask AI",
            iconTint = pyqColors.onCobaltContainer,
            iconBg = pyqColors.cobaltContainer,
            onClick = onOpenAiChat,
            modifier = Modifier
                .weight(1f)
                .testTag("home_quick_ai_chat")
        )
        PastelQuickActionTile(
            icon = Icons.Rounded.FitnessCenter,
            label = "Practice",
            iconTint = pyqColors.onEmeraldContainer,
            iconBg = pyqColors.emeraldContainer,
            onClick = onOpenPractice,
            modifier = Modifier
                .weight(1f)
                .testTag("home_continue_practice_button")
        )
        PastelQuickActionTile(
            icon = Icons.Rounded.Bookmark,
            label = "Bookmarks",
            iconTint = pyqColors.onCoralContainer,
            iconBg = pyqColors.coralContainer,
            onClick = onOpenBookmarks,
            modifier = Modifier
                .weight(1f)
                .testTag("home_quick_bookmarks")
        )
        PastelQuickActionTile(
            icon = Icons.Rounded.Description,
            label = "Notes",
            iconTint = pyqColors.onAmberContainer,
            iconBg = pyqColors.amberContainer,
            onClick = onOpenNotes,
            modifier = Modifier
                .weight(1f)
                .testTag("home_quick_notes")
        )
    }
}

@Composable
private fun PastelQuickActionTile(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    iconBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(25.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class SubjectProgressItem(
    val subjectName: String,
    val solvedCount: Int,
    val totalCount: Int
)

private data class ChapterContinueCardData(
    val topicName: String,
    val subjectName: String,
    val examShortName: String,
    val latestYear: Int,
    val solvedCount: Int,
    val totalCount: Int,
    val questions: List<Question>
)

private data class SubjectVisual(
    val icon: ImageVector,
    val tint: Color,
    val bg: Color
)

private fun chapterCardVisual(subjectName: String, index: Int, colors: PyqSemanticColors): SubjectVisual {
    val lower = subjectName.lowercase()
    return when {
        "phys" in lower || "power" in lower || "electric" in lower || "circuit" in lower ->
            SubjectVisual(Icons.Rounded.Bolt, colors.onAmberContainer, colors.amberContainer)
        "chem" in lower || "bio" in lower || "science" in lower ->
            SubjectVisual(Icons.Rounded.Science, colors.onEmeraldContainer, colors.emeraldContainer)
        "math" in lower || "quant" in lower || "algo" in lower || "probab" in lower || "linear" in lower ->
            SubjectVisual(Icons.Rounded.Functions, colors.onCobaltContainer, colors.cobaltContainer)
        else -> when (index % 4) {
            0 -> SubjectVisual(Icons.Rounded.MenuBook, colors.onCobaltContainer, colors.cobaltContainer)
            1 -> SubjectVisual(Icons.Rounded.Bolt, colors.onAmberContainer, colors.amberContainer)
            2 -> SubjectVisual(Icons.Rounded.Science, colors.onEmeraldContainer, colors.emeraldContainer)
            else -> SubjectVisual(Icons.Rounded.Functions, colors.onCoralContainer, colors.coralContainer)
        }
    }
}
