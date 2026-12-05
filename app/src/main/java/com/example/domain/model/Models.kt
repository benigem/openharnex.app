package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ApiFormat(val wireName: String, val displayName: String) {
    OPENAI("openai", "OpenAI-compatible"),
    ANTHROPIC("anthropic", "Anthropic Messages"),
    GEMINI("gemini", "Google Gemini"),
    CUSTOM("custom", "Custom template")
}

@Serializable
enum class Capability(val label: String) {
    TEXT("Text"),
    VISION("Vision"),
    VIDEO("Video"),
    AUDIO("Audio"),
    TOOLS("Tools"),
    REASONING("Reasoning")
}

@Serializable
enum class Tier(val label: String) {
    FREE("Free"),
    PAID("Paid"),
    UNKNOWN("Unknown")
}

@Serializable
enum class ErrorKind {
    OK,
    AUTH,
    RATE_LIMIT,
    NETWORK,
    TIMEOUT,
    NOT_FOUND,
    SERVER,
    HTTP,
    INVALID_URL,
    UNKNOWN
}

@Serializable
enum class ThemeMode { DARK, LIGHT, SYSTEM }

@Serializable
enum class AccentMode { VIOLET, EMBER }

@Serializable
enum class AppLanguage(val code: String) { EN("en"), FA("fa") }

@Serializable
enum class EncryptionMode { DEVICE, PASSPHRASE }

@Serializable
enum class ReasoningEffort(val wireValue: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high")
}

@Serializable
enum class MessageRole(val wireValue: String) {
    SYSTEM("system"),
    USER("user"),
    ASSISTANT("assistant")
}

@Serializable
enum class MessageStatus {
    STREAMING,
    COMPLETED,
    ERROR,
    INTERRUPTED
}

@Serializable
enum class StreamMode { SSE, NDJSON, JSON }

@Serializable
data class AuthConfig(
    val header: String = "Authorization",
    val prefix: String = "Bearer "
)

@Serializable
data class CustomTemplate(
    val endpoint: String = "/chat/completions",
    val headers: Map<String, String> = mapOf("Content-Type" to "application/json"),
    val bodyTemplate: String = """
        {
          "model": {{model}},
          "messages": {{messages}},
          "temperature": {{temperature}},
          "max_tokens": {{max_tokens}},
          "stream": {{stream}}
        }
    """.trimIndent(),
    val textPath: String = "choices[0].message.content",
    val deltaPath: String = "choices[0].delta.content",
    val reasoningPath: String? = null,
    val streamMode: StreamMode = StreamMode.SSE,
    val modelsPath: String? = "/models"
)

