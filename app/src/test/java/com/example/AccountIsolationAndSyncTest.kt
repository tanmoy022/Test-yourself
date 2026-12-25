package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.BackupManager
import com.example.data.local.DraftExamSessionEntity
import com.example.data.local.LEGACY_OWNER_UID
import com.example.data.local.QuestionEntity
import com.example.data.local.SyncOutboxEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.local.TestYourselfDatabase
import com.example.data.local.ThemePreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.QuestionOrigin
import com.example.data.model.ReviewStatus
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.example.data.remote.CloudQuestionDoc
import com.example.data.remote.CloudTestAttemptDoc
import com.example.data.remote.SnapshotBatch
import com.example.data.repository.QuestionRepository
import com.example.data.repository.QuestionSaveOutcome
import com.example.data.repository.TestHistoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AccountIsolationAndSyncTest {

    private lateinit var context: Context
    private lateinit var db: TestYourselfDatabase

    private val uidA = "account_alpha_uid"
    private val uidB = "account_beta_uid"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TestYourselfDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleQuestion(
        ownerUid: String,
        text: String,
        optA: String = "Alpha",
        optB: String = "Beta",
        optC: String = "Gamma",
        optD: String = "Delta",
        originalNumber: Int? = null,
        isBookmarked: Boolean = false,
        localDirty: Boolean = false,
        isDeleted: Boolean = false
    ): QuestionEntity {
        val hash = BackupManager.buildContentHash(text, optA, optB, optC, optD)
        return QuestionEntity(
            ownerUid = ownerUid,
            contentHash = hash,
            questionText = text,
            optionA = optA,
            optionB = optB,
            optionC = optC,
            optionD = optD,
            correctOption = "A",
            explanation = "Explanation for $text",
            university = UniversityCode.CU.name,
            unit = "B Unit",
            subject = "Physics",
            topic = "Mechanics",
            examCycle = "2025-26",
            originalNumber = originalNumber,
            questionType = "MCQ",
            origin = QuestionOrigin.AI_GENERATED.name,
            verificationStatus = VerificationStatus.VERIFIED.name,
            reviewStatus = ReviewStatus.APPROVED.name,
            sourceName = "Unit Test",
            isBookmarked = isBookmarked,
            isDeleted = isDeleted,
            localDirty = localDirty
        )
    }

    private fun sampleAttempt(
        ownerUid: String,
        title: String,
        submittedAt: Long = 1760000001000L,
        ruleId: String = "cu_b_2025_26",
        localDirty: Boolean = false,
        isDeleted: Boolean = false
    ) = TestAttemptEntity(
        ownerUid = ownerUid,
        title = title,
        ruleId = ruleId,
        university = "CU",
        unit = "B Unit",
        examCycle = "2025-26",
        sourceMode = "MIXED_LABELED",
        totalQuestions = 1,
        maxPossibleMarks = 1.0,
        obtainedMarks = 1.0,
        positiveMarks = 1.0,
        negativePenalty = 0.0,
        correctCount = 1,
        wrongCount = 0,
        unansweredCount = 0,
        accuracyPercent = 100.0,
        durationAllowedSeconds = 60,
        timeTakenSeconds = 20,
        passedOverall = true,
        marksPerCorrectUsed = 1.0,
        negativePerWrongUsed = 0.25,
        autoSubmitted = false,
        subjectBreakdownJson = "[]",
        topicBreakdownJson = "[]",
        questionSnapshotsJson = "[]",
        submittedAt = submittedAt,
        updatedAt = submittedAt,
        isDeleted = isDeleted,
        localDirty = localDirty
    )

    @Test
    fun `room MIGRATION_1_2 preserves legacy questions attempts and draft under LEGACY_OWNER_UID`() {
        val dbName = "migration_v1_to_v2_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(sDb: SupportSQLiteDatabase) {
                        sDb.execSQL(
                            """
                            CREATE TABLE `questions` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `contentHash` TEXT NOT NULL,
                                `questionText` TEXT NOT NULL,
                                `optionA` TEXT NOT NULL,
                                `optionB` TEXT NOT NULL,
                                `optionC` TEXT NOT NULL,
                                `optionD` TEXT NOT NULL,
                                `correctOption` TEXT NOT NULL,
                                `explanation` TEXT NOT NULL,
                                `university` TEXT NOT NULL,
                                `unit` TEXT NOT NULL,
                                `subject` TEXT NOT NULL,
                                `topic` TEXT NOT NULL,
                                `examCycle` TEXT NOT NULL,
                                `originalNumber` INTEGER,
                                `questionType` TEXT NOT NULL,
                                `origin` TEXT NOT NULL,
                                `verificationStatus` TEXT NOT NULL,
                                `reviewStatus` TEXT NOT NULL,
                                `sourceName` TEXT NOT NULL,
                                `sourceUrl` TEXT NOT NULL,
                                `sourceYear` TEXT NOT NULL,
                                `verificationNote` TEXT NOT NULL,
                                `handwrittenNote` TEXT NOT NULL,
                                `isBookmarked` INTEGER NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        sDb.execSQL(
                            """
                            CREATE TABLE `test_attempts` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `title` TEXT NOT NULL,
                                `ruleId` TEXT NOT NULL,
                                `university` TEXT NOT NULL,
                                `unit` TEXT NOT NULL,
                                `examCycle` TEXT NOT NULL,
                                `sourceMode` TEXT NOT NULL,
                                `totalQuestions` INTEGER NOT NULL,
                                `maxPossibleMarks` REAL NOT NULL,
                                `obtainedMarks` REAL NOT NULL,
                                `positiveMarks` REAL NOT NULL,
                                `negativePenalty` REAL NOT NULL,
                                `correctCount` INTEGER NOT NULL,
                                `wrongCount` INTEGER NOT NULL,
                                `unansweredCount` INTEGER NOT NULL,
                                `accuracyPercent` REAL NOT NULL,
                                `durationAllowedSeconds` INTEGER NOT NULL,
                                `timeTakenSeconds` INTEGER NOT NULL,
                                `passedOverall` INTEGER,
                                `marksPerCorrectUsed` REAL NOT NULL,
                                `negativePerWrongUsed` REAL NOT NULL,
                                `autoSubmitted` INTEGER NOT NULL,
                                `subjectBreakdownJson` TEXT NOT NULL,
                                `topicBreakdownJson` TEXT NOT NULL,
                                `questionSnapshotsJson` TEXT NOT NULL,
                                `submittedAt` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        sDb.execSQL(
                            """
                            CREATE TABLE `active_exam_draft` (
                                `id` INTEGER PRIMARY KEY NOT NULL,
                                `title` TEXT NOT NULL,
                                `ruleId` TEXT NOT NULL,
                                `sourceMode` TEXT NOT NULL,
                                `questionIdsJson` TEXT NOT NULL,
                                `answersJson` TEXT NOT NULL,
                                `markedForReviewJson` TEXT NOT NULL,
                                `currentIndex` INTEGER NOT NULL,
                                `remainingSeconds` INTEGER NOT NULL,
                                `totalAllowedSeconds` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        sDb.execSQL(
                            """
                            INSERT INTO `questions` VALUES (
                                1, 'hash_legacy_1', 'Legacy Q?', 'A', 'B', 'C', 'D', 'A', 'Exp',
                                'CU', 'B Unit', 'Physics', 'Optics', '2024-25', 7, 'MCQ',
                                'AUTHENTIC_PAST', 'VERIFIED', 'APPROVED', 'Booklet', '', '2024', '', '', 1, 1000, 2000
                            )
                            """.trimIndent()
                        )
                        sDb.execSQL(
                            """
                            INSERT INTO `test_attempts` VALUES (
                                1, 'Legacy Mock', 'cu_b_2024_25', 'CU', 'B Unit', '2024-25', 'MIXED_LABELED',
                                1, 1.0, 1.0, 1.0, 0.0, 1, 0, 0, 100.0, 60, 15, 1, 1.0, 0.25, 0,
                                '[]', '[]', '[]', 5000
                            )
                            """.trimIndent()
                        )
                        sDb.execSQL(
                            """
                            INSERT INTO `active_exam_draft` VALUES (
                                1, 'Legacy Draft', 'cu_b_2024_25', 'MIXED_LABELED', '[1]', '{}', '[]', 0, 30, 60, 6000
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(sDb: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val rawDb = helper.writableDatabase
        TestYourselfDatabase.MIGRATION_1_2.migrate(rawDb)

        rawDb.query("SELECT ownerUid, contentHash, isDeleted, localDirty, originalNumber FROM questions").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(LEGACY_OWNER_UID, c.getString(0))
            assertEquals("hash_legacy_1", c.getString(1))
            assertEquals(0, c.getInt(2))
            assertEquals(1, c.getInt(3))
            assertEquals(7, c.getInt(4))
        }
        rawDb.query("SELECT ownerUid, title, updatedAt, isDeleted, localDirty FROM test_attempts").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(LEGACY_OWNER_UID, c.getString(0))
            assertEquals("Legacy Mock", c.getString(1))
            assertEquals(5000L, c.getLong(2))
            assertEquals(0, c.getInt(3))
            assertEquals(1, c.getInt(4))
        }
        rawDb.query("SELECT ownerUid, title FROM active_exam_draft").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(LEGACY_OWNER_UID, c.getString(0))
            assertEquals("Legacy Draft", c.getString(1))
        }
        // Verify sync_outbox table exists
        rawDb.execSQL(
            "INSERT INTO sync_outbox (ownerUid, entityType, entityKey, operation, payloadJson, createdAt, retryCount, lastError) " +
                "VALUES ('$uidA', 'QUESTION', 'hash_1', 'UPSERT', '{}', 1000, 0, NULL)"
        )
        rawDb.query("SELECT COUNT(*) FROM sync_outbox").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        rawDb.close()
        helper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `questions attempts and drafts are strictly isolated per UID including identical contentHash`() = runBlocking {
        val qA = sampleQuestion(uidA, "Same question?")
        val qB = sampleQuestion(uidB, "Same question?")
        assertEquals(qA.contentHash, qB.contentHash)

        assertTrue(db.questionDao().insertIgnore(qA) > 0L)
        assertTrue(db.questionDao().insertIgnore(qB) > 0L)

        assertEquals(1, db.questionDao().getActiveSnapshotForUser(uidA).size)
        assertEquals(1, db.questionDao().getActiveSnapshotForUser(uidB).size)
        assertEquals(0, db.questionDao().getActiveSnapshotForUser("other_uid").size)

        db.testAttemptDao().insert(sampleAttempt(uidA, "Alice Attempt", submittedAt = 1000L))
        db.testAttemptDao().insert(sampleAttempt(uidB, "Bob Attempt", submittedAt = 2000L))
        assertEquals("Alice Attempt", db.testAttemptDao().getActiveSnapshotForUser(uidA).single().title)
        assertEquals("Bob Attempt", db.testAttemptDao().getActiveSnapshotForUser(uidB).single().title)

        db.draftSessionDao().saveDraft(
            DraftExamSessionEntity(uidA, "Alice Draft", "r1", "MIXED", "[1]", "{}", "[]", 0, 60, 60)
        )
        db.draftSessionDao().saveDraft(
            DraftExamSessionEntity(uidB, "Bob Draft", "r2", "MIXED", "[2]", "{}", "[]", 0, 120, 120)
        )
        assertEquals("Alice Draft", db.draftSessionDao().getDraftForUser(uidA)?.title)
        assertEquals("Bob Draft", db.draftSessionDao().getDraftForUser(uidB)?.title)
        db.draftSessionDao().clearDraftForUser(uidA)
        assertNull(db.draftSessionDao().getDraftForUser(uidA))
        assertNotNull(db.draftSessionDao().getDraftForUser(uidB))
    }

    @Test
    fun `tombstones prevent resurrection and remote delete only reconciles authoritative snapshots`() = runBlocking {
        val activeUid = MutableStateFlow<String?>(uidA)
        val repo = QuestionRepository(db.questionDao(), db.archiveDao(), activeUid, syncCoordinator = null)

        val localDeleted = sampleQuestion(uidA, "Deleted locally?", isDeleted = true, localDirty = true)
        val localClean = sampleQuestion(uidA, "Clean synced?", isDeleted = false, localDirty = false)
        val localDirtyEdit = sampleQuestion(uidA, "Edited locally?", isBookmarked = true, localDirty = true)
        db.questionDao().insertIgnore(localDeleted)
        db.questionDao().insertIgnore(localClean)
        db.questionDao().insertIgnore(localDirtyEdit)

        val remoteDeletedDoc = CloudQuestionDoc.fromRoom(localDeleted.copy(isDeleted = false), uidA)
        val remoteStaleDirtyDoc = CloudQuestionDoc.fromRoom(localDirtyEdit.copy(isBookmarked = false), uidA)

        // 1) Cache snapshot must NOT delete localClean even though localClean is omitted from remote list
        repo.mergeRemoteQuestions(uidA, SnapshotBatch(listOf(remoteDeletedDoc, remoteStaleDirtyDoc), isFromCache = true))
        val afterCache = db.questionDao().getActiveSnapshotForUser(uidA).associateBy { it.contentHash }
        assertFalse("Tombstoned record must not resurrect", afterCache.containsKey(localDeleted.contentHash))
        assertTrue("Cache snapshot must not remotely delete clean row", afterCache.containsKey(localClean.contentHash))
        assertTrue("Dirty local bookmark must not be overwritten", afterCache[localDirtyEdit.contentHash]?.isBookmarked == true)

        // 2) Authoritative server snapshot (!isFromCache) deletes localClean, still keeps tombstone & dirty edit
        repo.mergeRemoteQuestions(uidA, SnapshotBatch(listOf(remoteDeletedDoc, remoteStaleDirtyDoc), isFromCache = false))
        val afterServer = db.questionDao().getActiveSnapshotForUser(uidA).associateBy { it.contentHash }
        assertFalse("Tombstoned record must still not resurrect", afterServer.containsKey(localDeleted.contentHash))
        assertFalse("Clean row missing from server snapshot must be removed", afterServer.containsKey(localClean.contentHash))
        assertTrue("Dirty local edit must survive server snapshot", afterServer[localDirtyEdit.contentHash]?.isBookmarked == true)
    }

    @Test
    fun `updateQuestion handles duplicate conflict safely and replaces tombstoned target hash`() = runBlocking {
        val activeUid = MutableStateFlow<String?>(uidA)
        val repo = QuestionRepository(db.questionDao(), db.archiveDao(), activeUid, syncCoordinator = null)

        val q1 = sampleQuestion(uidA, "Question One?")
        val q2 = sampleQuestion(uidA, "Question Two?")
        val qTombstoned = sampleQuestion(uidA, "Question Tombstoned?", isDeleted = true, localDirty = true)
        val id1 = db.questionDao().insertIgnore(q1)
        db.questionDao().insertIgnore(q2)
        db.questionDao().insertIgnore(qTombstoned)

        // Colliding with active q2 returns DuplicateConflict without losing q1
        val conflict = repo.updateQuestion(q1.copy(id = id1, questionText = q2.questionText), uidOverride = uidA)
        assertTrue(conflict is QuestionSaveOutcome.DuplicateConflict)
        assertNotNull(db.questionDao().findByHashForUser(uidA, q1.contentHash))

        // Updating q1 to match a tombstoned hash succeeds cleanly and tombstones the old hash
        val replaced = repo.updateQuestion(q1.copy(id = id1, questionText = qTombstoned.questionText), uidOverride = uidA)
        assertTrue(replaced is QuestionSaveOutcome.Saved)
        val oldRow = db.questionDao().findByHashForUser(uidA, q1.contentHash)
        val newRow = db.questionDao().findByHashForUser(uidA, qTombstoned.contentHash)
        assertTrue("Old hash must be tombstoned after hash change", oldRow?.isDeleted == true)
        assertTrue("New target hash must be active", newRow?.isDeleted == false)
    }

    @Test
    fun `mergeRemoteAttempts updates renamed title on clean row and preserves dirty row and tombstone`() = runBlocking {
        val activeUid = MutableStateFlow<String?>(uidA)
        val repo = TestHistoryRepository(db.testAttemptDao(), activeUid, syncCoordinator = null)

        val clean = sampleAttempt(uidA, "Old Title", submittedAt = 100L, ruleId = "r1", localDirty = false)
        val dirty = sampleAttempt(uidA, "Local Unsynced Title", submittedAt = 200L, ruleId = "r2", localDirty = true)
        val deleted = sampleAttempt(uidA, "Deleted Title", submittedAt = 300L, ruleId = "r3", isDeleted = true, localDirty = true)
        db.testAttemptDao().insert(clean)
        db.testAttemptDao().insert(dirty)
        db.testAttemptDao().insert(deleted)

        val remote = listOf(
            CloudTestAttemptDoc.fromRoom(clean.copy(title = "Renamed Remotely"), uidA),
            CloudTestAttemptDoc.fromRoom(dirty.copy(title = "Stale Remote Title"), uidA),
            CloudTestAttemptDoc.fromRoom(deleted.copy(isDeleted = false), uidA)
        )
        repo.mergeRemoteAttempts(uidA, SnapshotBatch(remote, isFromCache = false))

        val rows = db.testAttemptDao().getActiveSnapshotForUser(uidA).associateBy { it.submittedAt }
        assertEquals("Renamed Remotely", rows[100L]?.title)
        assertEquals("Local Unsynced Title", rows[200L]?.title)
        assertFalse("Deleted attempt must not resurrect", rows.containsKey(300L))
    }

    @Test
    fun `legacy records are isolated until explicitly reassigned and outbox upserts dedupe by key`() = runBlocking {
        db.questionDao().insertIgnore(sampleQuestion(LEGACY_OWNER_UID, "Legacy Q1?"))
        assertEquals(0, db.questionDao().countByOwner(uidA))
        assertEquals(1, db.questionDao().countByOwner(LEGACY_OWNER_UID))

        // Reassign once to uidA
        db.questionDao().reassignOwner(LEGACY_OWNER_UID, uidA)
        assertEquals(0, db.questionDao().countByOwner(LEGACY_OWNER_UID))
        assertEquals(1, db.questionDao().countByOwner(uidA))
        assertTrue(db.questionDao().getActiveSnapshotForUser(uidA).single().localDirty)

        // Outbox deduplicates by (ownerUid, entityType, entityKey)
        db.syncOutboxDao().upsert(SyncOutboxEntity(ownerUid = uidA, entityType = "QUESTION", entityKey = "k1", operation = "UPSERT", payloadJson = "{\"v\":1}", createdAt = 1L))
        db.syncOutboxDao().upsert(SyncOutboxEntity(ownerUid = uidA, entityType = "QUESTION", entityKey = "k1", operation = "DELETE", payloadJson = "{\"v\":2}", createdAt = 2L))
        val pending = db.syncOutboxDao().getPendingForUser(uidA)
        assertEquals(1, pending.size)
        assertEquals("DELETE", pending.single().operation)
    }

    @Test
    fun `ThemePreferences isolates settings per UID and protects dirty local choice from remote overwrite`() = runBlocking {
        val prefs = ThemePreferences(context)
        val u1 = "prefs_iso_user_1"
        val u2 = "prefs_iso_user_2"

        prefs.setThemeMode(u1, AppThemeMode.DARK_BABY_PINK, markDirty = true)
        prefs.setThemeMode(u2, AppThemeMode.BLACK_LAVENDER, markDirty = false)

        assertEquals(AppThemeMode.DARK_BABY_PINK, prefs.observeThemeMode(u1).first())
        assertEquals(AppThemeMode.BLACK_LAVENDER, prefs.observeThemeMode(u2).first())
        assertEquals(AppThemeMode.BLACK_WHITE, prefs.observeThemeMode(null).first())

        // Remote snapshot cannot overwrite u1 while localDirty == true
        prefs.applyRemoteSettings(u1, AppThemeMode.BLACK_WHITE, syncLauncherIcon = false, lastBackupAt = 500L)
        assertEquals(AppThemeMode.DARK_BABY_PINK, prefs.observeThemeMode(u1).first())

        // Once marked clean, remote snapshot applies
        prefs.markSettingsClean(u1)
        prefs.applyRemoteSettings(u1, AppThemeMode.BLACK_WHITE, syncLauncherIcon = false, lastBackupAt = 500L)
        assertEquals(AppThemeMode.BLACK_WHITE, prefs.observeThemeMode(u1).first())
    }
}
