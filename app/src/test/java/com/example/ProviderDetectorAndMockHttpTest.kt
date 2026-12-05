package com.example

import com.example.data.network.ProviderDetector
import com.example.data.network.ProviderEngine
import com.example.data.network.ProviderHttpException
import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.ChatMessageInput
import com.example.domain.model.ChatParams
import com.example.domain.model.ErrorKind
import com.example.domain.model.MessageRole
import com.example.domain.model.Provider
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class ProviderDetectorAndMockHttpTest {

    private fun testProvider(baseUrl: String = "https://mock.openharnex.test/v1", format: ApiFormat = ApiFormat.OPENAI) = Provider(
        id = "prov_test",
        name = "Mock Provider",
        baseUrl = baseUrl,
        apiFormat = format,
        auth = AuthConfig("Authorization", "Bearer ")
    )

    private fun clientWithInterceptor(interceptor: Interceptor): OkHttpClient =
        OkHttpClient.Builder().addInterceptor(interceptor).build()

    private fun jsonResponse(chain: Interceptor.Chain, code: Int, body: String): Response =
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()

    private fun sseResponse(chain: Interceptor.Chain, ssePayload: String): Response =
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .header("Content-Type", "text/event-stream")
            .body(ssePayload.toResponseBody("text/event-stream".toMediaType()))
            .build()

    @Test
    fun `streaming openai response emits reasoning, text chunks, and usage`() = runTest {
        val sse = """
            data: {"choices":[{"delta":{"reasoning_content":"Think "}}]}

            data: {"choices":[{"delta":{"content":"Hello "}}]}

            data: {"choices":[{"delta":{"content":"world"},"finish_reason":"stop"}],"usage":{"prompt_tokens":8,"completion_tokens":2}}

            data: [DONE]

        """.trimIndent()

        val engine = ProviderEngine(clientWithInterceptor { chain -> sseResponse(chain, sse) })
        val deltas = engine.streamChat(
            provider = testProvider(),
            apiKey = "sk-valid",
            modelId = "gpt-4o",
            messages = listOf(ChatMessageInput(MessageRole.USER, "Hi")),
            params = ChatParams()
        ).toList()

        assertEquals(3, deltas.size)
        assertEquals("Think ", deltas[0].reasoning)
        assertEquals("Hello ", deltas[1].text)
        assertEquals("world", deltas[2].text)
        assertEquals(8, deltas[2].usage?.promptTokens)
    }

    @Test
    fun `invalid api key returns AUTH error kind on stream and ping`() = runTest {
        val client = clientWithInterceptor { chain ->
            jsonResponse(chain, 401, """{"error":{"message":"Incorrect API key: sk-secret123456789"}}""")
        }
        val engine = ProviderEngine(client)
        val detector = ProviderDetector(client, engine)

        val ping = detector.pingProvider(testProvider(), "sk-secret123456789")
        assertFalse(ping.ok)
        assertEquals(ErrorKind.AUTH, ping.kind)
        assertEquals(401, ping.httpStatus)

        val deltas = engine.streamChat(
            testProvider(),
            "sk-secret123456789",
            "gpt-4o",
            listOf(ChatMessageInput(MessageRole.USER, "Hi")),
            ChatParams()
        ).toList()
        assertEquals(1, deltas.size)
        assertEquals(ErrorKind.AUTH, deltas[0].errorKind)
        assertFalse(deltas[0].error!!.contains("123456789"))
    }

    @Test
    fun `unsupported model 404 classifies as NOT_FOUND`() = runTest {
        val client = clientWithInterceptor { chain ->
            jsonResponse(chain, 404, """{"error":{"message":"The model does not exist"}}""")
        }
        val engine = ProviderEngine(client)
        val res = engine.testModel(testProvider(), "sk-test", "bad-model")
        assertFalse(res.ok)
        assertEquals(ErrorKind.NOT_FOUND, res.kind)
        assertEquals(404, res.httpStatus)
    }

    @Test
    fun `timeout exception classifies as TIMEOUT`() = runTest {
        val client = clientWithInterceptor { throw SocketTimeoutException("read timed out") }
        val engine = ProviderEngine(client)
        val detector = ProviderDetector(client, engine)

        val ping = detector.pingProvider(testProvider(), "sk-test")
        assertEquals(ErrorKind.TIMEOUT, ping.kind)

        val deltas = engine.streamChat(
            testProvider(),
            "sk-test",
            "gpt-4o",
            listOf(ChatMessageInput(MessageRole.USER, "Hi")),
            ChatParams()
        ).toList()
        assertEquals(ErrorKind.TIMEOUT, deltas.single().errorKind)
    }

    @Test
    fun `network disconnection IOException classifies as NETWORK`() = runTest {
        val client = clientWithInterceptor { throw IOException("Network unreachable") }
        val engine = ProviderEngine(client)
        val deltas = engine.streamChat(
            testProvider(),
            "sk-test",
            "gpt-4o",
            listOf(ChatMessageInput(MessageRole.USER, "Hi")),
            ChatParams()
        ).toList()
        assertEquals(ErrorKind.NETWORK, deltas.single().errorKind)
    }

    @Test
    fun `empty stream response returns SERVER error`() = runTest {
        val client = clientWithInterceptor { chain -> sseResponse(chain, "data: [DONE]\n\n") }
        val engine = ProviderEngine(client)
        val deltas = engine.streamChat(
            testProvider(),
            "sk-test",
            "gpt-4o",
            listOf(ChatMessageInput(MessageRole.USER, "Hi")),
            ChatParams()
        ).toList()
        assertEquals(ErrorKind.SERVER, deltas.single().errorKind)
    }

    @Test
    fun `invalid remote http base url fails validation before network call`() = runTest {
        val engine = ProviderEngine(clientWithInterceptor { error("Should not hit network") })
        val result = engine.listModels(testProvider(baseUrl = "http://remote.example.com/v1"), "sk-test")
        assertTrue(result.isFailure)
    }

    @Test
    fun `auto detect probes candidates and discovers anthropic endpoint`() = runTest {
        val client = clientWithInterceptor { chain ->
            val req = chain.request()
            if (req.header("x-api-key") == "sk-ant-ok" && req.url.encodedPath.endsWith("/models")) {
                jsonResponse(chain, 200, """{"data":[{"id":"claude-sonnet-4-20250514"}]}""")
            } else {
                jsonResponse(chain, 404, """{"error":"not found"}""")
            }
        }
        val engine = ProviderEngine(client)
        val detector = ProviderDetector(client, engine)
        val detected = detector.detectFormatAndModels("https://api.anthropic.com", "sk-ant-ok")
        assertEquals(ApiFormat.ANTHROPIC, detected.format)
        assertTrue(detected.models.contains("claude-sonnet-4-20250514"))
    }

    @Test
    fun `listModels maps HTTP 429 to RATE_LIMIT ProviderHttpException`() = runTest {
        val client = clientWithInterceptor { chain ->
            jsonResponse(chain, 429, """{"error":{"message":"Too many requests"}}""")
        }
        val engine = ProviderEngine(client)
        val res = engine.listModels(testProvider(), "sk-test")
        assertTrue(res.isFailure)
        val ex = res.exceptionOrNull() as ProviderHttpException
        assertEquals(ErrorKind.RATE_LIMIT, ex.kind)
    }
}
