package com.example

import com.example.data.network.ProviderEngine
import com.example.data.network.ProviderUrlValidator
import com.example.data.network.SseStreamParser
import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.ChatAttachment
import com.example.domain.model.ChatMessageInput
import com.example.domain.model.ChatParams
import com.example.domain.model.CustomTemplate
import com.example.domain.model.ErrorKind
import com.example.domain.model.MessageRole
import com.example.domain.model.Provider
import com.example.domain.model.StreamMode
import com.example.domain.model.Tier
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderAdaptersAndSseTest {

    private val engine = ProviderEngine(OkHttpClient())
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `url validator enforces https for remote hosts and allows localhost http`() {
        val remoteHttp = ProviderUrlValidator.validateAndNormalize("http://api.openai.com/v1", ApiFormat.OPENAI)
        assertFalse(remoteHttp.valid)

        val localHttp = ProviderUrlValidator.validateAndNormalize("http://localhost:11434", ApiFormat.OPENAI)
        assertTrue(localHttp.valid)
        assertEquals("http://localhost:11434/v1", localHttp.normalizedUrl)

        val bareGemini = ProviderUrlValidator.validateAndNormalize("generativelanguage.googleapis.com", ApiFormat.GEMINI)
        assertTrue(bareGemini.valid)
        assertEquals("https://generativelanguage.googleapis.com/v1beta", bareGemini.normalizedUrl)
    }

    @Test
    fun `secret redaction masks bearer and api key prefixes`() {
        val raw = "Unauthorized for Bearer sk-abcdef1234567890 and AIzaSyD1234567890"
        val redacted = ProviderUrlValidator.redactSecret(raw)
        assertFalse(redacted.contains("1234567890"))
        assertTrue(redacted.contains("•••"))
    }

    @Test
    fun `openai adapter formats chat url, headers, and multimodal body`() {
        val adapter = engine.adapterFor(ApiFormat.OPENAI)
        val provider = Provider(
            id = "p1",
            name = "OpenAI",
            baseUrl = "https://api.openai.com/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig("Authorization", "Bearer ")
        )
        assertEquals("https://api.openai.com/v1/chat/completions", adapter.chatUrl(provider, "gpt-4o"))
        val headers = adapter.buildHeaders(provider, "sk-test-123")
        assertEquals("Bearer sk-test-123", headers["Authorization"])

        val body = adapter.buildChatBodyJson(
            provider,
            "gpt-4o",
            listOf(
                ChatMessageInput(
                    MessageRole.USER,
                    "Describe this",
                    listOf(ChatAttachment("pic.png", "image/png", base64Data = "AQID"))
                )
            ),
            ChatParams(temperature = 0.4f, topP = 0.9f, maxTokens = 512),
            stream = true
        )
        val parsed = json.parseToJsonElement(body).jsonObject
        assertEquals("gpt-4o", parsed["model"]?.jsonPrimitive?.content)
        assertEquals("true", parsed["stream"]?.jsonPrimitive?.content)
        val contentArr = parsed["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals("image_url", contentArr[1].jsonObject["type"]?.jsonPrimitive?.content)
    }

    @Test
    fun `anthropic adapter separates system messages and sets anthropic headers`() {
        val adapter = engine.adapterFor(ApiFormat.ANTHROPIC)
        val provider = Provider(
            id = "p2",
            name = "Anthropic",
            baseUrl = "https://api.anthropic.com/v1",
            apiFormat = ApiFormat.ANTHROPIC,
            auth = AuthConfig("x-api-key", "")
        )
        val headers = adapter.buildHeaders(provider, "sk-ant-123")
        assertEquals("2023-06-01", headers["anthropic-version"])
        assertEquals("sk-ant-123", headers["x-api-key"])

        val body = adapter.buildChatBodyJson(
            provider,
            "claude-sonnet-4-20250514",
            listOf(
                ChatMessageInput(MessageRole.SYSTEM, "Be concise"),
                ChatMessageInput(MessageRole.USER, "Hello")
            ),
            ChatParams(),
            stream = true
        )
        val parsed = json.parseToJsonElement(body).jsonObject
        assertEquals("Be concise", parsed["system"]?.jsonPrimitive?.content)
        assertEquals(1, parsed["messages"]!!.jsonArray.size)
    }

    @Test
    fun `gemini adapter maps assistant to model role and builds stream url`() {
        val adapter = engine.adapterFor(ApiFormat.GEMINI)
        val provider = Provider(
            id = "p3",
            name = "Gemini",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            apiFormat = ApiFormat.GEMINI,
            auth = AuthConfig("x-goog-api-key", "")
        )
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:streamGenerateContent?alt=sse",
            adapter.chatUrl(provider, "models/gemini-2.5-flash")
        )
        val body = adapter.buildChatBodyJson(
            provider,
            "gemini-2.5-flash",
            listOf(
                ChatMessageInput(MessageRole.SYSTEM, "System rule"),
                ChatMessageInput(MessageRole.USER, "Hi"),
                ChatMessageInput(MessageRole.ASSISTANT, "Hello")
            ),
            ChatParams(),
            stream = true
        )
        val parsed = json.parseToJsonElement(body).jsonObject
        assertNotNull(parsed["systemInstruction"])
        assertEquals("model", parsed["contents"]!!.jsonArray[1].jsonObject["role"]?.jsonPrimitive?.content)
    }

    @Test
    fun `custom adapter renders template placeholders and validates json`() {
        val adapter = engine.adapterFor(ApiFormat.CUSTOM)
        val provider = Provider(
            id = "p4",
            name = "Ollama Custom",
            baseUrl = "http://localhost:11434",
            apiFormat = ApiFormat.CUSTOM,
            auth = AuthConfig("", ""),
            customTemplate = CustomTemplate(
                endpoint = "/api/chat",
                deltaPath = "message.content",
                textPath = "message.content",
                streamMode = StreamMode.NDJSON
            )
        )
        assertEquals("http://localhost:11434/api/chat", adapter.chatUrl(provider, "llama3.2"))
        assertEquals(StreamMode.NDJSON, adapter.streamMode(provider))
        val body = adapter.buildChatBodyJson(
            provider,
            "llama3.2",
            listOf(ChatMessageInput(MessageRole.USER, "Ping")),
            ChatParams(),
            stream = true
        )
        val parsed = json.parseToJsonElement(body).jsonObject
        assertEquals("llama3.2", parsed["model"]?.jsonPrimitive?.content)
    }

    @Test
    fun `sse parser parses openai, anthropic, gemini, custom, usage, and errors`() {
        val openAiDelta = SseStreamParser.parseSseLine(
            ApiFormat.OPENAI,
            null,
            """{"choices":[{"delta":{"content":"Hello","reasoning_content":"Step 1"},"finish_reason":null}],"usage":{"prompt_tokens":10,"completion_tokens":4}}"""
        )
        assertEquals("Hello", openAiDelta?.text)
        assertEquals("Step 1", openAiDelta?.reasoning)
        assertEquals(10, openAiDelta?.usage?.promptTokens)

        assertNull(SseStreamParser.parseSseLine(ApiFormat.OPENAI, null, "[DONE]"))

        val antDelta = SseStreamParser.parseSseLine(
            ApiFormat.ANTHROPIC,
            "content_block_delta",
            """{"type":"content_block_delta","delta":{"type":"thinking_delta","thinking":"pondering"}}"""
        )
        assertEquals("pondering", antDelta?.reasoning)

        val gemDelta = SseStreamParser.parseSseLine(
            ApiFormat.GEMINI,
            null,
            """{"candidates":[{"content":{"parts":[{"text":"Answer"}]},"finishReason":"STOP"}],"usageMetadata":{"promptTokenCount":12,"candidatesTokenCount":7}}"""
        )
        assertEquals("Answer", gemDelta?.text)
        assertEquals(7, gemDelta?.usage?.completionTokens)

        val customDelta = SseStreamParser.parseSseLine(
            ApiFormat.CUSTOM,
            null,
            """{"message":{"content":"chunk"}}""",
            customDeltaPath = "message.content"
        )
        assertEquals("chunk", customDelta?.text)

        val errDelta = SseStreamParser.parseSseLine(
            ApiFormat.OPENAI,
            null,
            """{"error":{"message":"Quota exceeded"}}"""
        )
        assertEquals(ErrorKind.SERVER, errDelta?.errorKind)
        assertEquals("Quota exceeded", errDelta?.error)
    }

    @Test
    fun `model discovery classifies openrouter free and paid models accurately`() {
        val provider = Provider(
            id = "or",
            name = "OpenRouter",
            baseUrl = "https://openrouter.ai/api/v1",
            apiFormat = ApiFormat.OPENAI,
            auth = AuthConfig()
        )
        val payload = """
            {
              "data": [
                {
                  "id": "deepseek/deepseek-r1:free",
                  "name": "DeepSeek R1",
                  "context_length": 128000,
                  "pricing": {"prompt": "0", "completion": "0"},
                  "architecture": {"output_modalities": ["text"]}
                },
                {
                  "id": "openai/gpt-4o",
                  "name": "GPT-4o",
                  "context_length": 128000,
                  "pricing": {"prompt": "0.0000025", "completion": "0.00001"}
                },
                {
                  "id": "stability/image-gen",
                  "architecture": {"output_modalities": ["image"]}
                }
              ]
            }
        """.trimIndent()
        val parsed = engine.parseModelsPayload(payload, provider)
        assertEquals(2, parsed.size)
        assertEquals(Tier.FREE, parsed[0].tier)
        assertEquals(Tier.PAID, parsed[1].tier)
    }
}
