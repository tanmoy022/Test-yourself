package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.QuestionEntity
import com.example.data.model.QuestionOrigin
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.example.data.repository.QuestionSaveOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class QuestionSortOrder(val label: String) {
    NEWEST("Newest First"),
    OLDEST("Oldest First"),
    SUBJECT("By Subject"),
    CYCLE_DESC("Exam Cycle")
}

data class BankFilterState(
    val searchQuery: String = "",
    val universityFilter: UniversityCode? = null,
    val unitFilter: String? = null,
    val originFilter: QuestionOrigin? = null,
    val verificationFilter: VerificationStatus? = null,
    val bookmarksOnly: Boolean = false,
    val sortOrder: QuestionSortOrder = QuestionSortOrder.NEWEST
)

class QuestionBankViewModel(private val container: AppContainer) : ViewModel() {

    private val _filterState = MutableStateFlow(BankFilterState())
    val filterState: StateFlow<BankFilterState> = _filterState

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    val allApproved: StateFlow<List<QuestionEntity>> = container.questionRepository.approvedQuestions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredQuestions: StateFlow<List<QuestionEntity>> = combine(
        container.questionRepository.approvedQuestions,
        _filterState
    ) { questions, filter ->
        val query = filter.searchQuery.trim().lowercase()
        val matched = questions.filter { q ->
            val matchesQuery = query.isEmpty() ||
                q.questionText.lowercase().contains(query) ||
                q.subject.lowercase().contains(query) ||
                q.topic.lowercase().contains(query) ||
                q.sourceName.lowercase().contains(query)
            val matchesUni = filter.universityFilter == null || q.university == filter.universityFilter.name
            val matchesUnit = filter.unitFilter == null || q.unit == filter.unitFilter
            val matchesOrigin = filter.originFilter == null || q.origin == filter.originFilter.name
            val matchesVer = filter.verificationFilter == null || q.verificationStatus == filter.verificationFilter.name
            val matchesBm = !filter.bookmarksOnly || q.isBookmarked
            matchesQuery && matchesUni && matchesUnit && matchesOrigin && matchesVer && matchesBm
        }

        when (filter.sortOrder) {
            QuestionSortOrder.NEWEST -> matched.sortedByDescending { it.createdAt }
            QuestionSortOrder.OLDEST -> matched.sortedBy { it.createdAt }
            QuestionSortOrder.SUBJECT -> matched.sortedBy { it.subject }
            QuestionSortOrder.CYCLE_DESC -> matched.sortedByDescending { it.examCycle }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearch(query: String) = _filterState.update { it.copy(searchQuery = query) }
    fun setUniversity(uni: UniversityCode?) = _filterState.update { it.copy(universityFilter = uni) }
    fun setUnit(unit: String?) = _filterState.update { it.copy(unitFilter = unit) }
    fun setOrigin(origin: QuestionOrigin?) = _filterState.update { it.copy(originFilter = origin) }
    fun setVerification(ver: VerificationStatus?) = _filterState.update { it.copy(verificationFilter = ver) }
    fun setBookmarksOnly(only: Boolean) = _filterState.update { it.copy(bookmarksOnly = only) }
    fun setSortOrder(order: QuestionSortOrder) = _filterState.update { it.copy(sortOrder = order) }
    fun clearFilters() { _filterState.value = BankFilterState() }
    fun clearFeedback() { _feedbackMessage.value = null }

    fun toggleBookmark(question: QuestionEntity) {
        viewModelScope.launch {
            val result = container.questionRepository.toggleBookmark(question.id, question.isBookmarked)
            result.onFailure { err ->
                _feedbackMessage.value = "Bookmark saved locally; cloud sync failed: ${err.localizedMessage ?: "Error"}"
            }
        }
    }

    fun updateQuestion(question: QuestionEntity) {
        viewModelScope.launch {
            when (val outcome = container.questionRepository.updateQuestion(question)) {
                is QuestionSaveOutcome.Saved -> {
                    _feedbackMessage.value = when {
                        outcome.cloudError != null -> "Saved locally; cloud sync failed: ${outcome.cloudError}"
                        outcome.queuedOffline -> "Question updated offline — queued for sync."
                        else -> "Question updated and synced to Firestore."
                    }
                }
                is QuestionSaveOutcome.DuplicateConflict -> {
                    _feedbackMessage.value = outcome.message
                }
                is QuestionSaveOutcome.Failure -> {
                    _feedbackMessage.value = outcome.message
                }
            }
        }
    }

    fun deleteQuestion(question: QuestionEntity) {
        viewModelScope.launch {
            val result = container.questionRepository.deleteQuestion(question)
            result.onFailure { err ->
                _feedbackMessage.value = "Deleted locally; cloud delete queued after error: ${err.localizedMessage ?: "Error"}"
            }
        }
    }
}
