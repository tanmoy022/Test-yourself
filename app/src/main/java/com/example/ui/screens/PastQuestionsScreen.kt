package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ArchiveStatusEntity
import com.example.data.model.ArchiveStatus
import com.example.data.model.ExamRuleSpec
import com.example.data.model.UniversityCode
import com.example.ui.components.ArchiveStatusBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TestYourselfColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PastQuestionsScreen(
    archiveStatuses: List<ArchiveStatusEntity>,
    officialRules: List<ExamRuleSpec>,
    onImportAuthenticJson: (Uri) -> Unit,
    onNavigateToScanner: () -> Unit,
    onStartPaperMock: (ExamRuleSpec) -> Unit,
    contentPadding: PaddingValues
) {
    val ext = TestYourselfColors.extended
    var activeTab by remember { mutableIntStateOf(0) }
    var uniFilter by remember { mutableStateOf<UniversityCode?>(null) }

    val jsonPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportAuthenticJson(uri)
    }

    val filteredArchive = archiveStatuses.filter { uniFilter == null || it.university == uniFilter?.name }
    val filteredRules = officialRules.filter { uniFilter == null || it.university == uniFilter }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = contentPadding.calculateTopPadding() + 8.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text("Past Archive & Rules", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Transparent 5-year CU & GST coverage (2021-22 to 2025-26)",
                style = MaterialTheme.typography.bodySmall,
                color = ext.mutedText
            )
        }

        Spacer(Modifier.height(8.dp))

        PrimaryTabRow(selectedTabIndex = activeTab) {
            Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("5-Year Archive") })
            Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Official Rules") })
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
            // Authenticity Guarantee Banner
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    containerColor = ext.infoContainer,
                    borderColor = ext.info.copy(alpha = 0.35f)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = ext.info, modifier = Modifier.size(18.dp))
                            Text("Zero-Fabrication Authenticity Policy", style = MaterialTheme.typography.titleSmall, color = ext.info)
                        }
                        Text(
                            "No past-year exam questions are invented or silently replaced with AI questions. Cycles show NOT AVAILABLE until you scan or import verified official papers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { jsonPicker.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.testTag("import_authentic_json_button")
                            ) {
                                Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import JSON")
                            }
                            OutlinedButton(onClick = onNavigateToScanner) {
                                Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Paper")
                            }
                        }
                    }
                }
            }

            // University Filter
            item {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(selected = uniFilter == null, onClick = { uniFilter = null }, label = { Text("All Universities") })
                    FilterChip(selected = uniFilter == UniversityCode.CU, onClick = { uniFilter = UniversityCode.CU }, label = { Text("CU (B, C)") })
                    FilterChip(selected = uniFilter == UniversityCode.GST, onClick = { uniFilter = UniversityCode.GST }, label = { Text("GST (A, B, C)") })
                }
            }

            if (activeTab == 0) {
                items(filteredArchive, key = { it.id }) { row ->
                    val status = ArchiveStatus.fromName(row.status)
                    val matchingRule = officialRules.firstOrNull {
                        it.university.name == row.university && it.unit == row.unit && it.examCycle == row.examCycle
                    }
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${UniversityCode.fromName(row.university).shortName} • ${row.unit} • ${row.examCycle}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                ArchiveStatusBadge(status = status)
                            }
                            Text(
                                text = "Verified Authentic Questions: ${row.verifiedQuestionsCount} / ${row.expectedQuestions}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = row.sourceNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.mutedText
                            )
                            Text(
                                text = "Official reference: ${row.officialSourceUrl}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.info
                            )
                            if (matchingRule != null && row.verifiedQuestionsCount > 0) {
                                Button(onClick = { onStartPaperMock(matchingRule) }) {
                                    Text(if (status == ArchiveStatus.COMPLETE) "Start Complete Paper" else "Start Partial Paper (${row.verifiedQuestionsCount} Q)")
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredRules, key = { it.id }) { rule ->
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Outlined.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "${rule.university.shortName} ${rule.unit} (${rule.examCycle})",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                StatusPill(
                                    label = rule.examFormat,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            }
                            Text(rule.unitTitle, style = MaterialTheme.typography.bodySmall, color = ext.mutedText)
                            Text(
                                text = "${rule.totalQuestions} MCQs • ${rule.totalMarks} Marks • ${rule.durationMinutes} min • +${rule.marksPerCorrect} / -${rule.negativeMarkPerWrong} • Pass: ${rule.overallPassMark}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            rule.distributions.forEach { d ->
                                Text(
                                    text = "• ${d.subject}: ${d.questionCount} marks" +
                                        (if (d.sectionPassMark != null) " (min pass: ${d.sectionPassMark})" else "") +
                                        (if (d.note.isNotBlank()) " — ${d.note}" else ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = rule.verifiedCycleNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.info
                            )
                            Text(
                                text = "Source: ${rule.officialSourceName} (${rule.officialSourceUrl})",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.mutedText
                            )
                        }
                    }
                }
            }
        }
    }
}
