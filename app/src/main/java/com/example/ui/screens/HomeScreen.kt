package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ArchiveStatusEntity
import com.example.data.local.DraftExamSessionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.ArchiveStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.MetricCard
import com.example.ui.components.NetworkStatusBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.navigation.Routes
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TestYourselfColors

private data class QuickNavTile(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badge: String? = null
)

@Composable
fun HomeScreen(
    themeMode: AppThemeMode,
    isOnline: Boolean,
    approvedCount: Int,
    authenticPastCount: Int,
    bookmarkCount: Int,
    attemptCount: Int,
    archiveStatuses: List<ArchiveStatusEntity>,
    recentAttempts: List<TestAttemptEntity>,
    activeDraft: DraftExamSessionEntity?,
    onNavigate: (String) -> Unit,
    onResumeDraft: () -> Unit,
    onDiscardDraft: () -> Unit,
    onOpenAttempt: (TestAttemptEntity) -> Unit,
    contentPadding: PaddingValues
) {
    val ext = TestYourselfColors.extended
    val logoRes = when (themeMode) {
        AppThemeMode.BLACK_WHITE -> R.drawable.ic_logo_bw_1798214083415
        AppThemeMode.BLACK_LAVENDER -> R.drawable.ic_logo_lavender_1798214083593
        AppThemeMode.DARK_BABY_PINK -> R.drawable.ic_logo_pink_1798214084297
    }

    val previewHero = if (LocalInspectionMode.current) painterResource(R.drawable.img_hero_dashboard_1798214084827) else null
    val previewLogo = if (LocalInspectionMode.current) painterResource(logoRes) else null

    val completePapers = archiveStatuses.count { it.status == ArchiveStatus.COMPLETE.name }
    val partialPapers = archiveStatuses.count { it.status == ArchiveStatus.PARTIAL.name }

    val quickTiles = listOf(
        QuickNavTile(Routes.SCANNER, "Smart Scanner", "Multi-page OCR & marks", Icons.Outlined.DocumentScanner),
        QuickNavTile(Routes.AI_GENERATOR, "AI Generator", "Verify & review MCQs", Icons.Outlined.AutoAwesome),
        QuickNavTile(Routes.PAST_QUESTIONS, "Past Archive", "5-year CU & GST status", Icons.Outlined.School, "${archiveStatuses.size} cycles"),
        QuickNavTile(Routes.MOCK_TESTS, "Mock Tests", "Official & AI practice", Icons.Outlined.Quiz),
        QuickNavTile(Routes.QUESTION_BANK, "Question Bank", "$approvedCount approved saved", Icons.Outlined.LibraryBooks),
        QuickNavTile(Routes.MOCK_TESTS, "Custom Test", "Auto official timing", Icons.Outlined.Tune),
        QuickNavTile(Routes.HISTORY, "Test History", "$attemptCount completed", Icons.Outlined.History),
        QuickNavTile(Routes.BOOKMARKS, "Bookmarks", "$bookmarkCount starred", Icons.Outlined.BookmarkBorder),
        QuickNavTile(Routes.ANALYTICS, "Analytics", "Subject accuracy trends", Icons.Outlined.Analytics),
        QuickNavTile(Routes.SETTINGS, "Themes & Updates", "Icons, sync & backup", Icons.Outlined.Settings)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_screen_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Brand Header Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AsyncImage(
                        model = logoRes,
                        contentDescription = "Test Yourself logo",
                        placeholder = previewLogo,
                        error = previewLogo,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Column {
                        Text(
                            text = "Test Yourself",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = themeMode.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                    }
                }
                NetworkStatusBadge(isOnline = isOnline)
            }
        }

        // Hero Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, ext.cardBorder),
                color = MaterialTheme.colorScheme.surface
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = R.drawable.img_hero_dashboard_1798214084827,
                        contentDescription = "Admission prep workspace backdrop",
                        placeholder = previewHero,
                        error = previewHero,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                        ext.heroTint
                                    )
                                )
                            )
                    )
                    Column(modifier = Modifier.padding(20.dp)) {
                        StatusPill(
                            label = "CU • GST OFFICIAL RULES",
                            contentColor = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            icon = Icons.Outlined.Verified
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Scan. Verify.\nMaster Admission.",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Extract questions with offline OCR, update verified admission questions, and practice under real CU & GST exam rules.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onNavigate(Routes.SCANNER) },
                                modifier = Modifier.testTag("hero_scan_button")
                            ) {
                                Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan Pages")
                            }
                            OutlinedButton(
                                onClick = { onNavigate(Routes.MOCK_TESTS) },
                                modifier = Modifier.testTag("hero_mock_button")
                            ) {
                                Text("Mock Tests")
                            }
                        }
                    }
                }
            }
        }

        // Active Exam Draft Resume Banner
        if (activeDraft != null) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    containerColor = ext.warningContainer,
                    borderColor = ext.warning.copy(alpha = 0.45f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = ext.warning)
                            Text(
                                text = "Exam in Progress",
                                style = MaterialTheme.typography.titleSmall,
                                color = ext.warning
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${activeDraft.title} • ${activeDraft.remainingSeconds / 60}m ${activeDraft.remainingSeconds % 60}s left",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onResumeDraft,
                                modifier = Modifier.testTag("resume_exam_button")
                            ) {
                                Text("Resume Exam")
                            }
                            OutlinedButton(onClick = onDiscardDraft) {
                                Text("Discard")
                            }
                        }
                    }
                }
            }
        }

        // KPI Metrics 2x2
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        value = "$approvedCount",
                        label = "Approved Bank",
                        icon = Icons.Outlined.LibraryBooks,
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        value = "$authenticPastCount",
                        label = "Authentic Past",
                        icon = Icons.Outlined.Verified,
                        accent = ext.info,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        value = "$attemptCount",
                        label = "Mocks Taken",
                        icon = Icons.Outlined.Quiz,
                        accent = ext.success,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        value = "$bookmarkCount",
                        label = "Bookmarks",
                        icon = Icons.Outlined.BookmarkBorder,
                        accent = ext.warning,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Transparent 5-Year Archive Pulse
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .clickable { onNavigate(Routes.PAST_QUESTIONS) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "5-Year Archive Coverage (2021-22 to 2025-26)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "CU (B, C) & GST (A, B, C) • $completePapers Complete • $partialPapers Partial • ${archiveStatuses.size - completePapers - partialPapers} Not Imported",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.mutedText
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = "Open past archive",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Workspace Hub Grid
        item {
            SectionHeader(
                title = "Preparation Hub",
                subtitle = "Every tool synced to your active theme",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            )
        }

        items(quickTiles.chunked(2)) { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { tile ->
                    GlassCard(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigate(tile.route) }
                            .testTag("tile_${tile.title.lowercase().replace(" ", "_")}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = tile.icon,
                                        contentDescription = tile.title,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (tile.badge != null) {
                                    Text(
                                        text = tile.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.mutedText
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = tile.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tile.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Recent Test Attempts
        if (recentAttempts.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recent Attempts",
                    actionText = "View All",
                    onActionClick = { onNavigate(Routes.HISTORY) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                )
            }
            items(recentAttempts.take(3)) { attempt ->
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = attempt.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${attempt.correctCount}✓  ${attempt.wrongCount}✗  ${attempt.unansweredCount}— • ${attempt.accuracyPercent}% accuracy",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.mutedText
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${attempt.obtainedMarks}/${attempt.maxPossibleMarks}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
