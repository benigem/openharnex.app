package com.example.data.network

import com.example.domain.model.ApiFormat
import com.example.domain.model.ErrorKind
import com.example.domain.model.StreamDelta
import com.example.domain.model.StreamUsage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object SseStreamParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun getPath(element: JsonElement?, path: String?): JsonElement? {
        if (element == null || path.isNullOrBlank()) return null
        val tokens = mutableListOf<String>()
        val regex = Regex("([^\\[.\\]]+)|\\[(\\d+)]")
        for (match in regex.findAll(path)) {
            val part = match.groupValues[1].ifEmpty { match.groupValues[2] }
            if (part.isNotEmpty()) tokens.add(part)
        }
        var current: JsonElement? = element
        for (token in tokens) {
            current = when (current) {
                is JsonObject -> current[token]
                is JsonArray -> token.toIntOrNull()?.let { idx -> current.getOrNull(idx) }
                else -> null
            } ?: return null
        }
        return current
    }

    fun getStringAtPath(element: JsonElement?, path: String?): String? {
        val target = getPath(element, path) ?: return null
        return when (target) {
            is JsonPrimitive -> target.contentOrNull
            is JsonArray -> target.joinToString("") { item ->
                ((item as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
                    ?: (item as? JsonPrimitive)?.contentOrNull
                    ?: ""
            }.ifEmpty { null }
            else -> null
        }
    }

    fun extractErrorMessage(rawJson: String): String? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return null
        return extractErrorMessage(root)
    }

    fun extractErrorMessage(root: JsonElement): String? {
        val obj = root as? JsonObject ?: return null
        val err = obj["error"]
        return when (err) {
            is JsonPrimitive -> err.contentOrNull
            is JsonObject -> (err["message"] as? JsonPrimitive)?.contentOrNull
                ?: (err["type"] as? JsonPrimitive)?.contentOrNull
            else -> (obj["message"] as? JsonPrimitive)?.contentOrNull
                ?: (obj["detail"] as? JsonPrimitive)?.contentOrNull
        }
    }

    fun parseSseLine(
        format: ApiFormat,
        eventName: String?,
        data: String,
        customDeltaPath: String = "choices[0].delta.content",
        customReasoningPath: String? = null
    ): StreamDelta? {
        val trimmed = data.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") return null
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return null
        val streamError = extractErrorMessage(root)
        if (!streamError.isNullOrBlank()) {
            return StreamDelta(error = streamError, errorKind = ErrorKind.SERVER)
        }

        return when (format) {
            ApiFormat.OPENAI -> parseOpenAiDelta(root)
            ApiFormat.ANTHROPIC -> parseAnthropicDelta(eventName, root)
            ApiFormat.GEMINI -> parseGeminiDelta(root)
            ApiFormat.CUSTOM -> parseCustomDelta(root, customDeltaPath, customReasoningPath)
        }
    }

    fun parseOpenAiDelta(root: JsonElement): StreamDelta? {
        val obj = root as? JsonObject ?: return null
        val choice = (obj["choices"] as? JsonArray)?.firstOrNull() as? JsonObject
        var text: String? = null
        var reasoning: String? = null
        var finish: String? = null

        if (choice != null) {
            val deltaObj = choice["delta"] as? JsonObject
            val msgObj = choice["message"] as? JsonObject
            val contentEl = deltaObj?.get("content") ?: msgObj?.get("content")
            text = when (contentEl) {
                is JsonPrimitive -> contentEl.contentOrNull?.takeIf { it.isNotEmpty() }
                is JsonArray -> contentEl.joinToString("") {
                    ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull ?: ""
                }.takeIf { it.isNotEmpty() }
                else -> null
            }

            val reasoningEl = deltaObj?.get("reasoning_content")
                ?: deltaObj?.get("reasoning")
                ?: msgObj?.get("reasoning_content")
                ?: msgObj?.get("reasoning")
            reasoning = (reasoningEl as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
                ?: extractReasoningDetails(deltaObj?.get("reasoning_details") ?: msgObj?.get("reasoning_details"))

            finish = (choice["finish_reason"] as? JsonPrimitive)?.contentOrNull
        }

        val usageObj = obj["usage"] as? JsonObject
        val usage = usageObj?.let {
            StreamUsage(
                promptTokens = (it["prompt_tokens"] as? JsonPrimitive)?.intOrNull,
                completionTokens = (it["completion_tokens"] as? JsonPrimitive)?.intOrNull
            )
        }

        if (text == null && reasoning == null && usage == null && finish == null) return null
        return StreamDelta(text = text, reasoning = reasoning, usage = usage, finishReason = finish)
    }

    private fun extractReasoningDetails(el: JsonElement?): String? {
        val arr = el as? JsonArray ?: return null
        val sb = StringBuilder()
        for (item in arr) {
            val rec = item as? JsonObject ?: continue
            val t = (rec["text"] as? JsonPrimitive)?.contentOrNull
                ?: (rec["summary"] as? JsonPrimitive)?.contentOrNull
                ?: (rec["content"] as? JsonPrimitive)?.contentOrNull
            if (!t.isNullOrEmpty()) sb.append(t)
        }
        return sb.toString().ifEmpty { null }
    }

    fun parseAnthropicDelta(eventName: String?, root: JsonElement): StreamDelta? {
        val obj = root as? JsonObject ?: return null
        val type = (obj["type"] as? JsonPrimitive)?.contentOrNull ?: eventName
        return when (type) {
            "content_block_delta" -> {
                val delta = obj["delta"] as? JsonObject ?: return null
                val deltaType = (delta["type"] as? JsonPrimitive)?.contentOrNull
                when {
                    deltaType == null || deltaType == "text_delta" -> {
                        val t = (delta["text"] as? JsonPrimitive)?.contentOrNull ?: return null
                        StreamDelta(text = t)
                    }
                    deltaType == "thinking_delta" -> {
                        val r = (delta["thinking"] as? JsonPrimitive)?.contentOrNull ?: return null
                        StreamDelta(reasoning = r)
                    }
                    else -> null
                }
            }
            "message_start" -> {
                val usage = (obj["message"] as? JsonObject)?.get("usage") as? JsonObject ?: return null
                StreamDelta(
                    usage = StreamUsage(
                        promptTokens = (usage["input_tokens"] as? JsonPrimitive)?.intOrNull,
                        completionTokens = (usage["output_tokens"] as? JsonPrimitive)?.intOrNull
                    )
                )
            }
            "message_delta" -> {
                val delta = obj["delta"] as? JsonObject
                val usage = obj["usage"] as? JsonObject
                val finish = (delta?.get("stop_reason") as? JsonPrimitive)?.contentOrNull
                val comp = (usage?.get("output_tokens") as? JsonPrimitive)?.intOrNull
                if (finish == null && comp == null) null
                else StreamDelta(
                    finishReason = finish,
                    usage = comp?.let { StreamUsage(completionTokens = it) }
                )
            }
            else -> null
        }
    }

    fun parseGeminiDelta(root: JsonElement): StreamDelta? {
        val obj = root as? JsonObject ?: return null
        val candidate = (obj["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
        val parts = ((candidate?.get("content") as? JsonObject)?.get("parts") as? JsonArray)
        val textSb = StringBuilder()
        val reasonSb = StringBuilder()
        if (parts != null) {
            for (part in parts) {
                val pObj = part as? JsonObject ?: continue
                val t = (pObj["text"] as? JsonPrimitive)?.contentOrNull ?: continue
                val isThought = (pObj["thought"] as? JsonPrimitive)?.contentOrNull == "true"
                if (isThought) reasonSb.append(t) else textSb.append(t)
            }
        }
        val finish = (candidate?.get("finishReason") as? JsonPrimitive)?.contentOrNull
        val usageMeta = obj["usageMetadata"] as? JsonObject
        val usage = usageMeta?.let {
            StreamUsage(
                promptTokens = (it["promptTokenCount"] as? JsonPrimitive)?.intOrNull,
                completionTokens = (it["candidatesTokenCount"] as? JsonPrimitive)?.intOrNull
            )
        }
        val text = textSb.toString().ifEmpty { null }
        val reasoning = reasonSb.toString().ifEmpty { null }
        if (text == null && reasoning == null && usage == null && finish == null) return null
        return StreamDelta(text = text, reasoning = reasoning, usage = usage, finishReason = finish)
    }

    fun parseCustomDelta(
        root: JsonElement,
        deltaPath: String,
        reasoningPath: String?
    ): StreamDelta? {
        val text = getStringAtPath(root, deltaPath)?.takeIf { it.isNotEmpty() }
        val reasoning = getStringAtPath(root, reasoningPath)?.takeIf { it.isNotEmpty() }
        if (text == null && reasoning == null) return null
        return StreamDelta(text = text, reasoning = reasoning)
    }

    fun parseCompleteResponse(
        format: ApiFormat,
        rawJson: String,
        customTextPath: String = "choices[0].message.content",
        customReasoningPath: String? = null
    ): StreamDelta? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return null
        val err = extractErrorMessage(root)
        if (!err.isNullOrBlank()) return StreamDelta(error = err, errorKind = ErrorKind.SERVER)

        return when (format) {
            ApiFormat.OPENAI -> parseOpenAiDelta(root)
            ApiFormat.ANTHROPIC -> {
                val obj = root as? JsonObject ?: return null
                val contentArr = obj["content"] as? JsonArray
                val textSb = StringBuilder()
                val reasonSb = StringBuilder()
                contentArr?.forEach { block ->
                    val b = block as? JsonObject ?: return@forEach
                    when ((b["type"] as? JsonPrimitive)?.contentOrNull) {
                        "thinking" -> reasonSb.append((b["thinking"] as? JsonPrimitive)?.contentOrNull ?: "")
                        "text" -> textSb.append((b["text"] as? JsonPrimitive)?.contentOrNull ?: "")
                    }
                }
                val usage = obj["usage"] as? JsonObject
                StreamDelta(
                    text = textSb.toString().ifEmpty { null },
                    reasoning = reasonSb.toString().ifEmpty { null },
                    usage = usage?.let {
                        StreamUsage(
                            promptTokens = (it["input_tokens"] as? JsonPrimitive)?.intOrNull,
                            completionTokens = (it["output_tokens"] as? JsonPrimitive)?.intOrNull
                        )
                    },
                    finishReason = (obj["stop_reason"] as? JsonPrimitive)?.contentOrNull
                )
            }
            ApiFormat.GEMINI -> parseGeminiDelta(root)
            ApiFormat.CUSTOM -> StreamDelta(
                text = getStringAtPath(root, customTextPath),
                reasoning = getStringAtPath(root, customReasoningPath)
            )
        }
    }
}
