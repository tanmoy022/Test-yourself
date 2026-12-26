package com.example.data.remote

import androidx.annotation.Keep
import com.example.core.BackupManager
import com.example.data.local.QuestionEntity
import com.example.data.model.QuestionOrigin
import com.example.data.model.ReviewStatus
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Read-only model for centrally published admission questions in `/sharedQuestions/{questionId}`.
 *
 * Integrity guarantees:
 * - Preserves original question wording, source URL, source name, admission year / exam cycle,
 *   university, unit, subject, topic, and original booklet question number.
 * - Unknown origin values fall back to `USER_CREATED` (never fabricated as `AUTHENTIC_PAST`).
 * - Unknown verification values fall back to `NEEDS_MANUAL_REVIEW` (never promoted to `VERIFIED`).
 */
@Keep
@IgnoreExtraProperties
data class SharedQuestionDoc(
    @DocumentId val id: String = "",
    val contentHash: String = "",
    val questionText: String = "",
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val correctOption: String = "",
    val explanation: String = "",
    val university: String = UniversityCode.GENERAL.name,
    val unit: String = "General",
    val subject: String = "General Knowledge",
    val topic: String = "General",
    val examCycle: String = "",
    val admissionYear: String = "",
    val originalNumber: Int? = null,
    val questionType: String = "MCQ",
    val origin: String = "",
    val verificationStatus: String = "",
    val reviewStatus: String = "",
    val sourceName: String = "",
    val sourceUrl: String = "",
    val sourceYear: String = "",
    val verificationNote: String = "",
    @ServerTimestamp val publishedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isCompleteMcq(): Boolean =
        questionText.isNotBlank() &&
            optionA.isNotBlank() &&
            optionB.isNotBlank() &&
            optionC.isNotBlank() &&
            optionD.isNotBlank() &&
            correctOption.trim().uppercase().take(1) in VALID_OPTIONS

    fun resolvedContentHash(): String {
        val candidate = contentHash.trim().ifBlank { id.trim() }
        return if (candidate.length >= 16) candidate else BackupManager.buildContentHash(
            questionText, optionA, optionB, optionC, optionD
        )
    }

    fun toRoomEntity(
        ownerUid: String,
        existingLocalId: Long = 0L,
        preserveBookmarked: Boolean = false,
        preserveHandwrittenNote: String = ""
    ): QuestionEntity {
        val safeOrigin = validOrigin(origin)
        val safeVerification = validVerificationStatus(verificationStatus)
        val safeReview = if (reviewStatus.isNotBlank()) {
            validReviewStatus(reviewStatus)
        } else if (safeVerification == VerificationStatus.VERIFIED.name) {
            ReviewStatus.APPROVED.name
        } else {
            ReviewStatus.PENDING.name
        }

        val resolvedYear = sourceYear.trim().ifBlank { admissionYear.trim() }
        val resolvedCycle = examCycle.trim().ifBlank { resolvedYear }
        val now = System.currentTimeMillis()
        val remoteUpdated = updatedAt?.toDate()?.time ?: publishedAt?.toDate()?.time ?: now
        val remoteCreated = publishedAt?.toDate()?.time ?: remoteUpdated

        return QuestionEntity(
            id = existingLocalId,
            ownerUid = ownerUid,
            contentHash = resolvedContentHash(),
            questionText = questionText,
            optionA = optionA,
            optionB = optionB,
            optionC = optionC,
            optionD = optionD,
            correctOption = validCorrectOption(correctOption),
            explanation = explanation,
            university = validUniversity(university),
            unit = unit.trim().ifBlank { "General" },
            subject = subject.trim().ifBlank { "General Knowledge" },
            topic = topic.trim().ifBlank { "General" },
            examCycle = resolvedCycle,
            originalNumber = originalNumber,
            questionType = questionType.trim().ifBlank { "MCQ" },
            origin = safeOrigin,
            verificationStatus = safeVerification,
            reviewStatus = safeReview,
            sourceName = sourceName.trim(),
            sourceUrl = sourceUrl.trim(),
            sourceYear = resolvedYear,
            verificationNote = verificationNote.trim(),
            handwrittenNote = preserveHandwrittenNote,
            isBookmarked = preserveBookmarked,
            createdAt = remoteCreated,
            updatedAt = remoteUpdated,
            isDeleted = false,
            localDirty = false
        )
    }
}

private val VALID_OPTIONS = setOf("A", "B", "C", "D")

private fun validCorrectOption(opt: String): String =
    opt.trim().uppercase().take(1).takeIf { it in VALID_OPTIONS } ?: "A"

private fun validUniversity(code: String): String =
    UniversityCode.fromName(code).name

private fun validOrigin(origin: String): String =
    QuestionOrigin.fromName(origin).name

private fun validVerificationStatus(status: String): String =
    VerificationStatus.fromName(status).name

private fun validReviewStatus(status: String): String =
    ReviewStatus.fromName(status).name
