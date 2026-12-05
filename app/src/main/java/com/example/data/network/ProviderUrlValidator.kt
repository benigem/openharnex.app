package com.example.data.network

import com.example.domain.model.ApiFormat
import com.example.domain.model.ErrorKind
import java.net.URI

object ProviderUrlValidator {

    data class ValidationResult(
        val valid: Boolean,
        val normalizedUrl: String,
        val errorMessage: String? = null
    )

    fun isLocalHost(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host?.lowercase() }.getOrNull() ?: return false
        return host == "localhost" || host == "127.0.0.1" || host == "::1"
    }

    fun validateAndNormalize(rawUrl: String, format: ApiFormat = ApiFormat.OPENAI): ValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) {
            return ValidationResult(false, "", "Base URL is required.")
        }

        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            trimmed
        } else {
            "https://$trimmed"
        }

        val uri = runCatching { URI(withScheme) }.getOrNull()
            ?: return ValidationResult(false, "", "Invalid URL syntax.")

        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (host.isNullOrBlank()) {
            return ValidationResult(false, "", "Base URL must include a valid host.")
        }

        val isLoopback = host == "localhost" || host == "127.0.0.1" || host == "::1"
        if (scheme != "https" && !isLoopback) {
            return ValidationResult(false, "", "HTTPS is required for remote AI providers.")
        }

        val cleaned = withScheme.trimEnd('/')
        val normalized = when (format) {
            ApiFormat.GEMINI -> {
                if (cleaned.endsWith("/v1beta") || cleaned.endsWith("/v1")) cleaned else "$cleaned/v1beta"
            }
            ApiFormat.ANTHROPIC -> {
                if (cleaned.endsWith("/v1")) cleaned else "$cleaned/v1"
            }
            ApiFormat.OPENAI -> {
                if (cleaned.endsWith("/v1") || cleaned.endsWith("/v1beta") || cleaned.contains("/openai/v1")) cleaned
                else if (uri.path.isNullOrBlank() || uri.path == "/") "$cleaned/v1"
                else cleaned
            }
            ApiFormat.CUSTOM -> cleaned
        }

        return ValidationResult(true, normalized)
    }

    fun joinUrl(base: String, path: String): String {
        val cleanBase = base.trim().trimEnd('/')
        val cleanPath = path.trim()
        if (cleanPath.isEmpty()) return cleanBase
        if (cleanPath.startsWith("http://") || cleanPath.startsWith("https://")) return cleanPath
        return if (cleanPath.startsWith("/")) "$cleanBase$cleanPath" else "$cleanBase/$cleanPath"
    }

    fun redactSecret(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("(sk-[A-Za-z0-9_-]{6})[A-Za-z0-9_-]+"), "$1•••")
            .replace(Regex("(AIza[A-Za-z0-9_-]{4})[A-Za-z0-9_-]+"), "$1•••")
            .replace(Regex("(Bearer\\s+)[A-Za-z0-9._-]+", RegexOption.IGNORE_CASE), "$1•••")
    }

    fun classifyHttpStatus(status: Int): ErrorKind = when (status) {
        in 200..299 -> ErrorKind.OK
        401, 403 -> ErrorKind.AUTH
        404 -> ErrorKind.NOT_FOUND
        429 -> ErrorKind.RATE_LIMIT
        in 500..599 -> ErrorKind.SERVER
        else -> ErrorKind.HTTP
    }
}
