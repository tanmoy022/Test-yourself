package com.example.data.repository

import com.example.core.BackupManager
import com.example.core.ImportResult
import com.example.data.local.ArchiveDao
import com.example.data.local.ArchiveStatusEntity
import com.example.data.local.DraftExamSessionEntity
import com.example.data.local.DraftSessionDao
import com.example.data.local.ExamRuleDao
import com.example.data.local.LOCAL_OWNER_UID
import com.example.data.local.OfficialExamSeedData
import com.example.data.local.OfficialExamSeedData.toSpec
import com.example.data.local.QuestionDao
import com.example.data.local.QuestionEntity
import com.example.data.local.TestAttemptDao
import com.example.data.local.TestAttemptEntity
import com.example.data.model.ArchiveStatus
import com.example.data.model.ExamRuleSpec
import com.example.data.model.QuestionOrigin
import com.example.data.model.ReviewStatus
import com.example.data.remote.SharedQuestionDoc
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed interface QuestionSaveOutcome {
    data class Saved(val id: Long) : QuestionSaveOutcome
    data class DuplicateConflict(val message: String) : QuestionSaveOutcome
    data class Failure(val message: String) : QuestionSaveOutcome
}

data class SharedMergeResult(
    val addedCount: Int,
    val updatedCount: Int,
    val skippedCount: Int,
    val totalRemoteCount: Int
) {
    val summaryMessage: String
        get() = when {
            totalRemoteCount == 0 -> "No published shared questions available yet."
            addedCount == 0 && updatedCount == 0 -> "Already up to date ($totalRemoteCount shared question(s) checked)."
            else -> "Updated shared bank: $addedCount new, $updatedCount updated ($totalRemoteCount checked)."
        }
}

/**
 * Local-only Room repository for the device's Question Bank (downloaded shared questions,
 * user-created/scanned MCQs, approved AI drafts, and bookmarks).
 * No personal edits, bookmarks, or deletions are ever uploaded to the cloud.
 */
