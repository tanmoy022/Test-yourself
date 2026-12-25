package com.example.data.remote

import com.example.data.local.QuestionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.model.AppThemeMode
import org.json.JSONObject

object OutboxEntityTypes {
    const val QUESTION = "QUESTION"
    const val QUESTION_REPLACE = "QUESTION_REPLACE"
    const val ATTEMPT = "ATTEMPT"
    const val SETTINGS = "SETTINGS"
}

object OutboxOperations {
    const val UPSERT = "UPSERT"
    const val BOOKMARK = "BOOKMARK"
    const val REVIEW_STATUS = "REVIEW_STATUS"
    const val RENAME = "RENAME"
    const val DELETE = "DELETE"
    const val REPLACE_HASH = "REPLACE_HASH"
}

data class SyncFlushReport(
    val succeededCount: Int = 0,
    val failedCount: Int = 0,
    val remainingPendingCount: Int = 0,
    val firstError: String? = null
)

object OutboxPayloadCodec {

    fun encodeQuestion(entity: QuestionEntity): String = JSONObject().apply {
        put("ownerUid", entity.ownerUid)
        put("contentHash", entity.contentHash)
        put("questionText", entity.questionText)
        put("optionA", entity.optionA)
        put("optionB", entity.optionB)
        put("optionC", entity.optionC)
        put("optionD", entity.optionD)
        put("correctOption", entity.correctOption)
        put("explanation", entity.explanation)
        put("university", entity.university)
        put("unit", entity.unit)
        put("subject", entity.subject)
        put("topic", entity.topic)
        put("examCycle", entity.examCycle)
        if (entity.originalNumber != null) put("originalNumber", entity.originalNumber) else put("originalNumber", JSONObject.NULL)
        put("questionType", entity.questionType)
        put("origin", entity.origin)
        put("verificationStatus", entity.verificationStatus)
        put("reviewStatus", entity.reviewStatus)
        put("sourceName", entity.sourceName)
        put("sourceUrl", entity.sourceUrl)
        put("sourceYear", entity.sourceYear)
        put("verificationNote", entity.verificationNote)
        put("handwrittenNote", entity.handwrittenNote)
        put("isBookmarked", entity.isBookmarked)
    }.toString()

    fun decodeQuestion(json: String, fallbackUid: String): QuestionEntity {
        val o = JSONObject(json)
        val origNum = if (o.isNull("originalNumber")) null else o.optInt("originalNumber")
        return QuestionEntity(
            ownerUid = o.optString("ownerUid", fallbackUid).ifBlank { fallbackUid },
            contentHash = o.optString("contentHash"),
            questionText = o.optString("questionText"),
            optionA = o.optString("optionA"),
            optionB = o.optString("optionB"),
            optionC = o.optString("optionC"),
            optionD = o.optString("optionD"),
            correctOption = o.optString("correctOption", "A"),
            explanation = o.optString("explanation"),
            university = o.optString("university", "GENERAL"),
            unit = o.optString("unit", "General"),
            subject = o.optString("subject", "General Knowledge"),
            topic = o.optString("topic", "General"),
            examCycle = o.optString("examCycle", "2025-26"),
            originalNumber = origNum,
            questionType = o.optString("questionType", "MCQ"),
            origin = o.optString("origin", "USER_CREATED"),
            verificationStatus = o.optString("verificationStatus", "NEEDS_MANUAL_REVIEW"),
            reviewStatus = o.optString("reviewStatus", "APPROVED"),
            sourceName = o.optString("sourceName"),
            sourceUrl = o.optString("sourceUrl"),
            sourceYear = o.optString("sourceYear"),
            verificationNote = o.optString("verificationNote"),
            handwrittenNote = o.optString("handwrittenNote"),
            isBookmarked = o.optBoolean("isBookmarked", false)
        )
    }

    fun encodeReplaceHash(oldHash: String, updated: QuestionEntity): String = JSONObject().apply {
        put("oldHash", oldHash)
        put("question", JSONObject(encodeQuestion(updated)))
    }.toString()

    fun decodeReplaceHash(json: String, fallbackUid: String): Pair<String, QuestionEntity> {
        val o = JSONObject(json)
        val oldHash = o.optString("oldHash")
        val question = decodeQuestion(o.getJSONObject("question").toString(), fallbackUid)
        return oldHash to question
    }

