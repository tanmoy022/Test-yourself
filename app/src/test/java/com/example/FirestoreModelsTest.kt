package com.example

import com.example.core.BackupManager
import com.example.data.local.QuestionEntity
import com.example.data.local.TestAttemptEntity
import com.example.data.model.AppThemeMode
import com.example.data.model.QuestionOrigin
import com.example.data.model.ReviewStatus
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.example.data.remote.CloudQuestionDoc
import com.example.data.remote.CloudTestAttemptDoc
import com.example.data.remote.OutboxPayloadCodec
import com.example.data.remote.UserProfileSettingsDoc
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FirestoreModelsTest {

    private val uid = "user_test_001"

    @Test
    fun `user settings create and update maps match rules schema without id key`() {
        val doc = UserProfileSettingsDoc(
            id = uid,
            userId = uid,
            displayName = "Test Student",
            themeMode = AppThemeMode.BLACK_LAVENDER.storageKey,
            syncLauncherIcon = true,
            lastBackupAt = 12345L
        )
        val map = doc.toCreateMap(uid)
        assertFalse("Must not write @DocumentId 'id' field", map.containsKey("id"))
        assertEquals(uid, map["userId"])
        assertEquals("black_lavender", map["themeMode"])
        assertEquals(true, map["syncLauncherIcon"])
        assertEquals(12345L, map["lastBackupAt"])
        assertTrue(map.containsKey("createdAt"))
        assertTrue(map.containsKey("updatedAt"))

        val updateMap = doc.toUpdateMap()
        assertFalse(updateMap.containsKey("userId"))
        assertFalse(updateMap.containsKey("createdAt"))
        assertEquals("black_lavender", updateMap["themeMode"])
    }

    @Test
    fun `question create map omits null originalNumber and update map deletes cleared originalNumber`() {
        val hash = BackupManager.buildContentHash(
            "What is the capital of Bangladesh?",
            "Dhaka",
            "Chattogram",
            "Khulna",
            "Sylhet"
        )
        val entity = QuestionEntity(
            id = 42L,
            ownerUid = uid,
            contentHash = hash,
            questionText = "What is the capital of Bangladesh?",
            optionA = "Dhaka",
            optionB = "Chattogram",
            optionC = "Khulna",
            optionD = "Sylhet",
            correctOption = "A",
            explanation = "Dhaka is the capital.",
            university = UniversityCode.CU.name,
            unit = "B Unit",
            subject = "General Knowledge",
            topic = "Bangladesh",
            examCycle = "2025-26",
            originalNumber = null,
            questionType = "MCQ",
            origin = QuestionOrigin.AI_GENERATED.name,
            verificationStatus = VerificationStatus.VERIFIED.name,
            reviewStatus = ReviewStatus.APPROVED.name,
            sourceName = "AI from User Source",
            isBookmarked = true
        )
        val cloud = CloudQuestionDoc.fromRoom(entity, uid)
        val createMap = cloud.toCreateMap(uid)

        assertFalse("Must not write 'id' field", createMap.containsKey("id"))
        assertFalse("Must not write 'isBookmarked' field", createMap.containsKey("isBookmarked"))
        assertFalse("Must omit null originalNumber on create", createMap.containsKey("originalNumber"))
        assertEquals(true, createMap["bookmarked"])
        assertEquals(hash, createMap["contentHash"])
        assertEquals(64, (createMap["contentHash"] as String).length)
        assertEquals("AI_GENERATED", createMap["origin"])

        val updateMap = cloud.toUpdateMap()
        assertEquals("Clearing originalNumber must emit FieldValue.delete()", FieldValue.delete(), updateMap["originalNumber"])

        val roundTrip = cloud.toRoomEntity(ownerUid = uid, existingLocalId = 7L)
        assertEquals(7L, roundTrip.id)
        assertEquals(uid, roundTrip.ownerUid)
        assertEquals(true, roundTrip.isBookmarked)
        assertEquals(false, roundTrip.isDeleted)
        assertEquals(false, roundTrip.localDirty)
        assertEquals(hash, roundTrip.contentHash)
        assertNull(roundTrip.originalNumber)
    }

    @Test
    fun `authentic past question includes originalNumber and deterministic attempt docId`() {
        val hash = BackupManager.buildContentHash("Q1?", "A", "B", "C", "D")
        val pastEntity = QuestionEntity(
            ownerUid = uid,
            contentHash = hash,
            questionText = "Q1?",
            optionA = "A",
            optionB = "B",
            optionC = "C",
            optionD = "D",
            correctOption = "B",
            explanation = "Official key.",
            university = UniversityCode.GST.name,
            unit = "A Unit",
            subject = "Physics",
            topic = "Optics",
            examCycle = "2024-25",
            originalNumber = 15,
            questionType = "MCQ",
            origin = QuestionOrigin.AUTHENTIC_PAST.name,
            verificationStatus = VerificationStatus.VERIFIED.name,
            reviewStatus = ReviewStatus.APPROVED.name,
            sourceName = "GST Official Booklet"
        )
        val cloud = CloudQuestionDoc.fromRoom(pastEntity, uid)
        val map = cloud.toCreateMap(uid)
        assertEquals(15, map["originalNumber"])
        assertEquals(15, cloud.toUpdateMap()["originalNumber"])
        assertEquals("AUTHENTIC_PAST", map["origin"])

        val attempt = TestAttemptEntity(
            id = 5L,
            ownerUid = uid,
            title = "GST A Unit Custom",
            ruleId = "gst_a_2024_25",
            university = "GST",
            unit = "A Unit",
            examCycle = "2024-25",
            sourceMode = "AUTHENTIC_ONLY",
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
            subjectBreakdownJson = """[{"subject":"Physics","total":1,"correct":1,"wrong":0,"unanswered":0,"obtainedMarks":1.0,"maxMarks":1.0,"accuracyPercent":100.0}]""",
            topicBreakdownJson = """[{"topic":"Optics","total":1,"correct":1,"accuracyPercent":100.0}]""",
            questionSnapshotsJson = """[{"questionText":"Q1?","optionA":"A","optionB":"B","optionC":"C","optionD":"D","correctOption":"B","selectedOption":"B","explanation":"Official key.","subject":"Physics","origin":"AUTHENTIC_PAST"}]""",
            submittedAt = 1760000000000L
        )
        val attemptDoc = CloudTestAttemptDoc.fromRoom(attempt, uid)
        assertEquals("att_1760000000000_gst_a_2024_25", attemptDoc.id)
        val attemptMap = attemptDoc.toCreateMap(uid)
        assertFalse(attemptMap.containsKey("id"))
        assertEquals(true, attemptMap["passedOverall"])
        assertEquals(1, (attemptMap["subjectBreakdown"] as List<*>).size)
        assertEquals(1, (attemptMap["topicBreakdown"] as List<*>).size)
        assertEquals(1, (attemptMap["questionSnapshots"] as List<*>).size)

        val localAttempt = attemptDoc.toRoomEntity(ownerUid = uid, existingLocalId = 9L)
        assertEquals(9L, localAttempt.id)
        assertEquals(uid, localAttempt.ownerUid)
        assertFalse(localAttempt.isDeleted)
        assertFalse(localAttempt.localDirty)
    }

    @Test
    fun `outbox payload codec round-trips question, replace, attempt, and settings`() {
        val q = QuestionEntity(
            ownerUid = uid,
            contentHash = "a".repeat(64),
            questionText = "Sample?",
            optionA = "1",
            optionB = "2",
            optionC = "3",
            optionD = "4",
            correctOption = "C",
            explanation = "Exp",
            university = UniversityCode.CU.name,
            unit = "A Unit",
            subject = "Math",
            topic = "Algebra",
            examCycle = "2025-26",
            originalNumber = null,
            questionType = "MCQ",
            origin = QuestionOrigin.USER_CREATED.name,
            verificationStatus = VerificationStatus.VERIFIED.name,
            reviewStatus = ReviewStatus.APPROVED.name,
            sourceName = "Manual",
            isBookmarked = true
        )
        val decodedQ = OutboxPayloadCodec.decodeQuestion(OutboxPayloadCodec.encodeQuestion(q), uid)
        assertEquals(q.ownerUid, decodedQ.ownerUid)
        assertEquals(q.contentHash, decodedQ.contentHash)
        assertNull(decodedQ.originalNumber)
        assertTrue(decodedQ.isBookmarked)

        val (oldHash, replacedQ) = OutboxPayloadCodec.decodeReplaceHash(
            OutboxPayloadCodec.encodeReplaceHash("b".repeat(64), q.copy(originalNumber = 8)),
            uid
        )
        assertEquals("b".repeat(64), oldHash)
        assertEquals(8, replacedQ.originalNumber)

        val (mode, syncIcon, backupAt) = OutboxPayloadCodec.decodeSettings(
            OutboxPayloadCodec.encodeSettings(AppThemeMode.DARK_BABY_PINK, false, 999L)
        )
        assertEquals(AppThemeMode.DARK_BABY_PINK, mode)
        assertFalse(syncIcon)
        assertEquals(999L, backupAt)
    }
}
