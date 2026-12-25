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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ArchiveStatusEntity
import com.example.data.model.ArchiveStatus
import com.example.data.model.DurationMode
import com.example.data.model.ExamRuleSpec
import com.example.data.model.MockSourceMode
import com.example.data.model.ScoringEngine
import com.example.data.model.UniversityCode
import com.example.ui.components.ArchiveStatusBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TestYourselfColors
import com.example.ui.viewmodel.CustomMockConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MockTestsHubScreen(
    config: CustomMockConfig,
    officialRules: List<ExamRuleSpec>,
    archiveStatuses: List<ArchiveStatusEntity>,
    approvedCount: Int,
    notice: String?,
    onClearNotice: () -> Unit,
    onUpdateUniversity: (UniversityCode) -> Unit,
    onUpdateUnit: (String) -> Unit,
    onUpdateCycle: (String) -> Unit,
    onUpdateSubject: (String) -> Unit,
    onUpdateQuestionCount: (Int) -> Unit,
    onUpdateSourceMode: (MockSourceMode) -> Unit,
    onUpdateDurationMode: (DurationMode) -> Unit,
    onUpdateManualMinutes: (Int) -> Unit,
    onStartCustomMock: (ExamRuleSpec) -> Unit,
    onStartPaperMock: (ExamRuleSpec) -> Unit,
    onStartAiPractice: (ExamRuleSpec, Int) -> Unit,
    onNavigateToArchive: () -> Unit,
    onNavigateToAiGenerator: () -> Unit,
    contentPadding: PaddingValues
) {
    val ext = TestYourselfColors.extended
    var activeTab by remember { mutableIntStateOf(2) } // Open Custom Builder by default for quick interaction

    val availableUnits = when (config.selectedUniversity) {
        UniversityCode.CU -> listOf("B Unit", "C Unit")
        UniversityCode.GST -> listOf("A Unit", "B Unit", "C Unit")
        UniversityCode.GENERAL -> listOf("B Unit")
    }
    val selectedRule = officialRules.firstOrNull {
        it.university == config.selectedUniversity &&
            it.unit == config.selectedUnit &&
            it.examCycle == config.selectedCycle
    } ?: officialRules.firstOrNull {
        it.university == config.selectedUniversity && it.unit == config.selectedUnit
    } ?: officialRules.firstOrNull()

    val availableSubjects = listOf("All Subjects") + (selectedRule?.distributions?.map { it.subject } ?: emptyList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = contentPadding.calculateTopPadding() + 8.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text("Mock Tests", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Separate authentic past tests, AI practice & custom builder",
                style = MaterialTheme.typography.bodySmall,
                color = ext.mutedText
            )
        }

        Spacer(Modifier.height(8.dp))

        PrimaryTabRow(selectedTabIndex = activeTab) {
            Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Past Papers") })
            Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("AI Practice") })
            Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("Custom Test") })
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
            if (notice != null) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp),
                        containerColor = ext.warningContainer,
                        borderColor = ext.warning.copy(alpha = 0.45f)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = ext.warning)
                            Spacer(Modifier.width(10.dp))
                            Text(notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            TextButton(onClick = onClearNotice) { Text("OK") }
                        }
                    }
                }
            }

            when (activeTab) {
                0 -> {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp),
                            containerColor = ext.infoContainer,
                            borderColor = ext.info.copy(alpha = 0.35f)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("Authentic Past Paper Rule", style = MaterialTheme.typography.titleSmall, color = ext.info)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Ready-made past mocks ONLY use verified authentic questions. Incomplete papers are labeled PARTIAL and unavailable papers never substitute AI questions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    items(archiveStatuses.take(15), key = { it.id }) { arch ->
                        val status = ArchiveStatus.fromName(arch.status)
                        val rule = officialRules.firstOrNull {
                            it.university.name == arch.university && it.unit == arch.unit && it.examCycle == arch.examCycle
                        }
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${UniversityCode.fromName(arch.university).shortName} ${arch.unit} • ${arch.examCycle}", style = MaterialTheme.typography.titleSmall)
                                        ArchiveStatusBadge(status = status)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "${arch.verifiedQuestionsCount}/${arch.expectedQuestions} verified authentic",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.mutedText
                                    )
                                }
                                if (arch.verifiedQuestionsCount > 0 && rule != null) {
                                    Button(onClick = { onStartPaperMock(rule) }) { Text("Start") }
                                } else {
                                    OutlinedButton(onClick = onNavigateToArchive) { Text("Import") }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text("AI Practice Tests (Clearly Separated)", style = MaterialTheme.typography.titleMedium)
                                }
                                Text(
                                    "Generated from your scanned notes and approved Question Bank. Uses official CU or GST scoring rules without claiming to be past exam papers.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ext.mutedText
                                )
                                Text(
                                    "Available approved questions: $approvedCount",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val cuRule = officialRules.firstOrNull { it.university == UniversityCode.CU && it.unit == "B Unit" }
                                    val gstRule = officialRules.firstOrNull { it.university == UniversityCode.GST && it.unit == "A Unit" }
                                    if (cuRule != null) {
                                        Button(
                                            onClick = { onStartAiPractice(cuRule, 15) },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("CU B-Unit (15 Q)") }
                                    }
                                    if (gstRule != null) {
                                        OutlinedButton(
                                            onClick = { onStartAiPractice(gstRule, 15) },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("GST A-Unit (15 Q)") }
                                    }
                                }
                                TextButton(onClick = onNavigateToAiGenerator) {
                                    Text("Need more questions? Open AI Generator →")
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Build Custom Mock Test", style = MaterialTheme.typography.titleLarge)

                                Text("University / System", style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(UniversityCode.CU, UniversityCode.GST).forEach { uni ->
                                        FilterChip(
                                            selected = config.selectedUniversity == uni,
                                            onClick = { onUpdateUniversity(uni) },
                                            label = { Text(uni.displayName) },
                                            modifier = Modifier.testTag("mock_uni_${uni.name.lowercase()}")
                                        )
                                    }
                                }

                                Text("Unit", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    availableUnits.forEach { unit ->
                                        FilterChip(
                                            selected = config.selectedUnit == unit,
                                            onClick = { onUpdateUnit(unit) },
                                            label = { Text(unit) }
                                        )
                                    }
                                }

                                Text("Official Rule Cycle", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("2025-26", "2024-25", "2023-24", "2022-23", "2021-22").forEach { cycle ->
                                        FilterChip(
                                            selected = config.selectedCycle == cycle,
                                            onClick = { onUpdateCycle(cycle) },
                                            label = { Text(cycle) }
                                        )
                                    }
                                }

                                Text("Subject Filter", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    availableSubjects.forEach { subj ->
                                        FilterChip(
                                            selected = config.selectedSubject == subj,
                                            onClick = { onUpdateSubject(subj) },
                                            label = { Text(subj) }
                                        )
                                    }
                                }

                                Text("Question Source", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MockSourceMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = config.sourceMode == mode,
                                            onClick = { onUpdateSourceMode(mode) },
                                            label = { Text(mode.displayLabel) }
                                        )
                                    }
                                }

                                Column {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Number of Questions", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${config.questionCount} Q",
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Slider(
                                        value = config.questionCount.toFloat(),
                                        onValueChange = { onUpdateQuestionCount(it.toInt()) },
                                        valueRange = 5f..100f,
                                        steps = 18
                                    )
                                }

                                Text("Test Duration Mode", style = MaterialTheme.typography.titleSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DurationMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = config.durationMode == mode,
                                            onClick = { onUpdateDurationMode(mode) },
                                            label = { Text(mode.displayLabel) }
                                        )
                                    }
                                }

                                if (config.durationMode == DurationMode.MANUAL_PRACTICE) {
                                    Column {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Manual Override (Practice Only)", style = MaterialTheme.typography.bodySmall, color = ext.warning)
                                            Text("${config.manualDurationMinutes} min", style = MaterialTheme.typography.labelMedium)
                                        }
                                        Slider(
                                            value = config.manualDurationMinutes.toFloat(),
                                            onValueChange = { onUpdateManualMinutes(it.toInt()) },
                                            valueRange = 1f..120f
                                        )
                                    }
                                }

                                if (selectedRule != null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        shape = MaterialTheme.shapes.medium,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Outlined.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                Text(
                                                    "Official Rule Calculation (${selectedRule.university.shortName} ${selectedRule.unit})",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Text(
                                                text = if (config.durationMode == DurationMode.OFFICIAL_AUTO) {
                                                    ScoringEngine.formatDurationFormula(selectedRule, config.questionCount)
                                                } else {
                                                    "Manual practice override: ${config.manualDurationMinutes} min (marking still uses official +${selectedRule.marksPerCorrect} / -${selectedRule.negativeMarkPerWrong})"
                                                },
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Marking: +${selectedRule.marksPerCorrect} correct • -${selectedRule.negativeMarkPerWrong} wrong • 0 unanswered • Pass: ${selectedRule.overallPassMark}/${selectedRule.totalMarks}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ext.mutedText
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = { onStartCustomMock(selectedRule) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("start_custom_mock_button")
                                    ) {
                                        Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Start Custom Mock Test")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
