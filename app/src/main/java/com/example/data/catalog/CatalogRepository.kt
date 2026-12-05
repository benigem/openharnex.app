package com.example.data.catalog

import com.example.data.presets.ProviderPresets
import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.Capability
import com.example.domain.model.CatalogModel
import com.example.domain.model.CatalogProvider
import com.example.domain.model.ModelPricing
import com.example.domain.model.Tier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extensible Provider & Model Catalog contract.
 *
 * V1 uses LocalBundledCatalogSource so the catalog works 100% offline with zero backend.
 * RemoteCatalogSource demonstrates how an optional public catalog endpoint can be synced
 * without ever embedding private API keys or admin credentials in the APK.
 */
interface ProviderCatalogSource {
    suspend fun loadCatalog(): Result<List<CatalogProvider>>
}

@Serializable
data class RemoteCatalogPayload(
    val version: Int = 1,
    val providers: List<RemoteCatalogProviderDto> = emptyList()
)

@Serializable
data class RemoteCatalogProviderDto(
    val id: String,
    val name: String,
    val description: String = "",
    val baseUrl: String,
    val apiFormat: String = "openai",
    val authHeader: String = "Authorization",
    val authPrefix: String = "Bearer ",
    val icon: String = "custom",
    val colorHex: String = "#8b7bff",
    val category: String = "General",
    val status: String = "operational",
    val enabled: Boolean = true,
    val models: List<RemoteCatalogModelDto> = emptyList()
)

@Serializable
data class RemoteCatalogModelDto(
    val id: String,
    val modelId: String,
    val displayName: String,
    val description: String = "",
    val category: String = "General",
    val contextWindow: Int? = null,
    val capabilities: List<String> = listOf("TEXT"),
    val tier: String = "UNKNOWN",
    val promptPerMillionUsd: Double? = null,
    val completionPerMillionUsd: Double? = null,
    val recommended: Boolean = false,
    val enabled: Boolean = true
)

