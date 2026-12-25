package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.QuestionEntity
import com.example.data.model.QuestionOrigin
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.OriginBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.TestYourselfColors
import com.example.ui.viewmodel.BankFilterState
import com.example.ui.viewmodel.QuestionSortOrder

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestionBankScreen(
    questions: List<QuestionEntity>,
    filterState: BankFilterState,
    titleOverride: String = "Question Bank",
    onSearchChange: (String) -> Unit,
    onUniversityFilter: (UniversityCode?) -> Unit,
    onOriginFilter: (QuestionOrigin?) -> Unit,
    onVerificationFilter: (VerificationStatus?) -> Unit,
    onBookmarksOnly: (Boolean) -> Unit,
    onSortChange: (QuestionSortOrder) -> Unit,
    onClearFilters: () -> Unit,
    onToggleBookmark: (QuestionEntity) -> Unit,
    onUpdateQuestion: (QuestionEntity) -> Unit,
    onDeleteQuestion: (QuestionEntity) -> Unit,
    onNavigateToScanner: () -> Unit,
    contentPadding: PaddingValues
) {
    val ext = TestYourselfColors.extended
    var editingQuestion by remember { mutableStateOf<QuestionEntity?>(null) }
    var deletingQuestion by remember { mutableStateOf<QuestionEntity?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("question_bank_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(titleOverride, style = MaterialTheme.typography.headlineMedium)
                    Text("${questions.size} approved question(s) shown", style = MaterialTheme.typography.bodySmall, color = ext.mutedText)
                }
                if (filterState.universityFilter != null || filterState.originFilter != null ||
                    filterState.verificationFilter != null || filterState.searchQuery.isNotBlank()
                ) {
                    TextButton(onClick = onClearFilters) { Text("Clear") }
                }
            }
        }

        // Search
        item {
            OutlinedTextField(
                value = filterState.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search question, subject, topic, source...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (filterState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .testTag("question_bank_search_input")
            )
        }

        // Filter Chips
        item {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = filterState.bookmarksOnly,
                        onClick = { onBookmarksOnly(!filterState.bookmarksOnly) },
                        label = { Text("Bookmarked") }
                    )
                }
                items(UniversityCode.entries) { uni ->
                    FilterChip(
                        selected = filterState.universityFilter == uni,
                        onClick = { onUniversityFilter(if (filterState.universityFilter == uni) null else uni) },
                        label = { Text(uni.shortName) }
                    )
                }
                items(QuestionOrigin.entries) { origin ->
                    FilterChip(
                        selected = filterState.originFilter == origin,
                        onClick = { onOriginFilter(if (filterState.originFilter == origin) null else origin) },
                        label = { Text(origin.displayLabel) }
                    )
                }
                items(QuestionSortOrder.entries) { sort ->
                    FilterChip(
                        selected = filterState.sortOrder == sort,
                        onClick = { onSortChange(sort) },
                        label = { Text("Sort: ${sort.label}") }
                    )
                }
            }
        }

        if (questions.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.LibraryBooks,
                    title = if (filterState.bookmarksOnly) "No bookmarked questions" else "No approved questions match",
                    description = "Scan textbook pages, generate & approve MCQs in AI Generator, or import a verified backup JSON from Settings.",
                    actionLabel = "Open Smart Scanner",
                    onAction = onNavigateToScanner,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        } else {
            items(questions, key = { it.id }) { q ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OriginBadge(origin = QuestionOrigin.fromName(q.origin))
                            VerificationBadge(status = VerificationStatus.fromName(q.verificationStatus))
                            StatusPill(
                                label = "${UniversityCode.fromName(q.university).shortName} ${q.unit}",
                                contentColor = MaterialTheme.colorScheme.secondary,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            StatusPill(
                                label = q.examCycle,
                                contentColor = ext.mutedText,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }

                        Text(
                            text = if (q.originalNumber != null) "Q${q.originalNumber}. ${q.questionText}" else q.questionText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        listOf("A" to q.optionA, "B" to q.optionB, "C" to q.optionC, "D" to q.optionD).forEach { (key, text) ->
                            val isCorrect = q.correctOption.equals(key, ignoreCase = true)
                            Surface(
                                color = if (isCorrect) ext.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, if (isCorrect) ext.success.copy(alpha = 0.4f) else ext.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "$key) $text",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isCorrect) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (isCorrect) ext.success else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }

                        if (q.explanation.isNotBlank()) {
                            Text(
                                text = "Explanation: ${q.explanation}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = "Subject: ${q.subject} • Topic: ${q.topic} • Source: ${q.sourceName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(onClick = { onToggleBookmark(q) }) {
                                Icon(
                                    imageVector = if (q.isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = if (q.isBookmarked) "Remove bookmark" else "Bookmark question",
                                    tint = if (q.isBookmarked) ext.warning else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { editingQuestion = q }) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit question")
                            }
                            IconButton(onClick = { deletingQuestion = q }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete question", tint = ext.danger)
                            }
                        }
                    }
                }
            }
        }
    }

    editingQuestion?.let { q ->
        EditBankQuestionDialog(
            question = q,
            onDismiss = { editingQuestion = null },
            onSave = { updated ->
                onUpdateQuestion(updated)
                editingQuestion = null
            }
        )
    }

    deletingQuestion?.let { q ->
        AlertDialog(
            onDismissRequest = { deletingQuestion = null },
            title = { Text("Delete Question?") },
            text = { Text("This removes the question from your local Question Bank and updates archive counts if it was an Authentic Past item.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteQuestion(q)
                    deletingQuestion = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deletingQuestion = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EditBankQuestionDialog(
    question: QuestionEntity,
    onDismiss: () -> Unit,
    onSave: (QuestionEntity) -> Unit
) {
    var qText by remember { mutableStateOf(question.questionText) }
    var a by remember { mutableStateOf(question.optionA) }
    var b by remember { mutableStateOf(question.optionB) }
    var c by remember { mutableStateOf(question.optionC) }
    var d by remember { mutableStateOf(question.optionD) }
    var correct by remember { mutableStateOf(question.correctOption) }
    var exp by remember { mutableStateOf(question.explanation) }
    var subject by remember { mutableStateOf(question.subject) }
    var topic by remember { mutableStateOf(question.topic) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Question") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(qText, { qText = it }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(a, { a = it }, label = { Text("Option A") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(b, { b = it }, label = { Text("Option B") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(c, { c = it }, label = { Text("Option C") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(d, { d = it }, label = { Text("Option D") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("A", "B", "C", "D").forEach { opt ->
                        FilterChip(selected = correct == opt, onClick = { correct = opt }, label = { Text(opt) })
                    }
                }
                OutlinedTextField(exp, { exp = it }, label = { Text("Explanation") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(subject, { subject = it }, label = { Text("Subject") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(topic, { topic = it }, label = { Text("Topic") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    question.copy(
                        questionText = qText.trim(),
                        optionA = a.trim(),
                        optionB = b.trim(),
                        optionC = c.trim(),
                        optionD = d.trim(),
                        correctOption = correct,
                        explanation = exp.trim(),
                        subject = subject.trim(),
                        topic = topic.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
