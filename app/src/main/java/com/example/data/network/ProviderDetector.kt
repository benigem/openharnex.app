package com.example.data.network

import com.example.domain.model.ApiFormat
import com.example.domain.model.AuthConfig
import com.example.domain.model.DetectionResult
import com.example.domain.model.ErrorKind
import com.example.domain.model.PingResult
import com.example.domain.model.ProbeStep
import com.example.domain.model.Provider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.SocketTimeoutException
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProviderDetector @Inject constructor(
    private val baseHttpClient: OkHttpClient,
    private val engine: ProviderEngine
) {

    suspend fun pingProvider(provider: Provider, apiKey: String): PingResult = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        val validation = ProviderUrlValidator.validateAndNormalize(provider.baseUrl, provider.apiFormat)
        if (!validation.valid) {
            return@withContext PingResult(
                id = "ping_${UUID.randomUUID().toString().take(10)}",
                providerId = provider.id,
                latencyMs = 0L,
                ok = false,
                kind = ErrorKind.INVALID_URL,
                message = validation.errorMessage
            )
        }
        val normalized = provider.copy(baseUrl = validation.normalizedUrl)
        val adapter = engine.adapterFor(normalized.apiFormat)
        val url = adapter.modelsUrl(normalized)
        val headers = adapter.buildHeaders(normalized, apiKey)

        val request = Request.Builder()
            .url(url)
            .get()
            .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
            .build()

        val client = baseHttpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()

        try {
            client.newCall(request).execute().use { resp ->
                val latency = System.currentTimeMillis() - started
                val body = resp.body?.string().orEmpty()
                val kind = ProviderUrlValidator.classifyHttpStatus(resp.code)
                PingResult(
                    id = "ping_${UUID.randomUUID().toString().take(10)}",
                    providerId = provider.id,
                    latencyMs = latency,
                    ok = resp.isSuccessful,
                    httpStatus = resp.code,
                    kind = kind,
                    message = if (resp.isSuccessful) null else (SseStreamParser.extractErrorMessage(body) ?: "HTTP ${resp.code}")
                )
            }
        } catch (e: SocketTimeoutException) {
            PingResult(
                id = "ping_${UUID.randomUUID().toString().take(10)}",
                providerId = provider.id,
                latencyMs = System.currentTimeMillis() - started,
                ok = false,
                kind = ErrorKind.TIMEOUT,
                message = "No response within 10s"
            )
        } catch (e: Exception) {
            PingResult(
                id = "ping_${UUID.randomUUID().toString().take(10)}",
                providerId = provider.id,
                latencyMs = System.currentTimeMillis() - started,
                ok = false,
                kind = ErrorKind.NETWORK,
                message = ProviderUrlValidator.redactSecret(e.message ?: "Request failed")
            )
        }
    }

    suspend fun detectFormatAndModels(
        rawBaseUrl: String,
        apiKey: String,
        extraHeaders: Map<String, String> = emptyMap(),
        onStep: (ProbeStep) -> Unit = {}
    ): DetectionResult = withContext(Dispatchers.IO) {
        val validation = ProviderUrlValidator.validateAndNormalize(rawBaseUrl, ApiFormat.OPENAI)
        if (!validation.valid) {
            return@withContext DetectionResult(
                format = null,
                steps = emptyList(),
                baseUrl = rawBaseUrl,
                models = emptyList(),
                error = validation.errorMessage
            )
        }

        val candidates = candidateBases(validation.normalizedUrl)
        val steps = mutableListOf<ProbeStep>()
        val client = baseHttpClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()

        data class Attempt(val format: ApiFormat, val base: String, val auth: AuthConfig)

        val attempts = buildList {
            candidates.forEach { base -> add(Attempt(ApiFormat.OPENAI, base, AuthConfig("Authorization", "Bearer "))) }
            candidates.filterNot { it.endsWith("/v1beta") }.forEach { base ->
                add(Attempt(ApiFormat.ANTHROPIC, base, AuthConfig("x-api-key", "")))
            }
            val geminiBases = linkedSetOf<String>()
            candidates.forEach { base ->
                val root = base.removeSuffix("/v1")
                geminiBases.add("$root/v1beta")
                geminiBases.add(base)
            }
            geminiBases.forEach { base -> add(Attempt(ApiFormat.GEMINI, base, AuthConfig("x-goog-api-key", ""))) }
        }

        for (attempt in attempts) {
            val probeProvider = Provider(
                id = "probe",
                name = "Probe",
                baseUrl = attempt.base,
                apiFormat = attempt.format,
                auth = attempt.auth,
                extraHeaders = extraHeaders
            )
            val adapter = engine.adapterFor(attempt.format)
            val url = adapter.modelsUrl(probeProvider)
            val headers = adapter.buildHeaders(probeProvider, apiKey)
            val started = System.currentTimeMillis()
            val label = "${attempt.format.displayName} · ${attempt.base}"

            val step = try {
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .apply { headers.forEach { (k, v) -> addHeader(k, v) } }
                    .build()

                client.newCall(request).execute().use { resp ->
                    val elapsed = System.currentTimeMillis() - started
                    val rawBody = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val discovered = engine.parseModelsPayload(rawBody, probeProvider).map { it.modelId }
                        ProbeStep(
                            id = "${attempt.format.wireName}-${attempt.base}",
                            label = label,
                            url = url,
                            status = resp.code,
                            ok = true,
                            note = "${discovered.size} models · ${elapsed}ms",
                            models = discovered
                        )
                    } else {
                        ProbeStep(
                            id = "${attempt.format.wireName}-${attempt.base}",
                            label = label,
                            url = url,
                            status = resp.code,
                            ok = false,
                            note = if (resp.code == 401 || resp.code == 403) "endpoint exists, key rejected" else "not a match",
                            detail = "HTTP ${resp.code}"
                        )
                    }
                }
            } catch (e: SocketTimeoutException) {
                ProbeStep(
                    id = "${attempt.format.wireName}-${attempt.base}",
                    label = label,
                    url = url,
                    ok = false,
                    note = "timeout",
                    detail = "Timed out after 12s"
                )
            } catch (e: Exception) {
                ProbeStep(
                    id = "${attempt.format.wireName}-${attempt.base}",
                    label = label,
                    url = url,
                    ok = false,
                    note = "network unreachable",
                    detail = ProviderUrlValidator.redactSecret(e.message)
                )
            }

            steps.add(step)
            onStep(step)
            if (step.ok) {
                return@withContext DetectionResult(
                    format = attempt.format,
                    steps = steps,
                    baseUrl = attempt.base,
                    models = step.models
                )
            }
        }

        val authFailure = steps.any { it.status == 401 || it.status == 403 }
        val notFound = steps.isNotEmpty() && steps.all { it.status == 404 }
        val errorMsg = when {
            authFailure -> "The endpoint responded but rejected your API key (401/403)."
            notFound -> "Nothing answered at /models. Verify the Base URL and path."
            steps.all { it.note == "timeout" } -> "All probes timed out. Check host reachability."
            else -> "No compatible models endpoint answered."
        }

        DetectionResult(
            format = null,
            steps = steps,
            baseUrl = validation.normalizedUrl,
            models = emptyList(),
            error = errorMsg
        )
    }

    private fun candidateBases(normalized: String): List<String> {
        val out = linkedSetOf(normalized)
        runCatching {
            val uri = URI(normalized)
            val root = "${uri.scheme}://${uri.authority}"
            if (!uri.path.isNullOrBlank() && uri.path != "/") out.add(root)
            if (!normalized.endsWith("/v1") && !normalized.endsWith("/v1beta")) {
                out.add("${normalized.removeSuffix("/v1")}/v1")
            }
            out.add("$root/v1beta")
            if (normalized.endsWith("/v1")) out.add("$root/openai/v1")
        }
        return out.toList()
    }
}
