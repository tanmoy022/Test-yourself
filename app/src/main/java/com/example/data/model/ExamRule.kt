package com.example.data.model

data class SubjectDistribution(
    val subject: String,
    val questionCount: Int,
    val marksPerQuestion: Double = 1.0,
    val sectionPassMark: Double? = null,
    val isCompulsory: Boolean = true,
    val note: String = ""
)

data class ExamRuleSpec(
    val id: String,
    val university: UniversityCode,
    val unit: String,
    val unitTitle: String,
    val examCycle: String,
    val totalQuestions: Int,
    val totalMarks: Double,
    val durationMinutes: Int,
    val marksPerCorrect: Double,
    val negativeMarkPerWrong: Double,
    val unansweredMark: Double = 0.0,
    val overallPassMark: Double,
    val secondTimeDeduction: Double? = null,
    val examFormat: String = "MCQ",
    val distributions: List<SubjectDistribution>,
    val restrictions: List<String>,
    val officialSourceName: String,
    val officialSourceUrl: String,
    val verifiedCycleNote: String
)
