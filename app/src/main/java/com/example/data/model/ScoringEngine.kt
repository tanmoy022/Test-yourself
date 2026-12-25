package com.example.data.model

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

data class ScoringQuestionInput(
    val questionId: Long,
    val subject: String,
    val topic: String,
    val correctOption: String,
    val selectedOption: String?,
    val origin: String
)

data class SubjectScoreBreakdown(
    val subject: String,
    val total: Int,
    val correct: Int,
    val wrong: Int,
    val unanswered: Int,
    val obtainedMarks: Double,
    val maxMarks: Double,
    val accuracyPercent: Double
)

data class TopicScoreBreakdown(
    val topic: String,
    val total: Int,
    val correct: Int,
    val accuracyPercent: Double
)

data class ExamScoreResult(
    val totalQuestions: Int,
    val maxPossibleMarks: Double,
    val obtainedMarks: Double,
    val positiveMarks: Double,
    val negativePenalty: Double,
    val correctCount: Int,
    val wrongCount: Int,
    val unansweredCount: Int,
    val accuracyPercent: Double,
    val marksPerCorrectUsed: Double,
    val negativePerWrongUsed: Double,
    val unansweredMarkUsed: Double,
    val passedOverall: Boolean?,
    val subjectBreakdown: List<SubjectScoreBreakdown>,
    val topicBreakdown: List<TopicScoreBreakdown>
)

/**
 * Pure, testable official university examination scoring and duration engine.
 * Never hardcodes +1 / -0.25; always evaluates using the selected ExamRuleSpec.
 */
object ScoringEngine {

    /**
     * Proportional official duration calculator:
     * Custom duration = Official total duration * (Custom question count / Official total question count)
     * Preserves at least 1 minute for non-empty custom tests, and uses exact official duration when full length.
     */
    fun calculateProportionalDurationSeconds(
        rule: ExamRuleSpec,
        customQuestionCount: Int
    ): Int {
        if (customQuestionCount <= 0 || rule.totalQuestions <= 0 || rule.durationMinutes <= 0) {
            return 0
        }
        if (customQuestionCount >= rule.totalQuestions) {
            return rule.durationMinutes * 60
        }
        val exactSeconds = rule.durationMinutes * 60.0 * (customQuestionCount.toDouble() / rule.totalQuestions.toDouble())
        return max(60, ceil(exactSeconds).toInt())
    }

    fun formatDurationFormula(rule: ExamRuleSpec, customQuestionCount: Int): String {
        val seconds = calculateProportionalDurationSeconds(rule, customQuestionCount)
        val mins = seconds / 60
        val secs = seconds % 60
        val formattedTime = if (secs == 0) "${mins} min" else "${mins}m ${secs}s"
        return "${rule.durationMinutes} min × ($customQuestionCount ÷ ${rule.totalQuestions}) = $formattedTime"
    }

    fun evaluateExam(
        rule: ExamRuleSpec,
        inputs: List<ScoringQuestionInput>
    ): ExamScoreResult {
        var correct = 0
        var wrong = 0
        var unanswered = 0

        val bySubject = linkedMapOf<String, MutableList<ScoringQuestionInput>>()
        val byTopic = linkedMapOf<String, MutableList<ScoringQuestionInput>>()

        inputs.forEach { q ->
            val answer = q.selectedOption?.trim()?.uppercase()
            when {
                answer.isNullOrEmpty() -> unanswered++
                answer == q.correctOption.trim().uppercase() -> correct++
                else -> wrong++
            }
            bySubject.getOrPut(q.subject.ifBlank { "General" }) { mutableListOf() }.add(q)
            byTopic.getOrPut(q.topic.ifBlank { "General" }) { mutableListOf() }.add(q)
        }

        val positiveMarks = correct * rule.marksPerCorrect
        val negativePenalty = wrong * rule.negativeMarkPerWrong
        val unansweredScore = unanswered * rule.unansweredMark
        val obtainedMarks = roundTwo(positiveMarks - negativePenalty + unansweredScore)
        val maxPossible = roundTwo(inputs.size * rule.marksPerCorrect)
        val attempted = correct + wrong
        val accuracy = if (attempted > 0) roundTwo((correct.toDouble() / attempted) * 100.0) else 0.0

        val subjectBreakdown = bySubject.map { (subject, items) ->
            val subCorrect = items.count { it.selectedOption?.equals(it.correctOption, ignoreCase = true) == true }
            val subUnanswered = items.count { it.selectedOption.isNullOrBlank() }
            val subWrong = items.size - subCorrect - subUnanswered
            val subObtained = roundTwo(subCorrect * rule.marksPerCorrect - subWrong * rule.negativeMarkPerWrong + subUnanswered * rule.unansweredMark)
            val subAttempted = subCorrect + subWrong
            SubjectScoreBreakdown(
                subject = subject,
                total = items.size,
                correct = subCorrect,
                wrong = subWrong,
                unanswered = subUnanswered,
                obtainedMarks = subObtained,
                maxMarks = roundTwo(items.size * rule.marksPerCorrect),
                accuracyPercent = if (subAttempted > 0) roundTwo((subCorrect.toDouble() / subAttempted) * 100.0) else 0.0
            )
        }

        val topicBreakdown = byTopic.map { (topic, items) ->
            val topCorrect = items.count { it.selectedOption?.equals(it.correctOption, ignoreCase = true) == true }
            val topAttempted = items.count { !it.selectedOption.isNullOrBlank() }
            TopicScoreBreakdown(
                topic = topic,
                total = items.size,
                correct = topCorrect,
                accuracyPercent = if (topAttempted > 0) roundTwo((topCorrect.toDouble() / topAttempted) * 100.0) else 0.0
            )
        }.sortedByDescending { it.total }

        val passedOverall = if (inputs.size == rule.totalQuestions) {
            obtainedMarks >= rule.overallPassMark
        } else {
            null
        }

        return ExamScoreResult(
            totalQuestions = inputs.size,
            maxPossibleMarks = maxPossible,
            obtainedMarks = obtainedMarks,
            positiveMarks = roundTwo(positiveMarks),
            negativePenalty = roundTwo(negativePenalty),
            correctCount = correct,
            wrongCount = wrong,
            unansweredCount = unanswered,
            accuracyPercent = accuracy,
            marksPerCorrectUsed = rule.marksPerCorrect,
            negativePerWrongUsed = rule.negativeMarkPerWrong,
            unansweredMarkUsed = rule.unansweredMark,
            passedOverall = passedOverall,
            subjectBreakdown = subjectBreakdown,
            topicBreakdown = topicBreakdown
        )
    }

    private fun roundTwo(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
