package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.TestAttemptEntity
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.HorizontalBarMetric
import com.example.ui.components.MetricCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TestYourselfColors
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryAndAnalyticsScreen(
    attempts: List<TestAttemptEntity>,
    showAnalyticsHeader: Boolean,
    onOpenAttempt: (TestAttemptEntity) -> Unit,
    onDeleteAttempt: (Long) -> Unit,
    onGoToMocks: () -> Unit,
    contentPadding: PaddingValues
) {
    val ext = TestYourselfColors.extended
    val formatter = remember { SimpleDateFormat("dd MMM yyyy • hh:mm a", Locale.getDefault()) }

    val subjectTotals = remember(attempts) {
        val map = linkedMapOf<String, Pair<Int, Int>>() // subject -> (correct, total)
        attempts.forEach { attempt ->
            runCatching {
                val arr = JSONArray(attempt.subjectBreakdownJson)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val subj = o.optString("subject").ifBlank { "General" }
                    val c = o.optInt("correct")
                    val t = o.optInt("total")
                    val prev = map[subj] ?: (0 to 0)
                    map[subj] = (prev.first + c) to (prev.second + t)
                }
            }
        }
        map.entries.map { (subj, pair) ->
            val pct = if (pair.second > 0) (pair.first * 100f) / pair.second else 0f
            Triple(subj, pair, pct)
        }.sortedByDescending { it.second.second }
    }

    val avgAccuracy = remember(attempts) {
        if (attempts.isEmpty()) 0.0 else attempts.map { it.accuracyPercent }.average()
    }
    val bestScore = remember(attempts) {
        attempts.maxOfOrNull { it.obtainedMarks } ?: 0.0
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
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Text(
                    text = if (showAnalyticsHeader) "Performance Analysis" else "Test History",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Computed strictly from your real completed mock tests",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText
                )
            }
        }

        if (attempts.isEmpty()) {
            item {
                EmptyStateView(
                    icon = if (showAnalyticsHeader) Icons.Outlined.Analytics else Icons.Outlined.History,
                    title = "No mock tests completed yet",
                    description = "Take a Custom or Official Mock Test to generate real accuracy charts, negative marking breakdowns, and historical comparisons.",
                    actionLabel = "Start a Mock Test",
                    onAction = onGoToMocks,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricCard(
                        value = "${"%.1f".format(avgAccuracy)}%",
                        label = "Avg Accuracy",
                        icon = Icons.Outlined.Analytics,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        value = "$bestScore",
                        label = "Best Score",
                        icon = Icons.Outlined.History,
                        accent = ext.success,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (attempts.size >= 2) {
                item {
                    val chronological = attempts.take(10).reversed()
                    val lineColor = MaterialTheme.colorScheme.primary
                    val gridColor = ext.cardBorder
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Accuracy Trend (Last ${chronological.size} Tests)", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(12.dp))
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                            ) {
                                listOf(0.25f, 0.5f, 0.75f).forEach { yFrac ->
                                    val y = size.height * yFrac
                                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                                }
                                val path = Path()
                                chronological.forEachIndexed { i, attempt ->
                                    val x = if (chronological.size == 1) size.width / 2f
                                    else (i.toFloat() / (chronological.size - 1)) * size.width
                                    val y = size.height - ((attempt.accuracyPercent.toFloat().coerceIn(0f, 100f) / 100f) * size.height)
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(x, y))
                                }
                                drawPath(path = path, color = lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
                            }
                        }
                    }
                }
            }

            if (subjectTotals.isNotEmpty()) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Cumulative Subject Accuracy", style = MaterialTheme.typography.titleMedium)
                            subjectTotals.forEach { (subj, pair, pct) ->
                                HorizontalBarMetric(
                                    label = "$subj (${pair.first}/${pair.second})",
                                    valueLabel = "${"%.1f".format(pct)}%",
                                    fraction = pct / 100f,
                                    barColor = when {
                                        pct >= 75f -> ext.success
                                        pct >= 45f -> ext.warning
                                        else -> ext.danger
                                    }
                                )
                            }
                        }
                    }
                }
            }

            items(attempts, key = { it.id }) { attempt ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .clickable { onOpenAttempt(attempt) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(attempt.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = formatter.format(Date(attempt.submittedAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.mutedText
                            )
                            Text(
                                text = "${attempt.correctCount}✓  ${attempt.wrongCount}✗  ${attempt.unansweredCount}— • ${attempt.accuracyPercent}% • -${attempt.negativePenalty} neg",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${attempt.obtainedMarks}/${attempt.maxPossibleMarks}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconButton(onClick = { onDeleteAttempt(attempt.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete attempt", tint = ext.danger)
                        }
                    }
                }
            }
        }
    }
}
