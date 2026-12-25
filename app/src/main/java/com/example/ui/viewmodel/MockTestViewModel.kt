package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.DraftExamSessionEntity
import com.example.data.local.QuestionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.model.DurationMode
import com.example.data.model.ExamRuleSpec
import com.example.data.model.ExamScoreResult
import com.example.data.model.MockSourceMode
import com.example.data.model.QuestionOrigin
import com.example.data.model.ScoringEngine
import com.example.data.model.ScoringQuestionInput
import com.example.data.model.UniversityCode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class CustomMockConfig(
    val selectedUniversity: UniversityCode = UniversityCode.CU,
    val selectedUnit: String = "B Unit",
    val selectedCycle: String = "2025-26",
    val selectedSubject: String = "All Subjects",
    val questionCount: Int = 15,
    val sourceMode: MockSourceMode = MockSourceMode.MIXED_LABELED,
    val durationMode: DurationMode = DurationMode.OFFICIAL_AUTO,
    val manualDurationMinutes: Int = 15
)

data class ExamSessionState(
    val isActive: Boolean = false,
    val title: String = "",
    val rule: ExamRuleSpec? = null,
    val sourceMode: MockSourceMode = MockSourceMode.MIXED_LABELED,
    val questions: List<QuestionEntity> = emptyList(),
    val answers: Map<Long, String> = emptyMap(),
    val markedForReview: Set<Long> = emptySet(),
    val currentIndex: Int = 0,
    val remainingSeconds: Int = 0,
    val totalAllowedSeconds: Int = 0,
    val errorMessage: String? = null
)

data class LoadedAttemptResult(
    val attempt: TestAttemptEntity,
    val score: ExamScoreResult,
    val snapshots: List<QuestionResultSnapshot>
)

data class QuestionResultSnapshot(
    val questionText: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctOption: String,
    val selectedOption: String?,
    val explanation: String,
    val subject: String,
    val origin: String
)

class MockTestViewModel(private val container: AppContainer) : ViewModel() {

    private val _config = MutableStateFlow(CustomMockConfig())
    val config: StateFlow<CustomMockConfig> = _config.asStateFlow()

    private val _session = MutableStateFlow(ExamSessionState())
    val session: StateFlow<ExamSessionState> = _session.asStateFlow()

    private val _lastResult = MutableStateFlow<LoadedAttemptResult?>(null)
    val lastResult: StateFlow<LoadedAttemptResult?> = _lastResult.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private var timerJob: Job? = null

    fun updateUniversity(uni: UniversityCode) {
        val defaultUnit = if (uni == UniversityCode.GST) "A Unit" else "B Unit"
        _config.update { it.copy(selectedUniversity = uni, selectedUnit = defaultUnit, selectedSubject = "All Subjects") }
    }

    fun updateUnit(unit: String) = _config.update { it.copy(selectedUnit = unit, selectedSubject = "All Subjects") }
    fun updateCycle(cycle: String) = _config.update { it.copy(selectedCycle = cycle) }
    fun updateSubject(subject: String) = _config.update { it.copy(selectedSubject = subject) }
    fun updateQuestionCount(count: Int) = _config.update { it.copy(questionCount = count.coerceIn(1, 100)) }
    fun updateSourceMode(mode: MockSourceMode) = _config.update { it.copy(sourceMode = mode) }
    fun updateDurationMode(mode: DurationMode) = _config.update { it.copy(durationMode = mode) }
    fun updateManualMinutes(minutes: Int) = _config.update { it.copy(manualDurationMinutes = minutes.coerceIn(1, 180)) }
    fun clearNotice() { _notice.value = null }