data class Provider(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiFormat: ApiFormat,
    val auth: AuthConfig,
    val extraHeaders: Map<String, String> = emptyMap(),
    val timeoutMs: Long = 45_000L,
    val enabled: Boolean = true,
    val favorite: Boolean = false,
    val sortOrder: Int = 0,
    val icon: String? = null,
    val colorHex: String = "#8b7bff",
    val notes: String? = null,
    val presetId: String? = null,
    val modelsPath: String? = null,
    val chatPath: String? = null,
    val customTemplate: CustomTemplate? = null,
    val hasKey: Boolean = false,
    val keyCount: Int = 0,
    val activeKeyIndex: Int = 0,
    val temperatureOverride: Float? = null,
    val maxTokensOverride: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class ModelPricing(
    val promptPerMillionUsd: Double,
    val completionPerMillionUsd: Double
)

data class AIModel(
    val id: String,
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val icon: String? = null,
    val contextWindow: Int? = null,
    val capabilities: List<Capability> = listOf(Capability.TEXT),
    val tier: Tier = Tier.UNKNOWN,
    val tierOverride: Tier? = null,
    val pricing: ModelPricing? = null,
    val enabled: Boolean = true,
    val favorite: Boolean = false,
    val sortOrder: Int = 0,
    val source: String = "api", // "api" | "manual" | "preset" | "catalog"
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val effectiveTier: Tier
        get() = tierOverride ?: when {
            pricing != null && pricing.promptPerMillionUsd == 0.0 && pricing.completionPerMillionUsd == 0.0 -> Tier.FREE
            pricing != null && (pricing.promptPerMillionUsd > 0.0 || pricing.completionPerMillionUsd > 0.0) -> Tier.PAID
            modelId.endsWith(":free", ignoreCase = true) || modelId.endsWith("-free", ignoreCase = true) -> Tier.FREE
            else -> tier
        }
}

data class PingResult(
    val id: String,
    val providerId: String,
    val modelId: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val latencyMs: Long,
    val ok: Boolean,
    val httpStatus: Int? = null,
    val kind: ErrorKind = ErrorKind.OK,
    val message: String? = null
)

data class ProbeStep(
    val id: String,
    val label: String,
    val method: String = "GET",
    val url: String,
    val status: Int? = null,
    val ok: Boolean,
    val note: String? = null,
    val detail: String? = null,
    val models: List<String> = emptyList()
)

data class DetectionResult(
    val format: ApiFormat?,
    val steps: List<ProbeStep>,
    val baseUrl: String,
    val models: List<String>,
    val error: String? = null
)

@Serializable
data class ChatParams(
    val temperature: Float = 0.7f,
    val topP: Float = 1.0f,
    val maxTokens: Int = 4096,
    val reasoningEffort: ReasoningEffort? = null
)

data class Chat(
    val id: String,
    val title: String,
    val systemPrompt: String = "",
    val pinned: Boolean = false,
    val providerId: String? = null,
    val modelId: String? = null,
    val params: ChatParams = ChatParams(),
    val currentLeafId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class MessageStats(
    val latencyMs: Long? = null,
    val tokensIn: Int? = null,
    val tokensOut: Int? = null,
    val finishReason: String? = null
)

data class Message(
    val id: String,
    val chatId: String,
    val role: MessageRole,
    val content: String,
    val reasoning: String? = null,
    val parentId: String? = null,
    val status: MessageStatus = MessageStatus.COMPLETED,
    val providerId: String? = null,
    val modelId: String? = null,
    val modelDisplayName: String? = null,
    val errorKind: ErrorKind? = null,
    val errorMessage: String? = null,
    val stats: MessageStats? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ChatAttachment(
    val name: String,
    val mimeType: String,
    val base64Data: String? = null,
    val textContent: String? = null
)

data class ChatMessageInput(
    val role: MessageRole,
    val content: String,
    val attachments: List<ChatAttachment> = emptyList()
)

data class StreamUsage(
    val promptTokens: Int? = null,
    val completionTokens: Int? = null
)

data class StreamDelta(
    val text: String? = null,
    val reasoning: String? = null,
    val usage: StreamUsage? = null,
    val finishReason: String? = null,
    val error: String? = null,
    val errorKind: ErrorKind? = null
)

@Serializable
data class SystemPreset(
    val id: String,
    val name: String,
    val prompt: String
)

data class AppSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val accent: AccentMode = AccentMode.VIOLET,
    val language: AppLanguage = AppLanguage.EN,
    val showBackground: Boolean = true,
    val showReasoning: Boolean = true,
    val autoPingMinutes: Int = 0,
    val temperature: Float = 0.7f,
    val topP: Float = 1.0f,
    val maxTokens: Int = 4096,
    val encryptionMode: EncryptionMode = EncryptionMode.DEVICE,
    val defaultProviderId: String? = null,
    val defaultModelId: String? = null,
    val onboardingDone: Boolean = false,
    val systemPresets: List<SystemPreset> = defaultSystemPresets()
)

fun defaultSystemPresets(): List<SystemPreset> = listOf(
    SystemPreset(
        id = "preset-concise",
        name = "Concise Engineer",
        prompt = "Be direct, accurate, and concise. Prefer working code and concrete explanations over filler."
    ),
    SystemPreset(
        id = "preset-architect",
        name = "System Architect",
        prompt = "Analyze trade-offs, failure modes, security boundaries, and maintainability before proposing a design."
    ),
    SystemPreset(
        id = "preset-teacher",
        name = "Clear Tutor",
        prompt = "Explain concepts step by step from first principles using clear examples."
    )
)

data class LocalRouter(
    val id: String,
    val name: String,
    val providerIds: List<String>,
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

data class UsageRecord(
    val id: String,
    val chatId: String,
    val providerId: String,
    val modelId: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val estimatedCostUsd: Double?,
    val latencyMs: Long,
    val timestamp: Long = System.currentTimeMillis()
)

data class SlashCommand(
    val name: String,
    val descriptionEn: String,
    val descriptionFa: String,
    val template: String,
    val custom: Boolean = false
)

data class ProviderPreset(
    val id: String,
    val name: String,
    val baseUrl: String,
    val apiFormat: ApiFormat,
    val auth: AuthConfig,
    val icon: String,
    val colorHex: String,
    val extraHeaders: Map<String, String> = emptyMap(),
    val notes: String? = null,
    val local: Boolean = false
)

data class CatalogModel(
    val id: String,
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val description: String,
    val category: String,
    val contextWindow: Int?,
    val capabilities: List<Capability>,
    val tier: Tier,
    val pricing: ModelPricing? = null,
    val recommended: Boolean = false,
    val enabled: Boolean = true
)

data class CatalogProvider(
    val id: String,
    val name: String,
    val description: String,
    val baseUrl: String,
    val apiFormat: ApiFormat,
    val auth: AuthConfig,
    val icon: String,
    val colorHex: String,
    val category: String,
    val status: String = "operational",
    val enabled: Boolean = true,
    val models: List<CatalogModel>
)
