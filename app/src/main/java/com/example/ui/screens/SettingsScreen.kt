package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ai.AiProviderType
import com.example.data.model.AppThemeMode
import com.example.data.remote.SharedSyncState
import com.example.ui.components.GlassCard
import com.example.ui.components.NetworkStatusBadge
import com.example.ui.theme.BWBackground
import com.example.ui.theme.BWPrimary
import com.example.ui.theme.LavBackground
import com.example.ui.theme.LavPrimary
import com.example.ui.theme.LavSecondary
import com.example.ui.theme.PinkBackground
import com.example.ui.theme.PinkPrimary
import com.example.ui.theme.PinkSecondary
import com.example.ui.theme.TestYourselfColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    themeMode: AppThemeMode,
    syncLauncherIcon: Boolean,
    aiProviderType: AiProviderType,
    isOnline: Boolean,
    approvedCount: Int,
    lastBackupAt: Long,
    sharedSyncState: SharedSyncState,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSetSyncLauncherIcon: (Boolean) -> Unit,
    onSelectAiProvider: (AiProviderType) -> Unit,
    onExportBackup: (Uri) -> Unit,
    onImportBackup: (Uri) -> Unit,
    onSyncSharedQuestions: () -> Unit,
    contentPadding: PaddingValues
) {
    val ext = TestYourselfColors.extended

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) onExportBackup(uri)
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportBackup(uri)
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Settings & Updates", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Themes, shared question updates & local privacy",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText
                    )
                }
                NetworkStatusBadge(isOnline = isOnline)
            }
        }

        // Shared Question Bank Sync (Read-Only, No Account Required)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (sharedSyncState.isOffline) Icons.Outlined.CloudOff else Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            tint = if (sharedSyncState.isOffline) ext.warning else MaterialTheme.colorScheme.primary
                        )
                        Text("Shared Question Database", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Read-only access to centrally curated admission questions. No sign-in or account required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val syncedLabel = if (sharedSyncState.lastSyncedAt > 0L) {
                        "Last updated: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(sharedSyncState.lastSyncedAt))}"
                    } else {
                        "Not synced yet — tap Check for Updates when online."
                    }
                    Text(
                        syncedLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText,
                        modifier = Modifier.testTag("shared_last_updated_text")
                    )
                    if (sharedSyncState.lastSummary.isNotBlank()) {
                        Text(
                            sharedSyncState.lastSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (sharedSyncState.isOffline) {
                        Surface(
                            color = ext.infoContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Offline mode active. Downloaded questions, bookmarks, and mock tests continue working without internet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    if (!sharedSyncState.lastError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("shared_sync_error_banner")
                        ) {
                            Text(
                                text = "Update error: ${sharedSyncState.lastError}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Button(
                        onClick = onSyncSharedQuestions,
                        enabled = !sharedSyncState.isSyncing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("update_shared_questions_button")
                    ) {
                        Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (sharedSyncState.isSyncing) "Checking for Updates..." else "Check for Updates")
                    }
                }
            }
        }

        // Optional AI Integration (OpenRouter-Ready, Zero Embedded Keys)
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Optional AI Integration", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "AI is optional and never blocks the app. Ready for future OpenRouter API integration with zero embedded API keys.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AiProviderType.entries.forEach { provider ->
                        val isSelected = aiProviderType == provider
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectAiProvider(provider) }
                                .testTag("ai_provider_${provider.storageKey}"),
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = provider.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = provider.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.mutedText
                                    )
                                }
                                if (isSelected) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = "Selected AI provider",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3-Theme + Dynamic Launcher Icon Selector
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Theme & Launcher Icon", style = MaterialTheme.typography.titleMedium)
                    }

                    AppThemeMode.entries.forEach { mode ->
                        val isSelected = themeMode == mode
                        val iconRes = when (mode) {
                            AppThemeMode.BLACK_WHITE -> R.drawable.ic_logo_bw_1798214083415
                            AppThemeMode.BLACK_LAVENDER -> R.drawable.ic_logo_lavender_1798214083593
                            AppThemeMode.DARK_BABY_PINK -> R.drawable.ic_logo_pink_1798214084297
                        }
                        val swatchColors = when (mode) {
                            AppThemeMode.BLACK_WHITE -> listOf(BWBackground, Color(0xFF71717A), BWPrimary)
                            AppThemeMode.BLACK_LAVENDER -> listOf(LavBackground, LavSecondary, LavPrimary)
                            AppThemeMode.DARK_BABY_PINK -> listOf(PinkBackground, PinkSecondary, PinkPrimary)
                        }
                        val preview = if (LocalInspectionMode.current) painterResource(iconRes) else null

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTheme(mode) }
                                .testTag("theme_option_${mode.storageKey}"),
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = iconRes,
                                    contentDescription = "${mode.displayName} launcher icon preview",
                                    placeholder = preview,
                                    error = preview,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.mutedText
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        swatchColors.forEach { c ->
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(c)
                                            )
                                        }
                                    }
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = "Selected theme",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sync Dynamic Launcher Icon", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Switches between Black+White, Lavender, and Pink activity aliases.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.mutedText
                            )
                        }
                        Switch(
                            checked = syncLauncherIcon,
                            onCheckedChange = onSetSyncLauncherIcon,
                            modifier = Modifier.testTag("sync_launcher_icon_switch")
                        )
                    }

                    Surface(
                        color = ext.infoContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = ext.info, modifier = Modifier.size(16.dp))
                            Text(
                                "Note: On Android launchers, icon changes may take 2–10 seconds or require returning to the home screen. Default first install icon is Black + White.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Local Database Backup & Restore
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Local Data & Backup (Room)", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Approved questions stored on this device: $approvedCount",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    val backupLabel = if (lastBackupAt > 0L) {
                        "Last export: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(lastBackupAt))}"
                    } else "No local backup exported yet."
                    Text(backupLabel, style = MaterialTheme.typography.bodySmall, color = ext.mutedText)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { exportLauncher.launch("test_yourself_backup.json") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_backup_button")
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_backup_button")
                        ) {
                            Icon(Icons.Outlined.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import JSON")
                        }
                    }
                }
            }
        }

        // Privacy & Offline Architecture
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Security, contentDescription = null, tint = ext.success)
                        Text("Privacy & Architecture", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "• No user account, login, or registration is required.\n" +
                            "• Bookmarks, mock test history, results, progress, and settings stay strictly local on your device and are never uploaded.\n" +
                            "• Shared questions are read-only for users; only authorized administrators can publish or edit them.\n" +
                            "• On-device ML Kit OCR works offline with zero uploads. Zero API keys are embedded in this APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