class LocalBundledCatalogSource @Inject constructor() : ProviderCatalogSource {
    override suspend fun loadCatalog(): Result<List<CatalogProvider>> {
        val providers = listOf(
            CatalogProvider(
                id = "cat-openai",
                name = "OpenAI",
                description = "GPT-5, GPT-4.1, GPT-4o, and o-series reasoning models.",
                baseUrl = "https://api.openai.com/v1",
                apiFormat = ApiFormat.OPENAI,
                auth = AuthConfig("Authorization", "Bearer "),
                icon = "openai",
                colorHex = "#10a37f",
                category = "Frontier",
                models = listOf(
                    CatalogModel("cat-gpt5", "cat-openai", "gpt-5", "GPT-5", "Flagship reasoning & coding model.", "Flagship", 400_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING), Tier.PAID, ModelPricing(1.25, 10.0), recommended = true),
                    CatalogModel("cat-gpt41", "cat-openai", "gpt-4.1", "GPT-4.1", "High-precision 1M-context workhorse.", "Coding", 1_047_576, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS), Tier.PAID, ModelPricing(2.0, 8.0)),
                    CatalogModel("cat-gpt4omini", "cat-openai", "gpt-4o-mini", "GPT-4o Mini", "Fast, low-cost everyday assistant.", "Fast", 128_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS), Tier.PAID, ModelPricing(0.15, 0.6))
                )
            ),
            CatalogProvider(
                id = "cat-anthropic",
                name = "Anthropic",
                description = "Claude 4 Opus & Sonnet with extended thinking.",
                baseUrl = "https://api.anthropic.com/v1",
                apiFormat = ApiFormat.ANTHROPIC,
                auth = AuthConfig("x-api-key", ""),
                icon = "anthropic",
                colorHex = "#d97757",
                category = "Frontier",
                models = listOf(
                    CatalogModel("cat-sonnet4", "cat-anthropic", "claude-sonnet-4-20250514", "Claude Sonnet 4", "Balanced intelligence, coding & reasoning.", "Coding", 200_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS, Capability.REASONING), Tier.PAID, ModelPricing(3.0, 15.0), recommended = true),
                    CatalogModel("cat-haiku35", "cat-anthropic", "claude-3-5-haiku-latest", "Claude 3.5 Haiku", "Low-latency interactive responses.", "Fast", 200_000, listOf(Capability.TEXT, Capability.VISION, Capability.TOOLS), Tier.PAID, ModelPricing(0.8, 4.0))
                )
            ),
            CatalogProvider(
                id = "cat-gemini",
                name = "Google Gemini",
                description = "Multimodal 1M-context Gemini 2.5 Pro & Flash.",
                baseUrl = "https://generativelanguage.googleapis.com/v1beta",
                apiFormat = ApiFormat.GEMINI,
                auth = AuthConfig("x-goog-api-key", ""),
                icon = "google",
                colorHex = "#4285f4",
                category = "Multimodal",
                models = listOf(
                    CatalogModel("cat-gem25flash", "cat-gemini", "gemini-2.5-flash", "Gemini 2.5 Flash", "Fast multimodal reasoning with 1M context.", "Fast", 1_048_576, listOf(Capability.TEXT, Capability.VISION, Capability.VIDEO, Capability.AUDIO, Capability.TOOLS, Capability.REASONING), Tier.PAID, ModelPricing(0.3, 2.5), recommended = true),
                    CatalogModel("cat-gem25pro", "cat-gemini", "gemini-2.5-pro", "Gemini 2.5 Pro", "Deep complex reasoning across code & docs.", "Reasoning", 1_048_576, listOf(Capability.TEXT, Capability.VISION, Capability.VIDEO, Capability.AUDIO, Capability.TOOLS, Capability.REASONING), Tier.PAID, ModelPricing(1.25, 10.0))
                )
            ),
            CatalogProvider(
                id = "cat-openrouter",
                name = "OpenRouter",
                description = "Unified gateway to 200+ open & frontier models, including :free tiers.",
                baseUrl = "https://openrouter.ai/api/v1",
                apiFormat = ApiFormat.OPENAI,
                auth = AuthConfig("Authorization", "Bearer "),
                icon = "openrouter",
                colorHex = "#8b5cf6",
                category = "Aggregators",
                models = listOf(
                    CatalogModel("cat-or-deepseek-r1", "cat-openrouter", "deepseek/deepseek-r1:free", "DeepSeek R1 (Free)", "Free community reasoning endpoint.", "Reasoning", 128_000, listOf(Capability.TEXT, Capability.REASONING), Tier.FREE, ModelPricing(0.0, 0.0), recommended = true),
                    CatalogModel("cat-or-llama33", "cat-openrouter", "meta-llama/llama-3.3-70b-instruct:free", "Llama 3.3 70B (Free)", "Open-weights 70B general assistant.", "Open Weights", 131_072, listOf(Capability.TEXT, Capability.TOOLS), Tier.FREE, ModelPricing(0.0, 0.0))
                )
            ),
            CatalogProvider(
                id = "cat-deepseek",
                name = "DeepSeek",
                description = "Direct DeepSeek Chat & R1 Reasoner API.",
                baseUrl = "https://api.deepseek.com/v1",
                apiFormat = ApiFormat.OPENAI,
                auth = AuthConfig("Authorization", "Bearer "),
                icon = "deepseek",
                colorHex = "#4d6bfe",
                category = "Reasoning",
                models = listOf(
                    CatalogModel("cat-ds-chat", "cat-deepseek", "deepseek-chat", "DeepSeek V3 Chat", "Cost-effective coding and general chat.", "Coding", 128_000, listOf(Capability.TEXT, Capability.TOOLS), Tier.PAID, ModelPricing(0.27, 1.1)),
                    CatalogModel("cat-ds-r1", "cat-deepseek", "deepseek-reasoner", "DeepSeek R1", "Chain-of-thought reasoning specialist.", "Reasoning", 128_000, listOf(Capability.TEXT, Capability.REASONING), Tier.PAID, ModelPricing(0.55, 2.19), recommended = true)
                )
            ),
            CatalogProvider(
                id = "cat-groq",
                name = "Groq",
                description = "Ultra-low-latency LPU inference for Llama & Qwen.",
                baseUrl = "https://api.groq.com/openai/v1",
                apiFormat = ApiFormat.OPENAI,
                auth = AuthConfig("Authorization", "Bearer "),
                icon = "groq",
                colorHex = "#f55036",
                category = "High Speed",
                models = listOf(
                    CatalogModel("cat-groq-llama", "cat-groq", "llama-3.3-70b-versatile", "Llama 3.3 70B Versatile", "Sub-second token streaming.", "Fast", 131_072, listOf(Capability.TEXT, Capability.TOOLS), Tier.FREE, ModelPricing(0.0, 0.0), recommended = true)
                )
            )
        )
        return Result.success(providers)
    }
}

