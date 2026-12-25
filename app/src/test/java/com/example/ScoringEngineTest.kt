package com.example

import com.example.core.BackupManager
import com.example.data.local.OfficialExamSeedData
import com.example.data.model.ScoringEngine
import com.example.data.model.ScoringQuestionInput
import com.example.data.model.UniversityCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoringEngineTest {

    private val allRules = OfficialExamSeedData.buildOfficialRuleSpecs()

    private fun rule(id: String) = allRules.first { it.id == id }

    @Test
    fun proportionalDuration_matchesOfficialExample() {
        val cuB = rule("CU_B_2025-26")
        assertEquals(60 * 60, ScoringEngine.calculateProportionalDurationSeconds(cuB, 100))
        assertEquals(9 * 60, ScoringEngine.calculateProportionalDurationSeconds(cuB, 15))
        assertEquals("60 min × (15 ÷ 100) = 9 min", ScoringEngine.formatDurationFormula(cuB, 15))
    }

    @Test
    fun proportionalDuration_minimumOneMinuteForTinyCustomTests() {
        val gstA = rule("GST_A_2025-26")
        assertEquals(60, ScoringEngine.calculateProportionalDurationSeconds(gstA, 1))
    }

    @Test
    fun evaluateExam_appliesExactNegativeMarkingAndSubjectBreakdowns() {
        val cuB = rule("CU_B_2025-26")
        val inputs = listOf(
            ScoringQuestionInput(1, "Bangla", "Grammar", "A", "A", "AI_GENERATED"),
            ScoringQuestionInput(2, "Bangla", "Literature", "B", "C", "AI_GENERATED"),
            ScoringQuestionInput(3, "English", "Vocabulary", "D", "D", "AUTHENTIC_PAST"),
            ScoringQuestionInput(4, "General Knowledge", "History", "C", null, "AUTHENTIC_PAST")
        )
        val result = ScoringEngine.evaluateExam(cuB, inputs)

        assertEquals(4, result.totalQuestions)
        assertEquals(2, result.correctCount)
        assertEquals(1, result.wrongCount)
        assertEquals(1, result.unansweredCount)
        assertEquals(2.0, result.positiveMarks, 0.001)
        assertEquals(0.25, result.negativePenalty, 0.001)
        assertEquals(1.75, result.obtainedMarks, 0.001)
        assertEquals(4.0, result.maxPossibleMarks, 0.001)
        assertEquals(66.67, result.accuracyPercent, 0.01)
        assertNull(result.passedOverall) // Partial custom test should not claim full-paper pass/fail
        assertEquals(3, result.subjectBreakdown.size)
    }

    @Test
    fun evaluateExam_supportsCustomNonStandardRuleWithoutHardcoding() {
        val customRule = rule("GST_A_2025-26").copy(
            totalQuestions = 2,
            totalMarks = 4.0,
            marksPerCorrect = 2.0,
            negativeMarkPerWrong = 0.5,
            overallPassMark = 1.5
        )
        val result = ScoringEngine.evaluateExam(
            customRule,
            listOf(
                ScoringQuestionInput(1, "Physics", "Mechanics", "A", "A", "AI_GENERATED"),
                ScoringQuestionInput(2, "Chemistry", "Organic", "B", "C", "AI_GENERATED")
            )
        )
        assertEquals(2.0, result.positiveMarks, 0.001)
        assertEquals(0.5, result.negativePenalty, 0.001)
        assertEquals(1.5, result.obtainedMarks, 0.001)
        assertEquals(true, result.passedOverall)
    }

    @Test
    fun officialSeedData_containsSeparateCuAndGstRulesAndZeroFakePastQuestions() {
        val cuRules = allRules.filter { it.university == UniversityCode.CU }
        val gstRules = allRules.filter { it.university == UniversityCode.GST }
        assertEquals(10, cuRules.size) // 2 units x 5 cycles
        assertEquals(15, gstRules.size) // 3 units x 5 cycles

        assertTrue(cuRules.all { it.overallPassMark == 40.0 })
        assertTrue(gstRules.all { it.overallPassMark == 30.0 })

        val archives = OfficialExamSeedData.buildInitialArchiveStatusEntities()
        assertEquals(25, archives.size)
        assertTrue(archives.all { it.verifiedQuestionsCount == 0 && it.status == "NOT_AVAILABLE" })
    }

    @Test
    fun backupHash_normalizesWhitespaceAndCaseForDuplicatePrevention() {
        val h1 = BackupManager.buildContentHash("Capital of Bangladesh?", "Dhaka", "Chattogram", "Sylhet", "Khulna")
        val h2 = BackupManager.buildContentHash("  capital   of bangladesh? ", "dhaka", "chattogram", "sylhet", "khulna")
        val h3 = BackupManager.buildContentHash("Capital of India?", "New Delhi", "Mumbai", "Kolkata", "Chennai")
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }
}
