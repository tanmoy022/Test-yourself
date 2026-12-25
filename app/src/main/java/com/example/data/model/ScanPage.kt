package com.example.data.model

import android.net.Uri
import java.util.UUID

data class ScanPage(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val label: String,
    val rotationDegrees: Int = 0,
    val isProcessed: Boolean = false,
    val isProcessing: Boolean = false,
    val ocrRawText: String = "",
    val detectedContentTypes: List<String> = emptyList(),
    val handwrittenMarksDetected: List<String> = emptyList(),
    val preservedHandwrittenNotes: List<String> = emptyList(),
    val extractedSummary: String = "",
    val errorMessage: String? = null
)

data class GeneratedMcqDraft(
    val id: String = UUID.randomUUID().toString(),
    val questionText: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctOption: String,
    val explanation: String,
    val subject: String,
    val topic: String,
    val questionType: QuestionType,
    val sourceExcerpt: String,
    val handwrittenWarning: String = "",
    val validationChecks: ValidationChecklist = ValidationChecklist(),
    val verificationStatus: VerificationStatus = VerificationStatus.NEEDS_MANUAL_REVIEW,
    val verificationNote: String = ""
)

data class ValidationChecklist(
    val isReadable: Boolean = true,
    val meaningPreserved: Boolean = true,
    val answerSupportedBySource: Boolean = false,
    val optionsRelevant: Boolean = true,
    val singleCorrectOption: Boolean = true,
    val threeIncorrectDistractors: Boolean = true,
    val explanationAccurate: Boolean = false,
    val sourceReliable: Boolean = false
) {
    val passedCount: Int
        get() = listOf(
            isReadable, meaningPreserved, answerSupportedBySource, optionsRelevant,
            singleCorrectOption, threeIncorrectDistractors, explanationAccurate, sourceReliable
        ).count { it }
}
