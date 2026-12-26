package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.model.ScanPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ScannerViewModel"

data class ScannerUiState(
    val pages: List<ScanPage> = emptyList(),
    val isBatchProcessing: Boolean = false,
    val useAiVisionEnhancement: Boolean = false,
    val processingStatusText: String = "",
    val combinedExtractedText: String = "",
    val allHandwrittenWarnings: List<String> = emptyList(),
    val errorMessage: String? = null
)

class ScannerViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    fun addPages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _uiState.update { state ->
            val startIdx = state.pages.size + 1
            val newPages = uris.mapIndexed { idx, uri ->
                ScanPage(uri = uri, label = "Page ${startIdx + idx}")
            }
            state.copy(
                pages = state.pages + newPages,
                errorMessage = null
            )
        }
    }

    fun removePage(id: String) {
        _uiState.update { state ->
            val updated = state.pages.filterNot { it.id == id }
                .mapIndexed { idx, p -> p.copy(label = "Page ${idx + 1}") }
            state.copy(pages = updated).recomputeCombined()
        }
    }

    fun rotatePage(id: String) {
        _uiState.update { state ->
            val updated = state.pages.map { p ->
                if (p.id == id) p.copy(rotationDegrees = (p.rotationDegrees + 90) % 360, isProcessed = false)
                else p
            }
            state.copy(pages = updated)
        }
    }

    fun movePage(id: String, direction: Int) {
        _uiState.update { state ->
            val index = state.pages.indexOfFirst { it.id == id }
            if (index == -1) return@update state
            val target = (index + direction).coerceIn(0, state.pages.lastIndex)
            if (target == index) return@update state
            val mutable = state.pages.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            state.copy(pages = mutable.mapIndexed { i, p -> p.copy(label = "Page ${i + 1}") }).recomputeCombined()
        }
    }

    fun setUseAiVision(enabled: Boolean) {
        _uiState.update { it.copy(useAiVisionEnhancement = enabled) }
    }

    fun clearAll() {
        _uiState.value = ScannerUiState(useAiVisionEnhancement = _uiState.value.useAiVisionEnhancement)
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun processBatchPages() {
        val currentPages = _uiState.value.pages
        if (currentPages.isEmpty() || _uiState.value.isBatchProcessing) return

        viewModelScope.launch {
            val useAi = _uiState.value.useAiVisionEnhancement
            val isOnline = container.networkMonitor.isCurrentlyOnline()

            _uiState.update {
                it.copy(
                    isBatchProcessing = true,
                    errorMessage = null,
                    processingStatusText = "Starting batch OCR across ${currentPages.size} page(s)..."
                )
            }

            var aiFallbackNotice: String? = null

            currentPages.forEachIndexed { idx, page ->
                _uiState.update { state ->
                    state.copy(
                        processingStatusText = "Scanning ${page.label} (${idx + 1}/${currentPages.size})...",
                        pages = state.pages.map { if (it.id == page.id) it.copy(isProcessing = true, errorMessage = null) else it }
                    )
                }

                try {
                    val ocr = container.ocrService.recognizePage(page.uri, page.rotationDegrees)
                    var finalExtracted = ocr.rawText
                    var contentTypes = if (ocr.rawText.isNotBlank()) listOf("Printed Text (ML Kit OCR)") else emptyList()
                    var hwMarks = emptyList<String>()
                    var hwNotes = emptyList<String>()
                    var summary = "ML Kit extracted ${ocr.blockCount} block(s), ${ocr.lineCount} line(s)."

                    val aiProvider = container.activeAiProvider
                    if (useAi && isOnline && ocr.bitmapForVision != null && aiProvider.isConfigured) {
                        _uiState.update {
                            it.copy(processingStatusText = "${aiProvider.providerName} checking ${page.label} for tables & handwritten marks...")
                        }
                        try {
                            val vision = aiProvider.analyzeScannedPage(ocr.bitmapForVision, ocr.rawText)
                            finalExtracted = vision.extractedText
                            contentTypes = vision.detectedContentTypes.ifEmpty { contentTypes }
                            hwMarks = vision.handwrittenMarksDetected
                            hwNotes = vision.preservedHandwrittenNotes
                            summary = vision.summary.ifBlank { summary }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.e(TAG, "Optional AI vision analysis failed for ${page.label}", e)
                            aiFallbackNotice = "On-device ML Kit OCR succeeded; optional AI vision failed: ${e.localizedMessage ?: "Provider unavailable"}"
                        }
                    } else if (useAi && !aiProvider.isConfigured) {
                        aiFallbackNotice = "Processed with offline ML Kit OCR. Optional AI vision is not configured (see Settings)."
                    } else if (useAi && !isOnline) {
                        aiFallbackNotice = "Offline mode: processed pages with on-device ML Kit OCR."
                    }

                    ocr.bitmapForVision?.recycle()

                    _uiState.update { state ->
                        val updatedPages = state.pages.map { p ->
                            if (p.id == page.id) {
                                p.copy(
                                    isProcessing = false,
                                    isProcessed = true,
                                    ocrRawText = finalExtracted,
                                    detectedContentTypes = contentTypes,
                                    handwrittenMarksDetected = hwMarks,
                                    preservedHandwrittenNotes = hwNotes,
                                    extractedSummary = summary,
                                    errorMessage = null
                                )
                            } else p
                        }
                        state.copy(pages = updatedPages).recomputeCombined()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "OCR failed for ${page.label}", e)
                    _uiState.update { state ->
                        state.copy(
                            pages = state.pages.map { p ->
                                if (p.id == page.id) p.copy(
                                    isProcessing = false,
                                    isProcessed = false,
                                    errorMessage = e.localizedMessage ?: "Failed to read page image."
                                ) else p
                            }
                        )
                    }
                }
            }

            _uiState.update {
                it.copy(
                    isBatchProcessing = false,
                    processingStatusText = "",
                    errorMessage = aiFallbackNotice
                ).recomputeCombined()
            }
        }
    }

    private fun ScannerUiState.recomputeCombined(): ScannerUiState {
        val text = pages.filter { it.ocrRawText.isNotBlank() }
            .joinToString("\n\n") { "=== ${it.label} ===\n${it.ocrRawText}" }
        val warnings = pages.flatMap { p ->
            val marks = p.handwrittenMarksDetected.map { "${p.label}: $it" }
            val notes = p.preservedHandwrittenNotes.map { "${p.label} note: $it" }
            marks + notes
        }
        return copy(combinedExtractedText = text, allHandwrittenWarnings = warnings)
    }
}
