package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions WHERE ownerUid = :uid AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeAllForUser(uid: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE ownerUid = :uid AND isDeleted = 0 AND reviewStatus = 'APPROVED' ORDER BY createdAt DESC")
    fun observeApprovedForUser(uid: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE ownerUid = :uid AND isDeleted = 0 AND reviewStatus = 'PENDING' ORDER BY createdAt DESC")
    fun observePendingReviewForUser(uid: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE ownerUid = :uid AND isDeleted = 0 AND isBookmarked = 1 ORDER BY updatedAt DESC")
    fun observeBookmarkedForUser(uid: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE ownerUid = :uid AND isDeleted = 0 AND id IN (:ids)")
    suspend fun getByIdsForUser(uid: String, ids: List<Long>): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE ownerUid = :uid AND contentHash = :hash LIMIT 1")
    suspend fun findByHashForUser(uid: String, hash: String): QuestionEntity?

    @Query("SELECT * FROM questions WHERE ownerUid = :uid AND isDeleted = 0 AND id = :id LIMIT 1")
    suspend fun getByIdForUser(uid: String, id: Long): QuestionEntity?

    @Query("SELECT COUNT(*) FROM questions WHERE ownerUid = :uid AND isDeleted = 0 AND reviewStatus = 'APPROVED'")
    fun observeApprovedCountForUser(uid: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM questions WHERE ownerUid = :uid AND isDeleted = 0 AND reviewStatus = 'PENDING'")
    fun observePendingCountForUser(uid: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM questions WHERE ownerUid = :uid AND isDeleted = 0 AND isBookmarked = 1")
    fun observeBookmarkCountForUser(uid: String): Flow<Int>

    @Query(
        "SELECT COUNT(*) FROM questions " +
            "WHERE ownerUid = :uid AND isDeleted = 0 " +
            "AND origin = 'AUTHENTIC_PAST' AND reviewStatus = 'APPROVED' " +
            "AND university = :university AND unit = :unit AND examCycle = :examCycle"
    )
    suspend fun countAuthenticForPaperForUser(uid: String, university: String, unit: String, examCycle: String): Int

    @Query(
        "SELECT COUNT(*) FROM questions " +
            "WHERE ownerUid = :uid AND isDeleted = 0 " +
            "AND origin = 'AUTHENTIC_PAST' AND reviewStatus = 'APPROVED'"
    )
    fun observeTotalAuthenticCountForUser(uid: String): Flow<Int>

    @Query("SELECT * FROM questions WHERE ownerUid = :uid AND isDeleted = 0")
    suspend fun getActiveSnapshotForUser(uid: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE ownerUid = :uid")
    suspend fun getAllIncludingTombstonesForUser(uid: String): List<QuestionEntity>

    @Query("SELECT COUNT(*) FROM questions WHERE ownerUid = :legacyUid AND isDeleted = 0")
    suspend fun countByOwner(legacyUid: String): Int

    @Query("SELECT * FROM questions WHERE ownerUid != :targetUid")
    suspend fun getRowsNotOwnedBy(targetUid: String): List<QuestionEntity>

    @Query("UPDATE questions SET ownerUid = :targetUid, localDirty = 0, updatedAt = :updatedAt WHERE id = :id")
    suspend fun assignToLocalOwner(id: Long, targetUid: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE questions SET ownerUid = :targetUid, localDirty = 1, updatedAt = :updatedAt WHERE ownerUid = :legacyUid")
    suspend fun reassignOwner(legacyUid: String, targetUid: String, updatedAt: Long = System.currentTimeMillis())

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(question: QuestionEntity): Long

    @Update
    suspend fun update(question: QuestionEntity)

    @Query("UPDATE questions SET isBookmarked = :bookmarked, updatedAt = :updatedAt, localDirty = :dirty WHERE ownerUid = :uid AND id = :id")
    suspend fun setBookmarkForUser(uid: String, id: Long, bookmarked: Boolean, dirty: Boolean = true, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE questions SET reviewStatus = :status, updatedAt = :updatedAt, localDirty = :dirty WHERE ownerUid = :uid AND id = :id")
    suspend fun setReviewStatusForUser(uid: String, id: Long, status: String, dirty: Boolean = true, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE questions SET isDeleted = 1, localDirty = :dirty, updatedAt = :updatedAt WHERE ownerUid = :uid AND contentHash = :hash")
    suspend fun markDeletedByHashForUser(uid: String, hash: String, dirty: Boolean = true, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE questions SET localDirty = 0 WHERE ownerUid = :uid AND contentHash = :hash")
    suspend fun markCleanByHashForUser(uid: String, hash: String)

    @Query("DELETE FROM questions WHERE ownerUid = :uid AND contentHash = :hash")
    suspend fun hardDeleteByHashForUser(uid: String, hash: String)
}

@Dao
interface ExamRuleDao {
    @Query("SELECT * FROM exam_rules ORDER BY university ASC, unit ASC, examCycle DESC")
    fun observeAllRules(): Flow<List<ExamRuleEntity>>

    @Query("SELECT * FROM exam_rules WHERE id = :id LIMIT 1")
    suspend fun getRuleById(id: String): ExamRuleEntity?

    @Query("SELECT * FROM exam_rules")
    suspend fun getAllSnapshot(): List<ExamRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rules: List<ExamRuleEntity>)
}

@Dao
interface ArchiveDao {
    @Query("SELECT * FROM archive_status ORDER BY university ASC, unit ASC, examCycle DESC")
    fun observeAll(): Flow<List<ArchiveStatusEntity>>

    @Query("SELECT * FROM archive_status")
    suspend fun getAllSnapshot(): List<ArchiveStatusEntity>

    @Query(
        "UPDATE archive_status SET verifiedQuestionsCount = :count, status = :status, " +
            "lastCheckedAt = :checkedAt WHERE university = :university AND unit = :unit AND examCycle = :examCycle"
    )
    suspend fun updateCountAndStatus(
        university: String,
        unit: String,
        examCycle: String,
        count: Int,
        status: String,
        checkedAt: Long = System.currentTimeMillis()
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(items: List<ArchiveStatusEntity>)
}

@Dao
interface TestAttemptDao {
    @Query("SELECT * FROM test_attempts WHERE ownerUid = :uid AND isDeleted = 0 ORDER BY submittedAt DESC")
    fun observeAllForUser(uid: String): Flow<List<TestAttemptEntity>>

    @Query("SELECT * FROM test_attempts WHERE ownerUid = :uid AND isDeleted = 0 AND id = :id LIMIT 1")
    suspend fun getByIdForUser(uid: String, id: Long): TestAttemptEntity?

    @Query("SELECT * FROM test_attempts WHERE ownerUid = :uid AND submittedAt = :submittedAt AND ruleId = :ruleId LIMIT 1")
    suspend fun findBySubmittedAndRuleForUser(uid: String, submittedAt: Long, ruleId: String): TestAttemptEntity?

    @Query("SELECT * FROM test_attempts WHERE ownerUid = :uid AND isDeleted = 0")
    suspend fun getActiveSnapshotForUser(uid: String): List<TestAttemptEntity>

    @Query("SELECT * FROM test_attempts WHERE ownerUid = :uid")
    suspend fun getAllIncludingTombstonesForUser(uid: String): List<TestAttemptEntity>

    @Query("SELECT COUNT(*) FROM test_attempts WHERE ownerUid = :uid AND isDeleted = 0")
    fun observeCountForUser(uid: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM test_attempts WHERE ownerUid = :legacyUid AND isDeleted = 0")
    suspend fun countByOwner(legacyUid: String): Int

    @Query("SELECT * FROM test_attempts WHERE ownerUid != :targetUid")
    suspend fun getRowsNotOwnedBy(targetUid: String): List<TestAttemptEntity>

    @Query("UPDATE test_attempts SET ownerUid = :targetUid, localDirty = 0, updatedAt = :updatedAt WHERE id = :id")
    suspend fun assignToLocalOwner(id: Long, targetUid: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE test_attempts SET ownerUid = :targetUid, localDirty = 1, updatedAt = :updatedAt WHERE ownerUid = :legacyUid")
    suspend fun reassignOwner(legacyUid: String, targetUid: String, updatedAt: Long = System.currentTimeMillis())

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(attempt: TestAttemptEntity): Long

    @Update
    suspend fun update(attempt: TestAttemptEntity)

    @Query("UPDATE test_attempts SET title = :title, updatedAt = :updatedAt, localDirty = :dirty WHERE ownerUid = :uid AND id = :id")
    suspend fun renameForUser(uid: String, id: Long, title: String, dirty: Boolean = true, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE test_attempts SET isDeleted = 1, localDirty = :dirty, updatedAt = :updatedAt WHERE ownerUid = :uid AND id = :id")
    suspend fun markDeletedByIdForUser(uid: String, id: Long, dirty: Boolean = true, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE test_attempts SET localDirty = 0 WHERE ownerUid = :uid AND submittedAt = :submittedAt AND ruleId = :ruleId")
    suspend fun markCleanBySubmittedAndRuleForUser(uid: String, submittedAt: Long, ruleId: String)

    @Query("DELETE FROM test_attempts WHERE ownerUid = :uid AND submittedAt = :submittedAt AND ruleId = :ruleId")
    suspend fun hardDeleteBySubmittedAndRuleForUser(uid: String, submittedAt: Long, ruleId: String)
}

@Dao
interface DraftSessionDao {
    @Query("SELECT * FROM active_exam_draft WHERE ownerUid = :uid LIMIT 1")
    fun observeDraftForUser(uid: String): Flow<DraftExamSessionEntity?>

    @Query("SELECT * FROM active_exam_draft WHERE ownerUid = :uid LIMIT 1")
    suspend fun getDraftForUser(uid: String): DraftExamSessionEntity?

    @Query("SELECT COUNT(*) FROM active_exam_draft WHERE ownerUid = :legacyUid")
    suspend fun countByOwner(legacyUid: String): Int

    @Query("SELECT * FROM active_exam_draft WHERE ownerUid != :targetUid ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getLatestDraftNotOwnedBy(targetUid: String): DraftExamSessionEntity?

    @Query("UPDATE active_exam_draft SET ownerUid = :targetUid WHERE ownerUid = :legacyUid")
    suspend fun reassignOwner(legacyUid: String, targetUid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDraft(draft: DraftExamSessionEntity)

    @Query("DELETE FROM active_exam_draft WHERE ownerUid = :uid")
    suspend fun clearDraftForUser(uid: String)
}

@Dao
interface SyncOutboxDao {
    @Query("SELECT * FROM sync_outbox WHERE ownerUid = :uid ORDER BY createdAt ASC")
    suspend fun getPendingForUser(uid: String): List<SyncOutboxEntity>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE ownerUid = :uid")
    fun observePendingCountForUser(uid: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_outbox WHERE ownerUid = :uid")
    suspend fun getPendingCountForUser(uid: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SyncOutboxEntity): Long

    @Query("UPDATE sync_outbox SET retryCount = retryCount + 1, lastError = :error WHERE id = :id")
    suspend fun recordFailure(id: Long, error: String)

    @Query("DELETE FROM sync_outbox WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM sync_outbox WHERE ownerUid = :uid AND entityType = :entityType AND entityKey = :entityKey")
    suspend fun deleteByKey(uid: String, entityType: String, entityKey: String)
}
