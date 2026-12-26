package com.example

import android.graphics.Bitmap
import com.example.core.BackupManager
import com.example.data.ai.AiNotConfiguredException
import com.example.data.ai.DisabledAiProvider
import com.example.data.ai.OpenRouterAiProvider
import com.example.data.ai.OpenRouterConfig
import com.example.data.local.LOCAL_OWNER_UID
import com.example.data.model.QuestionOrigin
import com.example.data.model.ReviewStatus
import com.example.data.model.UniversityCode
import com.example.data.model.VerificationStatus
import com.example.data.remote.SharedQuestionDoc
import kotlinx.coroutines.runBlocking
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

    @Test
    fun `shared question doc preserves provenance, source URL, admission year, and original wording`() {
        val hash = BackupManager.buildContentHash(
            "What is the capital of Bangladesh?",
            "Dhaka",
            "Chattogram",
            "Khulna",
            "Sylhet"
        )
        val doc = SharedQuestionDoc(
            id = hash,
            contentHash = hash,
            questionText = "What is the capital of Bangladesh?",
            optionA = "Dhaka",
            optionB = "Chattogram",
            optionC = "Khulna",
            optionD = "Sylhet",
            correctOption = "A",
            explanation = "Official booklet answer key.",
            university = "CU",
            unit = "B Unit",
            subject = "General Knowledge",
            topic = "Bangladesh",
            examCycle = "2024-25",
            admissionYear = "2024",
            originalNumber = 15,
            questionType = "MCQ",
            origin = QuestionOrigin.AUTHENTIC_PAST.name,
            verificationStatus = VerificationStatus.VERIFIED.name,
            reviewStatus = ReviewStatus.APPROVED.name,
            sourceName = "CU Official Booklet",
            sourceUrl = "https://admission.cu.ac.bd",
            sourceYear = "2024",
            verificationNote = "Verified from official PDF."
        )

        assertTrue(doc.isCompleteMcq())
        val entity = doc.toRoomEntity(
            ownerUid = LOCAL_OWNER_UID,
            preserveBookmarked = true,
            preserveHandwrittenNote = "Remember this for B unit"
        )

        assertEquals(LOCAL_OWNER_UID, entity.ownerUid)
        assertEquals(hash, entity.contentHash)
        assertEquals("What is the capital of Bangladesh?", entity.questionText)
        assertEquals(UniversityCode.CU.name, entity.university)
        assertEquals("B Unit", entity.unit)
        assertEquals("General Knowledge", entity.subject)
        assertEquals("2024-25", entity.examCycle)
        assertEquals("2024", entity.sourceYear)
        assertEquals("https://admission.cu.ac.bd", entity.sourceUrl)
        assertEquals("CU Official Booklet", entity.sourceName)
        assertEquals(15, entity.originalNumber)
        assertEquals(QuestionOrigin.AUTHENTIC_PAST.name, entity.origin)
        assertEquals(VerificationStatus.VERIFIED.name, entity.verificationStatus)
        assertEquals(ReviewStatus.APPROVED.name, entity.reviewStatus)
        assertTrue(entity.isBookmarked)
        assertEquals("Remember this for B unit", entity.handwrittenNote)
        assertFalse(entity.isDeleted)
        assertFalse(entity.localDirty)
    }

    @Test
    fun `unverified or unknown shared question never promotes to AUTHENTIC_PAST or VERIFIED`() {
        val doc = SharedQuestionDoc(
            questionText = "Sample unverified item?",
            optionA = "Opt 1",
            optionB = "Opt 2",
            optionC = "Opt 3",
            optionD = "Opt 4",
            correctOption = "B",
            admissionYear = "2023",
            origin = "UNKNOWN_ORIGIN",
            verificationStatus = "UNKNOWN_STATUS",
            reviewStatus = ""
        )

        val entity = doc.toRoomEntity(ownerUid = LOCAL_OWNER_UID)
        assertEquals(QuestionOrigin.USER_CREATED.name, entity.origin)
        assertEquals(VerificationStatus.NEEDS_MANUAL_REVIEW.name, entity.verificationStatus)
        assertEquals(ReviewStatus.PENDING.name, entity.reviewStatus)
        assertEquals("2023", entity.examCycle)
        assertEquals("2023", entity.sourceYear)
        assertNull(entity.originalNumber)
    }

    @Test
    fun `incomplete shared question is rejected by isCompleteMcq`() {
        val incomplete = SharedQuestionDoc(
            questionText = "Missing options?",
            optionA = "Only A",
            correctOption = "A"
        )
        assertFalse(incomplete.isCompleteMcq())
    }

    @Test
    fun `OpenRouterAiProvider and DisabledAiProvider have no embedded keys and fail gracefully`() = runBlocking {
        val defaultConfig = OpenRouterConfig()
        assertFalse("Default OpenRouterConfig must have no embedded API key", defaultConfig.isConfigured)
        assertEquals("", defaultConfig.apiKey)
        assertEquals("", defaultConfig.modelId)

        val openRouter = OpenRouterAiProvider(configProvider = { defaultConfig })
        assertFalse(openRouter.isConfigured)
        val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)

        var orCaught = false
        try {
            openRouter.generateMcqsFromContent("Sample text", 1, "CU", "B Unit", "GK", emptyList())
        } catch (_: AiNotConfiguredException) {
            orCaught = true
        }
        assertTrue("Expected AiNotConfiguredException when OpenRouter has no key", orCaught)

        var orVisionCaught = false
        try {
            openRouter.analyzeScannedPage(bitmap, "raw ocr")
        } catch (_: AiNotConfiguredException) {
            orVisionCaught = true
        }
        assertTrue("Expected AiNotConfiguredException for unconfigured OpenRouter vision", orVisionCaught)

        val disabled = DisabledAiProvider()
        assertFalse(disabled.isConfigured)
        var disabledCaught = false
        try {
            disabled.verifyMcq("Q", "A", "B", "C", "D", "A", "")
        } catch (_: AiNotConfiguredException) {
            disabledCaught = true
        }
        assertTrue("Expected AiNotConfiguredException when AI is disabled", disabledCaught)
        bitmap.recycle()
    }
}
