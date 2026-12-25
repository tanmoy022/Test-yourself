package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.QuestionOrigin
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.HorizontalBarMetric
import com.example.ui.components.OriginBadge
import com.example.ui.components.ScoreRingChart
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TestYourselfColors
import com.example.ui.viewmodel.LoadedAttemptResult

@Composable
fun ResultScreen(
    result: LoadedAttemptResult?,
    onGoHome: () -> Unit,
    onTakeAnotherMock: () -> Unit,
    contentPadding: PaddingValues
) {
    val ext = TestYourselfColors.extended

    if (result == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            EmptyStateView(
                icon = Icons.Outlined.Quiz,
                title = "No exam result selected",
                description = "Complete a mock test or open a previous attempt from Test History.",
                actionLabel = "Go to Mock Tests",
                onAction = onTakeAnotherMock
            )
        }
        return
    }

    val attempt = result.attempt
    val score = result.score
    val ratio = if (score.maxPossibleMarks > 0) (score.obtainedMarks / score.maxPossibleMarks).toFloat().coerceIn(0f, 1f) else 0f
    val ringColor = when {
        score.passedOverall == true -> ext.success
        score.passedOverall == false -> ext.danger
        else -> MaterialTheme.colorScheme.primary
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Text("Result & Analysis", style = MaterialTheme.typography.headlineMedium)
                Text(attempt.title, style = MaterialTheme.typography.bodySmall, color = ext.mutedText)
            }
        }

        // Score Summary Card
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ScoreRingChart(
                        progress = ratio,
                        centerLabel = "${score.obtainedMarks}",
                        subLabel = "OF ${score.maxPossibleMarks}",
                        accentColor = ringColor
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (attempt.autoSubmitted) {
                            StatusPill("AUTO-SUBMITTED", ext.warning, ext.warningContainer)
                        }
                        if (score.passedOverall == true) {
                            StatusPill("PASSED OVERALL", ext.success, ext.successContainer, Icons.Outlined.CheckCircle)
                        } else if (score.passedOverall == false) {
                            StatusPill("BELOW PASS MARK", ext.danger, ext.dangerContainer)
                        } else {
                            StatusPill("CUSTOM PRACTICE", ext.info, ext.infoContainer)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatMini("Correct", "${score.correctCount}", ext.success)
                        StatMini("Wrong", "${score.wrongCount}", ext.danger)
                        StatMini("Skipped", "${score.unansweredCount}", ext.mutedText)
                        StatMini("Accuracy", "${score.accuracyPercent}%", MaterialTheme.colorScheme.primary)
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Positive: +${score.positiveMarks}  •  Negative Deduction: -${score.negativePenalty}  •  Rule: +${score.marksPerCorrectUsed} / -${score.negativePerWrongUsed}  •  Time: ${attempt.timeTakenSeconds / 60}m ${attempt.timeTakenSeconds % 60}s",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onGoHome, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Home, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Home")
                        }
                        Button(onClick = onTakeAnotherMock, modifier = Modifier.weight(1f)) {
                            Text("New Mock Test")
                        }
                    }
                }
            }
        }

        // Subject-wise Performance
        if (score.subjectBreakdown.isNotEmpty()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Subject-Wise Performance", style = MaterialTheme.typography.titleMedium)
                        score.subjectBreakdown.forEach { sb ->
                            HorizontalBarMetric(
                                label = "${sb.subject} (${sb.correct}/${sb.total})",
                                valueLabel = "${sb.obtainedMarks}/${sb.maxMarks} • ${sb.accuracyPercent}%",
                                fraction = (sb.accuracyPercent / 100.0).toFloat(),
                                barColor = when {
                                    sb.accuracyPercent >= 75 -> ext.success
                                    sb.accuracyPercent >= 45 -> ext.warning
                                    else -> ext.danger
                                }
                            )
                        }
                    }
                }
            }
        }

        // Question-wise Explanations
        item {
            SectionHeader(
                title = "Answer Review (${result.snapshots.size})",
                subtitle = "Detailed explanations and origin tags",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            )
        }

        itemsIndexed(result.snapshots) { idx, snap ->
            val isCorrect = snap.selectedOption?.equals(snap.correctOption, ignoreCase = true) == true
            val isSkipped = snap.selectedOption.isNullOrBlank()
            val statusColor = when {
                isSkipped -> ext.mutedText
                isCorrect -> ext.success
                else -> ext.danger
            }

            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                borderColor = statusColor.copy(alpha = 0.45f)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Q${idx + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            OriginBadge(origin = QuestionOrigin.fromName(snap.origin))
                        }
                        Text(
                            text = when {
                                isSkipped -> "SKIPPED"
                                isCorrect -> "CORRECT"
                                else -> "WRONG (${snap.selectedOption})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                    Text(snap.questionText, style = MaterialTheme.typography.titleMedium)
                    listOf("A" to snap.optionA, "B" to snap.optionB, "C" to snap.optionC, "D" to snap.optionD).forEach { (k, v) ->
                        val isAns = snap.correctOption.equals(k, true)
                        val isUserWrong = snap.selectedOption.equals(k, true) && !isAns
                        val bg = when {
                            isAns -> ext.successContainer
                            isUserWrong -> ext.dangerContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val fg = when {
                            isAns -> ext.success
                            isUserWrong -> ext.danger
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                        Surface(
                            color = bg,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, fg.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "$k) $v",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (isAns) FontWeight.SemiBold else FontWeight.Normal),
                                color = fg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (snap.explanation.isNotBlank()) {
                        Text(
                            text = "Explanation: ${snap.explanation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMini(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TestYourselfColors.extended.mutedText
        )
    }
}
