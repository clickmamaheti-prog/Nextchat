package com.example.data.ai

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

sealed interface SseParseResult {
    data class DeltaText(val text: String) : SseParseResult
    data object Done : SseParseResult
    data object Ignore : SseParseResult
    data class ErrorMessage(val message: String) : SseParseResult
}

object SseParser {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val mapType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        Any::class.java
    )
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(mapType)

    /**
     * Parses a single SSE `data:` line from OpenAI-compatible `/chat/completions` streams
     * (OpenAI, DeepSeek, OpenRouter, Qwen, MiniMax, Groq, Ollama, LM Studio).
     */
    fun parseOpenAiDataLine(rawLine: String): SseParseResult {
        val payload = extractSsePayload(rawLine) ?: return SseParseResult.Ignore
        if (payload == "[DONE]") return SseParseResult.Done
        if (!payload.startsWith("{")) return SseParseResult.Ignore

        return runCatching {
            val json = mapAdapter.fromJson(payload) ?: return@runCatching SseParseResult.Ignore
            extractError(json)?.let { return@runCatching SseParseResult.ErrorMessage(it) }

            val choices = json["choices"] as? List<*> ?: return@runCatching SseParseResult.Ignore
            val firstChoice = choices.firstOrNull() as? Map<*, *>
                ?: return@runCatching SseParseResult.Ignore
            val delta = firstChoice["delta"] as? Map<*, *>
            val content = delta?.get("content") as? String ?: ""
            if (content.isNotEmpty()) {
                SseParseResult.DeltaText(content)
            } else {
                SseParseResult.Ignore
            }
        }.getOrElse {
            SseParseResult.Ignore
        }
    }

    /**
     * Parses a single SSE `data:` line from OpenAI Responses API (`/v1/responses`) streams.
     */
    fun parseOpenAiResponsesDataLine(rawLine: String): SseParseResult {
        val payload = extractSsePayload(rawLine) ?: return SseParseResult.Ignore
        if (payload == "[DONE]") return SseParseResult.Done
        if (!payload.startsWith("{")) return SseParseResult.Ignore

        return runCatching {
            val json = mapAdapter.fromJson(payload) ?: return@runCatching SseParseResult.Ignore
            extractError(json)?.let { return@runCatching SseParseResult.ErrorMessage(it) }

            val eventType = json["type"] as? String ?: ""
            when (eventType) {
                "response.output_text.delta" -> {
                    val delta = json["delta"] as? String ?: ""
                    if (delta.isNotEmpty()) SseParseResult.DeltaText(delta) else SseParseResult.Ignore
                }
                "response.completed", "response.done" -> SseParseResult.Done
                "response.failed" -> {
                    val resp = json["response"] as? Map<*, *>
                    val err = (resp?.get("error") as? Map<*, *>)?.get("message") as? String
                        ?: "OpenAI Responses failed"
                    SseParseResult.ErrorMessage(err)
                }
                "error" -> {
                    val msg = (json["message"] as? String)?.takeIf { it.isNotBlank() } ?: "Responses stream error"
                    SseParseResult.ErrorMessage(msg)
                }
                else -> SseParseResult.Ignore
            }
        }.getOrElse {
            SseParseResult.Ignore
        }
    }

    /**
     * Parses a single SSE `data:` line from Anthropic Messages API (`/v1/messages`) streams.
     */
    fun parseAnthropicDataLine(rawLine: String): SseParseResult {
        val payload = extractSsePayload(rawLine) ?: return SseParseResult.Ignore
        if (payload == "[DONE]") return SseParseResult.Done
        if (!payload.startsWith("{")) return SseParseResult.Ignore

        return runCatching {
            val json = mapAdapter.fromJson(payload) ?: return@runCatching SseParseResult.Ignore
            extractError(json)?.let { return@runCatching SseParseResult.ErrorMessage(it) }

            val type = json["type"] as? String ?: ""
            when (type) {
                "content_block_delta" -> {
                    val delta = json["delta"] as? Map<*, *> ?: return@runCatching SseParseResult.Ignore
                    val deltaType = delta["type"] as? String ?: ""
                    if (deltaType == "text_delta" || delta.containsKey("text")) {
                        val text = delta["text"] as? String ?: ""
                        if (text.isNotEmpty()) SseParseResult.DeltaText(text) else SseParseResult.Ignore
                    } else {
                        SseParseResult.Ignore
                    }
                }
                "message_stop" -> SseParseResult.Done
                else -> SseParseResult.Ignore
            }
        }.getOrElse {
            SseParseResult.Ignore
        }
    }

    /**
     * Parses a single SSE `data:` line from Google Gemini REST `:streamGenerateContent?alt=sse`.
     */
    fun parseGeminiDataLine(rawLine: String): SseParseResult {
        val payload = extractSsePayload(rawLine) ?: return SseParseResult.Ignore
        if (payload == "[DONE]") return SseParseResult.Done
        if (!payload.startsWith("{")) return SseParseResult.Ignore

        return runCatching {
            val json = mapAdapter.fromJson(payload) ?: return@runCatching SseParseResult.Ignore
            extractError(json)?.let { return@runCatching SseParseResult.ErrorMessage(it) }

            val candidates = json["candidates"] as? List<*> ?: return@runCatching SseParseResult.Ignore
            val firstCandidate = candidates.firstOrNull() as? Map<*, *>
                ?: return@runCatching SseParseResult.Ignore
            val content = firstCandidate["content"] as? Map<*, *>
                ?: return@runCatching SseParseResult.Ignore
            val parts = content["parts"] as? List<*> ?: return@runCatching SseParseResult.Ignore
            val sb = StringBuilder()
            for (item in parts) {
                val partMap = item as? Map<*, *> ?: continue
                val text = partMap["text"] as? String ?: ""
                if (text.isNotEmpty()) sb.append(text)
            }
            if (sb.isNotEmpty()) SseParseResult.DeltaText(sb.toString()) else SseParseResult.Ignore
        }.getOrElse {
            SseParseResult.Ignore
        }
    }

    fun parseOpenAiModelsJson(rawJson: String): List<String> = runCatching {
        val root = mapAdapter.fromJson(rawJson) ?: return emptyList()
        val data = root["data"] as? List<*> ?: return emptyList()
        data.mapNotNull { item ->
            (item as? Map<*, *>)?.get("id") as? String
        }.filter { it.isNotBlank() }.distinct().sorted()
    }.getOrDefault(emptyList())

    fun parseGeminiModelsJson(rawJson: String): List<String> = runCatching {
        val root = mapAdapter.fromJson(rawJson) ?: return emptyList()
        val models = root["models"] as? List<*> ?: return emptyList()
        models.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val rawName = map["name"] as? String ?: return@mapNotNull null
            rawName.removePrefix("models/").takeIf { it.isNotBlank() }
        }.distinct().sorted()
    }.getOrDefault(emptyList())

    private fun extractSsePayload(rawLine: String): String? {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty() || trimmed.startsWith(":")) return null
        return if (trimmed.startsWith("data:")) {
            trimmed.removePrefix("data:").trim()
        } else {
            null
        }
    }

    private fun extractError(json: Map<String, Any?>): String? {
        val errorVal = json["error"] ?: return null
        val errMap = errorVal as? Map<*, *>
        return (errMap?.get("message") as? String)?.takeIf { it.isNotBlank() }
            ?: errorVal.toString().takeIf { it.isNotBlank() }
            ?: "Streaming error"
    }
}
