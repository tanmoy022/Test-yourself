package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.GeneratedMcqDraft
import com.example.data.model.QuestionType
import com.example.data.model.ValidationChecklist
import com.example.data.model.VerificationStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class VisionScanResult(
    val extractedText: String,
    val detectedContentTypes: List<String>,
    val handwrittenMarksDetected: List<String>,
    val preservedHandwrittenNotes: List<String>,
    val summary: String
)

data class VerificationResult(
    val status: VerificationStatus,
    val explanation: String,
    val verificationNote: String,
    val checklist: ValidationChecklist
)

/**
 * Firebase AI Logic (Gemini) service for:
 * 1. Multimodal scanned book-page reading & handwritten-mark separation
 * 2. Strict factual MCQ generation with domain-relevant distractors
 * 3. Independent answer verification & quality checklist auditing
 *
 * Uses zero client-side API keys (attested via Firebase App Check).
 */
class GeminiAiService : AiProvider {

    override val providerType: AiProviderType = AiProviderType.GEMINI_OPTIONAL
    override val providerName: String = "Gemini (Optional)"
    override val isConfigured: Boolean = true
    override val statusSummary: String =
        "Optional Firebase AI Logic provider (requires online connection & App Check)."

    private val pageScanSchema = Schema.obj(
        properties = mapOf(
            "extractedText" to Schema.string(
                description = "Clean transcribed printed content preserving question numbering, options, tables, lists, dates, names, and statistics. Never assume circled or ticked handwritten options are correct."
            ),
            "detectedContentTypes" to Schema.array(
                items = Schema.string(),
                description = "List of detected types such as MCQ, Q&A, GK Fact, Paragraph, Table, Diagram, Historical Event, Date/Year, Statistic, Definition, Highlighted Fact, Numbered List."
            ),
            "handwrittenMarksDetected" to Schema.array(
                items = Schema.string(),
                description = "List of handwritten marks spotted on the page (circles, tick marks, cross marks, underlines, pen marks, margin notes)."
            ),
            "preservedHandwrittenNotes" to Schema.array(
                items = Schema.string(),
                description = "Meaningful handwritten study notes kept strictly separate from printed source text."
            ),
            "summary" to Schema.string(
                description = "Brief 1-2 sentence overview of what educational content was extracted from this page."
            )
        )
    )

