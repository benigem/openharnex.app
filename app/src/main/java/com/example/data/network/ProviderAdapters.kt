package com.example.data.network

import com.example.data.presets.ProviderPresets
import com.example.domain.model.AIModel
import com.example.domain.model.ApiFormat
import com.example.domain.model.ChatMessageInput
import com.example.domain.model.ChatParams
import com.example.domain.model.ErrorKind
import com.example.domain.model.MessageRole
import com.example.domain.model.ModelPricing
import com.example.domain.model.Provider
import com.example.domain.model.StreamDelta
import com.example.domain.model.StreamMode
import com.example.domain.model.Tier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class DiscoveredModel(
    val modelId: String,
    val displayName: String,
    val contextWindow: Int? = null,
    val pricing: ModelPricing? = null,
    val tier: Tier = Tier.UNKNOWN
)

data class ModelTestResult(
    val ok: Boolean,
    val latencyMs: Long,
    val httpStatus: Int? = null,
    val kind: ErrorKind,
    val message: String? = null
)

interface ProviderAdapter {
    val format: ApiFormat
    fun modelsUrl(provider: Provider): String
    fun chatUrl(provider: Provider, modelId: String): String
    fun buildHeaders(provider: Provider, apiKey: String): Map<String, String>
    fun buildChatBodyJson(provider: Provider, modelId: String, messages: List<ChatMessageInput>, params: ChatParams, stream: Boolean): String
    fun streamMode(provider: Provider): StreamMode
}

class OpenAiProviderAdapter : ProviderAdapter {
    override val format = ApiFormat.OPENAI

    override fun modelsUrl(provider: Provider): String =
        ProviderUrlValidator.joinUrl(provider.baseUrl, provider.modelsPath?.takeIf { it.isNotBlank() } ?: "/models")

    override fun chatUrl(provider: Provider, modelId: String): String {
        val path = provider.chatPath?.takeIf { it.isNotBlank() } ?: "/chat/completions"
        return ProviderUrlValidator.joinUrl(provider.baseUrl, path)
    }

    override fun buildHeaders(provider: Provider, apiKey: String): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        headers["Accept"] = "application/json"
        headers["Content-Type"] = "application/json"
        if (provider.auth.header.isNotBlank() && apiKey.isNotBlank()) {
            headers[provider.auth.header] = "${provider.auth.prefix}$apiKey"
        }
        provider.extraHeaders.forEach { (k, v) -> if (k.isNotBlank()) headers[k] = v }
        return headers
    }

    override fun buildChatBodyJson(
        provider: Provider,
        modelId: String,
        messages: List<ChatMessageInput>,
        params: ChatParams,
        stream: Boolean
    ): String {
        val body = buildJsonObject {
            put("model", modelId.removePrefix("models/"))
            put("stream", stream)
            put("temperature", (provider.temperatureOverride ?: params.temperature).toDouble())
            put("top_p", params.topP.toDouble())
            val maxTok = (provider.maxTokensOverride ?: params.maxTokens).coerceIn(1, 131_072)
            put("max_tokens", maxTok)
            if (stream) {
                put("stream_options", buildJsonObject { put("include_usage", true) })
            }
            params.reasoningEffort?.let { put("reasoning_effort", it.wireValue) }
            put("messages", buildJsonArray {
                for (msg in messages) {
                    val hasImages = msg.attachments.any { it.mimeType.startsWith("image/") && !it.base64Data.isNullOrBlank() }
                    val textExtra = msg.attachments.filter { !it.textContent.isNullOrBlank() }
                        .joinToString("\n\n") { "[File: ${it.name}]\n${it.textContent}" }
                    val fullText = listOfNotNull(msg.content.takeIf { it.isNotBlank() }, textExtra.takeIf { it.isNotBlank() })
                        .joinToString("\n\n")

                    add(buildJsonObject {
                        put("role", msg.role.wireValue)
                        if (!hasImages) {
                            put("content", fullText)
                        } else {
                            put("content", buildJsonArray {
                                if (fullText.isNotEmpty()) {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", fullText)
                                    })
                                }
                                msg.attachments.filter { it.mimeType.startsWith("image/") && !it.base64Data.isNullOrBlank() }
                                    .forEach { img ->
                                        add(buildJsonObject {
                                            put("type", "image_url")
                                            put("image_url", buildJsonObject {
                                                put("url", "data:${img.mimeType};base64,${img.base64Data}")
                                            })
                                        })
                                    }
                            })
                        }
                    })
                }
            })
        }
        return body.toString()
    }

    override fun streamMode(provider: Provider) = StreamMode.SSE
}

