package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.QuestionEntity
import com.example.data.model.GeneratedMcqDraft
import com.example.data.model.QuestionOrigin
import com.example.data.model.QuestionType
import com.example.data.model.ReviewStatus
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.example.data.repository.QuestionSaveOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "AiGeneratorViewModel"

data class AiGeneratorUiState(
    val sourceText: String = "",
    val handwrittenWarnings: List<String> = emptyList(),
    val targetUniversity: UniversityCode = UniversityCode.CU,
    val targetUnit: String = "B Unit",
    val targetSubject: String = "General Knowledge",
    val targetCount: Int = 5,
    val targetOriginForSave: QuestionOrigin = QuestionOrigin.AI_GENERATED,
    val isGenerating: Boolean = false,
    val verifyingDraftId: String? = null,
    val reviewDrafts: List<GeneratedMcqDraft> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class AiGeneratorViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(AiGeneratorUiState())
    val uiState: StateFlow<AiGeneratorUiState> = _uiState.asStateFlow()

    fun loadFromScanner(extractedText: String, warnings: List<String>) {
        _uiState.update {
            it.copy(
                sourceText = extractedText,
                handwrittenWarnings = warnings,
                statusMessage = "Loaded scanned content into AI Generator.",
                errorMessage = null
            )
        }
    }

    fun updateSourceText(value: String) = _uiState.update { it.copy(sourceText = value) }
    fun updateUniversity(uni: UniversityCode) = _uiState.update {
        val defaultUnit = when (uni) {
            UniversityCode.CU -> "B Unit"
            UniversityCode.GST -> "A Unit"
            UniversityCode.GENERAL -> "General"
        }
        it.copy(targetUniversity = uni, targetUnit = defaultUnit)
    }
    fun updateUnit(unit: String) = _uiState.update { it.copy(targetUnit = unit) }
    fun updateSubject(subject: String) = _uiState.update { it.copy(targetSubject = subject) }
    fun updateCount(count: Int) = _uiState.update { it.copy(targetCount = count.coerceIn(1, 10)) }
    fun clearMessages() = _uiState.update { it.copy(statusMessage = null, errorMessage = null) }

    fun generateMcqs() {
        val state = _uiState.value
        if (state.sourceText.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please paste educational text or scan book pages first.") }
            return
        }
        if (!container.networkMonitor.isCurrentlyOnline()) {
            _uiState.update {
                it.copy(errorMessage = "You are offline. AI Question Generation requires an active internet connection.")
            }
            return
        }

        val aiProvider = container.activeAiProvider
        if (!aiProvider.isConfigured) {
            _uiState.update {
                it.copy(errorMessage = aiProvider.statusSummary + " You can still add questions manually below.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, errorMessage = null, statusMessage = null) }
            try {
                val drafts = aiProvider.generateMcqsFromContent(
                    sourceContent = state.sourceText,
                    targetCount = state.targetCount,
                    universityLabel = state.targetUniversity.displayName,
                    unitLabel = state.targetUnit,
                    preferredSubject = state.targetSubject,
                    handwrittenWarnings = state.handwrittenWarnings
                )
                if (drafts.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            errorMessage = "The AI provider did not return any valid MCQs. Try providing clearer educational text."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isGenerating = false,
                            reviewDrafts = drafts + it.reviewDrafts,
                            statusMessage = "Generated ${drafts.size} MCQ draft(s). Review and approve before saving to your Question Bank."
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI MCQ generation timed out", e)
                _uiState.update {
                    it.copy(isGenerating = false, errorMessage = "AI generation timed out. Try fewer questions or retry.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI MCQ generation failed", e)
                _uiState.update {
                    it.copy(
                        isGenerating = false,
                        errorMessage = "AI generation failed: ${e.localizedMessage ?: "Service unavailable."}"
                    )
                }
            }
        }
    }

    fun reverifyDraft(draft: GeneratedMcqDraft) {
        if (!container.networkMonitor.isCurrentlyOnline()) {
            _uiState.update { it.copy(errorMessage = "Verification requires an internet connection.") }
            return
        }
        val aiProvider = container.activeAiProvider
        if (!aiProvider.isConfigured) {
            _uiState.update { it.copy(errorMessage = aiProvider.statusSummary) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(verifyingDraftId = draft.id, errorMessage = null) }
            try {
                val result = aiProvider.verifyMcq(
                    questionText = draft.questionText,
                    optionA = draft.optionA,
                    optionB = draft.optionB,
                    optionC = draft.optionC,
                    optionD = draft.optionD,
                    claimedCorrect = draft.correctOption,
                    sourceExcerpt = draft.sourceExcerpt
                )
                _uiState.update { state ->
                    state.copy(
                        verifyingDraftId = null,
                        reviewDrafts = state.reviewDrafts.map { item ->
                            if (item.id == draft.id) item.copy(
                                verificationStatus = result.status,
                                verificationNote = result.verificationNote,
                                explanation = result.explanation.ifBlank { item.explanation },
                                validationChecks = result.checklist
                            ) else item
                        },
                        statusMessage = "Audit complete: ${result.status.displayLabel}."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Verification failed", e)
                _uiState.update {
                    it.copy(
                        verifyingDraftId = null,
                        errorMessage = "Verification failed: ${e.localizedMessage ?: "Unable to verify"}"
                    )
                }
            }
        }
    }

    fun regenerateSingleDraft(draft: GeneratedMcqDraft) {
        if (!container.networkMonitor.isCurrentlyOnline()) {
            _uiState.update { it.copy(errorMessage = "Regeneration requires an internet connection.") }
            return
        }
        val state = _uiState.value
        val source = draft.sourceExcerpt.ifBlank { state.sourceText }
        if (source.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Missing source content to regenerate this question.") }
            return
        }
        val aiProvider = container.activeAiProvider
        if (!aiProvider.isConfigured) {
            _uiState.update { it.copy(errorMessage = aiProvider.statusSummary) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(verifyingDraftId = draft.id, errorMessage = null) }
            try {
                val fresh = aiProvider.generateMcqsFromContent(
                    sourceContent = source,
                    targetCount = 1,
                    universityLabel = state.targetUniversity.displayName,
                    unitLabel = state.targetUnit,
                    preferredSubject = draft.subject,
                    handwrittenWarnings = state.handwrittenWarnings
                )
                val replacement = fresh.firstOrNull()
                if (replacement != null) {
                    _uiState.update { s ->
                        s.copy(
                            verifyingDraftId = null,
                            reviewDrafts = s.reviewDrafts.map { if (it.id == draft.id) replacement else it },
                            statusMessage = "Question regenerated. Please re-review before approving."
                        )
                    }
                } else {
                    _uiState.update { it.copy(verifyingDraftId = null, errorMessage = "Could not regenerate a replacement MCQ.") }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Regenerate failed", e)
                _uiState.update {
                    it.copy(verifyingDraftId = null, errorMessage = "Regenerate failed: ${e.localizedMessage ?: "Error"}")
                }
            }
        }
    }

    fun updateDraft(updated: GeneratedMcqDraft) {
        _uiState.update { state ->
            state.copy(reviewDrafts = state.reviewDrafts.map { if (it.id == updated.id) updated else it })
        }
    }

    fun removeDraft(draftId: String) {
        _uiState.update { state ->
            state.copy(reviewDrafts = state.reviewDrafts.filterNot { it.id == draftId })
        }
    }

    fun approveDraft(draft: GeneratedMcqDraft) {
        val state = _uiState.value
        viewModelScope.launch {
            val entity = QuestionEntity(
                contentHash = "",
                questionText = draft.questionText,
                optionA = draft.optionA,
                optionB = draft.optionB,
                optionC = draft.optionC,
                optionD = draft.optionD,
                correctOption = draft.correctOption,
                explanation = draft.explanation,
                university = state.targetUniversity.name,
                unit = state.targetUnit,
                subject = draft.subject.ifBlank { state.targetSubject },
                topic = draft.topic.ifBlank { "General" },
                examCycle = "2025-26",
                questionType = draft.questionType.name,
                origin = QuestionOrigin.AI_GENERATED.name,
                verificationStatus = draft.verificationStatus.name,
                reviewStatus = ReviewStatus.APPROVED.name,
                sourceName = "AI from User Source",
                sourceUrl = "",
                sourceYear = "2026",
                verificationNote = draft.verificationNote,
                handwrittenNote = draft.handwrittenWarning
            )
            val outcome = container.questionRepository.insertWithDedup(entity)
            _uiState.update { s ->
                when (outcome) {
                    is QuestionSaveOutcome.Saved -> s.copy(
                        reviewDrafts = s.reviewDrafts.filterNot { it.id == draft.id },
                        statusMessage = "Approved and saved locally on this device."
                    )
                    is QuestionSaveOutcome.DuplicateConflict -> s.copy(
                        reviewDrafts = s.reviewDrafts.filterNot { it.id == draft.id },
                        statusMessage = outcome.message
                    )
                    is QuestionSaveOutcome.Failure -> s.copy(
                        errorMessage = outcome.message
                    )
                }
            }
        }
    }

    fun approveAllDrafts() {
        val drafts = _uiState.value.reviewDrafts.toList()
        if (drafts.isEmpty()) return
        val state = _uiState.value
        viewModelScope.launch {
            val entities = drafts.map { draft ->
                QuestionEntity(
                    contentHash = "",
                    questionText = draft.questionText,
                    optionA = draft.optionA,
                    optionB = draft.optionB,
                    optionC = draft.optionC,
                    optionD = draft.optionD,
                    correctOption = draft.correctOption,
                    explanation = draft.explanation,
                    university = state.targetUniversity.name,
                    unit = state.targetUnit,
                    subject = draft.subject.ifBlank { state.targetSubject },
                    topic = draft.topic.ifBlank { "General" },
                    examCycle = "2025-26",
                    questionType = draft.questionType.name,
                    origin = QuestionOrigin.AI_GENERATED.name,
                    verificationStatus = draft.verificationStatus.name,
                    reviewStatus = ReviewStatus.APPROVED.name,
                    sourceName = "AI from User Source",
                    sourceYear = "2026",
                    verificationNote = draft.verificationNote,
                    handwrittenNote = draft.handwrittenWarning
                )
            }
            val result = container.questionRepository.importBatch(entities)
            _uiState.update { it.copy(reviewDrafts = emptyList(), statusMessage = result.message) }
        }
    }

    fun saveManualQuestion(
        questionText: String,
        optionA: String,
        optionB: String,
        optionC: String,
        optionD: String,
        correctOption: String,
        explanation: String,
        university: UniversityCode,
        unit: String,
        subject: String,
        topic: String,
        examCycle: String,
        origin: QuestionOrigin,
        sourceName: String,
        sourceUrl: String,
        originalNumber: Int?
    ) {
        viewModelScope.launch {
            val entity = QuestionEntity(
                contentHash = "",
                questionText = questionText.trim(),
                optionA = optionA.trim(),
                optionB = optionB.trim(),
                optionC = optionC.trim(),
                optionD = optionD.trim(),
                correctOption = correctOption.trim().uppercase().take(1),
                explanation = explanation.trim(),
                university = university.name,
                unit = unit.trim(),
                subject = subject.trim().ifBlank { "General Knowledge" },
                topic = topic.trim().ifBlank { "General" },
                examCycle = examCycle.trim().ifBlank { "2025-26" },
                originalNumber = originalNumber,
                questionType = QuestionType.MCQ.name,
                origin = origin.name,
                verificationStatus = if (sourceUrl.isNotBlank()) VerificationStatus.VERIFIED.name else VerificationStatus.NEEDS_MANUAL_REVIEW.name,
                reviewStatus = ReviewStatus.APPROVED.name,
                sourceName = sourceName.trim().ifBlank { "Manual Entry" },
                sourceUrl = sourceUrl.trim(),
                sourceYear = examCycle.take(4),
                verificationNote = if (origin == QuestionOrigin.AUTHENTIC_PAST) {
                    "Entered manually as Authentic Past question — verify against official booklet."
                } else "Added manually by user."
            )
            val outcome = container.questionRepository.insertWithDedup(entity)
            _uiState.update {
                when (outcome) {
                    is QuestionSaveOutcome.Saved -> it.copy(
                        statusMessage = "Question saved locally on this device."
                    )
                    is QuestionSaveOutcome.DuplicateConflict -> it.copy(statusMessage = outcome.message)
                    is QuestionSaveOutcome.Failure -> it.copy(errorMessage = outcome.message)
                }
            }
        }
    }
}
