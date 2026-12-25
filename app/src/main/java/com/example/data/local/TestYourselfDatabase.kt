package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [
        QuestionEntity::class,
        ExamRuleEntity::class,
        ArchiveStatusEntity::class,
        TestAttemptEntity::class,
        DraftExamSessionEntity::class,
        SyncOutboxEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class TestYourselfDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao
    abstract fun examRuleDao(): ExamRuleDao
    abstract fun archiveDao(): ArchiveDao
    abstract fun testAttemptDao(): TestAttemptDao
    abstract fun draftSessionDao(): DraftSessionDao
    abstract fun syncOutboxDao(): SyncOutboxDao

    companion object {
        @Volatile
        private var INSTANCE: TestYourselfDatabase? = null

        /**
         * Lossless Room migration from schema v1 (unscoped global rows) to v2 (strict per-UID
         * isolation, tombstones, dirty flags, and durable sync_outbox).
         * All pre-existing v1 user records are preserved under `LEGACY_OWNER_UID` so they are
         * never deleted and never leaked automatically into another signed-in account.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1) Recreate `questions` with ownerUid, isDeleted, localDirty, and composite unique index (ownerUid, contentHash)
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `questions_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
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
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `localDirty` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `questions_new` (
                        `id`, `ownerUid`, `contentHash`, `questionText`, `optionA`, `optionB`, `optionC`, `optionD`,
                        `correctOption`, `explanation`, `university`, `unit`, `subject`, `topic`, `examCycle`,
                        `originalNumber`, `questionType`, `origin`, `verificationStatus`, `reviewStatus`,
                        `sourceName`, `sourceUrl`, `sourceYear`, `verificationNote`, `handwrittenNote`,
                        `isBookmarked`, `createdAt`, `updatedAt`, `isDeleted`, `localDirty`
                    )
                    SELECT
                        `id`, '$LEGACY_OWNER_UID', `contentHash`, `questionText`, `optionA`, `optionB`, `optionC`, `optionD`,
                        `correctOption`, `explanation`, `university`, `unit`, `subject`, `topic`, `examCycle`,
                        `originalNumber`, `questionType`, `origin`, `verificationStatus`, `reviewStatus`,
                        `sourceName`, `sourceUrl`, `sourceYear`, `verificationNote`, `handwrittenNote`,
                        `isBookmarked`, `createdAt`, `updatedAt`, 0, 1
                    FROM `questions`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `questions`")
                db.execSQL("ALTER TABLE `questions_new` RENAME TO `questions`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_questions_ownerUid_contentHash` ON `questions` (`ownerUid`, `contentHash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_ownerUid_isDeleted` ON `questions` (`ownerUid`, `isDeleted`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_ownerUid_university_unit_examCycle` ON `questions` (`ownerUid`, `university`, `unit`, `examCycle`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_ownerUid_reviewStatus` ON `questions` (`ownerUid`, `reviewStatus`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_ownerUid_origin` ON `questions` (`ownerUid`, `origin`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_questions_ownerUid_isBookmarked` ON `questions` (`ownerUid`, `isBookmarked`)")

                // 2) Recreate `test_attempts` with ownerUid, updatedAt, isDeleted, localDirty
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `test_attempts_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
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
                        `submittedAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `localDirty` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `test_attempts_new` (
                        `id`, `ownerUid`, `title`, `ruleId`, `university`, `unit`, `examCycle`, `sourceMode`,
                        `totalQuestions`, `maxPossibleMarks`, `obtainedMarks`, `positiveMarks`, `negativePenalty`,
                        `correctCount`, `wrongCount`, `unansweredCount`, `accuracyPercent`, `durationAllowedSeconds`,
                        `timeTakenSeconds`, `passedOverall`, `marksPerCorrectUsed`, `negativePerWrongUsed`,
                        `autoSubmitted`, `subjectBreakdownJson`, `topicBreakdownJson`, `questionSnapshotsJson`,
                        `submittedAt`, `updatedAt`, `isDeleted`, `localDirty`
                    )
                    SELECT
                        `id`, '$LEGACY_OWNER_UID', `title`, `ruleId`, `university`, `unit`, `examCycle`, `sourceMode`,
                        `totalQuestions`, `maxPossibleMarks`, `obtainedMarks`, `positiveMarks`, `negativePenalty`,
                        `correctCount`, `wrongCount`, `unansweredCount`, `accuracyPercent`, `durationAllowedSeconds`,
                        `timeTakenSeconds`, `passedOverall`, `marksPerCorrectUsed`, `negativePerWrongUsed`,
                        `autoSubmitted`, `subjectBreakdownJson`, `topicBreakdownJson`, `questionSnapshotsJson`,
                        `submittedAt`, `submittedAt`, 0, 1
                    FROM `test_attempts`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `test_attempts`")
                db.execSQL("ALTER TABLE `test_attempts_new` RENAME TO `test_attempts`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_test_attempts_ownerUid_submittedAt` ON `test_attempts` (`ownerUid`, `submittedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_test_attempts_ownerUid_ruleId_submittedAt` ON `test_attempts` (`ownerUid`, `ruleId`, `submittedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_test_attempts_ownerUid_isDeleted` ON `test_attempts` (`ownerUid`, `isDeleted`)")

                // 3) Recreate `active_exam_draft` keyed by `ownerUid`
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `active_exam_draft_new` (
                        `ownerUid` TEXT NOT NULL PRIMARY KEY,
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
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `active_exam_draft_new` (
                        `ownerUid`, `title`, `ruleId`, `sourceMode`, `questionIdsJson`,
                        `answersJson`, `markedForReviewJson`, `currentIndex`,
                        `remainingSeconds`, `totalAllowedSeconds`, `updatedAt`
                    )
                    SELECT
                        '$LEGACY_OWNER_UID', `title`, `ruleId`, `sourceMode`, `questionIdsJson`,
                        `answersJson`, `markedForReviewJson`, `currentIndex`,
                        `remainingSeconds`, `totalAllowedSeconds`, `updatedAt`
                    FROM `active_exam_draft`
                    LIMIT 1
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `active_exam_draft`")
                db.execSQL("ALTER TABLE `active_exam_draft_new` RENAME TO `active_exam_draft`")

                // 4) Create durable `sync_outbox` table
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_outbox` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `entityKey` TEXT NOT NULL,
                        `operation` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `retryCount` INTEGER NOT NULL,
                        `lastError` TEXT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_outbox_ownerUid_createdAt` ON `sync_outbox` (`ownerUid`, `createdAt`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sync_outbox_ownerUid_entityType_entityKey` ON `sync_outbox` (`ownerUid`, `entityType`, `entityKey`)")
            }
        }

        fun getInstance(context: Context): TestYourselfDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): TestYourselfDatabase {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            return Room.databaseBuilder(
                appContext,
                TestYourselfDatabase::class.java,
                "test_yourself.db"
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        scope.launch {
                            INSTANCE?.let { database ->
                                database.examRuleDao().upsertAll(OfficialExamSeedData.buildRuleEntities())
                                database.archiveDao().insertAllIgnore(OfficialExamSeedData.buildInitialArchiveStatusEntities())
                            }
                        }
                    }
                })
                .build()
        }
    }
}
