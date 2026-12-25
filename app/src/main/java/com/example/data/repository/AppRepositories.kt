package com.example.data.repository

import com.example.core.BackupManager
import com.example.core.ImportResult
import com.example.data.local.ArchiveDao
import com.example.data.local.ArchiveStatusEntity
import com.example.data.local.DraftExamSessionEntity
import com.example.data.local.DraftSessionDao
import com.example.data.local.ExamRuleDao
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
import com.example.data.remote.CloudQuestionDoc
import com.example.data.remote.CloudTestAttemptDoc
import com.example.data.remote.OutboxEntityTypes
import com.example.data.remote.OutboxOperations
import com.example.data.remote.OutboxPayloadCodec
import com.example.data.remote.SnapshotBatch
import com.example.data.remote.SyncCoordinator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

sealed interface QuestionSaveOutcome {
    data class Saved(
        val id: Long,
        val syncedToCloud: Boolean,
        val queuedOffline: Boolean,
        val cloudError: String? = null
    ) : QuestionSaveOutcome

    data class DuplicateConflict(val message: String) : QuestionSaveOutcome
    data class Failure(val message: String) : QuestionSaveOutcome
}

@OptIn(ExperimentalCoroutinesApi::class)
class QuestionRepository(
    private val questionDao: QuestionDao,
    private val archiveDao: ArchiveDao,
    private val activeUidFlow: StateFlow<String?> = MutableStateFlow(null),
    private val syncCoordinator: SyncCoordinator? = null
) {
    private fun currentUidOrEmpty(): String = activeUidFlow.value.orEmpty()

    val allQuestions: Flow<List<QuestionEntity>> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else questionDao.observeAllForUser(uid)
    }
    val approvedQuestions: Flow<List<QuestionEntity>> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else questionDao.observeApprovedForUser(uid)
    }
    val pendingReviewQuestions: Flow<List<QuestionEntity>> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else questionDao.observePendingReviewForUser(uid)
    }
    val bookmarkedQuestions: Flow<List<QuestionEntity>> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else questionDao.observeBookmarkedForUser(uid)
    }
    val approvedCount: Flow<Int> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(0) else questionDao.observeApprovedCountForUser(uid)
    }
    val pendingCount: Flow<Int> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(0) else questionDao.observePendingCountForUser(uid)
    }
    val bookmarkCount: Flow<Int> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(0) else questionDao.observeBookmarkCountForUser(uid)
    }
    val totalAuthenticCount: Flow<Int> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(0) else questionDao.observeTotalAuthenticCountForUser(uid)
    }

    suspend fun getAllSnapshot(uidOverride: String? = null): List<QuestionEntity> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return emptyList()
        return questionDao.getActiveSnapshotForUser(uid)
    }

    suspend fun getByIds(ids: List<Long>, uidOverride: String? = null): List<QuestionEntity> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank() || ids.isEmpty()) return emptyList()
        return questionDao.getByIdsForUser(uid, ids)
    }

    suspend fun insertWithDedup(question: QuestionEntity, uidOverride: String? = null): QuestionSaveOutcome {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return QuestionSaveOutcome.Failure("Sign in required to save questions.")

        val hash = BackupManager.buildContentHash(
            question.questionText,
            question.optionA,
            question.optionB,
            question.optionC,
            question.optionD
        )
        val existing = questionDao.findByHashForUser(uid, hash)
        if (existing != null && !existing.isDeleted) {
            return QuestionSaveOutcome.DuplicateConflict("Duplicate question already exists in your Question Bank.")
        }

        val now = System.currentTimeMillis()
        val id: Long = if (existing != null && existing.isDeleted) {
            // Revive a previously tombstoned record with the fresh content cleanly.
            val revived = question.copy(
                id = existing.id,
                ownerUid = uid,
                contentHash = hash,
                updatedAt = now,
                isDeleted = false,
                localDirty = true
            )
            questionDao.update(revived)
            existing.id
        } else {
            val hashed = question.copy(
                ownerUid = uid,
                contentHash = hash,
                createdAt = if (question.createdAt > 0L) question.createdAt else now,
                updatedAt = now,
                isDeleted = false,
                localDirty = true
            )
            val inserted = questionDao.insertIgnore(hashed)
            if (inserted <= 0L) {
                return QuestionSaveOutcome.DuplicateConflict("Duplicate question already exists in your Question Bank.")
            }
            inserted
        }

        val savedEntity = question.copy(
            id = id,
            ownerUid = uid,
            contentHash = hash,
            updatedAt = now,
            isDeleted = false,
            localDirty = true
        )
        if (savedEntity.origin == QuestionOrigin.AUTHENTIC_PAST.name && savedEntity.reviewStatus == ReviewStatus.APPROVED.name) {
            refreshArchiveStatusFor(uid, savedEntity.university, savedEntity.unit, savedEntity.examCycle)
        }

        val coordinator = syncCoordinator ?: return QuestionSaveOutcome.Saved(id, syncedToCloud = false, queuedOffline = false)
        coordinator.enqueueOutbox(
            ownerUid = uid,
            entityType = OutboxEntityTypes.QUESTION,
            entityKey = hash,
            operation = OutboxOperations.UPSERT,
            payloadJson = OutboxPayloadCodec.encodeQuestion(savedEntity)
        )
        val report = coordinator.flushOutbox(uid)
        val synced = report.failedCount == 0 && report.remainingPendingCount == 0
        return QuestionSaveOutcome.Saved(
            id = id,
            syncedToCloud = synced,
            queuedOffline = report.remainingPendingCount > 0 && report.failedCount == 0,
            cloudError = report.firstError
        )
    }

    suspend fun importBatch(questions: List<QuestionEntity>, uidOverride: String? = null): ImportResult {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) {
            return ImportResult(0, 0, questions.size, "Sign in required before importing questions.")
        }

        var imported = 0
        var duplicates = 0
        var errors = 0
        var syncedCount = 0
        var queuedCount = 0
        val affectedPapers = mutableSetOf<Triple<String, String, String>>()
        val coordinator = syncCoordinator

        questions.forEach { q ->
            runCatching {
                val hash = BackupManager.buildContentHash(q.questionText, q.optionA, q.optionB, q.optionC, q.optionD)
                val existing = questionDao.findByHashForUser(uid, hash)
                if (existing != null && !existing.isDeleted) {
                    duplicates++
                } else {
                    val now = System.currentTimeMillis()
                    val rowId = if (existing != null && existing.isDeleted) {
                        questionDao.update(
                            q.copy(
                                id = existing.id,
                                ownerUid = uid,
                                contentHash = hash,
                                updatedAt = now,
                                isDeleted = false,
                                localDirty = true
                            )
                        )
                        existing.id
                    } else {
                        questionDao.insertIgnore(
                            q.copy(
                                ownerUid = uid,
                                contentHash = hash,
                                updatedAt = now,
                                isDeleted = false,
                                localDirty = true
                            )
                        )
                    }
                    if (rowId > 0L) {
                        imported++
                        val saved = q.copy(id = rowId, ownerUid = uid, contentHash = hash, isDeleted = false, localDirty = true)
                        coordinator?.enqueueOutbox(
                            ownerUid = uid,
                            entityType = OutboxEntityTypes.QUESTION,
                            entityKey = hash,
                            operation = OutboxOperations.UPSERT,
                            payloadJson = OutboxPayloadCodec.encodeQuestion(saved)
                        )
                        if (saved.origin == QuestionOrigin.AUTHENTIC_PAST.name && saved.reviewStatus == ReviewStatus.APPROVED.name) {
                            affectedPapers += Triple(saved.university, saved.unit, saved.examCycle)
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
            refreshArchiveStatusFor(uid, uni, unit, cycle)
        }

        val syncSuffix = if (coordinator != null && imported > 0) {
            val report = coordinator.flushOutbox(uid)
            syncedCount = report.succeededCount
            queuedCount = report.remainingPendingCount
            when {
                report.failedCount > 0 -> " Cloud sync failed for ${report.failedCount} item(s): ${report.firstError}"
                queuedCount > 0 -> " $queuedCount queued offline for sync."
                else -> " Synced $syncedCount to Firestore."
            }
        } else ""

        return ImportResult(
            importedCount = imported,
            duplicateCount = duplicates,
            errorCount = errors,
            message = "Imported $imported questions ($duplicates duplicates skipped).$syncSuffix"
        )
    }

    suspend fun updateQuestion(question: QuestionEntity, uidOverride: String? = null): QuestionSaveOutcome {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return QuestionSaveOutcome.Failure("Sign in required to edit questions.")

        val oldHash = question.contentHash
        val newHash = BackupManager.buildContentHash(
            question.questionText, question.optionA, question.optionB, question.optionC, question.optionD
        )

        if (newHash != oldHash) {
            val conflict = questionDao.findByHashForUser(uid, newHash)
            if (conflict != null && conflict.id != question.id) {
                if (!conflict.isDeleted) {
                    return QuestionSaveOutcome.DuplicateConflict("Another question in your bank already has the exact same text and options.")
                } else {
                    questionDao.hardDeleteByHashForUser(uid, newHash)
                }
            }
        }

        val updated = question.copy(
            ownerUid = uid,
            contentHash = newHash,
            updatedAt = System.currentTimeMillis(),
            isDeleted = false,
            localDirty = true
        )
        questionDao.update(updated)
        if (oldHash.isNotBlank() && oldHash != newHash) {
            // Keep a local tombstone for oldHash until the atomic cloud replacement completes
            // so stale remote snapshots cannot resurrect the pre-edit question as a duplicate.
            questionDao.insertIgnore(
                question.copy(
                    id = 0L,
                    ownerUid = uid,
                    contentHash = oldHash,
                    updatedAt = updated.updatedAt,
                    isDeleted = true,
                    localDirty = true
                )
            )
        }
        if (updated.origin == QuestionOrigin.AUTHENTIC_PAST.name || question.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
            refreshArchiveStatusFor(uid, updated.university, updated.unit, updated.examCycle)
            if (question.university != updated.university || question.unit != updated.unit || question.examCycle != updated.examCycle) {
                refreshArchiveStatusFor(uid, question.university, question.unit, question.examCycle)
            }
        }

        val coordinator = syncCoordinator ?: return QuestionSaveOutcome.Saved(updated.id, false, false)
        if (oldHash.isNotBlank() && oldHash != newHash) {
            // Remove any stale pending upsert for oldHash so it cannot resurrect later, then enqueue atomic WriteBatch replace.
            coordinator.removeOutboxKey(uid, OutboxEntityTypes.QUESTION, oldHash)
            coordinator.enqueueOutbox(
                ownerUid = uid,
                entityType = OutboxEntityTypes.QUESTION_REPLACE,
                entityKey = newHash,
                operation = OutboxOperations.REPLACE_HASH,
                payloadJson = OutboxPayloadCodec.encodeReplaceHash(oldHash, updated)
            )
        } else {
            coordinator.enqueueOutbox(
                ownerUid = uid,
                entityType = OutboxEntityTypes.QUESTION,
                entityKey = newHash,
                operation = OutboxOperations.UPSERT,
                payloadJson = OutboxPayloadCodec.encodeQuestion(updated)
            )
        }
        val report = coordinator.flushOutbox(uid)
        return QuestionSaveOutcome.Saved(
            id = updated.id,
            syncedToCloud = report.failedCount == 0 && report.remainingPendingCount == 0,
            queuedOffline = report.remainingPendingCount > 0 && report.failedCount == 0,
            cloudError = report.firstError
        )
    }

    suspend fun setReviewStatus(question: QuestionEntity, status: ReviewStatus, uidOverride: String? = null): Result<Unit> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return Result.failure(IllegalStateException("Sign in required."))

        questionDao.setReviewStatusForUser(uid, question.id, status.name, dirty = true)
        if (question.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
            refreshArchiveStatusFor(uid, question.university, question.unit, question.examCycle)
        }
        val coordinator = syncCoordinator ?: return Result.success(Unit)
        if (question.contentHash.isNotBlank()) {
            coordinator.enqueueOutbox(
                ownerUid = uid,
                entityType = OutboxEntityTypes.QUESTION,
                entityKey = question.contentHash,
                operation = OutboxOperations.REVIEW_STATUS,
                payloadJson = OutboxPayloadCodec.encodeReviewStatus(status.name)
            )
            val report = coordinator.flushOutbox(uid)
            if (report.failedCount > 0 && report.firstError != null) {
                return Result.failure(IllegalStateException(report.firstError))
            }
        }
        return Result.success(Unit)
    }

    suspend fun toggleBookmark(questionId: Long, currentlyBookmarked: Boolean, uidOverride: String? = null): Result<Unit> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return Result.failure(IllegalStateException("Sign in required."))

        val newState = !currentlyBookmarked
        questionDao.setBookmarkForUser(uid, questionId, newState, dirty = true)
        val coordinator = syncCoordinator ?: return Result.success(Unit)
        val local = questionDao.getByIdForUser(uid, questionId)
        if (local != null && local.contentHash.isNotBlank()) {
            coordinator.enqueueOutbox(
                ownerUid = uid,
                entityType = OutboxEntityTypes.QUESTION,
                entityKey = local.contentHash,
                operation = OutboxOperations.BOOKMARK,
                payloadJson = OutboxPayloadCodec.encodeBookmark(newState)
            )
            val report = coordinator.flushOutbox(uid)
            if (report.failedCount > 0 && report.firstError != null) {
                return Result.failure(IllegalStateException(report.firstError))
            }
        }
        return Result.success(Unit)
    }

    suspend fun deleteQuestion(question: QuestionEntity, uidOverride: String? = null): Result<Unit> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return Result.failure(IllegalStateException("Sign in required."))

        val hash = question.contentHash
        if (hash.isNotBlank()) {
            // Tombstone locally so concurrent snapshots can never resurrect this deleted question.
            questionDao.markDeletedByHashForUser(uid, hash, dirty = true)
        }
        if (question.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
            refreshArchiveStatusFor(uid, question.university, question.unit, question.examCycle)
        }
        val coordinator = syncCoordinator ?: return Result.success(Unit)
        if (hash.isNotBlank()) {
            coordinator.enqueueOutbox(
                ownerUid = uid,
                entityType = OutboxEntityTypes.QUESTION,
                entityKey = hash,
                operation = OutboxOperations.DELETE,
                payloadJson = "{}"
            )
            val report = coordinator.flushOutbox(uid)
            if (report.failedCount > 0 && report.firstError != null) {
                return Result.failure(IllegalStateException(report.firstError))
            }
        }
        return Result.success(Unit)
    }

    /**
     * Merges a Firestore snapshot into Room for `uid` ONLY:
     * - Never overwrites rows marked `localDirty = true` (including local deletion tombstones).
     * - Reconciles remote deletions only on authoritative server snapshots (`!batch.isFromCache`).
     */
    suspend fun mergeRemoteQuestions(uid: String, batch: SnapshotBatch<CloudQuestionDoc>) {
        if (uid.isBlank()) return
        val affectedPapers = mutableSetOf<Triple<String, String, String>>()
        val remoteHashes = mutableSetOf<String>()

        batch.items.forEach { remote ->
            val hash = remote.contentHash.ifBlank { remote.id }
            if (hash.isBlank()) return@forEach
            remoteHashes += hash

            val existing = questionDao.findByHashForUser(uid, hash)
            if (existing == null) {
                val entity = remote.toRoomEntity(ownerUid = uid, existingLocalId = 0L)
                questionDao.insertIgnore(entity)
                if (entity.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
                    affectedPapers += Triple(entity.university, entity.unit, entity.examCycle)
                }
            } else if (!existing.localDirty) {
                // Only apply remote state when local row has no pending unsynced edits or tombstones.
                val merged = remote.toRoomEntity(ownerUid = uid, existingLocalId = existing.id)
                questionDao.update(merged)
                if (merged.origin == QuestionOrigin.AUTHENTIC_PAST.name || existing.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
                    affectedPapers += Triple(merged.university, merged.unit, merged.examCycle)
                    affectedPapers += Triple(existing.university, existing.unit, existing.examCycle)
                }
            }
        }

        // Authoritative server deletion reconciliation
        if (!batch.isFromCache) {
            val allLocal = questionDao.getAllIncludingTombstonesForUser(uid)
            allLocal.forEach { local ->
                if (!local.localDirty && !local.isDeleted && local.contentHash !in remoteHashes) {
                    questionDao.markDeletedByHashForUser(uid, local.contentHash, dirty = false)
                    if (local.origin == QuestionOrigin.AUTHENTIC_PAST.name) {
                        affectedPapers += Triple(local.university, local.unit, local.examCycle)
                    }
                }
            }
        }

        affectedPapers.forEach { (uni, unit, cycle) ->
            refreshArchiveStatusFor(uid, uni, unit, cycle)
        }
    }

    suspend fun refreshAllArchiveStatusesForUser(uid: String) {
        val statuses = archiveDao.getAllSnapshot()
        statuses.forEach { s ->
            val count = if (uid.isBlank()) 0 else {
                questionDao.countAuthenticForPaperForUser(uid, s.university, s.unit, s.examCycle)
            }
            val status = when {
                count >= 100 -> ArchiveStatus.COMPLETE
                count > 0 -> ArchiveStatus.PARTIAL
                else -> ArchiveStatus.NOT_AVAILABLE
            }
            archiveDao.updateCountAndStatus(s.university, s.unit, s.examCycle, count, status.name)
        }
    }

    suspend fun refreshArchiveStatusFor(uid: String, university: String, unit: String, examCycle: String) {
        val count = questionDao.countAuthenticForPaperForUser(uid, university, unit, examCycle)
        val status = when {
            count >= 100 -> ArchiveStatus.COMPLETE
            count > 0 -> ArchiveStatus.PARTIAL
            else -> ArchiveStatus.NOT_AVAILABLE
        }
        archiveDao.updateCountAndStatus(university, unit, examCycle, count, status.name)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ExamRepository(
    private val examRuleDao: ExamRuleDao,
    private val archiveDao: ArchiveDao,
    private val draftSessionDao: DraftSessionDao,
    private val activeUidFlow: StateFlow<String?> = MutableStateFlow(null)
) {
    private fun currentUidOrEmpty(): String = activeUidFlow.value.orEmpty()

    val allRules: Flow<List<ExamRuleSpec>> = examRuleDao.observeAllRules().map { list ->
        list.map { it.toSpec() }
    }

    val archiveStatus: Flow<List<ArchiveStatusEntity>> = archiveDao.observeAll()

    val activeDraft: Flow<DraftExamSessionEntity?> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(null) else draftSessionDao.observeDraftForUser(uid)
    }

    suspend fun ensureSeeded() {
        val existingRules = examRuleDao.getAllSnapshot()
        if (existingRules.isEmpty()) {
            examRuleDao.upsertAll(OfficialExamSeedData.buildRuleEntities())
            archiveDao.insertAllIgnore(OfficialExamSeedData.buildInitialArchiveStatusEntities())
        }
    }

    suspend fun getRuleById(id: String): ExamRuleSpec? = examRuleDao.getRuleById(id)?.toSpec()

    suspend fun getDraft(uidOverride: String? = null): DraftExamSessionEntity? {
        val uid = uidOverride ?: currentUidOrEmpty()
        return if (uid.isBlank()) null else draftSessionDao.getDraftForUser(uid)
    }

    suspend fun saveDraft(draft: DraftExamSessionEntity, uidOverride: String? = null) {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return
        draftSessionDao.saveDraft(draft.copy(ownerUid = uid))
    }

    suspend fun clearDraft(uidOverride: String? = null) {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return
        draftSessionDao.clearDraftForUser(uid)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TestHistoryRepository(
    private val testAttemptDao: TestAttemptDao,
    private val activeUidFlow: StateFlow<String?> = MutableStateFlow(null),
    private val syncCoordinator: SyncCoordinator? = null
) {
    private fun currentUidOrEmpty(): String = activeUidFlow.value.orEmpty()

    val attempts: Flow<List<TestAttemptEntity>> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(emptyList()) else testAttemptDao.observeAllForUser(uid)
    }
    val attemptCount: Flow<Int> = activeUidFlow.flatMapLatest { uid ->
        if (uid.isNullOrBlank()) flowOf(0) else testAttemptDao.observeCountForUser(uid)
    }

    suspend fun getAllSnapshot(uidOverride: String? = null): List<TestAttemptEntity> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return emptyList()
        return testAttemptDao.getActiveSnapshotForUser(uid)
    }

    suspend fun saveAttempt(attempt: TestAttemptEntity, uidOverride: String? = null): Result<Long> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return Result.failure(IllegalStateException("Sign in required to save mock attempts."))

        val owned = attempt.copy(
            ownerUid = uid,
            updatedAt = System.currentTimeMillis(),
            isDeleted = false,
            localDirty = true
        )
        val savedId = testAttemptDao.insert(owned)
        val withId = owned.copy(id = savedId)
        val docId = CloudTestAttemptDoc.buildDocId(withId)

        val coordinator = syncCoordinator ?: return Result.success(savedId)
        coordinator.enqueueOutbox(
            ownerUid = uid,
            entityType = OutboxEntityTypes.ATTEMPT,
            entityKey = docId,
            operation = OutboxOperations.UPSERT,
            payloadJson = OutboxPayloadCodec.encodeAttempt(withId)
        )
        val report = coordinator.flushOutbox(uid)
        return if (report.failedCount > 0 && report.firstError != null) {
            // Local save succeeded; return success with UI informed via cloudSyncState.lastError & callback.
            Result.success(savedId)
        } else {
            Result.success(savedId)
        }
    }

    suspend fun renameAttempt(id: Long, newTitle: String, uidOverride: String? = null): Result<Unit> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return Result.failure(IllegalStateException("Sign in required."))
        val existing = testAttemptDao.getByIdForUser(uid, id) ?: return Result.failure(IllegalArgumentException("Attempt not found."))

        val cleanTitle = newTitle.trim().ifBlank { "Mock Test" }.take(200)
        testAttemptDao.renameForUser(uid, id, cleanTitle, dirty = true)
        val docId = CloudTestAttemptDoc.buildDocId(existing)
        val coordinator = syncCoordinator ?: return Result.success(Unit)
        coordinator.enqueueOutbox(
            ownerUid = uid,
            entityType = OutboxEntityTypes.ATTEMPT,
            entityKey = docId,
            operation = OutboxOperations.RENAME,
            payloadJson = OutboxPayloadCodec.encodeRenameAttempt(cleanTitle, existing.submittedAt, existing.ruleId)
        )
        val report = coordinator.flushOutbox(uid)
        if (report.failedCount > 0 && report.firstError != null) {
            return Result.failure(IllegalStateException(report.firstError))
        }
        return Result.success(Unit)
    }

    suspend fun getAttemptById(id: Long, uidOverride: String? = null): TestAttemptEntity? {
        val uid = uidOverride ?: currentUidOrEmpty()
        return if (uid.isBlank()) null else testAttemptDao.getByIdForUser(uid, id)
    }

    suspend fun deleteAttempt(id: Long, uidOverride: String? = null): Result<Unit> {
        val uid = uidOverride ?: currentUidOrEmpty()
        if (uid.isBlank()) return Result.failure(IllegalStateException("Sign in required."))

        val existing = testAttemptDao.getByIdForUser(uid, id) ?: return Result.success(Unit)
        testAttemptDao.markDeletedByIdForUser(uid, id, dirty = true)
        val docId = CloudTestAttemptDoc.buildDocId(existing)
        val coordinator = syncCoordinator ?: return Result.success(Unit)
        coordinator.enqueueOutbox(
            ownerUid = uid,
            entityType = OutboxEntityTypes.ATTEMPT,
            entityKey = docId,
            operation = OutboxOperations.DELETE,
            payloadJson = OutboxPayloadCodec.encodeDeleteAttempt(existing.submittedAt, existing.ruleId)
        )
        val report = coordinator.flushOutbox(uid)
        if (report.failedCount > 0 && report.firstError != null) {
            return Result.failure(IllegalStateException(report.firstError))
        }
        return Result.success(Unit)
    }

    /**
     * Merges a Firestore snapshot into Room for `uid` ONLY:
     * - Never overwrites rows with `localDirty = true` (including tombstones).
     * - Updates existing clean rows (e.g., renamed attempt title from another device).
     * - Reconciles remote deletions only on authoritative server snapshots (`!batch.isFromCache`).
     */
    suspend fun mergeRemoteAttempts(uid: String, batch: SnapshotBatch<CloudTestAttemptDoc>) {
        if (uid.isBlank()) return
        val remoteIds = mutableSetOf<String>()

        batch.items.forEach { doc ->
            val entity = doc.toRoomEntity(ownerUid = uid)
            val docId = CloudTestAttemptDoc.buildDocId(entity)
            remoteIds += docId
            val existing = testAttemptDao.findBySubmittedAndRuleForUser(uid, entity.submittedAt, entity.ruleId)
            if (existing == null) {
                testAttemptDao.insert(entity)
            } else if (!existing.localDirty) {
                if (existing.title != entity.title || existing.isDeleted) {
                    testAttemptDao.update(entity.copy(id = existing.id))
                }
            }
        }

        if (!batch.isFromCache) {
            val allLocal = testAttemptDao.getAllIncludingTombstonesForUser(uid)
            allLocal.forEach { local ->
                val docId = CloudTestAttemptDoc.buildDocId(local)
                if (!local.localDirty && !local.isDeleted && docId !in remoteIds) {
                    testAttemptDao.markDeletedByIdForUser(uid, local.id, dirty = false)
                }
            }
        }
    }
}