class AnthropicProviderAdapter : ProviderAdapter {
    override val format = ApiFormat.ANTHROPIC

    override fun modelsUrl(provider: Provider): String =
        ProviderUrlValidator.joinUrl(provider.baseUrl, provider.modelsPath?.takeIf { it.isNotBlank() } ?: "/models")

    override fun chatUrl(provider: Provider, modelId: String): String =
        ProviderUrlValidator.joinUrl(provider.baseUrl, provider.chatPath?.takeIf { it.isNotBlank() } ?: "/messages")

    override fun buildHeaders(provider: Provider, apiKey: String): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        headers["Accept"] = "application/json"
        headers["Content-Type"] = "application/json"
        headers["anthropic-version"] = "2023-06-01"
        if (provider.auth.header.isNotBlank() && apiKey.isNotBlank()) {
            headers[provider.auth.header] = "${provider.auth.prefix}$apiKey"
        }
        provider.extraHeaders.forEach { (k, v) -> if (k.isNotBlank()) headers[k] = v }
        return headers
    }

    override fun buildChatBodyJson(
        provider: Provider,
        modelId: String,
        messages: List<ChatMessageInput>,
        params: ChatParams,
        stream: Boolean
    ): String {
        val systemText = messages.filter { it.role == MessageRole.SYSTEM }
            .joinToString("\n\n") { it.content }
            .trim()
        val nonSystem = messages.filter { it.role != MessageRole.SYSTEM }

        val body = buildJsonObject {
            put("model", modelId.removePrefix("models/"))
            put("max_tokens", (provider.maxTokensOverride ?: params.maxTokens).coerceAtLeast(1))
            put("stream", stream)
            put("temperature", (provider.temperatureOverride ?: params.temperature).toDouble())
            if (params.topP < 1f) put("top_p", params.topP.toDouble())
            if (systemText.isNotEmpty()) put("system", systemText)
            put("messages", buildJsonArray {
                for (msg in nonSystem) {
                    val hasImages = msg.attachments.any { it.mimeType.startsWith("image/") && !it.base64Data.isNullOrBlank() }
                    val textExtra = msg.attachments.filter { !it.textContent.isNullOrBlank() }
                        .joinToString("\n\n") { "[File: ${it.name}]\n${it.textContent}" }
                    val fullText = listOfNotNull(msg.content.takeIf { it.isNotBlank() }, textExtra.takeIf { it.isNotBlank() })
                        .joinToString("\n\n")
                    add(buildJsonObject {
                        put("role", msg.role.wireValue)
                        if (!hasImages) {
                            put("content", fullText)
                        } else {
                            put("content", buildJsonArray {
                                if (fullText.isNotEmpty()) {
                                    add(buildJsonObject {
                                        put("type", "text")
                                        put("text", fullText)
                                    })
                                }
                                msg.attachments.filter { it.mimeType.startsWith("image/") && !it.base64Data.isNullOrBlank() }
                                    .forEach { img ->
                                        add(buildJsonObject {
                                            put("type", "image")
                                            put("source", buildJsonObject {
                                                put("type", "base64")
                                                put("media_type", img.mimeType)
                                                put("data", img.base64Data ?: "")
                                            })
                                        })
                                    }
                            })
                        }
                    })
                }
            })
        }
        return body.toString()
    }

    override fun streamMode(provider: Provider) = StreamMode.SSE
}

class GeminiProviderAdapter : ProviderAdapter {
    override val format = ApiFormat.GEMINI

    override fun modelsUrl(provider: Provider): String =
        ProviderUrlValidator.joinUrl(provider.baseUrl, provider.modelsPath?.takeIf { it.isNotBlank() } ?: "/models")

