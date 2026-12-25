package com.example.core

import android.content.Context
import android.net.Uri
import com.example.data.local.QuestionEntity
import com.example.data.model.QuestionOrigin
import com.example.data.model.QuestionType
import com.example.data.model.ReviewStatus
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class ImportResult(
    val importedCount: Int,
    val duplicateCount: Int,
    val errorCount: Int,
    val message: String
)

/**
 * Exports and imports the local Question Bank using Android's zero-permission SAF documents.
 * Uses plain versioned JSON so users can back up, restore, or import verified CU/GST papers.
 */
object BackupManager {

    private const val BACKUP_FORMAT = "test_yourself_backup"
    private const val BACKUP_VERSION = 1

    fun buildContentHash(questionText: String, optionA: String, optionB: String, optionC: String, optionD: String): String {
        val normalized = listOf(questionText, optionA, optionB, optionC, optionD)
            .joinToString("|") { it.trim().lowercase().replace(Regex("\\s+"), " ") }
        val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun exportQuestionsToUri(
        context: Context,
        uri: Uri,
        questions: List<QuestionEntity>
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject().apply {
                put("format", BACKUP_FORMAT)
                put("version", BACKUP_VERSION)
                put("exportedAt", System.currentTimeMillis())
                put("questionCount", questions.size)
                val array = JSONArray()
                questions.forEach { q ->
                    array.put(JSONObject().apply {
                        put("questionText", q.questionText)
                        put("optionA", q.optionA)
                        put("optionB", q.optionB)
                        put("optionC", q.optionC)
                        put("optionD", q.optionD)
                        put("correctOption", q.correctOption)
                        put("explanation", q.explanation)
                        put("university", q.university)
                        put("unit", q.unit)
                        put("subject", q.subject)
                        put("topic", q.topic)
                        put("examCycle", q.examCycle)
                        put("originalNumber", q.originalNumber ?: JSONObject.NULL)
                        put("questionType", q.questionType)
                        put("origin", q.origin)
                        put("verificationStatus", q.verificationStatus)
                        put("reviewStatus", q.reviewStatus)
                        put("sourceName", q.sourceName)
                        put("sourceUrl", q.sourceUrl)
                        put("sourceYear", q.sourceYear)
                        put("verificationNote", q.verificationNote)
                        put("handwrittenNote", q.handwrittenNote)
                        put("isBookmarked", q.isBookmarked)
                    })
                }
                put("questions", array)
            }
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open destination file for writing.")
            questions.size
        }
    }

    suspend fun parseQuestionsFromUri(
        context: Context,
        uri: Uri,
        defaultOrigin: QuestionOrigin? = null
    ): Result<List<QuestionEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to read selected file.")

            parseQuestionsFromJsonString(text, defaultOrigin)
        }
    }

    fun parseQuestionsFromJsonString(
        rawJson: String,
        defaultOrigin: QuestionOrigin? = null
    ): List<QuestionEntity> {
        val trimmed = rawJson.trim()
        val array = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
            root.optJSONArray("questions") ?: JSONArray()
        }

        val now = System.currentTimeMillis()
        val parsed = mutableListOf<QuestionEntity>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val questionText = obj.optString("questionText").trim()
            val optionA = obj.optString("optionA").trim()
            val optionB = obj.optString("optionB").trim()
            val optionC = obj.optString("optionC").trim()
            val optionD = obj.optString("optionD").trim()
            val correct = obj.optString("correctOption", "A").trim().uppercase().take(1)
            if (questionText.isBlank() || optionA.isBlank() || optionB.isBlank() ||
                optionC.isBlank() || optionD.isBlank() || correct !in listOf("A", "B", "C", "D")
            ) {
                continue
            }
            val origin = defaultOrigin?.name ?: obj.optString("origin", QuestionOrigin.USER_CREATED.name)
            val verification = obj.optString(
                "verificationStatus",
                if (origin == QuestionOrigin.AUTHENTIC_PAST.name) VerificationStatus.UNVERIFIED.name
                else VerificationStatus.NEEDS_MANUAL_REVIEW.name
            )
            parsed += QuestionEntity(
                contentHash = buildContentHash(questionText, optionA, optionB, optionC, optionD),
                questionText = questionText,
                optionA = optionA,
                optionB = optionB,
                optionC = optionC,
                optionD = optionD,
                correctOption = correct,
                explanation = obj.optString("explanation").trim(),
                university = obj.optString("university", UniversityCode.GENERAL.name),
                unit = obj.optString("unit", "General"),
                subject = obj.optString("subject", "General Knowledge").ifBlank { "General Knowledge" },
                topic = obj.optString("topic", "General").ifBlank { "General" },
                examCycle = obj.optString("examCycle", "2025-26").ifBlank { "2025-26" },
                originalNumber = if (obj.isNull("originalNumber")) null else obj.optInt("originalNumber"),
                questionType = obj.optString("questionType", QuestionType.MCQ.name),
                origin = origin,
                verificationStatus = verification,
                reviewStatus = obj.optString("reviewStatus", ReviewStatus.APPROVED.name),
                sourceName = obj.optString("sourceName", "Imported JSON"),
                sourceUrl = obj.optString("sourceUrl"),
                sourceYear = obj.optString("sourceYear"),
                verificationNote = obj.optString("verificationNote", "Imported via JSON backup."),
                handwrittenNote = obj.optString("handwrittenNote"),
                isBookmarked = obj.optBoolean("isBookmarked", false),
                createdAt = now,
                updatedAt = now
            )
        }
        return parsed
    }
}