class QuestionRepository(
    private val questionDao: QuestionDao,
    private val archiveDao: ArchiveDao,
    private val localOwnerId: String = LOCAL_OWNER_UID
) {
    val allQuestions: Flow<List<QuestionEntity>> = questionDao.observeAllForUser(localOwnerId)
    val approvedQuestions: Flow<List<QuestionEntity>> = questionDao.observeApprovedForUser(localOwnerId)
    val pendingReviewQuestions: Flow<List<QuestionEntity>> = questionDao.observePendingReviewForUser(localOwnerId)
    val bookmarkedQuestions: Flow<List<QuestionEntity>> = questionDao.observeBookmarkedForUser(localOwnerId)
    val approvedCount: Flow<Int> = questionDao.observeApprovedCountForUser(localOwnerId)
    val pendingCount: Flow<Int> = questionDao.observePendingCountForUser(localOwnerId)
    val bookmarkCount: Flow<Int> = questionDao.observeBookmarkCountForUser(localOwnerId)
    val totalAuthenticCount: Flow<Int> = questionDao.observeTotalAuthenticCountForUser(localOwnerId)

    /**
     * Losslessly consolidates any pre-existing local rows created under prior UID or
     * legacy v1 migration owners into `localOwnerId` without overwriting duplicates.
     */
    suspend fun consolidateLegacyLocalRows(): Int {
        val otherRows = questionDao.getRowsNotOwnedBy(localOwnerId)
        var moved = 0
        otherRows.forEach { row ->
            val existing = questionDao.findByHashForUser(localOwnerId, row.contentHash)
            if (existing == null) {
                questionDao.assignToLocalOwner(row.id, localOwnerId, row.updatedAt)
                moved++
            }
        }
        if (moved > 0) {
            refreshAllArchiveStatuses()
        }
        return moved
    }

    suspend fun getAllSnapshot(): List<QuestionEntity> =
        questionDao.getActiveSnapshotForUser(localOwnerId)

    suspend fun getByIds(ids: List<Long>): List<QuestionEntity> =
        if (ids.isEmpty()) emptyList() else questionDao.getByIdsForUser(localOwnerId, ids)

    suspend fun insertWithDedup(question: QuestionEntity): QuestionSaveOutcome {
        val hash = BackupManager.buildContentHash(
            question.questionText,
            question.optionA,
            question.optionB,
            question.optionC,
            question.optionD
        )
        val existing = questionDao.findByHashForUser(localOwnerId, hash)
        if (existing != null && !existing.isDeleted) {
            return QuestionSaveOutcome.DuplicateConflict("Duplicate question already exists in your Question Bank.")
        }

        val now = System.currentTimeMillis()
        val id: Long = if (existing != null && existing.isDeleted) {
            val revived = question.copy(
                id = existing.id,
                ownerUid = localOwnerId,
                contentHash = hash,
                updatedAt = now,
                isDeleted = false,
                localDirty = false
            )
            questionDao.update(revived)
            existing.id
        } else {
            val hashed = question.copy(
                ownerUid = localOwnerId,
                contentHash = hash,
                createdAt = if (question.createdAt > 0L) question.createdAt else now,
                updatedAt = now,
                isDeleted = false,
                localDirty = false
            )
            val inserted = questionDao.insertIgnore(hashed)
            if (inserted <= 0L) {
                return QuestionSaveOutcome.DuplicateConflict("Duplicate question already exists in your Question Bank.")
            }
            inserted
        }

        if (question.origin == QuestionOrigin.AUTHENTIC_PAST.name && question.reviewStatus == ReviewStatus.APPROVED.name) {
            refreshArchiveStatusFor(question.university, question.unit, question.examCycle)
        }
        return QuestionSaveOutcome.Saved(id)
    }

    suspend fun importBatch(questions: List<QuestionEntity>): ImportResult {
        var imported = 0
        var duplicates = 0
        var errors = 0
        val affectedPapers = mutableSetOf<Triple<String, String, String>>()

        questions.forEach { q ->
            runCatching {
                val hash = BackupManager.buildContentHash(q.questionText, q.optionA, q.optionB, q.optionC, q.optionD)
                val existing = questionDao.findByHashForUser(localOwnerId, hash)
                if (existing != null && !existing.isDeleted) {
                    duplicates++
                } else {
                    val now = System.currentTimeMillis()
                    val rowId = if (existing != null && existing.isDeleted) {
                        questionDao.update(
                            q.copy(
                                id = existing.id,
                                ownerUid = localOwnerId,
                                contentHash = hash,
                                updatedAt = now,
                                isDeleted = false,
                                localDirty = false
                            )
                        )
                        existing.id
                    } else {
                        questionDao.insertIgnore(
                            q.copy(
                                ownerUid = localOwnerId,
                                contentHash = hash,
                                updatedAt = now,
                                isDeleted = false,
                                localDirty = false
                            )
                        )
                    }
                    if (rowId > 0L) {
                        imported++
                        if (q.origin == QuestionOrigin.AUTHENTIC_PAST.name && q.reviewStatus == ReviewStatus.APPROVED.name) {
                            affectedPapers += Triple(q.university, q.unit, q.examCycle)
                        }
                    } else {
                        duplicates++
                    }
                }
            }.onFailure {
                errors++
            }
        }

        affectedPapers.forEach { (uni, unit, cycle) ->
            refreshArchiveStatusFor(uni, unit, cycle)
        }

        val errSuffix = if (errors > 0) " ($errors failed)" else ""
        return ImportResult(
            importedCount = imported,
            duplicateCount = duplicates,
            errorCount = errors,
            message = "Imported $imported question(s) locally ($duplicates duplicates skipped)$errSuffix."
        )
    }

    suspend fun updateQuestion(question: QuestionEntity): QuestionSaveOutcome {
        val oldHash = question.contentHash
        val newHash = BackupManager.buildContentHash(
            question.questionText, question.optionA, question.optionB, question.optionC, question.optionD
        )

        if (newHash != oldHash) {
            val conflict = questionDao.findByHashForUser(localOwnerId, newHash)
            if (conflict != null && conflict.id != question.id) {
                if (!conflict.isDeleted) {
                    return QuestionSaveOutcome.DuplicateConflict("Another question in your bank already has the exact same text and options.")
                } else {
                    questionDao.hardDeleteByHashForUser(localOwnerId, newHash)
                }
            }
        }

        val updated = question.copy(
            ownerUid = localOwnerId,
            contentHash = newHash,
            updatedAt = System.currentTimeMillis(),
            isDeleted = false,
            localDirty = true
        )
        questionDao.update(updated)
        if (updated.origin == QuestionOrigin.AUTHENTIC_PAST.name || question.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
            refreshArchiveStatusFor(updated.university, updated.unit, updated.examCycle)
            if (question.university != updated.university || question.unit != updated.unit || question.examCycle != updated.examCycle) {
                refreshArchiveStatusFor(question.university, question.unit, question.examCycle)
            }
        }
        return QuestionSaveOutcome.Saved(updated.id)
    }

    suspend fun setReviewStatus(question: QuestionEntity, status: ReviewStatus): Result<Unit> {
        questionDao.setReviewStatusForUser(localOwnerId, question.id, status.name, dirty = true)
        if (question.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
            refreshArchiveStatusFor(question.university, question.unit, question.examCycle)
        }
        return Result.success(Unit)
    }

    suspend fun toggleBookmark(questionId: Long, currentlyBookmarked: Boolean): Result<Unit> {
        questionDao.setBookmarkForUser(localOwnerId, questionId, !currentlyBookmarked, dirty = true)
        return Result.success(Unit)
    }

    suspend fun deleteQuestion(question: QuestionEntity): Result<Unit> {
        val hash = question.contentHash
        if (hash.isNotBlank()) {
            // Keep local tombstone so shared sync will not re-add a question the user chose to hide/delete.
            questionDao.markDeletedByHashForUser(localOwnerId, hash, dirty = true)
        }
        if (question.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
            refreshArchiveStatusFor(question.university, question.unit, question.examCycle)
        }
        return Result.success(Unit)
    }

    /**
     * Merges read-only centrally published questions into the local Room Question Bank:
     * - Inserts new shared questions safely (preserving source URL, year, university, unit, subject, verificationStatus).
     * - Updates existing shared questions ONLY when the user has not deleted/tombstoned or edited them locally.
     * - ALWAYS preserves the user's personal `isBookmarked` and `handwrittenNote` values.
     * - Never deletes user-created, scanned, or AI-generated questions.
     */
    suspend fun mergeSharedQuestions(remoteDocs: List<SharedQuestionDoc>): SharedMergeResult {
        var added = 0
        var updated = 0
        var skipped = 0
        val affectedPapers = mutableSetOf<Triple<String, String, String>>()

        remoteDocs.forEach { remote ->
            if (!remote.isCompleteMcq()) {
                skipped++
                return@forEach
            }
            val hash = remote.resolvedContentHash()
            val existing = questionDao.findByHashForUser(localOwnerId, hash)
            if (existing == null) {
                val entity = remote.toRoomEntity(ownerUid = localOwnerId)
                val insertedId = questionDao.insertIgnore(entity)
                if (insertedId > 0L) {
                    added++
                    if (entity.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
                        affectedPapers += Triple(entity.university, entity.unit, entity.examCycle)
                    }
                } else {
                    skipped++
                }
            } else if (existing.isDeleted) {
                skipped++
            } else {
                val incoming = remote.toRoomEntity(
                    ownerUid = localOwnerId,
                    existingLocalId = existing.id,
                    preserveBookmarked = existing.isBookmarked,
                    preserveHandwrittenNote = existing.handwrittenNote
                )
                val contentChanged =
                    existing.questionText != incoming.questionText ||
                        existing.optionA != incoming.optionA ||
                        existing.optionB != incoming.optionB ||
                        existing.optionC != incoming.optionC ||
                        existing.optionD != incoming.optionD ||
                        existing.correctOption != incoming.correctOption ||
                        existing.explanation != incoming.explanation ||
                        existing.university != incoming.university ||
                        existing.unit != incoming.unit ||
                        existing.subject != incoming.subject ||
                        existing.topic != incoming.topic ||
                        existing.examCycle != incoming.examCycle ||
                        existing.originalNumber != incoming.originalNumber ||
                        existing.origin != incoming.origin ||
                        existing.verificationStatus != incoming.verificationStatus ||
                        existing.reviewStatus != incoming.reviewStatus ||
                        existing.sourceName != incoming.sourceName ||
                        existing.sourceUrl != incoming.sourceUrl ||
                        existing.sourceYear != incoming.sourceYear ||
                        existing.verificationNote != incoming.verificationNote

                if (contentChanged && !existing.localDirty) {
                    questionDao.update(incoming)
                    updated++
                    if (incoming.origin == QuestionOrigin.AUTHENTIC_PAST.name || existing.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
                        affectedPapers += Triple(incoming.university, incoming.unit, incoming.examCycle)
                        affectedPapers += Triple(existing.university, existing.unit, existing.examCycle)
                    }
                } else {
                    skipped++
                }
            }
        }

        affectedPapers.forEach { (uni, unit, cycle) ->
            refreshArchiveStatusFor(uni, unit, cycle)
        }

        return SharedMergeResult(
            addedCount = added,
            updatedCount = updated,
            skippedCount = skipped,
            totalRemoteCount = remoteDocs.size
        )
    }

    suspend fun refreshAllArchiveStatuses() {
        val statuses = archiveDao.getAllSnapshot()
        statuses.forEach { s ->
            val count = questionDao.countAuthenticForPaperForUser(localOwnerId, s.university, s.unit, s.examCycle)
            val status = when {
                count >= 100 -> ArchiveStatus.COMPLETE
                count > 0 -> ArchiveStatus.PARTIAL
                else -> ArchiveStatus.NOT_AVAILABLE
            }
            archiveDao.updateCountAndStatus(s.university, s.unit, s.examCycle, count, status.name)
        }
    }

    suspend fun refreshArchiveStatusFor(university: String, unit: String, examCycle: String) {
        val count = questionDao.countAuthenticForPaperForUser(localOwnerId, university, unit, examCycle)
        val status = when {
            count >= 100 -> ArchiveStatus.COMPLETE
            count > 0 -> ArchiveStatus.PARTIAL
            else -> ArchiveStatus.NOT_AVAILABLE
        }
        archiveDao.updateCountAndStatus(university, unit, examCycle, count, status.name)
    }
}