    override fun chatUrl(provider: Provider, modelId: String): String {
        val cleanModel = URLEncoder.encode(modelId.removePrefix("models/"), "UTF-8")
        val path = provider.chatPath?.takeIf { it.isNotBlank() }
            ?.replace("{{model}}", cleanModel)
            ?: "/models/$cleanModel:streamGenerateContent?alt=sse"
        return ProviderUrlValidator.joinUrl(provider.baseUrl, path)
    }

    override fun buildHeaders(provider: Provider, apiKey: String): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        headers["Accept"] = "application/json"
        headers["Content-Type"] = "application/json"
        if (provider.auth.header.isNotBlank() && apiKey.isNotBlank()) {
            headers[provider.auth.header] = "${provider.auth.prefix}$apiKey"
        }
        provider.extraHeaders.forEach { (k, v) -> if (k.isNotBlank()) headers[k] = v }
        return headers
    }

    override fun buildChatBodyJson(
        provider: Provider,
        modelId: String,
        messages: List<ChatMessageInput>,
        params: ChatParams,
        stream: Boolean
    ): String {
        val systemText = messages.filter { it.role == MessageRole.SYSTEM }
            .joinToString("\n\n") { it.content }
            .trim()
        val nonSystem = messages.filter { it.role != MessageRole.SYSTEM }

        val body = buildJsonObject {
            if (systemText.isNotEmpty()) {
                put("systemInstruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", systemText) })
                    })
                })
            }
            put("contents", buildJsonArray {
                for (msg in nonSystem) {
                    val textExtra = msg.attachments.filter { !it.textContent.isNullOrBlank() }
                        .joinToString("\n\n") { "[File: ${it.name}]\n${it.textContent}" }
                    val fullText = listOfNotNull(msg.content.takeIf { it.isNotBlank() }, textExtra.takeIf { it.isNotBlank() })
                        .joinToString("\n\n")
                    add(buildJsonObject {
                        put("role", if (msg.role == MessageRole.ASSISTANT) "model" else "user")
                        put("parts", buildJsonArray {
                            if (fullText.isNotEmpty()) {
                                add(buildJsonObject { put("text", fullText) })
                            }
                            msg.attachments.filter { it.mimeType.startsWith("image/") && !it.base64Data.isNullOrBlank() }
                                .forEach { img ->
                                    add(buildJsonObject {
                                        put("inlineData", buildJsonObject {
                                            put("mimeType", img.mimeType)
                                            put("data", img.base64Data ?: "")
                                        })
                                    })
                                }
                        })
                    })
                }
            })
            put("generationConfig", buildJsonObject {
                put("temperature", (provider.temperatureOverride ?: params.temperature).toDouble())
                put("topP", params.topP.toDouble())
                put("maxOutputTokens", (provider.maxTokensOverride ?: params.maxTokens).coerceAtLeast(1))
            })
        }
        return body.toString()
    }

    override fun streamMode(provider: Provider) = StreamMode.SSE
}

class CustomProviderAdapter : ProviderAdapter {
    override val format = ApiFormat.CUSTOM
    private val json = Json { ignoreUnknownKeys = true }

    override fun modelsUrl(provider: Provider): String {
        val path = provider.customTemplate?.modelsPath?.takeIf { it.isNotBlank() }
            ?: provider.modelsPath?.takeIf { it.isNotBlank() }
            ?: "/models"
        return ProviderUrlValidator.joinUrl(provider.baseUrl, path)
    }

    override fun chatUrl(provider: Provider, modelId: String): String {
        val cleanModel = URLEncoder.encode(modelId.removePrefix("models/"), "UTF-8")
        val endpoint = provider.customTemplate?.endpoint?.takeIf { it.isNotBlank() } ?: "/chat/completions"
        val resolved = endpoint.replace(Regex("\\{\\{\\s*model\\s*}}"), cleanModel)
        return ProviderUrlValidator.joinUrl(provider.baseUrl, resolved)
    }

