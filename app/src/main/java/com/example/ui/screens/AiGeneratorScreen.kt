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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ai.AiProviderType
import com.example.data.model.GeneratedMcqDraft
import com.example.data.model.QuestionOrigin
import com.example.data.model.UniversityCode
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.NetworkStatusBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.VerificationBadge
import com.example.ui.theme.TestYourselfColors
import com.example.ui.viewmodel.AiGeneratorUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiGeneratorScreen(
    uiState: AiGeneratorUiState,
    isOnline: Boolean,
    aiProviderType: AiProviderType,
    onUpdateSourceText: (String) -> Unit,
    onUpdateUniversity: (UniversityCode) -> Unit,
    onUpdateUnit: (String) -> Unit,
    onUpdateSubject: (String) -> Unit,
    onUpdateCount: (Int) -> Unit,
    onGenerate: () -> Unit,
    onReverify: (GeneratedMcqDraft) -> Unit,
    onRegenerate: (GeneratedMcqDraft) -> Unit,
    onUpdateDraft: (GeneratedMcqDraft) -> Unit,
    onApproveDraft: (GeneratedMcqDraft) -> Unit,
    onApproveAll: () -> Unit,
    onRejectDraft: (String) -> Unit,
    onSaveManualQuestion: (
        String, String, String, String, String, String, String,
        UniversityCode, String, String, String, String, QuestionOrigin, String, String, Int?
    ) -> Unit,
    onClearMessages: () -> Unit,
    contentPadding: PaddingValues
) {
    val ext = TestYourselfColors.extended
    var activeTab by remember { mutableIntStateOf(if (uiState.reviewDrafts.isNotEmpty()) 1 else 0) }
    var editingDraft by remember { mutableStateOf<GeneratedMcqDraft?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }

    val availableUnits = when (uiState.targetUniversity) {
        UniversityCode.CU -> listOf("B Unit", "C Unit")
        UniversityCode.GST -> listOf("A Unit", "B Unit", "C Unit")
        UniversityCode.GENERAL -> listOf("General")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = contentPadding.calculateTopPadding() + 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Generator & Review",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Strict distractors + 8-point verification audit",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText
                )
            }
            NetworkStatusBadge(isOnline = isOnline)
        }

        Spacer(Modifier.height(8.dp))

        PrimaryTabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text("Generate") },
                modifier = Modifier.testTag("ai_tab_generate")
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text("Review (${uiState.reviewDrafts.size})") },
                modifier = Modifier.testTag("ai_tab_review")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (aiProviderType != AiProviderType.GEMINI_OPTIONAL) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp),
                        containerColor = ext.infoContainer,
                        borderColor = ext.info.copy(alpha = 0.35f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (aiProviderType == AiProviderType.OPENROUTER) {
                                    "Optional AI: OpenRouter (Not Configured)"
                                } else {
                                    "Optional AI: Off (Local-Only Mode)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.info
                            )
                            Text(
                                text = if (aiProviderType == AiProviderType.OPENROUTER) {
                                    "Architecture is ready for future OpenRouter API integration with zero embedded API keys. You can still add and practice questions manually."
                                } else {
                                    "AI generation is optional and never blocks the app. Enable a provider in Settings or use Add Question Manually below."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (uiState.errorMessage != null) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp),
                        containerColor = ext.dangerContainer,
                        borderColor = ext.danger.copy(alpha = 0.45f)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ext.danger)
                            Spacer(Modifier.width(10.dp))
                            Text(uiState.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            TextButton(onClick = onClearMessages) { Text("OK") }
                        }
                    }
                }
            }

            if (uiState.statusMessage != null) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp),
                        containerColor = ext.successContainer,
                        borderColor = ext.success.copy(alpha = 0.4f)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = ext.success)
                            Spacer(Modifier.width(10.dp))
                            Text(uiState.statusMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            TextButton(onClick = onClearMessages) { Text("OK") }
                        }
                    }
                }
            }

            if (activeTab == 0) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = uiState.sourceText,
                                onValueChange = onUpdateSourceText,
                                label = { Text("Source Educational Content") },
                                placeholder = { Text("Paste GK facts, paragraphs, tables, definitions, dates, or OCR text from Smart Scanner...") },
                                minLines = 5,
                                maxLines = 10,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_source_input")
                            )

                            if (uiState.handwrittenWarnings.isNotEmpty()) {
                                Surface(
                                    color = ext.warningContainer,
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, ext.warning.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "${uiState.handwrittenWarnings.size} handwritten mark warning(s) attached. AI is instructed never to treat marks as proof.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.warning,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            Text("Target University", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                UniversityCode.entries.forEach { uni ->
                                    FilterChip(
                                        selected = uiState.targetUniversity == uni,
                                        onClick = { onUpdateUniversity(uni) },
                                        label = { Text(uni.shortName) }
                                    )
                                }
                            }

                            Text("Target Unit", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                availableUnits.forEach { unit ->
                                    FilterChip(
                                        selected = uiState.targetUnit == unit,
                                        onClick = { onUpdateUnit(unit) },
                                        label = { Text(unit) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = uiState.targetSubject,
                                onValueChange = onUpdateSubject,
                                label = { Text("Subject Focus") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("MCQs to Generate", style = MaterialTheme.typography.titleSmall)
                                    Text("${uiState.targetCount}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                                Slider(
                                    value = uiState.targetCount.toFloat(),
                                    onValueChange = { onUpdateCount(it.toInt()) },
                                    valueRange = 1f..10f,
                                    steps = 8
                                )
                            }

                            Button(
                                onClick = {
                                    onGenerate()
                                    activeTab = 1
                                },
                                enabled = !uiState.isGenerating,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("ai_generate_button")
                            ) {
                                if (uiState.isGenerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Generating & Auditing...")
                                } else {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Generate ${uiState.targetCount} Verified MCQs")
                                }
                            }

                            OutlinedButton(
                                onClick = { showManualDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_manual_question_button")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Question Manually (or Authentic Past)")
                            }
                        }
                    }
                }
            } else {
                if (uiState.isGenerating) {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                Column {
                                    Text("AI provider is drafting MCQs...", style = MaterialTheme.typography.titleSmall)
                                    Text("Checking distractor categories and factual support.", style = MaterialTheme.typography.bodySmall, color = ext.mutedText)
                                }
                            }
                        }
                    }
                }

                if (uiState.reviewDrafts.isEmpty() && !uiState.isGenerating) {
                    item {
                        EmptyStateView(
                            icon = Icons.Outlined.FactCheck,
                            title = "Review Queue is empty",
                            description = "Only approved questions enter your Question Bank. Generate MCQs from scanned book pages or notes to inspect, audit, edit, and approve them here.",
                            actionLabel = "Go to Generate",
                            onAction = { activeTab = 0 },
                            modifier = Modifier.widthIn(max = 720.dp)
                        )
                    }
                } else if (uiState.reviewDrafts.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${uiState.reviewDrafts.size} Draft(s) Pending",
                                style = MaterialTheme.typography.titleMedium
                            )
                            TextButton(
                                onClick = onApproveAll,
                                modifier = Modifier.testTag("approve_all_drafts_button")
                            ) {
                                Text("Approve All")
                            }
                        }
                    }
                    items(uiState.reviewDrafts, key = { it.id }) { draft ->
                        ReviewDraftCard(
                            draft = draft,
                            isBusy = uiState.verifyingDraftId == draft.id,
                            onApprove = { onApproveDraft(draft) },
                            onEdit = { editingDraft = draft },
                            onReverify = { onReverify(draft) },
                            onRegenerate = { onRegenerate(draft) },
                            onReject = { onRejectDraft(draft.id) }
                        )
                    }
                }
            }
        }
    }

    editingDraft?.let { draft ->
        EditDraftDialog(
            draft = draft,
            onDismiss = { editingDraft = null },
            onSave = { updated ->
                onUpdateDraft(updated)
                editingDraft = null
            }
        )
    }

    if (showManualDialog) {
        ManualQuestionDialog(
            defaultUni = uiState.targetUniversity,
            defaultUnit = uiState.targetUnit,
            onDismiss = { showManualDialog = false },
            onSave = { qText, a, b, c, d, correct, exp, uni, unit, subj, topic, cycle, origin, srcName, srcUrl, origNum ->
                onSaveManualQuestion(qText, a, b, c, d, correct, exp, uni, unit, subj, topic, cycle, origin, srcName, srcUrl, origNum)
                showManualDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewDraftCard(
    draft: GeneratedMcqDraft,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onEdit: () -> Unit,
    onReverify: () -> Unit,
    onRegenerate: () -> Unit,
    onReject: () -> Unit
) {
    val ext = TestYourselfColors.extended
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
                VerificationBadge(status = draft.verificationStatus)
                StatusPill(
                    label = "${draft.validationChecks.passedCount}/8 CHECKS",
                    contentColor = if (draft.validationChecks.passedCount >= 7) ext.success else ext.warning,
                    containerColor = if (draft.validationChecks.passedCount >= 7) ext.successContainer else ext.warningContainer
                )
                StatusPill(
                    label = draft.subject.uppercase(),
                    contentColor = MaterialTheme.colorScheme.secondary,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Text(
                text = draft.questionText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            listOf("A" to draft.optionA, "B" to draft.optionB, "C" to draft.optionC, "D" to draft.optionD).forEach { (letter, text) ->
                val isCorrect = draft.correctOption == letter
                Surface(
                    color = if (isCorrect) ext.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, if (isCorrect) ext.success.copy(alpha = 0.45f) else ext.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$letter) $text",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isCorrect) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isCorrect) ext.success else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (draft.explanation.isNotBlank()) {
                Text(
                    text = "Explanation: ${draft.explanation}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (draft.verificationNote.isNotBlank()) {
                Text(
                    text = "Audit: ${draft.verificationNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.warning
                )
            }

            if (draft.handwrittenWarning.isNotBlank()) {
                Text(
                    text = "Handwritten caution: ${draft.handwrittenWarning}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.warning
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(onClick = onApprove, enabled = !isBusy) {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Approve")
                }
                Row {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = onReverify) {
                            Icon(Icons.Outlined.FactCheck, contentDescription = "Re-verify answer", tint = ext.info)
                        }
                        IconButton(onClick = onRegenerate) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Regenerate MCQ")
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit draft")
                    }
                    IconButton(onClick = onReject) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Reject draft", tint = ext.danger)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditDraftDialog(
    draft: GeneratedMcqDraft,
    onDismiss: () -> Unit,
    onSave: (GeneratedMcqDraft) -> Unit
) {
    var qText by remember { mutableStateOf(draft.questionText) }
    var a by remember { mutableStateOf(draft.optionA) }
    var b by remember { mutableStateOf(draft.optionB) }
    var c by remember { mutableStateOf(draft.optionC) }
    var d by remember { mutableStateOf(draft.optionD) }
    var correct by remember { mutableStateOf(draft.correctOption) }
    var exp by remember { mutableStateOf(draft.explanation) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Draft MCQ") },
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
                        FilterChip(
                            selected = correct == opt,
                            onClick = { correct = opt },
                            label = { Text(opt) }
                        )
                    }
                }
                OutlinedTextField(exp, { exp = it }, label = { Text("Explanation") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    draft.copy(
                        questionText = qText.trim(),
                        optionA = a.trim(),
                        optionB = b.trim(),
                        optionC = c.trim(),
                        optionD = d.trim(),
                        correctOption = correct,
                        explanation = exp.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualQuestionDialog(
    defaultUni: UniversityCode,
    defaultUnit: String,
    onDismiss: () -> Unit,
    onSave: (
        String, String, String, String, String, String, String,
        UniversityCode, String, String, String, String, QuestionOrigin, String, String, Int?
    ) -> Unit
) {
    var qText by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    var d by remember { mutableStateOf("") }
    var correct by remember { mutableStateOf("A") }
    var exp by remember { mutableStateOf("") }
    var uni by remember { mutableStateOf(defaultUni) }
    var unit by remember { mutableStateOf(defaultUnit) }
    var subject by remember { mutableStateOf("General Knowledge") }
    var topic by remember { mutableStateOf("General") }
    var cycle by remember { mutableStateOf("2025-26") }
    var origin by remember { mutableStateOf(QuestionOrigin.USER_CREATED) }
    var sourceName by remember { mutableStateOf("") }
    var sourceUrl by remember { mutableStateOf("") }
    var origNum by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Verified Question") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Origin", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(QuestionOrigin.USER_CREATED, QuestionOrigin.AUTHENTIC_PAST, QuestionOrigin.SCANNED_EXTRACTED).forEach { o ->
                        FilterChip(selected = origin == o, onClick = { origin = o }, label = { Text(o.displayLabel) })
                    }
                }
                OutlinedTextField(qText, { qText = it }, label = { Text("Question Stem *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(a, { a = it }, label = { Text("Option A *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(b, { b = it }, label = { Text("Option B *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(c, { c = it }, label = { Text("Option C *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(d, { d = it }, label = { Text("Option D *") }, modifier = Modifier.fillMaxWidth())
                Text("Correct Option", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("A", "B", "C", "D").forEach { opt ->
                        FilterChip(selected = correct == opt, onClick = { correct = opt }, label = { Text(opt) })
                    }
                }
                OutlinedTextField(exp, { exp = it }, label = { Text("Explanation") }, modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    UniversityCode.entries.forEach { u ->
                        FilterChip(selected = uni == u, onClick = { uni = u }, label = { Text(u.shortName) })
                    }
                }
                OutlinedTextField(unit, { unit = it }, label = { Text("Unit (e.g. A Unit, B Unit, C Unit)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(subject, { subject = it }, label = { Text("Subject") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(topic, { topic = it }, label = { Text("Topic") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(cycle, { cycle = it }, label = { Text("Admission Cycle (e.g. 2024-25)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(origNum, { origNum = it.filter(Char::isDigit) }, label = { Text("Original Question # (optional)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(sourceName, { sourceName = it }, label = { Text("Source Publication / Booklet") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(sourceUrl, { sourceUrl = it }, label = { Text("Source URL (optional)") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = qText.isNotBlank() && a.isNotBlank() && b.isNotBlank() && c.isNotBlank() && d.isNotBlank(),
                onClick = {
                    onSave(qText, a, b, c, d, correct, exp, uni, unit, subject, topic, cycle, origin, sourceName, sourceUrl, origNum.toIntOrNull())
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
