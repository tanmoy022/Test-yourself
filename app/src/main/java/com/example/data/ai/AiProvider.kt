package com.example.data.ai

import android.graphics.Bitmap
import com.example.data.model.GeneratedMcqDraft

enum class AiProviderType(
    val storageKey: String,
    val displayName: String,
    val subtitle: String
) {
    NONE(
        storageKey = "none",
        displayName = "Off (Local Only)",
        subtitle = "No AI calls. ML Kit OCR, Question Bank, shared sync & mock tests work fully."
    ),
    OPENROUTER(
        storageKey = "openrouter",
        displayName = "OpenRouter (Future Ready)",
        subtitle = "Ready for OpenRouter API integration. No API key is embedded in this APK."
    ),
    GEMINI_OPTIONAL(
        storageKey = "gemini_optional",
        displayName = "Gemini (Optional)",
        subtitle = "Optional Firebase AI Logic provider. Never required for core app features."
    );

    companion object {
        fun fromStorageKey(key: String?): AiProviderType =
            entries.firstOrNull { it.storageKey == key } ?: NONE
    }
}

class AiNotConfiguredException(message: String) : IllegalStateException(message)

/**
 * Runtime-only configuration holder for future OpenRouter API integration.
 * Defaults remain strictly empty so zero API keys are ever embedded in the APK or repository.
 */
data class OpenRouterConfig(
    val endpointUrl: String = DEFAULT_OPENROUTER_ENDPOINT,
    val modelId: String = "",
    val apiKey: String = ""
) {
    val isConfigured: Boolean
        get() = endpointUrl.startsWith("https://") && modelId.isNotBlank() && apiKey.isNotBlank()

    companion object {
        const val DEFAULT_OPENROUTER_ENDPOINT = "https://openrouter.ai/api/v1/chat/completions"
    }
}

/**
 * Provider-agnostic interface so AI features remain strictly optional and ready for
 * OpenRouter or any other backend without coupling the app to a mandatory provider.
 */
interface AiProvider {
    val providerType: AiProviderType
    val providerName: String
    val isConfigured: Boolean
    val statusSummary: String

    suspend fun analyzeScannedPage(bitmap: Bitmap, mlKitRawText: String): VisionScanResult

    suspend fun generateMcqsFromContent(
        sourceContent: String,
        targetCount: Int,
        universityLabel: String,
        unitLabel: String,
        preferredSubject: String,
        handwrittenWarnings: List<String>
    ): List<GeneratedMcqDraft>

    suspend fun verifyMcq(
        questionText: String,
        optionA: String,
        optionB: String,
        optionC: String,
        optionD: String,
        claimedCorrect: String,
        sourceExcerpt: String
    ): VerificationResult
}

/**
 * Default no-op provider when AI is turned off. Guarantees zero unexpected network calls
 * while keeping ML Kit OCR, manual question entry, shared sync, and mock tests 100% functional.
 */
class DisabledAiProvider : AiProvider {
    override val providerType: AiProviderType = AiProviderType.NONE
    override val providerName: String = "AI Disabled (Local Only)"
    override val isConfigured: Boolean = false
    override val statusSummary: String =
        "AI is turned off. Use offline ML Kit OCR, manual entry, and the shared Question Bank anytime."

    private fun disabledError(): Nothing =
        throw AiNotConfiguredException(
            "AI features are optional and currently turned off. Enable a provider in Settings or add questions manually."
        )

    override suspend fun analyzeScannedPage(bitmap: Bitmap, mlKitRawText: String): VisionScanResult = disabledError()

    override suspend fun generateMcqsFromContent(
        sourceContent: String,
        targetCount: Int,
        universityLabel: String,
        unitLabel: String,
        preferredSubject: String,
        handwrittenWarnings: List<String>
    ): List<GeneratedMcqDraft> = disabledError()

    override suspend fun verifyMcq(
        questionText: String,
        optionA: String,
        optionB: String,
        optionC: String,
        optionD: String,
        claimedCorrect: String,
        sourceExcerpt: String
    ): VerificationResult = disabledError()
}