    override fun buildHeaders(provider: Provider, apiKey: String): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        headers["Accept"] = "application/json"
        headers["Content-Type"] = "application/json"
        provider.customTemplate?.headers?.forEach { (k, v) -> if (k.isNotBlank()) headers[k] = v }
        if (provider.auth.header.isNotBlank() && apiKey.isNotBlank()) {
            headers[provider.auth.header] = "${provider.auth.prefix}$apiKey"
        }
        provider.extraHeaders.forEach { (k, v) -> if (k.isNotBlank()) headers[k] = v }
        return headers
    }

    override fun buildChatBodyJson(
        provider: Provider,
        modelId: String,
        messages: List<ChatMessageInput>,
        params: ChatParams,
        stream: Boolean
    ): String {
        val template = provider.customTemplate?.bodyTemplate?.takeIf { it.isNotBlank() }
            ?: """{"model": {{model}}, "messages": {{messages}}, "temperature": {{temperature}}, "max_tokens": {{max_tokens}}, "stream": {{stream}}}"""
        val messagesJson = buildJsonArray {
            messages.forEach { m ->
                add(buildJsonObject {
                    put("role", m.role.wireValue)
                    put("content", m.content)
                })
            }
        }.toString()

        val rendered = template
            .replace(Regex("\\{\\{\\s*model\\s*}}"), JsonPrimitive(modelId.removePrefix("models/")).toString())
            .replace(Regex("\\{\\{\\s*messages\\s*}}"), messagesJson)
            .replace(Regex("\\{\\{\\s*temperature\\s*}}"), (provider.temperatureOverride ?: params.temperature).toString())
            .replace(Regex("\\{\\{\\s*top_p\\s*}}"), params.topP.toString())
            .replace(Regex("\\{\\{\\s*max_tokens\\s*}}"), (provider.maxTokensOverride ?: params.maxTokens).toString())
            .replace(Regex("\\{\\{\\s*stream\\s*}}"), stream.toString())

        // Validate template renders to valid JSON
        json.parseToJsonElement(rendered)
        return rendered
    }

    override fun streamMode(provider: Provider): StreamMode =
        provider.customTemplate?.streamMode ?: StreamMode.SSE
}

