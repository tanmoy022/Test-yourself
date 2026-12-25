package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.OutlinedFlag
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.QuestionOrigin
import com.example.ui.components.GlassCard
import com.example.ui.components.OriginBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TestYourselfColors
import com.example.ui.viewmodel.ExamSessionState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamScreen(
    session: ExamSessionState,
    onSelectAnswer: (Long, String) -> Unit,
    onToggleReview: (Long) -> Unit,
    onJumpToQuestion: (Int) -> Unit,
    onSubmitExam: () -> Unit,
    onExitAndKeepDraft: () -> Unit
) {
    val ext = TestYourselfColors.extended
    var showSubmitDialog by remember { mutableStateOf(false) }
    var showNavigatorDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler { showExitDialog = true }

    val question = session.questions.getOrNull(session.currentIndex)
    if (question == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text("No active question loaded.", color = MaterialTheme.colorScheme.onBackground)
        }
        return
    }

    val selectedOption = session.answers[question.id]
    val isMarked = question.id in session.markedForReview
    val mins = session.remainingSeconds / 60
    val secs = session.remainingSeconds % 60
    val timeText = "%02d:%02d".format(mins, secs)
    val isLowTime = session.remainingSeconds <= 60
    val progress = if (session.totalAllowedSeconds > 0) {
        session.remainingSeconds.toFloat() / session.totalAllowedSeconds.toFloat()
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Exam Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Answered ${session.answers.size}/${session.questions.size} • Marked ${session.markedForReview.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                    }
                    Surface(
                        color = if (isLowTime) ext.dangerContainer else MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, (if (isLowTime) ext.danger else MaterialTheme.colorScheme.primary).copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Timer,
                                contentDescription = "Countdown timer",
                                tint = if (isLowTime) ext.danger else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (isLowTime) ext.danger else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("exam_timer_text")
                            )
                        }
                    }
                    IconButton(
                        onClick = { showNavigatorDialog = true },
                        modifier = Modifier.testTag("exam_navigator_button")
                    ) {
                        Icon(Icons.Outlined.GridView, contentDescription = "Question navigator")
                    }
                }
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = if (isLowTime) ext.danger else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Scrollable Question Body (NEVER reveals correct answer!)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Q${session.currentIndex + 1} / ${session.questions.size}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                        OriginBadge(origin = QuestionOrigin.fromName(question.origin))
                    }
                    IconButton(
                        onClick = { onToggleReview(question.id) },
                        modifier = Modifier.testTag("exam_mark_review_button")
                    ) {
                        Icon(
                            imageVector = if (isMarked) Icons.Outlined.Flag else Icons.Outlined.OutlinedFlag,
                            contentDescription = "Mark for review",
                            tint = if (isMarked) ext.warning else ext.mutedText
                        )
                    }
                }

                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = question.subject,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = question.questionText,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                listOf(
                    "A" to question.optionA,
                    "B" to question.optionB,
                    "C" to question.optionC,
                    "D" to question.optionD
                ).forEach { (letter, text) ->
                    val isSelected = selectedOption == letter
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectAnswer(question.id, letter) }
                            .testTag("exam_option_$letter"),
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (session.rule != null) {
                    Text(
                        text = "Official rule active: +${session.rule.marksPerCorrect} correct • -${session.rule.negativeMarkPerWrong} wrong • Tap selected option to clear",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.mutedText
                    )
                }
            }
        }

        // Bottom Controls
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.cardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onJumpToQuestion(session.currentIndex - 1) },
                    enabled = session.currentIndex > 0,
                    modifier = Modifier.testTag("exam_prev_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Prev")
                }

                Button(
                    onClick = { showSubmitDialog = true },
                    modifier = Modifier.testTag("exam_submit_button")
                ) {
                    Text("Submit")
                }

                OutlinedButton(
                    onClick = { onJumpToQuestion(session.currentIndex + 1) },
                    enabled = session.currentIndex < session.questions.lastIndex,
                    modifier = Modifier.testTag("exam_next_button")
                ) {
                    Text("Next")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
    }

    if (showSubmitDialog) {
        val unanswered = session.questions.size - session.answers.size
        AlertDialog(
            onDismissRequest = { showSubmitDialog = false },
            title = { Text("Submit Examination?") },
            text = {
                Text(
                    "Answered: ${session.answers.size}\nUnanswered: $unanswered\nMarked for Review: ${session.markedForReview.size}\n\nYou cannot change answers after submitting."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showSubmitDialog = false
                    onSubmitExam()
                }) { Text("Confirm Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showSubmitDialog = false }) { Text("Continue Exam") }
            }
        )
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("Pause Examination?") },
            text = { Text("Your progress and remaining timer are saved locally so you can resume from the Home screen.") },
            confirmButton = {
                Button(onClick = {
                    showExitDialog = false
                    onExitAndKeepDraft()
                }) { Text("Save & Exit") }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) { Text("Keep Testing") }
            }
        )
    }

    if (showNavigatorDialog) {
        AlertDialog(
            onDismissRequest = { showNavigatorDialog = false },
            title = { Text("Question Navigator") },
            text = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    session.questions.forEachIndexed { idx, q ->
                        val answered = session.answers.containsKey(q.id)
                        val marked = q.id in session.markedForReview
                        val current = idx == session.currentIndex
                        val bg = when {
                            marked -> ext.warningContainer
                            answered -> ext.successContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val fg = when {
                            marked -> ext.warning
                            answered -> ext.success
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable {
                                    onJumpToQuestion(idx)
                                    showNavigatorDialog = false
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = bg,
                            border = BorderStroke(
                                if (current) 2.dp else 1.dp,
                                if (current) MaterialTheme.colorScheme.primary else fg.copy(alpha = 0.35f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = fg
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNavigatorDialog = false }) { Text("Close") }
            }
        )
    }
}
