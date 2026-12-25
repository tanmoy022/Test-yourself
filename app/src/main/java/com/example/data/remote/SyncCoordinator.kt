package com.example.data.remote

import com.example.core.NetworkMonitor
import com.example.data.local.DraftSessionDao
import com.example.data.local.LEGACY_OWNER_UID
import com.example.data.local.QuestionDao
import com.example.data.local.SyncOutboxDao
import com.example.data.local.SyncOutboxEntity
import com.example.data.local.TestAttemptDao
import com.example.data.local.ThemePreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.ReviewStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates durable offline outbox queueing, UID-safe replay to Firestore,
 * connectivity-return flushing, and explicit one-time adoption of pre-migration legacy rows.
 */
class SyncCoordinator(
    private val outboxDao: SyncOutboxDao,
    private val questionDao: QuestionDao,
    private val testAttemptDao: TestAttemptDao,
    private val draftSessionDao: DraftSessionDao,
    private val themePreferences: ThemePreferences,
    private val firestoreRepository: FirestoreRepository,
    private val networkMonitor: NetworkMonitor
) {
    private val flushMutex = Mutex()

    suspend fun enqueueOutbox(
        ownerUid: String,
        entityType: String,
        entityKey: String,
        operation: String,
        payloadJson: String
    ) {
        if (ownerUid.isBlank() || entityKey.isBlank()) return
        outboxDao.upsert(
            SyncOutboxEntity(
                ownerUid = ownerUid,
                entityType = entityType,
                entityKey = entityKey,
                operation = operation,
                payloadJson = payloadJson,
                createdAt = System.currentTimeMillis()
            )
        )
        firestoreRepository.setPendingOutboxCount(outboxDao.getPendingCountForUser(ownerUid))
    }

    suspend fun removeOutboxKey(ownerUid: String, entityType: String, entityKey: String) {
        if (ownerUid.isBlank() || entityKey.isBlank()) return
        outboxDao.deleteByKey(ownerUid, entityType, entityKey)
        firestoreRepository.setPendingOutboxCount(outboxDao.getPendingCountForUser(ownerUid))
    }

    suspend fun refreshPendingCount(ownerUid: String) {
        val count = if (ownerUid.isBlank()) 0 else outboxDao.getPendingCountForUser(ownerUid)
        firestoreRepository.setPendingOutboxCount(count)
    }

    suspend fun flushOutbox(expectedUid: String): SyncFlushReport = flushMutex.withLock {
        if (expectedUid.isBlank()) {
            return SyncFlushReport(remainingPendingCount = 0)
        }
        val activeUid = firestoreRepository.currentUserId()
        if (activeUid == null || activeUid != expectedUid) {
            return SyncFlushReport(
                remainingPendingCount = outboxDao.getPendingCountForUser(expectedUid),
                firstError = "Account mismatch — sync paused."
            )
        }

        val pending = outboxDao.getPendingForUser(expectedUid)
        firestoreRepository.setPendingOutboxCount(pending.size)
        if (pending.isEmpty()) {
            return SyncFlushReport(succeededCount = 0, failedCount = 0, remainingPendingCount = 0)
        }

        val online = networkMonitor.isCurrentlyOnline()
        firestoreRepository.setOffline(!online)
        if (!online) {
            return SyncFlushReport(
                succeededCount = 0,
                failedCount = 0,
                remainingPendingCount = pending.size,
                firstError = "Offline — ${pending.size} change(s) queued for automatic sync."
            )
        }

        firestoreRepository.setSyncing(true)
        var succeeded = 0
        var failed = 0
        var firstError: String? = null

        try {
            for (item in pending) {
                // Re-check active UID before every write so an account switch mid-flush can never cross-write.
                if (firestoreRepository.currentUserId() != expectedUid) {
                    firstError = "Account switched mid-sync; remaining items kept safely for original account."
                    failed++
                    break
                }

                val result = dispatchEntry(expectedUid, item)
                result.onSuccess {
                    outboxDao.deleteById(item.id)
                    succeeded++
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: err.javaClass.simpleName
                    outboxDao.recordFailure(item.id, msg)
                    if (firstError == null) firstError = msg
                    failed++
                }
            }
        } catch (e: CancellationException) {
            throw e
        } finally {
            firestoreRepository.setSyncing(false)
            firestoreRepository.setPendingOutboxCount(outboxDao.getPendingCountForUser(expectedUid))
        }

        if (firstError != null) {
            firestoreRepository.reportError(firstError)
        } else {
            firestoreRepository.clearError()
        }

        return SyncFlushReport(
            succeededCount = succeeded,
            failedCount = failed,
            remainingPendingCount = outboxDao.getPendingCountForUser(expectedUid),
            firstError = firstError
        )
    }

    private suspend fun dispatchEntry(uid: String, entry: SyncOutboxEntity): Result<Unit> {
        return when (entry.entityType) {
            OutboxEntityTypes.QUESTION -> when (entry.operation) {
                OutboxOperations.UPSERT -> {
                    val entity = OutboxPayloadCodec.decodeQuestion(entry.payloadJson, uid)
                    firestoreRepository.upsertQuestion(uid, entity).map {
                        questionDao.markCleanByHashForUser(uid, entity.contentHash)
                    }
                }
                OutboxOperations.BOOKMARK -> {
                    val bookmarked = OutboxPayloadCodec.decodeBookmark(entry.payloadJson)
                    val res = firestoreRepository.updateQuestionBookmark(uid, entry.entityKey, bookmarked)
                    if (res.isFailure && isNotFound(res.exceptionOrNull())) {
                        val local = questionDao.findByHashForUser(uid, entry.entityKey)
                        if (local != null && !local.isDeleted) {
                            firestoreRepository.upsertQuestion(uid, local).map {
                                questionDao.markCleanByHashForUser(uid, local.contentHash)
                            }
                        } else Result.success(Unit)
                    } else {
                        res.onSuccess { questionDao.markCleanByHashForUser(uid, entry.entityKey) }
                    }
                }
                OutboxOperations.REVIEW_STATUS -> {
                    val statusName = OutboxPayloadCodec.decodeReviewStatus(entry.payloadJson)
                    val status = ReviewStatus.fromName(statusName)
                    val res = firestoreRepository.updateQuestionReviewStatus(uid, entry.entityKey, status)
                    if (res.isFailure && isNotFound(res.exceptionOrNull())) {
                        val local = questionDao.findByHashForUser(uid, entry.entityKey)
                        if (local != null && !local.isDeleted) {
                            firestoreRepository.upsertQuestion(uid, local).map {
                                questionDao.markCleanByHashForUser(uid, local.contentHash)
                            }
                        } else Result.success(Unit)
                    } else {
                        res.onSuccess { questionDao.markCleanByHashForUser(uid, entry.entityKey) }
                    }
                }
                OutboxOperations.DELETE -> {
                    firestoreRepository.deleteQuestion(uid, entry.entityKey).onSuccess {
                        questionDao.markCleanByHashForUser(uid, entry.entityKey)
                    }
                }
                else -> Result.success(Unit)
            }

            OutboxEntityTypes.QUESTION_REPLACE -> {
                val (oldHash, updated) = OutboxPayloadCodec.decodeReplaceHash(entry.payloadJson, uid)
                firestoreRepository.replaceQuestionHashAtomic(uid, oldHash, updated).map {
                    questionDao.markCleanByHashForUser(uid, updated.contentHash)
                    if (oldHash.isNotBlank() && oldHash != updated.contentHash) {
                        questionDao.markCleanByHashForUser(uid, oldHash)
                    }
                }
            }

            OutboxEntityTypes.ATTEMPT -> when (entry.operation) {
                OutboxOperations.UPSERT -> {
                    val attempt = OutboxPayloadCodec.decodeAttempt(entry.payloadJson, uid)
                    firestoreRepository.createTestAttempt(uid, attempt).map {
                        testAttemptDao.markCleanBySubmittedAndRuleForUser(uid, attempt.submittedAt, attempt.ruleId)
                    }
                }
                OutboxOperations.RENAME -> {
                    val obj = org.json.JSONObject(entry.payloadJson)
                    val title = obj.optString("title")
                    val submittedAt = obj.optLong("submittedAt")
                    val ruleId = obj.optString("ruleId")
                    firestoreRepository.renameTestAttempt(uid, entry.entityKey, title).onSuccess {
                        testAttemptDao.markCleanBySubmittedAndRuleForUser(uid, submittedAt, ruleId)
                    }
                }
                OutboxOperations.DELETE -> {
                    val obj = org.json.JSONObject(entry.payloadJson)
                    val submittedAt = obj.optLong("submittedAt")
                    val ruleId = obj.optString("ruleId")
                    firestoreRepository.deleteTestAttempt(uid, entry.entityKey).onSuccess {
                        testAttemptDao.markCleanBySubmittedAndRuleForUser(uid, submittedAt, ruleId)
                    }
                }
                else -> Result.success(Unit)
            }

            OutboxEntityTypes.SETTINGS -> {
                val (theme, syncIcon, lastBackup) = OutboxPayloadCodec.decodeSettings(entry.payloadJson)
                firestoreRepository.upsertUserSettings(uid, theme, syncIcon, lastBackup).onSuccess {
                    themePreferences.markSettingsClean(uid)
                }
            }

            else -> Result.success(Unit)
        }
    }

    suspend fun queueAllDirtyLocalRecords(uid: String) {
        if (uid.isBlank()) return
        val questions = questionDao.getAllIncludingTombstonesForUser(uid).filter { it.localDirty }
        questions.forEach { q ->
            if (q.isDeleted) {
                enqueueOutbox(uid, OutboxEntityTypes.QUESTION, q.contentHash, OutboxOperations.DELETE, "{}")
            } else {
                enqueueOutbox(uid, OutboxEntityTypes.QUESTION, q.contentHash, OutboxOperations.UPSERT, OutboxPayloadCodec.encodeQuestion(q))
            }
        }
        val attempts = testAttemptDao.getAllIncludingTombstonesForUser(uid).filter { it.localDirty }
        attempts.forEach { a ->
            val docId = CloudTestAttemptDoc.buildDocId(a)
            if (a.isDeleted) {
                enqueueOutbox(uid, OutboxEntityTypes.ATTEMPT, docId, OutboxOperations.DELETE, OutboxPayloadCodec.encodeDeleteAttempt(a.submittedAt, a.ruleId))
            } else {
                enqueueOutbox(uid, OutboxEntityTypes.ATTEMPT, docId, OutboxOperations.UPSERT, OutboxPayloadCodec.encodeAttempt(a))
            }
        }
        val prefs = themePreferences.getSnapshot(uid)
        if (prefs.localDirty) {
            enqueueOutbox(uid, OutboxEntityTypes.SETTINGS, uid, OutboxOperations.UPSERT, OutboxPayloadCodec.encodeSettings(prefs.themeMode, prefs.syncLauncherIcon, prefs.lastBackupAt))
        }
    }

    suspend fun countUnclaimedLegacyRecords(): Int {
        val claimedBy = themePreferences.getLegacyClaimedByUid()
        if (!claimedBy.isNullOrBlank()) return 0
        return questionDao.countByOwner(LEGACY_OWNER_UID) +
            testAttemptDao.countByOwner(LEGACY_OWNER_UID) +
            draftSessionDao.countByOwner(LEGACY_OWNER_UID)
    }

    suspend fun claimLegacyRecordsForUser(targetUid: String): Int {
        if (targetUid.isBlank()) return 0
        val alreadyClaimedBy = themePreferences.getLegacyClaimedByUid()
        if (!alreadyClaimedBy.isNullOrBlank()) return 0
        val count = countUnclaimedLegacyRecords()
        if (count == 0) return 0

        questionDao.reassignOwner(LEGACY_OWNER_UID, targetUid)
        testAttemptDao.reassignOwner(LEGACY_OWNER_UID, targetUid)
        if (draftSessionDao.getDraftForUser(targetUid) == null) {
            draftSessionDao.reassignOwner(LEGACY_OWNER_UID, targetUid)
        }
        themePreferences.markLegacyClaimedBy(targetUid)
        queueAllDirtyLocalRecords(targetUid)
        firestoreRepository.setLegacyRecordCount(0)
        return count
    }

    private fun isNotFound(err: Throwable?): Boolean =
        err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.NOT_FOUND
}
