package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

const val LEGACY_OWNER_UID = "__legacy__"
const val LOCAL_OWNER_UID = "local_device"

@Entity(
    tableName = "questions",
    indices = [
        Index(value = ["ownerUid", "contentHash"], unique = true),
        Index(value = ["ownerUid", "isDeleted"]),
        Index(value = ["ownerUid", "university", "unit", "examCycle"]),
        Index(value = ["ownerUid", "reviewStatus"]),
        Index(value = ["ownerUid", "origin"]),
        Index(value = ["ownerUid", "isBookmarked"])
    ]
)
data class QuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUid: String = "",
    val contentHash: String,
    val questionText: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctOption: String,
    val explanation: String,
    val university: String,
    val unit: String,
    val subject: String,
    val topic: String,
    val examCycle: String,
    val originalNumber: Int? = null,
    val questionType: String,
    val origin: String,
    val verificationStatus: String,
    val reviewStatus: String,
    val sourceName: String,
    val sourceUrl: String = "",
    val sourceYear: String = "",
    val verificationNote: String = "",
    val handwrittenNote: String = "",
    val isBookmarked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val localDirty: Boolean = false
)

@Entity(
    tableName = "exam_rules",
    indices = [Index(value = ["university", "unit", "examCycle"], unique = true)]
)
data class ExamRuleEntity(
    @PrimaryKey val id: String,
    val university: String,
    val unit: String,
    val unitTitle: String,
    val examCycle: String,
    val totalQuestions: Int,
    val totalMarks: Double,
    val durationMinutes: Int,
    val marksPerCorrect: Double,
    val negativeMarkPerWrong: Double,
    val unansweredMark: Double,
    val overallPassMark: Double,
    val secondTimeDeduction: Double?,
    val examFormat: String,
    val distributionsJson: String,
    val restrictionsJson: String,
    val officialSourceName: String,
    val officialSourceUrl: String,
    val verifiedCycleNote: String
)

@Entity(
    tableName = "archive_status",
    indices = [Index(value = ["university", "unit", "examCycle"], unique = true)]
)
data class ArchiveStatusEntity(
    @PrimaryKey val id: String,
    val university: String,
    val unit: String,
    val examCycle: String,
    val expectedQuestions: Int,
    val verifiedQuestionsCount: Int,
    val status: String, // COMPLETE, PARTIAL, NOT_AVAILABLE
    val sourceNote: String,
    val officialSourceUrl: String,
    val lastCheckedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "test_attempts",
    indices = [
        Index(value = ["ownerUid", "submittedAt"]),
        Index(value = ["ownerUid", "ruleId", "submittedAt"]),
        Index(value = ["ownerUid", "isDeleted"])
    ]
)
data class TestAttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUid: String = "",
    val title: String,
    val ruleId: String,
    val university: String,
    val unit: String,
    val examCycle: String,
    val sourceMode: String,
    val totalQuestions: Int,
    val maxPossibleMarks: Double,
    val obtainedMarks: Double,
    val positiveMarks: Double,
    val negativePenalty: Double,
    val correctCount: Int,
    val wrongCount: Int,
    val unansweredCount: Int,
    val accuracyPercent: Double,
    val durationAllowedSeconds: Int,
    val timeTakenSeconds: Int,
    val passedOverall: Boolean?,
    val marksPerCorrectUsed: Double,
    val negativePerWrongUsed: Double,
    val autoSubmitted: Boolean,
    val subjectBreakdownJson: String,
    val topicBreakdownJson: String,
    val questionSnapshotsJson: String,
    val submittedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val localDirty: Boolean = false
)

@Entity(tableName = "active_exam_draft")
data class DraftExamSessionEntity(
    @PrimaryKey val ownerUid: String = "",
    val title: String,
    val ruleId: String,
    val sourceMode: String,
    val questionIdsJson: String,
    val answersJson: String,
    val markedForReviewJson: String,
    val currentIndex: Int,
    val remainingSeconds: Int,
    val totalAllowedSeconds: Int,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sync_outbox",
    indices = [
        Index(value = ["ownerUid", "createdAt"]),
        Index(value = ["ownerUid", "entityType", "entityKey"], unique = true)
    ]
)
data class SyncOutboxEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUid: String,
    val entityType: String, // QUESTION, QUESTION_REPLACE, ATTEMPT, SETTINGS
    val entityKey: String,  // contentHash, newContentHash, attemptDocId, or uid
    val operation: String,  // UPSERT, BOOKMARK, REVIEW_STATUS, DELETE, REPLACE_HASH
    val payloadJson: String,
    val createdAt: Long = System.currentTimeMillis(),
    val retryCount: Int = 0,
    val lastError: String? = null
)