    fun startCustomMock(
        rule: ExamRuleSpec,
        onStarted: () -> Unit
    ) {
        val cfg = _config.value
        viewModelScope.launch {
            val approved = container.questionRepository.approvedQuestions.first()
            val filtered = approved.filter { q ->
                val matchesOrigin = when (cfg.sourceMode) {
                    MockSourceMode.AUTHENTIC_ONLY -> q.origin == QuestionOrigin.AUTHENTIC_PAST.name
                    MockSourceMode.AI_PRACTICE_ONLY -> q.origin == QuestionOrigin.AI_GENERATED.name
                    MockSourceMode.MIXED_LABELED -> true
                }
                val matchesSubject = cfg.selectedSubject == "All Subjects" ||
                    q.subject.equals(cfg.selectedSubject, ignoreCase = true)
                matchesOrigin && matchesSubject
            }.shuffled().take(cfg.questionCount)

            if (filtered.isEmpty()) {
                _notice.value = when (cfg.sourceMode) {
                    MockSourceMode.AUTHENTIC_ONLY -> "No verified authentic past questions available yet for this filter. Scan or import an official paper, or switch to AI Practice."
                    MockSourceMode.AI_PRACTICE_ONLY -> "No approved AI-generated practice questions yet. Generate and approve MCQs in AI Generator first."
                    MockSourceMode.MIXED_LABELED -> "Your approved Question Bank is currently empty. Scan a book page or generate & approve MCQs first."
                }
                return@launch
            }

            val durationSec = if (cfg.durationMode == DurationMode.OFFICIAL_AUTO) {
                ScoringEngine.calculateProportionalDurationSeconds(rule, filtered.size)
            } else {
                cfg.manualDurationMinutes * 60
            }

            val label = "${rule.university.shortName} ${rule.unit} • Custom (${filtered.size} Q)"
            beginSession(label, rule, cfg.sourceMode, filtered, durationSec)
            onStarted()
        }
    }

    fun startReadyMadePaperMock(
        rule: ExamRuleSpec,
        onStarted: () -> Unit
    ) {
        viewModelScope.launch {
            val approved = container.questionRepository.approvedQuestions.first()
            val authenticPaper = approved.filter {
                it.origin == QuestionOrigin.AUTHENTIC_PAST.name &&
                    it.university == rule.university.name &&
                    it.unit == rule.unit &&
                    it.examCycle == rule.examCycle
            }.sortedBy { it.originalNumber ?: Int.MAX_VALUE }

            if (authenticPaper.isEmpty()) {
                _notice.value = "${rule.university.shortName} ${rule.unit} (${rule.examCycle}) has 0 verified authentic questions imported. AI questions will never silently replace a past paper."
                return@launch
            }

            val isFullPaper = authenticPaper.size >= rule.totalQuestions
            val durationSec = if (isFullPaper) {
                rule.durationMinutes * 60
            } else {
                ScoringEngine.calculateProportionalDurationSeconds(rule, authenticPaper.size)
            }
            val title = if (isFullPaper) {
                "${rule.university.shortName} ${rule.unit} ${rule.examCycle} (Complete)"
            } else {
                "${rule.university.shortName} ${rule.unit} ${rule.examCycle} (PARTIAL ${authenticPaper.size}/${rule.totalQuestions})"
            }
            beginSession(title, rule, MockSourceMode.AUTHENTIC_ONLY, authenticPaper, durationSec)
            onStarted()
        }
    }

    fun startAiPracticeMock(
        rule: ExamRuleSpec,
        maxQuestions: Int = 20,
        onStarted: () -> Unit
    ) {
        viewModelScope.launch {
            val approved = container.questionRepository.approvedQuestions.first()
            val aiPool = approved.filter {
                it.origin == QuestionOrigin.AI_GENERATED.name || it.origin == QuestionOrigin.SCANNED_EXTRACTED.name
            }.shuffled().take(maxQuestions)

            if (aiPool.isEmpty()) {
                _notice.value = "No approved AI or scanned practice questions in your Question Bank yet."
                return@launch
            }

            val durationSec = ScoringEngine.calculateProportionalDurationSeconds(rule, aiPool.size)
            beginSession(
                "${rule.university.shortName} ${rule.unit} • AI Practice (${aiPool.size} Q)",
                rule,
                MockSourceMode.AI_PRACTICE_ONLY,
                aiPool,
                durationSec
            )
            onStarted()
        }
    }

