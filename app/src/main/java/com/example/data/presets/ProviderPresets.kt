package com.example.data.presets

import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.Capability
import com.example.domain.model.CustomTemplate
import com.example.domain.model.ModelPricing
import com.example.domain.model.ProviderPreset
import com.example.domain.model.SlashCommand
import com.example.domain.model.StreamMode
import com.example.domain.model.Tier

data class CuratedModelMeta(
    val matchPrefix: String,
    val tier: Tier,
    val contextWindow: Int,
    val capabilities: List<Capability>,
    val pricing: ModelPricing? = null
)

data class CustomExample(
    val id: String,
    val name: String,
    val description: String,
    val template: CustomTemplate
)

object ProviderPresets {
    val ALL: List<ProviderPreset> = listOf(
        ProviderPreset(
            id = "openai",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer "),
            icon = "openai",
            colorHex = "#10a37f"
        ),
        ProviderPreset(
            id = "anthropic",
            name = "Anthropic",
            baseUrl = "https://api.anthropic.com/v1",
            apiFormat = ApiFormat.ANTHROPIC,
            auth = AuthConfig("x-api-key", ""),
            icon = "anthropic",
            colorHex = "#d97757"
        ),
        ProviderPreset(
            id = "gemini",
            name = "Google Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            apiFormat = ApiFormat.GEMINI,
            auth = AuthConfig("x-goog-api-key", ""),
            icon = "google",
            colorHex = "#4285f4"
        ),
        ProviderPreset(
            id = "openrouter",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer "),
            icon = "openrouter",
            colorHex = "#8b5cf6"
        ),
        ProviderPreset(
            id = "deepseek",
            name = "DeepSeek",
            baseUrl = "https://api.deepseek.com/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer "),
            icon = "deepseek",
            colorHex = "#4d6bfe"
        ),
        ProviderPreset(
            id = "groq",
            name = "Groq",
            baseUrl = "https://api.groq.com/openai/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer "),
            icon = "groq",
            colorHex = "#f55036"
        ),
        ProviderPreset(
            id = "mistral",
            name = "Mistral",
            baseUrl = "https://api.mistral.ai/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer "),
            icon = "mistral",
            colorHex = "#fa520f"
        ),
        ProviderPreset(
            id = "xai",
            name = "xAI",
            baseUrl = "https://api.x.ai/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer "),
            icon = "xai",
            colorHex = "#111827"
        ),
        ProviderPreset(
            id = "together",
            name = "Together AI",
            baseUrl = "https://api.together.xyz/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer "),
            icon = "together",
            colorHex = "#0f6fff"
        ),
        ProviderPreset(
            id = "pollinations",
            name = "Pollinations",
            baseUrl = "https://gen.pollinations.ai/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer "),
            icon = "pollinations",
            colorHex = "#e0a82e"
        ),
        ProviderPreset(
            id = "ollama",
            name = "Ollama (local)",
            baseUrl = "http://localhost:11434/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("", ""),
            icon = "ollama",
            colorHex = "#4b5563",
            local = true,
            notes = "Local loopback endpoint on device/LAN."
        )
    )

    val CUSTOM_EXAMPLES: List<CustomExample> = listOf(
        CustomExample(
            id = "openai-proxy",
            name = "OpenAI-shaped gateway",
            description = "A self-hosted gateway mirroring the OpenAI schema on a custom path.",
            template = CustomTemplate(
                endpoint = "/v1/chat/completions",
                headers = mapOf("Content-Type" to "application/json"),
                bodyTemplate = """
                    {
                      "model": {{model}},
                      "messages": {{messages}},
                      "temperature": {{temperature}},
                      "max_tokens": {{max_tokens}},
                      "stream": {{stream}}
                    }
                """.trimIndent(),
                textPath = "choices[0].message.content",
                deltaPath = "choices[0].delta.content",
                streamMode = StreamMode.SSE,
                modelsPath = "/v1/models"
            )
        ),
        CustomExample(
            id = "simple",
            name = "Simple JSON / NDJSON API",
            description = "POST /chat with reply at `reply` and streamed deltas at `token`.",
            template = CustomTemplate(
                endpoint = "/chat",
                headers = mapOf("Content-Type" to "application/json"),
                bodyTemplate = """
                    {
                      "model": {{model}},
                      "messages": {{messages}},
                      "temperature": {{temperature}},
                      "max_tokens": {{max_tokens}},
                      "stream": {{stream}}
                    }
                """.trimIndent(),
                textPath = "reply",
                deltaPath = "token",
                streamMode = StreamMode.NDJSON,
                modelsPath = "/models"
            )
        )
    )

    val CURATED_MODELS: List<CuratedModelMeta> = listOf(
        CuratedModelMeta("gpt-5", Tier.PAID, 400_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING), ModelPricing(1.25, 10.0)),
        CuratedModelMeta("gpt-4.1", Tier.PAID, 1_047_576, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS), ModelPricing(2.0, 8.0)),
        CuratedModelMeta("gpt-4o-mini", Tier.PAID, 128_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS), ModelPricing(0.15, 0.6)),
        CuratedModelMeta("gpt-4o", Tier.PAID, 128_000, listOf(Capability.TEXT, Capability.VISION, Capability.AUDIO, Capability.TOOLS), ModelPricing(2.5, 10.0)),
        CuratedModelMeta("o4-mini", Tier.PAID, 200_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING)),
        CuratedModelMeta("o3", Tier.PAID, 200_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING)),
        CuratedModelMeta("claude-opus-4", Tier.PAID, 200_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING), ModelPricing(15.0, 75.0)),
        CuratedModelMeta("claude-sonnet-4", Tier.PAID, 200_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING), ModelPricing(3.0, 15.0)),
        CuratedModelMeta("claude-3-7-sonnet", Tier.PAID, 200_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING), ModelPricing(3.0, 15.0)),
        CuratedModelMeta("claude-3-5-haiku", Tier.PAID, 200_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS), ModelPricing(0.8, 4.0)),
        CuratedModelMeta("gemini-2.5-pro", Tier.PAID, 1_048_576, listOf(Capability.TEXT, Capability.VISION, Capability.VIDEO, Capability.AUDIO, Capability.TOOLS, Capability.REASONING), ModelPricing(1.25, 10.0)),
        CuratedModelMeta("gemini-2.5-flash", Tier.PAID, 1_048_576, listOf(Capability.TEXT, Capability.VISION, Capability.VIDEO, Capability.AUDIO, Capability.TOOLS, Capability.REASONING), ModelPricing(0.3, 2.5)),
        CuratedModelMeta("gemini-2.0-flash", Tier.PAID, 1_048_576, listOf(Capability.TEXT, Capability.VISION, Capability.VIDEO, Capability.AUDIO, Capability.TOOLS), ModelPricing(0.1, 0.4)),
        CuratedModelMeta("deepseek-reasoner", Tier.PAID, 128_000, listOf(Capability.TEXT, Capability.REASONING), ModelPricing(0.55, 2.19)),
        CuratedModelMeta("deepseek-chat", Tier.PAID, 128_000, listOf(Capability.TEXT, Capability.TOOLS), ModelPricing(0.27, 1.1)),
        CuratedModelMeta("grok-4", Tier.PAID, 256_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING)),
        CuratedModelMeta("grok-3", Tier.PAID, 131_072, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS)),
        CuratedModelMeta("mistral-large", Tier.PAID, 131_072, listOf(Capability.TEXT, Capability.TOOLS), ModelPricing(2.0, 6.0)),
        CuratedModelMeta("codestral", Tier.PAID, 256_000, listOf(Capability.TEXT, Capability.TOOLS), ModelPricing(0.3, 0.9)),
        CuratedModelMeta("llama-3.3-70b", Tier.PAID, 131_072, listOf(Capability.TEXT, Capability.TOOLS)),
        CuratedModelMeta("qwen3", Tier.PAID, 131_072, listOf(Capability.TEXT, Capability.TOOLS, Capability.REASONING)),
        CuratedModelMeta("qwq", Tier.PAID, 131_072, listOf(Capability.TEXT, Capability.REASONING))
    )

    val SLASH_BUILTINS: List<SlashCommand> = listOf(
        SlashCommand("fix", "Find and fix the bug/error", "بررسی و رفع باگ یا خطا", "Analyze why this issue or error happens, identify the root cause, and fix it clearly:\n\n"),
        SlashCommand("review", "Code review with concrete suggestions", "بازبینی کد با پیشنهادهای مشخص", "Review this code for logic bugs, security issues, readability, and performance, and give concrete improvements:\n\n"),
        SlashCommand("explain", "Explain how the code works", "توضیح نحوه کار کد", "Explain step by step in clear language how this works:\n\n"),
        SlashCommand("refactor", "Refactor without behavior change", "بازآرایی بدون تغییر رفتار", "Refactor this code for clarity, modularity, and simplicity without changing external behavior:\n\n"),
        SlashCommand("tests", "Write unit & edge-case tests", "نوشتن تست برای کد", "Write thorough unit tests covering happy paths, edge cases, and failure modes for:\n\n"),
        SlashCommand("optimize", "Optimize performance", "بهینه‌سازی عملکرد", "Identify bottlenecks and propose a faster, cleaner implementation for:\n\n"),
        SlashCommand("docs", "Write documentation & comments", "نوشتن مستندات", "Write concise documentation and clear comments explaining the contracts of:\n\n")
    )

    fun presetById(id: String?): ProviderPreset? = ALL.firstOrNull { it.id == id }

    fun curatedFor(modelId: String): CuratedModelMeta? {
        val clean = modelId.lowercase().removePrefix("models/").substringAfterLast('/')
        return CURATED_MODELS.firstOrNull { clean.contains(it.matchPrefix) }
    }

    fun inferCapabilities(modelId: String): List<Capability> {
        val lower = modelId.lowercase()
        val caps = mutableListOf(Capability.TEXT)
        if (listOf("vision", "vl", "4o", "4.1", "gpt-5", "claude-3", "claude-sonnet-4", "claude-opus-4", "gemini", "grok-3", "grok-4", "pixtral").any { lower.contains(it) }) {
            caps.add(Capability.VISION)
        }
        if (listOf("reason", "r1", "o1", "o3", "o4", "qwq", "thinking", "gpt-5").any { lower.contains(it) }) {
            caps.add(Capability.REASONING)
        }
        if (listOf("gpt-4", "gpt-5", "claude", "gemini", "mistral", "llama-3.3", "qwen", "deepseek-chat").any { lower.contains(it) }) {
            caps.add(Capability.TOOLS)
        }
        if (lower.contains("gemini")) {
            caps.add(Capability.AUDIO)
            caps.add(Capability.VIDEO)
        }
        return caps.distinct()
    }

    fun prettyModelName(modelId: String): String {
        val stripped = modelId.removePrefix("models/")
        val tail = stripped.substringAfterLast('/')
        return tail.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
