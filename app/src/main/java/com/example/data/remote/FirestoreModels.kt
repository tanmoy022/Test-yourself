package com.example.data.remote

import androidx.annotation.Keep
import com.example.core.BackupManager
import com.example.data.local.QuestionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.QuestionOrigin
import com.example.data.model.ReviewStatus
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

data class SnapshotBatch<T>(
    val items: List<T>,
    val isFromCache: Boolean
)

@Keep
@IgnoreExtraProperties
data class UserProfileSettingsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val themeMode: String = AppThemeMode.BLACK_WHITE.storageKey,
    val syncLauncherIcon: Boolean = true,
    val lastBackupAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "displayName" to displayName.take(100),
        "themeMode" to validThemeKey(themeMode),
        "syncLauncherIcon" to syncLauncherIcon,
        "lastBackupAt" to lastBackupAt.coerceAtLeast(0L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "displayName" to displayName.take(100),
        "themeMode" to validThemeKey(themeMode),
        "syncLauncherIcon" to syncLauncherIcon,
        "lastBackupAt" to lastBackupAt.coerceAtLeast(0L),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CloudQuestionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contentHash: String = "",
    val questionText: String = "",
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val correctOption: String = "A",
    val explanation: String = "",
    val university: String = UniversityCode.GENERAL.name,
    val unit: String = "General",
    val subject: String = "General Knowledge",
    val topic: String = "General",
    val examCycle: String = "2025-26",
    val originalNumber: Int? = null,
    val questionType: String = "MCQ",
    val origin: String = QuestionOrigin.USER_CREATED.name,
    val verificationStatus: String = VerificationStatus.NEEDS_MANUAL_REVIEW.name,
    val reviewStatus: String = ReviewStatus.APPROVED.name,
    val sourceName: String = "",
    val sourceUrl: String = "",
    val sourceYear: String = "",
    val verificationNote: String = "",
    val handwrittenNote: String = "",
    val bookmarked: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "userId" to ownerUid,
            "contentHash" to contentHash.take(128),
            "questionText" to questionText.trim().ifBlank { "Untitled question" }.take(4000),
            "optionA" to optionA.trim().ifBlank { "Option A" }.take(1000),
            "optionB" to optionB.trim().ifBlank { "Option B" }.take(1000),
            "optionC" to optionC.trim().ifBlank { "Option C" }.take(1000),
            "optionD" to optionD.trim().ifBlank { "Option D" }.take(1000),
            "correctOption" to validCorrectOption(correctOption),
            "explanation" to explanation.take(4000),
            "university" to validUniversity(university),
            "unit" to unit.trim().ifBlank { "General" }.take(40),
            "subject" to subject.trim().ifBlank { "General Knowledge" }.take(100),
            "topic" to topic.take(160),
            "examCycle" to examCycle.take(40),
            "questionType" to questionType.trim().ifBlank { "MCQ" }.take(40),
            "origin" to validOrigin(origin),
            "verificationStatus" to validVerificationStatus(verificationStatus),
            "reviewStatus" to validReviewStatus(reviewStatus),
            "sourceName" to sourceName.take(300),
            "sourceUrl" to sourceUrl.take(500),
            "sourceYear" to sourceYear.take(40),
            "verificationNote" to verificationNote.take(1000),
            "handwrittenNote" to handwrittenNote.take(1000),
            "bookmarked" to bookmarked,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        originalNumber?.coerceIn(0, 500)?.let { map["originalNumber"] = it }
        return map
    }

    fun toUpdateMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "questionText" to questionText.trim().ifBlank { "Untitled question" }.take(4000),
            "optionA" to optionA.trim().ifBlank { "Option A" }.take(1000),
            "optionB" to optionB.trim().ifBlank { "Option B" }.take(1000),
            "optionC" to optionC.trim().ifBlank { "Option C" }.take(1000),
            "optionD" to optionD.trim().ifBlank { "Option D" }.take(1000),
            "correctOption" to validCorrectOption(correctOption),
            "explanation" to explanation.take(4000),
            "university" to validUniversity(university),
            "unit" to unit.trim().ifBlank { "General" }.take(40),
            "subject" to subject.trim().ifBlank { "General Knowledge" }.take(100),
            "topic" to topic.take(160),
            "examCycle" to examCycle.take(40),
            "questionType" to questionType.trim().ifBlank { "MCQ" }.take(40),
            "origin" to validOrigin(origin),
            "verificationStatus" to validVerificationStatus(verificationStatus),
            "reviewStatus" to validReviewStatus(reviewStatus),
            "sourceName" to sourceName.take(300),
            "sourceUrl" to sourceUrl.take(500),
            "sourceYear" to sourceYear.take(40),
            "verificationNote" to verificationNote.take(1000),
            "handwrittenNote" to handwrittenNote.take(1000),
            "bookmarked" to bookmarked,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        // Explicitly remove originalNumber when cleared so stale values never persist in Firestore.
        if (originalNumber != null) {
            map["originalNumber"] = originalNumber.coerceIn(0, 500)
        } else {
            map["originalNumber"] = FieldValue.delete()
        }
        return map
    }

    fun toRoomEntity(ownerUid: String, existingLocalId: Long = 0L): QuestionEntity = QuestionEntity(
        id = existingLocalId,
        ownerUid = ownerUid,
        contentHash = contentHash.ifBlank { id },
        questionText = questionText,
        optionA = optionA,
        optionB = optionB,
        optionC = optionC,
        optionD = optionD,
        correctOption = validCorrectOption(correctOption),
        explanation = explanation,
        university = validUniversity(university),
        unit = unit,
        subject = subject,
        topic = topic,
        examCycle = examCycle,
        originalNumber = originalNumber,
        questionType = questionType,
        origin = validOrigin(origin),
        verificationStatus = validVerificationStatus(verificationStatus),
        reviewStatus = validReviewStatus(reviewStatus),
        sourceName = sourceName,
        sourceUrl = sourceUrl,
        sourceYear = sourceYear,
        verificationNote = verificationNote,
        handwrittenNote = handwrittenNote,
        isBookmarked = bookmarked,
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
        isDeleted = false,
        localDirty = false
    )

    companion object {
        fun fromRoom(entity: QuestionEntity, ownerUid: String): CloudQuestionDoc {
            val hash = entity.contentHash.ifBlank {
                BackupManager.buildContentHash(
                    entity.questionText,
                    entity.optionA,
                    entity.optionB,
                    entity.optionC,
                    entity.optionD
                )
            }
            return CloudQuestionDoc(
                id = hash,
                userId = ownerUid,
                contentHash = hash,
                questionText = entity.questionText,
                optionA = entity.optionA,
                optionB = entity.optionB,
                optionC = entity.optionC,
                optionD = entity.optionD,
                correctOption = validCorrectOption(entity.correctOption),
                explanation = entity.explanation,
                university = validUniversity(entity.university),
                unit = entity.unit,
                subject = entity.subject,
                topic = entity.topic,
                examCycle = entity.examCycle,
                originalNumber = entity.originalNumber,
                questionType = entity.questionType,
                origin = validOrigin(entity.origin),
                verificationStatus = validVerificationStatus(entity.verificationStatus),
                reviewStatus = validReviewStatus(entity.reviewStatus),
                sourceName = entity.sourceName,
                sourceUrl = entity.sourceUrl,
                sourceYear = entity.sourceYear,
                verificationNote = entity.verificationNote,
                handwrittenNote = entity.handwrittenNote,
                bookmarked = entity.isBookmarked
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudTestAttemptDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val ruleId: String = "",
    val university: String = UniversityCode.GENERAL.name,
    val unit: String = "",
    val examCycle: String = "",
    val sourceMode: String = "",
    val totalQuestions: Int = 0,
    val maxPossibleMarks: Double = 0.0,
    val obtainedMarks: Double = 0.0,
    val positiveMarks: Double = 0.0,
    val negativePenalty: Double = 0.0,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val unansweredCount: Int = 0,
    val accuracyPercent: Double = 0.0,
    val durationAllowedSeconds: Int = 0,
    val timeTakenSeconds: Int = 0,
    val passedOverall: Boolean? = null,
    val marksPerCorrectUsed: Double = 0.0,
    val negativePerWrongUsed: Double = 0.0,
    val autoSubmitted: Boolean = false,
    val subjectBreakdown: List<Map<String, Any>> = emptyList(),
    val topicBreakdown: List<Map<String, Any>> = emptyList(),
    val questionSnapshots: List<Map<String, Any>> = emptyList(),
    val submittedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "userId" to ownerUid,
            "title" to title.trim().ifBlank { "Mock Test" }.take(200),
            "ruleId" to ruleId.trim().ifBlank { "custom" }.take(100),
            "university" to validUniversity(university),
            "unit" to unit.trim().ifBlank { "General" }.take(40),
            "examCycle" to examCycle.take(40),
            "sourceMode" to sourceMode.trim().ifBlank { "MIXED_LABELED" }.take(40),
            "totalQuestions" to totalQuestions.coerceIn(0, 250),
            "maxPossibleMarks" to maxPossibleMarks.coerceIn(0.0, 10000.0),
            "obtainedMarks" to obtainedMarks.coerceIn(-5000.0, 10000.0),
            "positiveMarks" to positiveMarks.coerceIn(0.0, 10000.0),
            "negativePenalty" to negativePenalty.coerceIn(0.0, 10000.0),
            "correctCount" to correctCount.coerceIn(0, 250),
            "wrongCount" to wrongCount.coerceIn(0, 250),
            "unansweredCount" to unansweredCount.coerceIn(0, 250),
            "accuracyPercent" to accuracyPercent.coerceIn(0.0, 100.0),
            "durationAllowedSeconds" to durationAllowedSeconds.coerceIn(0, 36000),
            "timeTakenSeconds" to timeTakenSeconds.coerceIn(0, 36000),
            "marksPerCorrectUsed" to marksPerCorrectUsed.coerceIn(0.0, 100.0),
            "negativePerWrongUsed" to negativePerWrongUsed.coerceIn(0.0, 100.0),
            "autoSubmitted" to autoSubmitted,
            "subjectBreakdown" to subjectBreakdown.take(40),
            "topicBreakdown" to topicBreakdown.take(100),
            "questionSnapshots" to questionSnapshots.take(120),
            "submittedAtMs" to submittedAtMs.coerceAtLeast(0L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        passedOverall?.let { map["passedOverall"] = it }
        return map
    }

    fun toRoomEntity(ownerUid: String, existingLocalId: Long = 0L): TestAttemptEntity = TestAttemptEntity(
        id = existingLocalId,
        ownerUid = ownerUid,
        title = title,
        ruleId = ruleId,
        university = validUniversity(university),
        unit = unit,
        examCycle = examCycle,
        sourceMode = sourceMode,
        totalQuestions = totalQuestions,
        maxPossibleMarks = maxPossibleMarks,
        obtainedMarks = obtainedMarks,
        positiveMarks = positiveMarks,
        negativePenalty = negativePenalty,
        correctCount = correctCount,
        wrongCount = wrongCount,
        unansweredCount = unansweredCount,
        accuracyPercent = accuracyPercent,
        durationAllowedSeconds = durationAllowedSeconds,
        timeTakenSeconds = timeTakenSeconds,
        passedOverall = passedOverall,
        marksPerCorrectUsed = marksPerCorrectUsed,
        negativePerWrongUsed = negativePerWrongUsed,
        autoSubmitted = autoSubmitted,
        subjectBreakdownJson = listOfMapsToJsonString(subjectBreakdown),
        topicBreakdownJson = listOfMapsToJsonString(topicBreakdown),
        questionSnapshotsJson = listOfMapsToJsonString(questionSnapshots),
        submittedAt = if (submittedAtMs > 0L) submittedAtMs else (createdAt?.toDate()?.time ?: System.currentTimeMillis()),
        updatedAt = updatedAt?.toDate()?.time ?: submittedAtMs,
        isDeleted = false,
        localDirty = false
    )

    companion object {
        fun buildDocId(attempt: TestAttemptEntity): String {
            val safeRule = attempt.ruleId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "custom" }
            return "att_${attempt.submittedAt}_$safeRule".take(120)
        }

        fun fromRoom(entity: TestAttemptEntity, ownerUid: String): CloudTestAttemptDoc = CloudTestAttemptDoc(
            id = buildDocId(entity),
            userId = ownerUid,
            title = entity.title,
            ruleId = entity.ruleId,
            university = validUniversity(entity.university),
            unit = entity.unit,
            examCycle = entity.examCycle,
            sourceMode = entity.sourceMode,
            totalQuestions = entity.totalQuestions,
            maxPossibleMarks = entity.maxPossibleMarks,
            obtainedMarks = entity.obtainedMarks,
            positiveMarks = entity.positiveMarks,
            negativePenalty = entity.negativePenalty,
            correctCount = entity.correctCount,
            wrongCount = entity.wrongCount,
            unansweredCount = entity.unansweredCount,
            accuracyPercent = entity.accuracyPercent,
            durationAllowedSeconds = entity.durationAllowedSeconds,
            timeTakenSeconds = entity.timeTakenSeconds,
            passedOverall = entity.passedOverall,
            marksPerCorrectUsed = entity.marksPerCorrectUsed,
            negativePerWrongUsed = entity.negativePerWrongUsed,
            autoSubmitted = entity.autoSubmitted,
            subjectBreakdown = jsonArrayStringToListOfMaps(entity.subjectBreakdownJson),
            topicBreakdown = jsonArrayStringToListOfMaps(entity.topicBreakdownJson),
            questionSnapshots = jsonArrayStringToListOfMaps(entity.questionSnapshotsJson),
            submittedAtMs = entity.submittedAt
        )
    }
}

private fun validThemeKey(key: String): String =
    AppThemeMode.fromKey(key).storageKey

private fun validCorrectOption(opt: String): String =
    opt.trim().uppercase().take(1).takeIf { it in listOf("A", "B", "C", "D") } ?: "A"

private fun validUniversity(code: String): String =
    UniversityCode.fromName(code).name

private fun validOrigin(origin: String): String =
    QuestionOrigin.fromName(origin).name

private fun validVerificationStatus(status: String): String =
    VerificationStatus.fromName(status).name

private fun validReviewStatus(status: String): String =
    ReviewStatus.fromName(status).name

private fun jsonArrayStringToListOfMaps(json: String): List<Map<String, Any>> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val map = mutableMapOf<String, Any>()
                obj.keys().forEach { key ->
                    val value = obj.opt(key)
                    if (value != null && value != JSONObject.NULL) {
                        map[key] = value
                    }
                }
                add(map)
            }
        }
    }.getOrDefault(emptyList())
}

private fun listOfMapsToJsonString(items: List<Map<String, Any>>): String {
    val arr = JSONArray()
    items.forEach { map ->
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        arr.put(obj)
    }
    return arr.toString()
}
