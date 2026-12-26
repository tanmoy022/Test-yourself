package com.example.data.ai

import android.graphics.Bitmap
import com.example.data.model.GeneratedMcqDraft
import com.example.data.model.QuestionType
import com.example.data.model.ValidationChecklist
import com.example.data.model.VerificationStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * OpenRouter-ready optional AI provider implementation.
 *
 * Security design:
 * - Zero API keys are embedded in this class, BuildConfig, APK, or GitHub repository.
 * - By default [config] has an empty API key and model ID, so [isConfigured] is `false`.
 * - If invoked while unconfigured, fails gracefully with [AiNotConfiguredException] without
 *   blocking OCR, Question Bank, shared database sync, or mock exams.
 * - Once a runtime [OpenRouterConfig] (API key + model ID) is supplied in a future release
 *   (e.g., via user-entered BYOK or your own proxy), this client handles standard
 *   OpenRouter `/chat/completions` JSON calls out of the box.
 */
class OpenRouterAiProvider(
    private val configProvider: () -> OpenRouterConfig = { OpenRouterConfig() },
    private val httpClient: OkHttpClient = defaultHttpClient()
) : AiProvider {

    override val providerType: AiProviderType = AiProviderType.OPENROUTER
    override val providerName: String = "OpenRouter API"

    override val isConfigured: Boolean
        get() = configProvider().isConfigured

    override val statusSummary: String
        get() = if (isConfigured) {
            "OpenRouter configured for model ${configProvider().modelId}."
        } else {
            "Ready for future OpenRouter API integration. No API key is embedded in this APK."
        }

    private fun requireConfig(): OpenRouterConfig {
        val cfg = configProvider()
        if (!cfg.isConfigured) {
            throw AiNotConfiguredException(
                "OpenRouter API is not configured yet. No API key is embedded in this app. " +
                    "Use offline ML Kit OCR, manual question entry, or switch AI provider in Settings."
            )
        }
        return cfg
    }

    override suspend fun analyzeScannedPage(bitmap: Bitmap, mlKitRawText: String): VisionScanResult {
        requireConfig()
        // Future enhancement: attach base64-encoded bitmap image URL part for vision-capable OpenRouter models.
        throw AiNotConfiguredException(
            "OpenRouter vision analysis is not enabled yet. On-device ML Kit OCR output has been preserved."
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
        val cfg = requireConfig()
        val count = targetCount.coerceIn(1, 10)
        val systemPrompt =
            "You are a rigorous University Admission MCQ Creator for $universityLabel ($unitLabel). " +
                "Never fabricate past-year questions or treat handwritten marks as proof of correctness. " +
                "Return strict JSON: {\"questions\":[{\"questionText\",\"optionA\",\"optionB\",\"optionC\",\"optionD\",\"correctOption\",\"explanation\",\"subject\",\"topic\",\"questionType\",\"sourceExcerpt\",\"handwrittenWarning\",\"verificationStatus\",\"verificationNote\"}]}."
        val userPrompt = buildString {
            appendLine("Generate $count MCQs strictly grounded in this source content.")
            appendLine("Preferred subject: ${preferredSubject.ifBlank { "Auto-detect" }}")
            if (handwrittenWarnings.isNotEmpty()) {
                appendLine("Handwritten marks flagged (do NOT treat as truth): ${handwrittenWarnings.joinToString("; ")}")
            }
            appendLine()
            appendLine(sourceContent)
        }

        val contentJson = executeChatCompletion(cfg, systemPrompt, userPrompt)
        val root = JSONObject(extractJsonObject(contentJson))
        val arr = root.optJSONArray("questions") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val status = VerificationStatus.fromName(obj.optString("verificationStatus"))
                add(
                    GeneratedMcqDraft(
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
                        validationChecks = ValidationChecklist(
                            isReadable = true,
                            meaningPreserved = true,
                            answerSupportedBySource = status == VerificationStatus.VERIFIED,
                            optionsRelevant = true,
                            singleCorrectOption = true,
                            threeIncorrectDistractors = true,
                            explanationAccurate = status == VerificationStatus.VERIFIED,
                            sourceReliable = false
                        ),
                        verificationStatus = if (status == VerificationStatus.VERIFIED) {
                            VerificationStatus.NEEDS_MANUAL_REVIEW
                        } else status,
                        verificationNote = obj.optString("verificationNote").trim()
                            .ifBlank { "Generated via OpenRouter — review manually before approving." }
                    )
                )
            }
        }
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
        val cfg = requireConfig()
        val systemPrompt =
            "You are an independent MCQ auditor. Return strict JSON: " +
                "{\"verificationStatus\",\"explanation\",\"verificationNote\"}."
        val userPrompt = """
            Question: $questionText
            A) $optionA
            B) $optionB
            C) $optionC
            D) $optionD
            Claimed Correct Option: $claimedCorrect
            Source Excerpt: ${sourceExcerpt.ifBlank { "None provided" }}
        """.trimIndent()

        val contentJson = executeChatCompletion(cfg, systemPrompt, userPrompt)
        val obj = JSONObject(extractJsonObject(contentJson))
        val status = VerificationStatus.fromName(obj.optString("verificationStatus"))
        return VerificationResult(
            status = status,
            explanation = obj.optString("explanation").trim(),
            verificationNote = obj.optString("verificationNote").trim(),
            checklist = ValidationChecklist(
                isReadable = true,
                meaningPreserved = true,
                answerSupportedBySource = status == VerificationStatus.VERIFIED,
                optionsRelevant = true,
                singleCorrectOption = true,
                threeIncorrectDistractors = true,
                explanationAccurate = status == VerificationStatus.VERIFIED,
                sourceReliable = false
            )
        )
    }

    private suspend fun executeChatCompletion(
        cfg: OpenRouterConfig,
        systemPrompt: String,
        userPrompt: String
    ): String = withContext(Dispatchers.IO) {
        val bodyJson = JSONObject().apply {
            put("model", cfg.modelId)
            put("temperature", 0.2)
            put(
                "messages",
                JSONArray()
                    .put(JSONObject().put("role", "system").put("content", systemPrompt))
                    .put(JSONObject().put("role", "user").put("content", userPrompt))
            )
        }
        val request = Request.Builder()
            .url(cfg.endpointUrl)
            .addHeader("Authorization", "Bearer ${cfg.apiKey}")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("OpenRouter request failed (HTTP ${response.code}).")
            }
            val parsed = JSONObject(rawBody)
            parsed.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: throw IllegalStateException("OpenRouter returned an empty response.")
        }
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
