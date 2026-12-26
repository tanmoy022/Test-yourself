package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.core.BackupManager
import com.example.data.ai.AiProviderType
import com.example.data.local.DraftExamSessionEntity
import com.example.data.local.LEGACY_OWNER_UID
import com.example.data.local.LOCAL_OWNER_UID
import com.example.data.local.QuestionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.local.TestYourselfDatabase
import com.example.data.local.ThemePreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.QuestionOrigin
import com.example.data.model.ReviewStatus
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.example.data.remote.SharedQuestionDoc
import com.example.data.repository.ExamRepository
import com.example.data.repository.QuestionRepository
import com.example.data.repository.QuestionSaveOutcome
import com.example.data.repository.TestHistoryRepository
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
        ownerUid: String = LOCAL_OWNER_UID,
        text: String,
        optA: String = "Alpha",
        optB: String = "Beta",
        optC: String = "Gamma",
        optD: String = "Delta",
        originalNumber: Int? = null,
        isBookmarked: Boolean = false,
        handwrittenNote: String = "",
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
            examCycle = "2024-25",
            originalNumber = originalNumber,
            questionType = "MCQ",
            origin = QuestionOrigin.USER_CREATED.name,
            verificationStatus = VerificationStatus.VERIFIED.name,
            reviewStatus = ReviewStatus.APPROVED.name,
            sourceName = "Local Entry",
            isBookmarked = isBookmarked,
            handwrittenNote = handwrittenNote,
            isDeleted = isDeleted,
            localDirty = localDirty
        )
    }

    private fun sampleAttempt(
        ownerUid: String = LOCAL_OWNER_UID,
        title: String,
        submittedAt: Long = 1760000001000L,
        ruleId: String = "cu_b_2024_25"
    ) = TestAttemptEntity(
        ownerUid = ownerUid,
        title = title,
        ruleId = ruleId,
        university = "CU",
        unit = "B Unit",
        examCycle = "2024-25",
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
        updatedAt = submittedAt
    )

    @Test
    fun `room MIGRATION_1_2 preserves legacy rows and consolidates cleanly into LOCAL_OWNER_UID`() = runBlocking {
        val dbName = "migration_local_only_test.db"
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

        rawDb.query("SELECT ownerUid, contentHash, originalNumber FROM questions").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(LEGACY_OWNER_UID, c.getString(0))
            assertEquals("hash_legacy_1", c.getString(1))
            assertEquals(7, c.getInt(2))
        }
        rawDb.close()
        helper.close()
        context.deleteDatabase(dbName)
        Unit
    }

    @Test
    fun `consolidateLegacyLocalRows adopts prior single-device data without duplicate collisions`() = runBlocking {
        val qRepo = QuestionRepository(db.questionDao(), db.archiveDao())
        val hRepo = TestHistoryRepository(db.testAttemptDao())
        val eRepo = ExamRepository(db.examRuleDao(), db.archiveDao(), db.draftSessionDao())

        db.questionDao().insertIgnore(sampleQuestion(ownerUid = "old_uid_123", text = "Unique Prior Question?"))
        db.questionDao().insertIgnore(sampleQuestion(ownerUid = LEGACY_OWNER_UID, text = "Shared Duplicate Question?"))
        db.questionDao().insertIgnore(sampleQuestion(ownerUid = LOCAL_OWNER_UID, text = "Shared Duplicate Question?", isBookmarked = true))
        db.testAttemptDao().insert(sampleAttempt(ownerUid = "old_uid_123", title = "Prior Mock", submittedAt = 999L))
        db.draftSessionDao().saveDraft(
            DraftExamSessionEntity("old_uid_123", "Saved Draft", "r1", "MIXED", "[1]", "{}", "[]", 0, 45, 60)
        )

        val movedQ = qRepo.consolidateLegacyLocalRows()
        val movedA = hRepo.consolidateLegacyLocalAttempts()
        eRepo.consolidateLegacyLocalDraft()

        assertEquals(1, movedQ)
        assertEquals(1, movedA)
        val localQs = qRepo.getAllSnapshot()
        assertEquals(2, localQs.size)
        assertTrue(localQs.first { it.questionText == "Shared Duplicate Question?" }.isBookmarked)
        assertEquals("Prior Mock", hRepo.getAllSnapshot().single().title)
        assertEquals("Saved Draft", eRepo.getDraft()?.title)
    }

    @Test
    fun `mergeSharedQuestions preserves local bookmarks, notes, tombstones, and user-created questions`() = runBlocking {
        val repo = QuestionRepository(db.questionDao(), db.archiveDao())

        val userCreated = sampleQuestion(text = "My Private Custom Question?")
        val existingShared = sampleQuestion(
            text = "Shared Question 1?",
            isBookmarked = true,
            handwrittenNote = "My personal note",
            localDirty = false
        )
        val locallyDeletedShared = sampleQuestion(
            text = "Shared Question Hidden?",
            isDeleted = true,
            localDirty = true
        )
        db.questionDao().insertIgnore(userCreated)
        db.questionDao().insertIgnore(existingShared)
        db.questionDao().insertIgnore(locallyDeletedShared)

        val remote = listOf(
            SharedQuestionDoc(
                contentHash = existingShared.contentHash,
                questionText = existingShared.questionText,
                optionA = existingShared.optionA,
                optionB = existingShared.optionB,
                optionC = existingShared.optionC,
                optionD = existingShared.optionD,
                correctOption = "A",
                explanation = "Updated official explanation.",
                university = "CU",
                unit = "B Unit",
                subject = "Physics",
                examCycle = "2024-25",
                origin = QuestionOrigin.AUTHENTIC_PAST.name,
                verificationStatus = VerificationStatus.VERIFIED.name,
                reviewStatus = ReviewStatus.APPROVED.name,
                sourceUrl = "https://admission.cu.ac.bd",
                sourceName = "CU Booklet",
                sourceYear = "2024"
            ),
            SharedQuestionDoc(
                contentHash = locallyDeletedShared.contentHash,
                questionText = locallyDeletedShared.questionText,
                optionA = locallyDeletedShared.optionA,
                optionB = locallyDeletedShared.optionB,
                optionC = locallyDeletedShared.optionC,
                optionD = locallyDeletedShared.optionD,
                correctOption = "A",
                university = "GST",
                unit = "A Unit",
                subject = "Chemistry",
                origin = QuestionOrigin.AUTHENTIC_PAST.name,
                verificationStatus = VerificationStatus.VERIFIED.name,
                reviewStatus = ReviewStatus.APPROVED.name
            ),
            SharedQuestionDoc(
                contentHash = BackupManager.buildContentHash("Brand New Shared?", "1", "2", "3", "4"),
                questionText = "Brand New Shared?",
                optionA = "1",
                optionB = "2",
                optionC = "3",
                optionD = "4",
                correctOption = "B",
                university = "GST",
                unit = "B Unit",
                subject = "English",
                examCycle = "2025-26",
                origin = QuestionOrigin.AUTHENTIC_PAST.name,
                verificationStatus = VerificationStatus.VERIFIED.name,
                reviewStatus = ReviewStatus.APPROVED.name,
                sourceUrl = "https://gstadmission.ac.bd"
            )
        )

        val result = repo.mergeSharedQuestions(remote)
        assertEquals(1, result.addedCount)
        assertEquals(1, result.updatedCount)
        assertEquals(1, result.skippedCount)

        val all = repo.getAllSnapshot().associateBy { it.questionText }
        assertTrue("User-created question must remain", all.containsKey("My Private Custom Question?"))
        assertFalse("Deleted shared question must stay hidden", all.containsKey("Shared Question Hidden?"))
        assertTrue("New shared question must be added", all.containsKey("Brand New Shared?"))

        val updated = all["Shared Question 1?"]
        assertNotNull(updated)
        assertTrue("Bookmark must be preserved", updated!!.isBookmarked)
        assertEquals("My personal note", updated.handwrittenNote)
        assertEquals("Updated official explanation.", updated.explanation)
        assertEquals("https://admission.cu.ac.bd", updated.sourceUrl)
    }

    @Test
    fun `updateQuestion handles duplicate conflict safely without losing original`() = runBlocking {
        val repo = QuestionRepository(db.questionDao(), db.archiveDao())
        val q1 = sampleQuestion(text = "Question One?")
        val q2 = sampleQuestion(text = "Question Two?")
        val id1 = db.questionDao().insertIgnore(q1)
        db.questionDao().insertIgnore(q2)

        val conflict = repo.updateQuestion(q1.copy(id = id1, questionText = q2.questionText))
        assertTrue(conflict is QuestionSaveOutcome.DuplicateConflict)
        assertNotNull(db.questionDao().findByHashForUser(LOCAL_OWNER_UID, q1.contentHash))
    }

    @Test
    fun `ThemePreferences stores local theme, shared sync metadata, and optional AI provider`() = runBlocking {
        val prefs = ThemePreferences(context)
        prefs.setThemeMode(AppThemeMode.BLACK_LAVENDER)
        prefs.setSyncLauncherIcon(false)
        prefs.setAiProviderType(AiProviderType.OPENROUTER)
        prefs.recordSharedSyncSuccess(1760000000000L, "Updated shared bank: 2 new, 0 updated (2 checked).")

        val snap = prefs.getSnapshot()
        assertEquals(AppThemeMode.BLACK_LAVENDER, snap.themeMode)
        assertFalse(snap.syncLauncherIcon)
        assertEquals(AiProviderType.OPENROUTER, snap.aiProviderType)
        assertEquals(1760000000000L, snap.lastSharedSyncAt)
        assertNull(snap.lastSharedSyncError)
        assertTrue(snap.lastSharedSyncSummary.contains("2 new"))

        prefs.recordSharedSyncError("Offline mode")
        assertEquals("Offline mode", prefs.lastSharedSyncError.first())
    }
}