class RemoteCatalogSource @Inject constructor(
    private val httpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchFromUrl(catalogUrl: String): Result<List<CatalogProvider>> = withContext(Dispatchers.IO) {
        runCatching {
            require(catalogUrl.startsWith("https://", ignoreCase = true)) {
                "Catalog endpoint must use HTTPS."
            }
            val request = Request.Builder()
                .url(catalogUrl)
                .get()
                .addHeader("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("Catalog HTTP ${resp.code}")
                val raw = resp.body?.string().orEmpty()
                val dto = json.decodeFromString<RemoteCatalogPayload>(raw)
                dto.providers.filter { it.enabled }.map { p ->
                    val format = ApiFormat.entries.firstOrNull { it.wireName.equals(p.apiFormat, true) } ?: ApiFormat.OPENAI
                    CatalogProvider(
                        id = p.id,
                        name = p.name,
                        description = p.description,
                        baseUrl = p.baseUrl,
                        apiFormat = format,
                        auth = AuthConfig(p.authHeader, p.authPrefix),
                        icon = p.icon,
                        colorHex = p.colorHex,
                        category = p.category,
                        status = p.status,
                        enabled = p.enabled,
                        models = p.models.filter { it.enabled }.map { m ->
                            val pricing = if (m.promptPerMillionUsd != null && m.completionPerMillionUsd != null) {
                                ModelPricing(m.promptPerMillionUsd, m.completionPerMillionUsd)
                            } else null
                            CatalogModel(
                                id = m.id,
                                providerId = p.id,
                                modelId = m.modelId,
                                displayName = m.displayName,
                                description = m.description,
                                category = m.category,
                                contextWindow = m.contextWindow,
                                capabilities = m.capabilities.mapNotNull { cap ->
                                    Capability.entries.firstOrNull { it.name.equals(cap, true) }
                                }.ifEmpty { ProviderPresets.inferCapabilities(m.modelId) },
                                tier = Tier.entries.firstOrNull { it.name.equals(m.tier, true) } ?: Tier.UNKNOWN,
                                pricing = pricing,
                                recommended = m.recommended,
                                enabled = m.enabled
                            )
                        }
                    )
                }
            }
        }
    }
}

@Singleton
class CatalogRepository @Inject constructor(
    private val localSource: LocalBundledCatalogSource,
    private val remoteSource: RemoteCatalogSource
) {
    private val _catalog = MutableStateFlow<List<CatalogProvider>>(emptyList())
    val catalog: StateFlow<List<CatalogProvider>> = _catalog.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    suspend fun loadInitial() {
        localSource.loadCatalog().onSuccess { _catalog.value = it }
    }

    suspend fun syncRemoteCatalog(remoteUrl: String) {
        if (remoteUrl.isBlank()) {
            loadInitial()
            _syncMessage.value = "Using bundled offline catalog."
            return
        }
        remoteSource.fetchFromUrl(remoteUrl)
            .onSuccess { remote ->
                if (remote.isNotEmpty()) {
                    _catalog.value = remote
                    _syncMessage.value = "Synced ${remote.size} catalog providers."
                } else {
                    loadInitial()
                    _syncMessage.value = "Remote catalog was empty; showing local catalog."
                }
            }
            .onFailure { err ->
                if (_catalog.value.isEmpty()) loadInitial()
                _syncMessage.value = "Remote catalog unavailable (${err.message}); offline fallback active."
            }
    }
}
