package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Engineering
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.Exam
import com.example.data.model.ExamCatalogHelper
import com.example.data.model.ExamCategoryGroup
import com.example.ui.theme.LocalPyqColors
import com.example.ui.theme.PyqSemanticColors

fun categoryIcon(group: ExamCategoryGroup): ImageVector = when (group) {
    ExamCategoryGroup.ENGINEERING -> Icons.Rounded.Engineering
    ExamCategoryGroup.MEDICAL -> Icons.Rounded.LocalHospital
    ExamCategoryGroup.CENTRAL_LEVEL -> Icons.Rounded.AccountBalance
    ExamCategoryGroup.STATE_LEVEL -> Icons.Rounded.LocationCity
    ExamCategoryGroup.CLASS_11_ENTRANCE -> Icons.Rounded.School
    ExamCategoryGroup.CLASS_9_ENTRANCE -> Icons.Rounded.MenuBook
    ExamCategoryGroup.OTHER -> Icons.Rounded.Category
}

@Composable
fun CategoryFilterStrip(
    categories: List<ExamCategoryGroup>,
    selectedCategory: ExamCategoryGroup?,
    onSelectCategory: (ExamCategoryGroup?) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "cat_all") {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { onSelectCategory(null) },
                label = {
                    Text(
                        text = "All Categories",
                        fontWeight = if (selectedCategory == null) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("category_chip_all")
            )
        }
        items(categories, key = { it.id }) { cat ->
            val selected = selectedCategory == cat
            FilterChip(
                selected = selected,
                onClick = { onSelectCategory(if (selected) null else cat) },
                leadingIcon = {
                    Icon(
                        imageVector = categoryIcon(cat),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = {
                    Text(
                        text = cat.shortLabel,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("category_chip_${cat.id}")
            )
        }
    }
}

@Composable
fun CategorySectionHeader(
    group: ExamCategoryGroup,
    examCount: Int,
    modifier: Modifier = Modifier
) {
    val pyqColors = LocalPyqColors.current
    val (bg, tint) = categoryColors(group, pyqColors)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(group),
                    contentDescription = group.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = group.label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = group.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            color = bg,
            shape = RoundedCornerShape(999.dp)
        ) {
            Text(
                text = "$examCount",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tint,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
    }
}

/**
 * PW Skills / Udemy-style graphical course card with category thumbnail,
 * overlaid short-name badge, subject/branch metadata, and crisp selection state.
 */
@Composable
fun GraphicalExamCard(
    exam: Exam,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    liveQuestionCount: Int? = null,
    selectedBranchLabel: String? = null,
    testTag: String = "exam_card_${exam.id}"
) {
    val pyqColors = LocalPyqColors.current
    val group = remember(exam.id, exam.category, exam.name) { ExamCatalogHelper.categoryGroupFor(exam) }
    val branches = remember(exam) { ExamCatalogHelper.resolvedSubBranches(exam) }
    val resolvedSubjects = remember(exam, selectedBranchLabel) {
        ExamCatalogHelper.resolvedSubjects(exam, selectedBranchLabel ?: branches.firstOrNull())
    }
    val pyqCount = liveQuestionCount ?: exam.verifiedQuestionCount

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) pyqColors.selectedCardBg else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 2.dp else 0.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 16:10 Graphical Thumbnail Header (PW Skills / Udemy Course Card Style)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.62f)
            ) {
                Image(
                    painter = painterResource(id = group.thumbnailRes),
                    contentDescription = "${exam.name} thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Clean readable dark gradient scrim at top & bottom
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = 0.25f),
                                    0.45f to Color.Black.copy(alpha = 0.12f),
                                    1.0f to Color.Black.copy(alpha = 0.78f)
                                )
                            )
                        )
                )

                // Top Row: Category Pill + Selection/Language Badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.56f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = group.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    if (selected) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier
                                    .padding(2.dp)
                                    .size(18.dp)
                            )
                        }
                    } else if (exam.language != "English") {
                        Surface(
                            color = pyqColors.amberContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = if (exam.language == "Hindi") "हिंदी" else exam.language,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = pyqColors.onAmberContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Bottom-Left Overlaid Course Title Badge
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = exam.shortName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (branches.isNotEmpty()) {
                        Text(
                            text = "${branches.size} Branches • ${branches.take(4).joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Crisp Card Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = exam.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val subjectLine = if (resolvedSubjects.isNotEmpty()) {
                    resolvedSubjects.take(3).joinToString(" • ")
                } else {
                    exam.description
                }
                Text(
                    text = subjectLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (pyqCount > 0) pyqColors.emeraldContainer else pyqColors.subtleSurface,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (pyqCount > 0) "$pyqCount PYQs" else "${resolvedSubjects.size} Subjects",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (pyqCount > 0) pyqColors.onEmeraldContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (!selectedBranchLabel.isNullOrBlank()) {
                        Surface(
                            color = pyqColors.cobaltContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = selectedBranchLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = pyqColors.onCobaltContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Graphical Sub-Branch picker dialog (used when tapping an exam with sub-branches like GATE
 * directly from the All-Exams Catalog Hub or Explore). Shows live branch-specific subjects!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GraphicalBranchPickerDialog(
    exam: Exam,
    initialBranch: String?,
    onConfirm: (branch: String) -> Unit,
    onDismiss: () -> Unit
) {
    val pyqColors = LocalPyqColors.current
    val branches = remember(exam) { ExamCatalogHelper.resolvedSubBranches(exam) }
    var chosenBranch by remember(exam.id, initialBranch) {
        mutableStateOf(
            initialBranch?.takeIf { it in branches } ?: branches.firstOrNull().orEmpty()
        )
    }
    val previewSubjects = remember(exam, chosenBranch) {
        ExamCatalogHelper.resolvedSubjects(exam, chosenBranch)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Select ${exam.shortName} Branch",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Subjects & PYQs automatically adapt to your branch",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    branches.forEach { branch ->
                        val isChosen = branch == chosenBranch
                        FilterChip(
                            selected = isChosen,
                            onClick = { chosenBranch = branch },
                            label = {
                                Text(
                                    text = branch,
                                    fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("dialog_branch_${branch.lowercase().replace(" ", "_")}")
                        )
                    }
                }

                if (previewSubjects.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = pyqColors.subtleSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$chosenBranch Subjects (${previewSubjects.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = previewSubjects.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (chosenBranch.isNotBlank()) onConfirm(chosenBranch) },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("dialog_confirm_branch_button")
            ) {
                Text("Open ${exam.shortName} ($chosenBranch)", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun categoryColors(group: ExamCategoryGroup, colors: PyqSemanticColors): Pair<Color, Color> = when (group) {
    ExamCategoryGroup.ENGINEERING -> colors.cobaltContainer to colors.onCobaltContainer
    ExamCategoryGroup.MEDICAL -> colors.emeraldContainer to colors.onEmeraldContainer
    ExamCategoryGroup.CENTRAL_LEVEL -> colors.amberContainer to colors.onAmberContainer
    ExamCategoryGroup.STATE_LEVEL -> colors.coralContainer to colors.onCoralContainer
    ExamCategoryGroup.CLASS_11_ENTRANCE -> colors.cobaltContainer to colors.onCobaltContainer
    ExamCategoryGroup.CLASS_9_ENTRANCE -> colors.emeraldContainer to colors.onEmeraldContainer
    ExamCategoryGroup.OTHER -> colors.neutralAccentContainer to colors.onNeutralAccentContainer
}