    fun resumeDraftIfPresent(onResumed: () -> Unit) {
        viewModelScope.launch {
            val draft = container.examRepository.getDraft() ?: return@launch
            val rule = container.examRepository.getRuleById(draft.ruleId) ?: return@launch
            val idArr = JSONArray(draft.questionIdsJson)
            val ids = (0 until idArr.length()).map { idArr.getLong(it) }
            val loaded = container.questionRepository.getByIds(ids).associateBy { it.id }
            val ordered = ids.mapNotNull { loaded[it] }
            if (ordered.isEmpty()) {
                container.examRepository.clearDraft()
                return@launch
            }

            val answersObj = JSONObject(draft.answersJson)
            val answersMap = mutableMapOf<Long, String>()
            answersObj.keys().forEach { key ->
                answersMap[key.toLong()] = answersObj.getString(key)
            }
            val markedArr = JSONArray(draft.markedForReviewJson)
            val markedSet = (0 until markedArr.length()).map { markedArr.getLong(it) }.toSet()

            _session.value = ExamSessionState(
                isActive = true,
                title = draft.title,
                rule = rule,
                sourceMode = MockSourceMode.entries.firstOrNull { it.name == draft.sourceMode } ?: MockSourceMode.MIXED_LABELED,
                questions = ordered,
                answers = answersMap,
                markedForReview = markedSet,
                currentIndex = draft.currentIndex.coerceIn(0, ordered.lastIndex),
                remainingSeconds = draft.remainingSeconds.coerceAtLeast(1),
                totalAllowedSeconds = draft.totalAllowedSeconds
            )
            startTimer()
            onResumed()
        }
    }

    fun discardDraft() {
        viewModelScope.launch { container.examRepository.clearDraft() }
    }