@Singleton
class ProviderEngine @Inject constructor(
    private val baseHttpClient: OkHttpClient
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val openAiAdapter = OpenAiProviderAdapter()
    private val anthropicAdapter = AnthropicProviderAdapter()
    private val geminiAdapter = GeminiProviderAdapter()
    private val customAdapter = CustomProviderAdapter()

    fun adapterFor(format: ApiFormat): ProviderAdapter = when (format) {
        ApiFormat.OPENAI -> openAiAdapter
        ApiFormat.ANTHROPIC -> anthropicAdapter
        ApiFormat.GEMINI -> geminiAdapter
        ApiFormat.CUSTOM -> customAdapter
    }

    private fun clientWithTimeout(timeoutMs: Long): OkHttpClient {
        val bounded = timeoutMs.coerceIn(5_000L, 120_000L)
        return baseHttpClient.newBuilder()
            .connectTimeout(bounded, TimeUnit.MILLISECONDS)
            .readTimeout(bounded, TimeUnit.MILLISECONDS)
            .writeTimeout(bounded, TimeUnit.MILLISECONDS)
            .build()
    }

    suspend fun listModels(provider: Provider, apiKey: String): Result<List<DiscoveredModel>> = withContext(Dispatchers.IO) {
        runCatching {
            val validation = ProviderUrlValidator.validateAndNormalize(provider.baseUrl, provider.apiFormat)
            require(validation.valid) { validation.errorMessage ?: "Invalid provider base URL" }

            val adapter = adapterFor(provider.apiFormat)
            val url = adapter.modelsUrl(provider.copy(baseUrl = validation.normalizedUrl))
            val headers = adapter.buildHeaders(provider, apiKey)

            val request = Request.Builder()
                .url(url)
                .get()
                .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                .build()

            clientWithTimeout(provider.timeoutMs).newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = SseStreamParser.extractErrorMessage(raw) ?: "HTTP ${response.code} from provider"
                    throw ProviderHttpException(response.code, ProviderUrlValidator.classifyHttpStatus(response.code), err)
                }
                parseModelsPayload(raw, provider)
            }
        }
    }

    fun streamChat(
        provider: Provider,
        apiKey: String,
        modelId: String,
        messages: List<ChatMessageInput>,
        params: ChatParams
    ): Flow<StreamDelta> = callbackFlow {
        val validation = ProviderUrlValidator.validateAndNormalize(provider.baseUrl, provider.apiFormat)
        if (!validation.valid) {
            trySend(StreamDelta(error = validation.errorMessage ?: "Invalid base URL", errorKind = ErrorKind.INVALID_URL))
            close()
            return@callbackFlow
        }

        val normalizedProvider = provider.copy(baseUrl = validation.normalizedUrl)
        val adapter = adapterFor(normalizedProvider.apiFormat)
        val url = adapter.chatUrl(normalizedProvider, modelId)
        val headers = adapter.buildHeaders(normalizedProvider, apiKey)
        val streamMode = adapter.streamMode(normalizedProvider)
        val shouldStream = streamMode != StreamMode.JSON

        val bodyJson = try {
            adapter.buildChatBodyJson(normalizedProvider, modelId, messages, params, shouldStream)
        } catch (e: Exception) {
            trySend(StreamDelta(error = "Request template error: ${e.message}", errorKind = ErrorKind.UNKNOWN))
            close()
            return@callbackFlow
        }

        val request = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .apply {
                headers.forEach { (k, v) -> addHeader(k, v) }
                if (shouldStream) addHeader("Accept", "text/event-stream")
            }
            .build()

        val call: Call = clientWithTimeout(normalizedProvider.timeoutMs).newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val errBody = response.body?.string().orEmpty()
                    val msg = SseStreamParser.extractErrorMessage(errBody)
                        ?: "HTTP ${response.code}: ${errBody.take(180).ifBlank { response.message }}"
                    trySend(
                        StreamDelta(
                            error = ProviderUrlValidator.redactSecret(msg),
                            errorKind = ProviderUrlValidator.classifyHttpStatus(response.code)
                        )
                    )
                    close()
                    return@use
                }

                val body = response.body
                if (body == null) {
                    trySend(StreamDelta(error = "Provider returned an empty response body.", errorKind = ErrorKind.SERVER))
                    close()
                    return@use
                }

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (!shouldStream || (contentType.contains("application/json") && !contentType.contains("ndjson") && !contentType.contains("event-stream"))) {
                    val fullJson = body.string()
                    val parsed = SseStreamParser.parseCompleteResponse(
                        format = normalizedProvider.apiFormat,
                        rawJson = fullJson,
                        customTextPath = normalizedProvider.customTemplate?.textPath ?: "choices[0].message.content",
                        customReasoningPath = normalizedProvider.customTemplate?.reasoningPath
                    )
                    if (parsed != null) {
                        trySend(parsed)
                    } else {
                        trySend(StreamDelta(error = "Empty or unrecognized JSON response.", errorKind = ErrorKind.SERVER))
                    }
                    close()
                    return@use
                }

                val reader = BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8))
                var currentEvent: String? = null
                val dataBuffer = StringBuilder()
                var emittedAny = false

                fun flushSseEvent() {
                    if (dataBuffer.isEmpty()) return
                    val data = dataBuffer.toString().trim()
                    dataBuffer.clear()
                    val delta = SseStreamParser.parseSseLine(
                        format = normalizedProvider.apiFormat,
                        eventName = currentEvent,
                        data = data,
                        customDeltaPath = normalizedProvider.customTemplate?.deltaPath ?: "choices[0].delta.content",
                        customReasoningPath = normalizedProvider.customTemplate?.reasoningPath
                    )
                    currentEvent = null
                    if (delta != null) {
                        emittedAny = true
                        trySend(delta)
                    }
                }

                while (true) {
                    val line = reader.readLine() ?: break
                    if (streamMode == StreamMode.NDJSON) {
                        val trimmed = line.trim()
                        if (trimmed.isNotEmpty()) {
                            val delta = SseStreamParser.parseSseLine(
                                format = normalizedProvider.apiFormat,
                                eventName = null,
                                data = trimmed,
                                customDeltaPath = normalizedProvider.customTemplate?.deltaPath ?: "token",
                                customReasoningPath = normalizedProvider.customTemplate?.reasoningPath
                            )
                            if (delta != null) {
                                emittedAny = true
                                trySend(delta)
                            }
                        }
                    } else {
                        when {
                            line.isEmpty() -> flushSseEvent()
                            line.startsWith(":") -> Unit // SSE comment / keepalive
                            line.startsWith("event:") -> currentEvent = line.removePrefix("event:").trim()
                            line.startsWith("data:") -> {
                                val payload = line.removePrefix("data:").trimStart()
                                if (dataBuffer.isNotEmpty()) dataBuffer.append('\n')
                                dataBuffer.append(payload)
                            }
                            line.trimStart().startsWith("{") -> {
                                // Fallback for servers returning raw JSON/NDJSON lines without `data:`
                                val delta = SseStreamParser.parseSseLine(
                                    format = normalizedProvider.apiFormat,
                                    eventName = null,
                                    data = line,
                                    customDeltaPath = normalizedProvider.customTemplate?.deltaPath ?: "choices[0].delta.content",
                                    customReasoningPath = normalizedProvider.customTemplate?.reasoningPath
                                )
                                if (delta != null) {
                                    emittedAny = true
                                    trySend(delta)
                                }
                            }
                        }
                    }
                }
                flushSseEvent()

                if (!emittedAny) {
                    trySend(StreamDelta(error = "Provider stream ended without returning any content.", errorKind = ErrorKind.SERVER))
                }
            }
        } catch (e: SocketTimeoutException) {
            trySend(StreamDelta(error = "Connection timed out after ${normalizedProvider.timeoutMs / 1000}s.", errorKind = ErrorKind.TIMEOUT))
        } catch (e: IOException) {
            if (!call.isCanceled()) {
                trySend(StreamDelta(error = ProviderUrlValidator.redactSecret(e.message ?: "Network error"), errorKind = ErrorKind.NETWORK))
            }
        } catch (e: Exception) {
            trySend(StreamDelta(error = ProviderUrlValidator.redactSecret(e.message ?: "Unexpected failure"), errorKind = ErrorKind.UNKNOWN))
        } finally {
            close()
        }

        awaitClose {
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun testModel(provider: Provider, apiKey: String, modelId: String): ModelTestResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val validation = ProviderUrlValidator.validateAndNormalize(provider.baseUrl, provider.apiFormat)
        if (!validation.valid) {
            return@withContext ModelTestResult(false, 0L, null, ErrorKind.INVALID_URL, validation.errorMessage)
        }
        val normalized = provider.copy(baseUrl = validation.normalizedUrl)
        val adapter = adapterFor(normalized.apiFormat)
        val url = adapter.chatUrl(normalized, modelId)
        val headers = adapter.buildHeaders(normalized, apiKey)
        val body = adapter.buildChatBodyJson(
            normalized,
            modelId,
            listOf(ChatMessageInput(MessageRole.USER, "Reply with OK.")),
            ChatParams(temperature = 0f, topP = 1f, maxTokens = 16),
            stream = false
        )

        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
            .build()

        try {
            clientWithTimeout(normalized.timeoutMs.coerceAtMost(20_000L)).newCall(request).execute().use { resp ->
                val latency = System.currentTimeMillis() - started
                val text = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    ModelTestResult(true, latency, resp.code, ErrorKind.OK, "Model responded in ${latency}ms")
                } else {
                    val err = SseStreamParser.extractErrorMessage(text) ?: "HTTP ${resp.code}"
                    ModelTestResult(false, latency, resp.code, ProviderUrlValidator.classifyHttpStatus(resp.code), ProviderUrlValidator.redactSecret(err))
                }
            }
        } catch (e: SocketTimeoutException) {
            ModelTestResult(false, System.currentTimeMillis() - started, null, ErrorKind.TIMEOUT, "Timed out")
        } catch (e: Exception) {
            ModelTestResult(false, System.currentTimeMillis() - started, null, ErrorKind.NETWORK, ProviderUrlValidator.redactSecret(e.message))
        }
    }

    fun parseModelsPayload(rawJson: String, provider: Provider): List<DiscoveredModel> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                (root["data"] as? JsonArray)
                    ?: (root["models"] as? JsonArray)
                    ?: ((root["data"] as? JsonObject)?.get("models") as? JsonArray)
                    ?: JsonArray(emptyList())
            }
            else -> JsonArray(emptyList())
        }

        val isOpenRouter = provider.baseUrl.contains("openrouter.ai", ignoreCase = true)
        val isLocal = ProviderUrlValidator.isLocalHost(provider.baseUrl)
        val out = mutableListOf<DiscoveredModel>()
        val seen = hashSetOf<String>()

        for (item in array) {
            val rawId: String?
            val rec: JsonObject?
            when (item) {
                is JsonPrimitive -> {
                    rawId = item.contentOrNull
                    rec = null
                }
                is JsonObject -> {
                    rec = item
                    rawId = (rec["id"] as? JsonPrimitive)?.contentOrNull
                        ?: (rec["name"] as? JsonPrimitive)?.contentOrNull
                        ?: (rec["model"] as? JsonPrimitive)?.contentOrNull
                        ?: (rec["slug"] as? JsonPrimitive)?.contentOrNull
                }
                else -> continue
            }
            if (rawId.isNullOrBlank()) continue
            val cleanId = rawId.removePrefix("models/")
            if (!seen.add(cleanId)) continue

            val arch = rec?.get("architecture") as? JsonObject
            val outMods = (arch?.get("output_modalities") as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
                .orEmpty()
            if (outMods.isNotEmpty() && !outMods.contains("text")) continue

            val rawDisplay = (rec?.get("display_name") as? JsonPrimitive)?.contentOrNull
                ?: (rec?.get("displayName") as? JsonPrimitive)?.contentOrNull
                ?: (rec?.get("name") as? JsonPrimitive)?.contentOrNull?.takeIf { it != rawId }
            val displayName = rawDisplay?.takeIf { it.isNotBlank() } ?: ProviderPresets.prettyModelName(cleanId)

            val curated = ProviderPresets.curatedFor(cleanId)
            val contextWindow = (rec?.get("context_length") as? JsonPrimitive)?.intOrNull
                ?: (rec?.get("context_window") as? JsonPrimitive)?.intOrNull
                ?: (rec?.get("inputTokenLimit") as? JsonPrimitive)?.intOrNull
                ?: curated?.contextWindow

            val pricingObj = rec?.get("pricing") as? JsonObject
            val pricing = pricingObj?.let { p ->
                val prompt = (p["prompt"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
                    ?: (p["prompt"] as? JsonPrimitive)?.doubleOrNull
                val completion = (p["completion"] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
                    ?: (p["completion"] as? JsonPrimitive)?.doubleOrNull
                    ?: 0.0
                if (prompt != null && prompt >= 0.0 && completion >= 0.0) {
                    ModelPricing(prompt * 1_000_000.0, completion * 1_000_000.0)
                } else null
            } ?: curated?.pricing

            val explicitFree = cleanId.endsWith(":free", ignoreCase = true) || cleanId.endsWith("-free", ignoreCase = true)
            val tier = when {
                isLocal -> Tier.FREE
                explicitFree -> Tier.FREE
                pricing != null && pricing.promptPerMillionUsd == 0.0 && pricing.completionPerMillionUsd == 0.0 -> Tier.FREE
                pricing != null && (pricing.promptPerMillionUsd > 0.0 || pricing.completionPerMillionUsd > 0.0) -> Tier.PAID
                isOpenRouter -> Tier.PAID
                curated != null -> curated.tier
                else -> Tier.UNKNOWN
            }

            out.add(
                DiscoveredModel(
                    modelId = cleanId,
                    displayName = displayName,
                    contextWindow = contextWindow,
                    pricing = pricing,
                    tier = tier
                )
            )
        }
        return out
    }

    fun toAiModel(providerId: String, discovered: DiscoveredModel, order: Int, source: String = "api"): AIModel {
        val curated = ProviderPresets.curatedFor(discovered.modelId)
        val now = System.currentTimeMillis()
        return AIModel(
            id = "mod_${UUID.randomUUID().toString().take(12)}",
            providerId = providerId,
            modelId = discovered.modelId,
            displayName = discovered.displayName,
            contextWindow = discovered.contextWindow ?: curated?.contextWindow,
            capabilities = curated?.capabilities ?: ProviderPresets.inferCapabilities(discovered.modelId),
            tier = discovered.tier,
            pricing = discovered.pricing ?: curated?.pricing,
            enabled = true,
            favorite = false,
            sortOrder = order,
            source = source,
            createdAt = now,
            updatedAt = now
        )
    }
}

class ProviderHttpException(
    val statusCode: Int,
    val kind: ErrorKind,
    override val message: String
) : IOException(message)