class ExamRepository(
    private val examRuleDao: ExamRuleDao,
    private val archiveDao: ArchiveDao,
    private val draftSessionDao: DraftSessionDao,
    private val localOwnerId: String = LOCAL_OWNER_UID
) {
    val allRules: Flow<List<ExamRuleSpec>> = examRuleDao.observeAllRules().map { list ->
        list.map { it.toSpec() }
    }

    val archiveStatus: Flow<List<ArchiveStatusEntity>> = archiveDao.observeAll()

    val activeDraft: Flow<DraftExamSessionEntity?> = draftSessionDao.observeDraftForUser(localOwnerId)

    suspend fun ensureSeeded() {
        val existingRules = examRuleDao.getAllSnapshot()
        if (existingRules.isEmpty()) {
            examRuleDao.upsertAll(OfficialExamSeedData.buildRuleEntities())
            archiveDao.insertAllIgnore(OfficialExamSeedData.buildInitialArchiveStatusEntities())
        }
    }

    suspend fun consolidateLegacyLocalDraft() {
        if (draftSessionDao.getDraftForUser(localOwnerId) != null) return
        val older = draftSessionDao.getLatestDraftNotOwnedBy(localOwnerId) ?: return
        draftSessionDao.saveDraft(older.copy(ownerUid = localOwnerId))
    }

    suspend fun getRuleById(id: String): ExamRuleSpec? = examRuleDao.getRuleById(id)?.toSpec()

    suspend fun getDraft(): DraftExamSessionEntity? = draftSessionDao.getDraftForUser(localOwnerId)

    suspend fun saveDraft(draft: DraftExamSessionEntity) {
        draftSessionDao.saveDraft(draft.copy(ownerUid = localOwnerId))
    }

    suspend fun clearDraft() {
        draftSessionDao.clearDraftForUser(localOwnerId)
    }
}