    private fun beginSession(
        title: String,
        rule: ExamRuleSpec,
        sourceMode: MockSourceMode,
        questions: List<QuestionEntity>,
        durationSeconds: Int
    ) {
        timerJob?.cancel()
        _session.value = ExamSessionState(
            isActive = true,
            title = title,
            rule = rule,
            sourceMode = sourceMode,
            questions = questions,
            answers = emptyMap(),
            markedForReview = emptySet(),
            currentIndex = 0,
            remainingSeconds = durationSeconds,
            totalAllowedSeconds = durationSeconds
        )
        persistDraft()
        startTimer()
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (_session.value.isActive && _session.value.remainingSeconds > 0) {
                delay(1000L)
                _session.update { it.copy(remainingSeconds = (it.remainingSeconds - 1).coerceAtLeast(0)) }
                if (_session.value.remainingSeconds % 5 == 0) {
                    persistDraft()
                }
            }
            if (_session.value.isActive && _session.value.remainingSeconds <= 0) {
                submitExam(autoSubmitted = true)
            }
        }
    }

    fun selectAnswer(questionId: Long, option: String) {
        _session.update { state ->
            val updated = state.answers.toMutableMap()
            if (updated[questionId] == option) updated.remove(questionId) else updated[questionId] = option
            state.copy(answers = updated)
        }
        persistDraft()
    }

    fun toggleMarkForReview(questionId: Long) {
        _session.update { state ->
            val updated = state.markedForReview.toMutableSet()
            if (!updated.add(questionId)) updated.remove(questionId)
            state.copy(markedForReview = updated)
        }
        persistDraft()
    }

    fun jumpToQuestion(index: Int) {
        _session.update { state ->
            if (state.questions.isEmpty()) state
            else state.copy(currentIndex = index.coerceIn(0, state.questions.lastIndex))
        }
        persistDraft()
    }

    private fun persistDraft() {
        val s = _session.value
        if (!s.isActive || s.rule == null) return
        viewModelScope.launch {
            val answersObj = JSONObject()
            s.answers.forEach { (k, v) -> answersObj.put(k.toString(), v) }
            container.examRepository.saveDraft(
                DraftExamSessionEntity(
                    title = s.title,
                    ruleId = s.rule.id,
                    sourceMode = s.sourceMode.name,
                    questionIdsJson = JSONArray(s.questions.map { it.id }).toString(),
                    answersJson = answersObj.toString(),
                    markedForReviewJson = JSONArray(s.markedForReview.toList()).toString(),
                    currentIndex = s.currentIndex,
                    remainingSeconds = s.remainingSeconds,
                    totalAllowedSeconds = s.totalAllowedSeconds
                )
            )
        }
    }

    fun submitExam(autoSubmitted: Boolean = false, onSubmitted: (() -> Unit)? = null) {
        val s = _session.value
        val rule = s.rule ?: return
        if (!s.isActive) return
        timerJob?.cancel()

        val scoringInputs = s.questions.map { q ->
            ScoringQuestionInput(
                questionId = q.id,
                subject = q.subject,
                topic = q.topic,
                correctOption = q.correctOption,
                selectedOption = s.answers[q.id],
                origin = q.origin
            )
        }
        val result = ScoringEngine.evaluateExam(rule, scoringInputs)
        val timeTaken = (s.totalAllowedSeconds - s.remainingSeconds).coerceAtLeast(1)

        val snapshots = s.questions.map { q ->
            QuestionResultSnapshot(
                questionText = q.questionText,
                optionA = q.optionA,
                optionB = q.optionB,
                optionC = q.optionC,
                optionD = q.optionD,
                correctOption = q.correctOption,
                selectedOption = s.answers[q.id],
                explanation = q.explanation,
                subject = q.subject,
                origin = q.origin
            )
        }

        val subjectJson = JSONArray().apply {
            result.subjectBreakdown.forEach { sb ->
                put(JSONObject().apply {
                    put("subject", sb.subject)
                    put("total", sb.total)
                    put("correct", sb.correct)
                    put("wrong", sb.wrong)
                    put("unanswered", sb.unanswered)
                    put("obtainedMarks", sb.obtainedMarks)
                    put("maxMarks", sb.maxMarks)
                    put("accuracyPercent", sb.accuracyPercent)
                })
            }
        }.toString()

        val topicJson = JSONArray().apply {
            result.topicBreakdown.forEach { tb ->
                put(JSONObject().apply {
                    put("topic", tb.topic)
                    put("total", tb.total)
                    put("correct", tb.correct)
                    put("accuracyPercent", tb.accuracyPercent)
                })
            }
        }.toString()

        val snapJson = JSONArray().apply {
            snapshots.forEach { sn ->
                put(JSONObject().apply {
                    put("questionText", sn.questionText)
                    put("optionA", sn.optionA)
                    put("optionB", sn.optionB)
                    put("optionC", sn.optionC)
                    put("optionD", sn.optionD)
                    put("correctOption", sn.correctOption)
                    put("selectedOption", sn.selectedOption ?: "")
                    put("explanation", sn.explanation)
                    put("subject", sn.subject)
                    put("origin", sn.origin)
                })
            }
        }.toString()

        val attempt = TestAttemptEntity(
            title = s.title,
            ruleId = rule.id,
            university = rule.university.name,
            unit = rule.unit,
            examCycle = rule.examCycle,
            sourceMode = s.sourceMode.name,
            totalQuestions = result.totalQuestions,
            maxPossibleMarks = result.maxPossibleMarks,
            obtainedMarks = result.obtainedMarks,
            positiveMarks = result.positiveMarks,
            negativePenalty = result.negativePenalty,
            correctCount = result.correctCount,
            wrongCount = result.wrongCount,
            unansweredCount = result.unansweredCount,
            accuracyPercent = result.accuracyPercent,
            durationAllowedSeconds = s.totalAllowedSeconds,
            timeTakenSeconds = timeTaken,
            passedOverall = result.passedOverall,
            marksPerCorrectUsed = result.marksPerCorrectUsed,
            negativePerWrongUsed = result.negativePerWrongUsed,
            autoSubmitted = autoSubmitted,
            subjectBreakdownJson = subjectJson,
            topicBreakdownJson = topicJson,
            questionSnapshotsJson = snapJson
        )

        viewModelScope.launch {
            val saveResult = container.testHistoryRepository.saveAttempt(attempt)
            val savedId = saveResult.getOrNull() ?: 0L
            saveResult.onFailure { err ->
                _notice.value = "Result saved locally; cloud sync error: ${err.localizedMessage ?: "Pending retry"}"
            }
            container.examRepository.clearDraft()
            _lastResult.value = LoadedAttemptResult(attempt.copy(id = savedId), result, snapshots)
            _session.value = ExamSessionState(isActive = false)
            onSubmitted?.invoke()
        }
    }

    fun loadAttemptForReview(attempt: TestAttemptEntity, onLoaded: () -> Unit) {
        val subArr = runCatching { JSONArray(attempt.subjectBreakdownJson) }.getOrDefault(JSONArray())
        val subjectBreakdown = (0 until subArr.length()).mapNotNull { i ->
            val o = subArr.optJSONObject(i) ?: return@mapNotNull null
            com.example.data.model.SubjectScoreBreakdown(
                subject = o.optString("subject"),
                total = o.optInt("total"),
                correct = o.optInt("correct"),
                wrong = o.optInt("wrong"),
                unanswered = o.optInt("unanswered"),
                obtainedMarks = o.optDouble("obtainedMarks"),
                maxMarks = o.optDouble("maxMarks"),
                accuracyPercent = o.optDouble("accuracyPercent")
            )
        }
        val topArr = runCatching { JSONArray(attempt.topicBreakdownJson) }.getOrDefault(JSONArray())
        val topicBreakdown = (0 until topArr.length()).mapNotNull { i ->
            val o = topArr.optJSONObject(i) ?: return@mapNotNull null
            com.example.data.model.TopicScoreBreakdown(
                topic = o.optString("topic"),
                total = o.optInt("total"),
                correct = o.optInt("correct"),
                accuracyPercent = o.optDouble("accuracyPercent")
            )
        }
        val snapArr = runCatching { JSONArray(attempt.questionSnapshotsJson) }.getOrDefault(JSONArray())
        val snapshots = (0 until snapArr.length()).mapNotNull { i ->
            val o = snapArr.optJSONObject(i) ?: return@mapNotNull null
            val sel = o.optString("selectedOption").takeIf { it.isNotBlank() }
            QuestionResultSnapshot(
                questionText = o.optString("questionText"),
                optionA = o.optString("optionA"),
                optionB = o.optString("optionB"),
                optionC = o.optString("optionC"),
                optionD = o.optString("optionD"),
                correctOption = o.optString("correctOption"),
                selectedOption = sel,
                explanation = o.optString("explanation"),
                subject = o.optString("subject"),
                origin = o.optString("origin")
            )
        }
        val score = ExamScoreResult(
            totalQuestions = attempt.totalQuestions,
            maxPossibleMarks = attempt.maxPossibleMarks,
            obtainedMarks = attempt.obtainedMarks,
            positiveMarks = attempt.positiveMarks,
            negativePenalty = attempt.negativePenalty,
            correctCount = attempt.correctCount,
            wrongCount = attempt.wrongCount,
            unansweredCount = attempt.unansweredCount,
            accuracyPercent = attempt.accuracyPercent,
            marksPerCorrectUsed = attempt.marksPerCorrectUsed,
            negativePerWrongUsed = attempt.negativePerWrongUsed,
            unansweredMarkUsed = 0.0,
            passedOverall = attempt.passedOverall,
            subjectBreakdown = subjectBreakdown,
            topicBreakdown = topicBreakdown
        )
        _lastResult.value = LoadedAttemptResult(attempt, score, snapshots)
        onLoaded()
    }

    fun deleteAttempt(id: Long) {
        viewModelScope.launch {
            val result = container.testHistoryRepository.deleteAttempt(id)
            result.onFailure { err ->
                _notice.value = "Deleted locally; cloud delete queued after error: ${err.localizedMessage ?: "Pending retry"}"
            }
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        super.onCleared()
    }
}