    fun encodeAttempt(attempt: TestAttemptEntity): String = JSONObject().apply {
        put("ownerUid", attempt.ownerUid)
        put("title", attempt.title)
        put("ruleId", attempt.ruleId)
        put("university", attempt.university)
        put("unit", attempt.unit)
        put("examCycle", attempt.examCycle)
        put("sourceMode", attempt.sourceMode)
        put("totalQuestions", attempt.totalQuestions)
        put("maxPossibleMarks", attempt.maxPossibleMarks)
        put("obtainedMarks", attempt.obtainedMarks)
        put("positiveMarks", attempt.positiveMarks)
        put("negativePenalty", attempt.negativePenalty)
        put("correctCount", attempt.correctCount)
        put("wrongCount", attempt.wrongCount)
        put("unansweredCount", attempt.unansweredCount)
        put("accuracyPercent", attempt.accuracyPercent)
        put("durationAllowedSeconds", attempt.durationAllowedSeconds)
        put("timeTakenSeconds", attempt.timeTakenSeconds)
        if (attempt.passedOverall != null) put("passedOverall", attempt.passedOverall) else put("passedOverall", JSONObject.NULL)
        put("marksPerCorrectUsed", attempt.marksPerCorrectUsed)
        put("negativePerWrongUsed", attempt.negativePerWrongUsed)
        put("autoSubmitted", attempt.autoSubmitted)
        put("subjectBreakdownJson", attempt.subjectBreakdownJson)
        put("topicBreakdownJson", attempt.topicBreakdownJson)
        put("questionSnapshotsJson", attempt.questionSnapshotsJson)
        put("submittedAt", attempt.submittedAt)
    }.toString()

    fun decodeAttempt(json: String, fallbackUid: String): TestAttemptEntity {
        val o = JSONObject(json)
        val passed = if (o.isNull("passedOverall")) null else o.optBoolean("passedOverall")
        return TestAttemptEntity(
            ownerUid = o.optString("ownerUid", fallbackUid).ifBlank { fallbackUid },
            title = o.optString("title"),
            ruleId = o.optString("ruleId"),
            university = o.optString("university", "GENERAL"),
            unit = o.optString("unit"),
            examCycle = o.optString("examCycle"),
            sourceMode = o.optString("sourceMode"),
            totalQuestions = o.optInt("totalQuestions"),
            maxPossibleMarks = o.optDouble("maxPossibleMarks"),
            obtainedMarks = o.optDouble("obtainedMarks"),
            positiveMarks = o.optDouble("positiveMarks"),
            negativePenalty = o.optDouble("negativePenalty"),
            correctCount = o.optInt("correctCount"),
            wrongCount = o.optInt("wrongCount"),
            unansweredCount = o.optInt("unansweredCount"),
            accuracyPercent = o.optDouble("accuracyPercent"),
            durationAllowedSeconds = o.optInt("durationAllowedSeconds"),
            timeTakenSeconds = o.optInt("timeTakenSeconds"),
            passedOverall = passed,
            marksPerCorrectUsed = o.optDouble("marksPerCorrectUsed"),
            negativePerWrongUsed = o.optDouble("negativePerWrongUsed"),
            autoSubmitted = o.optBoolean("autoSubmitted"),
            subjectBreakdownJson = o.optString("subjectBreakdownJson", "[]"),
            topicBreakdownJson = o.optString("topicBreakdownJson", "[]"),
            questionSnapshotsJson = o.optString("questionSnapshotsJson", "[]"),
            submittedAt = o.optLong("submittedAt")
        )
    }

    fun encodeSettings(themeMode: AppThemeMode, syncLauncherIcon: Boolean, lastBackupAt: Long): String =
        JSONObject().apply {
            put("themeMode", themeMode.storageKey)
            put("syncLauncherIcon", syncLauncherIcon)
            put("lastBackupAt", lastBackupAt)
        }.toString()

    fun decodeSettings(json: String): Triple<AppThemeMode, Boolean, Long> {
        val o = JSONObject(json)
        return Triple(
            AppThemeMode.fromKey(o.optString("themeMode")),
            o.optBoolean("syncLauncherIcon", true),
            o.optLong("lastBackupAt", 0L)
        )
    }

    fun encodeBookmark(bookmarked: Boolean): String = JSONObject().apply {
        put("bookmarked", bookmarked)
    }.toString()

    fun decodeBookmark(json: String): Boolean = JSONObject(json).optBoolean("bookmarked", false)

    fun encodeReviewStatus(status: String): String = JSONObject().apply {
        put("reviewStatus", status)
    }.toString()

    fun decodeReviewStatus(json: String): String = JSONObject(json).optString("reviewStatus", "APPROVED")

    fun encodeRenameAttempt(title: String, submittedAt: Long, ruleId: String): String = JSONObject().apply {
        put("title", title)
        put("submittedAt", submittedAt)
        put("ruleId", ruleId)
    }.toString()

    fun encodeDeleteAttempt(submittedAt: Long, ruleId: String): String = JSONObject().apply {
        put("submittedAt", submittedAt)
        put("ruleId", ruleId)
    }.toString()
}
