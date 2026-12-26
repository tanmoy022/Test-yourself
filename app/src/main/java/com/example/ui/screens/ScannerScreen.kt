package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.ai.AiProviderType
import com.example.data.model.ScanPage
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlassCard
import com.example.ui.components.NetworkStatusBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.TestYourselfColors
import com.example.ui.viewmodel.ScannerUiState
import java.io.File

@Composable
fun ScannerScreen(
    uiState: ScannerUiState,
    isOnline: Boolean,
    aiProviderType: AiProviderType,
    onAddPages: (List<Uri>) -> Unit,
    onRemovePage: (String) -> Unit,
    onRotatePage: (String) -> Unit,
    onMovePage: (String, Int) -> Unit,
    onToggleAiVision: (Boolean) -> Unit,
    onProcessBatch: () -> Unit,
    onClearAll: () -> Unit,
    onDismissError: () -> Unit,
    onSendToAiGenerator: (String, List<String>) -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val ext = TestYourselfColors.extended
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var permissionMessage by remember { mutableStateOf<String?>(null) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            onAddPages(uris)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { saved ->
        if (saved) {
            pendingCameraUri?.let { onAddPages(listOf(it)) }
        }
        pendingCameraUri = null
    }

    fun launchCameraCapture() {
        val dir = File(context.cacheDir, "scans").apply { mkdirs() }
        val file = File(dir, "scan_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionMessage = null
            launchCameraCapture()
        } else {
            permissionMessage = "Camera permission denied. You can still upload multiple book photos using Pick Pages."
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("scanner_screen_list"),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Smart Book Scanner",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "ML Kit OCR + AI handwritten-mark separation",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText
                    )
                }
                NetworkStatusBadge(isOnline = isOnline)
            }
        }

        // Upload & Capture Actions
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                multiPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scanner_pick_photos_button")
                        ) {
                            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Pages")
                        }
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) launchCameraCapture()
                                else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scanner_camera_button")
                        ) {
                            Icon(Icons.Outlined.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Camera")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Optional AI Vision & Handwritten Mark Audit",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    aiProviderType == AiProviderType.NONE -> "Off by default — ML Kit OCR works 100% offline. Configure AI in Settings if desired."
                                    aiProviderType == AiProviderType.OPENROUTER -> "OpenRouter ready (no API key embedded). Falls back cleanly to ML Kit OCR."
                                    !isOnline -> "Offline: uses on-device ML Kit OCR only"
                                    else -> "Detects tables, circles, ticks & notes (never assumes circled = correct)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.mutedText
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = uiState.useAiVisionEnhancement,
                            onCheckedChange = onToggleAiVision,
                            modifier = Modifier.testTag("scanner_ai_vision_switch")
                        )
                    }
                }
            }
        }

        if (permissionMessage != null || uiState.errorMessage != null) {
            item {
                val msg = permissionMessage ?: uiState.errorMessage.orEmpty()
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    containerColor = ext.warningContainer,
                    borderColor = ext.warning.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = ext.warning)
                        Spacer(Modifier.width(10.dp))
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            permissionMessage = null
                            onDismissError()
                        }) { Text("OK") }
                    }
                }
            }
        }

        if (uiState.pages.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Outlined.DocumentScanner,
                    title = "No book pages queued",
                    description = "Select multiple textbook or past-question photos using Pick Pages, or capture straight from your camera. You can rotate, reorder, and batch-process pages before generating MCQs.",
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        } else {
            item {
                SectionHeader(
                    title = "Queued Pages (${uiState.pages.size})",
                    subtitle = "Rotate or reorder before batch scanning",
                    actionText = "Clear All",
                    onActionClick = onClearAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                )
            }

            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(uiState.pages, key = { _, p -> p.id }) { index, page ->
                        ScanPageCard(
                            page = page,
                            canMoveLeft = index > 0,
                            canMoveRight = index < uiState.pages.lastIndex,
                            onMoveLeft = { onMovePage(page.id, -1) },
                            onMoveRight = { onMovePage(page.id, 1) },
                            onRotate = { onRotatePage(page.id) },
                            onRemove = { onRemovePage(page.id) }
                        )
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onProcessBatch,
                        enabled = !uiState.isBatchProcessing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("scanner_process_batch_button")
                    ) {
                        if (uiState.isBatchProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(uiState.processingStatusText.ifBlank { "Scanning..." })
                        } else {
                            Icon(Icons.Outlined.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Process ${uiState.pages.size} Page(s) with OCR")
                        }
                    }

                    if (uiState.combinedExtractedText.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onSendToAiGenerator(uiState.combinedExtractedText, uiState.allHandwrittenWarnings) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("scanner_send_to_ai_button")
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Generate & Verify MCQs from Scan")
                        }
                    }
                }
            }

            // Handwritten Marks Warning Section
            if (uiState.allHandwrittenWarnings.isNotEmpty()) {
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
                                Icon(Icons.Outlined.EditNote, contentDescription = null, tint = ext.warning)
                                Text(
                                    text = "Handwritten Marks Detected (${uiState.allHandwrittenWarnings.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = ext.warning
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Circled, ticked, underlined, or crossed options are NEVER assumed to be correct. They are separated for manual caution.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            uiState.allHandwrittenWarnings.forEach { warning ->
                                Text(
                                    text = "• $warning",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Extracted Output
            if (uiState.combinedExtractedText.isNotBlank()) {
                item {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Extracted Educational Content",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = uiState.combinedExtractedText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanPageCard(
    page: ScanPage,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRotate: () -> Unit,
    onRemove: () -> Unit
) {
    val ext = TestYourselfColors.extended
    Surface(
        modifier = Modifier.width(204.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            when {
                page.errorMessage != null -> ext.danger
                page.isProcessed -> ext.success.copy(alpha = 0.5f)
                else -> ext.cardBorder
            }
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = page.uri,
                    contentDescription = page.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                        .graphicsLayer { rotationZ = page.rotationDegrees.toFloat() }
                )
                if (page.isProcessing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
                Box(modifier = Modifier.padding(8.dp)) {
                    StatusPill(
                        label = when {
                            page.errorMessage != null -> "ERROR"
                            page.isProcessed -> "SCANNED"
                            else -> "${page.rotationDegrees}°"
                        },
                        contentColor = when {
                            page.errorMessage != null -> ext.danger
                            page.isProcessed -> ext.success
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.8f)
                    )
                }
            }
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    text = page.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (page.extractedSummary.isNotBlank()) {
                    Text(
                        text = page.extractedSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (page.errorMessage != null) {
                    Text(
                        text = page.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.danger,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onMoveLeft, enabled = canMoveLeft) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Move left", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onRotate) {
                        Icon(Icons.AutoMirrored.Outlined.RotateRight, contentDescription = "Rotate 90 degrees", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onMoveRight, enabled = canMoveRight) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = "Move right", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onRemove) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove page", tint = ext.danger, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