/**
 * Strictly local-only mock test history and scored results repository.
 */
class TestHistoryRepository(
    private val testAttemptDao: TestAttemptDao,
    private val localOwnerId: String = LOCAL_OWNER_UID
) {
    val attempts: Flow<List<TestAttemptEntity>> = testAttemptDao.observeAllForUser(localOwnerId)
    val attemptCount: Flow<Int> = testAttemptDao.observeCountForUser(localOwnerId)

    suspend fun consolidateLegacyLocalAttempts(): Int {
        val others = testAttemptDao.getRowsNotOwnedBy(localOwnerId)
        var moved = 0
        others.forEach { row ->
            val duplicate = testAttemptDao.findBySubmittedAndRuleForUser(localOwnerId, row.submittedAt, row.ruleId)
            if (duplicate == null) {
                testAttemptDao.assignToLocalOwner(row.id, localOwnerId, row.updatedAt)
                moved++
            }
        }
        return moved
    }

    suspend fun getAllSnapshot(): List<TestAttemptEntity> =
        testAttemptDao.getActiveSnapshotForUser(localOwnerId)

    suspend fun saveAttempt(attempt: TestAttemptEntity): Result<Long> {
        val owned = attempt.copy(
            ownerUid = localOwnerId,
            updatedAt = System.currentTimeMillis(),
            isDeleted = false,
            localDirty = false
        )
        return Result.success(testAttemptDao.insert(owned))
    }

    suspend fun renameAttempt(id: Long, newTitle: String): Result<Unit> {
        testAttemptDao.getByIdForUser(localOwnerId, id)
            ?: return Result.failure(IllegalArgumentException("Attempt not found."))
        val cleanTitle = newTitle.trim().ifBlank { "Mock Test" }.take(200)
        testAttemptDao.renameForUser(localOwnerId, id, cleanTitle, dirty = false)
        return Result.success(Unit)
    }

    suspend fun getAttemptById(id: Long): TestAttemptEntity? =
        testAttemptDao.getByIdForUser(localOwnerId, id)

    suspend fun deleteAttempt(id: Long): Result<Unit> {
        testAttemptDao.getByIdForUser(localOwnerId, id) ?: return Result.success(Unit)
        testAttemptDao.markDeletedByIdForUser(localOwnerId, id, dirty = false)
        return Result.success(Unit)
    }
}