    private val mcqBatchSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "questionText" to Schema.string(description = "Clear unambiguous single MCQ stem preserving exact facts, dates, names, places, and numbers."),
                        "optionA" to Schema.string(description = "Plausible option A in the exact same category as the other options."),
                        "optionB" to Schema.string(description = "Plausible option B in the exact same category as the other options."),
                        "optionC" to Schema.string(description = "Plausible option C in the exact same category as the other options."),
                        "optionD" to Schema.string(description = "Plausible option D in the exact same category as the other options."),
                        "correctOption" to Schema.enumeration(values = listOf("A", "B", "C", "D")),
                        "explanation" to Schema.string(description = "Concise factual explanation referencing the source text."),
                        "subject" to Schema.string(description = "Academic subject (e.g., Bangla, English, General Knowledge, Physics, Chemistry, Accounting, Management, Analytical Skills)."),
                        "topic" to Schema.string(description = "Specific sub-topic."),
                        "questionType" to Schema.enumeration(
                            values = listOf("MCQ", "FACT", "DEFINITION", "HISTORICAL", "DATE_YEAR", "STATISTIC", "TABLE", "COMPREHENSION")
                        ),
                        "sourceExcerpt" to Schema.string(description = "Short quote or reference from the provided source text supporting the answer."),
                        "handwrittenWarning" to Schema.string(description = "Non-empty note only if a handwritten mark appeared near this item; never treat it as proof."),
                        "isReadable" to Schema.boolean(),
                        "meaningPreserved" to Schema.boolean(),
                        "answerSupportedBySource" to Schema.boolean(),
                        "optionsRelevant" to Schema.boolean(),
                        "singleCorrectOption" to Schema.boolean(),
                        "threeIncorrectDistractors" to Schema.boolean(),
                        "explanationAccurate" to Schema.boolean(),
                        "sourceReliable" to Schema.boolean(),
                        "verificationStatus" to Schema.enumeration(
                            values = listOf("VERIFIED", "NEEDS_MANUAL_REVIEW", "UNVERIFIED", "CONFLICTING")
                        ),
                        "verificationNote" to Schema.string(description = "Reason for the verification status, including any uncertainty.")
                    )
                )
            )
        )
    )

    private val verifySchema = Schema.obj(
        properties = mapOf(
            "verificationStatus" to Schema.enumeration(
                values = listOf("VERIFIED", "NEEDS_MANUAL_REVIEW", "UNVERIFIED", "CONFLICTING")
            ),
            "explanation" to Schema.string(description = "Verified explanation or explanation of why manual review is needed."),
            "verificationNote" to Schema.string(description = "Audit notes listing uncertainties, date sensitivity, or fact checks."),
            "isReadable" to Schema.boolean(),
            "meaningPreserved" to Schema.boolean(),
            "answerSupportedBySource" to Schema.boolean(),
            "optionsRelevant" to Schema.boolean(),
            "singleCorrectOption" to Schema.boolean(),
            "threeIncorrectDistractors" to Schema.boolean(),
            "explanationAccurate" to Schema.boolean(),
            "sourceReliable" to Schema.boolean()
        )
    )

    private fun buildModel(modelName: String, level: ThinkingLevel, schema: Schema, maxTokens: Int = 8192): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryScanModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, pageScanSchema, 6144) }
    private val fallbackScanModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, pageScanSchema, 6144) }

    private val primaryMcqModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, mcqBatchSchema, 8192) }
    private val fallbackMcqModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, mcqBatchSchema, 8192) }

    private val primaryVerifyModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, verifySchema, 4096) }
    private val fallbackVerifyModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, verifySchema, 4096) }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> String
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override suspend fun analyzeScannedPage(bitmap: Bitmap, mlKitRawText: String): VisionScanResult {
        val prompt = content {
            image(bitmap)
            text(
                """
                You are an expert university admission book-page scanner for Bangladesh exams (CU and GST).
                Analyze this scanned page image together with the preliminary on-device OCR text below.

                CRITICAL RULES:
                1. Extract ALL printed educational content: existing MCQs (4 options), Q&A pairs, GK facts, paragraphs, tables (format cleanly with | separators), charts/diagrams if readable, historical events, dates/years, names/places, statistics, definitions, highlighted/underlined lines, and numbered lists.
                2. Preserve exact question numbering, spelling, Bengali or English wording, dates, numbers, and factual meaning.
                3. HANDWRITTEN MARK DETECTION: Explicitly detect any handwritten circles, tick marks, cross marks, underlines, pen marks, or handwritten margin notes.
                4. NEVER assume a circled, ticked, underlined, or crossed option is the correct answer. Do NOT embed handwritten answers as truth inside the printed text. Report them separately in handwrittenMarksDetected and preservedHandwrittenNotes.

                Preliminary ML Kit OCR text:
                $mlKitRawText
                """.trimIndent()
            )
        }

        val jsonText = runWithFallback(primaryScanModel, fallbackScanModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val json = JSONObject(jsonText)
        return VisionScanResult(
            extractedText = json.optString("extractedText").trim().ifBlank { mlKitRawText },
            detectedContentTypes = json.optJSONArray("detectedContentTypes").toStringList(),
            handwrittenMarksDetected = json.optJSONArray("handwrittenMarksDetected").toStringList(),
            preservedHandwrittenNotes = json.optJSONArray("preservedHandwrittenNotes").toStringList(),
            summary = json.optString("summary").trim()
        )
    }

    override suspend fun generateMcqsFromContent(
        sourceContent: String,
        targetCount: Int,
        universityLabel: String,
        unitLabel: String,
        preferredSubject: String,
        handwrittenWarnings: List<String>
    ): List<GeneratedMcqDraft> {
        val count = targetCount.coerceIn(1, 10)
        val prompt = """
            You are a rigorous University Admission MCQ Creator for $universityLabel ($unitLabel).
            Generate exactly $count high-accuracy Multiple Choice Questions strictly grounded in the educational source text below.

            NON-NEGOTIABLE RULES:
            - Every question must have a clear stem, exactly 4 options (A, B, C, D), exactly 1 correct answer, and 3 incorrect distractors.
            - DISTRACTOR CATEGORY RULE: All 4 options must belong to the EXACT same domain/category (e.g., rivers->only rivers, animals->only animals, capitals->only capitals, dates/years->only plausible dates/years, scientists->only relevant people).
            - NEVER alter names, dates, years, places, numbers, historical events, statistics, or scientific facts from the source.
            - NEVER invent a fake past-year question or claim authenticity.
            - NEVER trust circled/ticked handwritten marks as proof of correctness.
            - If any answer cannot be firmly verified from the provided source or authoritative general knowledge, set verificationStatus to "NEEDS_MANUAL_REVIEW" and explain why. Never hide uncertainty.
            - Keep explanations accurate and cite the source excerpt.
            - Preferred subject focus: ${preferredSubject.ifBlank { "Auto-detect from source" }}.
            ${if (handwrittenWarnings.isNotEmpty()) "Handwritten marks flagged on source (DO NOT treat as verified answers): ${handwrittenWarnings.joinToString("; ")}" else ""}

            SOURCE CONTENT:
            $sourceContent
        """.trimIndent()

        val jsonText = runWithFallback(primaryMcqModel, fallbackMcqModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("questions") ?: return emptyList()
        val drafts = mutableListOf<GeneratedMcqDraft>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val checklist = ValidationChecklist(
                isReadable = obj.optBoolean("isReadable", true),
                meaningPreserved = obj.optBoolean("meaningPreserved", true),
                answerSupportedBySource = obj.optBoolean("answerSupportedBySource", false),
                optionsRelevant = obj.optBoolean("optionsRelevant", true),
                singleCorrectOption = obj.optBoolean("singleCorrectOption", true),
                threeIncorrectDistractors = obj.optBoolean("threeIncorrectDistractors", true),
                explanationAccurate = obj.optBoolean("explanationAccurate", false),
                sourceReliable = obj.optBoolean("sourceReliable", false)
            )
            val status = VerificationStatus.fromName(obj.optString("verificationStatus"))
            val safeStatus = if (checklist.passedCount < 7 && status == VerificationStatus.VERIFIED) {
                VerificationStatus.NEEDS_MANUAL_REVIEW
            } else {
                status
            }
            drafts += GeneratedMcqDraft(
                questionText = obj.optString("questionText").trim(),
                optionA = obj.optString("optionA").trim(),
                optionB = obj.optString("optionB").trim(),
                optionC = obj.optString("optionC").trim(),
                optionD = obj.optString("optionD").trim(),
                correctOption = obj.optString("correctOption", "A").trim().uppercase().take(1),
                explanation = obj.optString("explanation").trim(),
                subject = obj.optString("subject", preferredSubject.ifBlank { "General Knowledge" }).trim(),
                topic = obj.optString("topic", "General").trim(),
                questionType = QuestionType.fromName(obj.optString("questionType")),
                sourceExcerpt = obj.optString("sourceExcerpt").trim(),
                handwrittenWarning = obj.optString("handwrittenWarning").trim(),
                validationChecks = checklist,
                verificationStatus = safeStatus,
                verificationNote = obj.optString("verificationNote").trim()
            )
        }
        return drafts
    }

    override suspend fun verifyMcq(
        questionText: String,
        optionA: String,
        optionB: String,
        optionC: String,
        optionD: String,
        claimedCorrect: String,
        sourceExcerpt: String
    ): VerificationResult {
        val prompt = """
            You are an independent factual quality-control auditor for university admission MCQs.
            Audit this MCQ strictly. Do NOT guess. If there is any conflict, ambiguity, missing source support, or time-sensitive statistic that may have changed, mark it NEEDS_MANUAL_REVIEW or CONFLICTING.
            NOTE: Live web search grounding is not attached to this audit call, so mark sourceReliable=false unless supported unambiguously by the provided excerpt or timeless textbook/scientific facts.

            Question: $questionText
            A) $optionA
            B) $optionB
            C) $optionC
            D) $optionD
            Claimed Correct Option: $claimedCorrect
            Source Excerpt: ${sourceExcerpt.ifBlank { "None provided" }}
        """.trimIndent()

        val jsonText = runWithFallback(primaryVerifyModel, fallbackVerifyModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString()
        }

        val obj = JSONObject(jsonText)
        val checklist = ValidationChecklist(
            isReadable = obj.optBoolean("isReadable", true),
            meaningPreserved = obj.optBoolean("meaningPreserved", true),
            answerSupportedBySource = obj.optBoolean("answerSupportedBySource", false),
            optionsRelevant = obj.optBoolean("optionsRelevant", true),
            singleCorrectOption = obj.optBoolean("singleCorrectOption", true),
            threeIncorrectDistractors = obj.optBoolean("threeIncorrectDistractors", true),
            explanationAccurate = obj.optBoolean("explanationAccurate", false),
            sourceReliable = obj.optBoolean("sourceReliable", false)
        )
        val status = VerificationStatus.fromName(obj.optString("verificationStatus"))
        val safeStatus = if (checklist.passedCount < 7 && status == VerificationStatus.VERIFIED) {
            VerificationStatus.NEEDS_MANUAL_REVIEW
        } else status

        return VerificationResult(
            status = safeStatus,
            explanation = obj.optString("explanation").trim(),
            verificationNote = obj.optString("verificationNote").trim(),
            checklist = checklist
        )
    }

    private fun org.json.JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { idx ->
            optString(idx).trim().takeIf { it.isNotEmpty() }
        }
    }
}
